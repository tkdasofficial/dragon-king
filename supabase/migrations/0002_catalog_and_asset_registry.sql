-- ============================================================================
-- Migration 0002: Server Catalogs & APK Asset Registry
-- Server owns definitions, metadata, unlock requirements & permissions.
-- APK owns visual voxel rigs, textures, animations & audio.
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.item_catalog (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN ('SKIN', 'COSMETIC', 'BUNDLE', 'CONSUMABLE', 'CURRENCY', 'BOOSTER', 'TICKET')),
    rarity TEXT NOT NULL DEFAULT 'COMMON' CHECK (rarity IN ('COMMON', 'RARE', 'EPIC', 'LEGENDARY', 'MYTHIC')),
    is_equipable BOOLEAN NOT NULL DEFAULT FALSE,
    equip_slot TEXT CHECK (equip_slot IS NULL OR equip_slot IN ('CHARACTER_SKIN', 'AURA', 'EMBLEM', 'TITLE', 'FRAME')),
    required_character_id TEXT,
    apk_asset_key TEXT NOT NULL,
    icon_key TEXT NOT NULL,
    stackable BOOLEAN NOT NULL DEFAULT TRUE,
    max_stack INTEGER NOT NULL DEFAULT 999999,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.character_catalog (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    subtitle TEXT NOT NULL DEFAULT '',
    description TEXT NOT NULL,
    rarity TEXT NOT NULL DEFAULT 'EPIC',
    base_max_hearts INTEGER NOT NULL DEFAULT 5,
    base_power_percent INTEGER NOT NULL DEFAULT 100,
    base_move_speed NUMERIC(4,2) NOT NULL DEFAULT 5.20,
    base_jump_charges INTEGER NOT NULL DEFAULT 2,
    max_level INTEGER NOT NULL DEFAULT 3,
    apk_model_key TEXT NOT NULL,
    default_skin_id TEXT,
    is_starter BOOLEAN NOT NULL DEFAULT FALSE,
    unlock_requirement_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.skin_catalog (
    id TEXT PRIMARY KEY,
    character_id TEXT NOT NULL REFERENCES public.character_catalog(id) ON DELETE CASCADE,
    item_id TEXT REFERENCES public.item_catalog(id) ON DELETE SET NULL,
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    rarity TEXT NOT NULL DEFAULT 'COMMON' CHECK (rarity IN ('COMMON', 'RARE', 'EPIC', 'LEGENDARY', 'MYTHIC')),
    apk_skin_key TEXT NOT NULL,
    shader_preset TEXT NOT NULL DEFAULT 'standard',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.ability_catalog (
    id TEXT PRIMARY KEY,
    character_id TEXT NOT NULL REFERENCES public.character_catalog(id) ON DELETE CASCADE,
    slot_index INTEGER NOT NULL CHECK (slot_index BETWEEN 1 AND 6),
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    cooldown_ms INTEGER NOT NULL DEFAULT 0,
    unlock_character_level INTEGER NOT NULL DEFAULT 1,
    apk_ability_key TEXT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (character_id, slot_index)
);

CREATE TABLE IF NOT EXISTS public.apk_asset_registry (
    asset_key TEXT PRIMARY KEY,
    asset_type TEXT NOT NULL CHECK (asset_type IN ('dragon_model', 'dragon_skin', 'cosmetic_aura', 'ability_vfx', 'boss_model', 'level_bundle', 'icon')),
    min_app_version_code INTEGER NOT NULL DEFAULT 1,
    bundle_group TEXT NOT NULL DEFAULT 'core_apk',
    checksum_hint TEXT,
    fallback_asset_key TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_item_catalog_updated_at ON public.item_catalog;
CREATE TRIGGER trg_item_catalog_updated_at BEFORE UPDATE ON public.item_catalog
FOR EACH ROW EXECUTE FUNCTION public.tg_set_updated_at();
