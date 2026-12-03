-- ============================================================================
-- Migration 0017: Stage 5 — PvP Matchmaking, Hidden MMR & Activity-Based XP
-- Additive & idempotent. Covers ONLY Stage 5 (Features 40-47).
--   - Features 40-42: Activity-based XP, monotonic forward distance,
--                     deduplicated kills/collectibles/objectives/secrets/puzzles,
--                     anti-farming / AFK detection & session-level denial
--   - Features 43-47: Hidden MMR (separate from account/campaign levels),
--                     PvP 1v1/2v2/4v4 modes with party preservation & fill,
--                     skill + optional latency matching + wait-time expansion,
--                     safe cancel + match confirmation + strict no late join,
--                     idempotent PvP results (configurable win condition) & history
-- ============================================================================

-- 1. Seed configurable Stage 5 XP rules (Feature 40 & 41)
INSERT INTO public.xp_rules (id, activity_type, xp_amount, daily_cap, cooldown_seconds, description, is_active)
VALUES
    ('activity_forward_distance_unit', 'FORWARD_DISTANCE', 4, 600, 0, 'XP per verified forward distance chunk (120px)', TRUE),
    ('activity_enemy_basic', 'ENEMY_DEFEAT_BASIC', 6, 800, 0, 'XP per unique basic enemy defeat', TRUE),
    ('activity_enemy_elite', 'ENEMY_DEFEAT_ELITE', 18, 600, 0, 'XP per unique elite enemy defeat', TRUE),
    ('activity_enemy_boss', 'ENEMY_DEFEAT_BOSS', 60, 600, 0, 'XP per unique boss defeat', TRUE),
    ('activity_coin_collect_unit', 'COIN_COLLECT', 2, 400, 0, 'XP per unique coin/collectible pickup', TRUE),
    ('activity_objective_complete', 'OBJECTIVE_COMPLETE', 12, 500, 0, 'XP per unique mission/checkpoint/objective completed', TRUE),
    ('activity_secret_discover', 'SECRET_DISCOVER', 25, 500, 0, 'XP per unique secret/hidden passage discovered', TRUE),
    ('activity_puzzle_complete', 'PUZZLE_COMPLETE', 20, 500, 0, 'XP per unique puzzle/switch challenge completed', TRUE),
    ('pvp_match_participation', 'PVP_PARTICIPATION', 35, 1200, 0, 'Base participation XP for active non-AFK PvP players', TRUE),
    ('pvp_match_victory_bonus', 'PVP_VICTORY', 40, 1200, 0, 'Bonus XP for winning team in settled PvP matches', TRUE)
ON CONFLICT (id) DO UPDATE
SET activity_type = EXCLUDED.activity_type,
    xp_amount = EXCLUDED.xp_amount,
    daily_cap = EXCLUDED.daily_cap,
    description = EXCLUDED.description,
    is_active = EXCLUDED.is_active,
    updated_at = NOW();

-- 2. Seed configurable Stage 5 progression & matchmaking rules in game_config
INSERT INTO public.game_config (key, value, description)
VALUES
    (
        'stage5_progression_config',
        '{
            "distance_chunk_px": 120,
            "max_distance_chunks_per_run": 60,
            "max_basic_enemies_per_run": 80,
            "max_elite_enemies_per_run": 15,
            "max_bosses_per_run": 3,
            "max_coins_per_run": 150,
            "max_objectives_per_run": 25,
            "max_secrets_per_run": 15,
            "max_puzzles_per_run": 20,
            "afk_warning_seconds": 20,
            "afk_threshold_seconds": 35,
            "min_meaningful_displacement_px": 48,
            "min_input_diversity_for_spam_check": 2,
            "button_spam_repeat_limit": 24,
            "losing_team_xp_factor_bps": 10000,
            "losing_team_match_bonus_bps": 5000
        }'::jsonb,
        'Configurable Stage 5 activity XP unit caps, AFK thresholds, anti-spam rules, and losing-team eligibility'
    ),
    (
        'stage5_matchmaking_config',
        '{
            "confirm_timeout_seconds": 20,
            "queue_expiry_seconds": 600,
            "base_mmr": 1000,
            "mmr_k_factor": 28,
            "modes": {
                "SOLO":  {"team_size": 1, "base_mmr_tolerance": 120, "mmr_expand_per_step": 80,  "max_mmr_tolerance": 650, "base_latency_tolerance_ms": 60, "latency_expand_per_step_ms": 45, "max_latency_tolerance_ms": 300, "expand_interval_seconds": 10},
                "DUO":   {"team_size": 2, "base_mmr_tolerance": 140, "mmr_expand_per_step": 90,  "max_mmr_tolerance": 700, "base_latency_tolerance_ms": 70, "latency_expand_per_step_ms": 45, "max_latency_tolerance_ms": 320, "expand_interval_seconds": 10},
                "SQUAD": {"team_size": 4, "base_mmr_tolerance": 160, "mmr_expand_per_step": 100, "max_mmr_tolerance": 750, "base_latency_tolerance_ms": 80, "latency_expand_per_step_ms": 50, "max_latency_tolerance_ms": 350, "expand_interval_seconds": 10}
            },
            "win_condition_config": {
                "mode": "CONFIGURABLE_PENDING",
                "supported_outcomes": ["TEAM_1_WIN", "TEAM_2_WIN", "DRAW", "VOID"]
            }
        }'::jsonb,
        'Configurable Stage 5 PvP matchmaking tolerances, wait-time expansion, confirmation deadline, and win-condition pluggable config'
    )
ON CONFLICT (key) DO UPDATE
SET value = EXCLUDED.value,
    description = EXCLUDED.description,
    updated_at = NOW();

-- 3. Activity Telemetry & Deduplicated Claim Ledger (Features 41 & 42)
CREATE TABLE IF NOT EXISTS public.match_activity_telemetry (
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    session_key TEXT NOT NULL,
    mode_kind TEXT NOT NULL DEFAULT 'CAMPAIGN' CHECK (mode_kind IN ('CAMPAIGN', 'COOP', 'PVP')),
    level_id TEXT,
    pvp_match_id UUID,
    campaign_match_id UUID REFERENCES public.campaign_matches(id) ON DELETE SET NULL,
    max_forward_x DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    credited_forward_chunks INTEGER NOT NULL DEFAULT 0,
    total_meaningful_actions INTEGER NOT NULL DEFAULT 0,
    distinct_input_kinds INTEGER NOT NULL DEFAULT 0,
    max_consecutive_same_input INTEGER NOT NULL DEFAULT 0,
    idle_seconds INTEGER NOT NULL DEFAULT 0,
    is_spectator BOOLEAN NOT NULL DEFAULT FALSE,
    is_afk_ineligible BOOLEAN NOT NULL DEFAULT FALSE,
    afk_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, session_key)
);

CREATE TABLE IF NOT EXISTS public.xp_activity_claim_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    session_key TEXT NOT NULL,
    claim_type TEXT NOT NULL,
    claim_key TEXT NOT NULL,
    xp_granted INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, session_key, claim_key)
);

