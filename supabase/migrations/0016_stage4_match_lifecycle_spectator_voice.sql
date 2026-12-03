-- ============================================================================
-- Migration 0016: Stage 4 — Match Lifecycle, Hearts/Spectator & Team Voice
-- Additive & idempotent.
--   - Batch A (F23-F27): Match lifecycle, explicit leave, reconnect grace/window,
--                        authoritative match state restore, disconnect protection
--   - Batch B (F28-F33): Individual hearts (3 default / 4-5 upgraded),
--                        elimination at 0 -> spectator, atomic last-teammate
--                        round end, spectator POV switching & restrictions,
--                        persisted player reports
--   - Batch C (F34-F39): Team-only WebRTC voice rooms, signaling relay,
--                        pairwise bidirectional mute, activity & connection states
-- ============================================================================

-- 1. Extend campaign_matches with authoritative reconnect & round lifecycle state
ALTER TABLE public.campaign_matches
    ADD COLUMN IF NOT EXISTS reconnect_grace_seconds INTEGER NOT NULL DEFAULT 45 CHECK (reconnect_grace_seconds BETWEEN 10 AND 180),
    ADD COLUMN IF NOT EXISTS reconnect_window_seconds INTEGER NOT NULL DEFAULT 180 CHECK (reconnect_window_seconds BETWEEN 30 AND 600),
    ADD COLUMN IF NOT EXISTS round_status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (round_status IN ('ACTIVE', 'ROUND_ENDED', 'COMPLETED', 'ABORTED', 'CANCELLED')),
    ADD COLUMN IF NOT EXISTS round_ended_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS round_end_reason TEXT,
    ADD COLUMN IF NOT EXISTS checkpoint_id TEXT,
    ADD COLUMN IF NOT EXISTS objective_progress_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS world_state_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS server_tick BIGINT NOT NULL DEFAULT 0;

-- 2. Extend campaign_match_participants with individual hearts, life state, disconnect protection & restore state
ALTER TABLE public.campaign_match_participants
    DROP CONSTRAINT IF EXISTS campaign_match_participants_connection_status_check;

ALTER TABLE public.campaign_match_participants
    ADD CONSTRAINT campaign_match_participants_connection_status_check
        CHECK (connection_status IN ('PREPARING', 'READY', 'CONNECTED', 'DISCONNECTED', 'LEFT'));

ALTER TABLE public.campaign_match_participants
    ADD COLUMN IF NOT EXISTS player_number INTEGER NOT NULL DEFAULT 1 CHECK (player_number BETWEEN 1 AND 4),
    ADD COLUMN IF NOT EXISTS hearts_remaining INTEGER NOT NULL DEFAULT 3 CHECK (hearts_remaining BETWEEN 0 AND 5),
    ADD COLUMN IF NOT EXISTS max_hearts INTEGER NOT NULL DEFAULT 3 CHECK (max_hearts BETWEEN 3 AND 5),
    ADD COLUMN IF NOT EXISTS life_state TEXT NOT NULL DEFAULT 'ALIVE' CHECK (life_state IN ('ALIVE', 'ELIMINATED', 'SPECTATOR', 'LEFT')),
    ADD COLUMN IF NOT EXISTS explicit_leave BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS reconnect_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS protected_until TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS disconnect_grace_expires_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS reconnect_token TEXT NOT NULL DEFAULT replace(gen_random_uuid()::text, '-', ''),
    ADD COLUMN IF NOT EXISTS reconnect_token_version INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS last_server_tick BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS pos_x DOUBLE PRECISION NOT NULL DEFAULT 32.0,
    ADD COLUMN IF NOT EXISTS pos_y DOUBLE PRECISION NOT NULL DEFAULT 140.0,
    ADD COLUMN IF NOT EXISTS checkpoint_id TEXT,
    ADD COLUMN IF NOT EXISTS items_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS spectating_target_user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS eliminated_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS left_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS reconnected_at TIMESTAMPTZ;

-- 3. Idempotent atomic round-end table (prevents duplicate round endings on simultaneous deaths)
CREATE TABLE IF NOT EXISTS public.campaign_match_round_results (
    match_id UUID PRIMARY KEY REFERENCES public.campaign_matches(id) ON DELETE CASCADE,
    outcome TEXT NOT NULL CHECK (outcome IN ('DEFEAT_ALL_ELIMINATED', 'VICTORY', 'ALL_LEFT', 'ABORTED')),
    ended_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    active_survivors_count INTEGER NOT NULL DEFAULT 0,
    eliminated_count INTEGER NOT NULL DEFAULT 0,
    end_server_tick BIGINT NOT NULL DEFAULT 0
);

