-- ============================================================================
-- Migration 0001: Extensions, Utility Triggers, Accounts, Links & Sessions
-- Safe & non-destructive (CREATE IF NOT EXISTS / additive schema only)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Timestamp auto-update helper
CREATE OR REPLACE FUNCTION public.tg_set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$;

-- ============================================================================
-- 1. ACCOUNTS & AUTHENTICATION
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    player_uid TEXT NOT NULL UNIQUE,
    username TEXT NOT NULL,
    username_normalized TEXT GENERATED ALWAYS AS (LOWER(TRIM(username))) STORED,
    age INTEGER CHECK (age IS NULL OR (age >= 5 AND age <= 120)),
    account_type TEXT NOT NULL DEFAULT 'guest' CHECK (account_type IN ('heaven', 'google', 'guest')),
    avatar_id TEXT NOT NULL DEFAULT 'avatar_red_dragon',
    frame_id TEXT NOT NULL DEFAULT 'frame_obsidian_gold',
    title_id TEXT NOT NULL DEFAULT 'title_ember_hatchling',
    bio TEXT NOT NULL DEFAULT '',
    country_code TEXT,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    is_banned BOOLEAN NOT NULL DEFAULT FALSE,
    ban_reason TEXT,
    last_login_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_sync_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT profiles_username_format CHECK (username ~ '^[A-Za-z0-9_]{3,16}$')
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_profiles_username_normalized ON public.profiles(username_normalized);
CREATE INDEX IF NOT EXISTS idx_profiles_player_uid ON public.profiles(player_uid);

CREATE TABLE IF NOT EXISTS public.account_links (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    provider TEXT NOT NULL CHECK (provider IN ('heaven', 'google', 'guest', 'google_play_games')),
    provider_subject TEXT NOT NULL,
    provider_email TEXT,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    linked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    UNIQUE (provider, provider_subject),
    UNIQUE (user_id, provider)
);

CREATE INDEX IF NOT EXISTS idx_account_links_user_id ON public.account_links(user_id);

CREATE TABLE IF NOT EXISTS public.player_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    device_model TEXT,
    app_version TEXT,
    platform TEXT NOT NULL DEFAULT 'android',
    ip_hash TEXT,
    session_state TEXT NOT NULL DEFAULT 'active' CHECK (session_state IN ('active', 'revoked', 'expired')),
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_player_sessions_user_id ON public.player_sessions(user_id, last_seen_at DESC);

-- Admin separation table (completely separate from normal player accounts)
CREATE TABLE IF NOT EXISTS public.admin_roles (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    role TEXT NOT NULL CHECK (role IN ('super_admin', 'liveops_admin', 'support_agent', 'moderator')),
    permissions TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    granted_by UUID REFERENCES auth.users(id),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ============================================================================
-- 2. SETTINGS & HUD CUSTOMIZATION
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.player_settings (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    movement_control_mode TEXT NOT NULL DEFAULT 'BUTTONS' CHECK (movement_control_mode IN ('BUTTONS', 'JOYSTICK')),
    joystick_mode TEXT NOT NULL DEFAULT 'FIXED' CHECK (joystick_mode IN ('FIXED', 'DYNAMIC')),
    jump_control_mode TEXT NOT NULL DEFAULT 'TAP' CHECK (jump_control_mode IN ('TAP', 'HOLD_CONTINUOUS')),
    view_distance NUMERIC(4,2) NOT NULL DEFAULT 1.00 CHECK (view_distance BETWEEN 0.70 AND 1.50),
    control_opacity NUMERIC(4,2) NOT NULL DEFAULT 0.90 CHECK (control_opacity BETWEEN 0.25 AND 1.00),
    graphics_quality TEXT NOT NULL DEFAULT 'MEDIUM',
    target_fps INTEGER NOT NULL DEFAULT 60 CHECK (target_fps IN (30, 60, 90)),
    shadows_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    dynamic_resolution BOOLEAN NOT NULL DEFAULT TRUE,
    auto_fps_fallback BOOLEAN NOT NULL DEFAULT TRUE,
    fps_overlay BOOLEAN NOT NULL DEFAULT FALSE,
    advanced_graphics_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    sound_settings_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    vibration_settings_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    notification_settings_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    settings_version INTEGER NOT NULL DEFAULT 1,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.player_hud_settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    element_id TEXT NOT NULL,
    offset_x_dp NUMERIC(7,2) NOT NULL DEFAULT 0,
    offset_y_dp NUMERIC(7,2) NOT NULL DEFAULT 0,
    scale NUMERIC(4,2) NOT NULL DEFAULT 1.00 CHECK (scale BETWEEN 0.50 AND 1.80),
    alpha NUMERIC(4,2) NOT NULL DEFAULT 0.90 CHECK (alpha BETWEEN 0.20 AND 1.00),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, element_id)
);

CREATE INDEX IF NOT EXISTS idx_player_hud_user ON public.player_hud_settings(user_id);

DROP TRIGGER IF EXISTS trg_profiles_updated_at ON public.profiles;
CREATE TRIGGER trg_profiles_updated_at BEFORE UPDATE ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_player_settings_updated_at ON public.player_settings;
CREATE TRIGGER trg_player_settings_updated_at BEFORE UPDATE ON public.player_settings
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_player_hud_settings_updated_at ON public.player_hud_settings;
CREATE TRIGGER trg_player_hud_settings_updated_at BEFORE UPDATE ON public.player_hud_settings
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();
