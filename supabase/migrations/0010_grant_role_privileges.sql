-- ============================================================================
-- Migration 0010: Role Schema, Table, Sequence & Function Grants
-- Ensures service_role (Edge Functions), authenticated, and anon have exact
-- SQL privileges matching the zero-trust RLS policies in Migration 0008.
-- ============================================================================

GRANT USAGE ON SCHEMA public TO anon, authenticated, service_role;

-- Edge Functions (service_role) need full access to all tables, sequences & RPCs
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO service_role;
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO service_role;
GRANT ALL PRIVILEGES ON ALL FUNCTIONS IN SCHEMA public TO service_role;

ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON SEQUENCES TO service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON FUNCTIONS TO service_role;

-- Tighten anon/authenticated baseline before applying explicit least-privilege grants
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM anon, authenticated;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM anon, authenticated;

-- Public read-only catalog, configuration, and leaderboard tables (anon + authenticated)
GRANT SELECT ON TABLE
    public.item_catalog,
    public.character_catalog,
    public.skin_catalog,
    public.ability_catalog,
    public.apk_asset_registry,
    public.currency_catalog,
    public.level_catalog,
    public.xp_rules,
    public.store_catalog,
    public.store_offers,
    public.royale_configs,
    public.royale_prize_pools,
    public.pass_seasons,
    public.pass_tiers,
    public.pass_missions,
    public.events,
    public.event_missions,
    public.achievement_catalog,
    public.leaderboard_definitions,
    public.leaderboard_entries,
    public.game_config,
    public.app_versions,
    public.feature_flags
TO anon, authenticated;

-- Authenticated player-owned read-only tables (filtered by auth.uid() RLS)
GRANT SELECT ON TABLE
    public.account_links,
    public.player_sessions,
    public.player_items,
    public.player_characters,
    public.player_skins,
    public.player_equipment,
    public.player_inventory,
    public.inventory_transactions,
    public.player_wallets,
    public.wallet_transactions,
    public.player_progress,
    public.player_level_progress,
    public.player_checkpoints,
    public.player_xp,
    public.xp_transactions,
    public.store_purchases,
    public.royale_spins,
    public.player_pass_progress,
    public.pass_claims,
    public.player_event_progress,
    public.event_claims,
    public.player_mail,
    public.mail_attachments,
    public.mail_claims,
    public.player_achievements,
    public.support_replies,
    public.admin_roles,
    public.security_events,
    public.reward_audit_logs
TO authenticated;

-- Authenticated player-editable tables matching RLS policies in 0008
GRANT SELECT, UPDATE (username, age, avatar_id, last_login_at) ON TABLE public.profiles TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.player_settings, public.player_hud_settings TO authenticated;
GRANT SELECT, INSERT ON TABLE public.support_tickets TO authenticated;

GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO authenticated;

-- Restrict SECURITY DEFINER atomic economy/account RPCs strictly to service_role
REVOKE EXECUTE ON FUNCTION
    public.fn_initialize_player_account(UUID, TEXT, INTEGER, TEXT),
    public.fn_grant_xp_atomic(UUID, TEXT, TEXT, INTEGER, TEXT),
    public.fn_adjust_wallet_atomic(UUID, TEXT, BIGINT, TEXT, TEXT, TEXT, TEXT)
FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION
    public.fn_initialize_player_account(UUID, TEXT, INTEGER, TEXT),
    public.fn_grant_xp_atomic(UUID, TEXT, TEXT, INTEGER, TEXT),
    public.fn_adjust_wallet_atomic(UUID, TEXT, BIGINT, TEXT, TEXT, TEXT, TEXT)
TO service_role;

GRANT EXECUTE ON FUNCTION
    public.is_admin_user(),
    public.fn_xp_required_for_level(INTEGER),
    public.fn_compute_level_from_total_xp(BIGINT)
TO anon, authenticated, service_role;
