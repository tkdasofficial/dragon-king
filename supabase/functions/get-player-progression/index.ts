import {
  corsHeaders,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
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

  const [progress, levels, levelCatalog, checkpoints, xp] = await Promise.all([
    service.from("player_progress").select("*").eq("user_id", user.id).single(),
    service.from("player_level_progress").select("*").eq("user_id", user.id),
    service.from("level_catalog").select("*").order("level_number"),
    service.from("player_checkpoints").select("*").eq("user_id", user.id),
    service.from("player_xp").select("*").eq("user_id", user.id).single(),
  ]);

  return jsonResponse({
    progress: progress.data,
    xp: xp.data,
    level_progress: levels.data ?? [],
    level_catalog: levelCatalog.data ?? [],
    checkpoints: checkpoints.data ?? [],
  });
});
