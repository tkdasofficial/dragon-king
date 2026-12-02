-- ============================================================================
-- Migration 0009: Catalog Seeds (APK Assets, Levels 1-5 + Future Boss Milestones,
--                 XP 1-100 Rules, Currencies, Store, Luck Royale, Dragon Pass,
--                 Events, Achievements, Leaderboards, Game Config & Feature Flags)
-- Idempotent ON CONFLICT DO UPDATE/NOTHING
-- ============================================================================

INSERT INTO public.currency_catalog (id, name, description, icon_key) VALUES
    ('coins', 'Gold Coins', 'Primary realm currency earned from stages, chests, crates, and events.', 'ic_coin'),
    ('gems', 'Crimson Gems', 'Rare volcanic crystal currency used for premium Dragon Pass, Luck Royale, and relics.', 'ic_red_hex_gem')
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, description = EXCLUDED.description;

INSERT INTO public.apk_asset_registry (asset_key, asset_type, min_app_version_code, fallback_asset_key) VALUES
    ('dragon_red_voxel', 'dragon_model', 1, NULL),
    ('skin_red_dragon_classic', 'dragon_skin', 1, 'skin_red_dragon_classic'),
    ('skin_red_dragon_cinder_lord', 'dragon_skin', 1, 'skin_red_dragon_classic'),
    ('skin_red_dragon_abyssal_wyrm', 'dragon_skin', 1, 'skin_red_dragon_classic'),
    ('cosmetic_classic_scales', 'cosmetic_aura', 1, 'cosmetic_classic_scales'),
    ('cosmetic_ember_aura', 'cosmetic_aura', 1, 'cosmetic_classic_scales'),
    ('cosmetic_crimson_crown', 'cosmetic_aura', 1, 'cosmetic_classic_scales'),
    ('cosmetic_void_halo', 'cosmetic_aura', 1, 'cosmetic_ember_aura'),
    ('ability_fire_breath', 'ability_vfx', 1, NULL),
    ('ability_tail_swipe', 'ability_vfx', 1, NULL),
    ('ability_wing_gust', 'ability_vfx', 1, NULL),
    ('boss_vorak', 'boss_model', 1, NULL),
    ('boss_zarvak', 'boss_model', 99, NULL),
    ('boss_drakor', 'boss_model', 199, NULL)
ON CONFLICT (asset_key) DO NOTHING;

INSERT INTO public.character_catalog (
    id, name, subtitle, description, rarity, base_max_hearts, base_power_percent,
    base_move_speed, base_jump_charges, max_level, apk_model_key, default_skin_id, is_starter
) VALUES (
    'char_red_dragon',
    'RED DRAGON',
    'Ignis Sovereign',
    'The fierce crimson wyrm of the Heaven Realm. Commands relentless fire breath, 360-degree tail swipes, and gale wing gusts.',
    'MYTHIC',
    5,
    100,
    5.20,
    2,
    3,
    'dragon_red_voxel',
    'skin_red_dragon_classic',
    TRUE
)
ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    description = EXCLUDED.description,
    apk_model_key = EXCLUDED.apk_model_key;