-- 4. Persisted Spectator Player Reports (for human moderation review — never auto-bans)
CREATE TABLE IF NOT EXISTS public.player_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reported_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    match_id UUID REFERENCES public.campaign_matches(id) ON DELETE SET NULL,
    reason_code TEXT NOT NULL CHECK (reason_code IN ('TOXIC_BEHAVIOR', 'GRIEFING', 'CHEATING', 'VOICE_ABUSE', 'INAPPROPRIATE_NAME', 'OTHER')),
    details TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'PENDING_REVIEW' CHECK (status IN ('PENDING_REVIEW', 'REVIEWED', 'DISMISSED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (reporter_user_id <> reported_user_id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_player_reports_unique_per_match
    ON public.player_reports(reporter_user_id, reported_user_id, match_id)
    WHERE match_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_player_reports_reported_created
    ON public.player_reports(reported_user_id, created_at DESC);

-- 5. Team-Only Voice Communication Schema (Duo & Squad)
CREATE TABLE IF NOT EXISTS public.voice_rooms (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID REFERENCES public.campaign_matches(id) ON DELETE CASCADE,
    team_id UUID REFERENCES public.player_teams(id) ON DELETE CASCADE,
    room_scope TEXT NOT NULL CHECK (room_scope IN ('DUO', 'SQUAD')),
    status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CLOSED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    closed_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_voice_rooms_active_match
    ON public.voice_rooms(match_id)
    WHERE match_id IS NOT NULL AND status = 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS idx_voice_rooms_active_team
    ON public.voice_rooms(team_id)
    WHERE team_id IS NOT NULL AND status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS public.voice_room_participants (
    room_id UUID NOT NULL REFERENCES public.voice_rooms(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    player_number INTEGER NOT NULL DEFAULT 1 CHECK (player_number BETWEEN 1 AND 4),
    mic_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    connection_state TEXT NOT NULL DEFAULT 'DISCONNECTED'
        CHECK (connection_state IN ('CONNECTING', 'CONNECTED', 'MUTED', 'DISCONNECTED')),
    is_speaking BOOLEAN NOT NULL DEFAULT FALSE,
    audio_route TEXT NOT NULL DEFAULT 'SPEAKER'
        CHECK (audio_route IN ('SPEAKER', 'EARPIECE', 'BLUETOOTH')),
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    left_at TIMESTAMPTZ,
    PRIMARY KEY (room_id, user_id)
);

-- Symmetric Pairwise Bidirectional Mute Table:
-- If user_a mutes user_b, row (LEAST(a,b), GREATEST(a,b)) blocks A<->B audio & signaling
-- in BOTH directions while leaving other teammates (e.g. C<->B) completely unaffected.
CREATE TABLE IF NOT EXISTS public.voice_pairwise_mutes (
    room_id UUID NOT NULL REFERENCES public.voice_rooms(id) ON DELETE CASCADE,
    user_low_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    user_high_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    initiated_by_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    muted BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (user_low_id < user_high_id),
    PRIMARY KEY (room_id, user_low_id, user_high_id)
);

CREATE TABLE IF NOT EXISTS public.voice_signaling_messages (
    id BIGSERIAL PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES public.voice_rooms(id) ON DELETE CASCADE,
    sender_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    target_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    signal_type TEXT NOT NULL CHECK (signal_type IN ('OFFER', 'ANSWER', 'ICE_CANDIDATE', 'MUTE_SYNC', 'BYE')),
    payload_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    consumed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_voice_signaling_target_unconsumed
    ON public.voice_signaling_messages(room_id, target_user_id, id)
    WHERE consumed_at IS NULL;

-- ============================================================================
-- Helper: Compute Server-Validated Max Hearts (3 default, 4-5 only if upgraded)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_get_player_validated_max_hearts(p_user_id UUID)
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_char_level INTEGER := 1;
    v_hearts INTEGER := 3;
BEGIN
    SELECT COALESCE(pc.character_level, 1)
    INTO v_char_level
    FROM public.player_progress pp
    LEFT JOIN public.player_characters pc
        ON pc.user_id = pp.user_id
       AND pc.character_id = pp.equipped_character_id
    WHERE pp.user_id = p_user_id;

    v_char_level := GREATEST(1, COALESCE(v_char_level, 1));
    v_hearts := CASE
        WHEN v_char_level >= 5 THEN 5
        WHEN v_char_level >= 4 THEN 4
        ELSE 3
    END;
    RETURN LEAST(5, GREATEST(3, v_hearts));
END;
$$;

-- Trigger: When campaign_matches transitions to ACTIVE, stamp player_number (1..4) and server-validated hearts
CREATE OR REPLACE FUNCTION public.fn_init_stage4_match_participants()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_rec RECORD;
    v_idx INTEGER := 1;
    v_max_h INTEGER;
BEGIN
    IF NEW.status = 'ACTIVE' AND (OLD.status IS DISTINCT FROM 'ACTIVE') THEN
        FOR v_rec IN
            SELECT user_id
            FROM public.campaign_match_participants
            WHERE match_id = NEW.id
            ORDER BY CASE WHEN role = 'LEADER' THEN 0 ELSE 1 END, joined_at ASC
        LOOP
            v_max_h := public.fn_get_player_validated_max_hearts(v_rec.user_id);
            UPDATE public.campaign_match_participants
            SET player_number = LEAST(4, v_idx),
                connection_status = 'CONNECTED',
                max_hearts = v_max_h,
                hearts_remaining = v_max_h,
                life_state = 'ALIVE',
                explicit_leave = FALSE,
                reconnect_allowed = TRUE,
                protected_until = NULL,
                disconnect_grace_expires_at = NULL
            WHERE match_id = NEW.id
              AND user_id = v_rec.user_id;
            v_idx := v_idx + 1;
        END LOOP;

        UPDATE public.campaign_matches
        SET round_status = 'ACTIVE'
        WHERE id = NEW.id;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_init_stage4_match_participants ON public.campaign_matches;
CREATE TRIGGER trg_init_stage4_match_participants
    AFTER UPDATE OF status ON public.campaign_matches
    FOR EACH ROW EXECUTE FUNCTION public.fn_init_stage4_match_participants();

-- ============================================================================
-- Helper: Atomically evaluate & finalize round if zero active alive teammates remain
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_try_finalize_match_round_locked(
    p_match_id UUID,
    p_outcome TEXT,
    p_reason TEXT,
    p_end_tick BIGINT DEFAULT 0
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_alive_count INTEGER := 0;
    v_elim_count INTEGER := 0;
    v_inserted BOOLEAN := FALSE;
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('round_ended', false, 'already_ended', false);
    END IF;

    SELECT
        COUNT(*) FILTER (WHERE life_state = 'ALIVE' AND hearts_remaining > 0 AND explicit_leave = FALSE),
        COUNT(*) FILTER (WHERE life_state IN ('ELIMINATED', 'SPECTATOR') OR hearts_remaining <= 0)
    INTO v_alive_count, v_elim_count
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id;

    IF v_alive_count > 0 AND p_outcome <> 'VICTORY' THEN
        RETURN jsonb_build_object(
            'round_ended', false,
            'already_ended', false,
            'active_survivors_count', v_alive_count
        );
    END IF;

    INSERT INTO public.campaign_match_round_results (
        match_id,
        outcome,
        ended_at,
        active_survivors_count,
        eliminated_count,
        end_server_tick
    ) VALUES (
        p_match_id,
        p_outcome,
        NOW(),
        v_alive_count,
        v_elim_count,
        GREATEST(COALESCE(p_end_tick, 0), v_match.server_tick)
    )
    ON CONFLICT (match_id) DO NOTHING;

    GET DIAGNOSTICS v_inserted = ROW_COUNT;

    IF v_inserted THEN
        UPDATE public.campaign_matches
        SET status = 'COMPLETED',
            round_status = 'ROUND_ENDED',
            round_ended_at = NOW(),
            round_end_reason = p_reason,
            completed_at = COALESCE(completed_at, NOW()),
            server_tick = GREATEST(server_tick, COALESCE(p_end_tick, 0)),
            updated_at = NOW()
        WHERE id = p_match_id;

        UPDATE public.campaign_match_participants
        SET is_active_assignment = FALSE,
            reconnect_allowed = FALSE
        WHERE match_id = p_match_id;

        IF v_match.team_id IS NOT NULL THEN
            UPDATE public.player_teams
            SET status = 'OPEN',
                active_match_id = NULL,
                updated_at = NOW()
            WHERE id = v_match.team_id;
        END IF;

        -- Close voice room when match ends
        UPDATE public.voice_rooms
        SET status = 'CLOSED',
            closed_at = NOW()
        WHERE match_id = p_match_id AND status = 'ACTIVE';

        UPDATE public.voice_room_participants vrp
        SET connection_state = 'DISCONNECTED',
            mic_enabled = FALSE,
            is_speaking = FALSE,
            left_at = COALESCE(left_at, NOW())
        FROM public.voice_rooms vr
        WHERE vr.id = vrp.room_id AND vr.match_id = p_match_id;
    END IF;

    RETURN jsonb_build_object(
        'round_ended', true,
        'newly_ended', v_inserted,
        'outcome', p_outcome,
        'active_survivors_count', v_alive_count,
        'eliminated_count', v_elim_count
    );
END;
$$;

-- ============================================================================
-- RPC 1 (F24 & F27): Explicit Leave Match (Idempotent, Never Auto-Reconnects)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_match_explicit_leave(
    p_user_id UUID,
    p_match_id UUID,
    p_client_tick BIGINT DEFAULT 0
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_part public.campaign_match_participants%ROWTYPE;
    v_round_res JSONB := '{}'::jsonb;
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Match not found');
    END IF;

    SELECT * INTO v_part
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND user_id = p_user_id
    FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Player is not in this match');
    END IF;

    -- Idempotent: repeated leave returns clean success without corrupting round state
    IF v_part.explicit_leave AND v_part.connection_status = 'LEFT' THEN
        RETURN jsonb_build_object(
            'ok', true,
            'idempotent', true,
            'match_id', p_match_id,
            'user_id', p_user_id,
            'explicit_leave', true,
            'reconnect_allowed', false
        );
    END IF;

    UPDATE public.campaign_match_participants
    SET explicit_leave = TRUE,
        reconnect_allowed = FALSE,
        connection_status = 'LEFT',
        life_state = 'LEFT',
        is_active_assignment = FALSE,
        protected_until = NULL,
        disconnect_grace_expires_at = NULL,
        left_at = NOW(),
        last_server_tick = GREATEST(last_server_tick, COALESCE(p_client_tick, 0))
    WHERE match_id = p_match_id AND user_id = p_user_id;

    -- Disconnect from match voice room immediately
    UPDATE public.voice_room_participants vrp
    SET connection_state = 'DISCONNECTED',
        mic_enabled = FALSE,
        is_speaking = FALSE,
        left_at = COALESCE(left_at, NOW()),
        updated_at = NOW()
    FROM public.voice_rooms vr
    WHERE vr.id = vrp.room_id
      AND vr.match_id = p_match_id
      AND vrp.user_id = p_user_id;

    -- Auto-switch any spectator who was watching the leaving player
    UPDATE public.campaign_match_participants
    SET spectating_target_user_id = (
        SELECT cmp2.user_id
        FROM public.campaign_match_participants cmp2
        WHERE cmp2.match_id = p_match_id
          AND cmp2.life_state = 'ALIVE'
          AND cmp2.hearts_remaining > 0
          AND cmp2.explicit_leave = FALSE
        ORDER BY cmp2.player_number ASC
        LIMIT 1
    )
    WHERE match_id = p_match_id
      AND spectating_target_user_id = p_user_id;

    v_round_res := public.fn_try_finalize_match_round_locked(
        p_match_id,
        'ALL_LEFT',
        'ALL_PLAYERS_LEFT_OR_ELIMINATED',
        p_client_tick
    );

    RETURN jsonb_build_object(
        'ok', true,
        'idempotent', false,
        'match_id', p_match_id,
        'user_id', p_user_id,
        'explicit_leave', true,
        'reconnect_allowed', false,
        'round_result', v_round_res
    );
END;
$$;

-- ============================================================================
-- RPC 2 (F25 & F27): Mark Unexpected Disconnect with Server Grace Protection
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_match_unexpected_disconnect(
    p_user_id UUID,
    p_match_id UUID,
    p_client_tick BIGINT DEFAULT 0
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_part public.campaign_match_participants%ROWTYPE;
    v_protected_until TIMESTAMPTZ;
    v_window_expires TIMESTAMPTZ;
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Match not found');
    END IF;
    IF v_match.status <> 'ACTIVE' OR v_match.round_status <> 'ACTIVE' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_ALREADY_ENDED', 'message', 'Match has already ended');
    END IF;

    SELECT * INTO v_part
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND user_id = p_user_id
    FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Player is not in this match');
    END IF;

    IF v_part.explicit_leave OR NOT v_part.reconnect_allowed THEN
        RETURN jsonb_build_object('ok', false, 'code', 'EXPLICIT_LEAVE_NO_RECONNECT', 'message', 'Player explicitly left match');
    END IF;

    v_protected_until := NOW() + make_interval(secs => v_match.reconnect_grace_seconds);
    v_window_expires := NOW() + make_interval(secs => v_match.reconnect_window_seconds);

    UPDATE public.campaign_match_participants
    SET connection_status = 'DISCONNECTED',
        disconnected_at = NOW(),
        protected_until = v_protected_until,
        disconnect_grace_expires_at = v_window_expires,
        last_server_tick = GREATEST(last_server_tick, COALESCE(p_client_tick, 0))
    WHERE match_id = p_match_id AND user_id = p_user_id;

    UPDATE public.voice_room_participants vrp
    SET connection_state = 'DISCONNECTED',
        is_speaking = FALSE,
        updated_at = NOW()
    FROM public.voice_rooms vr
    WHERE vr.id = vrp.room_id AND vr.match_id = p_match_id AND vrp.user_id = p_user_id;

    -- Auto-reassign any spectator watching the disconnected teammate to an active connected teammate
    UPDATE public.campaign_match_participants
    SET spectating_target_user_id = (
        SELECT cmp2.user_id
        FROM public.campaign_match_participants cmp2
        WHERE cmp2.match_id = p_match_id
          AND cmp2.user_id <> p_user_id
          AND cmp2.life_state = 'ALIVE'
          AND cmp2.hearts_remaining > 0
          AND cmp2.connection_status = 'CONNECTED'
        ORDER BY cmp2.player_number ASC
        LIMIT 1
    )
    WHERE match_id = p_match_id
      AND spectating_target_user_id = p_user_id;

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', p_match_id,
        'user_id', p_user_id,
        'connection_status', 'DISCONNECTED',
        'reconnect_allowed', true,
        'ai_takeover', false,
        'protected_until', v_protected_until,
        'disconnect_grace_expires_at', v_window_expires
    );
END;
$$;

-- ============================================================================
-- RPC 3 (F25 & F26): Attempt Reconnect & Restore Authoritative Match State
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_match_attempt_reconnect(
    p_user_id UUID,
    p_match_id UUID,
    p_reconnect_token TEXT DEFAULT NULL,
    p_last_client_tick BIGINT DEFAULT 0
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_part public.campaign_match_participants%ROWTYPE;
    v_restored_life_state TEXT;
    v_spec_target UUID;
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Match not found');
    END IF;

    IF v_match.status <> 'ACTIVE' OR v_match.round_status <> 'ACTIVE' THEN
        RETURN jsonb_build_object(
            'ok', false,
            'code', 'MATCH_ALREADY_ENDED',
            'message', 'This campaign match has already ended'
        );
    END IF;

    SELECT * INTO v_part
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND user_id = p_user_id
    FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Player is not assigned to this match');
    END IF;

    IF v_part.explicit_leave OR NOT v_part.reconnect_allowed THEN
        RETURN jsonb_build_object(
            'ok', false,
            'code', 'EXPLICIT_LEAVE_NO_RECONNECT',
            'message', 'Cannot reconnect after leaving the match explicitly'
        );
    END IF;

    IF p_reconnect_token IS NOT NULL AND TRIM(p_reconnect_token) <> '' AND v_part.reconnect_token <> TRIM(p_reconnect_token) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_RECONNECT_TOKEN', 'message', 'Stale or invalid reconnect token');
    END IF;

    IF v_part.disconnect_grace_expires_at IS NOT NULL AND NOW() > v_part.disconnect_grace_expires_at THEN
        -- Grace expired: apply server expiry policy (forfeit active life -> spectator)
        UPDATE public.campaign_match_participants
        SET life_state = 'SPECTATOR',
            hearts_remaining = 0,
            eliminated_at = COALESCE(eliminated_at, NOW()),
            connection_status = 'CONNECTED',
            protected_until = NULL,
            reconnected_at = NOW()
        WHERE match_id = p_match_id AND user_id = p_user_id;
        v_restored_life_state := 'SPECTATOR';
    ELSE
        -- Eliminated players MUST reconnect ONLY as SPECTATOR, never into active gameplay
        v_restored_life_state := CASE
            WHEN v_part.life_state IN ('ELIMINATED', 'SPECTATOR') OR v_part.hearts_remaining <= 0 THEN 'SPECTATOR'
            ELSE 'ALIVE'
        END;
    END IF;

    v_spec_target := v_part.spectating_target_user_id;
    IF v_restored_life_state = 'SPECTATOR' THEN
        SELECT cmp2.user_id INTO v_spec_target
        FROM public.campaign_match_participants cmp2
        WHERE cmp2.match_id = p_match_id
          AND cmp2.user_id <> p_user_id
          AND cmp2.life_state = 'ALIVE'
          AND cmp2.hearts_remaining > 0
          AND cmp2.explicit_leave = FALSE
          AND (cmp2.user_id = v_part.spectating_target_user_id OR v_part.spectating_target_user_id IS NULL)
        ORDER BY cmp2.player_number ASC
        LIMIT 1;
    END IF;

    UPDATE public.campaign_match_participants
    SET connection_status = 'CONNECTED',
        life_state = v_restored_life_state,
        is_active_assignment = TRUE,
        protected_until = NULL,
        disconnect_grace_expires_at = NULL,
        reconnected_at = NOW(),
        spectating_target_user_id = v_spec_target,
        reconnect_token_version = reconnect_token_version + 1
    WHERE match_id = p_match_id AND user_id = p_user_id
    RETURNING * INTO v_part;

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', p_match_id,
        'user_id', p_user_id,
        'stale_client_rejected', COALESCE(p_last_client_tick, 0) < v_part.last_server_tick,
        'authoritative_state', jsonb_build_object(
            'match_id', v_match.id,
            'user_id', v_part.user_id,
            'player_number', v_part.player_number,
            'level_id', v_match.level_id,
            'level_number', v_match.level_number,
            'team_mode', v_match.team_mode,
            'pos_x', v_part.pos_x,
            'pos_y', v_part.pos_y,
            'checkpoint_id', COALESCE(v_part.checkpoint_id, v_match.checkpoint_id),
            'hearts_remaining', v_part.hearts_remaining,
            'max_hearts', v_part.max_hearts,
            'life_state', v_part.life_state,
            'items_json', v_part.items_json,
            'objective_progress_json', v_match.objective_progress_json,
            'world_state_json', v_match.world_state_json,
            'server_tick', GREATEST(v_match.server_tick, v_part.last_server_tick),
            'spectating_target_user_id', v_part.spectating_target_user_id,
            'reconnect_token', v_part.reconnect_token,
            'reconnect_token_version', v_part.reconnect_token_version
        )
    );
END;
$$;

-- ============================================================================
-- RPC 4 (F28, F29, F30, F32): Authoritative Heart Loss, Elimination & Round End
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_match_report_heart_change(
    p_user_id UUID,
    p_match_id UUID,
    p_delta INTEGER,
    p_pos_x DOUBLE PRECISION DEFAULT NULL,
    p_pos_y DOUBLE PRECISION DEFAULT NULL,
    p_checkpoint_id TEXT DEFAULT NULL,
    p_client_tick BIGINT DEFAULT 0,
    p_items_json JSONB DEFAULT NULL,
    p_objective_progress_json JSONB DEFAULT NULL,
    p_world_state_json JSONB DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.campaign_matches%ROWTYPE;
    v_part public.campaign_match_participants%ROWTYPE;
    v_next_hearts INTEGER;
    v_next_life_state TEXT;
    v_spec_target UUID := NULL;
    v_round_res JSONB := '{}'::jsonb;
BEGIN
    SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Match not found');
    END IF;
    IF v_match.status <> 'ACTIVE' OR v_match.round_status <> 'ACTIVE' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_ALREADY_ENDED', 'message', 'Match has already ended');
    END IF;

    SELECT * INTO v_part
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND user_id = p_user_id
    FOR UPDATE;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Not a participant');
    END IF;

    -- F32: Reject spectators trying to mutate gameplay state
    IF v_part.life_state IN ('ELIMINATED', 'SPECTATOR', 'LEFT') OR v_part.explicit_leave THEN
        RETURN jsonb_build_object('ok', false, 'code', 'SPECTATOR_ACTION_FORBIDDEN', 'message', 'Eliminated or left players cannot perform gameplay actions');
    END IF;

    -- F27: Protect disconnected player inside server grace window against unfair vulnerability
    IF v_part.connection_status = 'DISCONNECTED' AND v_part.protected_until IS NOT NULL AND NOW() <= v_part.protected_until THEN
        RETURN jsonb_build_object(
            'ok', false,
            'code', 'DISCONNECT_PROTECTION_ACTIVE',
            'message', 'Player is protected inside disconnect grace window',
            'hearts_remaining', v_part.hearts_remaining
        );
    END IF;

    -- F26: Reject stale client tick state overwrites
    IF COALESCE(p_client_tick, 0) < v_part.last_server_tick THEN
        RETURN jsonb_build_object('ok', false, 'code', 'STALE_CLIENT_STATE', 'message', 'Stale client state rejected');
    END IF;

    -- F28: Server validates every heart change; never allow auto-restore/exceed max_hearts
    IF p_delta > 0 THEN
        RETURN jsonb_build_object('ok', false, 'code', 'HEART_AUTO_RESTORE_FORBIDDEN', 'message', 'Hearts cannot auto-restore without authoritative mechanic');
    END IF;

    v_next_hearts := GREATEST(0, LEAST(v_part.max_hearts, v_part.hearts_remaining + LEAST(0, GREATEST(-1, COALESCE(p_delta, 0)))));
    IF v_next_hearts <= 0 THEN
        v_next_life_state := 'SPECTATOR';
        SELECT cmp2.user_id INTO v_spec_target
        FROM public.campaign_match_participants cmp2
        WHERE cmp2.match_id = p_match_id
          AND cmp2.user_id <> p_user_id
          AND cmp2.life_state = 'ALIVE'
          AND cmp2.hearts_remaining > 0
          AND cmp2.explicit_leave = FALSE
        ORDER BY cmp2.player_number ASC
        LIMIT 1;
    ELSE
        v_next_life_state := 'ALIVE';
    END IF;

    UPDATE public.campaign_match_participants
    SET hearts_remaining = v_next_hearts,
        life_state = v_next_life_state,
        eliminated_at = CASE WHEN v_next_hearts = 0 THEN COALESCE(eliminated_at, NOW()) ELSE eliminated_at END,
        spectating_target_user_id = CASE WHEN v_next_hearts = 0 THEN v_spec_target ELSE spectating_target_user_id END,
        pos_x = COALESCE(p_pos_x, pos_x),
        pos_y = COALESCE(p_pos_y, pos_y),
        checkpoint_id = COALESCE(NULLIF(TRIM(p_checkpoint_id), ''), checkpoint_id),
        items_json = COALESCE(p_items_json, items_json),
        last_server_tick = GREATEST(last_server_tick, COALESCE(p_client_tick, 0))
    WHERE match_id = p_match_id AND user_id = p_user_id;

    UPDATE public.campaign_matches
    SET server_tick = GREATEST(server_tick, COALESCE(p_client_tick, 0)),
        checkpoint_id = COALESCE(NULLIF(TRIM(p_checkpoint_id), ''), checkpoint_id),
        objective_progress_json = COALESCE(p_objective_progress_json, objective_progress_json),
        world_state_json = COALESCE(p_world_state_json, world_state_json),
        updated_at = NOW()
    WHERE id = p_match_id;

    -- Auto-switch spectators if the newly eliminated player was being watched
    IF v_next_hearts = 0 THEN
        UPDATE public.campaign_match_participants
        SET spectating_target_user_id = v_spec_target
        WHERE match_id = p_match_id
          AND user_id <> p_user_id
          AND spectating_target_user_id = p_user_id;
    END IF;

    -- F30: Round ends ONLY when final active alive teammate dies (idempotent on simultaneous deaths)
    v_round_res := public.fn_try_finalize_match_round_locked(
        p_match_id,
        'DEFEAT_ALL_ELIMINATED',
        'LAST_ACTIVE_TEAMMATE_ELIMINATED',
        p_client_tick
    );

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', p_match_id,
        'user_id', p_user_id,
        'hearts_remaining', v_next_hearts,
        'max_hearts', v_part.max_hearts,
        'life_state', v_next_life_state,
        'spectating_target_user_id', v_spec_target,
        'round_result', v_round_res
    );
END;
$$;

-- ============================================================================
-- RPC 5 (F31 & F32): Spectator POV Switching & Mutation Rejection
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_match_switch_spectator_target(
    p_user_id UUID,
    p_match_id UUID,
    p_target_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller public.campaign_match_participants%ROWTYPE;
    v_target public.campaign_match_participants%ROWTYPE;
BEGIN
    SELECT * INTO v_caller
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND user_id = p_user_id
    FOR UPDATE;
    IF NOT FOUND OR v_caller.life_state NOT IN ('ELIMINATED', 'SPECTATOR') THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_A_SPECTATOR', 'message', 'Only eliminated/spectating players can switch spectator camera');
    END IF;

    SELECT * INTO v_target
    FROM public.campaign_match_participants
    WHERE match_id = p_match_id AND user_id = p_target_user_id;
    IF NOT FOUND OR v_target.life_state <> 'ALIVE' OR v_target.hearts_remaining <= 0 OR v_target.explicit_leave THEN
        RETURN jsonb_build_object('ok', false, 'code', 'SPECTATOR_TARGET_UNAVAILABLE', 'message', 'Selected teammate is no longer active');
    END IF;

    UPDATE public.campaign_match_participants
    SET spectating_target_user_id = p_target_user_id
    WHERE match_id = p_match_id AND user_id = p_user_id;

    RETURN jsonb_build_object(
        'ok', true,
        'match_id', p_match_id,
        'spectating_target_user_id', p_target_user_id
    );
END;
$$;

-- ============================================================================
-- RPC 6 (F33): Persisted Spectator Player Report (Moderation Queue Only)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_submit_player_report(
    p_reporter_id UUID,
    p_reported_id UUID,
    p_match_id UUID,
    p_reason_code TEXT,
    p_details TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_clean_reason TEXT := UPPER(TRIM(COALESCE(p_reason_code, 'TOXIC_BEHAVIOR')));
    v_clean_details TEXT := LEFT(TRIM(COALESCE(p_details, '')), 400);
    v_report_id UUID;
BEGIN
    IF p_reporter_id IS NULL OR p_reported_id IS NULL OR p_reporter_id = p_reported_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_REPORT_TARGET', 'message', 'Cannot report yourself or invalid player');
    END IF;

    IF v_clean_reason NOT IN ('TOXIC_BEHAVIOR', 'GRIEFING', 'CHEATING', 'VOICE_ABUSE', 'INAPPROPRIATE_NAME', 'OTHER') THEN
        v_clean_reason := 'OTHER';
    END IF;

    IF p_match_id IS NOT NULL AND EXISTS (
        SELECT 1 FROM public.player_reports
        WHERE reporter_user_id = p_reporter_id AND reported_user_id = p_reported_id AND match_id = p_match_id
    ) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'ALREADY_REPORTED_IN_MATCH', 'message', 'You have already reported this player for this match');
    END IF;

    INSERT INTO public.player_reports (
        reporter_user_id,
        reported_user_id,
        match_id,
        reason_code,
        details
    ) VALUES (
        p_reporter_id,
        p_reported_id,
        p_match_id,
        v_clean_reason,
        v_clean_details
    )
    RETURNING id INTO v_report_id;

    RETURN jsonb_build_object(
        'ok', true,
        'report_id', v_report_id,
        'status', 'PENDING_REVIEW',
        'message', 'Report submitted for moderation review'
    );
END;
$$;

-- ============================================================================
-- RPC 7 (F34-F39): Team-Only Voice Room & Pairwise Bidirectional Mute
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_voice_ensure_room(
    p_user_id UUID,
    p_match_id UUID DEFAULT NULL,
    p_team_id UUID DEFAULT NULL,
    p_mic_enabled BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_room public.voice_rooms%ROWTYPE;
    v_match public.campaign_matches%ROWTYPE;
    v_team public.player_teams%ROWTYPE;
    v_scope TEXT;
    v_pnum INTEGER := 1;
    v_rec RECORD;
BEGIN
    IF p_match_id IS NOT NULL THEN
        SELECT * INTO v_match FROM public.campaign_matches WHERE id = p_match_id;
        IF NOT FOUND THEN
            RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'Match not found');
        END IF;
        IF NOT EXISTS (
            SELECT 1 FROM public.campaign_match_participants
            WHERE match_id = p_match_id AND user_id = p_user_id AND explicit_leave = FALSE
        ) THEN
            RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Only active match participants can access match voice');
        END IF;
        IF v_match.team_mode = 'SOLO' THEN
            RETURN jsonb_build_object('ok', false, 'code', 'VOICE_TEAM_MODE_ONLY', 'message', 'Team voice chat is available in Duo and Squad modes');
        END IF;
        v_scope := v_match.team_mode;

        SELECT * INTO v_room FROM public.voice_rooms WHERE match_id = p_match_id AND status = 'ACTIVE' FOR UPDATE;
        IF NOT FOUND THEN
            INSERT INTO public.voice_rooms (match_id, team_id, room_scope, status)
            VALUES (p_match_id, v_match.team_id, v_scope, 'ACTIVE')
            RETURNING * INTO v_room;
        END IF;

        FOR v_rec IN
            SELECT user_id, player_number
            FROM public.campaign_match_participants
            WHERE match_id = p_match_id AND explicit_leave = FALSE
            ORDER BY player_number ASC
        LOOP
            INSERT INTO public.voice_room_participants (room_id, user_id, player_number, mic_enabled, connection_state)
            VALUES (
                v_room.id,
                v_rec.user_id,
                v_rec.player_number,
                CASE WHEN v_rec.user_id = p_user_id THEN COALESCE(p_mic_enabled, FALSE) ELSE FALSE END,
                CASE WHEN v_rec.user_id = p_user_id THEN CASE WHEN p_mic_enabled THEN 'CONNECTING' ELSE 'MUTED' END ELSE 'DISCONNECTED' END
            )
            ON CONFLICT (room_id, user_id) DO UPDATE SET
                player_number = EXCLUDED.player_number,
                updated_at = NOW();
        END LOOP;
    ELSIF p_team_id IS NOT NULL THEN
        SELECT * INTO v_team FROM public.player_teams WHERE id = p_team_id;
        IF NOT FOUND OR NOT EXISTS (
            SELECT 1 FROM public.team_members WHERE team_id = p_team_id AND user_id = p_user_id
        ) THEN
            RETURN jsonb_build_object('ok', false, 'code', 'NOT_TEAM_MEMBER', 'message', 'Only team members can join team voice');
        END IF;
        IF v_team.team_mode = 'SOLO' THEN
            RETURN jsonb_build_object('ok', false, 'code', 'VOICE_TEAM_MODE_ONLY', 'message', 'Team voice chat is available in Duo and Squad modes');
        END IF;
        v_scope := v_team.team_mode;

        SELECT * INTO v_room FROM public.voice_rooms WHERE team_id = p_team_id AND status = 'ACTIVE' FOR UPDATE;
        IF NOT FOUND THEN
            INSERT INTO public.voice_rooms (match_id, team_id, room_scope, status)
            VALUES (NULL, p_team_id, v_scope, 'ACTIVE')
            RETURNING * INTO v_room;
        END IF;

        v_pnum := 1;
        FOR v_rec IN
            SELECT user_id
            FROM public.team_members
            WHERE team_id = p_team_id
            ORDER BY CASE WHEN user_id = v_team.leader_id THEN 0 ELSE 1 END, joined_at ASC
        LOOP
            INSERT INTO public.voice_room_participants (room_id, user_id, player_number, mic_enabled, connection_state)
            VALUES (
                v_room.id,
                v_rec.user_id,
                LEAST(4, v_pnum),
                CASE WHEN v_rec.user_id = p_user_id THEN COALESCE(p_mic_enabled, FALSE) ELSE FALSE END,
                CASE WHEN v_rec.user_id = p_user_id THEN CASE WHEN p_mic_enabled THEN 'CONNECTING' ELSE 'MUTED' END ELSE 'DISCONNECTED' END
            )
            ON CONFLICT (room_id, user_id) DO UPDATE SET
                player_number = LEAST(4, v_pnum),
                updated_at = NOW();
            v_pnum := v_pnum + 1;
        END LOOP;
    ELSE
        RETURN jsonb_build_object('ok', false, 'code', 'MISSING_VOICE_SCOPE', 'message', 'match_id or team_id required');
    END IF;

    RETURN jsonb_build_object(
        'ok', true,
        'room_id', v_room.id,
        'match_id', v_room.match_id,
        'team_id', v_room.team_id,
        'room_scope', v_room.room_scope
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.fn_voice_set_pairwise_mute(
    p_user_id UUID,
    p_room_id UUID,
    p_peer_user_id UUID,
    p_muted BOOLEAN
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_low UUID;
    v_high UUID;
    v_caller_in_room BOOLEAN;
    v_peer_in_room BOOLEAN;
BEGIN
    IF p_user_id IS NULL OR p_peer_user_id IS NULL OR p_user_id = p_peer_user_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_PAIRWISE_TARGET', 'message', 'Valid teammate user_id required');
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.voice_room_participants WHERE room_id = p_room_id AND user_id = p_user_id AND left_at IS NULL
    ) INTO v_caller_in_room;

    SELECT EXISTS (
        SELECT 1 FROM public.voice_room_participants WHERE room_id = p_room_id AND user_id = p_peer_user_id AND left_at IS NULL
    ) INTO v_peer_in_room;

    IF NOT v_caller_in_room OR NOT v_peer_in_room THEN
        RETURN jsonb_build_object('ok', false, 'code', 'VOICE_TEAM_ISOLATION_VIOLATION', 'message', 'Both players must belong to the same active team voice room');
    END IF;

    v_low := LEAST(p_user_id, p_peer_user_id);
    v_high := GREATEST(p_user_id, p_peer_user_id);

    INSERT INTO public.voice_pairwise_mutes (room_id, user_low_id, user_high_id, initiated_by_user_id, muted, updated_at)
    VALUES (p_room_id, v_low, v_high, p_user_id, COALESCE(p_muted, TRUE), NOW())
    ON CONFLICT (room_id, user_low_id, user_high_id) DO UPDATE SET
        initiated_by_user_id = EXCLUDED.initiated_by_user_id,
        muted = EXCLUDED.muted,
        updated_at = NOW();

    RETURN jsonb_build_object(
        'ok', true,
        'room_id', p_room_id,
        'user_low_id', v_low,
        'user_high_id', v_high,
        'muted', COALESCE(p_muted, TRUE),
        'bidirectional', true
    );
END;
$$;

-- ============================================================================
-- RLS & Privileges
-- ============================================================================
ALTER TABLE public.campaign_match_round_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.voice_rooms ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.voice_room_participants ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.voice_pairwise_mutes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.voice_signaling_messages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS round_results_read_participants ON public.campaign_match_round_results;
CREATE POLICY round_results_read_participants ON public.campaign_match_round_results
    FOR SELECT TO authenticated USING (public.fn_is_campaign_match_participant(match_id, auth.uid()));

DROP POLICY IF EXISTS player_reports_read_own ON public.player_reports;
CREATE POLICY player_reports_read_own ON public.player_reports
    FOR SELECT TO authenticated USING (reporter_user_id = auth.uid());

DROP POLICY IF EXISTS voice_rooms_read_member ON public.voice_rooms;
CREATE POLICY voice_rooms_read_member ON public.voice_rooms
    FOR SELECT TO authenticated USING (
        EXISTS (
            SELECT 1 FROM public.voice_room_participants vrp
            WHERE vrp.room_id = id AND vrp.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS voice_participants_read_room ON public.voice_room_participants;
CREATE POLICY voice_participants_read_room ON public.voice_room_participants
    FOR SELECT TO authenticated USING (
        EXISTS (
            SELECT 1 FROM public.voice_room_participants self_vrp
            WHERE self_vrp.room_id = room_id AND self_vrp.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS voice_mutes_read_own_pair ON public.voice_pairwise_mutes;
CREATE POLICY voice_mutes_read_own_pair ON public.voice_pairwise_mutes
    FOR SELECT TO authenticated USING (user_low_id = auth.uid() OR user_high_id = auth.uid());

DROP POLICY IF EXISTS voice_signals_read_target ON public.voice_signaling_messages;
CREATE POLICY voice_signals_read_target ON public.voice_signaling_messages
    FOR SELECT TO authenticated USING (target_user_id = auth.uid());

GRANT ALL PRIVILEGES ON TABLE
    public.campaign_match_round_results,
    public.player_reports,
    public.voice_rooms,
    public.voice_room_participants,
    public.voice_pairwise_mutes,
    public.voice_signaling_messages
TO service_role;

GRANT SELECT ON TABLE
    public.campaign_match_round_results,
    public.player_reports,
    public.voice_rooms,
    public.voice_room_participants,
    public.voice_pairwise_mutes,
    public.voice_signaling_messages
TO authenticated;

REVOKE EXECUTE ON FUNCTION
    public.fn_get_player_validated_max_hearts(UUID),
    public.fn_try_finalize_match_round_locked(UUID, TEXT, TEXT, BIGINT),
    public.fn_match_explicit_leave(UUID, UUID, BIGINT),
    public.fn_match_unexpected_disconnect(UUID, UUID, BIGINT),
    public.fn_match_attempt_reconnect(UUID, UUID, TEXT, BIGINT),
    public.fn_match_report_heart_change(UUID, UUID, INTEGER, DOUBLE PRECISION, DOUBLE PRECISION, TEXT, BIGINT, JSONB, JSONB, JSONB),
    public.fn_match_switch_spectator_target(UUID, UUID, UUID),
    public.fn_submit_player_report(UUID, UUID, UUID, TEXT, TEXT),
    public.fn_voice_ensure_room(UUID, UUID, UUID, BOOLEAN),
    public.fn_voice_set_pairwise_mute(UUID, UUID, UUID, BOOLEAN)
FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION
    public.fn_get_player_validated_max_hearts(UUID),
    public.fn_try_finalize_match_round_locked(UUID, TEXT, TEXT, BIGINT),
    public.fn_match_explicit_leave(UUID, UUID, BIGINT),
    public.fn_match_unexpected_disconnect(UUID, UUID, BIGINT),
    public.fn_match_attempt_reconnect(UUID, UUID, TEXT, BIGINT),
    public.fn_match_report_heart_change(UUID, UUID, INTEGER, DOUBLE PRECISION, DOUBLE PRECISION, TEXT, BIGINT, JSONB, JSONB, JSONB),
    public.fn_match_switch_spectator_target(UUID, UUID, UUID),
    public.fn_submit_player_report(UUID, UUID, UUID, TEXT, TEXT),
    public.fn_voice_ensure_room(UUID, UUID, UUID, BOOLEAN),
    public.fn_voice_set_pairwise_mute(UUID, UUID, UUID, BOOLEAN)
TO service_role;
