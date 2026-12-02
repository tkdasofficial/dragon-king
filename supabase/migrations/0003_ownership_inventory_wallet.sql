-- ============================================================================
-- Migration 0003: Ownership, Inventory, Equipment, Economy & Wallets
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.player_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    item_id TEXT NOT NULL REFERENCES public.item_catalog(id) ON DELETE CASCADE,
    source TEXT NOT NULL DEFAULT 'system',
    acquired_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, item_id)
);

CREATE TABLE IF NOT EXISTS public.player_characters (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    character_id TEXT NOT NULL REFERENCES public.character_catalog(id) ON DELETE CASCADE,
    character_level INTEGER NOT NULL DEFAULT 1 CHECK (character_level BETWEEN 1 AND 3),
    unlocked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, character_id)
);

CREATE TABLE IF NOT EXISTS public.player_skins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    skin_id TEXT NOT NULL REFERENCES public.skin_catalog(id) ON DELETE CASCADE,
    character_id TEXT NOT NULL REFERENCES public.character_catalog(id) ON DELETE CASCADE,
    unlocked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, skin_id)
);

CREATE TABLE IF NOT EXISTS public.player_equipment (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    equipped_character_id TEXT NOT NULL REFERENCES public.character_catalog(id),
    equipped_skin_id TEXT REFERENCES public.skin_catalog(id),
    equipped_cosmetic_ids TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.player_inventory (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    item_id TEXT NOT NULL REFERENCES public.item_catalog(id) ON DELETE CASCADE,
    quantity INTEGER NOT NULL DEFAULT 1 CHECK (quantity >= 0),
    is_equipped BOOLEAN NOT NULL DEFAULT FALSE,
    acquired_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, item_id)
);

CREATE INDEX IF NOT EXISTS idx_player_inventory_user ON public.player_inventory(user_id);

CREATE TABLE IF NOT EXISTS public.inventory_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    item_id TEXT NOT NULL REFERENCES public.item_catalog(id) ON DELETE CASCADE,
    delta INTEGER NOT NULL,
    balance_after INTEGER NOT NULL,
    reason TEXT NOT NULL,
    source_ref TEXT,
    idempotency_key TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_inventory_tx_idemp
    ON public.inventory_transactions(user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.currency_catalog (
    id TEXT PRIMARY KEY CHECK (id IN ('coins', 'gems')),
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    icon_key TEXT NOT NULL,
    max_balance BIGINT NOT NULL DEFAULT 999999999
);

CREATE TABLE IF NOT EXISTS public.player_wallets (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    coins BIGINT NOT NULL DEFAULT 0 CHECK (coins >= 0),
    gems BIGINT NOT NULL DEFAULT 0 CHECK (gems >= 0),
    lifetime_coins_earned BIGINT NOT NULL DEFAULT 0 CHECK (lifetime_coins_earned >= 0),
    lifetime_gems_earned BIGINT NOT NULL DEFAULT 0 CHECK (lifetime_gems_earned >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.wallet_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    currency_id TEXT NOT NULL REFERENCES public.currency_catalog(id),
    delta BIGINT NOT NULL,
    balance_after BIGINT NOT NULL CHECK (balance_after >= 0),
    tx_type TEXT NOT NULL CHECK (tx_type IN ('EARN', 'SPEND', 'REFUND', 'ADMIN_GRANT', 'REWARD_CLAIM')),
    reason TEXT NOT NULL,
    reference_id TEXT,
    idempotency_key TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_wallet_tx_user_created ON public.wallet_transactions(user_id, created_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_wallet_tx_idemp
    ON public.wallet_transactions(user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

DROP TRIGGER IF EXISTS trg_player_equipment_updated_at ON public.player_equipment;
CREATE TRIGGER trg_player_equipment_updated_at BEFORE UPDATE ON public.player_equipment
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_player_inventory_updated_at ON public.player_inventory;
CREATE TRIGGER trg_player_inventory_updated_at BEFORE UPDATE ON public.player_inventory
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();

DROP TRIGGER IF EXISTS trg_player_wallets_updated_at ON public.player_wallets;
CREATE TRIGGER trg_player_wallets_updated_at BEFORE UPDATE ON public.player_wallets
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();
