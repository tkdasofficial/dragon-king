import {
  checkIdempotency,
  corsHeaders,
  enforceRateLimit,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  logSecurityEvent,
  parseJsonBody,
  requireAuthenticatedUser,
  storeIdempotency,
} from "../_shared/core.ts";

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "submit-score", 20, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{
    leaderboard_id?: string;
    score?: number;
    level_id?: string;
    metadata?: Record<string, unknown>;
    idempotency_key?: string;
  }>(req);

  const leaderboardId = String(body.leaderboard_id ?? "lb_highest_score").trim();
  const rawScore = Number(body.score ?? -1);
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key");

  const cached = await checkIdempotency(service, user.id, "submit-score", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  const { data: def } = await service
    .from("leaderboard_definitions")
    .select("*")
    .eq("id", leaderboardId)
    .eq("is_active", true)
    .maybeSingle();

  if (!def) return errorResponse("LEADERBOARD_NOT_FOUND", "Leaderboard not found", 404);

  // Sanity clamp & verify player progression
  if (!Number.isFinite(rawScore) || rawScore < 0 || rawScore > 5000000) {
    await logSecurityEvent(service, user.id, "IMPLAUSIBLE_SCORE", "HIGH", "submit-score", { leaderboardId, rawScore });
    return errorResponse("INVALID_SCORE", "Score out of valid bounds", 422);
  }

  const score = Math.trunc(rawScore);
  const { data: existing } = await service
    .from("leaderboard_entries")
    .select("score")
    .eq("leaderboard_id", leaderboardId)
    .eq("user_id", user.id)
    .maybeSingle();

  const shouldUpdate = !existing ||
    (def.sort_direction === "DESC" ? score > existing.score : score < existing.score);

  if (shouldUpdate) {
    await service.from("leaderboard_entries").upsert({
      leaderboard_id: leaderboardId,
      user_id: user.id,
      score,
      metadata: body.metadata ?? { level_id: body.level_id ?? null },
      achieved_at: new Date().toISOString(),
    }, { onConflict: "leaderboard_id,user_id" });
  }

  const resBody = {
    leaderboard_id: leaderboardId,
    submitted_score: score,
    best_score: shouldUpdate ? score : existing?.score ?? score,
    updated: shouldUpdate,
  };

  await storeIdempotency(service, user.id, "submit-score", idempotencyKey, 200, resBody);
  return jsonResponse(resBody);
});
