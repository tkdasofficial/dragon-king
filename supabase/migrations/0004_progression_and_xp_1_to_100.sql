-- ============================================================================
-- Migration 0004: Progression, Levels (incl. Future Boss Milestones), Checkpoints,
--                 and Full XP System (Level 1 to Level 100)
-- Formula: required_xp(level) = 100 + 20 * (level - 1) for level 1..99
-- Max level = 100 (~196,020 cumulative XP)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.level_catalog (
    id TEXT PRIMARY KEY,
    level_number INTEGER NOT NULL UNIQUE CHECK (level_number >= 1),
    name TEXT NOT NULL,
    biome TEXT NOT NULL,
    difficulty TEXT NOT NULL DEFAULT 'NORMAL',
    is_boss_level BOOLEAN NOT NULL DEFAULT FALSE,
    boss_id TEXT,
    boss_name TEXT,
    world_width INTEGER NOT NULL DEFAULT 150,
    world_height INTEGER NOT NULL DEFAULT 42,
    is_released BOOLEAN NOT NULL DEFAULT TRUE,
    unlock_requirement_level_id TEXT,
    first_clear_coin_reward INTEGER NOT NULL DEFAULT 150,
    repeat_clear_coin_reward INTEGER NOT NULL DEFAULT 50,
    first_clear_gem_reward INTEGER NOT NULL DEFAULT 10,
    first_clear_xp INTEGER NOT NULL DEFAULT 80,
    repeat_clear_xp INTEGER NOT NULL DEFAULT 30,
    boss_defeat_bonus_xp INTEGER NOT NULL DEFAULT 0,
    perfect_three_star_bonus_xp INTEGER NOT NULL DEFAULT 40,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.player_progress (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    selected_level_id TEXT NOT NULL DEFAULT 'level-1',
    highest_unlocked_level INTEGER NOT NULL DEFAULT 1,
    total_levels_completed INTEGER NOT NULL DEFAULT 0,
    total_clears INTEGER NOT NULL DEFAULT 0,
    total_coins_collected INTEGER NOT NULL DEFAULT 0,
    total_enemies_defeated INTEGER NOT NULL DEFAULT 0,
    total_bosses_defeated INTEGER NOT NULL DEFAULT 0,
    total_crates_burned INTEGER NOT NULL DEFAULT 0,
    total_braziers_lit INTEGER NOT NULL DEFAULT 0,
    total_play_time_seconds BIGINT NOT NULL DEFAULT 0,
    daily_login_streak INTEGER NOT NULL DEFAULT 1,
    last_daily_login_date DATE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.player_level_progress (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    level_id TEXT NOT NULL REFERENCES public.level_catalog(id) ON DELETE CASCADE,
    unlocked BOOLEAN NOT NULL DEFAULT FALSE,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    completion_count INTEGER NOT NULL DEFAULT 0,
    best_stars INTEGER NOT NULL DEFAULT 0 CHECK (best_stars BETWEEN 0 AND 3),
    best_hearts_remaining INTEGER NOT NULL DEFAULT 0,
    best_score INTEGER NOT NULL DEFAULT 0,
    best_time_seconds INTEGER,
    first_completed_at TIMESTAMPTZ,
    last_completed_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, level_id)
);

CREATE INDEX IF NOT EXISTS idx_player_level_progress_user ON public.player_level_progress(user_id);

CREATE TABLE IF NOT EXISTS public.player_checkpoints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    level_id TEXT NOT NULL REFERENCES public.level_catalog(id) ON DELETE CASCADE,
    checkpoint_index INTEGER NOT NULL DEFAULT 0,
    spawn_x NUMERIC(8,2) NOT NULL DEFAULT 0,
    spawn_y NUMERIC(8,2) NOT NULL DEFAULT 0,
    saved_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, level_id)
);

-- Configurable XP rules table
CREATE TABLE IF NOT EXISTS public.xp_rules (
    id TEXT PRIMARY KEY,
    activity_type TEXT NOT NULL,
    xp_amount INTEGER NOT NULL CHECK (xp_amount >= 0),
    daily_cap INTEGER,
    cooldown_seconds INTEGER NOT NULL DEFAULT 0,
    description TEXT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.player_xp (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    account_level INTEGER NOT NULL DEFAULT 1 CHECK (account_level BETWEEN 1 AND 100),
    total_xp BIGINT NOT NULL DEFAULT 0 CHECK (total_xp >= 0),
    current_level_xp INTEGER NOT NULL DEFAULT 0 CHECK (current_level_xp >= 0),
    xp_to_next_level INTEGER NOT NULL DEFAULT 100 CHECK (xp_to_next_level >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.xp_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    source_type TEXT NOT NULL,
    source_ref TEXT,
    xp_granted INTEGER NOT NULL CHECK (xp_granted > 0),
    total_xp_after BIGINT NOT NULL,
    level_before INTEGER NOT NULL,
    level_after INTEGER NOT NULL,
    idempotency_key TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_xp_tx_user_created ON public.xp_transactions(user_id, created_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_xp_tx_idemp
    ON public.xp_transactions(user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- Canonical XP curve computation function (Levels 1..100)
CREATE OR REPLACE FUNCTION public.fn_xp_required_for_level(p_level INTEGER)
RETURNS INTEGER
LANGUAGE plpgsql
IMMUTABLE
AS $$
BEGIN
    IF p_level < 1 OR p_level >= 100 THEN
        RETURN 0;
    END IF;
    RETURN 100 + (20 * (p_level - 1));
END;
$$;

CREATE OR REPLACE FUNCTION public.fn_compute_level_from_total_xp(p_total_xp BIGINT)
RETURNS TABLE(account_level INTEGER, current_level_xp INTEGER, xp_to_next_level INTEGER)
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    v_remaining BIGINT := GREATEST(0, COALESCE(p_total_xp, 0));
    v_lvl INTEGER := 1;
    v_req INTEGER := 100;
BEGIN
    WHILE v_lvl < 100 LOOP
        v_req := public.fn_xp_required_for_level(v_lvl);
        IF v_remaining >= v_req THEN
            v_remaining := v_remaining - v_req;
            v_lvl := v_lvl + 1;
        ELSE
            EXIT;
        END IF;
    END LOOP;

    IF v_lvl >= 100 THEN
        RETURN QUERY SELECT 100, 0, 0;
    ELSE
        RETURN QUERY SELECT v_lvl, v_remaining::INTEGER, public.fn_xp_required_for_level(v_lvl);
    END IF;
END;
$$;

DROP TRIGGER IF EXISTS trg_player_progress_updated_at ON public.player_progress;
CREATE TRIGGER trg_player_progress_updated_at BEFORE UPDATE ON public.player_progress
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_player_level_progress_updated_at ON public.player_level_progress;
CREATE TRIGGER trg_player_level_progress_updated_at BEFORE UPDATE ON public.player_level_progress
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_player_xp_updated_at ON public.player_xp;
CREATE TRIGGER trg_player_xp_updated_at BEFORE UPDATE ON public.player_xp
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();
