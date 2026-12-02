-- ============================================================================
-- Migration 0006: Events, Missions, Mail, and Support
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.events (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    summary TEXT NOT NULL,
    body TEXT NOT NULL,
    event_type TEXT NOT NULL CHECK (event_type IN ('DAILY_LOGIN', 'MISSION_EVENT', 'NEWS', 'BOSS_HUNT')),
    banner_key TEXT,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.event_missions (
    id TEXT PRIMARY KEY,
    event_id TEXT NOT NULL REFERENCES public.events(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    metric_key TEXT NOT NULL,
    target_value INTEGER NOT NULL CHECK (target_value > 0),
    reward_coins INTEGER NOT NULL DEFAULT 0,
    reward_gems INTEGER NOT NULL DEFAULT 0,
    reward_xp INTEGER NOT NULL DEFAULT 0,
    reward_item_id TEXT REFERENCES public.item_catalog(id),
    sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.player_event_progress (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    event_id TEXT NOT NULL REFERENCES public.events(id) ON DELETE CASCADE,
    mission_id TEXT NOT NULL REFERENCES public.event_missions(id) ON DELETE CASCADE,
    progress_value INTEGER NOT NULL DEFAULT 0 CHECK (progress_value >= 0),
    claimed BOOLEAN NOT NULL DEFAULT FALSE,
    claimed_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, mission_id)
);

CREATE TABLE IF NOT EXISTS public.event_claims (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    event_id TEXT NOT NULL REFERENCES public.events(id) ON DELETE CASCADE,
    mission_id TEXT NOT NULL,
    reward_snapshot JSONB NOT NULL,
    idempotency_key TEXT NOT NULL,
    claimed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, event_id, mission_id)
);

-- Mail & Attachments
CREATE TABLE IF NOT EXISTS public.player_mail (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    sender_name TEXT NOT NULL DEFAULT 'DRAGON KING COMMAND',
    category TEXT NOT NULL DEFAULT 'SYSTEM' CHECK (category IN ('SYSTEM', 'REWARD', 'EVENT', 'SUPPORT', 'WELCOME')),
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_player_mail_user_created ON public.player_mail(user_id, is_deleted, created_at DESC);

CREATE TABLE IF NOT EXISTS public.mail_attachments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    mail_id UUID NOT NULL REFERENCES public.player_mail(id) ON DELETE CASCADE,
    attachment_type TEXT NOT NULL CHECK (attachment_type IN ('COINS', 'GEMS', 'XP', 'ITEM')),
    item_id TEXT REFERENCES public.item_catalog(id),
    amount INTEGER NOT NULL DEFAULT 1 CHECK (amount > 0),
    label TEXT NOT NULL,
    claimed BOOLEAN NOT NULL DEFAULT FALSE,
    claimed_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.mail_claims (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    mail_id UUID NOT NULL REFERENCES public.player_mail(id) ON DELETE CASCADE,
    attachment_id UUID NOT NULL REFERENCES public.mail_attachments(id) ON DELETE CASCADE,
    claimed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, attachment_id)
);

-- Support Tickets & Replies
CREATE TABLE IF NOT EXISTS public.support_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    player_uid TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN ('ACCOUNT', 'BUG_REPORT', 'PURCHASE', 'GAMEPLAY', 'APPEAL', 'OTHER')),
    subject TEXT NOT NULL,
    description TEXT NOT NULL,
    device_info JSONB NOT NULL DEFAULT '{}'::jsonb,
    status TEXT NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'IN_REVIEW', 'WAITING_PLAYER', 'RESOLVED', 'CLOSED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.support_replies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES public.support_tickets(id) ON DELETE CASCADE,
    author_user_id UUID REFERENCES auth.users(id),
    author_type TEXT NOT NULL CHECK (author_type IN ('PLAYER', 'SUPPORT_AGENT', 'SYSTEM')),
    message TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_player_event_progress_updated_at ON public.player_event_progress;
CREATE TRIGGER trg_player_event_progress_updated_at BEFORE UPDATE ON public.player_event_progress
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_support_tickets_updated_at ON public.support_tickets;
CREATE TRIGGER trg_support_tickets_updated_at BEFORE UPDATE ON public.support_tickets
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();
