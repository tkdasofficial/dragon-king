import {
  corsHeaders,
  enforceRateLimit,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  parseJsonBody,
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

  if (req.method === "POST") {
    const rateErr = await enforceRateLimit(service, user.id, "support-tickets", 10, 300);
    if (rateErr) return rateErr;

    const body = await parseJsonBody<{
      category?: string;
      subject?: string;
      description?: string;
      device_info?: Record<string, unknown>;
    }>(req);

    const subject = String(body.subject ?? "").trim().slice(0, 120);
    const description = String(body.description ?? "").trim().slice(0, 2000);
    const category = String(body.category ?? "OTHER").toUpperCase();
    if (subject.length < 3 || description.length < 5) {
      return errorResponse("INVALID_INPUT", "Subject and description are required", 400);
    }

    const { data: profile } = await service.from("profiles").select("player_uid").eq("id", user.id).single();
    const { data: ticket, error: insErr } = await service
      .from("support_tickets")
      .insert({
        user_id: user.id,
        player_uid: profile?.player_uid ?? user.id,
        category: ["ACCOUNT", "BUG_REPORT", "PURCHASE", "GAMEPLAY", "APPEAL", "OTHER"].includes(category) ? category : "OTHER",
        subject,
        description,
        device_info: body.device_info ?? {},
      })
      .select("*")
      .single();

    if (insErr) return errorResponse("TICKET_FAILED", insErr.message, 500);

    await service.from("support_replies").insert({
      ticket_id: ticket.id,
      author_type: "SYSTEM",
      message: "Ticket received by Dragon King Support. Our team will review your account & telemetry details.",
    });

    return jsonResponse({ ticket }, 201);
  }

  const { data: tickets } = await service
    .from("support_tickets")
    .select("*, support_replies(*)")
    .eq("user_id", user.id)
    .order("created_at", { ascending: false });

  return jsonResponse({ tickets: tickets ?? [] });
});
