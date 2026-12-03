import {
  corsHeaders,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  parseJsonBody,
  requireAuthenticatedUser,
} from "../_shared/core.ts";

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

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

  const url = new URL(req.url);
  const queryTargetId = url.searchParams.get("target_user_id")?.trim() ?? "";

  if (req.method === "POST") {
    const body = await parseJsonBody<{
      target_user_id?: string;
      username?: string;
      avatar_id?: string;
      frame_id?: string;
      title_id?: string;
      bio?: string;
    }>(req);

    // If querying another player's public profile
    const requestedTarget = String(body.target_user_id ?? queryTargetId).trim();
    if (requestedTarget && requestedTarget !== user.id) {
      return await buildOtherPlayerProfileResponse(service, user.id, requestedTarget);
    }

    const updates: Record<string, unknown> = {};
    if (body.username !== undefined) {
      const clean = String(body.username).trim();
      if (!/^[A-Za-z0-9_]{3,16}$/.test(clean)) {
        return errorResponse("INVALID_USERNAME", "Username must be 3-16 alphanumeric/underscore characters", 400);
      }
      const { data: conflict } = await service
        .from("profiles")
        .select("id")
        .eq("username_normalized", clean.toLowerCase())
        .neq("id", user.id)
        .maybeSingle();
      if (conflict) {
        return errorResponse("USERNAME_TAKEN", "Username is already claimed by another player", 409);
      }
      updates.username = clean;
    }
    if (body.avatar_id) updates.avatar_id = String(body.avatar_id).slice(0, 64);
    if (body.frame_id) updates.frame_id = String(body.frame_id).slice(0, 64);
    if (body.title_id) updates.title_id = String(body.title_id).slice(0, 64);
    if (body.bio !== undefined) updates.bio = String(body.bio).slice(0, 160);

    if (Object.keys(updates).length > 0) {
      await service.from("profiles").update(updates).eq("id", user.id);
    }
  } else if (queryTargetId && queryTargetId !== user.id) {
    return await buildOtherPlayerProfileResponse(service, user.id, queryTargetId);
  }

  const [profile, wallet, xp, progress, equipment, links] = await Promise.all([
    service.from("profiles").select("*").eq("id", user.id).single(),
    service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    service.from("player_xp").select("*").eq("user_id", user.id).single(),
    service.from("player_progress").select("*").eq("user_id", user.id).single(),
    service.from("player_equipment").select("*").eq("user_id", user.id).maybeSingle(),
    service.from("account_links").select("provider, provider_email, linked_at").eq("user_id", user.id),
  ]);

  return jsonResponse({
    profile: profile.data,
    wallet: wallet.data,
    xp: xp.data,
    progress: progress.data,
    equipment: equipment.data,
    account_links: links.data ?? [],
  });
});

async function buildOtherPlayerProfileResponse(
  service: ReturnType<typeof getServiceClient>,
  viewerUserId: string,
  targetUserId: string,
): Promise<Response> {
  if (!UUID_REGEX.test(targetUserId)) {
    return errorResponse("INVALID_TARGET", "Valid target_user_id is required", 400);
  }

  const low = viewerUserId < targetUserId ? viewerUserId : targetUserId;
  const high = viewerUserId < targetUserId ? targetUserId : viewerUserId;

  const [profileRes, xpRes, progRes, levelStarsRes, equipRes, friendshipRes, pendingRes, likedRes] = await Promise.all([
    service
      .from("profiles")
      .select("id, player_uid, username, avatar_id, frame_id, title_id, bio, likes_count, is_banned")
      .eq("id", targetUserId)
      .maybeSingle(),
    service.from("player_xp").select("account_level, total_xp").eq("user_id", targetUserId).maybeSingle(),
    service.from("player_progress").select("total_clears, highest_unlocked_level").eq("user_id", targetUserId).maybeSingle(),
    service.from("player_level_progress").select("best_stars").eq("user_id", targetUserId),
    service.from("player_equipment").select("equipped_character_id, equipped_cosmetic_ids").eq("user_id", targetUserId).maybeSingle(),
    service.from("friendships").select("id").eq("user_low_id", low).eq("user_high_id", high).maybeSingle(),
    service
      .from("friend_requests")
      .select("id, sender_id, receiver_id, status")
      .or(`and(sender_id.eq.${viewerUserId},receiver_id.eq.${targetUserId}),and(sender_id.eq.${targetUserId},receiver_id.eq.${viewerUserId})`)
      .eq("status", "pending")
      .maybeSingle(),
    service.from("profile_likes").select("id").eq("liker_id", viewerUserId).eq("target_id", targetUserId).maybeSingle(),
  ]);

  if (!profileRes.data || profileRes.data.is_banned) {
    return errorResponse("PROFILE_NOT_FOUND", "Player profile not found", 404);
  }

  const p = profileRes.data;
  const totalStars = (levelStarsRes.data ?? []).reduce(
    (acc, row) => acc + Number((row as { best_stars?: number | null }).best_stars ?? 0),
    0,
  );
  const cosmeticIds = equipRes.data?.equipped_cosmetic_ids;
  const equippedCosmeticId = Array.isArray(cosmeticIds) && cosmeticIds.length > 0
    ? String(cosmeticIds[0])
    : null;

  return jsonResponse({
    player_profile: {
      user_id: String(p.id),
      player_uid: String(p.player_uid ?? ""),
      username: String(p.username ?? "DragonHero"),
      avatar_id: String(p.avatar_id ?? "avatar_red_dragon"),
      frame_id: String(p.frame_id ?? "frame_obsidian_gold"),
      title_id: String(p.title_id ?? "title_ember_hatchling"),
      bio: String(p.bio ?? ""),
      account_level: Number(xpRes.data?.account_level ?? 1),
      total_xp: Number(xpRes.data?.total_xp ?? 0),
      total_level_clears: Number(progRes.data?.total_clears ?? 0),
      highest_unlocked_level: Number(progRes.data?.highest_unlocked_level ?? 1),
      total_stars: totalStars,
      equipped_character_id: String(equipRes.data?.equipped_character_id ?? "char_red_dragon"),
      equipped_cosmetic_id: equippedCosmeticId,
      likes_count: Number(p.likes_count ?? 0),
      liked_by_me: Boolean(likedRes.data),
      is_friend: Boolean(friendshipRes.data),
      incoming_request_id: pendingRes.data?.sender_id === targetUserId ? String(pendingRes.data.id) : null,
      outgoing_request_id: pendingRes.data?.sender_id === viewerUserId ? String(pendingRes.data.id) : null,
    },
  });
}
