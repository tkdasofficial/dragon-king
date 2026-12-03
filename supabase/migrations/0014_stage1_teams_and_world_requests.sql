-- ============================================================================
-- Migration 0014: Stage 1 Batch C — Teams & World Requests (Features 14-18)
-- Additive & idempotent. Strictly separate from friendships and chat.
-- ============================================================================

-- 1. Seed configurable World Request TTL & feed cap in game_config (not hardcoded)
INSERT INTO public.game_config (key, value, description)
VALUES (
    'world_request_config',
    '{"ttl_seconds": 300, "max_feed_limit": 25}'::jsonb,
    'Configurable World Request expiration duration (seconds) and feed limit.'
)
ON CONFLICT (key) DO UPDATE
SET value = EXCLUDED.value,
    description = EXCLUDED.description,
    updated_at = NOW();

-- 2. Teams (strictly independent from friendships)
CREATE TABLE IF NOT EXISTS public.player_teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    leader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    team_mode TEXT NOT NULL DEFAULT 'SOLO' CHECK (team_mode IN ('SOLO', 'DUO', 'SQUAD')),
    max_capacity INTEGER NOT NULL DEFAULT 1 CHECK (max_capacity IN (1, 2, 4)),
    status TEXT NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'IN_MATCH', 'CLOSED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_player_teams_leader ON public.player_teams(leader_id);
CREATE INDEX IF NOT EXISTS idx_player_teams_status ON public.player_teams(status);

