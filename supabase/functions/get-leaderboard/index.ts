import {
  corsHeaders,
  errorResponse,
  getServiceClient,
  jsonResponse,
} from "../_shared/core.ts";

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "GET" && req.method !== "POST") {
    return errorResponse("METHOD_NOT_ALLOWED", "Use GET or POST", 405);
  }

  const service = getServiceClient();
  const url = new URL(req.url);
  const leaderboardId = url.searchParams.get("leaderboard_id") ?? "lb_total_xp";
  const limit = Math.min(100, Math.max(5, Number(url.searchParams.get("limit") ?? 25)));

  const { data: def } = await service
    .from("leaderboard_definitions")
    .select("*")
    .eq("id", leaderboardId)
    .maybeSingle();

  if (!def) return errorResponse("LEADERBOARD_NOT_FOUND", "Leaderboard not found", 404);

  const { data: entries } = await service
    .from("leaderboard_entries")
    .select("user_id, score, achieved_at, profiles(player_uid, username, avatar_id)")
    .eq("leaderboard_id", leaderboardId)
    .order("score", { ascending: def.sort_direction === "ASC" })
    .limit(limit);

  const ranked = (entries ?? []).map((row, idx) => ({
    rank: idx + 1,
    user_id: row.user_id,
    score: row.score,
    achieved_at: row.achieved_at,
    profile: row.profiles,
  }));

  return jsonResponse({
    leaderboard: def,
    entries: ranked,
  });
});
