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

// Generic atomic reward claimer (supports DAILY_LOGIN & ACHIEVEMENT claims)
Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "claim-reward", 20, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{ reward_source?: string; target_id?: string; idempotency_key?: string }>(req);
  const source = String(body.reward_source ?? "").toUpperCase();
  const targetId = String(body.target_id ?? "").trim();
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key");

  const cached = await checkIdempotency(service, user.id, "claim-reward", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  if (source === "DAILY_LOGIN") {
    const todayIso = new Date().toISOString().slice(0, 10);
    const { data: prog } = await service.from("player_progress").select("*").eq("user_id", user.id).single();
    if (prog?.last_daily_login_date === todayIso) {
      return errorResponse("ALREADY_CLAIMED", "Daily login reward already claimed today", 409);
    }
    const newStreak = (prog?.daily_login_streak ?? 0) + 1;
    await service.from("player_progress").update({
      daily_login_streak: newStreak,
      last_daily_login_date: todayIso,
    }).eq("user_id", user.id);

    const coins = 100 + Math.min(200, newStreak * 20);
    const gems = newStreak % 7 === 0 ? 15 : 5;
    await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id, p_currency_id: "coins", p_delta: coins, p_tx_type: "REWARD_CLAIM",
      p_reason: "daily_login", p_reference_id: todayIso,
      p_idempotency_key: idempotencyKey ? `${idempotencyKey}:coins` : `daily:${todayIso}:coins`,
    });
    await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id, p_currency_id: "gems", p_delta: gems, p_tx_type: "REWARD_CLAIM",
      p_reason: "daily_login", p_reference_id: todayIso,
      p_idempotency_key: idempotencyKey ? `${idempotencyKey}:gems` : `daily:${todayIso}:gems`,
    });
    const xpRes = await service.rpc("fn_grant_xp_atomic", {
      p_user_id: user.id, p_source_type: "DAILY_LOGIN", p_source_ref: todayIso, p_xp_amount: 40,
      p_idempotency_key: idempotencyKey ? `${idempotencyKey}:xp` : `daily:${todayIso}:xp`,
    });

    const { data: wallet } = await service.from("player_wallets").select("*").eq("user_id", user.id).single();
    const resBody = { reward_source: source, streak: newStreak, granted: { coins, gems, xp: 40 }, wallet, xp: xpRes.data };
    await logRewardAudit(service, user.id, "claim-reward", source, resBody, idempotencyKey);
    await storeIdempotency(service, user.id, "claim-reward", idempotencyKey, 200, resBody);
    return jsonResponse(resBody);
  }

  if (source === "ACHIEVEMENT" && targetId) {
    const { data: ach } = await service.from("achievement_catalog").select("*").eq("id", targetId).maybeSingle();
    if (!ach) return errorResponse("NOT_FOUND", "Achievement not found", 404);

    const { data: pa } = await service
      .from("player_achievements")
      .select("*")
      .eq("user_id", user.id)
      .eq("achievement_id", targetId)
      .maybeSingle();

    if (!pa || !pa.unlocked) {
      return errorResponse("NOT_UNLOCKED", "Achievement condition not yet satisfied", 409);
    }
    if (pa.reward_claimed) {
      return errorResponse("ALREADY_CLAIMED", "Achievement reward already claimed", 409);
    }

    await service.from("player_achievements").update({
      reward_claimed: true,
      claimed_at: new Date().toISOString(),
    }).eq("id", pa.id);

    if (ach.reward_coins > 0) {
      await service.rpc("fn_adjust_wallet_atomic", {
        p_user_id: user.id, p_currency_id: "coins", p_delta: ach.reward_coins, p_tx_type: "REWARD_CLAIM",
        p_reason: `achievement:${targetId}`, p_reference_id: targetId,
        p_idempotency_key: `ach:${targetId}:coins`,
      });
    }
    if (ach.reward_gems > 0) {
      await service.rpc("fn_adjust_wallet_atomic", {
        p_user_id: user.id, p_currency_id: "gems", p_delta: ach.reward_gems, p_tx_type: "REWARD_CLAIM",
        p_reason: `achievement:${targetId}`, p_reference_id: targetId,
        p_idempotency_key: `ach:${targetId}:gems`,
      });
    }
    if (ach.reward_xp > 0) {
      await service.rpc("fn_grant_xp_atomic", {
        p_user_id: user.id, p_source_type: "ACHIEVEMENT_UNLOCK", p_source_ref: targetId,
        p_xp_amount: ach.reward_xp, p_idempotency_key: `ach:${targetId}:xp`,
      });
    }
    if (ach.reward_item_id) {
      await grantItemToPlayer(service, user.id, ach.reward_item_id, 1, "achievement", targetId, `ach:${targetId}:item`);
    }

    const [wallet, xp] = await Promise.all([
      service.from("player_wallets").select("*").eq("user_id", user.id).single(),
      service.from("player_xp").select("*").eq("user_id", user.id).single(),
    ]);

    const resBody = {
      reward_source: source,
      target_id: targetId,
      granted: { coins: ach.reward_coins, gems: ach.reward_gems, xp: ach.reward_xp, item_id: ach.reward_item_id },
      wallet: wallet.data,
      xp: xp.data,
    };
    await logRewardAudit(service, user.id, "claim-reward", source, resBody, idempotencyKey);
    await storeIdempotency(service, user.id, "claim-reward", idempotencyKey, 200, resBody);
    return jsonResponse(resBody);
  }

  return errorResponse("INVALID_SOURCE", "Supported reward_source values: DAILY_LOGIN, ACHIEVEMENT", 400);
});