-- Max 1 active team per user enforced by UNIQUE(user_id)
CREATE TABLE IF NOT EXISTS public.team_members (
    team_id UUID NOT NULL REFERENCES public.player_teams(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'MEMBER' CHECK (role IN ('LEADER', 'MEMBER')),
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (team_id, user_id),
    CONSTRAINT team_members_one_active_team_per_user UNIQUE (user_id)
);

CREATE INDEX IF NOT EXISTS idx_team_members_team ON public.team_members(team_id);

-- 3. World Requests (expires_at driven by game_config('world_request_config').ttl_seconds)
CREATE TABLE IF NOT EXISTS public.world_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.player_teams(id) ON DELETE CASCADE,
    creator_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    requested_mode TEXT NOT NULL CHECK (requested_mode IN ('DUO', 'SQUAD')),
    status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'FILLED', 'EXPIRED', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_world_requests_one_active_per_team
    ON public.world_requests(team_id)
    WHERE status = 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS idx_world_requests_one_active_per_creator
    ON public.world_requests(creator_id)
    WHERE status = 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_world_requests_active_feed
    ON public.world_requests(status, expires_at DESC, created_at DESC);

-- 4. Helper: Sweep expired active world requests
CREATE OR REPLACE FUNCTION public.fn_sweep_expired_world_requests()
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_updated INTEGER := 0;
BEGIN
    UPDATE public.world_requests
    SET status = 'EXPIRED'
    WHERE status = 'ACTIVE'
      AND expires_at <= NOW();
    GET DIAGNOSTICS v_updated = ROW_COUNT;
    RETURN v_updated;
END;
$$;

-- 5. Helper: Read configurable TTL from game_config
CREATE OR REPLACE FUNCTION public.fn_world_request_ttl_seconds()
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_ttl INTEGER;
BEGIN
    SELECT COALESCE((value->>'ttl_seconds')::INTEGER, 300)
    INTO v_ttl
    FROM public.game_config
    WHERE key = 'world_request_config';

    RETURN GREATEST(COALESCE(v_ttl, 300), 30);
END;
$$;

-- 6. RPC: Set player's Team Mode (SOLO removes single-member or leaves team; DUO/SQUAD creates/updates OPEN team)
CREATE OR REPLACE FUNCTION public.fn_set_player_team_mode(
    p_user_id UUID,
    p_team_mode TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_mode TEXT := UPPER(TRIM(COALESCE(p_team_mode, 'SOLO')));
    v_cap INTEGER;
    v_team_id UUID;
    v_team public.player_teams%ROWTYPE;
    v_member_count INTEGER := 0;
BEGIN
    IF p_user_id IS NULL OR v_mode NOT IN ('SOLO', 'DUO', 'SQUAD') THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_TEAM_MODE', 'message', 'Team mode must be SOLO, DUO, or SQUAD');
    END IF;

    v_cap := CASE v_mode WHEN 'DUO' THEN 2 WHEN 'SQUAD' THEN 4 ELSE 1 END;

    SELECT tm.team_id
    INTO v_team_id
    FROM public.team_members tm
    WHERE tm.user_id = p_user_id
    FOR UPDATE;

    IF v_mode = 'SOLO' THEN
        IF v_team_id IS NOT NULL THEN
            PERFORM public.fn_leave_team(p_user_id);
        END IF;
        RETURN jsonb_build_object('ok', true, 'team_mode', 'SOLO', 'max_capacity', 1);
    END IF;

    IF v_team_id IS NULL THEN
        INSERT INTO public.player_teams (leader_id, team_mode, max_capacity, status)
        VALUES (p_user_id, v_mode, v_cap, 'OPEN')
        RETURNING id INTO v_team_id;

        INSERT INTO public.team_members (team_id, user_id, role)
        VALUES (v_team_id, p_user_id, 'LEADER');

        RETURN jsonb_build_object('ok', true, 'team_id', v_team_id, 'team_mode', v_mode, 'max_capacity', v_cap);
    END IF;

    SELECT * INTO v_team
    FROM public.player_teams
    WHERE id = v_team_id
    FOR UPDATE;

    IF v_team.status <> 'OPEN' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_ALREADY_STARTED', 'message', 'Cannot change team mode after match start');
    END IF;

    IF v_team.leader_id <> p_user_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_TEAM_LEADER', 'message', 'Only the team leader can change team mode');
    END IF;

    SELECT COUNT(*)::INTEGER INTO v_member_count
    FROM public.team_members
    WHERE team_id = v_team_id;

    IF v_member_count > v_cap THEN
        RETURN jsonb_build_object('ok', false, 'code', 'TEAM_EXCEEDS_CAPACITY', 'message', 'Current team size exceeds target mode capacity');
    END IF;

    UPDATE public.player_teams
    SET team_mode = v_mode,
        max_capacity = v_cap,
        updated_at = NOW()
    WHERE id = v_team_id;

    UPDATE public.world_requests
    SET status = 'CANCELLED'
    WHERE team_id = v_team_id
      AND status = 'ACTIVE'
      AND requested_mode <> v_mode;

    RETURN jsonb_build_object('ok', true, 'team_id', v_team_id, 'team_mode', v_mode, 'max_capacity', v_cap);
END;
$$;

-- 7. RPC: Create World Request (Auto-switches SOLO creator to SQUAD before publishing)
CREATE OR REPLACE FUNCTION public.fn_create_world_request(
    p_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_team_id UUID;
    v_team public.player_teams%ROWTYPE;
    v_member_count INTEGER := 0;
    v_mode TEXT;
    v_cap INTEGER;
    v_ttl INTEGER;
    v_req_id UUID;
    v_expires TIMESTAMPTZ;
    v_switched_to_squad BOOLEAN := FALSE;
BEGIN
    IF p_user_id IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_USER', 'message', 'Authenticated user required');
    END IF;

    PERFORM public.fn_sweep_expired_world_requests();

    -- Duplicate active request check per user
    IF EXISTS (
        SELECT 1 FROM public.world_requests
        WHERE creator_id = p_user_id
          AND status = 'ACTIVE'
          AND expires_at > NOW()
    ) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'DUPLICATE_ACTIVE_REQUEST', 'message', 'You already have an active World Request');
    END IF;

    SELECT tm.team_id
    INTO v_team_id
    FROM public.team_members tm
    WHERE tm.user_id = p_user_id
    FOR UPDATE;

    IF v_team_id IS NULL THEN
        -- Feature 16: Solo creator automatically switches to SQUAD before publishing
        v_switched_to_squad := TRUE;
        v_mode := 'SQUAD';
        v_cap := 4;

        INSERT INTO public.player_teams (leader_id, team_mode, max_capacity, status)
        VALUES (p_user_id, v_mode, v_cap, 'OPEN')
        RETURNING id INTO v_team_id;

        INSERT INTO public.team_members (team_id, user_id, role)
        VALUES (v_team_id, p_user_id, 'LEADER');
    ELSE
        SELECT * INTO v_team
        FROM public.player_teams
        WHERE id = v_team_id
        FOR UPDATE;

        IF v_team.status <> 'OPEN' THEN
            RETURN jsonb_build_object('ok', false, 'code', 'MATCH_ALREADY_STARTED', 'message', 'Cannot create a World Request while a match is active');
        END IF;

        IF v_team.leader_id <> p_user_id THEN
            RETURN jsonb_build_object('ok', false, 'code', 'NOT_TEAM_LEADER', 'message', 'Only the team leader can publish a World Request');
        END IF;

        IF EXISTS (
            SELECT 1 FROM public.world_requests
            WHERE team_id = v_team_id
              AND status = 'ACTIVE'
              AND expires_at > NOW()
        ) THEN
            RETURN jsonb_build_object('ok', false, 'code', 'DUPLICATE_ACTIVE_REQUEST', 'message', 'Your team already has an active World Request');
        END IF;

        IF v_team.team_mode = 'SOLO' THEN
            -- Feature 16: SOLO creator automatically switches to SQUAD before publishing
            v_switched_to_squad := TRUE;
            v_mode := 'SQUAD';
            v_cap := 4;
            UPDATE public.player_teams
            SET team_mode = 'SQUAD',
                max_capacity = 4,
                updated_at = NOW()
            WHERE id = v_team_id;
        ELSE
            v_mode := v_team.team_mode;
            v_cap := v_team.max_capacity;
        END IF;

        SELECT COUNT(*)::INTEGER INTO v_member_count
        FROM public.team_members
        WHERE team_id = v_team_id;

        IF v_member_count >= v_cap THEN
            RETURN jsonb_build_object('ok', false, 'code', 'TEAM_FULL', 'message', 'Your team is already full');
        END IF;
    END IF;

    v_ttl := public.fn_world_request_ttl_seconds();
    v_expires := NOW() + make_interval(secs => v_ttl);

    INSERT INTO public.world_requests (team_id, creator_id, requested_mode, status, expires_at)
    VALUES (v_team_id, p_user_id, v_mode, 'ACTIVE', v_expires)
    RETURNING id INTO v_req_id;

    RETURN jsonb_build_object(
        'ok', true,
        'request_id', v_req_id,
        'team_id', v_team_id,
        'requested_mode', v_mode,
        'max_capacity', v_cap,
        'switched_from_solo_to_squad', v_switched_to_squad,
        'expires_at', v_expires,
        'ttl_seconds', v_ttl
    );
END;
$$;

-- 8. RPC: Instant Join World Request (No approval; strict server capacity & eligibility checks)
CREATE OR REPLACE FUNCTION public.fn_join_world_request_instant(
    p_user_id UUID,
    p_request_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_req public.world_requests%ROWTYPE;
    v_team public.player_teams%ROWTYPE;
    v_existing_team_id UUID;
    v_current_size INTEGER := 0;
BEGIN
    IF p_user_id IS NULL OR p_request_id IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_REQUEST', 'message', 'Invalid World Request ID');
    END IF;

    PERFORM public.fn_sweep_expired_world_requests();

    SELECT * INTO v_req
    FROM public.world_requests
    WHERE id = p_request_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'REQUEST_NOT_FOUND', 'message', 'World Request not found');
    END IF;

    IF v_req.status = 'EXPIRED' OR v_req.expires_at <= NOW() THEN
        IF v_req.status = 'ACTIVE' THEN
            UPDATE public.world_requests SET status = 'EXPIRED' WHERE id = v_req.id;
        END IF;
        RETURN jsonb_build_object('ok', false, 'code', 'REQUEST_EXPIRED', 'message', 'World Request has expired');
    END IF;

    IF v_req.status = 'FILLED' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'TEAM_FULL', 'message', 'This team is already full');
    END IF;

    IF v_req.status <> 'ACTIVE' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'REQUEST_UNAVAILABLE', 'message', 'World Request is no longer active');
    END IF;

    SELECT * INTO v_team
    FROM public.player_teams
    WHERE id = v_req.team_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'REQUEST_NOT_FOUND', 'message', 'Team no longer exists');
    END IF;

    IF v_team.status <> 'OPEN' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_ALREADY_STARTED', 'message', 'Match has already started for this team');
    END IF;

    SELECT tm.team_id INTO v_existing_team_id
    FROM public.team_members tm
    WHERE tm.user_id = p_user_id
    FOR UPDATE;

    IF v_existing_team_id IS NOT NULL THEN
        IF v_existing_team_id = v_team.id THEN
            RETURN jsonb_build_object('ok', false, 'code', 'DUPLICATE_JOIN', 'message', 'You are already in this team');
        ELSE
            RETURN jsonb_build_object('ok', false, 'code', 'ALREADY_IN_ANOTHER_TEAM', 'message', 'Leave your current team before joining another');
        END IF;
    END IF;

    SELECT COUNT(*)::INTEGER INTO v_current_size
    FROM public.team_members
    WHERE team_id = v_team.id;

    IF v_current_size >= v_team.max_capacity THEN
        UPDATE public.world_requests SET status = 'FILLED' WHERE id = v_req.id;
        RETURN jsonb_build_object('ok', false, 'code', 'TEAM_FULL', 'message', 'This team is already full');
    END IF;

    -- Instant join without approval; never modifies friendships
    INSERT INTO public.team_members (team_id, user_id, role)
    VALUES (v_team.id, p_user_id, 'MEMBER');

    v_current_size := v_current_size + 1;

    IF v_current_size >= v_team.max_capacity THEN
        UPDATE public.world_requests
        SET status = 'FILLED'
        WHERE id = v_req.id;
    END IF;

    RETURN jsonb_build_object(
        'ok', true,
        'team_id', v_team.id,
        'team_mode', v_team.team_mode,
        'max_capacity', v_team.max_capacity,
        'current_size', v_current_size
    );
