-- ============================================================================
-- Migration 0018: Production Audit Fixes — Schema Alignment, Activity XP
--                 Idempotency Fix & Stage 5 Security / Least-Privilege Hardening
-- ============================================================================

-- 1. Fix Stage 4 helper fn_get_player_validated_max_hearts:
--    equipped_character_id lives on public.player_equipment (not player_progress).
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
    FROM public.player_equipment pe
    LEFT JOIN public.player_characters pc
        ON pc.user_id = pe.user_id
       AND pc.character_id = pe.equipped_character_id
    WHERE pe.user_id = p_user_id;

    v_char_level := GREATEST(1, COALESCE(v_char_level, 1));
    v_hearts := CASE
        WHEN v_char_level >= 5 THEN 5
        WHEN v_char_level >= 4 THEN 4
        ELSE 3
    END;
    RETURN LEAST(5, GREATEST(3, v_hearts));
END;
$$;

-- 2. Fix Stage 5 fn_stage5_validate_and_grant_activity_xp idempotency key collision:
--    Include cumulative session ledger count and XP sum so equal deltas across
--    distinct heartbeat submissions in the same session never collide.
CREATE OR REPLACE FUNCTION public.fn_stage5_validate_and_grant_activity_xp(
    p_user_id UUID,
    p_session_key TEXT,
    p_mode_kind TEXT,
    p_level_id TEXT DEFAULT NULL,
    p_pvp_match_id UUID DEFAULT NULL,
    p_campaign_match_id UUID DEFAULT NULL,
    p_max_forward_x DOUBLE PRECISION DEFAULT 0.0,
    p_enemy_basic_ids TEXT[] DEFAULT ARRAY[]::TEXT[],
    p_enemy_elite_ids TEXT[] DEFAULT ARRAY[]::TEXT[],
    p_boss_ids TEXT[] DEFAULT ARRAY[]::TEXT[],
    p_coin_ids TEXT[] DEFAULT ARRAY[]::TEXT[],
    p_objective_ids TEXT[] DEFAULT ARRAY[]::TEXT[],
    p_secret_ids TEXT[] DEFAULT ARRAY[]::TEXT[],
    p_puzzle_ids TEXT[] DEFAULT ARRAY[]::TEXT[],
    p_idle_seconds INTEGER DEFAULT 0,
    p_meaningful_actions INTEGER DEFAULT 0,
    p_distinct_input_kinds INTEGER DEFAULT 0,
    p_max_consecutive_same_input INTEGER DEFAULT 0,
    p_is_spectator BOOLEAN DEFAULT FALSE,
    p_is_losing_team BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_cfg JSONB := '{}'::jsonb;
    v_clean_session TEXT := LEFT(TRIM(COALESCE(p_session_key, '')), 120);
    v_mode TEXT := UPPER(TRIM(COALESCE(p_mode_kind, 'CAMPAIGN')));
    v_tel public.match_activity_telemetry%ROWTYPE;

    v_chunk_px DOUBLE PRECISION := 120.0;
    v_max_chunks INTEGER := 60;
    v_afk_threshold INTEGER := 35;
    v_min_disp DOUBLE PRECISION := 48.0;
    v_spam_limit INTEGER := 24;
    v_min_inputs_for_spam INTEGER := 2;
    v_losing_factor_bps INTEGER := 10000;

    v_is_afk BOOLEAN := FALSE;
    v_afk_reason TEXT := NULL;

    v_prev_max_x DOUBLE PRECISION := 0.0;
    v_new_max_x DOUBLE PRECISION := 0.0;
    v_total_chunks INTEGER := 0;
    v_delta_chunks INTEGER := 0;

    v_rate_dist INTEGER := 4;
    v_rate_basic INTEGER := 6;
    v_rate_elite INTEGER := 18;
    v_rate_boss INTEGER := 60;
    v_rate_coin INTEGER := 2;
    v_rate_obj INTEGER := 12;
    v_rate_secret INTEGER := 25;
    v_rate_puzzle INTEGER := 20;

    v_xp_dist INTEGER := 0;
    v_xp_basic INTEGER := 0;
    v_xp_elite INTEGER := 0;
    v_xp_boss INTEGER := 0;
    v_xp_coin INTEGER := 0;
    v_xp_obj INTEGER := 0;
    v_xp_secret INTEGER := 0;
    v_xp_puzzle INTEGER := 0;
    v_total_raw_xp INTEGER := 0;
    v_final_xp INTEGER := 0;

    v_ledger_count BIGINT := 0;
    v_ledger_xp_sum BIGINT := 0;

    v_id TEXT;
    v_row_count INTEGER := 0;
    v_count INTEGER := 0;
    v_xp_res JSONB := NULL;
    v_cur_xp RECORD;
BEGIN
    IF v_clean_session = '' THEN
        RAISE EXCEPTION 'INVALID_SESSION_KEY';
    END IF;
    IF v_mode NOT IN ('CAMPAIGN', 'COOP', 'PVP') THEN
        RAISE EXCEPTION 'INVALID_MODE_KIND';
    END IF;

    -- Verify PvP match membership if PVP mode
    IF v_mode = 'PVP' AND p_pvp_match_id IS NOT NULL THEN
        IF NOT EXISTS (
            SELECT 1 FROM public.pvp_match_participants
            WHERE match_id = p_pvp_match_id AND user_id = p_user_id
        ) THEN
            RAISE EXCEPTION 'NOT_PVP_PARTICIPANT';
        END IF;
    END IF;

    SELECT COALESCE(value, '{}'::jsonb) INTO v_cfg
    FROM public.game_config WHERE key = 'stage5_progression_config';

    v_chunk_px := GREATEST(24.0, COALESCE((v_cfg->>'distance_chunk_px')::DOUBLE PRECISION, 120.0));
    v_max_chunks := GREATEST(1, COALESCE((v_cfg->>'max_distance_chunks_per_run')::INTEGER, 60));
    v_afk_threshold := GREATEST(10, COALESCE((v_cfg->>'afk_threshold_seconds')::INTEGER, 35));
    v_min_disp := GREATEST(16.0, COALESCE((v_cfg->>'min_meaningful_displacement_px')::DOUBLE PRECISION, 48.0));
    v_spam_limit := GREATEST(8, COALESCE((v_cfg->>'button_spam_repeat_limit')::INTEGER, 24));
    v_min_inputs_for_spam := GREATEST(1, COALESCE((v_cfg->>'min_input_diversity_for_spam_check')::INTEGER, 2));
    v_losing_factor_bps := LEAST(10000, GREATEST(0, COALESCE((v_cfg->>'losing_team_xp_factor_bps')::INTEGER, 10000)));

    -- Load configurable XP unit rates from xp_rules
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_forward_distance_unit' AND is_active), 4) INTO v_rate_dist;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_enemy_basic' AND is_active), 6) INTO v_rate_basic;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_enemy_elite' AND is_active), 18) INTO v_rate_elite;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_enemy_boss' AND is_active), 60) INTO v_rate_boss;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_coin_collect_unit' AND is_active), 2) INTO v_rate_coin;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_objective_complete' AND is_active), 12) INTO v_rate_obj;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_secret_discover' AND is_active), 25) INTO v_rate_secret;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'activity_puzzle_complete' AND is_active), 20) INTO v_rate_puzzle;

    -- Lock or insert telemetry row
    INSERT INTO public.match_activity_telemetry (
        user_id, session_key, mode_kind, level_id, pvp_match_id, campaign_match_id
    ) VALUES (
        p_user_id, v_clean_session, v_mode, p_level_id, p_pvp_match_id, p_campaign_match_id
    ) ON CONFLICT (user_id, session_key) DO NOTHING;

    SELECT * INTO v_tel
    FROM public.match_activity_telemetry
    WHERE user_id = p_user_id AND session_key = v_clean_session
    FOR UPDATE;

    v_prev_max_x := COALESCE(v_tel.max_forward_x, 0.0);
    v_new_max_x := GREATEST(v_prev_max_x, LEAST(100000.0, GREATEST(0.0, COALESCE(p_max_forward_x, 0.0))));

    -- Anti-AFK & Bot-Spam evaluation (explicitly exempt Spectators — Feature 42)
    IF COALESCE(p_is_spectator, FALSE) THEN
        v_is_afk := FALSE;
        v_afk_reason := NULL;
    ELSIF v_tel.is_afk_ineligible THEN
        v_is_afk := TRUE;
        v_afk_reason := COALESCE(v_tel.afk_reason, 'AFK_OR_FARM_FLAGGED');
    ELSIF COALESCE(p_idle_seconds, 0) >= v_afk_threshold THEN
        v_is_afk := TRUE;
        v_afk_reason := 'IDLE_TIMEOUT';
    ELSIF COALESCE(p_max_consecutive_same_input, 0) >= v_spam_limit
          AND COALESCE(p_distinct_input_kinds, 0) < v_min_inputs_for_spam
          AND v_new_max_x < v_min_disp THEN
        v_is_afk := TRUE;
        v_afk_reason := 'REPETITIVE_STATIONARY_INPUT_SPAM';
    END IF;

    -- Monotonic forward distance delta chunks
    v_total_chunks := LEAST(v_max_chunks, FLOOR(v_new_max_x / v_chunk_px)::INTEGER);
    v_delta_chunks := GREATEST(0, v_total_chunks - COALESCE(v_tel.credited_forward_chunks, 0));

    IF NOT v_is_afk THEN
        IF v_delta_chunks > 0 THEN
            v_xp_dist := v_delta_chunks * v_rate_dist;
            INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
            VALUES (p_user_id, v_clean_session, 'FORWARD_DISTANCE', 'dist_chunks:' || v_total_chunks::TEXT, v_xp_dist)
            ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
        END IF;

        v_count := 0;
        FOREACH v_id IN ARRAY COALESCE(p_enemy_basic_ids, ARRAY[]::TEXT[]) LOOP
            EXIT WHEN v_count >= COALESCE((v_cfg->>'max_basic_enemies_per_run')::INTEGER, 80);
            IF TRIM(COALESCE(v_id, '')) <> '' THEN
                INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
                VALUES (p_user_id, v_clean_session, 'ENEMY_BASIC', 'enemy_basic:' || TRIM(v_id), v_rate_basic)
                ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
                GET DIAGNOSTICS v_row_count = ROW_COUNT;
                IF v_row_count > 0 THEN
                    v_xp_basic := v_xp_basic + v_rate_basic;
                    v_count := v_count + 1;
                END IF;
            END IF;
        END LOOP;

        v_count := 0;
        FOREACH v_id IN ARRAY COALESCE(p_enemy_elite_ids, ARRAY[]::TEXT[]) LOOP
            EXIT WHEN v_count >= COALESCE((v_cfg->>'max_elite_enemies_per_run')::INTEGER, 15);
            IF TRIM(COALESCE(v_id, '')) <> '' THEN
                INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
                VALUES (p_user_id, v_clean_session, 'ENEMY_ELITE', 'enemy_elite:' || TRIM(v_id), v_rate_elite)
                ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
                GET DIAGNOSTICS v_row_count = ROW_COUNT;
                IF v_row_count > 0 THEN
                    v_xp_elite := v_xp_elite + v_rate_elite;
                    v_count := v_count + 1;
                END IF;
            END IF;
        END LOOP;

        v_count := 0;
        FOREACH v_id IN ARRAY COALESCE(p_boss_ids, ARRAY[]::TEXT[]) LOOP
            EXIT WHEN v_count >= COALESCE((v_cfg->>'max_bosses_per_run')::INTEGER, 3);
            IF TRIM(COALESCE(v_id, '')) <> '' THEN
                INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
                VALUES (p_user_id, v_clean_session, 'ENEMY_BOSS', 'enemy_boss:' || TRIM(v_id), v_rate_boss)
                ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
                GET DIAGNOSTICS v_row_count = ROW_COUNT;
                IF v_row_count > 0 THEN
                    v_xp_boss := v_xp_boss + v_rate_boss;
                    v_count := v_count + 1;
                END IF;
            END IF;
        END LOOP;

        v_count := 0;
        FOREACH v_id IN ARRAY COALESCE(p_coin_ids, ARRAY[]::TEXT[]) LOOP
            EXIT WHEN v_count >= COALESCE((v_cfg->>'max_coins_per_run')::INTEGER, 150);
            IF TRIM(COALESCE(v_id, '')) <> '' THEN
                INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
                VALUES (p_user_id, v_clean_session, 'COIN_COLLECT', 'coin:' || TRIM(v_id), v_rate_coin)
                ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
                GET DIAGNOSTICS v_row_count = ROW_COUNT;
                IF v_row_count > 0 THEN
                    v_xp_coin := v_xp_coin + v_rate_coin;
                    v_count := v_count + 1;
                END IF;
            END IF;
        END LOOP;

        v_count := 0;
        FOREACH v_id IN ARRAY COALESCE(p_objective_ids, ARRAY[]::TEXT[]) LOOP
            EXIT WHEN v_count >= COALESCE((v_cfg->>'max_objectives_per_run')::INTEGER, 25);
            IF TRIM(COALESCE(v_id, '')) <> '' THEN
                INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
                VALUES (p_user_id, v_clean_session, 'OBJECTIVE', 'objective:' || TRIM(v_id), v_rate_obj)
                ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
                GET DIAGNOSTICS v_row_count = ROW_COUNT;
                IF v_row_count > 0 THEN
                    v_xp_obj := v_xp_obj + v_rate_obj;
                    v_count := v_count + 1;
                END IF;
            END IF;
        END LOOP;

        v_count := 0;
        FOREACH v_id IN ARRAY COALESCE(p_secret_ids, ARRAY[]::TEXT[]) LOOP
            EXIT WHEN v_count >= COALESCE((v_cfg->>'max_secrets_per_run')::INTEGER, 15);
            IF TRIM(COALESCE(v_id, '')) <> '' THEN
                INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
                VALUES (p_user_id, v_clean_session, 'SECRET', 'secret:' || TRIM(v_id), v_rate_secret)
                ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
                GET DIAGNOSTICS v_row_count = ROW_COUNT;
                IF v_row_count > 0 THEN
                    v_xp_secret := v_xp_secret + v_rate_secret;
                    v_count := v_count + 1;
                END IF;
            END IF;
        END LOOP;

        v_count := 0;
        FOREACH v_id IN ARRAY COALESCE(p_puzzle_ids, ARRAY[]::TEXT[]) LOOP
            EXIT WHEN v_count >= COALESCE((v_cfg->>'max_puzzles_per_run')::INTEGER, 20);
            IF TRIM(COALESCE(v_id, '')) <> '' THEN
                INSERT INTO public.xp_activity_claim_ledger (user_id, session_key, claim_type, claim_key, xp_granted)
                VALUES (p_user_id, v_clean_session, 'PUZZLE', 'puzzle:' || TRIM(v_id), v_rate_puzzle)
                ON CONFLICT (user_id, session_key, claim_key) DO NOTHING;
                GET DIAGNOSTICS v_row_count = ROW_COUNT;
                IF v_row_count > 0 THEN
                    v_xp_puzzle := v_xp_puzzle + v_rate_puzzle;
                    v_count := v_count + 1;
                END IF;
            END IF;
        END LOOP;
    END IF;

    v_total_raw_xp := v_xp_dist + v_xp_basic + v_xp_elite + v_xp_boss + v_xp_coin + v_xp_obj + v_xp_secret + v_xp_puzzle;
    IF p_is_losing_team AND v_total_raw_xp > 0 THEN
        v_final_xp := GREATEST(1, (v_total_raw_xp * v_losing_factor_bps) / 10000);
    ELSE
        v_final_xp := v_total_raw_xp;
    END IF;

    UPDATE public.match_activity_telemetry
    SET max_forward_x = v_new_max_x,
        credited_forward_chunks = GREATEST(credited_forward_chunks, CASE WHEN v_is_afk THEN credited_forward_chunks ELSE v_total_chunks END),
        total_meaningful_actions = GREATEST(total_meaningful_actions, COALESCE(p_meaningful_actions, 0)),
        distinct_input_kinds = GREATEST(distinct_input_kinds, COALESCE(p_distinct_input_kinds, 0)),
        max_consecutive_same_input = GREATEST(max_consecutive_same_input, COALESCE(p_max_consecutive_same_input, 0)),
        idle_seconds = GREATEST(idle_seconds, COALESCE(p_idle_seconds, 0)),
        is_spectator = COALESCE(p_is_spectator, FALSE),
        is_afk_ineligible = v_is_afk,
        afk_reason = COALESCE(v_afk_reason, afk_reason)
    WHERE user_id = p_user_id AND session_key = v_clean_session;

    IF p_pvp_match_id IS NOT NULL THEN
        UPDATE public.pvp_match_participants
        SET is_afk_ineligible = is_afk_ineligible OR v_is_afk,
            contribution_score = contribution_score + CASE WHEN v_is_afk THEN 0 ELSE v_final_xp END
        WHERE match_id = p_pvp_match_id AND user_id = p_user_id;
    END IF;

    IF v_final_xp > 0 AND NOT v_is_afk THEN
        SELECT COUNT(*), COALESCE(SUM(xp_granted), 0)
        INTO v_ledger_count, v_ledger_xp_sum
        FROM public.xp_activity_claim_ledger
        WHERE user_id = p_user_id AND session_key = v_clean_session;

        v_xp_res := public.fn_grant_xp_atomic(
            p_user_id,
            'GAMEPLAY_ACTIVITY_' || v_mode,
            v_clean_session,
            v_final_xp,
            'act:' || v_clean_session || ':' || md5(
                v_ledger_count::TEXT || ':' || v_ledger_xp_sum::TEXT || ':' ||
                v_total_chunks::TEXT || ':' || v_final_xp::TEXT || ':' ||
                v_xp_dist::TEXT || ':' || v_xp_basic::TEXT || ':' || v_xp_elite::TEXT || ':' ||
                v_xp_boss::TEXT || ':' || v_xp_coin::TEXT || ':' || v_xp_obj::TEXT || ':' ||
                v_xp_secret::TEXT || ':' || v_xp_puzzle::TEXT
            )
        );
    END IF;

    SELECT * INTO v_cur_xp FROM public.player_xp WHERE user_id = p_user_id;

    RETURN jsonb_build_object(
        'session_key', v_clean_session,
        'is_afk_ineligible', v_is_afk,
        'afk_reason', v_afk_reason,
        'xp_awarded', CASE WHEN v_is_afk THEN 0 ELSE v_final_xp END,
        'breakdown', jsonb_build_object(
            'distance_xp', v_xp_dist,
            'enemy_basic_xp', v_xp_basic,
            'enemy_elite_xp', v_xp_elite,
            'enemy_boss_xp', v_xp_boss,
            'coin_xp', v_xp_coin,
            'objective_xp', v_xp_obj,
            'secret_xp', v_xp_secret,
            'puzzle_xp', v_xp_puzzle
        ),
        'max_forward_x', v_new_max_x,
        'leveled_up', COALESCE((v_xp_res->>'leveled_up')::BOOLEAN, FALSE),
        'player_xp', jsonb_build_object(
            'account_level', COALESCE(v_cur_xp.account_level, 1),
            'total_xp', COALESCE(v_cur_xp.total_xp, 0),
            'current_level_xp', COALESCE(v_cur_xp.current_level_xp, 0),
            'xp_to_next_level', COALESCE(v_cur_xp.xp_to_next_level, 100)
        )
    );
