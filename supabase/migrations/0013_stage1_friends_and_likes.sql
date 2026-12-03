-- ============================================================================
-- Migration 0013: Stage 1 Batch B — Canonical Bilateral Friendships,
--                 Friend Requests & Single-Like-Per-User Profile Likes
-- Additive & idempotent. Never linked to team membership.
-- ============================================================================

ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS likes_count INTEGER NOT NULL DEFAULT 0 CHECK (likes_count >= 0);

-- 1. Canonical bilateral friendships (exactly 1 row per pair, user_low_id < user_high_id)
CREATE TABLE IF NOT EXISTS public.friendships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_low_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    user_high_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT friendships_ordered_pair CHECK (user_low_id < user_high_id),
    CONSTRAINT friendships_unique_pair UNIQUE (user_low_id, user_high_id)
);

CREATE INDEX IF NOT EXISTS idx_friendships_low ON public.friendships(user_low_id);
CREATE INDEX IF NOT EXISTS idx_friendships_high ON public.friendships(user_high_id);

-- 2. Friend requests (strictly validated; max 1 pending request per pair across both directions)
CREATE TABLE IF NOT EXISTS public.friend_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    receiver_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'rejected', 'cancelled')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    responded_at TIMESTAMPTZ,
    CONSTRAINT friend_requests_no_self CHECK (sender_id <> receiver_id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_friend_requests_unique_pending_pair
    ON public.friend_requests (LEAST(sender_id, receiver_id), GREATEST(sender_id, receiver_id))
    WHERE status = 'pending';

CREATE INDEX IF NOT EXISTS idx_friend_requests_receiver_pending
    ON public.friend_requests (receiver_id, created_at DESC)
    WHERE status = 'pending';

CREATE INDEX IF NOT EXISTS idx_friend_requests_sender_pending
    ON public.friend_requests (sender_id, created_at DESC)
    WHERE status = 'pending';

-- 3. Profile likes (strictly 1 like per liker -> target)
CREATE TABLE IF NOT EXISTS public.profile_likes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    liker_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    target_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT profile_likes_no_self CHECK (liker_id <> target_id),
    CONSTRAINT profile_likes_unique_pair UNIQUE (liker_id, target_id)
);

CREATE INDEX IF NOT EXISTS idx_profile_likes_target ON public.profile_likes(target_id);

