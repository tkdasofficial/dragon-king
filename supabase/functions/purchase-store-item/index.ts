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

  const rateErr = await enforceRateLimit(service, user.id, "purchase-store-item", 15, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{ offer_id?: string; quantity?: number; idempotency_key?: string }>(req);
  const offerId = String(body.offer_id ?? "").trim();
  const qty = Math.min(20, Math.max(1, Math.trunc(Number(body.quantity ?? 1))));
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key") ?? crypto.randomUUID();

  if (!offerId) return errorResponse("INVALID_INPUT", "offer_id is required", 400);

  const cached = await checkIdempotency(service, user.id, "purchase-store-item", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  const { data: offer } = await service
    .from("store_offers")
    .select("*")
    .eq("id", offerId)
    .eq("is_active", true)
    .maybeSingle();

  if (!offer) return errorResponse("OFFER_NOT_FOUND", "Store offer unavailable", 404);

  const now = Date.now();
  if (offer.starts_at && new Date(offer.starts_at).getTime() > now) {
    return errorResponse("OFFER_NOT_STARTED", "Offer is not active yet", 400);
  }
  if (offer.ends_at && new Date(offer.ends_at).getTime() < now) {
    return errorResponse("OFFER_EXPIRED", "Offer has expired", 400);
  }

  // Purchase limit check
  if (offer.purchase_limit_per_player != null) {
    const { data: prior } = await service
      .from("store_purchases")
      .select("quantity")
      .eq("user_id", user.id)
      .eq("offer_id", offerId);
    const totalPurchased = (prior ?? []).reduce((s, r) => s + Number(r.quantity ?? 0), 0);
    if (totalPurchased + qty > offer.purchase_limit_per_player) {
      return errorResponse("PURCHASE_LIMIT_REACHED", "You have reached the purchase limit for this offer", 409);
    }
  }

  const totalCost = Number(offer.price) * qty;
  const spendRes = await service.rpc("fn_adjust_wallet_atomic", {
    p_user_id: user.id,
    p_currency_id: offer.currency_id,
    p_delta: -totalCost,
    p_tx_type: "SPEND",
    p_reason: `store_purchase:${offerId}`,
    p_reference_id: offerId,
    p_idempotency_key: `store:${idempotencyKey}:spend`,
  });

  if (spendRes.error) {
    const code = spendRes.error.message.includes("INSUFFICIENT") ? "INSUFFICIENT_FUNDS" : "PURCHASE_FAILED";
    return errorResponse(code, spendRes.error.message, 409);
  }

  const grantedQty = Number(offer.quantity) * qty;
  const grantRes = await grantItemToPlayer(
    service,
    user.id,
    offer.item_id,
    grantedQty,
    "store_purchase",
    offerId,
    `store:${idempotencyKey}:grant`,
  );

  // If unique item already owned, refund atomically
  if (grantRes.alreadyOwnedUnique) {
    await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id,
      p_currency_id: offer.currency_id,
      p_delta: totalCost,
      p_tx_type: "REFUND",
      p_reason: `store_duplicate_refund:${offerId}`,
      p_reference_id: offerId,
      p_idempotency_key: `store:${idempotencyKey}:refund`,
    });
    return errorResponse("ALREADY_OWNED", "You already own this unique item", 409);
  }

  await service.from("store_purchases").insert({
    user_id: user.id,
    offer_id: offerId,
    item_id: offer.item_id,
    quantity: grantedQty,
    currency_id: offer.currency_id,
    total_paid: totalCost,
    idempotency_key: idempotencyKey,
  });

  const [wallet, inventory, ownedSkins] = await Promise.all([
    service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    service.from("player_inventory").select("*").eq("user_id", user.id),
    service.from("player_skins").select("*").eq("user_id", user.id),
  ]);

  const payload = {
    offer_id: offerId,
    item_id: offer.item_id,
    quantity_granted: grantedQty,
    total_paid: totalCost,
    currency_id: offer.currency_id,
    wallet: wallet.data,
    inventory: inventory.data ?? [],
    owned_skins: ownedSkins.data ?? [],
  };

  await logRewardAudit(service, user.id, "purchase-store-item", "STORE_PURCHASE", payload, idempotencyKey);
  await storeIdempotency(service, user.id, "purchase-store-item", idempotencyKey, 200, payload);
  return jsonResponse(payload);
});
