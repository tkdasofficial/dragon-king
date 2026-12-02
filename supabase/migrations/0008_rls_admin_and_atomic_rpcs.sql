-- ============================================================================
-- Migration 0008: Row-Level Security (RLS) & Atomic Server Functions
-- ============================================================================

-- Helper: admin check
CREATE OR REPLACE FUNCTION public.is_admin_user()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.admin_roles WHERE user_id = auth.uid()
    );
$$;

-- Enable RLS on ALL tables
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.account_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_hud_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.item_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.character_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.skin_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ability_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.apk_asset_registry ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_characters ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_skins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_equipment ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_inventory ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.inventory_transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.currency_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_wallets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.level_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_level_progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_checkpoints ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.xp_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_xp ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.xp_transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.store_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.store_offers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.store_purchases ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.royale_configs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.royale_prize_pools ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.royale_spins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pass_seasons ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pass_tiers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pass_missions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_pass_progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pass_claims ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.event_missions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_event_progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.event_claims ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_mail ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.mail_attachments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.mail_claims ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_replies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.achievement_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.player_achievements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.leaderboard_definitions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.leaderboard_entries ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.game_config ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.feature_flags ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.security_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.integrity_checks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reward_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.edge_rate_limits ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.edge_idempotency_cache ENABLE ROW LEVEL SECURITY;

-- Public Read-Only Catalog & Config Policies (authenticated + anon read)
DO $$
DECLARE
    tbl TEXT;
    catalog_tables TEXT[] := ARRAY[
        'item_catalog', 'character_catalog', 'skin_catalog', 'ability_catalog',
        'apk_asset_registry', 'currency_catalog', 'level_catalog', 'xp_rules',
        'store_catalog', 'store_offers', 'royale_configs', 'royale_prize_pools',
        'pass_seasons', 'pass_tiers', 'pass_missions', 'events', 'event_missions',
        'achievement_catalog', 'leaderboard_definitions', 'game_config',
        'app_versions', 'feature_flags'
    ];
BEGIN
    FOREACH tbl IN ARRAY catalog_tables LOOP
        EXECUTE format('DROP POLICY IF EXISTS "public_read_%I" ON public.%I', tbl, tbl);
        EXECUTE format('CREATE POLICY "public_read_%I" ON public.%I FOR SELECT TO anon, authenticated USING (true)', tbl, tbl);
        EXECUTE format('DROP POLICY IF EXISTS "admin_all_%I" ON public.%I', tbl, tbl);
        EXECUTE format('CREATE POLICY "admin_all_%I" ON public.%I FOR ALL TO authenticated USING (public.is_admin_user()) WITH CHECK (public.is_admin_user())', tbl, tbl);
    END LOOP;
END $$;

-- Leaderboard Entries: readable by everyone; written only by service_role / Edge Functions
DROP POLICY IF EXISTS "leaderboard_entries_public_read" ON public.leaderboard_entries;
CREATE POLICY "leaderboard_entries_public_read" ON public.leaderboard_entries
    FOR SELECT TO anon, authenticated USING (true);

-- Player-Owned Read Policies (strict auth.uid() isolation; mutations go through Edge Functions / RPCs)
DROP POLICY IF EXISTS "profiles_select_own" ON public.profiles;
CREATE POLICY "profiles_select_own" ON public.profiles
    FOR SELECT TO authenticated USING (id = auth.uid() OR public.is_admin_user());

DROP POLICY IF EXISTS "profiles_update_own_safe" ON public.profiles;
CREATE POLICY "profiles_update_own_safe" ON public.profiles
    FOR UPDATE TO authenticated
    USING (id = auth.uid())
    WITH CHECK (id = auth.uid());

DROP POLICY IF EXISTS "account_links_select_own" ON public.account_links;
CREATE POLICY "account_links_select_own" ON public.account_links
    FOR SELECT TO authenticated USING (user_id = auth.uid());

