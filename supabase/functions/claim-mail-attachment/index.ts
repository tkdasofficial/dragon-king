import {
  checkIdempotency,
  corsHeaders,
  enforceRateLimit,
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

  const rateErr = await enforceRateLimit(service, user.id, "claim-mail-attachment", 25, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<{
    action?: string;
    mail_id?: string;
    attachment_id?: string;
    idempotency_key?: string;
  }>(req);

  const action = String(body.action ?? "CLAIM").toUpperCase();
  const mailId = String(body.mail_id ?? "").trim();
  const attachmentId = body.attachment_id ? String(body.attachment_id).trim() : null;
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key");

  const cached = await checkIdempotency(service, user.id, "claim-mail-attachment", idempotencyKey);
  if (cached) return cached;

  if (action === "MARK_READ" && mailId) {
    await service.from("player_mail").update({ is_read: true }).eq("id", mailId).eq("user_id", user.id);
    return jsonResponse({ mail_id: mailId, is_read: true });
  }

  if (action === "DELETE" && mailId) {
    await service.from("player_mail").update({ is_deleted: true }).eq("id", mailId).eq("user_id", user.id);
    return jsonResponse({ mail_id: mailId, is_deleted: true });
  }

  if (!mailId && action !== "CLAIM_ALL") {
    return errorResponse("INVALID_INPUT", "mail_id is required", 400);
  }

  const mailQuery = action === "CLAIM_ALL"
    ? service.from("player_mail").select("id, mail_attachments(*)").eq("user_id", user.id).eq("is_deleted", false)
    : service.from("player_mail").select("id, mail_attachments(*)").eq("id", mailId).eq("user_id", user.id).eq("is_deleted", false);

  const { data: mails } = await mailQuery;
  if (!mails || mails.length === 0) {
    return errorResponse("MAIL_NOT_FOUND", "Mailbox message not found", 404);
  }

  const claimedAttachments: Record<string, unknown>[] = [];
  for (const m of mails) {
    await service.from("player_mail").update({ is_read: true }).eq("id", m.id).eq("user_id", user.id);
    const attachments = (m.mail_attachments ?? []) as Array<Record<string, unknown>>;
    for (const att of attachments) {
      if (att.claimed) continue;
      if (attachmentId && att.id !== attachmentId) continue;

      const attId = String(att.id);
      const { error: claimInsErr } = await service.from("mail_claims").insert({
        user_id: user.id,
        mail_id: String(m.id),
        attachment_id: attId,
      });
      if (claimInsErr) continue; // already claimed concurrently

      await service.from("mail_attachments").update({
        claimed: true,
        claimed_at: new Date().toISOString(),
      }).eq("id", attId);

      const type = String(att.attachment_type);
      const amount = Number(att.amount ?? 1);
      if (type === "COINS" || type === "GEMS") {
        await service.rpc("fn_adjust_wallet_atomic", {
          p_user_id: user.id,
          p_currency_id: type === "COINS" ? "coins" : "gems",
          p_delta: amount,
          p_tx_type: "REWARD_CLAIM",
          p_reason: `mail:${m.id}`,
          p_reference_id: attId,
          p_idempotency_key: `mail:${attId}`,
        });
      } else if (type === "XP") {
        await service.rpc("fn_grant_xp_atomic", {
          p_user_id: user.id,
          p_source_type: "MAIL_ATTACHMENT",
          p_source_ref: attId,
          p_xp_amount: amount,
          p_idempotency_key: `mail:${attId}:xp`,
        });
      } else if (type === "ITEM" && att.item_id) {
        await grantItemToPlayer(service, user.id, String(att.item_id), amount, "mail_attachment", attId, `mail:${attId}:item`);
      }

      claimedAttachments.push(att);
    }
  }

  const [wallet, xp, updatedMail] = await Promise.all([
    service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    service.from("player_xp").select("*").eq("user_id", user.id).single(),
    service.from("player_mail").select("*, mail_attachments(*)").eq("user_id", user.id).eq("is_deleted", false).order("created_at", { ascending: false }),
  ]);

  const payload = {
    claimed_count: claimedAttachments.length,
    claimed_attachments: claimedAttachments,
    wallet: wallet.data,
    xp: xp.data,
    mail: updatedMail.data ?? [],
  };

  if (claimedAttachments.length > 0) {
    await logRewardAudit(service, user.id, "claim-mail-attachment", "MAIL", { claimedCount: claimedAttachments.length }, idempotencyKey);
  }
  await storeIdempotency(service, user.id, "claim-mail-attachment", idempotencyKey, 200, payload);
  return jsonResponse(payload);
});
