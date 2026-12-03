import {
  corsHeaders,
  enforceRateLimit,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  parseJsonBody,
  requireAuthenticatedUser,
} from "../_shared/core.ts";

interface PlayerSummary {
  user_id: string;
  player_uid: string;
  username: string;
  avatar_id: string;
  frame_id: string;
  title_id: string;
  account_level: number;
  likes_count: number;
  total_level_clears: number;
}

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

async function fetchPlayerSummaries(
  service: ReturnType<typeof getServiceClient>,
  userIds: string[],
): Promise<Map<string, PlayerSummary>> {
  const uniqueIds = Array.from(new Set(userIds.filter((id) => UUID_REGEX.test(id))));
  const result = new Map<string, PlayerSummary>();
  if (uniqueIds.length === 0) return result;

  const [profilesRes, xpRes, progressRes] = await Promise.all([
    service
      .from("profiles")
      .select("id, player_uid, username, avatar_id, frame_id, title_id, likes_count, is_banned")
      .in("id", uniqueIds),
    service
      .from("player_xp")
      .select("user_id, current_level")
      .in("user_id", uniqueIds),
    service
      .from("player_progress")
      .select("user_id, total_level_clears")
      .in("user_id", uniqueIds),
  ]);

  const xpMap = new Map<string, number>();
  for (const row of xpRes.data ?? []) {
    xpMap.set(String(row.user_id), Number(row.current_level ?? 1));
  }
  const progMap = new Map<string, number>();
  for (const row of progressRes.data ?? []) {
    progMap.set(String(row.user_id), Number(row.total_level_clears ?? 0));
  }

  for (const p of profilesRes.data ?? []) {
    if (p.is_banned) continue;
    const uid = String(p.id);
    result.set(uid, {
      user_id: uid,
      player_uid: String(p.player_uid ?? ""),
      username: String(p.username ?? "DragonHero"),
      avatar_id: String(p.avatar_id ?? "avatar_red_dragon"),
      frame_id: String(p.frame_id ?? "frame_obsidian_gold"),
      title_id: String(p.title_id ?? "title_ember_hatchling"),
      account_level: xpMap.get(uid) ?? 1,
      likes_count: Number(p.likes_count ?? 0),
      total_level_clears: progMap.get(uid) ?? 0,
    });
  }
  return result;
}

