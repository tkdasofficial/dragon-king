-- ============================================================================
-- Migration 0011: Online-Only Auth Hardening & Username Claim State
-- Safe & additive migration
-- ============================================================================

ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS username_claimed BOOLEAN NOT NULL DEFAULT FALSE;

-- Mark pre-existing non-placeholder accounts as having claimed usernames
UPDATE public.profiles
SET username_claimed = TRUE
WHERE username_claimed = FALSE
  AND username IS NOT NULL
  AND username !~ '^DragonHero'
  AND username !~ '^Dragon[0-9A-Fa-f]{6}$'
  AND username !~ '^Guest_[0-9A-Za-z]+$';

-- Harden fn_initialize_player_account so Guest and newly authenticated OTP/Google
-- accounts receive clean default identifiers and accurate username_claimed state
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
    v_account_type TEXT;
    v_claimed BOOLEAN;
    v_welcome_mail_id UUID;
    v_suffix TEXT;
BEGIN
    v_account_type := COALESCE(NULLIF(TRIM(p_account_type), ''), 'guest');
    IF v_account_type NOT IN ('heaven', 'google', 'guest') THEN
        v_account_type := 'guest';
    END IF;

    v_suffix := UPPER(SUBSTR(REPLACE(p_user_id::TEXT, '-', ''), 1, 6));
    v_clean_username := REGEXP_REPLACE(COALESCE(p_username, ''), '[^A-Za-z0-9_]', '', 'g');

    IF v_clean_username = '' OR v_clean_username = 'DragonHero' OR LENGTH(v_clean_username) < 3 THEN
        IF v_account_type = 'guest' THEN
            v_clean_username := 'Guest_' || v_suffix;
        ELSE
            v_clean_username := 'Dragon' || v_suffix;
        END IF;
        v_claimed := FALSE;
    ELSE
        v_clean_username := SUBSTR(v_clean_username, 1, 16);
        v_claimed := v_account_type <> 'guest'
            AND v_clean_username !~ '^DragonHero'
            AND v_clean_username !~ '^Dragon[0-9A-Fa-f]{6}$'
            AND v_clean_username !~ '^Guest_[0-9A-Za-z]+$';
    END IF;

    v_uid := 'DK-' || UPPER(SUBSTR(REPLACE(p_user_id::TEXT, '-', ''), 1, 8));

    -- Ensure unique normalized username if colliding with another player
    IF EXISTS (
        SELECT 1 FROM public.profiles
        WHERE username_normalized = LOWER(v_clean_username) AND id <> p_user_id
    ) THEN
        v_clean_username := SUBSTR(v_clean_username, 1, 11) || '_' || SUBSTR(v_suffix, 1, 4);
        v_claimed := FALSE;
    END IF;

    INSERT INTO public.profiles (id, player_uid, username, age, account_type, username_claimed, email_verified)
    VALUES (
        p_user_id,
        v_uid,
        v_clean_username,
        p_age,
        v_account_type,
        v_claimed,
        v_account_type IN ('heaven', 'google')
    )
    ON CONFLICT (id) DO UPDATE SET
        last_login_at = NOW(),
        account_type = CASE
            WHEN public.profiles.account_type = 'guest' AND EXCLUDED.account_type <> 'guest'
                THEN EXCLUDED.account_type
            ELSE public.profiles.account_type
        END,
        email_verified = CASE
            WHEN EXCLUDED.email_verified THEN TRUE
            ELSE public.profiles.email_verified
        END;

    INSERT INTO public.player_settings (user_id) VALUES (p_user_id) ON CONFLICT (user_id) DO NOTHING;
    INSERT INTO public.player_wallets (user_id, coins, gems) VALUES (p_user_id, 250, 15) ON CONFLICT (user_id) DO NOTHING;
    INSERT INTO public.player_xp (user_id, account_level, total_xp, current_level_xp, xp_to_next_level)
    VALUES (p_user_id, 1, 0, 0, 100) ON CONFLICT (user_id) DO NOTHING;

    INSERT INTO public.player_progress (user_id, selected_level_id, highest_unlocked_level)
    VALUES (p_user_id, 'level-1', 1) ON CONFLICT (user_id) DO NOTHING;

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

    INSERT INTO public.player_level_progress (user_id, level_id, unlocked)
    VALUES (p_user_id, 'level-1', TRUE)
    ON CONFLICT (user_id, level_id) DO NOTHING;

    INSERT INTO public.player_pass_progress (user_id, season_id, pass_xp, current_tier, has_premium)
    SELECT p_user_id, id, 0, 1, FALSE
    FROM public.pass_seasons WHERE is_active = TRUE
    ON CONFLICT (user_id, season_id) DO NOTHING;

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
        'username', v_clean_username,
        'username_claimed', v_claimed,
        'account_type', v_account_type
    );
END;
$$;

-- Protect sensitive profile columns from direct non-service_role PostgREST tampering
CREATE OR REPLACE FUNCTION public.fn_protect_profiles_columns()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF current_user NOT IN ('service_role', 'postgres', 'supabase_admin') THEN
        IF NEW.is_banned IS DISTINCT FROM OLD.is_banned
            OR NEW.ban_reason IS DISTINCT FROM OLD.ban_reason
            OR NEW.player_uid IS DISTINCT FROM OLD.player_uid
            OR NEW.account_type IS DISTINCT FROM OLD.account_type
            OR NEW.email_verified IS DISTINCT FROM OLD.email_verified
            OR NEW.username_claimed IS DISTINCT FROM OLD.username_claimed
            OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
            RAISE EXCEPTION 'PROTECTED_PROFILE_COLUMN';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_protect_profiles_columns ON public.profiles;
CREATE TRIGGER trg_protect_profiles_columns
BEFORE UPDATE ON public.profiles
FOR EACH ROW
EXECUTE FUNCTION public.fn_protect_profiles_columns();

REVOKE EXECUTE ON FUNCTION public.fn_protect_profiles_columns() FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION public.fn_check_auth_link_conflict(
    p_current_user_id UUID,
    p_email TEXT,
    p_google_sub TEXT DEFAULT NULL
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    IF p_email IS NOT NULL AND TRIM(p_email) <> '' THEN
        IF EXISTS (
            SELECT 1 FROM auth.users
            WHERE LOWER(email) = LOWER(TRIM(p_email))
              AND id <> p_current_user_id
        ) THEN
            RETURN TRUE;
        END IF;
    END IF;

    IF p_google_sub IS NOT NULL AND TRIM(p_google_sub) <> '' THEN
        IF EXISTS (
            SELECT 1 FROM public.account_links
            WHERE provider = 'google'
              AND provider_subject = TRIM(p_google_sub)
              AND user_id <> p_current_user_id
        ) THEN
            RETURN TRUE;
        END IF;
    END IF;

    RETURN FALSE;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.fn_check_auth_link_conflict(UUID, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.fn_check_auth_link_conflict(UUID, TEXT, TEXT) TO service_role;

