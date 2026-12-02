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

  const rateErr = await enforceRateLimit(service, user.id, "claim-pass-reward", 20, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{
    action?: string;
    season_id?: string;
    tier_number?: number;
    track?: string;
    idempotency_key?: string;
  }>(req);

  const action = String(body.action ?? "CLAIM_TIER").toUpperCase();
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key") ?? crypto.randomUUID();

  const cached = await checkIdempotency(service, user.id, "claim-pass-reward", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  const { data: season } = body.season_id
    ? await service.from("pass_seasons").select("*").eq("id", body.season_id).maybeSingle()
    : await service.from("pass_seasons").select("*").eq("is_active", true).limit(1).maybeSingle();

  if (!season) return errorResponse("SEASON_NOT_FOUND", "No active Dragon Pass season", 404);

  const { data: passProg } = await service
    .from("player_pass_progress")
    .select("*")
    .eq("user_id", user.id)
    .eq("season_id", season.id)
    .maybeSingle();

  if (action === "UNLOCK_PREMIUM") {
    if (passProg?.has_premium) {
      return errorResponse("ALREADY_PREMIUM", "Dragon Pass Premium is already unlocked", 409);
    }
    const spend = await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id,
      p_currency_id: "gems",
      p_delta: -Number(season.premium_price_gems),
      p_tx_type: "SPEND",
      p_reason: `dragon_pass_premium:${season.id}`,
      p_reference_id: season.id,
      p_idempotency_key: `pass_prem:${idempotencyKey}`,
    });
    if (spend.error) return errorResponse("INSUFFICIENT_GEMS", spend.error.message, 409);

    await service.from("player_pass_progress").upsert({
      user_id: user.id,
      season_id: season.id,
      has_premium: true,
      pass_xp: passProg?.pass_xp ?? 0,
      current_tier: passProg?.current_tier ?? 1,
    }, { onConflict: "user_id,season_id" });

    const { data: wallet } = await service.from("player_wallets").select("*").eq("user_id", user.id).single();
    const payload = { action: "UNLOCK_PREMIUM", season_id: season.id, has_premium: true, wallet };
    await logRewardAudit(service, user.id, "claim-pass-reward", "DRAGON_PASS_PREMIUM", payload, idempotencyKey);
    await storeIdempotency(service, user.id, "claim-pass-reward", idempotencyKey, 200, payload);
    return jsonResponse(payload);
  }

  const tierNumber = Number(body.tier_number ?? 1);
  const track = String(body.track ?? "FREE").toUpperCase();
  if (track !== "FREE" && track !== "PREMIUM") {
    return errorResponse("INVALID_TRACK", "track must be FREE or PREMIUM", 400);
  }

  const currentTier = passProg?.current_tier ?? 1;
  if (tierNumber > currentTier) {
    return errorResponse("TIER_LOCKED", `Reach Tier ${tierNumber} before claiming`, 409);
  }
  if (track === "PREMIUM" && !passProg?.has_premium) {
    return errorResponse("PREMIUM_REQUIRED", "Unlock Dragon Pass Premium to claim Premium track rewards", 403);
  }

  const { data: tierDef } = await service
    .from("pass_tiers")
    .select("*")
    .eq("season_id", season.id)
    .eq("tier_number", tierNumber)
    .eq("track", track)
    .maybeSingle();

  if (!tierDef) return errorResponse("TIER_NOT_FOUND", "Pass tier reward not found", 404);

  const { data: existingClaim } = await service
    .from("pass_claims")
    .select("id")
    .eq("user_id", user.id)
    .eq("season_id", season.id)
    .eq("tier_number", tierNumber)
    .eq("track", track)
    .maybeSingle();

  if (existingClaim) return errorResponse("ALREADY_CLAIMED", "Pass tier reward already claimed", 409);

  await service.from("pass_claims").insert({
    user_id: user.id,
    season_id: season.id,
    tier_number: tierNumber,
    track,
  });

  if (tierDef.reward_type === "COINS" || tierDef.reward_type === "GEMS") {
    await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id,
      p_currency_id: tierDef.reward_type === "COINS" ? "coins" : "gems",
      p_delta: tierDef.reward_amount,
      p_tx_type: "REWARD_CLAIM",
      p_reason: `pass_tier:${season.id}:${tierNumber}:${track}`,
      p_reference_id: season.id,
      p_idempotency_key: `pass:${season.id}:${tierNumber}:${track}`,
    });
  } else if (tierDef.reward_type === "XP") {
    await service.rpc("fn_grant_xp_atomic", {
      p_user_id: user.id,
      p_source_type: "DRAGON_PASS",
      p_source_ref: `${season.id}:${tierNumber}`,
      p_xp_amount: tierDef.reward_amount,
      p_idempotency_key: `pass:${season.id}:${tierNumber}:${track}:xp`,
    });
  } else if (tierDef.reward_type === "ITEM" && tierDef.item_id) {
    await grantItemToPlayer(
      service, user.id, tierDef.item_id, tierDef.reward_amount, "dragon_pass",
      `${season.id}:${tierNumber}`, `pass:${season.id}:${tierNumber}:${track}:item`,
    );
  }

  const [wallet, xp, claims, inventory, ownedSkins] = await Promise.all([
    service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    service.from("player_xp").select("*").eq("user_id", user.id).single(),
    service.from("pass_claims").select("*").eq("user_id", user.id).eq("season_id", season.id),
    service.from("player_inventory").select("*").eq("user_id", user.id),
    service.from("player_skins").select("*").eq("user_id", user.id),
  ]);

  const payload = {
    season_id: season.id,
    tier_number: tierNumber,
    track,
    reward_label: tierDef.reward_label,
    wallet: wallet.data,
    xp: xp.data,
    claims: claims.data ?? [],
    inventory: inventory.data ?? [],
    owned_skins: ownedSkins.data ?? [],
  };

  await logRewardAudit(service, user.id, "claim-pass-reward", "DRAGON_PASS_CLAIM", payload, idempotencyKey);
  await storeIdempotency(service, user.id, "claim-pass-reward", idempotencyKey, 200, payload);
  return jsonResponse(payload);
});