DROP POLICY IF EXISTS "player_sessions_select_own" ON public.player_sessions;
CREATE POLICY "player_sessions_select_own" ON public.player_sessions
    FOR SELECT TO authenticated USING (user_id = auth.uid());

DROP POLICY IF EXISTS "player_settings_rw_own" ON public.player_settings;
CREATE POLICY "player_settings_rw_own" ON public.player_settings
    FOR ALL TO authenticated USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

DROP POLICY IF EXISTS "player_hud_settings_rw_own" ON public.player_hud_settings;
CREATE POLICY "player_hud_settings_rw_own" ON public.player_hud_settings
    FOR ALL TO authenticated USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Read-only own-rows for authoritative state (server writes via service_role Edge Functions)
DO $$
DECLARE
    tbl TEXT;
    own_readonly TEXT[] := ARRAY[
        'player_items', 'player_characters', 'player_skins', 'player_equipment',
        'player_inventory', 'inventory_transactions', 'player_wallets',
        'wallet_transactions', 'player_progress', 'player_level_progress',
        'player_checkpoints', 'player_xp', 'xp_transactions', 'store_purchases',
        'royale_spins', 'player_pass_progress', 'pass_claims',
        'player_event_progress', 'event_claims', 'player_mail', 'mail_claims',
        'player_achievements'
    ];
BEGIN
    FOREACH tbl IN ARRAY own_readonly LOOP
        EXECUTE format('DROP POLICY IF EXISTS "own_read_%I" ON public.%I', tbl, tbl);
        EXECUTE format('CREATE POLICY "own_read_%I" ON public.%I FOR SELECT TO authenticated USING (user_id = auth.uid() OR public.is_admin_user())', tbl, tbl);
    END LOOP;
END $$;

DROP POLICY IF EXISTS "mail_attachments_own_read" ON public.mail_attachments;
CREATE POLICY "mail_attachments_own_read" ON public.mail_attachments
    FOR SELECT TO authenticated USING (
        EXISTS (SELECT 1 FROM public.player_mail m WHERE m.id = mail_id AND m.user_id = auth.uid())
    );

DROP POLICY IF EXISTS "support_tickets_own_rw" ON public.support_tickets;
CREATE POLICY "support_tickets_own_rw" ON public.support_tickets
    FOR SELECT TO authenticated USING (user_id = auth.uid() OR public.is_admin_user());

DROP POLICY IF EXISTS "support_tickets_own_insert" ON public.support_tickets;
CREATE POLICY "support_tickets_own_insert" ON public.support_tickets
    FOR INSERT TO authenticated WITH CHECK (user_id = auth.uid());

DROP POLICY IF EXISTS "support_replies_own_read" ON public.support_replies;
CREATE POLICY "support_replies_own_read" ON public.support_replies
    FOR SELECT TO authenticated USING (
        EXISTS (SELECT 1 FROM public.support_tickets t WHERE t.id = ticket_id AND t.user_id = auth.uid())
        OR public.is_admin_user()
    );

-- Admin & Audit tables: strictly hidden from normal players
DROP POLICY IF EXISTS "admin_roles_self_or_super" ON public.admin_roles;
CREATE POLICY "admin_roles_self_or_super" ON public.admin_roles
    FOR SELECT TO authenticated USING (user_id = auth.uid() OR public.is_admin_user());

DROP POLICY IF EXISTS "security_events_admin_only" ON public.security_events;
CREATE POLICY "security_events_admin_only" ON public.security_events
    FOR SELECT TO authenticated USING (public.is_admin_user());

DROP POLICY IF EXISTS "reward_audit_logs_admin_only" ON public.reward_audit_logs;
CREATE POLICY "reward_audit_logs_admin_only" ON public.reward_audit_logs
    FOR SELECT TO authenticated USING (public.is_admin_user());

-- ============================================================================
-- Atomic Server RPCs (callable from Edge Functions with service_role)
-- ============================================================================

