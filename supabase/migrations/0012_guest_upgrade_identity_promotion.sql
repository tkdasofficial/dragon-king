-- ============================================================================
-- Migration 0012: Guest-to-Permanent Identity Promotion & Session Consistency
-- Clears auth.users.is_anonymous when a Guest account links HEAVEN Email or
-- Google Sign-In, and records auth.identities so future logins restore the
-- exact upgraded user_id and progression.
-- ============================================================================

CREATE OR REPLACE FUNCTION public.fn_promote_anonymous_user_identity(
    p_user_id UUID,
    p_provider TEXT,
    p_provider_subject TEXT,
    p_email TEXT DEFAULT NULL
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_provider TEXT := LOWER(TRIM(COALESCE(p_provider, '')));
    v_subject TEXT := TRIM(COALESCE(p_provider_subject, ''));
    v_email TEXT := NULLIF(LOWER(TRIM(COALESCE(p_email, ''))), '');
    v_now TIMESTAMPTZ := NOW();
BEGIN
    IF v_provider = '' THEN
        RETURN;
    END IF;

    UPDATE auth.users
    SET is_anonymous = FALSE,
        updated_at = v_now
    WHERE id = p_user_id
      AND is_anonymous = TRUE;

    IF v_provider IN ('google', 'email') AND v_subject <> '' THEN
        INSERT INTO auth.identities (
            provider_id,
            user_id,
            identity_data,
            provider,
            last_sign_in_at,
            created_at,
            updated_at
        )
        VALUES (
            v_subject,
            p_user_id,
            jsonb_strip_nulls(
                jsonb_build_object(
                    'sub', v_subject,
                    'provider_id', v_subject,
                    'email', v_email,
                    'email_verified', (v_email IS NOT NULL),
                    'phone_verified', FALSE
                )
            ),
            v_provider,
            v_now,
            v_now,
            v_now
        )
        ON CONFLICT (provider_id, provider) DO NOTHING;
    END IF;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.fn_promote_anonymous_user_identity(UUID, TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.fn_promote_anonymous_user_identity(UUID, TEXT, TEXT, TEXT) TO service_role;