CREATE INDEX IF NOT EXISTS idx_xp_activity_claim_user_session
    ON public.xp_activity_claim_ledger(user_id, session_key);

-- 4. Hidden Matchmaking Rating (Feature 43) — Strictly separate from Account Level & Campaign Level
CREATE TABLE IF NOT EXISTS public.player_pvp_ratings (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    hidden_mmr INTEGER NOT NULL DEFAULT 1000 CHECK (hidden_mmr BETWEEN 100 AND 5000),
    rating_deviation INTEGER NOT NULL DEFAULT 150 CHECK (rating_deviation BETWEEN 30 AND 500),
    matches_played INTEGER NOT NULL DEFAULT 0 CHECK (matches_played >= 0),
    wins INTEGER NOT NULL DEFAULT 0 CHECK (wins >= 0),
    losses INTEGER NOT NULL DEFAULT 0 CHECK (losses >= 0),
    draws INTEGER NOT NULL DEFAULT 0 CHECK (draws >= 0),
    last_match_id UUID,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 5. PvP Matches, Queue, Participants & Results (Features 44-47)
CREATE TABLE IF NOT EXISTS public.pvp_matches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_mode TEXT NOT NULL CHECK (team_mode IN ('SOLO', 'DUO', 'SQUAD')),
    team_size INTEGER NOT NULL CHECK (team_size IN (1, 2, 4)),
    status TEXT NOT NULL DEFAULT 'CONFIRMING'
        CHECK (status IN ('CONFIRMING', 'ACTIVE', 'COMPLETED', 'CANCELLED', 'ABORTED')),
    -- Strict No Late Join (Feature 46)
    late_join_allowed BOOLEAN NOT NULL DEFAULT FALSE CHECK (late_join_allowed = FALSE),
    win_condition_config JSONB NOT NULL DEFAULT '{"mode":"CONFIGURABLE_PENDING"}'::jsonb,
    confirm_deadline_at TIMESTAMPTZ NOT NULL,
    started_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_pvp_matches_status_deadline
    ON public.pvp_matches(status, confirm_deadline_at);

CREATE TABLE IF NOT EXISTS public.pvp_matchmaking_queue (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    party_group_id UUID NOT NULL,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    team_id UUID REFERENCES public.player_teams(id) ON DELETE SET NULL,
    team_mode TEXT NOT NULL CHECK (team_mode IN ('SOLO', 'DUO', 'SQUAD')),
    team_size INTEGER NOT NULL CHECK (team_size IN (1, 2, 4)),
    hidden_mmr INTEGER NOT NULL DEFAULT 1000,
    measured_latency_ms INTEGER CHECK (measured_latency_ms IS NULL OR measured_latency_ms >= 0),
    status TEXT NOT NULL DEFAULT 'QUEUED'
        CHECK (status IN ('QUEUED', 'MATCH_FOUND', 'CONFIRMED', 'IN_MATCH', 'CANCELLED', 'EXPIRED')),
    matched_pvp_match_id UUID REFERENCES public.pvp_matches(id) ON DELETE SET NULL,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Single active queue guarantee per user across ALL PvP modes (Feature 46)
CREATE UNIQUE INDEX IF NOT EXISTS idx_pvp_queue_one_active_per_user
    ON public.pvp_matchmaking_queue(user_id)
    WHERE status IN ('QUEUED', 'MATCH_FOUND', 'CONFIRMED', 'IN_MATCH');

CREATE INDEX IF NOT EXISTS idx_pvp_queue_mode_status_joined
    ON public.pvp_matchmaking_queue(team_mode, status, joined_at ASC);

CREATE TABLE IF NOT EXISTS public.pvp_match_participants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES public.pvp_matches(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    party_group_id UUID NOT NULL,
    team_side INTEGER NOT NULL CHECK (team_side IN (1, 2)),
    player_slot INTEGER NOT NULL CHECK (player_slot BETWEEN 1 AND 4),
    is_party_fill BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    hidden_mmr_at_match INTEGER NOT NULL DEFAULT 1000,
    measured_latency_ms INTEGER CHECK (measured_latency_ms IS NULL OR measured_latency_ms >= 0),
    confirmation_state TEXT NOT NULL DEFAULT 'PENDING'
        CHECK (confirmation_state IN ('PENDING', 'CONFIRMED', 'DECLINED', 'TIMED_OUT')),
    confirmed_at TIMESTAMPTZ,
    is_afk_ineligible BOOLEAN NOT NULL DEFAULT FALSE,
    contribution_score INTEGER NOT NULL DEFAULT 0,
    xp_awarded INTEGER NOT NULL DEFAULT 0,
    coins_awarded INTEGER NOT NULL DEFAULT 0,
    reward_claimed BOOLEAN NOT NULL DEFAULT FALSE,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (match_id, user_id),
    UNIQUE (match_id, team_side, player_slot)
);

-- Prevents a player from ever being active in two simultaneous PvP matches (Feature 46)
CREATE UNIQUE INDEX IF NOT EXISTS idx_pvp_part_one_active_per_user
    ON public.pvp_match_participants(user_id)
    WHERE is_active = TRUE;

CREATE INDEX IF NOT EXISTS idx_pvp_part_match_side
    ON public.pvp_match_participants(match_id, team_side, player_slot);

CREATE TABLE IF NOT EXISTS public.pvp_match_results (
    match_id UUID PRIMARY KEY REFERENCES public.pvp_matches(id) ON DELETE CASCADE,
    team_mode TEXT NOT NULL CHECK (team_mode IN ('SOLO', 'DUO', 'SQUAD')),
    outcome TEXT NOT NULL CHECK (outcome IN ('TEAM_1_WIN', 'TEAM_2_WIN', 'DRAW', 'VOID', 'CANCELLED')),
    winner_side INTEGER CHECK (winner_side IS NULL OR winner_side IN (1, 2)),
    win_condition_type TEXT NOT NULL DEFAULT 'CONFIGURABLE_PENDING',
    duration_seconds INTEGER NOT NULL DEFAULT 0 CHECK (duration_seconds >= 0),
    summary_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    settled_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 6. Extend Stage 4 voice_rooms to support Stage 5 PvP team-only voice isolation (DUO / SQUAD)
ALTER TABLE public.voice_rooms
    ADD COLUMN IF NOT EXISTS pvp_match_id UUID REFERENCES public.pvp_matches(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS pvp_team_side INTEGER CHECK (pvp_team_side IS NULL OR pvp_team_side IN (1, 2));

CREATE UNIQUE INDEX IF NOT EXISTS idx_voice_rooms_active_pvp_team
    ON public.voice_rooms(pvp_match_id, pvp_team_side)
    WHERE pvp_match_id IS NOT NULL AND status = 'ACTIVE';

-- 7. Updated-at triggers & RLS (Zero-trust: mutations only through service_role RPCs/Edge Functions)
DROP TRIGGER IF EXISTS trg_match_activity_telemetry_updated_at ON public.match_activity_telemetry;
CREATE TRIGGER trg_match_activity_telemetry_updated_at
    BEFORE UPDATE ON public.match_activity_telemetry
    FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_player_pvp_ratings_updated_at ON public.player_pvp_ratings;
CREATE TRIGGER trg_player_pvp_ratings_updated_at
    BEFORE UPDATE ON public.player_pvp_ratings
    FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_pvp_matches_updated_at ON public.pvp_matches;
CREATE TRIGGER trg_pvp_matches_updated_at
    BEFORE UPDATE ON public.pvp_matches
    FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_pvp_matchmaking_queue_updated_at ON public.pvp_matchmaking_queue;
CREATE TRIGGER trg_pvp_matchmaking_queue_updated_at
    BEFORE UPDATE ON public.pvp_matchmaking_queue
    FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

ALTER TABLE public.match_activity_telemetry ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.xp_activity_claim_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_pvp_ratings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pvp_matches ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pvp_matchmaking_queue ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pvp_match_participants ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pvp_match_results ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "own_read_match_activity_telemetry" ON public.match_activity_telemetry;
CREATE POLICY "own_read_match_activity_telemetry" ON public.match_activity_telemetry
    FOR SELECT TO authenticated USING (user_id = auth.uid() OR public.is_admin_user());

DROP POLICY IF EXISTS "own_read_xp_activity_claim_ledger" ON public.xp_activity_claim_ledger;
CREATE POLICY "own_read_xp_activity_claim_ledger" ON public.xp_activity_claim_ledger
    FOR SELECT TO authenticated USING (user_id = auth.uid() OR public.is_admin_user());

-- Note: player_pvp_ratings has NO public/player SELECT policy so Hidden MMR stays strictly server-side!
DROP POLICY IF EXISTS "admin_only_player_pvp_ratings" ON public.player_pvp_ratings;
CREATE POLICY "admin_only_player_pvp_ratings" ON public.player_pvp_ratings
    FOR SELECT TO authenticated USING (public.is_admin_user());

DROP POLICY IF EXISTS "own_read_pvp_queue" ON public.pvp_matchmaking_queue;
CREATE POLICY "own_read_pvp_queue" ON public.pvp_matchmaking_queue
    FOR SELECT TO authenticated USING (user_id = auth.uid() OR public.is_admin_user());

DROP POLICY IF EXISTS "participant_read_pvp_matches" ON public.pvp_matches;
CREATE POLICY "participant_read_pvp_matches" ON public.pvp_matches
    FOR SELECT TO authenticated USING (
        EXISTS (SELECT 1 FROM public.pvp_match_participants mp WHERE mp.match_id = id AND mp.user_id = auth.uid())
        OR public.is_admin_user()
    );

DROP POLICY IF EXISTS "participant_read_pvp_participants" ON public.pvp_match_participants;
CREATE POLICY "participant_read_pvp_participants" ON public.pvp_match_participants
    FOR SELECT TO authenticated USING (
        user_id = auth.uid()
        OR EXISTS (SELECT 1 FROM public.pvp_match_participants self WHERE self.match_id = match_id AND self.user_id = auth.uid())
        OR public.is_admin_user()
    );

DROP POLICY IF EXISTS "participant_read_pvp_results" ON public.pvp_match_results;
CREATE POLICY "participant_read_pvp_results" ON public.pvp_match_results
    FOR SELECT TO authenticated USING (
        EXISTS (SELECT 1 FROM public.pvp_match_participants mp WHERE mp.match_id = match_id AND mp.user_id = auth.uid())
        OR public.is_admin_user()
    );

-- ============================================================================
-- Helper: Ensure Hidden MMR row initialized
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_ensure_pvp_rating(p_user_id UUID)
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_base_mmr INTEGER := 1000;
    v_mmr INTEGER;
BEGIN
    SELECT COALESCE((value->>'base_mmr')::INTEGER, 1000)
    INTO v_base_mmr
    FROM public.game_config WHERE key = 'stage5_matchmaking_config';

    INSERT INTO public.player_pvp_ratings (user_id, hidden_mmr)
    VALUES (p_user_id, COALESCE(v_base_mmr, 1000))
    ON CONFLICT (user_id) DO NOTHING;

    SELECT hidden_mmr INTO v_mmr FROM public.player_pvp_ratings WHERE user_id = p_user_id;
    RETURN COALESCE(v_mmr, 1000);
END;
$$;

-- ============================================================================
-- RPC 1: Server-Authoritative Activity-Based XP & Anti-Farm/AFK Validation
-- (Features 40, 41, 42)
-- ============================================================================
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
    -- Strictly monotonic forward progression (back-and-forth movement never increases XP)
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

        -- Helper pattern for deduplicated event arrays (bounded per-run limits)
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
        -- Active losing-team players remain eligible for earned contribution XP (configurable factor)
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
            contribution_score = contribution_score + v_final_xp
        WHERE match_id = p_pvp_match_id AND user_id = p_user_id;
    END IF;

    IF v_final_xp > 0 AND NOT v_is_afk THEN
        v_xp_res := public.fn_grant_xp_atomic(
            p_user_id,
            'GAMEPLAY_ACTIVITY_' || v_mode,
            v_clean_session,
            v_final_xp,
            'act:' || v_clean_session || ':' || md5(
                v_total_chunks::TEXT || ':' || v_xp_basic::TEXT || ':' || v_xp_elite::TEXT || ':' ||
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

-- ============================================================================
-- RPC 2: Sweep expired PvP queues & confirmation deadlines safely
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_pvp_sweep_expired_states()
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match RECORD;
    v_part RECORD;
BEGIN
    -- Expire stale queued tickets
    UPDATE public.pvp_matchmaking_queue
    SET status = 'EXPIRED'
    WHERE status = 'QUEUED' AND expires_at <= NOW();

    -- Cancel any CONFIRMING match whose confirmation deadline has expired
    FOR v_match IN
        SELECT * FROM public.pvp_matches
        WHERE status = 'CONFIRMING' AND confirm_deadline_at <= NOW()
        FOR UPDATE SKIP LOCKED
    LOOP
        UPDATE public.pvp_match_participants
        SET confirmation_state = CASE WHEN confirmation_state = 'PENDING' THEN 'TIMED_OUT' ELSE confirmation_state END,
            is_active = FALSE
        WHERE match_id = v_match.id;

        -- Expire non-confirmers; return innocent confirmed players cleanly to QUEUED
        FOR v_part IN
            SELECT user_id, confirmation_state
            FROM public.pvp_match_participants
            WHERE match_id = v_match.id
        LOOP
            IF v_part.confirmation_state = 'CONFIRMED' THEN
                UPDATE public.pvp_matchmaking_queue
                SET status = 'QUEUED',
                    matched_pvp_match_id = NULL,
                    expires_at = GREATEST(expires_at, NOW() + INTERVAL '5 minutes')
                WHERE user_id = v_part.user_id
                  AND matched_pvp_match_id = v_match.id
                  AND status IN ('MATCH_FOUND', 'CONFIRMED');
            ELSE
                UPDATE public.pvp_matchmaking_queue
                SET status = 'EXPIRED'
                WHERE user_id = v_part.user_id
                  AND matched_pvp_match_id = v_match.id
                  AND status IN ('MATCH_FOUND', 'CONFIRMED');
            END IF;
        END LOOP;

        UPDATE public.pvp_matches
        SET status = 'CANCELLED', ended_at = NOW()
        WHERE id = v_match.id;

        INSERT INTO public.pvp_match_results (
            match_id, team_mode, outcome, winner_side, win_condition_type, duration_seconds, summary_json
        ) VALUES (
            v_match.id, v_match.team_mode, 'CANCELLED', NULL, 'CONFIRMATION_TIMEOUT', 0,
            jsonb_build_object('reason', 'CONFIRMATION_TIMEOUT')
        ) ON CONFLICT (match_id) DO NOTHING;
    END LOOP;
END;
$$;

-- ============================================================================
-- RPC 3: Enter PvP Queue (strict mode + premade party preservation + capacity)
-- (Features 43, 44, 45, 46)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_pvp_enter_queue(
    p_user_id UUID,
    p_team_mode TEXT,
    p_measured_latency_ms INTEGER DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_mode TEXT := UPPER(TRIM(COALESCE(p_team_mode, 'SOLO')));
    v_team_size INTEGER;
    v_cfg JSONB;
    v_expiry_sec INTEGER := 600;
    v_team public.player_teams%ROWTYPE;
    v_has_team BOOLEAN := FALSE;
    v_member_count INTEGER := 1;
    v_party_group_id UUID := p_user_id;
    v_member RECORD;
    v_mmr INTEGER;
    v_lat INTEGER := CASE WHEN p_measured_latency_ms IS NOT NULL AND p_measured_latency_ms >= 0 THEN p_measured_latency_ms ELSE NULL END;
BEGIN
    IF v_mode NOT IN ('SOLO', 'DUO', 'SQUAD') THEN
        RAISE EXCEPTION 'INVALID_TEAM_MODE';
    END IF;
    v_team_size := CASE v_mode WHEN 'SOLO' THEN 1 WHEN 'DUO' THEN 2 ELSE 4 END;

    PERFORM public.fn_pvp_sweep_expired_states();

    SELECT COALESCE(value, '{}'::jsonb) INTO v_cfg
    FROM public.game_config WHERE key = 'stage5_matchmaking_config';
    v_expiry_sec := GREATEST(60, COALESCE((v_cfg->>'queue_expiry_seconds')::INTEGER, 600));

    -- Check if requester is in a Stage 1 team
    SELECT t.* INTO v_team
    FROM public.team_members tm
    JOIN public.player_teams t ON t.id = tm.team_id
    WHERE tm.user_id = p_user_id
    FOR UPDATE OF t;

    IF FOUND THEN
        v_has_team := TRUE;
        SELECT COUNT(*) INTO v_member_count FROM public.team_members WHERE team_id = v_team.id;

        IF v_mode = 'SOLO' AND v_member_count > 1 THEN
            RAISE EXCEPTION 'SOLO_PVP_REQUIRES_SINGLE_PLAYER';
        END IF;

        IF v_member_count > 1 AND v_team.leader_id <> p_user_id THEN
            RAISE EXCEPTION 'ONLY_TEAM_LEADER_CAN_QUEUE';
        END IF;

        IF v_member_count > v_team_size THEN
            RAISE EXCEPTION 'TEAM_EXCEEDS_MODE_CAPACITY';
        END IF;

        v_party_group_id := v_team.id;
    END IF;

    -- Prevent queueing if any party member is already queued or in an active PvP match
    IF v_has_team AND v_member_count > 1 THEN
        IF EXISTS (
            SELECT 1 FROM public.team_members tm
            JOIN public.pvp_matchmaking_queue q ON q.user_id = tm.user_id
            WHERE tm.team_id = v_team.id
              AND q.status IN ('QUEUED', 'MATCH_FOUND', 'CONFIRMED', 'IN_MATCH')
        ) THEN
            RAISE EXCEPTION 'ALREADY_IN_QUEUE_OR_MATCH';
        END IF;
        IF EXISTS (
            SELECT 1 FROM public.team_members tm
            JOIN public.pvp_match_participants mp ON mp.user_id = tm.user_id
            WHERE tm.team_id = v_team.id AND mp.is_active = TRUE
        ) THEN
            RAISE EXCEPTION 'ALREADY_IN_ACTIVE_PVP_MATCH';
        END IF;
    ELSE
        IF EXISTS (
            SELECT 1 FROM public.pvp_matchmaking_queue q
            WHERE q.user_id = p_user_id
              AND q.status IN ('QUEUED', 'MATCH_FOUND', 'CONFIRMED', 'IN_MATCH')
        ) THEN
            RAISE EXCEPTION 'ALREADY_IN_QUEUE_OR_MATCH';
        END IF;
        IF EXISTS (
            SELECT 1 FROM public.pvp_match_participants mp
            WHERE mp.user_id = p_user_id AND mp.is_active = TRUE
        ) THEN
            RAISE EXCEPTION 'ALREADY_IN_ACTIVE_PVP_MATCH';
        END IF;
    END IF;

    -- Enqueue party atomically under same party_group_id
    IF v_has_team AND v_member_count > 1 THEN
        FOR v_member IN
            SELECT tm.user_id FROM public.team_members tm WHERE tm.team_id = v_team.id
            ORDER BY CASE WHEN tm.role = 'LEADER' THEN 0 ELSE 1 END, tm.joined_at ASC
        LOOP
            v_mmr := public.fn_ensure_pvp_rating(v_member.user_id);
            INSERT INTO public.pvp_matchmaking_queue (
                party_group_id, user_id, team_id, team_mode, team_size, hidden_mmr, measured_latency_ms, status, expires_at
            ) VALUES (
                v_party_group_id,
                v_member.user_id,
                v_team.id,
                v_mode,
                v_team_size,
                v_mmr,
                CASE WHEN v_member.user_id = p_user_id THEN v_lat ELSE NULL END,
                'QUEUED',
                NOW() + (v_expiry_sec || ' seconds')::INTERVAL
            );
        END LOOP;
    ELSE
        v_mmr := public.fn_ensure_pvp_rating(p_user_id);
        INSERT INTO public.pvp_matchmaking_queue (
            party_group_id, user_id, team_id, team_mode, team_size, hidden_mmr, measured_latency_ms, status, expires_at
        ) VALUES (
            v_party_group_id,
            p_user_id,
            CASE WHEN v_has_team THEN v_team.id ELSE NULL END,
            v_mode,
            v_team_size,
            v_mmr,
            v_lat,
            'QUEUED',
            NOW() + (v_expiry_sec || ' seconds')::INTERVAL
        );
    END IF;

    RETURN jsonb_build_object(
        'queued', TRUE,
        'team_mode', v_mode,
        'team_size', v_team_size,
        'party_group_id', v_party_group_id,
        'party_member_count', v_member_count
    );
END;
$$;

-- ============================================================================
-- RPC 4: Cancel Queue Safely (prevents post-cancel match placement)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_pvp_cancel_queue(p_user_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_entry public.pvp_matchmaking_queue%ROWTYPE;
    v_cancelled_count INTEGER := 0;
BEGIN
    SELECT * INTO v_entry
    FROM public.pvp_matchmaking_queue
    WHERE user_id = p_user_id
      AND status = 'QUEUED'
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('cancelled', FALSE, 'reason', 'NO_ACTIVE_QUEUED_TICKET');
    END IF;

    -- Cancel requester's party group if they are solo or leader; if member, cancel only whole party to preserve integrity
    UPDATE public.pvp_matchmaking_queue
    SET status = 'CANCELLED'
    WHERE party_group_id = v_entry.party_group_id
      AND status = 'QUEUED';
    GET DIAGNOSTICS v_cancelled_count = ROW_COUNT;

    RETURN jsonb_build_object(
        'cancelled', v_cancelled_count > 0,
        'cancelled_count', v_cancelled_count
    );
END;
$$;

-- ============================================================================
-- RPC 5: Skill + Latency Matchmaker with Party Preservation & Expansion
-- (Features 43, 44, 45, 46)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_pvp_try_matchmake(p_team_mode TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_mode TEXT := UPPER(TRIM(COALESCE(p_team_mode, 'SOLO')));
    v_cfg JSONB;
    v_mode_cfg JSONB;
    v_team_size INTEGER;
    v_base_mmr_tol INTEGER := 120;
    v_mmr_expand INTEGER := 80;
    v_max_mmr_tol INTEGER := 650;
    v_base_lat_tol INTEGER := 60;
    v_lat_expand INTEGER := 45;
    v_max_lat_tol INTEGER := 300;
    v_expand_step INTEGER := 10;
    v_confirm_sec INTEGER := 20;
    v_win_cfg JSONB;

    v_anchor RECORD;
    v_cand RECORD;

    v_side1_groups UUID[] := ARRAY[]::UUID[];
    v_side2_groups UUID[] := ARRAY[]::UUID[];
    v_side1_count INTEGER := 0;
    v_side2_count INTEGER := 0;

    v_anchor_tol_mmr INTEGER;
    v_anchor_tol_lat INTEGER;
    v_cand_tol_mmr INTEGER;
    v_cand_tol_lat INTEGER;
    v_eff_mmr_tol INTEGER;
    v_eff_lat_tol INTEGER;

    v_match_id UUID;
    v_deadline TIMESTAMPTZ;
    v_slot INTEGER;
    v_grp UUID;
    v_row RECORD;
BEGIN
    IF v_mode NOT IN ('SOLO', 'DUO', 'SQUAD') THEN
        RETURN jsonb_build_object('matched', FALSE);
    END IF;

    PERFORM public.fn_pvp_sweep_expired_states();

    SELECT COALESCE(value, '{}'::jsonb) INTO v_cfg
    FROM public.game_config WHERE key = 'stage5_matchmaking_config';
    v_mode_cfg := COALESCE(v_cfg->'modes'->v_mode, '{}'::jsonb);

    v_team_size := CASE v_mode WHEN 'SOLO' THEN 1 WHEN 'DUO' THEN 2 ELSE 4 END;
    v_base_mmr_tol := COALESCE((v_mode_cfg->>'base_mmr_tolerance')::INTEGER, 120);
    v_mmr_expand := COALESCE((v_mode_cfg->>'mmr_expand_per_step')::INTEGER, 80);
    v_max_mmr_tol := COALESCE((v_mode_cfg->>'max_mmr_tolerance')::INTEGER, 650);
    v_base_lat_tol := COALESCE((v_mode_cfg->>'base_latency_tolerance_ms')::INTEGER, 60);
    v_lat_expand := COALESCE((v_mode_cfg->>'latency_expand_per_step_ms')::INTEGER, 45);
    v_max_lat_tol := COALESCE((v_mode_cfg->>'max_latency_tolerance_ms')::INTEGER, 300);
    v_expand_step := GREATEST(1, COALESCE((v_mode_cfg->>'expand_interval_seconds')::INTEGER, 10));
    v_confirm_sec := GREATEST(10, COALESCE((v_cfg->>'confirm_timeout_seconds')::INTEGER, 20));
    v_win_cfg := COALESCE(v_cfg->'win_condition_config', '{"mode":"CONFIGURABLE_PENDING"}'::jsonb);

    -- Lock candidate QUEUED rows strictly for this mode to prevent race/cancel-match races
    PERFORM id FROM public.pvp_matchmaking_queue
    WHERE team_mode = v_mode AND status = 'QUEUED'
    FOR UPDATE SKIP LOCKED;

    FOR v_anchor IN
        SELECT
            party_group_id,
            COUNT(*)::INTEGER AS party_size,
            ROUND(AVG(hidden_mmr))::INTEGER AS avg_mmr,
            ROUND(AVG(measured_latency_ms))::INTEGER AS avg_lat,
            GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (NOW() - MIN(joined_at)))))::INTEGER AS wait_sec,
            MIN(joined_at) AS min_joined_at
        FROM public.pvp_matchmaking_queue
        WHERE team_mode = v_mode AND status = 'QUEUED'
        GROUP BY party_group_id
        HAVING COUNT(*) BETWEEN 1 AND v_team_size
        ORDER BY MIN(joined_at) ASC
    LOOP
        v_side1_groups := ARRAY[v_anchor.party_group_id];
        v_side2_groups := ARRAY[]::UUID[];
        v_side1_count := v_anchor.party_size;
        v_side2_count := 0;

        v_anchor_tol_mmr := LEAST(v_max_mmr_tol, v_base_mmr_tol + (v_anchor.wait_sec / v_expand_step) * v_mmr_expand);
        v_anchor_tol_lat := LEAST(v_max_lat_tol, v_base_lat_tol + (v_anchor.wait_sec / v_expand_step) * v_lat_expand);

        FOR v_cand IN
            SELECT
                party_group_id,
                COUNT(*)::INTEGER AS party_size,
                ROUND(AVG(hidden_mmr))::INTEGER AS avg_mmr,
                ROUND(AVG(measured_latency_ms))::INTEGER AS avg_lat,
                GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (NOW() - MIN(joined_at)))))::INTEGER AS wait_sec,
                MIN(joined_at) AS min_joined_at
            FROM public.pvp_matchmaking_queue
            WHERE team_mode = v_mode
              AND status = 'QUEUED'
              AND party_group_id <> v_anchor.party_group_id
            GROUP BY party_group_id
            HAVING COUNT(*) BETWEEN 1 AND v_team_size
            ORDER BY ABS(ROUND(AVG(hidden_mmr)) - v_anchor.avg_mmr) ASC, MIN(joined_at) ASC
        LOOP
            v_cand_tol_mmr := LEAST(v_max_mmr_tol, v_base_mmr_tol + (v_cand.wait_sec / v_expand_step) * v_mmr_expand);
            v_cand_tol_lat := LEAST(v_max_lat_tol, v_base_lat_tol + (v_cand.wait_sec / v_expand_step) * v_lat_expand);
            v_eff_mmr_tol := GREATEST(v_anchor_tol_mmr, v_cand_tol_mmr);
            v_eff_lat_tol := GREATEST(v_anchor_tol_lat, v_cand_tol_lat);

            IF ABS(v_cand.avg_mmr - v_anchor.avg_mmr) <= v_eff_mmr_tol THEN
                IF v_anchor.avg_lat IS NULL OR v_cand.avg_lat IS NULL OR ABS(v_cand.avg_lat - v_anchor.avg_lat) <= v_eff_lat_tol THEN
                    -- Fill Team 1 up to v_team_size, else fill Team 2 up to v_team_size (never split a party)
                    IF v_side1_count + v_cand.party_size <= v_team_size THEN
                        v_side1_groups := array_append(v_side1_groups, v_cand.party_group_id);
                        v_side1_count := v_side1_count + v_cand.party_size;
                    ELSIF v_side2_count + v_cand.party_size <= v_team_size THEN
                        v_side2_groups := array_append(v_side2_groups, v_cand.party_group_id);
                        v_side2_count := v_side2_count + v_cand.party_size;
                    END IF;
                END IF;
            END IF;

            EXIT WHEN v_side1_count = v_team_size AND v_side2_count = v_team_size;
        END LOOP;

        IF v_side1_count = v_team_size AND v_side2_count = v_team_size THEN
            v_deadline := NOW() + (v_confirm_sec || ' seconds')::INTERVAL;
            INSERT INTO public.pvp_matches (
                team_mode, team_size, status, late_join_allowed, win_condition_config, confirm_deadline_at
            ) VALUES (
                v_mode, v_team_size, 'CONFIRMING', FALSE, v_win_cfg, v_deadline
            )
            RETURNING id INTO v_match_id;

            -- Insert Team 1 participants
            v_slot := 1;
            FOREACH v_grp IN ARRAY v_side1_groups LOOP
                FOR v_row IN
                    SELECT * FROM public.pvp_matchmaking_queue
                    WHERE party_group_id = v_grp AND status = 'QUEUED'
                    ORDER BY joined_at ASC
                LOOP
                    INSERT INTO public.pvp_match_participants (
                        match_id, user_id, party_group_id, team_side, player_slot, is_party_fill,
                        hidden_mmr_at_match, measured_latency_ms, confirmation_state
                    ) VALUES (
                        v_match_id, v_row.user_id, v_row.party_group_id, 1, v_slot,
                        (array_length(v_side1_groups, 1) > 1),
                        v_row.hidden_mmr, v_row.measured_latency_ms, 'PENDING'
                    );
                    v_slot := v_slot + 1;
                END LOOP;
            END LOOP;

            -- Insert Team 2 participants
            v_slot := 1;
            FOREACH v_grp IN ARRAY v_side2_groups LOOP
                FOR v_row IN
                    SELECT * FROM public.pvp_matchmaking_queue
                    WHERE party_group_id = v_grp AND status = 'QUEUED'
                    ORDER BY joined_at ASC
                LOOP
                    INSERT INTO public.pvp_match_participants (
                        match_id, user_id, party_group_id, team_side, player_slot, is_party_fill,
                        hidden_mmr_at_match, measured_latency_ms, confirmation_state
                    ) VALUES (
                        v_match_id, v_row.user_id, v_row.party_group_id, 2, v_slot,
                        (array_length(v_side2_groups, 1) > 1),
                        v_row.hidden_mmr, v_row.measured_latency_ms, 'PENDING'
                    );
                    v_slot := v_slot + 1;
                END LOOP;
            END LOOP;

            UPDATE public.pvp_matchmaking_queue
            SET status = 'MATCH_FOUND',
                matched_pvp_match_id = v_match_id
            WHERE party_group_id = ANY(v_side1_groups || v_side2_groups)
              AND status = 'QUEUED';

            RETURN jsonb_build_object(
                'matched', TRUE,
                'match_id', v_match_id,
                'team_mode', v_mode,
                'confirm_deadline_at', v_deadline
            );
        END IF;
    END LOOP;

    RETURN jsonb_build_object('matched', FALSE, 'team_mode', v_mode);
END;
$$;

-- ============================================================================
-- RPC 6: Confirm or Decline Match Found + Late-Join Protection Guard (Feature 46)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_pvp_respond_match_confirmation(
    p_user_id UUID,
    p_match_id UUID,
    p_accept BOOLEAN
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.pvp_matches%ROWTYPE;
    v_self public.pvp_match_participants%ROWTYPE;
    v_pending_count INTEGER := 0;
    v_part RECORD;
BEGIN
    PERFORM public.fn_pvp_sweep_expired_states();

    SELECT * INTO v_match FROM public.pvp_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'PVP_MATCH_NOT_FOUND';
    END IF;

    -- Late Join Protection: Only CONFIRMING matches allow confirmation of pre-assigned participants
    IF v_match.status <> 'CONFIRMING' THEN
        IF v_match.status = 'ACTIVE' THEN
            SELECT * INTO v_self FROM public.pvp_match_participants
            WHERE match_id = p_match_id AND user_id = p_user_id;
            IF FOUND THEN
                RETURN jsonb_build_object('match_id', p_match_id, 'status', v_match.status, 'already_active', TRUE);
            END IF;
        END IF;
        RAISE EXCEPTION 'LATE_JOIN_OR_INVALID_STATE';
    END IF;

    SELECT * INTO v_self
    FROM public.pvp_match_participants
    WHERE match_id = p_match_id AND user_id = p_user_id
    FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'LATE_JOIN_FORBIDDEN';
    END IF;

    IF NOT p_accept THEN
        UPDATE public.pvp_match_participants
        SET confirmation_state = CASE WHEN user_id = p_user_id THEN 'DECLINED' ELSE confirmation_state END,
            is_active = FALSE
        WHERE match_id = p_match_id;

        FOR v_part IN
            SELECT user_id, confirmation_state
            FROM public.pvp_match_participants WHERE match_id = p_match_id
        LOOP
            IF v_part.user_id = p_user_id THEN
                UPDATE public.pvp_matchmaking_queue
                SET status = 'CANCELLED'
                WHERE user_id = v_part.user_id AND matched_pvp_match_id = p_match_id;
            ELSE
                UPDATE public.pvp_matchmaking_queue
                SET status = 'QUEUED',
                    matched_pvp_match_id = NULL,
                    expires_at = GREATEST(expires_at, NOW() + INTERVAL '5 minutes')
                WHERE user_id = v_part.user_id
                  AND matched_pvp_match_id = p_match_id
                  AND status IN ('MATCH_FOUND', 'CONFIRMED');
            END IF;
        END LOOP;

        UPDATE public.pvp_matches SET status = 'CANCELLED', ended_at = NOW() WHERE id = p_match_id;
        INSERT INTO public.pvp_match_results (
            match_id, team_mode, outcome, winner_side, win_condition_type, duration_seconds, summary_json
        ) VALUES (
            p_match_id, v_match.team_mode, 'CANCELLED', NULL, 'PLAYER_DECLINED', 0,
            jsonb_build_object('declined_by', p_user_id)
        ) ON CONFLICT (match_id) DO NOTHING;

        RETURN jsonb_build_object('match_id', p_match_id, 'status', 'CANCELLED', 'declined', TRUE);
    END IF;

    UPDATE public.pvp_match_participants
    SET confirmation_state = 'CONFIRMED', confirmed_at = COALESCE(confirmed_at, NOW())
    WHERE match_id = p_match_id AND user_id = p_user_id;

    UPDATE public.pvp_matchmaking_queue
    SET status = 'CONFIRMED'
    WHERE user_id = p_user_id AND matched_pvp_match_id = p_match_id AND status = 'MATCH_FOUND';

    SELECT COUNT(*) INTO v_pending_count
    FROM public.pvp_match_participants
    WHERE match_id = p_match_id AND confirmation_state <> 'CONFIRMED';

    IF v_pending_count = 0 THEN
        UPDATE public.pvp_matches
        SET status = 'ACTIVE', started_at = NOW(), late_join_allowed = FALSE
        WHERE id = p_match_id;

        UPDATE public.pvp_matchmaking_queue
        SET status = 'IN_MATCH'
        WHERE matched_pvp_match_id = p_match_id AND status IN ('MATCH_FOUND', 'CONFIRMED');

        RETURN jsonb_build_object('match_id', p_match_id, 'status', 'ACTIVE', 'all_confirmed', TRUE);
    END IF;

    RETURN jsonb_build_object('match_id', p_match_id, 'status', 'CONFIRMING', 'pending_count', v_pending_count);
END;
$$;

-- ============================================================================
-- RPC 7: Idempotent Server-Authoritative PvP Match Result Settlement
-- (Features 41, 42, 43, 47) — Configurable win_condition_type, never touches Campaign
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_pvp_settle_match_result(
    p_match_id UUID,
    p_outcome TEXT,
    p_win_condition_type TEXT DEFAULT 'CONFIGURABLE_PENDING',
    p_duration_seconds INTEGER DEFAULT 0,
    p_summary_json JSONB DEFAULT '{}'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.pvp_matches%ROWTYPE;
    v_existing public.pvp_match_results%ROWTYPE;
    v_clean_outcome TEXT := UPPER(TRIM(COALESCE(p_outcome, 'VOID')));
    v_winner_side INTEGER := NULL;
    v_cfg_prog JSONB;
    v_cfg_mm JSONB;
    v_part_xp INTEGER := 35;
    v_win_bonus INTEGER := 40;
    v_lose_bps INTEGER := 5000;
    v_k_factor INTEGER := 28;
    v_t1_mmr DOUBLE PRECISION := 1000;
    v_t2_mmr DOUBLE PRECISION := 1000;
    v_expected_1 DOUBLE PRECISION;
    v_score_1 DOUBLE PRECISION;
    v_part RECORD;
    v_xp_grant INTEGER;
    v_coin_grant INTEGER;
    v_new_mmr INTEGER;
    v_delta_mmr INTEGER;
BEGIN
    IF v_clean_outcome NOT IN ('TEAM_1_WIN', 'TEAM_2_WIN', 'DRAW', 'VOID', 'CANCELLED') THEN
        RAISE EXCEPTION 'INVALID_PVP_OUTCOME';
    END IF;

    SELECT * INTO v_match FROM public.pvp_matches WHERE id = p_match_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'PVP_MATCH_NOT_FOUND';
    END IF;

    -- Idempotent replay check (prevents duplicate rewards/MMR updates)
    SELECT * INTO v_existing FROM public.pvp_match_results WHERE match_id = p_match_id;
    IF FOUND THEN
        RETURN jsonb_build_object(
            'idempotent_replay', TRUE,
            'match_id', p_match_id,
            'outcome', v_existing.outcome,
            'winner_side', v_existing.winner_side,
            'win_condition_type', v_existing.win_condition_type,
            'duration_seconds', v_existing.duration_seconds,
            'settled_at', v_existing.settled_at
        );
    END IF;

    v_winner_side := CASE
        WHEN v_clean_outcome = 'TEAM_1_WIN' THEN 1
        WHEN v_clean_outcome = 'TEAM_2_WIN' THEN 2
        ELSE NULL
    END;

    SELECT COALESCE(value, '{}'::jsonb) INTO v_cfg_prog FROM public.game_config WHERE key = 'stage5_progression_config';
    SELECT COALESCE(value, '{}'::jsonb) INTO v_cfg_mm FROM public.game_config WHERE key = 'stage5_matchmaking_config';

    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'pvp_match_participation' AND is_active), 35) INTO v_part_xp;
    SELECT COALESCE((SELECT xp_amount FROM public.xp_rules WHERE id = 'pvp_match_victory_bonus' AND is_active), 40) INTO v_win_bonus;
    v_lose_bps := LEAST(10000, GREATEST(0, COALESCE((v_cfg_prog->>'losing_team_match_bonus_bps')::INTEGER, 5000)));
    v_k_factor := GREATEST(8, COALESCE((v_cfg_mm->>'mmr_k_factor')::INTEGER, 28));

    SELECT COALESCE(AVG(hidden_mmr_at_match), 1000) INTO v_t1_mmr
    FROM public.pvp_match_participants WHERE match_id = p_match_id AND team_side = 1;
    SELECT COALESCE(AVG(hidden_mmr_at_match), 1000) INTO v_t2_mmr
    FROM public.pvp_match_participants WHERE match_id = p_match_id AND team_side = 2;

    v_expected_1 := 1.0 / (1.0 + POWER(10.0, (v_t2_mmr - v_t1_mmr) / 400.0));
    v_score_1 := CASE
        WHEN v_winner_side = 1 THEN 1.0
        WHEN v_winner_side = 2 THEN 0.0
        ELSE 0.5
    END;

    INSERT INTO public.pvp_match_results (
        match_id, team_mode, outcome, winner_side, win_condition_type, duration_seconds, summary_json
    ) VALUES (
        p_match_id,
        v_match.team_mode,
        v_clean_outcome,
        v_winner_side,
        LEFT(COALESCE(NULLIF(TRIM(p_win_condition_type), ''), 'CONFIGURABLE_PENDING'), 80),
        GREATEST(0, COALESCE(p_duration_seconds, 0)),
        COALESCE(p_summary_json, '{}'::jsonb)
    );

    -- Settle participant XP, wallet coins, and hidden MMR updates
    FOR v_part IN
        SELECT * FROM public.pvp_match_participants WHERE match_id = p_match_id FOR UPDATE
    LOOP
        v_xp_grant := 0;
        v_coin_grant := 0;

        IF v_clean_outcome NOT IN ('VOID', 'CANCELLED') AND NOT v_part.is_afk_ineligible THEN
            IF v_winner_side IS NULL THEN
                v_xp_grant := v_part_xp;
                v_coin_grant := 25;
            ELSIF v_part.team_side = v_winner_side THEN
                v_xp_grant := v_part_xp + v_win_bonus;
                v_coin_grant := 60;
            ELSE
                -- Active non-AFK losing team players still receive scaled participation XP/coins
                v_xp_grant := GREATEST(10, (v_part_xp * v_lose_bps) / 10000);
                v_coin_grant := 20;
            END IF;

            IF v_xp_grant > 0 THEN
                PERFORM public.fn_grant_xp_atomic(
                    v_part.user_id,
                    'PVP_MATCH_RESULT',
                    p_match_id::TEXT,
                    v_xp_grant,
                    'pvp_res_xp:' || p_match_id::TEXT || ':' || v_part.user_id::TEXT
                );
            END IF;

            IF v_coin_grant > 0 THEN
                PERFORM public.fn_adjust_wallet_atomic(
                    v_part.user_id,
                    'coins',
                    v_coin_grant,
                    'EARN',
                    'pvp_match_reward',
                    p_match_id::TEXT,
                    'pvp_res_coins:' || p_match_id::TEXT || ':' || v_part.user_id::TEXT
                );
            END IF;

            -- Update Hidden MMR (internal only; never exposed to players)
            v_delta_mmr := ROUND(v_k_factor * (
                CASE WHEN v_part.team_side = 1 THEN (v_score_1 - v_expected_1)
                     ELSE ((1.0 - v_score_1) - (1.0 - v_expected_1)) END
            ))::INTEGER;

            PERFORM public.fn_ensure_pvp_rating(v_part.user_id);
            UPDATE public.player_pvp_ratings
            SET hidden_mmr = LEAST(5000, GREATEST(100, hidden_mmr + v_delta_mmr)),
                rating_deviation = GREATEST(30, rating_deviation - 4),
                matches_played = matches_played + 1,
                wins = wins + CASE WHEN v_winner_side = v_part.team_side THEN 1 ELSE 0 END,
                losses = losses + CASE WHEN v_winner_side IS NOT NULL AND v_winner_side <> v_part.team_side THEN 1 ELSE 0 END,
                draws = draws + CASE WHEN v_winner_side IS NULL THEN 1 ELSE 0 END,
                last_match_id = p_match_id
            WHERE user_id = v_part.user_id;
        END IF;

        UPDATE public.pvp_match_participants
        SET xp_awarded = v_xp_grant,
            coins_awarded = v_coin_grant,
            reward_claimed = (v_xp_grant > 0 OR v_coin_grant > 0),
            is_active = FALSE
        WHERE id = v_part.id;
    END LOOP;

    UPDATE public.pvp_matches
    SET status = CASE WHEN v_clean_outcome = 'CANCELLED' THEN 'CANCELLED' ELSE 'COMPLETED' END,
        ended_at = NOW()
    WHERE id = p_match_id;

    UPDATE public.pvp_matchmaking_queue
    SET status = 'EXPIRED'
    WHERE matched_pvp_match_id = p_match_id
      AND status IN ('MATCH_FOUND', 'CONFIRMED', 'IN_MATCH');

    RETURN jsonb_build_object(
        'idempotent_replay', FALSE,
        'match_id', p_match_id,
        'outcome', v_clean_outcome,
        'winner_side', v_winner_side,
        'win_condition_type', COALESCE(NULLIF(TRIM(p_win_condition_type), ''), 'CONFIGURABLE_PENDING'),
        'duration_seconds', GREATEST(0, COALESCE(p_duration_seconds, 0))
    );
END;
$$;

-- ============================================================================
-- RPC 8: Team-Only Voice Room Initialization for DUO / SQUAD PvP Matches
-- (Strictly forbids SOLO PvP voice and isolates Side 1 vs Side 2)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.fn_voice_ensure_pvp_room(
    p_user_id UUID,
    p_pvp_match_id UUID,
    p_mic_enabled BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_match public.pvp_matches%ROWTYPE;
    v_part public.pvp_match_participants%ROWTYPE;
    v_room_id UUID;
BEGIN
    SELECT * INTO v_match FROM public.pvp_matches WHERE id = p_pvp_match_id;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'MATCH_NOT_FOUND', 'message', 'PvP match not found');
    END IF;

    IF v_match.team_mode NOT IN ('DUO', 'SQUAD') THEN
        RETURN jsonb_build_object('ok', false, 'code', 'VOICE_TEAM_MODE_ONLY', 'message', 'Voice chat is available only in DUO or SQUAD team modes');
    END IF;

    SELECT * INTO v_part
    FROM public.pvp_match_participants
    WHERE match_id = p_pvp_match_id AND user_id = p_user_id;
    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'NOT_MATCH_PARTICIPANT', 'message', 'Player does not belong to this PvP match');
    END IF;

    INSERT INTO public.voice_rooms (pvp_match_id, pvp_team_side, room_scope, status)
    VALUES (p_pvp_match_id, v_part.team_side, v_match.team_mode, 'ACTIVE')
    ON CONFLICT (pvp_match_id, pvp_team_side)
    WHERE pvp_match_id IS NOT NULL AND status = 'ACTIVE'
    DO NOTHING;

    SELECT id INTO v_room_id
    FROM public.voice_rooms
    WHERE pvp_match_id = p_pvp_match_id AND pvp_team_side = v_part.team_side AND status = 'ACTIVE'
    LIMIT 1;

    -- Sync all teammates on this team_side ONLY (never the opposing side)
    INSERT INTO public.voice_room_participants (room_id, user_id, player_number, mic_enabled, connection_state)
    SELECT
        v_room_id,
        mp.user_id,
        mp.player_slot,
        CASE WHEN mp.user_id = p_user_id THEN COALESCE(p_mic_enabled, FALSE) ELSE FALSE END,
        CASE WHEN mp.user_id = p_user_id AND COALESCE(p_mic_enabled, FALSE) THEN 'CONNECTED' ELSE 'MUTED' END
    FROM public.pvp_match_participants mp
    WHERE mp.match_id = p_pvp_match_id AND mp.team_side = v_part.team_side
    ON CONFLICT (room_id, user_id) DO UPDATE
    SET player_number = EXCLUDED.player_number,
        left_at = NULL,
        mic_enabled = CASE WHEN voice_room_participants.user_id = p_user_id THEN COALESCE(p_mic_enabled, FALSE) ELSE voice_room_participants.mic_enabled END,
        connection_state = CASE
            WHEN voice_room_participants.user_id = p_user_id THEN (CASE WHEN COALESCE(p_mic_enabled, FALSE) THEN 'CONNECTED' ELSE 'MUTED' END)
            ELSE voice_room_participants.connection_state
        END,
        updated_at = NOW();

    RETURN jsonb_build_object(
        'ok', true,
        'room_id', v_room_id,
        'room_scope', v_match.team_mode,
        'pvp_team_side', v_part.team_side
    );
END;
$$;

