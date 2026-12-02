-- ============================================================================
-- Migration 0005: Store, Luck Royale, and Dragon Pass
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.store_catalog (
    id TEXT PRIMARY KEY,
    section TEXT NOT NULL CHECK (section IN ('FEATURED', 'SKINS', 'COSMETICS', 'BUNDLES', 'BOOSTERS', 'CURRENCIES')),
    title TEXT NOT NULL,
    subtitle TEXT NOT NULL DEFAULT '',
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.store_offers (
    id TEXT PRIMARY KEY,
    store_section_id TEXT NOT NULL REFERENCES public.store_catalog(id) ON DELETE CASCADE,
    item_id TEXT NOT NULL REFERENCES public.item_catalog(id),
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    currency_id TEXT NOT NULL REFERENCES public.currency_catalog(id),
    price BIGINT NOT NULL CHECK (price > 0),
    original_price BIGINT,
    quantity INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
    purchase_limit_per_player INTEGER,
    starts_at TIMESTAMPTZ,
    ends_at TIMESTAMPTZ,
    is_featured BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.store_purchases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    offer_id TEXT NOT NULL REFERENCES public.store_offers(id),
    item_id TEXT NOT NULL REFERENCES public.item_catalog(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    currency_id TEXT NOT NULL REFERENCES public.currency_catalog(id),
    total_paid BIGINT NOT NULL CHECK (total_paid > 0),
    idempotency_key TEXT NOT NULL,
    purchased_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_store_purchases_user ON public.store_purchases(user_id, offer_id);

-- Luck Royale
CREATE TABLE IF NOT EXISTS public.royale_configs (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    currency_id TEXT NOT NULL REFERENCES public.currency_catalog(id),
    single_spin_cost BIGINT NOT NULL CHECK (single_spin_cost > 0),
    multi_spin_count INTEGER NOT NULL DEFAULT 5 CHECK (multi_spin_count > 1),
    multi_spin_cost BIGINT NOT NULL CHECK (multi_spin_cost > 0),
    pity_threshold INTEGER NOT NULL DEFAULT 10,
    guaranteed_rarity TEXT NOT NULL DEFAULT 'EPIC',
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.royale_prize_pools (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    royale_id TEXT NOT NULL REFERENCES public.royale_configs(id) ON DELETE CASCADE,
    reward_type TEXT NOT NULL CHECK (reward_type IN ('ITEM', 'COINS', 'GEMS', 'XP')),
    item_id TEXT REFERENCES public.item_catalog(id),
    currency_id TEXT REFERENCES public.currency_catalog(id),
    reward_amount INTEGER NOT NULL DEFAULT 1 CHECK (reward_amount > 0),
    rarity TEXT NOT NULL CHECK (rarity IN ('COMMON', 'RARE', 'EPIC', 'LEGENDARY', 'MYTHIC')),
    weight INTEGER NOT NULL CHECK (weight > 0),
    duplicate_refund_coins INTEGER NOT NULL DEFAULT 100,
    is_grand_prize BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.royale_spins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    royale_id TEXT NOT NULL REFERENCES public.royale_configs(id),
    spin_count INTEGER NOT NULL CHECK (spin_count IN (1, 5, 10)),
    currency_id TEXT NOT NULL REFERENCES public.currency_catalog(id),
    total_cost BIGINT NOT NULL CHECK (total_cost > 0),
    pity_before INTEGER NOT NULL DEFAULT 0,
    pity_after INTEGER NOT NULL DEFAULT 0,
    results_json JSONB NOT NULL,
    idempotency_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, idempotency_key)
);

-- Dragon Pass
CREATE TABLE IF NOT EXISTS public.pass_seasons (
    id TEXT PRIMARY KEY,
    season_number INTEGER NOT NULL UNIQUE,
    title TEXT NOT NULL,
    subtitle TEXT NOT NULL,
    premium_price_gems BIGINT NOT NULL DEFAULT 499,
    max_tier INTEGER NOT NULL DEFAULT 20,
    xp_per_tier INTEGER NOT NULL DEFAULT 100,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.pass_tiers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    season_id TEXT NOT NULL REFERENCES public.pass_seasons(id) ON DELETE CASCADE,
    tier_number INTEGER NOT NULL CHECK (tier_number >= 1),
    track TEXT NOT NULL CHECK (track IN ('FREE', 'PREMIUM')),
    reward_type TEXT NOT NULL CHECK (reward_type IN ('COINS', 'GEMS', 'ITEM', 'XP')),
    item_id TEXT REFERENCES public.item_catalog(id),
    reward_amount INTEGER NOT NULL DEFAULT 1 CHECK (reward_amount > 0),
    reward_label TEXT NOT NULL,
    UNIQUE (season_id, tier_number, track)
);

CREATE TABLE IF NOT EXISTS public.pass_missions (
    id TEXT PRIMARY KEY,
    season_id TEXT NOT NULL REFERENCES public.pass_seasons(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    mission_type TEXT NOT NULL CHECK (mission_type IN ('DAILY', 'WEEKLY', 'SEASONAL')),
    metric_key TEXT NOT NULL,
    target_value INTEGER NOT NULL CHECK (target_value > 0),
    pass_xp_reward INTEGER NOT NULL CHECK (pass_xp_reward > 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.player_pass_progress (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    season_id TEXT NOT NULL REFERENCES public.pass_seasons(id) ON DELETE CASCADE,
    pass_xp INTEGER NOT NULL DEFAULT 0 CHECK (pass_xp >= 0),
    current_tier INTEGER NOT NULL DEFAULT 1 CHECK (current_tier >= 1),
    has_premium BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, season_id)
);

CREATE TABLE IF NOT EXISTS public.pass_claims (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    season_id TEXT NOT NULL REFERENCES public.pass_seasons(id) ON DELETE CASCADE,
    tier_number INTEGER NOT NULL,
    track TEXT NOT NULL CHECK (track IN ('FREE', 'PREMIUM')),
    claimed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, season_id, tier_number, track)
);
