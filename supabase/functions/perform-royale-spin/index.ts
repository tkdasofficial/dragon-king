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

function weightedPick<T extends { weight: number }>(pool: T[]): T {
  const totalWeight = pool.reduce((sum, item) => sum + Math.max(1, item.weight), 0);
  const bytes = new Uint32Array(1);
  crypto.getRandomValues(bytes);
  let roll = bytes[0] % totalWeight;
  for (const item of pool) {
    roll -= Math.max(1, item.weight);
    if (roll < 0) return item;
  }
  return pool[0];
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "perform-royale-spin", 15, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{ royale_id?: string; spin_count?: number; idempotency_key?: string }>(req);
  const royaleId = String(body.royale_id ?? "crimson_royale").trim();
  const spinCount = body.spin_count === 5 ? 5 : 1;
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key") ?? crypto.randomUUID();

  const cached = await checkIdempotency(service, user.id, "perform-royale-spin", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  const { data: cfg } = await service
    .from("royale_configs")
    .select("*")
    .eq("id", royaleId)
    .eq("is_active", true)
    .maybeSingle();

  if (!cfg) return errorResponse("ROYALE_NOT_FOUND", "Luck Royale banner unavailable", 404);

  const { data: pool } = await service
    .from("royale_prize_pools")
    .select("*")
    .eq("royale_id", royaleId)
    .eq("is_active", true);

  if (!pool || pool.length === 0) {
    return errorResponse("ROYALE_EMPTY", "Prize pool is empty", 500);
  }

  const cost = spinCount === cfg.multi_spin_count ? Number(cfg.multi_spin_cost) : Number(cfg.single_spin_cost) * spinCount;
  const spendRes = await service.rpc("fn_adjust_wallet_atomic", {
    p_user_id: user.id,
    p_currency_id: cfg.currency_id,
    p_delta: -cost,
    p_tx_type: "SPEND",
    p_reason: `royale_spin:${royaleId}x${spinCount}`,
    p_reference_id: royaleId,
    p_idempotency_key: `royale:${idempotencyKey}:spend`,
  });

  if (spendRes.error) {
    return errorResponse("INSUFFICIENT_FUNDS", spendRes.error.message, 409);
  }

  const { data: lastSpin } = await service
    .from("royale_spins")
    .select("pity_after")
    .eq("user_id", user.id)
    .eq("royale_id", royaleId)
    .order("created_at", { ascending: false })
    .limit(1)
    .maybeSingle();

  let pityCounter = Number(lastSpin?.pity_after ?? 0);
  const pityBefore = pityCounter;
  const spinResults: Record<string, unknown>[] = [];

  for (let i = 0; i < spinCount; i++) {
    pityCounter += 1;
    const forceHighRarity = pityCounter >= cfg.pity_threshold;
    const candidatePool = forceHighRarity
      ? pool.filter((p) => p.rarity === "EPIC" || p.rarity === "LEGENDARY" || p.rarity === "MYTHIC")
      : pool;
    const pick = weightedPick(candidatePool.length > 0 ? candidatePool : pool);

    if (pick.rarity === "EPIC" || pick.rarity === "LEGENDARY" || pick.rarity === "MYTHIC") {
      pityCounter = 0;
    }

    let duplicateRefunded = false;
    if (pick.reward_type === "ITEM" && pick.item_id) {
      const grant = await grantItemToPlayer(
        service,
        user.id,
        pick.item_id,
        pick.reward_amount,
        "luck_royale",
        royaleId,
        `royale:${idempotencyKey}:item:${i}`,
      );
      if (grant.alreadyOwnedUnique && pick.duplicate_refund_coins > 0) {
        duplicateRefunded = true;
        await service.rpc("fn_adjust_wallet_atomic", {
          p_user_id: user.id,
          p_currency_id: "coins",
          p_delta: pick.duplicate_refund_coins,
          p_tx_type: "REFUND",
          p_reason: `royale_duplicate:${pick.item_id}`,
          p_reference_id: royaleId,
          p_idempotency_key: `royale:${idempotencyKey}:dup:${i}`,
        });
      }
    } else if (pick.reward_type === "COINS" || pick.reward_type === "GEMS") {
      await service.rpc("fn_adjust_wallet_atomic", {
        p_user_id: user.id,
        p_currency_id: pick.reward_type === "COINS" ? "coins" : "gems",
        p_delta: pick.reward_amount,
        p_tx_type: "REWARD_CLAIM",
        p_reason: `royale_prize:${royaleId}`,
        p_reference_id: royaleId,
        p_idempotency_key: `royale:${idempotencyKey}:cur:${i}`,
      });
    } else if (pick.reward_type === "XP") {
      await service.rpc("fn_grant_xp_atomic", {
        p_user_id: user.id,
        p_source_type: "LUCK_ROYALE",
        p_source_ref: royaleId,
        p_xp_amount: pick.reward_amount,
        p_idempotency_key: `royale:${idempotencyKey}:xp:${i}`,
      });
    }

    spinResults.push({
      reward_type: pick.reward_type,
      item_id: pick.item_id,
      reward_amount: pick.reward_amount,
      rarity: pick.rarity,
      is_grand_prize: pick.is_grand_prize,
      duplicate_refund_coins: duplicateRefunded ? pick.duplicate_refund_coins : 0,
    });
  }

  await service.from("royale_spins").insert({
    user_id: user.id,
    royale_id: royaleId,
    spin_count: spinCount,
    currency_id: cfg.currency_id,
    total_cost: cost,
    pity_before: pityBefore,
    pity_after: pityCounter,
    results_json: spinResults,
    idempotency_key: idempotencyKey,
  });

  const [wallet, xp, inventory, ownedSkins] = await Promise.all([
    service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    service.from("player_xp").select("*").eq("user_id", user.id).single(),
    service.from("player_inventory").select("*").eq("user_id", user.id),
    service.from("player_skins").select("*").eq("user_id", user.id),
  ]);

  const payload = {
    royale_id: royaleId,
    spin_count: spinCount,
    total_cost: cost,
    pity_after: pityCounter,
    pity_threshold: cfg.pity_threshold,
    results: spinResults,
    wallet: wallet.data,
    xp: xp.data,
    inventory: inventory.data ?? [],
    owned_skins: ownedSkins.data ?? [],
  };

  await logRewardAudit(service, user.id, "perform-royale-spin", "ROYALE_SPIN", payload, idempotencyKey);
  await storeIdempotency(service, user.id, "perform-royale-spin", idempotencyKey, 200, payload);
  return jsonResponse(payload);
});