END;
$$;

-- 3. Explicit least-privilege table grants for Stage 5 tables
--    Keep public.player_pvp_ratings strictly inaccessible to anon/authenticated (service/admin only).
REVOKE ALL ON TABLE
    public.match_activity_telemetry,
    public.xp_activity_claim_ledger,
    public.player_pvp_ratings,
    public.pvp_matches,
    public.pvp_matchmaking_queue,
    public.pvp_match_participants,
    public.pvp_match_results
FROM PUBLIC, anon, authenticated;

GRANT ALL PRIVILEGES ON TABLE
    public.match_activity_telemetry,
    public.xp_activity_claim_ledger,
    public.player_pvp_ratings,
    public.pvp_matches,
    public.pvp_matchmaking_queue,
    public.pvp_match_participants,
    public.pvp_match_results
TO service_role;

GRANT SELECT ON TABLE
    public.match_activity_telemetry,
    public.xp_activity_claim_ledger,
    public.pvp_matches,
    public.pvp_matchmaking_queue,
    public.pvp_match_participants,
    public.pvp_match_results
TO authenticated;

-- 4. Revoke PUBLIC / anon / authenticated EXECUTE on all Stage 5 SECURITY DEFINER RPCs;
--    restrict execution strictly to service_role (Edge Functions / authoritative backend).
REVOKE ALL ON FUNCTION
    public.fn_ensure_pvp_rating(UUID),
    public.fn_stage5_validate_and_grant_activity_xp(
        UUID, TEXT, TEXT, TEXT, UUID, UUID, DOUBLE PRECISION,
        TEXT[], TEXT[], TEXT[], TEXT[], TEXT[], TEXT[], TEXT[],
        INTEGER, INTEGER, INTEGER, INTEGER, BOOLEAN, BOOLEAN
    ),
    public.fn_pvp_sweep_expired_states(),
    public.fn_pvp_enter_queue(UUID, TEXT, INTEGER),
    public.fn_pvp_cancel_queue(UUID),
    public.fn_pvp_try_matchmake(TEXT),
    public.fn_pvp_respond_match_confirmation(UUID, UUID, BOOLEAN),
    public.fn_pvp_settle_match_result(UUID, TEXT, TEXT, INTEGER, JSONB),
    public.fn_voice_ensure_pvp_room(UUID, UUID, BOOLEAN)
FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION
    public.fn_ensure_pvp_rating(UUID),
    public.fn_stage5_validate_and_grant_activity_xp(
        UUID, TEXT, TEXT, TEXT, UUID, UUID, DOUBLE PRECISION,
        TEXT[], TEXT[], TEXT[], TEXT[], TEXT[], TEXT[], TEXT[],
        INTEGER, INTEGER, INTEGER, INTEGER, BOOLEAN, BOOLEAN
    ),
    public.fn_pvp_sweep_expired_states(),
    public.fn_pvp_enter_queue(UUID, TEXT, INTEGER),
    public.fn_pvp_cancel_queue(UUID),
    public.fn_pvp_try_matchmake(TEXT),
    public.fn_pvp_respond_match_confirmation(UUID, UUID, BOOLEAN),
    public.fn_pvp_settle_match_result(UUID, TEXT, TEXT, INTEGER, JSONB),
    public.fn_voice_ensure_pvp_room(UUID, UUID, BOOLEAN)
TO service_role;