-- 4. Atomic SECURITY DEFINER RPCs
CREATE OR REPLACE FUNCTION public.fn_send_friend_request(
    p_sender_id UUID,
    p_target_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_low UUID;
    v_high UUID;
    v_existing_id UUID;
    v_existing_sender UUID;
    v_target_exists BOOLEAN;
    v_new_id UUID;
BEGIN
    IF p_sender_id IS NULL OR p_target_id IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_ARGUMENT', 'message', 'Missing sender or target player ID');
    END IF;
    IF p_sender_id = p_target_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'SELF_REQUEST', 'message', 'Cannot send a friend request to yourself');
    END IF;

    SELECT EXISTS(SELECT 1 FROM public.profiles WHERE id = p_target_id AND is_banned = FALSE)
    INTO v_target_exists;
    IF NOT v_target_exists THEN
        RETURN jsonb_build_object('ok', false, 'code', 'TARGET_NOT_FOUND', 'message', 'Target player not found');
    END IF;

    v_low := LEAST(p_sender_id, p_target_id);
    v_high := GREATEST(p_sender_id, p_target_id);

    IF EXISTS(SELECT 1 FROM public.friendships WHERE user_low_id = v_low AND user_high_id = v_high) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'ALREADY_FRIENDS', 'message', 'Players are already friends');
    END IF;

    SELECT id, sender_id
    INTO v_existing_id, v_existing_sender
    FROM public.friend_requests
    WHERE LEAST(sender_id, receiver_id) = v_low
      AND GREATEST(sender_id, receiver_id) = v_high
      AND status = 'pending'
    FOR UPDATE;

    IF v_existing_id IS NOT NULL THEN
        IF v_existing_sender = p_sender_id THEN
            RETURN jsonb_build_object(
                'ok', true,
                'already_pending', true,
                'request_id', v_existing_id,
                'status', 'pending'
            );
        ELSE
            RETURN jsonb_build_object(
                'ok', false,
                'code', 'INCOMING_REQUEST_EXISTS',
                'request_id', v_existing_id,
                'message', 'This player already sent you a friend request'
            );
        END IF;
    END IF;

    INSERT INTO public.friend_requests (sender_id, receiver_id, status)
    VALUES (p_sender_id, p_target_id, 'pending')
    RETURNING id INTO v_new_id;

    RETURN jsonb_build_object(
        'ok', true,
        'already_pending', false,
        'request_id', v_new_id,
        'status', 'pending'
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.fn_respond_friend_request(
    p_user_id UUID,
    p_request_id UUID,
    p_decision TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_req public.friend_requests%ROWTYPE;
    v_norm TEXT := LOWER(TRIM(COALESCE(p_decision, '')));
    v_low UUID;
    v_high UUID;
BEGIN
    IF v_norm NOT IN ('accept', 'reject', 'cancel') THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_DECISION', 'message', 'Decision must be accept, reject, or cancel');
    END IF;

    SELECT * INTO v_req
    FROM public.friend_requests
    WHERE id = p_request_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'code', 'REQUEST_NOT_FOUND', 'message', 'Friend request not found');
    END IF;

    IF v_req.status <> 'pending' THEN
        RETURN jsonb_build_object('ok', false, 'code', 'REQUEST_NOT_PENDING', 'message', 'Friend request has already been handled');
    END IF;

    IF v_norm IN ('accept', 'reject') AND v_req.receiver_id <> p_user_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'FORBIDDEN', 'message', 'Only the recipient can accept or reject this request');
    END IF;

    IF v_norm = 'cancel' AND v_req.sender_id <> p_user_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'FORBIDDEN', 'message', 'Only the sender can cancel this request');
    END IF;

    IF v_norm = 'accept' THEN
        v_low := LEAST(v_req.sender_id, v_req.receiver_id);
        v_high := GREATEST(v_req.sender_id, v_req.receiver_id);

        UPDATE public.friend_requests
        SET status = 'accepted', responded_at = NOW()
        WHERE id = v_req.id;

        INSERT INTO public.friendships (user_low_id, user_high_id)
        VALUES (v_low, v_high)
        ON CONFLICT (user_low_id, user_high_id) DO NOTHING;

        RETURN jsonb_build_object(
            'ok', true,
            'request_id', v_req.id,
            'status', 'accepted',
            'friend_user_id', v_req.sender_id
        );
    ELSIF v_norm = 'reject' THEN
        UPDATE public.friend_requests
        SET status = 'rejected', responded_at = NOW()
        WHERE id = v_req.id;

        RETURN jsonb_build_object(
            'ok', true,
            'request_id', v_req.id,
            'status', 'rejected'
        );
    ELSE
        UPDATE public.friend_requests
        SET status = 'cancelled', responded_at = NOW()
        WHERE id = v_req.id;

        RETURN jsonb_build_object(
            'ok', true,
            'request_id', v_req.id,
            'status', 'cancelled'
        );
    END IF;
END;
$$;