INSERT INTO public.item_catalog (
    id, name, description, category, rarity, is_equipable, equip_slot, required_character_id, apk_asset_key, icon_key, stackable
) VALUES
    ('cosmetic_classic_scales', 'Classic Crimson Scales', 'Original crimson voxel armor plating forged in the Emerald Foothills.', 'COSMETIC', 'COMMON', TRUE, 'CHARACTER_SKIN', 'char_red_dragon', 'cosmetic_classic_scales', 'ic_scales_crimson', FALSE),
    ('cosmetic_ember_aura', 'Ember Wing Aura', 'Smoldering cinders trail behind every mid-air wing flap.', 'COSMETIC', 'RARE', TRUE, 'AURA', 'char_red_dragon', 'cosmetic_ember_aura', 'ic_aura_ember', FALSE),
    ('cosmetic_crimson_crown', 'Cinderheart Crest', 'Forged obsidian crest won by braving the volcanic crucible.', 'COSMETIC', 'EPIC', TRUE, 'EMBLEM', 'char_red_dragon', 'cosmetic_crimson_crown', 'ic_crown_crimson', FALSE),
    ('cosmetic_void_halo', 'Abyssal Storm Halo', 'Crackling gale sigil born over the Shattered Abyss.', 'COSMETIC', 'LEGENDARY', TRUE, 'AURA', 'char_red_dragon', 'cosmetic_void_halo', 'ic_halo_void', FALSE),
    ('skin_red_dragon_cinder_lord', 'Cinder Lord Scales', 'Blackened basalt armor etched with molten gold veins.', 'SKIN', 'EPIC', TRUE, 'CHARACTER_SKIN', 'char_red_dragon', 'skin_red_dragon_cinder_lord', 'ic_skin_cinder', FALSE),
    ('skin_red_dragon_abyssal_wyrm', 'Abyssal Wyrm Aspect', 'Frost-blue astral scales forged in high-altitude storm clouds.', 'SKIN', 'LEGENDARY', TRUE, 'CHARACTER_SKIN', 'char_red_dragon', 'skin_red_dragon_abyssal_wyrm', 'ic_skin_abyssal', FALSE),
    ('consumable_xp_tome', 'Ancient Ember Tome', 'Grants +150 instant Account XP.', 'CONSUMABLE', 'RARE', FALSE, NULL, NULL, 'cosmetic_ember_aura', 'ic_xp_tome', TRUE),
    ('booster_coin_scroll', 'Golden Hoard Scroll', 'Collectible merchant relic redeemable for bonus coins.', 'BOOSTER', 'RARE', FALSE, NULL, NULL, 'cosmetic_classic_scales', 'ic_coin_scroll', TRUE)
ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    description = EXCLUDED.description,
    apk_asset_key = EXCLUDED.apk_asset_key;

