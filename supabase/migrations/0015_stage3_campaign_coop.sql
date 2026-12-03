-- ============================================================================
-- Migration 0015: Stage 3 — Campaign Co-op System (Features 20, 21, 22)
-- Additive & idempotent.
--   - Feature 20: SOLO (1), DUO (2), SQUAD (4) campaign capacity & single-match enforcement
--   - Feature 21: Team Leader level selection & authoritative match preparation/start
--   - Feature 22: Immutable server-side Match Start Snapshots, individual eligibility,
--                 strict level unlock rules, and ordinary participation reward separation
-- ============================================================================

-- 1. Extend player_teams cleanly to track leader-selected campaign stage & active match
ALTER TABLE public.player_teams
    ADD COLUMN IF NOT EXISTS selected_level_id TEXT NOT NULL DEFAULT 'level-1' REFERENCES public.level_catalog(id),
    ADD COLUMN IF NOT EXISTS active_match_id UUID;

-- 2. Authoritative Campaign Matches
CREATE TABLE IF NOT EXISTS public.campaign_matches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID REFERENCES public.player_teams(id) ON DELETE SET NULL,
    leader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    team_mode TEXT NOT NULL CHECK (team_mode IN ('SOLO', 'DUO', 'SQUAD')),
    max_capacity INTEGER NOT NULL CHECK (max_capacity IN (1, 2, 4)),
    level_id TEXT NOT NULL REFERENCES public.level_catalog(id),
    level_number INTEGER NOT NULL CHECK (level_number >= 1),
    status TEXT NOT NULL DEFAULT 'PREPARING'
        CHECK (status IN ('PREPARING', 'ACTIVE', 'COMPLETED', 'CANCELLED', 'ABORTED')),
    dedicated_server_required BOOLEAN NOT NULL DEFAULT TRUE,
    dedicated_server_url TEXT,
    match_token TEXT NOT NULL DEFAULT replace(gen_random_uuid()::text, '-', ''),
    abort_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT campaign_matches_mode_capacity_chk CHECK (
        (team_mode = 'SOLO' AND max_capacity = 1) OR
        (team_mode = 'DUO' AND max_capacity = 2) OR
        (team_mode = 'SQUAD' AND max_capacity = 4)
    )
);

CREATE INDEX IF NOT EXISTS idx_campaign_matches_team ON public.campaign_matches(team_id, status);
CREATE INDEX IF NOT EXISTS idx_campaign_matches_leader ON public.campaign_matches(leader_id, status);

