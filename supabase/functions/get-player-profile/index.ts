import {
  corsHeaders,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  parseJsonBody,
  requireAuthenticatedUser,
} from "../_shared/core.ts";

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

  if (req.method === "POST") {
    const body = await parseJsonBody<{ username?: string; avatar_id?: string; frame_id?: string; title_id?: string; bio?: string }>(req);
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
