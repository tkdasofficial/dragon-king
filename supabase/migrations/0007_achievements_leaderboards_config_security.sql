-- ============================================================================
-- Migration 0007: Achievements, Leaderboards, Configuration, Security & Audits
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.achievement_catalog (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN ('PROGRESSION', 'COMBAT', 'EXPLORATION', 'COLLECTION', 'BOSS')),
    metric_key TEXT NOT NULL,
    target_value INTEGER NOT NULL CHECK (target_value > 0),
    reward_coins INTEGER NOT NULL DEFAULT 0,
    reward_gems INTEGER NOT NULL DEFAULT 0,
    reward_xp INTEGER NOT NULL DEFAULT 0,
    reward_item_id TEXT REFERENCES public.item_catalog(id),
    gpgs_achievement_id TEXT, -- Future Google Play Games Services mapping
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.player_achievements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    achievement_id TEXT NOT NULL REFERENCES public.achievement_catalog(id) ON DELETE CASCADE,
    progress_value INTEGER NOT NULL DEFAULT 0 CHECK (progress_value >= 0),
    unlocked BOOLEAN NOT NULL DEFAULT FALSE,
    reward_claimed BOOLEAN NOT NULL DEFAULT FALSE,
    unlocked_at TIMESTAMPTZ,
    claimed_at TIMESTAMPTZ,
    UNIQUE (user_id, achievement_id)
);

CREATE TABLE IF NOT EXISTS public.leaderboard_definitions (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    sort_direction TEXT NOT NULL DEFAULT 'DESC' CHECK (sort_direction IN ('ASC', 'DESC')),
    score_unit TEXT NOT NULL DEFAULT 'PTS',
    level_id TEXT REFERENCES public.level_catalog(id),
    gpgs_leaderboard_id TEXT, -- Future Google Play Games Services mapping
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.leaderboard_entries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    leaderboard_id TEXT NOT NULL REFERENCES public.leaderboard_definitions(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    score BIGINT NOT NULL CHECK (score >= 0),
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    achieved_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (leaderboard_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_leaderboard_entries_rank
    ON public.leaderboard_entries(leaderboard_id, score DESC, achieved_at ASC);

-- Configuration & Feature Flags
CREATE TABLE IF NOT EXISTS public.game_config (
    key TEXT PRIMARY KEY,
    value JSONB NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.app_versions (
    version_code INTEGER PRIMARY KEY,
    version_name TEXT NOT NULL,
    min_supported_version_code INTEGER NOT NULL DEFAULT 1,
    maintenance_mode BOOLEAN NOT NULL DEFAULT FALSE,
    maintenance_message TEXT,
    release_notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.feature_flags (
    key TEXT PRIMARY KEY,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    rollout_percentage INTEGER NOT NULL DEFAULT 100 CHECK (rollout_percentage BETWEEN 0 AND 100),
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Security, Integrity, Rate Limiting & Audits
CREATE TABLE IF NOT EXISTS public.security_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    event_type TEXT NOT NULL,
    severity TEXT NOT NULL DEFAULT 'INFO' CHECK (severity IN ('INFO', 'WARN', 'HIGH', 'CRITICAL')),
    endpoint TEXT,
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_security_events_created ON public.security_events(created_at DESC);

CREATE TABLE IF NOT EXISTS public.integrity_checks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    check_type TEXT NOT NULL,
    passed BOOLEAN NOT NULL,
    client_payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    server_notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.reward_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    source_function TEXT NOT NULL,
    reward_type TEXT NOT NULL,
    reward_payload JSONB NOT NULL,
    idempotency_key TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.edge_rate_limits (
    user_id UUID NOT NULL,
    action_key TEXT NOT NULL,
    window_start TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    request_count INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, action_key)
);

CREATE TABLE IF NOT EXISTS public.edge_idempotency_cache (
    user_id UUID NOT NULL,
    endpoint TEXT NOT NULL,
    idempotency_key TEXT NOT NULL,
    status_code INTEGER NOT NULL,
    response_body JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, endpoint, idempotency_key)
);
