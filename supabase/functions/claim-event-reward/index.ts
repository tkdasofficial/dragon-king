import {
  checkIdempotency,
  corsHeaders,
  enforceRateLimit,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  grantItemToPlayer,
  jsonResponse,
  logRewardAudit,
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

  const rateErr = await enforceRateLimit(service, user.id, "claim-event-reward", 20, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{ event_id?: string; mission_id?: string; idempotency_key?: string }>(req);
  const missionId = String(body.mission_id ?? "").trim();
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key") ?? missionId;

  if (!missionId) return errorResponse("INVALID_INPUT", "mission_id is required", 400);

  const cached = await checkIdempotency(service, user.id, "claim-event-reward", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  const { data: mission } = await service.from("event_missions").select("*, events(*)").eq("id", missionId).maybeSingle();
  if (!mission) return errorResponse("MISSION_NOT_FOUND", "Event mission does not exist", 404);

  const { data: existingClaim } = await service
    .from("event_claims")
    .select("id")
    .eq("user_id", user.id)
    .eq("event_id", mission.event_id)
    .eq("mission_id", missionId)
    .maybeSingle();

  if (existingClaim) return errorResponse("ALREADY_CLAIMED", "Event mission reward already claimed", 409);

  // Verify mission metric from authoritative player_progress unless daily_login
  const { data: prog } = await service.from("player_progress").select("*").eq("user_id", user.id).single();
  const metricVal = mission.metric_key === "daily_login"
    ? 1
    : mission.metric_key === "levels_completed"
    ? Number(prog?.total_levels_completed ?? 0)
    : mission.metric_key === "enemies_defeated"
    ? Number(prog?.total_enemies_defeated ?? 0)
    : mission.metric_key === "bosses_defeated"
    ? Number(prog?.total_bosses_defeated ?? 0)
    : 0;

  if (metricVal < mission.target_value) {
    return errorResponse("MISSION_INCOMPLETE", "Mission target not yet reached", 409);
  }

  await service.from("player_event_progress").upsert({
    user_id: user.id,
    event_id: mission.event_id,
    mission_id: missionId,
    progress_value: metricVal,
    claimed: true,
    claimed_at: new Date().toISOString(),
  }, { onConflict: "user_id,mission_id" });

  await service.from("event_claims").insert({
    user_id: user.id,
    event_id: mission.event_id,
    mission_id: missionId,
    reward_snapshot: {
      coins: mission.reward_coins,
      gems: mission.reward_gems,
      xp: mission.reward_xp,
      item_id: mission.reward_item_id,
    },
    idempotency_key: idempotencyKey,
  });

  if (mission.reward_coins > 0) {
    await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id, p_currency_id: "coins", p_delta: mission.reward_coins, p_tx_type: "REWARD_CLAIM",
      p_reason: `event_mission:${missionId}`, p_reference_id: missionId, p_idempotency_key: `evt:${missionId}:coins`,
    });
  }
  if (mission.reward_gems > 0) {
    await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id, p_currency_id: "gems", p_delta: mission.reward_gems, p_tx_type: "REWARD_CLAIM",
      p_reason: `event_mission:${missionId}`, p_reference_id: missionId, p_idempotency_key: `evt:${missionId}:gems`,
    });
  }
  if (mission.reward_xp > 0) {
    await service.rpc("fn_grant_xp_atomic", {
      p_user_id: user.id, p_source_type: "MISSION_CLAIM", p_source_ref: missionId,
      p_xp_amount: mission.reward_xp, p_idempotency_key: `evt:${missionId}:xp`,
    });
  }
  if (mission.reward_item_id) {
    await grantItemToPlayer(service, user.id, mission.reward_item_id, 1, "event_mission", missionId, `evt:${missionId}:item`);
  }

  const [wallet, xp, eventProgress] = await Promise.all([
    service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    service.from("player_xp").select("*").eq("user_id", user.id).single(),
    service.from("player_event_progress").select("*").eq("user_id", user.id),
  ]);

  const payload = {
    mission_id: missionId,
    event_id: mission.event_id,
    rewards: { coins: mission.reward_coins, gems: mission.reward_gems, xp: mission.reward_xp, item_id: mission.reward_item_id },
    wallet: wallet.data,
    xp: xp.data,
    event_progress: eventProgress.data ?? [],
  };

  await logRewardAudit(service, user.id, "claim-event-reward", "EVENT_MISSION", payload, idempotencyKey);
  await storeIdempotency(service, user.id, "claim-event-reward", idempotencyKey, 200, payload);
  return jsonResponse(payload);
});