CREATE OR REPLACE FUNCTION public.fn_delete_friendship(
    p_user_id UUID,
    p_friend_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_low UUID;
    v_high UUID;
    v_deleted INTEGER;
BEGIN
    IF p_user_id IS NULL OR p_friend_id IS NULL OR p_user_id = p_friend_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_ARGUMENT', 'message', 'Invalid friend target');
    END IF;

    v_low := LEAST(p_user_id, p_friend_id);
    v_high := GREATEST(p_user_id, p_friend_id);

    DELETE FROM public.friendships
    WHERE user_low_id = v_low AND user_high_id = v_high;
    GET DIAGNOSTICS v_deleted = ROW_COUNT;

    RETURN jsonb_build_object(
        'ok', true,
        'deleted', v_deleted > 0,
        'deleted_count', v_deleted
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.fn_like_player_profile(
    p_liker_id UUID,
    p_target_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_inserted BOOLEAN := FALSE;
    v_likes_count INTEGER := 0;
    v_row_id UUID;
BEGIN
    IF p_liker_id IS NULL OR p_target_id IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'code', 'INVALID_ARGUMENT', 'message', 'Missing player IDs');
    END IF;
    IF p_liker_id = p_target_id THEN
        RETURN jsonb_build_object('ok', false, 'code', 'SELF_LIKE', 'message', 'Cannot like your own profile');
    END IF;

    IF NOT EXISTS(SELECT 1 FROM public.profiles WHERE id = p_target_id AND is_banned = FALSE) THEN
        RETURN jsonb_build_object('ok', false, 'code', 'TARGET_NOT_FOUND', 'message', 'Target player not found');
    END IF;

    INSERT INTO public.profile_likes (liker_id, target_id)
    VALUES (p_liker_id, p_target_id)
    ON CONFLICT (liker_id, target_id) DO NOTHING
    RETURNING id INTO v_row_id;

    v_inserted := v_row_id IS NOT NULL;

    IF v_inserted THEN
        UPDATE public.profiles
        SET likes_count = likes_count + 1
        WHERE id = p_target_id
        RETURNING likes_count INTO v_likes_count;
    ELSE
        SELECT likes_count INTO v_likes_count
        FROM public.profiles
        WHERE id = p_target_id;
    END IF;

    RETURN jsonb_build_object(
        'ok', true,
        'already_liked', NOT v_inserted,
        'likes_count', COALESCE(v_likes_count, 0)
    );
END;
$$;

-- 5. RLS & Least-Privilege Role Grants
ALTER TABLE public.friendships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.friend_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.profile_likes ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS friendships_read_own ON public.friendships;
CREATE POLICY friendships_read_own ON public.friendships
    FOR SELECT USING (auth.uid() = user_low_id OR auth.uid() = user_high_id);

DROP POLICY IF EXISTS friendships_service_all ON public.friendships;
CREATE POLICY friendships_service_all ON public.friendships
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

DROP POLICY IF EXISTS friend_requests_read_own ON public.friend_requests;
CREATE POLICY friend_requests_read_own ON public.friend_requests
    FOR SELECT USING (auth.uid() = sender_id OR auth.uid() = receiver_id);

DROP POLICY IF EXISTS friend_requests_service_all ON public.friend_requests;
CREATE POLICY friend_requests_service_all ON public.friend_requests
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

DROP POLICY IF EXISTS profile_likes_read_own ON public.profile_likes;
CREATE POLICY profile_likes_read_own ON public.profile_likes
    FOR SELECT USING (auth.uid() = liker_id OR auth.uid() = target_id);

DROP POLICY IF EXISTS profile_likes_service_all ON public.profile_likes;
CREATE POLICY profile_likes_service_all ON public.profile_likes
    FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

GRANT ALL PRIVILEGES ON TABLE
    public.friendships,
    public.friend_requests,
    public.profile_likes
TO service_role;

GRANT SELECT ON TABLE
    public.friendships,
    public.friend_requests,
    public.profile_likes
TO authenticated;

REVOKE EXECUTE ON FUNCTION
    public.fn_send_friend_request(UUID, UUID),
    public.fn_respond_friend_request(UUID, UUID, TEXT),
    public.fn_delete_friendship(UUID, UUID),
    public.fn_like_player_profile(UUID, UUID)
FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION
    public.fn_send_friend_request(UUID, UUID),
    public.fn_respond_friend_request(UUID, UUID, TEXT),
    public.fn_delete_friendship(UUID, UUID),
    public.fn_like_player_profile(UUID, UUID)
TO service_role;