END;
$$;

-- 9. RPC: Cancel active World Request or Leave Team
CREATE OR REPLACE FUNCTION public.fn_cancel_world_request(
    p_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_cancelled INTEGER := 0;
BEGIN
    UPDATE public.world_requests
    SET status = 'CANCELLED'
    WHERE creator_id = p_user_id
      AND status = 'ACTIVE';
    GET DIAGNOSTICS v_cancelled = ROW_COUNT;

    RETURN jsonb_build_object('ok', true, 'cancelled_count', v_cancelled);
END;
$$;

CREATE OR REPLACE FUNCTION public.fn_leave_team(
    p_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_team_id UUID;
    v_team public.player_teams%ROWTYPE;
    v_next_leader UUID;
    v_remaining INTEGER := 0;
BEGIN
    SELECT team_id INTO v_team_id
    FROM public.team_members
    WHERE user_id = p_user_id
    FOR UPDATE;

    IF v_team_id IS NULL THEN
        RETURN jsonb_build_object('ok', true, 'left', false);
    END IF;

    SELECT * INTO v_team
    FROM public.player_teams
    WHERE id = v_team_id
    FOR UPDATE;

    DELETE FROM public.team_members
    WHERE team_id = v_team_id AND user_id = p_user_id;

    UPDATE public.world_requests
    SET status = 'CANCELLED'
    WHERE team_id = v_team_id
      AND creator_id = p_user_id
      AND status = 'ACTIVE';

    SELECT COUNT(*)::INTEGER INTO v_remaining
    FROM public.team_members
    WHERE team_id = v_team_id;

    IF v_remaining = 0 THEN
        UPDATE public.world_requests
        SET status = 'CANCELLED'
        WHERE team_id = v_team_id AND status = 'ACTIVE';

        DELETE FROM public.player_teams WHERE id = v_team_id;
    ELSIF v_team.leader_id = p_user_id THEN
        SELECT user_id INTO v_next_leader
        FROM public.team_members
        WHERE team_id = v_team_id
        ORDER BY joined_at ASC
        LIMIT 1;

        UPDATE public.player_teams
        SET leader_id = v_next_leader, updated_at = NOW()
        WHERE id = v_team_id;

        UPDATE public.team_members
        SET role = 'LEADER'
        WHERE team_id = v_team_id AND user_id = v_next_leader;
    END IF;

    RETURN jsonb_build_object('ok', true, 'left', true);
END;
$$;

-- 10. RLS & Privileges
ALTER TABLE public.player_teams ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.team_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.world_requests ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS player_teams_read_authenticated ON public.player_teams;
CREATE POLICY player_teams_read_authenticated ON public.player_teams
    FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS player_teams_service_all ON public.player_teams;
CREATE POLICY player_teams_service_all ON public.player_teams
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

DROP POLICY IF EXISTS team_members_read_authenticated ON public.team_members;
CREATE POLICY team_members_read_authenticated ON public.team_members
    FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS team_members_service_all ON public.team_members;
CREATE POLICY team_members_service_all ON public.team_members
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

DROP POLICY IF EXISTS world_requests_read_authenticated ON public.world_requests;
CREATE POLICY world_requests_read_authenticated ON public.world_requests
    FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS world_requests_service_all ON public.world_requests;
CREATE POLICY world_requests_service_all ON public.world_requests
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

GRANT ALL PRIVILEGES ON TABLE
    public.player_teams,
    public.team_members,
    public.world_requests
TO service_role;

GRANT SELECT ON TABLE
    public.player_teams,
    public.team_members,
    public.world_requests
TO authenticated;

REVOKE EXECUTE ON FUNCTION
    public.fn_sweep_expired_world_requests(),
    public.fn_world_request_ttl_seconds(),
    public.fn_set_player_team_mode(UUID, TEXT),
    public.fn_create_world_request(UUID),
    public.fn_join_world_request_instant(UUID, UUID),
    public.fn_cancel_world_request(UUID),
    public.fn_leave_team(UUID)
FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION
    public.fn_sweep_expired_world_requests(),
    public.fn_world_request_ttl_seconds(),
    public.fn_set_player_team_mode(UUID, TEXT),
    public.fn_create_world_request(UUID),
    public.fn_join_world_request_instant(UUID, UUID),
    public.fn_cancel_world_request(UUID),
    public.fn_leave_team(UUID)
TO service_role;