async function loadFriendsAndRequests(
  service: ReturnType<typeof getServiceClient>,
  userId: string,
) {
  const [friendshipsRes, incomingRes, outgoingRes] = await Promise.all([
    service
      .from("friendships")
      .select("id, user_low_id, user_high_id, created_at")
      .or(`user_low_id.eq.${userId},user_high_id.eq.${userId}`)
      .order("created_at", { ascending: false }),
    service
      .from("friend_requests")
      .select("id, sender_id, receiver_id, status, created_at")
      .eq("receiver_id", userId)
      .eq("status", "pending")
      .order("created_at", { ascending: false }),
    service
      .from("friend_requests")
      .select("id, sender_id, receiver_id, status, created_at")
      .eq("sender_id", userId)
      .eq("status", "pending")
      .order("created_at", { ascending: false }),
  ]);

  const friendPairs = (friendshipsRes.data ?? []).map((f) => ({
    friendshipId: String(f.id),
    friendUserId: String(f.user_low_id) === userId ? String(f.user_high_id) : String(f.user_low_id),
    sinceIso: String(f.created_at ?? ""),
  }));

  const otherUserIds = [
    ...friendPairs.map((p) => p.friendUserId),
    ...(incomingRes.data ?? []).map((r) => String(r.sender_id)),
    ...(outgoingRes.data ?? []).map((r) => String(r.receiver_id)),
  ];

  const summaries = await fetchPlayerSummaries(service, otherUserIds);

  const friends = friendPairs
    .map((pair) => {
      const s = summaries.get(pair.friendUserId);
      if (!s) return null;
      return {
        ...s,
        friendship_id: pair.friendshipId,
        since_iso: pair.sinceIso,
      };
    })
    .filter(Boolean);

  const incoming_requests = (incomingRes.data ?? [])
    .map((reqRow) => {
      const s = summaries.get(String(reqRow.sender_id));
      if (!s) return null;
      return {
        request_id: String(reqRow.id),
        sender: s,
        created_at: String(reqRow.created_at ?? ""),
      };
    })
    .filter(Boolean);

  const outgoing_requests = (outgoingRes.data ?? [])
    .map((reqRow) => {
      const s = summaries.get(String(reqRow.receiver_id));
      if (!s) return null;
      return {
        request_id: String(reqRow.id),
        receiver: s,
        created_at: String(reqRow.created_at ?? ""),
      };
    })
    .filter(Boolean);

  return {
    friends,
    incoming_requests,
    outgoing_requests,
  };
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "GET" && req.method !== "POST") {
    return errorResponse("METHOD_NOT_ALLOWED", "Use GET or POST", 405);
  }

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  await ensurePlayerInitialized(service, user);

  if (req.method === "GET") {
    const state = await loadFriendsAndRequests(service, user.id);
    return jsonResponse(state);
  }

  const body = await parseJsonBody<{
    action?: string;
    target_user_id?: string;
    target_player_uid?: string;
    query?: string;
    request_id?: string;
    decision?: string;
  }>(req);

  const action = String(body.action ?? "LIST").toUpperCase();

  if (action === "LIST") {
    const state = await loadFriendsAndRequests(service, user.id);
    return jsonResponse(state);
  }

  const rateErr = await enforceRateLimit(service, user.id, `social_${action}`, 40, 60);
  if (rateErr) return rateErr;

  if (action === "SEARCH_PLAYERS") {
    const rawQuery = String(body.query ?? "").trim().replace(/[%_,()]/g, "");
    const { data: rows } = rawQuery.length >= 1
      ? await service
          .from("profiles")
          .select("id")
          .eq("is_banned", false)
          .neq("id", user.id)
          .or(`username.ilike.%${rawQuery}%,player_uid.ilike.%${rawQuery}%`)
          .order("last_login_at", { ascending: false })
          .limit(12)
      : await service
          .from("profiles")
          .select("id")
          .eq("is_banned", false)
          .neq("id", user.id)
          .order("last_login_at", { ascending: false })
          .limit(12);

    const ids = (rows ?? []).map((r) => String(r.id));
    const summaries = await fetchPlayerSummaries(service, ids);
    const state = await loadFriendsAndRequests(service, user.id);
    const friendIds = new Set(state.friends.map((f: any) => f.user_id));
    const pendingOutgoingMap = new Map(
      state.outgoing_requests.map((r: any) => [r.receiver.user_id, r.request_id]),
    );
    const pendingIncomingMap = new Map(
      state.incoming_requests.map((r: any) => [r.sender.user_id, r.request_id]),
    );

    const players = ids
      .map((id) => summaries.get(id))
      .filter((s): s is PlayerSummary => Boolean(s))
      .map((s) => ({
        ...s,
        is_friend: friendIds.has(s.user_id),
        incoming_request_id: pendingIncomingMap.get(s.user_id) ?? null,
        outgoing_request_id: pendingOutgoingMap.get(s.user_id) ?? null,
      }));

    return jsonResponse({ players });
  }

  if (action === "SEND_REQUEST") {
    let targetId = String(body.target_user_id ?? "").trim();
    if (!UUID_REGEX.test(targetId) && body.target_player_uid) {
      const { data: byUid } = await service
        .from("profiles")
        .select("id")
        .eq("player_uid", String(body.target_player_uid).trim().toUpperCase())
        .maybeSingle();
      if (byUid?.id) targetId = String(byUid.id);
    }
    if (!UUID_REGEX.test(targetId)) {
      return errorResponse("INVALID_TARGET", "Valid target_user_id is required", 400);
    }

    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_send_friend_request", {
      p_sender_id: user.id,
      p_target_id: targetId,
    });
    if (rpcErr) {
      return errorResponse("SOCIAL_ERROR", rpcErr.message, 500);
    }
    if (!rpcRes?.ok) {
      return errorResponse(
        String(rpcRes?.code ?? "REQUEST_FAILED"),
        String(rpcRes?.message ?? "Unable to send friend request"),
        409,
      );
    }
    const state = await loadFriendsAndRequests(service, user.id);
    return jsonResponse({ ...rpcRes, ...state });
  }

  if (action === "RESPOND_REQUEST") {
    const requestId = String(body.request_id ?? "").trim();
    const decision = String(body.decision ?? "").trim().toLowerCase();
    if (!UUID_REGEX.test(requestId)) {
      return errorResponse("INVALID_REQUEST_ID", "Valid request_id is required", 400);
    }

    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_respond_friend_request", {
      p_user_id: user.id,
      p_request_id: requestId,
      p_decision: decision,
    });
    if (rpcErr) {
      return errorResponse("SOCIAL_ERROR", rpcErr.message, 500);
    }
    if (!rpcRes?.ok) {
      return errorResponse(
        String(rpcRes?.code ?? "RESPOND_FAILED"),
        String(rpcRes?.message ?? "Unable to process friend request"),
        409,
      );
    }
    const state = await loadFriendsAndRequests(service, user.id);
    return jsonResponse({ ...rpcRes, ...state });
  }

  if (action === "DELETE_FRIEND") {
    const targetId = String(body.target_user_id ?? "").trim();
    if (!UUID_REGEX.test(targetId)) {
      return errorResponse("INVALID_TARGET", "Valid target_user_id is required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_delete_friendship", {
      p_user_id: user.id,
      p_friend_id: targetId,
    });
    if (rpcErr) {
      return errorResponse("SOCIAL_ERROR", rpcErr.message, 500);
    }
    if (!rpcRes?.ok) {
      return errorResponse(
        String(rpcRes?.code ?? "DELETE_FAILED"),
        String(rpcRes?.message ?? "Unable to remove friend"),
        400,
      );
    }
    const state = await loadFriendsAndRequests(service, user.id);
    return jsonResponse({ ...rpcRes, ...state });
  }

  if (action === "LIKE_PROFILE") {
    const targetId = String(body.target_user_id ?? "").trim();
    if (!UUID_REGEX.test(targetId)) {
      return errorResponse("INVALID_TARGET", "Valid target_user_id is required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_like_player_profile", {
      p_liker_id: user.id,
      p_target_id: targetId,
    });
    if (rpcErr) {
      return errorResponse("LIKE_ERROR", rpcErr.message, 500);
    }
    if (!rpcRes?.ok) {
      return errorResponse(
        String(rpcRes?.code ?? "LIKE_FAILED"),
        String(rpcRes?.message ?? "Unable to like profile"),
        409,
      );
    }
    return jsonResponse(rpcRes);
  }

  return errorResponse("UNSUPPORTED_ACTION", "Unsupported social action", 400);
});