-- Initialize complete player defaults cleanly & idempotently
CREATE OR REPLACE FUNCTION public.fn_initialize_player_account(
    p_user_id UUID,
    p_username TEXT,
    p_age INTEGER DEFAULT NULL,
    p_account_type TEXT DEFAULT 'guest'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid TEXT;
    v_clean_username TEXT;
    v_welcome_mail_id UUID;
BEGIN
    v_clean_username := REGEXP_REPLACE(COALESCE(p_username, 'DragonHero'), '[^A-Za-z0-9_]', '', 'g');
    IF LENGTH(v_clean_username) < 3 THEN
        v_clean_username := 'Dragon' || SUBSTR(REPLACE(p_user_id::TEXT, '-', ''), 1, 6);
    END IF;
    v_clean_username := SUBSTR(v_clean_username, 1, 16);

    v_uid := 'DK-' || UPPER(SUBSTR(REPLACE(p_user_id::TEXT, '-', ''), 1, 8));

    -- Ensure unique normalized username if colliding
    IF EXISTS (
        SELECT 1 FROM public.profiles
        WHERE username_normalized = LOWER(v_clean_username) AND id <> p_user_id
    ) THEN
        v_clean_username := SUBSTR(v_clean_username, 1, 11) || '_' || UPPER(SUBSTR(REPLACE(p_user_id::TEXT, '-', ''), 1, 4));
    END IF;

    INSERT INTO public.profiles (id, player_uid, username, age, account_type)
    VALUES (p_user_id, v_uid, v_clean_username, p_age, COALESCE(p_account_type, 'guest'))
    ON CONFLICT (id) DO UPDATE SET
        last_login_at = NOW(),
        account_type = CASE WHEN public.profiles.account_type = 'guest' THEN EXCLUDED.account_type ELSE public.profiles.account_type END;

    INSERT INTO public.player_settings (user_id) VALUES (p_user_id) ON CONFLICT (user_id) DO NOTHING;
    INSERT INTO public.player_wallets (user_id, coins, gems) VALUES (p_user_id, 250, 15) ON CONFLICT (user_id) DO NOTHING;
    INSERT INTO public.player_xp (user_id, account_level, total_xp, current_level_xp, xp_to_next_level)
    VALUES (p_user_id, 1, 0, 0, 100) ON CONFLICT (user_id) DO NOTHING;

    INSERT INTO public.player_progress (user_id, selected_level_id, highest_unlocked_level)
    VALUES (p_user_id, 'level-1', 1) ON CONFLICT (user_id) DO NOTHING;

    -- Starter character, default skin & starter inventory items
    INSERT INTO public.player_characters (user_id, character_id, character_level)
    VALUES (p_user_id, 'char_red_dragon', 1) ON CONFLICT (user_id, character_id) DO NOTHING;

    INSERT INTO public.player_skins (user_id, skin_id, character_id)
    VALUES (p_user_id, 'skin_red_dragon_classic', 'char_red_dragon') ON CONFLICT (user_id, skin_id) DO NOTHING;

    INSERT INTO public.player_items (user_id, item_id, source)
    VALUES
        (p_user_id, 'cosmetic_classic_scales', 'starter'),
        (p_user_id, 'cosmetic_ember_aura', 'starter')
    ON CONFLICT (user_id, item_id) DO NOTHING;

    INSERT INTO public.player_inventory (user_id, item_id, quantity, is_equipped)
    VALUES
        (p_user_id, 'cosmetic_classic_scales', 1, TRUE),
        (p_user_id, 'cosmetic_ember_aura', 1, FALSE)
    ON CONFLICT (user_id, item_id) DO NOTHING;

    INSERT INTO public.player_equipment (user_id, equipped_character_id, equipped_skin_id, equipped_cosmetic_ids)
    VALUES (p_user_id, 'char_red_dragon', 'skin_red_dragon_classic', ARRAY['cosmetic_classic_scales'])
    ON CONFLICT (user_id) DO NOTHING;

    -- Unlock Level 1 by default
    INSERT INTO public.player_level_progress (user_id, level_id, unlocked)
    VALUES (p_user_id, 'level-1', TRUE)
    ON CONFLICT (user_id, level_id) DO NOTHING;

    -- Initialize Season 1 Dragon Pass row
    INSERT INTO public.player_pass_progress (user_id, season_id, pass_xp, current_tier, has_premium)
    SELECT p_user_id, id, 0, 1, FALSE
    FROM public.pass_seasons WHERE is_active = TRUE
    ON CONFLICT (user_id, season_id) DO NOTHING;

    -- Welcome Mail (only if mailbox currently has 0 messages)
    IF NOT EXISTS (SELECT 1 FROM public.player_mail WHERE user_id = p_user_id) THEN
        INSERT INTO public.player_mail (user_id, sender_name, category, title, body)
        VALUES (
            p_user_id,
            'HEAVEN REALM COMMAND',
            'WELCOME',
            'Welcome to Dragon King',
            'Greetings, Dragon Champion! Claim your starter realm supply crate below and ignite the Emerald Foothills.'
        )
        RETURNING id INTO v_welcome_mail_id;

        INSERT INTO public.mail_attachments (mail_id, attachment_type, amount, label)
        VALUES
            (v_welcome_mail_id, 'COINS', 300, '300 Gold Coins'),
            (v_welcome_mail_id, 'GEMS', 20, '20 Crimson Gems'),
            (v_welcome_mail_id, 'XP', 50, '50 Account XP');
    END IF;

    RETURN jsonb_build_object(
        'user_id', p_user_id,
        'player_uid', v_uid,
        'username', v_clean_username
    );
END;
$$;

-- Atomic XP grant with level-up calculation (1..100) and idempotency
CREATE OR REPLACE FUNCTION public.fn_grant_xp_atomic(
    p_user_id UUID,
    p_source_type TEXT,
    p_source_ref TEXT,
    p_xp_amount INTEGER,
    p_idempotency_key TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_existing RECORD;
    v_before RECORD;
    v_new_total BIGINT;
    v_calc RECORD;
BEGIN
    IF p_xp_amount <= 0 THEN
        RAISE EXCEPTION 'xp_amount must be positive';
    END IF;

    IF p_idempotency_key IS NOT NULL THEN
        SELECT * INTO v_existing
        FROM public.xp_transactions
        WHERE user_id = p_user_id AND idempotency_key = p_idempotency_key;
        IF FOUND THEN
            SELECT * INTO v_before FROM public.player_xp WHERE user_id = p_user_id;
            RETURN jsonb_build_object(
                'idempotent_replay', TRUE,
                'account_level', v_before.account_level,
                'total_xp', v_before.total_xp,
                'current_level_xp', v_before.current_level_xp,
                'xp_to_next_level', v_before.xp_to_next_level,
                'xp_granted', v_existing.xp_granted
            );
        END IF;
    END IF;

    SELECT * INTO v_before FROM public.player_xp WHERE user_id = p_user_id FOR UPDATE;
    IF NOT FOUND THEN
        INSERT INTO public.player_xp (user_id) VALUES (p_user_id)
        RETURNING * INTO v_before;
    END IF;

    v_new_total := LEAST(196020, v_before.total_xp + p_xp_amount);
    SELECT * INTO v_calc FROM public.fn_compute_level_from_total_xp(v_new_total);

    UPDATE public.player_xp
    SET account_level = v_calc.account_level,
        total_xp = v_new_total,
        current_level_xp = v_calc.current_level_xp,
        xp_to_next_level = v_calc.xp_to_next_level
    WHERE user_id = p_user_id;

    INSERT INTO public.xp_transactions (
        user_id, source_type, source_ref, xp_granted, total_xp_after, level_before, level_after, idempotency_key
    ) VALUES (
        p_user_id, p_source_type, p_source_ref, p_xp_amount, v_new_total, v_before.account_level, v_calc.account_level, p_idempotency_key
    );

    -- Also progress active Dragon Pass season XP proportionally (25% of earned account XP, min 5)
    UPDATE public.player_pass_progress p
    SET pass_xp = p.pass_xp + GREATEST(5, p_xp_amount / 2),
        current_tier = LEAST(s.max_tier, 1 + ((p.pass_xp + GREATEST(5, p_xp_amount / 2)) / s.xp_per_tier))
    FROM public.pass_seasons s
    WHERE p.user_id = p_user_id AND p.season_id = s.id AND s.is_active = TRUE;

    RETURN jsonb_build_object(
        'idempotent_replay', FALSE,
        'xp_granted', p_xp_amount,
        'level_before', v_before.account_level,
        'account_level', v_calc.account_level,
        'total_xp', v_new_total,
        'current_level_xp', v_calc.current_level_xp,
        'xp_to_next_level', v_calc.xp_to_next_level,
        'leveled_up', v_calc.account_level > v_before.account_level
    );
END;
$$;

-- Atomic Wallet adjustment (earn or spend with row lock)
CREATE OR REPLACE FUNCTION public.fn_adjust_wallet_atomic(
    p_user_id UUID,
    p_currency_id TEXT,
    p_delta BIGINT,
    p_tx_type TEXT,
    p_reason TEXT,
    p_reference_id TEXT DEFAULT NULL,
    p_idempotency_key TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_wallet RECORD;
    v_existing RECORD;
    v_new_balance BIGINT;
BEGIN
    IF p_idempotency_key IS NOT NULL THEN
        SELECT * INTO v_existing
        FROM public.wallet_transactions
        WHERE user_id = p_user_id AND idempotency_key = p_idempotency_key;
        IF FOUND THEN
            SELECT * INTO v_wallet FROM public.player_wallets WHERE user_id = p_user_id;
            RETURN jsonb_build_object(
                'idempotent_replay', TRUE,
                'coins', v_wallet.coins,
                'gems', v_wallet.gems
            );
        END IF;
    END IF;

    SELECT * INTO v_wallet FROM public.player_wallets WHERE user_id = p_user_id FOR UPDATE;
    IF NOT FOUND THEN
        INSERT INTO public.player_wallets (user_id) VALUES (p_user_id)
        RETURNING * INTO v_wallet;
    END IF;

    IF p_currency_id = 'coins' THEN
        v_new_balance := v_wallet.coins + p_delta;
        IF v_new_balance < 0 THEN
            RAISE EXCEPTION 'INSUFFICIENT_COINS';
        END IF;
        UPDATE public.player_wallets
        SET coins = v_new_balance,
            lifetime_coins_earned = lifetime_coins_earned + GREATEST(0, p_delta)
        WHERE user_id = p_user_id;
    ELSIF p_currency_id = 'gems' THEN
        v_new_balance := v_wallet.gems + p_delta;
        IF v_new_balance < 0 THEN
            RAISE EXCEPTION 'INSUFFICIENT_GEMS';
        END IF;
        UPDATE public.player_wallets
        SET gems = v_new_balance,
            lifetime_gems_earned = lifetime_gems_earned + GREATEST(0, p_delta)
        WHERE user_id = p_user_id;
    ELSE
        RAISE EXCEPTION 'INVALID_CURRENCY';
    END IF;

    INSERT INTO public.wallet_transactions (
        user_id, currency_id, delta, balance_after, tx_type, reason, reference_id, idempotency_key
    ) VALUES (
        p_user_id, p_currency_id, p_delta, v_new_balance, p_tx_type, p_reason, p_reference_id, p_idempotency_key
    );

    SELECT * INTO v_wallet FROM public.player_wallets WHERE user_id = p_user_id;
    RETURN jsonb_build_object(
        'idempotent_replay', FALSE,
        'coins', v_wallet.coins,
        'gems', v_wallet.gems,
        'delta', p_delta,
        'currency_id', p_currency_id
    );
END;
$$;