INSERT INTO public.skin_catalog (id, character_id, item_id, name, description, rarity, apk_skin_key, shader_preset, is_default) VALUES
    ('skin_red_dragon_classic', 'char_red_dragon', 'cosmetic_classic_scales', 'Crimson Hatchling', 'Classic Red Dragon voxel plumage.', 'COMMON', 'skin_red_dragon_classic', 'standard', TRUE),
    ('skin_red_dragon_cinder_lord', 'char_red_dragon', 'skin_red_dragon_cinder_lord', 'Cinder Lord', 'Volcanic basalt scales glowing with forge heat.', 'EPIC', 'skin_red_dragon_cinder_lord', 'molten_rim', FALSE),
    ('skin_red_dragon_abyssal_wyrm', 'char_red_dragon', 'skin_red_dragon_abyssal_wyrm', 'Abyssal Wyrm', 'Tempest-touched azure dragon scales.', 'LEGENDARY', 'skin_red_dragon_abyssal_wyrm', 'astral_sheen', FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.ability_catalog (id, character_id, slot_index, name, description, cooldown_ms, unlock_character_level, apk_ability_key) VALUES
    ('ability_fire_breath', 'char_red_dragon', 1, 'Normal Fire Breath', 'Continuous directional flame torrent from the Dragon mouth.', 0, 1, 'ability_fire_breath'),
    ('ability_tail_swipe', 'char_red_dragon', 2, 'Tail Swipe', '360-degree radial tail strike dealing area damage and heavy knockback.', 1000, 1, 'ability_tail_swipe'),
    ('ability_wing_gust', 'char_red_dragon', 3, 'Wing Gust', 'Twin-wing shockwave knocking back enemies and igniting projectiles.', 1600, 1, 'ability_wing_gust')
ON CONFLICT (id) DO NOTHING;

-- Levels 1-5 (released) + future major Boss Milestones (Lv 10 VORAK, Lv 20 ZARVAK, Lv 30 DRAKOR)
INSERT INTO public.level_catalog (
    id, level_number, name, biome, difficulty, is_boss_level, boss_id, boss_name,
    world_width, world_height, is_released, unlock_requirement_level_id,
    first_clear_coin_reward, repeat_clear_coin_reward, first_clear_gem_reward,
    first_clear_xp, repeat_clear_xp, boss_defeat_bonus_xp, perfect_three_star_bonus_xp
) VALUES
    ('level-1', 1, 'THE EMERALD FOOTHILLS', 'EMERALD_FOOTHILLS', 'NORMAL', FALSE, NULL, NULL, 120, 32, TRUE, NULL, 150, 50, 10, 80, 30, 0, 40),
    ('level-2', 2, 'ASHEN STRONGHOLD', 'ASHEN_STRONGHOLD', 'NORMAL', FALSE, NULL, NULL, 130, 34, TRUE, 'level-1', 180, 65, 12, 95, 35, 0, 40),
    ('level-3', 3, 'THE FORSAKEN CITADEL', 'FORSAKEN_CITADEL', 'HARD', FALSE, 'CITADEL_WARDEN', 'CITADEL WARDEN', 145, 38, TRUE, 'level-2', 220, 80, 15, 110, 40, 25, 45),
    ('level-4', 4, 'THE SHATTERED ABYSS', 'SHATTERED_ABYSS', 'BOSS', TRUE, 'VORAK', 'VORAK', 165, 56, TRUE, 'level-3', 320, 110, 25, 150, 50, 60, 50),
    ('level-5', 5, 'THE CINDERHEART CRUCIBLE', 'CINDERHEART_CRUCIBLE', 'ELITE', TRUE, 'CRUCIBLE_CORE', 'MOLTEN FORGE GUARDIANS', 200, 70, TRUE, 'level-4', 420, 140, 35, 180, 65, 75, 60),
    ('level-10', 10, 'VORAK''S OBSIDIAN THRONE', 'SHATTERED_ABYSS', 'BOSS_MILESTONE', TRUE, 'VORAK', 'VORAK', 220, 72, FALSE, 'level-5', 650, 220, 50, 260, 90, 120, 80),
    ('level-20', 20, 'ZARVAK''S TEMPEST SPIRE', 'TEMPEST_SPIRE', 'BOSS_MILESTONE', TRUE, 'ZARVAK', 'ZARVAK', 240, 76, FALSE, 'level-10', 950, 320, 75, 380, 120, 180, 100),
    ('level-30', 30, 'DRAKOR''S ECLIPSE SANCTUM', 'ECLIPSE_SANCTUM', 'BOSS_MILESTONE', TRUE, 'DRAKOR', 'DRAKOR', 260, 80, FALSE, 'level-20', 1500, 500, 120, 550, 160, 260, 150)
ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    is_released = EXCLUDED.is_released,
    boss_name = EXCLUDED.boss_name;

INSERT INTO public.xp_rules (id, activity_type, xp_amount, daily_cap, cooldown_seconds, description) VALUES
    ('level_clear_first', 'LEVEL_CLEAR_FIRST', 80, NULL, 0, 'First-time stage clear base XP reward'),
    ('level_clear_repeat', 'LEVEL_CLEAR_REPEAT', 30, NULL, 0, 'Repeat stage clear base XP reward'),
    ('boss_defeat', 'BOSS_DEFEAT', 60, NULL, 0, 'Defeating a realm boss in combat'),
    ('daily_login', 'DAILY_LOGIN', 40, 40, 86400, 'Daily realm check-in XP'),
    ('mission_claim', 'MISSION_CLAIM', 35, NULL, 0, 'Claiming a daily/event mission objective'),
    ('achievement_unlock', 'ACHIEVEMENT_UNLOCK', 75, NULL, 0, 'Unlocking an account achievement'),
    ('three_star_clear', 'THREE_STAR_CLEAR', 40, NULL, 0, 'Clearing a stage with all 3 stars / full hearts'),
    ('coin_bonus_cap', 'COIN_COLLECTION_BONUS', 15, 150, 0, 'Bonus XP for coin collection streaks')
ON CONFLICT (id) DO UPDATE SET xp_amount = EXCLUDED.xp_amount;

INSERT INTO public.store_catalog (id, section, title, subtitle, sort_order) VALUES
    ('featured', 'FEATURED', 'FEATURED RELICS', 'Highlighted dragon cosmetics and seasonal bundles', 1),
    ('skins', 'SKINS', 'DRAGON SKINS', 'Voxel scale variants for your Red Dragon', 2),
    ('cosmetics', 'COSMETICS', 'COSMETICS & AURAS', 'Wing trails, embers, and battle crests', 3),
    ('boosters', 'BOOSTERS', 'TOMES & BOOSTERS', 'Account progression scrolls and realm boosts', 4)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.store_offers (
    id, store_section_id, item_id, title, description, currency_id, price, original_price, quantity, purchase_limit_per_player, is_featured, sort_order
) VALUES
    ('offer_cinder_lord_skin', 'skins', 'skin_red_dragon_cinder_lord', 'Cinder Lord Scales', 'Epic basalt & molten-gold dragon armor preset.', 'gems', 120, 160, 1, 1, TRUE, 1),
    ('offer_abyssal_wyrm_skin', 'skins', 'skin_red_dragon_abyssal_wyrm', 'Abyssal Wyrm Aspect', 'Legendary tempest azure dragon scales.', 'gems', 240, 300, 1, 1, TRUE, 2),
    ('offer_crimson_crown', 'cosmetics', 'cosmetic_crimson_crown', 'Cinderheart Crest', 'Forged obsidian crest displayed in Dragon Lobby.', 'coins', 450, 600, 1, 1, FALSE, 3),
    ('offer_void_halo', 'cosmetics', 'cosmetic_void_halo', 'Abyssal Storm Halo', 'Crackling gale sigil aura around your wings.', 'gems', 90, NULL, 1, 1, FALSE, 4),
    ('offer_xp_tome', 'boosters', 'consumable_xp_tome', 'Ancient Ember Tome', 'Collectible archive boosting your dragon mastery.', 'coins', 200, NULL, 1, NULL, FALSE, 5),
    ('offer_coin_scroll', 'boosters', 'booster_coin_scroll', 'Golden Hoard Scroll', 'Merchant guild seal granting +1 hoard token.', 'gems', 25, NULL, 1, NULL, FALSE, 6)
ON CONFLICT (id) DO UPDATE SET price = EXCLUDED.price, is_active = TRUE;

INSERT INTO public.royale_configs (id, name, description, currency_id, single_spin_cost, multi_spin_count, multi_spin_cost, pity_threshold, guaranteed_rarity) VALUES
    ('crimson_royale', 'CRIMSON LUCK ROYALE', 'Spin the ancient Dragon Forge wheel for rare skins, gems, coins, and XP.', 'coins', 100, 5, 450, 10, 'EPIC')
ON CONFLICT (id) DO NOTHING;

-- Seed Royale Prize Pool idempotently if empty
INSERT INTO public.royale_prize_pools (royale_id, reward_type, item_id, currency_id, reward_amount, rarity, weight, duplicate_refund_coins, is_grand_prize)
SELECT * FROM (VALUES
    ('crimson_royale', 'ITEM', 'skin_red_dragon_abyssal_wyrm', NULL, 1, 'LEGENDARY', 4, 400, TRUE),
    ('crimson_royale', 'ITEM', 'skin_red_dragon_cinder_lord', NULL, 1, 'EPIC', 10, 250, FALSE),
    ('crimson_royale', 'ITEM', 'cosmetic_void_halo', NULL, 1, 'LEGENDARY', 6, 300, TRUE),
    ('crimson_royale', 'ITEM', 'cosmetic_crimson_crown', NULL, 1, 'EPIC', 14, 180, FALSE),
    ('crimson_royale', 'GEMS', NULL, 'gems', 25, 'EPIC', 12, 0, FALSE),
    ('crimson_royale', 'GEMS', NULL, 'gems', 10, 'RARE', 20, 0, FALSE),
    ('crimson_royale', 'COINS', NULL, 'coins', 250, 'RARE', 18, 0, FALSE),
    ('crimson_royale', 'COINS', NULL, 'coins', 120, 'COMMON', 26, 0, FALSE),
    ('crimson_royale', 'XP', NULL, NULL, 75, 'COMMON', 24, 0, FALSE)
) AS v(royale_id, reward_type, item_id, currency_id, reward_amount, rarity, weight, duplicate_refund_coins, is_grand_prize)
WHERE NOT EXISTS (SELECT 1 FROM public.royale_prize_pools WHERE royale_id = 'crimson_royale');

INSERT INTO public.pass_seasons (id, season_number, title, subtitle, premium_price_gems, max_tier, xp_per_tier, starts_at, ends_at) VALUES
    ('season_1_cinderheart', 1, 'DRAGON PASS: CINDERHEART', 'Season 1 — Ascend the Volcanic Forge', 180, 10, 100, NOW() - INTERVAL '7 days', NOW() + INTERVAL '83 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.pass_tiers (season_id, tier_number, track, reward_type, item_id, reward_amount, reward_label) VALUES
    ('season_1_cinderheart', 1, 'FREE', 'COINS', NULL, 150, '150 Gold Coins'),
    ('season_1_cinderheart', 1, 'PREMIUM', 'GEMS', NULL, 20, '20 Crimson Gems'),
    ('season_1_cinderheart', 2, 'FREE', 'XP', NULL, 60, '60 Account XP'),
    ('season_1_cinderheart', 2, 'PREMIUM', 'ITEM', 'cosmetic_crimson_crown', 1, 'Cinderheart Crest'),
    ('season_1_cinderheart', 3, 'FREE', 'COINS', NULL, 220, '220 Gold Coins'),
    ('season_1_cinderheart', 3, 'PREMIUM', 'GEMS', NULL, 30, '30 Crimson Gems'),
    ('season_1_cinderheart', 4, 'FREE', 'GEMS', NULL, 15, '15 Crimson Gems'),
    ('season_1_cinderheart', 4, 'PREMIUM', 'ITEM', 'skin_red_dragon_cinder_lord', 1, 'Cinder Lord Scales'),
    ('season_1_cinderheart', 5, 'FREE', 'COINS', NULL, 400, '400 Gold Coins'),
    ('season_1_cinderheart', 5, 'PREMIUM', 'ITEM', 'skin_red_dragon_abyssal_wyrm', 1, 'Abyssal Wyrm Aspect')
ON CONFLICT (season_id, tier_number, track) DO NOTHING;

INSERT INTO public.pass_missions (id, season_id, title, description, mission_type, metric_key, target_value, pass_xp_reward) VALUES
    ('pm_clear_1', 'season_1_cinderheart', 'Flame Initiation', 'Complete any stage in Rank Mode.', 'DAILY', 'levels_completed', 1, 60),
    ('pm_enemies_10', 'season_1_cinderheart', 'Skirmish Sweep', 'Defeat 10 enemies across any stages.', 'WEEKLY', 'enemies_defeated', 10, 120),
    ('pm_vorak_1', 'season_1_cinderheart', 'Abyss Challenger', 'Defeat VORAK in The Shattered Abyss.', 'SEASONAL', 'bosses_defeated', 1, 200)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.events (id, title, summary, body, event_type, starts_at, ends_at, sort_order) VALUES
    ('evt_cinderheart_launch', 'Cinderheart Crucible Launch', 'Conquer Level 5 and claim realm forged rewards.', 'Brave the molten basalt catwalks of The Cinderheart Crucible! Complete missions below to claim extra Gold Coins, Crimson Gems, and Account XP.', 'MISSION_EVENT', NOW() - INTERVAL '1 day', NOW() + INTERVAL '60 days', 1),
    ('evt_daily_realm', 'Daily Dragon Trials', 'Daily check-in & combat streak challenges.', 'Return daily and prove your mastery in combat, exploration, and precision runs.', 'DAILY_LOGIN', NOW() - INTERVAL '1 day', NOW() + INTERVAL '365 days', 2)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.event_missions (id, event_id, title, description, metric_key, target_value, reward_coins, reward_gems, reward_xp, reward_item_id, sort_order) VALUES
    ('mission_daily_login', 'evt_daily_realm', 'Daily Realm Check-In', 'Enter Dragon King Lobby today.', 'daily_login', 1, 100, 5, 40, NULL, 1),
    ('mission_clear_any_stage', 'evt_daily_realm', 'Stage Conqueror', 'Complete at least 1 realm stage.', 'levels_completed', 1, 150, 5, 50, NULL, 2),
    ('mission_slay_warriors', 'evt_cinderheart_launch', 'Crimson Flame Sweep', 'Defeat 15 realm warriors.', 'enemies_defeated', 15, 250, 10, 80, NULL, 3),
    ('mission_ignite_crucible', 'evt_cinderheart_launch', 'Forge Explorer', 'Clear 5 stages total across the campaign.', 'levels_completed', 5, 500, 25, 150, 'cosmetic_crimson_crown', 4)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.achievement_catalog (id, title, description, category, metric_key, target_value, reward_coins, reward_gems, reward_xp, sort_order) VALUES
    ('ach_first_flight', 'First Flight', 'Complete your very first stage in Dragon King.', 'PROGRESSION', 'levels_completed', 1, 120, 5, 75, 1),
    ('ach_foothills_hoarder', 'Realm Hoarder', 'Collect 100 coins during gameplay runs.', 'COLLECTION', 'coins_collected', 100, 150, 5, 75, 2),
    ('ach_warrior_bane', 'Warrior Bane', 'Defeat 25 enemies using Dragon abilities.', 'COMBAT', 'enemies_defeated', 25, 220, 10, 90, 3),
    ('ach_vorak_slayer', 'Abyssal Conqueror', 'Defeat VORAK in The Shattered Abyss.', 'BOSS', 'bosses_defeated', 1, 350, 20, 150, 4),
    ('ach_crucible_master', 'Cinderheart Master', 'Complete all 5 launch stages.', 'PROGRESSION', 'levels_completed', 5, 500, 30, 200, 5)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.leaderboard_definitions (id, title, description, sort_direction, score_unit) VALUES
    ('lb_total_xp', 'TOP DRAGON CHAMPIONS (XP)', 'Ranked by total Account XP across Levels 1 to 100.', 'DESC', 'XP'),
    ('lb_highest_score', 'CAMPAIGN HIGH SCORE', 'Highest total stage clear & combat mastery points.', 'DESC', 'PTS'),
    ('lb_speed_clear', 'CINDERHEART MASTERS', 'Best combined stars and stage completion scores.', 'DESC', 'PTS')
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.game_config (key, value, description) VALUES
    ('xp_formula', '{"base": 100, "step": 20, "max_level": 100, "cumulative_max_xp": 196020}'::jsonb, 'Canonical XP Lv 1-100 formula'),
    ('upcoming_boss_milestones', '[{"level": 10, "boss": "VORAK", "status": "RESERVED"}, {"level": 20, "boss": "ZARVAK", "status": "RESERVED"}, {"level": 30, "boss": "DRAKOR", "status": "RESERVED"}]'::jsonb, 'Future boss level milestones'),
    ('client_sync_policy', '{"max_batch_ops": 25, "heartbeat_seconds": 180}'::jsonb, 'Android client sync cadence')
ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value;

INSERT INTO public.app_versions (version_code, version_name, min_supported_version_code, maintenance_mode, release_notes) VALUES
    (1, '1.0', 1, FALSE, 'Initial Dragon King Supabase LiveOps launch with Levels 1-5 & XP 1-100.')
ON CONFLICT (version_code) DO NOTHING;

INSERT INTO public.feature_flags (key, enabled, rollout_percentage, payload) VALUES
    ('store_enabled', TRUE, 100, '{}'::jsonb),
    ('luck_royale_enabled', TRUE, 100, '{}'::jsonb),
    ('dragon_pass_enabled', TRUE, 100, '{}'::jsonb),
    ('leaderboards_enabled', TRUE, 100, '{}'::jsonb),
    ('google_signin_enabled', TRUE, 100, '{}'::jsonb),
    ('gpgs_bridge_enabled', FALSE, 0, '{"note": "Future Google Play Games Services milestone"}'::jsonb)
ON CONFLICT (key) DO NOTHING;