-- 3. Campaign Match Participants (strict single active match per user via partial unique index)
CREATE TABLE IF NOT EXISTS public.campaign_match_participants (
    match_id UUID NOT NULL REFERENCES public.campaign_matches(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role TEXT NOT NULL CHECK (role IN ('LEADER', 'MEMBER')),
    connection_status TEXT NOT NULL DEFAULT 'PREPARING'
        CHECK (connection_status IN ('PREPARING', 'READY', 'DISCONNECTED', 'LEFT')),
    is_active_assignment BOOLEAN NOT NULL DEFAULT TRUE,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ready_at TIMESTAMPTZ,
    disconnected_at TIMESTAMPTZ,
    PRIMARY KEY (match_id, user_id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_campaign_one_active_match_per_user
    ON public.campaign_match_participants(user_id)
    WHERE is_active_assignment = TRUE;

CREATE INDEX IF NOT EXISTS idx_campaign_participants_match
    ON public.campaign_match_participants(match_id);

-- 4. Immutable Server-Side Match Start Progression Snapshots (Feature 22B)
CREATE TABLE IF NOT EXISTS public.campaign_match_progression_snapshots (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES public.campaign_matches(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    team_leader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    selected_level_id TEXT NOT NULL REFERENCES public.level_catalog(id),
    selected_level_number INTEGER NOT NULL CHECK (selected_level_number >= 1),
    pre_match_highest_unlocked_level INTEGER NOT NULL DEFAULT 1 CHECK (pre_match_highest_unlocked_level >= 1),
    pre_match_selected_level_unlocked BOOLEAN NOT NULL DEFAULT FALSE,
    pre_match_selected_level_completed BOOLEAN NOT NULL DEFAULT FALSE,
    eligible_for_unlock BOOLEAN NOT NULL DEFAULT FALSE,
    snapshot_captured_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (match_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_campaign_snapshots_match
    ON public.campaign_match_progression_snapshots(match_id);

-- Trigger enforcing snapshot immutability once captured
CREATE OR REPLACE FUNCTION public.fn_prevent_snapshot_update()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'campaign_match_progression_snapshots rows are immutable once captured';
END;
$$;

DROP TRIGGER IF EXISTS trg_immutable_campaign_snapshot ON public.campaign_match_progression_snapshots;
CREATE TRIGGER trg_immutable_campaign_snapshot
    BEFORE UPDATE ON public.campaign_match_progression_snapshots
    FOR EACH ROW EXECUTE FUNCTION public.fn_prevent_snapshot_update();

-- 5. Match Completion Claims (prevents duplicate completion claims per match + participant)
CREATE TABLE IF NOT EXISTS public.campaign_match_completion_claims (
    match_id UUID NOT NULL REFERENCES public.campaign_matches(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    idempotency_key TEXT,
    eligible_for_unlock BOOLEAN NOT NULL,
    unlock_granted BOOLEAN NOT NULL,
    unlocked_level_id TEXT,
    coins_granted INTEGER NOT NULL DEFAULT 0,
    gems_granted INTEGER NOT NULL DEFAULT 0,
    stars_earned INTEGER NOT NULL DEFAULT 1,
    claimed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (match_id, user_id)
);

DROP TRIGGER IF EXISTS trg_campaign_matches_updated_at ON public.campaign_matches;
CREATE TRIGGER trg_campaign_matches_updated_at
    BEFORE UPDATE ON public.campaign_matches
    FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

-- ============================================================================
-- Helper: Compute player's authoritative highest unlocked released campaign level
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_get_player_highest_unlocked_level(p_user_id UUID)
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_agg_lvl INTEGER := 1;
    v_prog_lvl INTEGER := 1;
BEGIN
    SELECT COALESCE(highest_unlocked_level, 1)
    INTO v_agg_lvl
    FROM public.player_progress
    WHERE user_id = p_user_id;

    SELECT COALESCE(MAX(lc.level_number), 1)
    INTO v_prog_lvl
    FROM public.player_level_progress plp
    JOIN public.level_catalog lc ON lc.id = plp.level_id
    WHERE plp.user_id = p_user_id
      AND plp.unlocked = TRUE
      AND lc.is_released = TRUE;

    RETURN GREATEST(1, COALESCE(v_agg_lvl, 1), COALESCE(v_prog_lvl, 1));
END;
$$;

-- ============================================================================
-- RPC 1 (Feature 21): Team Leader Campaign Level Selection
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_coop_select_campaign_level(
    p_user_id UUID,
    p_level_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_clean_level_id TEXT := TRIM(COALESCE(p_level_id, ''));
    v_level public.level_catalog%ROWTYPE;
    v_team_id UUID;
    v_team public.player_teams%ROWTYPE;
    v_is_unlocked BOOLEAN := FALSE;
BEGIN
    IF p_user_id IS NULL OR v_clean_level_id = '' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_INPUT', 'message', 'Valid user and level_id required');
    END IF;

    SELECT * INTO v_level
    FROM public.level_catalog
    WHERE id = v_clean_level_id;

    IF NOT FOUND OR NOT v_level.is_released THEN
        RETURN jsonb_build_object('ok', false, 'code', 'LEVEL_NOT_AVAILABLE', 'message', 'Selected campaign level does not exist or is not released');
    END IF;

    SELECT tm.team_id INTO v_team_id
    FROM public.team_members tm
    WHERE tm.user_id = p_user_id
    FOR UPDATE;

    IF v_team_id IS NOT NULL THEN
        SELECT * INTO v_team
        FROM public.player_teams
        WHERE id = v_team_id
        FOR UPDATE;

        IF v_team.leader_id <> p_user_id THEN
            RETURN jsonb_build_object('ok', false, 'code', 'NOT_TEAM_LEADER', 'message', 'Only the Team Leader can select the campaign level');
        END IF;

        IF v_team.status <> 'OPEN' THEN
            RETURN jsonb_build_object('ok', false, 'code', 'MATCH_ALREADY_STARTED', 'message', 'Cannot change campaign level while a match is preparing or active');
        END IF;
    END IF;

    IF v_level.level_number = 1 THEN
        v_is_unlocked := TRUE;
    ELSE
        SELECT COALESCE(unlocked, FALSE) INTO v_is_unlocked
        FROM public.player_level_progress
        WHERE user_id = p_user_id
          AND level_id = v_clean_level_id;
    END IF;

    IF NOT COALESCE(v_is_unlocked, FALSE) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'LEVEL_LOCKED', 'message', 'Selected campaign level is locked for the Team Leader');
    END IF;

    UPDATE public.player_progress
    SET selected_level_id = v_clean_level_id
    WHERE user_id = p_user_id;

    IF v_team_id IS NOT NULL THEN
        UPDATE public.player_teams
        SET selected_level_id = v_clean_level_id,
            updated_at = NOW()
        WHERE id = v_team_id;
    END IF;

    RETURN jsonb_build_object(
        'ok', true,
        'selected_level_id', v_clean_level_id,
        'selected_level_number', v_level.level_number,
        'team_id', v_team_id
    );
END;
$$;

-- ============================================================================
-- RPC 2 (Features 20 & 21): Authoritative Match Preparation & Creation
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_coop_prepare_campaign_match(
    p_user_id UUID,
    p_level_id TEXT DEFAULT NULL,
    p_disconnected_user_ids UUID[] DEFAULT ARRAY[]::UUID[],
    p_auto_ready_member_ids UUID[] DEFAULT ARRAY[]::UUID[]
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_team_id UUID;
    v_team public.player_teams%ROWTYPE;
    v_mode TEXT := 'SOLO';
    v_cap INTEGER := 1;
    v_target_level_id TEXT;
    v_level public.level_catalog%ROWTYPE;
    v_leader_unlocked BOOLEAN := FALSE;
    v_member_ids UUID[];
    v_member_count INTEGER := 0;
    v_uid UUID;
    v_banned BOOLEAN;
    v_active_match_id UUID;
    v_match_id UUID;
    v_match_token TEXT;
    v_dedicated_required BOOLEAN := TRUE;
    v_ready_at TIMESTAMPTZ;
    v_conn_status TEXT;
BEGIN
    IF p_user_id IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'code', 'UNAUTHORIZED', 'message', 'Authenticated user required');
    END IF;

    -- Verify caller profile exists & not banned
    SELECT is_banned INTO v_banned FROM public.profiles WHERE id = p_user_id;
    IF NOT FOUND OR COALESCE(v_banned, FALSE) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'ACCOUNT_UNAVAILABLE', 'message', 'Player account is unavailable');
    END IF;

    -- Prevent duplicate active match for caller
    SELECT cmp.match_id INTO v_active_match_id
    FROM public.campaign_match_participants cmp
    WHERE cmp.user_id = p_user_id
      AND cmp.is_active_assignment = TRUE
    LIMIT 1;

    IF v_active_match_id IS NOT NULL THEN
        RETURN jsonb_build_object('ok', false, 'code', 'PLAYER_ALREADY_IN_ACTIVE_MATCH', 'message', 'You are already assigned to an active campaign match');
    END IF;

    -- Inspect current team membership
    SELECT tm.team_id INTO v_team_id
    FROM public.team_members tm
    WHERE tm.user_id = p_user_id
    FOR UPDATE;

    IF v_team_id IS NULL THEN
        -- SOLO campaign match (1 player, never auto-adds non-members)
        v_mode := 'SOLO';
        v_cap := 1;
        v_dedicated_required := FALSE;
        v_member_ids := ARRAY[p_user_id];

        SELECT COALESCE(NULLIF(TRIM(p_level_id), ''), selected_level_id, 'level-1')
        INTO v_target_level_id
        FROM public.player_progress
        WHERE user_id = p_user_id;
        v_target_level_id := COALESCE(NULLIF(TRIM(v_target_level_id), ''), 'level-1');
    ELSE
        SELECT * INTO v_team
        FROM public.player_teams
        WHERE id = v_team_id
        FOR UPDATE;

        IF NOT FOUND THEN
            RETURN jsonb_build_object('ok', false, 'code', 'TEAM_NOT_FOUND', 'message', 'Team not found');
        END IF;

        IF v_team.leader_id <> p_user_id THEN
            RETURN jsonb_build_object('ok', false, 'code', 'NOT_TEAM_LEADER', 'message', 'Only the Team Leader can start a campaign match');
        END IF;

        IF v_team.status <> 'OPEN' THEN
            RETURN jsonb_build_object('ok', false, 'code', 'TEAM_ALREADY_IN_MATCH', 'message', 'Team already has a match preparing or active');
        END IF;

        v_mode := UPPER(COALESCE(v_team.team_mode, 'SOLO'));
        v_cap := CASE v_mode WHEN 'DUO' THEN 2 WHEN 'SQUAD' THEN 4 ELSE 1 END;
        IF v_team.max_capacity <> v_cap THEN
            RETURN jsonb_build_object('ok', false, 'code', 'TEAM_CAPACITY_MISMATCH', 'message', 'Team mode and capacity mismatch');
        END IF;

        SELECT ARRAY_AGG(tm.user_id ORDER BY tm.joined_at ASC)
        INTO v_member_ids
        FROM public.team_members tm
        WHERE tm.team_id = v_team_id;

        v_member_count := COALESCE(array_length(v_member_ids, 1), 0);
        IF v_member_count = 0 THEN
            RETURN jsonb_build_object('ok', false, 'code', 'EMPTY_TEAM', 'message', 'No members in team');
        END IF;

        IF v_member_count > v_cap THEN
            RETURN jsonb_build_object('ok', false, 'code', 'TEAM_EXCEEDS_CAPACITY', 'message', 'Team exceeds selected mode capacity');
        END IF;

        v_dedicated_required := (v_mode <> 'SOLO');
        v_target_level_id := COALESCE(NULLIF(TRIM(p_level_id), ''), v_team.selected_level_id, 'level-1');
    END IF;

    -- Validate selected campaign level exists, is released, and is unlocked by Team Leader
    SELECT * INTO v_level
    FROM public.level_catalog
    WHERE id = v_target_level_id;

    IF NOT FOUND OR NOT v_level.is_released THEN
        RETURN jsonb_build_object('ok', false, 'code', 'LEVEL_NOT_AVAILABLE', 'message', 'Selected campaign level is not available');
    END IF;

    IF v_level.level_number = 1 THEN
        v_leader_unlocked := TRUE;
    ELSE
        SELECT COALESCE(unlocked, FALSE) INTO v_leader_unlocked
        FROM public.player_level_progress
        WHERE user_id = p_user_id
          AND level_id = v_target_level_id;
    END IF;

    IF NOT COALESCE(v_leader_unlocked, FALSE) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'LEADER_LEVEL_LOCKED', 'message', 'Team Leader has not unlocked the selected campaign level');
    END IF;

    -- Validate all team members: not banned, connected during prep, and not in another active match
    FOREACH v_uid IN ARRAY v_member_ids LOOP
        SELECT is_banned INTO v_banned FROM public.profiles WHERE id = v_uid;
        IF NOT FOUND OR COALESCE(v_banned, FALSE) THEN
            RETURN jsonb_build_object('ok', false, 'code', 'MEMBER_INELIGIBLE', 'message', 'A team member is ineligible for match play');
        END IF;

        IF p_disconnected_user_ids IS NOT NULL AND v_uid = ANY(p_disconnected_user_ids) THEN
            RETURN jsonb_build_object(
                'ok', false,
                'code', 'PLAYER_DISCONNECTED_DURING_PREP',
                'message', 'Match preparation aborted because a team member is disconnected',
                'disconnected_user_id', v_uid
            );
        END IF;

        SELECT cmp.match_id INTO v_active_match_id
        FROM public.campaign_match_participants cmp
        WHERE cmp.user_id = v_uid
          AND cmp.is_active_assignment = TRUE
        LIMIT 1;

        IF v_active_match_id IS NOT NULL THEN
            RETURN jsonb_build_object('ok', false, 'code', 'PLAYER_ALREADY_IN_ACTIVE_MATCH', 'message', 'A team member is already in an active match');
        END IF;
    END LOOP;

    -- Persist leader level selection & lock team into IN_MATCH
    UPDATE public.player_progress
    SET selected_level_id = v_target_level_id
    WHERE user_id = p_user_id;

    INSERT INTO public.campaign_matches (
        team_id,
        leader_id,
        team_mode,
        max_capacity,
        level_id,
        level_number,
        status,
        dedicated_server_required
    ) VALUES (
        v_team_id,
        p_user_id,
        v_mode,
        v_cap,
        v_target_level_id,
        v_level.level_number,
        'PREPARING',
        v_dedicated_required
    )
    RETURNING id, match_token INTO v_match_id, v_match_token;

    FOREACH v_uid IN ARRAY v_member_ids LOOP
        IF v_uid = p_user_id OR (p_auto_ready_member_ids IS NOT NULL AND v_uid = ANY(p_auto_ready_member_ids)) THEN
            v_conn_status := 'READY';
            v_ready_at := NOW();
        ELSE
            v_conn_status := 'PREPARING';
            v_ready_at := NULL;
        END IF;

        INSERT INTO public.campaign_match_participants (
            match_id,
            user_id,
            role,
            connection_status,
            is_active_assignment,
            ready_at
        ) VALUES (
            v_match_id,
            v_uid,
            CASE WHEN v_uid = p_user_id THEN 'LEADER' ELSE 'MEMBER' END,
            v_conn_status,
            TRUE,
            v_ready_at
        );
    END LOOP;

    IF v_team_id IS NOT NULL THEN
        UPDATE public.player_teams
        SET status = 'IN_MATCH',
            selected_level_id = v_target_level_id,
            active_match_id = v_match_id,
            updated_at = NOW()
        WHERE id = v_team_id;

        UPDATE public.world_requests
        SET status = 'CANCELLED'
        WHERE team_id = v_team_id
          AND status = 'ACTIVE';
    END IF;

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', v_match_id,
        'team_id', v_team_id,
        'leader_id', p_user_id,
        'team_mode', v_mode,
        'max_capacity', v_cap,
        'level_id', v_target_level_id,
        'level_number', v_level.level_number,
        'status', 'PREPARING',
        'match_token', v_match_token,
        'dedicated_server_required', v_dedicated_required,
        'participant_count', array_length(v_member_ids, 1)
    );
END;
$$;

-- ============================================================================
-- RPC 3 (Feature 21): Participant Ready / Safe Prep Disconnect / Cancel
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_coop_confirm_participant_ready(
    p_user_id UUID,
    p_match_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_part public.campaign_match_participants%ROWTYPE;
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Campaign match not found');
    END IF;
    IF v_match.status <> 'PREPARING' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_PREPARING', 'message', 'Match is no longer in preparation state');
    END IF;

    SELECT * INTO v_part
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND user_id = p_user_id
    FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Player is not assigned to this match');
    END IF;

    UPDATE public.campaign_match_participants
    SET connection_status = 'READY',
        ready_at = COALESCE(ready_at, NOW())
    WHERE match_id = p_match_id AND user_id = p_user_id;

    RETURN jsonb_build_object('ok', true, 'match_id', p_match_id, 'user_id', p_user_id, 'connection_status', 'READY');
END;
$$;

CREATE OR REPLACE FUNCTION public.fn_coop_abort_match_preparation(
    p_user_id UUID,
    p_match_id UUID,
    p_reason TEXT DEFAULT 'PLAYER_DISCONNECTED_DURING_PREP',
    p_disconnected_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_is_member BOOLEAN := FALSE;
    v_next_status TEXT;
    v_target_disconnected UUID := COALESCE(p_disconnected_user_id, p_user_id);
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Campaign match not found');
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.campaign_match_participants
        WHERE match_id = p_match_id AND user_id = p_user_id
    ) INTO v_is_member;

    IF NOT v_is_member AND v_match.leader_id <> p_user_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Unauthorized to abort this match preparation');
    END IF;

    IF v_match.status <> 'PREPARING' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_ALREADY_STARTED', 'message', 'Only preparing matches can be aborted');
    END IF;

    v_next_status := CASE WHEN p_reason = 'CANCELLED_BY_LEADER' THEN 'CANCELLED' ELSE 'ABORTED' END;

    IF p_reason <> 'CANCELLED_BY_LEADER' THEN
        UPDATE public.campaign_match_participants
        SET connection_status = 'DISCONNECTED',
            disconnected_at = NOW()
        WHERE match_id = p_match_id AND user_id = v_target_disconnected;
    END IF;

    UPDATE public.campaign_match_participants
    SET is_active_assignment = FALSE
    WHERE match_id = p_match_id;

    UPDATE public.campaign_matches
    SET status = v_next_status,
        abort_reason = p_reason,
        updated_at = NOW()
    WHERE id = p_match_id;

    IF v_match.team_id IS NOT NULL THEN
        UPDATE public.player_teams
        SET status = 'OPEN',
            active_match_id = NULL,
            updated_at = NOW()
        WHERE id = v_match.team_id;
    END IF;

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', p_match_id,
        'status', v_next_status,
        'abort_reason', p_reason
    );
END;
$$;

-- ============================================================================
-- RPC 4 (Features 21 & 22B): Authoritative Match Start + Immutable Snapshot Capture
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_coop_start_campaign_match(
    p_user_id UUID,
    p_match_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_part RECORD;
    v_disconnected_count INTEGER := 0;
    v_unready_count INTEGER := 0;
    v_team public.player_teams%ROWTYPE;
    v_current_team_members UUID[];
    v_part_members UUID[];
    v_highest_lvl INTEGER;
    v_lvl_unlocked BOOLEAN;
    v_lvl_completed BOOLEAN;
    v_eligible BOOLEAN;
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Campaign match not found');
    END IF;

    IF v_match.leader_id <> p_user_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_TEAM_LEADER', 'message', 'Only the Team Leader can start the match');
    END IF;

    IF v_match.status <> 'PREPARING' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_MATCH_STATE', 'message', 'Match is not in preparation phase');
    END IF;

    -- Verify no participant disconnected during preparation
    SELECT
        COUNT(*) FILTER (WHERE connection_status IN ('DISCONNECTED', 'LEFT')),
        COUNT(*) FILTER (WHERE connection_status <> 'READY')
    INTO v_disconnected_count, v_unready_count
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND is_active_assignment = TRUE;

    IF v_disconnected_count > 0 THEN
        -- Abort safely without creating an inconsistent active match
        UPDATE public.campaign_match_participants SET is_active_assignment = FALSE WHERE match_id = p_match_id;
        UPDATE public.campaign_matches
        SET status = 'ABORTED',
            abort_reason = 'PLAYER_DISCONNECTED_DURING_PREP',
            updated_at = NOW()
        WHERE id = p_match_id;
        IF v_match.team_id IS NOT NULL THEN
            UPDATE public.player_teams SET status = 'OPEN', active_match_id = NULL, updated_at = NOW() WHERE id = v_match.team_id;
        END IF;
        RETURN jsonb_build_object('ok', false, 'code', 'PLAYER_DISCONNECTED_DURING_PREP', 'message', 'Match preparation aborted because a player disconnected');
    END IF;

    IF v_unready_count > 0 THEN
        RETURN jsonb_build_object('ok', false, 'code', 'PARTICIPANTS_NOT_READY', 'message', 'All team participants must confirm connection readiness before starting');
    END IF;

    -- Verify team membership matches match participants if team-backed
    IF v_match.team_id IS NOT NULL THEN
        SELECT * INTO v_team FROM public.player_teams WHERE id = v_match.team_id FOR UPDATE;
        IF NOT FOUND THEN
            RETURN jsonb_build_object('ok', false, 'code', 'TEAM_NOT_FOUND', 'message', 'Team no longer exists');
        END IF;

        SELECT ARRAY_AGG(user_id ORDER BY user_id) INTO v_current_team_members
        FROM public.team_members WHERE team_id = v_match.team_id;

        SELECT ARRAY_AGG(user_id ORDER BY user_id) INTO v_part_members
        FROM public.campaign_match_participants WHERE match_id = p_match_id AND is_active_assignment = TRUE;

        IF v_current_team_members IS DISTINCT FROM v_part_members THEN
            UPDATE public.campaign_match_participants SET is_active_assignment = FALSE WHERE match_id = p_match_id;
            UPDATE public.campaign_matches SET status = 'ABORTED', abort_reason = 'TEAM_MEMBERSHIP_CHANGED', updated_at = NOW() WHERE id = p_match_id;
            UPDATE public.player_teams SET status = 'OPEN', active_match_id = NULL, updated_at = NOW() WHERE id = v_match.team_id;
            RETURN jsonb_build_object('ok', false, 'code', 'TEAM_MEMBERSHIP_CHANGED', 'message', 'Team membership changed during preparation; please prepare match again');
        END IF;
    END IF;

    -- Capture immutable server-side Match Start Progression Snapshot for EVERY participant (Feature 22B)
    FOR v_part IN
        SELECT user_id
        FROM public.campaign_match_participants
        WHERE match_id = p_match_id AND is_active_assignment = TRUE
    LOOP
        v_highest_lvl := public.fn_get_player_highest_unlocked_level(v_part.user_id);

        IF v_match.level_number = 1 THEN
            v_lvl_unlocked := TRUE;
            SELECT COALESCE(completed, FALSE)
            INTO v_lvl_completed
            FROM public.player_level_progress
            WHERE user_id = v_part.user_id AND level_id = v_match.level_id;
        ELSE
            SELECT COALESCE(unlocked, FALSE), COALESCE(completed, FALSE)
            INTO v_lvl_unlocked, v_lvl_completed
            FROM public.player_level_progress
            WHERE user_id = v_part.user_id AND level_id = v_match.level_id;
        END IF;

        v_lvl_unlocked := COALESCE(v_lvl_unlocked, FALSE) OR (v_highest_lvl >= v_match.level_number);
        v_lvl_completed := COALESCE(v_lvl_completed, FALSE);
        v_eligible := v_lvl_unlocked;

        INSERT INTO public.campaign_match_progression_snapshots (
            match_id,
            user_id,
            team_leader_id,
            selected_level_id,
            selected_level_number,
            pre_match_highest_unlocked_level,
            pre_match_selected_level_unlocked,
            pre_match_selected_level_completed,
            eligible_for_unlock,
            snapshot_captured_at
        ) VALUES (
            p_match_id,
            v_part.user_id,
            v_match.leader_id,
            v_match.level_id,
            v_match.level_number,
            v_highest_lvl,
            v_lvl_unlocked,
            v_lvl_completed,
            v_eligible,
            NOW()
        )
        ON CONFLICT (match_id, user_id) DO NOTHING;
    END LOOP;

    UPDATE public.campaign_matches
    SET status = 'ACTIVE',
        started_at = COALESCE(started_at, NOW()),
        updated_at = NOW()
    WHERE id = p_match_id;

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', p_match_id,
        'status', 'ACTIVE',
        'level_id', v_match.level_id,
        'level_number', v_match.level_number,
        'started_at', NOW()
    );
END;
$$;

-- ============================================================================
-- RPC 5 (Feature 22C/D): Authoritative Co-op Match Completion & Unlock Rules
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_coop_complete_campaign_match(
    p_user_id UUID,
    p_match_id UUID,
    p_stars_earned INTEGER DEFAULT 1,
    p_hearts_remaining INTEGER DEFAULT 1,
    p_coins_collected INTEGER DEFAULT 0,
    p_enemies_defeated INTEGER DEFAULT 0,
    p_boss_defeated BOOLEAN DEFAULT FALSE,
    p_crates_burned INTEGER DEFAULT 0,
    p_braziers_lit INTEGER DEFAULT 0,
    p_run_duration_seconds INTEGER DEFAULT 30,
    p_idempotency_key TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_snapshot public.campaign_match_progression_snapshots%ROWTYPE;
    v_level public.level_catalog%ROWTYPE;
    v_next_level RECORD;
    v_cur_lvl_prog public.player_level_progress%ROWTYPE;
    v_agg public.player_progress%ROWTYPE;
    v_stars INTEGER := LEAST(3, GREATEST(1, COALESCE(p_stars_earned, 1)));
    v_hearts INTEGER := LEAST(8, GREATEST(0, COALESCE(p_hearts_remaining, 1)));
    v_coins INTEGER := LEAST(300, GREATEST(0, COALESCE(p_coins_collected, 0)));
    v_enemies INTEGER := LEAST(120, GREATEST(0, COALESCE(p_enemies_defeated, 0)));
    v_crates INTEGER := LEAST(60, GREATEST(0, COALESCE(p_crates_burned, 0)));
    v_braziers INTEGER := LEAST(40, GREATEST(0, COALESCE(p_braziers_lit, 0)));
    v_duration INTEGER := LEAST(7200, GREATEST(5, COALESCE(p_run_duration_seconds, 30)));
    v_boss_defeated BOOLEAN := FALSE;
    v_is_first_clear BOOLEAN := FALSE;
    v_unlock_granted BOOLEAN := FALSE;
    v_unlock_reason TEXT := 'NO_NEXT_LEVEL';
    v_unlocked_level_id TEXT := NULL;
    v_reward_coins INTEGER := 0;
    v_reward_gems INTEGER := 0;
    v_new_highest_level INTEGER;
    v_completed_count INTEGER := 0;
    v_wallet JSONB;
BEGIN
    IF p_user_id IS NULL OR p_match_id IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_INPUT', 'message', 'Valid user and match_id required');
    END IF;

    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Campaign match not found');
    END IF;

    IF v_match.status NOT IN ('ACTIVE', 'COMPLETED') THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_ACTIVE', 'message', 'Match has not started or was cancelled/aborted');
    END IF;

    -- Read strictly from immutable server-side snapshot (never trust client progression/eligibility)
    SELECT * INTO v_snapshot
    FROM public.campaign_match_progression_snapshots
    WHERE match_id = p_match_id AND user_id = p_user_id;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'No immutable match start snapshot for this player');
    END IF;

    -- Prevent duplicate completion claims per (match_id, user_id)
    IF EXISTS (
        SELECT 1 FROM public.campaign_match_completion_claims
        WHERE match_id = p_match_id AND user_id = p_user_id
    ) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'DUPLICATE_COMPLETION_CLAIM', 'message', 'Completion rewards already claimed for this match');
    END IF;

    SELECT * INTO v_level FROM public.level_catalog WHERE id = v_snapshot.selected_level_id;
    v_boss_defeated := COALESCE(p_boss_defeated, FALSE) AND COALESCE(v_level.is_boss_level, FALSE);

    SELECT * INTO v_agg FROM public.player_progress WHERE user_id = p_user_id FOR UPDATE;
    v_new_highest_level := GREATEST(1, COALESCE(v_agg.highest_unlocked_level, 1), v_snapshot.pre_match_highest_unlocked_level);

    IF v_snapshot.eligible_for_unlock THEN
        -- Rules 1 & 3: Eligible teammate (already unlocked level N pre-match) OR higher-progression teammate
        SELECT * INTO v_cur_lvl_prog
        FROM public.player_level_progress
        WHERE user_id = p_user_id AND level_id = v_snapshot.selected_level_id
        FOR UPDATE;

        v_is_first_clear := NOT COALESCE(v_cur_lvl_prog.completed, FALSE);
        v_reward_coins := CASE WHEN v_is_first_clear THEN v_level.first_clear_coin_reward ELSE v_level.repeat_clear_coin_reward END + v_coins;
        v_reward_gems := CASE WHEN v_is_first_clear THEN v_level.first_clear_gem_reward ELSE 0 END;

        INSERT INTO public.player_level_progress (
            user_id, level_id, unlocked, completed, completion_count,
            best_stars, best_hearts_remaining, best_time_seconds,
            first_completed_at, last_completed_at
        ) VALUES (
            p_user_id, v_snapshot.selected_level_id, TRUE, TRUE, 1,
            v_stars, v_hearts, v_duration, NOW(), NOW()
        )
        ON CONFLICT (user_id, level_id) DO UPDATE SET
            unlocked = TRUE,
            completed = TRUE,
            completion_count = public.player_level_progress.completion_count + 1,
            best_stars = GREATEST(public.player_level_progress.best_stars, EXCLUDED.best_stars),
            best_hearts_remaining = GREATEST(public.player_level_progress.best_hearts_remaining, EXCLUDED.best_hearts_remaining),
            best_time_seconds = CASE
                WHEN public.player_level_progress.best_time_seconds IS NULL THEN EXCLUDED.best_time_seconds
                ELSE LEAST(public.player_level_progress.best_time_seconds, EXCLUDED.best_time_seconds)
            END,
            first_completed_at = COALESCE(public.player_level_progress.first_completed_at, NOW()),
            last_completed_at = NOW();

        -- Unlock level N + 1 if released
        SELECT id, level_number INTO v_next_level
        FROM public.level_catalog
        WHERE unlock_requirement_level_id = v_snapshot.selected_level_id
          AND is_released = TRUE
        LIMIT 1;

        IF v_next_level.id IS NOT NULL THEN
            INSERT INTO public.player_level_progress (user_id, level_id, unlocked)
            VALUES (p_user_id, v_next_level.id, TRUE)
            ON CONFLICT (user_id, level_id) DO UPDATE SET unlocked = TRUE;

            -- Never roll back a higher-progression player's highest_unlocked_level (Feature 22 Rule 3)
            v_new_highest_level := GREATEST(v_new_highest_level, v_next_level.level_number);
            IF v_snapshot.pre_match_highest_unlocked_level >= v_next_level.level_number THEN
                v_unlock_granted := FALSE;
                v_unlock_reason := 'HIGHER_PROGRESSION_PRESERVED';
                v_unlocked_level_id := NULL;
            ELSE
                v_unlock_granted := TRUE;
                v_unlock_reason := 'NEXT_LEVEL_UNLOCKED';
                v_unlocked_level_id := v_next_level.id;
            END IF;
        ELSE
            v_unlock_granted := FALSE;
            v_unlock_reason := 'FINAL_RELEASED_STAGE';
        END IF;
    ELSE
        -- Rule 2: Lower-progression teammate (< N pre-match)
        -- Receives ordinary participation rewards ONLY; NEVER unlocks N or N+1!
        v_is_first_clear := FALSE;
        v_unlock_granted := FALSE;
        v_unlock_reason := 'INELIGIBLE_PRE_MATCH_LEVEL_LOCKED';
        v_unlocked_level_id := NULL;
        v_reward_coins := GREATEST(25, (v_level.repeat_clear_coin_reward / 2)) + LEAST(v_coins, 100);
        v_reward_gems := 0;
        -- Preserve exact pre-match highest unlocked level (no skip, no change)
        v_new_highest_level := GREATEST(1, COALESCE(v_agg.highest_unlocked_level, 1), v_snapshot.pre_match_highest_unlocked_level);
    END IF;

    SELECT COUNT(*)::INTEGER INTO v_completed_count
    FROM public.player_level_progress
    WHERE user_id = p_user_id AND completed = TRUE;

    UPDATE public.player_progress
    SET highest_unlocked_level = v_new_highest_level,
        total_levels_completed = v_completed_count,
        total_clears = total_clears + 1,
        total_coins_collected = total_coins_collected + v_coins,
        total_enemies_defeated = total_enemies_defeated + v_enemies,
        total_bosses_defeated = total_bosses_defeated + CASE WHEN v_boss_defeated THEN 1 ELSE 0 END,
        total_crates_burned = total_crates_burned + v_crates,
        total_braziers_lit = total_braziers_lit + v_braziers,
        total_play_time_seconds = total_play_time_seconds + v_duration,
        updated_at = NOW()
    WHERE user_id = p_user_id;

    -- Grant ordinary / clear currency rewards atomically
    v_wallet := public.fn_adjust_wallet_atomic(
        p_user_id,
        'coins',
        v_reward_coins,
        'EARN',
        CASE WHEN v_snapshot.eligible_for_unlock THEN 'coop_clear:' || v_snapshot.selected_level_id ELSE 'coop_participation:' || v_snapshot.selected_level_id END,
        p_match_id::TEXT,
        COALESCE(NULLIF(TRIM(p_idempotency_key), ''), 'coop_coins:' || p_match_id::TEXT || ':' || p_user_id::TEXT)
    );

    IF v_reward_gems > 0 THEN
        v_wallet := public.fn_adjust_wallet_atomic(
            p_user_id,
            'gems',
            v_reward_gems,
            'EARN',
            'coop_first_clear:' || v_snapshot.selected_level_id,
            p_match_id::TEXT,
            COALESCE(NULLIF(TRIM(p_idempotency_key), ''), 'coop_gems:' || p_match_id::TEXT || ':' || p_user_id::TEXT)
        );
    END IF;

    INSERT INTO public.campaign_match_completion_claims (
        match_id, user_id, idempotency_key,
        eligible_for_unlock, unlock_granted, unlocked_level_id,
        coins_granted, gems_granted, stars_earned
    ) VALUES (
        p_match_id, p_user_id, p_idempotency_key,
        v_snapshot.eligible_for_unlock, v_unlock_granted, v_unlocked_level_id,
        v_reward_coins, v_reward_gems, v_stars
    );

    -- Transition match to COMPLETED & free team + participant active assignments cleanly
    UPDATE public.campaign_matches
    SET status = 'COMPLETED',
        completed_at = COALESCE(completed_at, NOW()),
        updated_at = NOW()
    WHERE id = p_match_id;

    UPDATE public.campaign_match_participants
    SET is_active_assignment = FALSE
    WHERE match_id = p_match_id;

    IF v_match.team_id IS NOT NULL THEN
        UPDATE public.player_teams
        SET status = 'OPEN',
            active_match_id = NULL,
            updated_at = NOW()
        WHERE id = v_match.team_id;
    END IF;

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', p_match_id,
        'level_id', v_snapshot.selected_level_id,
        'level_number', v_snapshot.selected_level_number,
        'eligible_for_unlock', v_snapshot.eligible_for_unlock,
        'unlock_granted', v_unlock_granted,
        'unlock_reason', v_unlock_reason,
        'unlocked_level_id', v_unlocked_level_id,
        'pre_match_highest_unlocked_level', v_snapshot.pre_match_highest_unlocked_level,
        'post_match_highest_unlocked_level', v_new_highest_level,
        'rewards', jsonb_build_object(
            'coins', v_reward_coins,
            'gems', v_reward_gems
        ),
        'wallet', v_wallet
    );
END;
$$;

-- ============================================================================
-- RLS & Privileges
-- ============================================================================
ALTER TABLE public.campaign_matches ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campaign_match_participants ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campaign_match_progression_snapshots ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campaign_match_completion_claims ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION public.fn_is_campaign_match_participant(
    p_match_id UUID,
    p_user_id UUID
)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.campaign_match_participants cmp
        WHERE cmp.match_id = p_match_id
          AND cmp.user_id = p_user_id
    );
$$;

DROP POLICY IF EXISTS campaign_matches_read_participants ON public.campaign_matches;
CREATE POLICY campaign_matches_read_participants ON public.campaign_matches
    FOR SELECT TO authenticated USING (
        leader_id = auth.uid()
        OR public.fn_is_campaign_match_participant(id, auth.uid())
    );

DROP POLICY IF EXISTS campaign_matches_service_all ON public.campaign_matches;
CREATE POLICY campaign_matches_service_all ON public.campaign_matches
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

DROP POLICY IF EXISTS campaign_participants_read_match ON public.campaign_match_participants;
CREATE POLICY campaign_participants_read_match ON public.campaign_match_participants
    FOR SELECT TO authenticated USING (
        user_id = auth.uid()
        OR public.fn_is_campaign_match_participant(match_id, auth.uid())
    );

DROP POLICY IF EXISTS campaign_participants_service_all ON public.campaign_match_participants;
CREATE POLICY campaign_participants_service_all ON public.campaign_match_participants
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

DROP POLICY IF EXISTS campaign_snapshots_read_own ON public.campaign_match_progression_snapshots;
CREATE POLICY campaign_snapshots_read_own ON public.campaign_match_progression_snapshots
    FOR SELECT TO authenticated USING (user_id = auth.uid());

DROP POLICY IF EXISTS campaign_snapshots_service_all ON public.campaign_match_progression_snapshots;
CREATE POLICY campaign_snapshots_service_all ON public.campaign_match_progression_snapshots
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

DROP POLICY IF EXISTS campaign_claims_read_own ON public.campaign_match_completion_claims;
CREATE POLICY campaign_claims_read_own ON public.campaign_match_completion_claims
    FOR SELECT TO authenticated USING (user_id = auth.uid());

DROP POLICY IF EXISTS campaign_claims_service_all ON public.campaign_match_completion_claims;
CREATE POLICY campaign_claims_service_all ON public.campaign_match_completion_claims
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

GRANT ALL PRIVILEGES ON TABLE
    public.campaign_matches,
    public.campaign_match_participants,
    public.campaign_match_progression_snapshots,
    public.campaign_match_completion_claims
TO service_role;

GRANT SELECT ON TABLE
    public.campaign_matches,
    public.campaign_match_participants,
    public.campaign_match_progression_snapshots,
    public.campaign_match_completion_claims
TO authenticated;

REVOKE EXECUTE ON FUNCTION
    public.fn_get_player_highest_unlocked_level(UUID),
    public.fn_coop_select_campaign_level(UUID, TEXT),
    public.fn_coop_prepare_campaign_match(UUID, TEXT, UUID[], UUID[]),
    public.fn_coop_confirm_participant_ready(UUID, UUID),
    public.fn_coop_abort_match_preparation(UUID, UUID, TEXT, UUID),
    public.fn_coop_start_campaign_match(UUID, UUID),
    public.fn_coop_complete_campaign_match(UUID, UUID, INTEGER, INTEGER, INTEGER, INTEGER, BOOLEAN, INTEGER, INTEGER, INTEGER, TEXT)
FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION
    public.fn_get_player_highest_unlocked_level(UUID),
    public.fn_coop_select_campaign_level(UUID, TEXT),
    public.fn_coop_prepare_campaign_match(UUID, TEXT, UUID[], UUID[]),
    public.fn_coop_confirm_participant_ready(UUID, UUID),
    public.fn_coop_abort_match_preparation(UUID, UUID, TEXT, UUID),
    public.fn_coop_start_campaign_match(UUID, UUID),
    public.fn_coop_complete_campaign_match(UUID, UUID, INTEGER, INTEGER, INTEGER, INTEGER, BOOLEAN, INTEGER, INTEGER, INTEGER, TEXT)
TO service_role;

GRANT EXECUTE ON FUNCTION public.fn_is_campaign_match_participant(UUID, UUID) TO authenticated, service_role;
