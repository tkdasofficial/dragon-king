import {
  checkIdempotency,
  corsHeaders,
  enforceRateLimit,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  logRewardAudit,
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

  const rateErr = await enforceRateLimit(service, user.id, "grant-xp", 30, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{ rule_id?: string; source_ref?: string; idempotency_key?: string }>(req);
  const ruleId = String(body.rule_id ?? "").trim();
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key");
  if (!ruleId) return errorResponse("INVALID_INPUT", "rule_id is required", 400);

  const cached = await checkIdempotency(service, user.id, "grant-xp", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  const { data: rule } = await service
    .from("xp_rules")
    .select("*")
    .eq("id", ruleId)
    .eq("is_active", true)
    .maybeSingle();

  if (!rule) {
    await logSecurityEvent(service, user.id, "UNKNOWN_XP_RULE", "WARN", "grant-xp", { ruleId });
    return errorResponse("INVALID_RULE", "XP rule is not active or does not exist", 404);
  }

  // Enforce daily cap if defined
  if (rule.daily_cap != null) {
    const startOfDay = new Date();
    startOfDay.setUTCHours(0, 0, 0, 0);
    const { data: todayTx } = await service
      .from("xp_transactions")
      .select("xp_granted")
      .eq("user_id", user.id)
      .eq("source_type", rule.activity_type)
      .gte("created_at", startOfDay.toISOString());

    const usedToday = (todayTx ?? []).reduce((sum, row) => sum + Number(row.xp_granted ?? 0), 0);
    if (usedToday + rule.xp_amount > rule.daily_cap) {
      return errorResponse("DAILY_CAP_REACHED", "Daily XP cap reached for this activity", 429);
    }
  }

  const { data: xpResult, error: xpErr } = await service.rpc("fn_grant_xp_atomic", {
    p_user_id: user.id,
    p_source_type: rule.activity_type,
    p_source_ref: body.source_ref ?? ruleId,
    p_xp_amount: rule.xp_amount,
    p_idempotency_key: idempotencyKey ?? null,
  });

  if (xpErr) {
    return errorResponse("XP_GRANT_FAILED", xpErr.message, 500);
  }

  await logRewardAudit(service, user.id, "grant-xp", "XP", { ruleId, xpResult }, idempotencyKey);
  await storeIdempotency(service, user.id, "grant-xp", idempotencyKey, 200, xpResult);
  return jsonResponse(xpResult);
});
