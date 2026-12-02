import {
  corsHeaders,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  parseJsonBody,
  requireAuthenticatedUser,
} from "../_shared/core.ts";

// Handles guest-to-permanent link recording, account-link listing, and username claims
Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST" && req.method !== "GET") {
    return errorResponse("METHOD_NOT_ALLOWED", "Use GET or POST", 405);
  }

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  await ensurePlayerInitialized(service, user);

  if (req.method === "POST") {
    const body = await parseJsonBody<{
      action?: string;
      provider?: string;
      provider_email?: string;
      username?: string;
      age?: number;
    }>(req);

    const action = String(body.action ?? "RECORD_LINK").toUpperCase();

    if (action === "UPDATE_GUEST_PROFILE" || action === "CLAIM_USERNAME") {
      const clean = String(body.username ?? "").trim();
      if (!/^[A-Za-z0-9_]{3,16}$/.test(clean)) {
        return errorResponse("INVALID_USERNAME", "Username must be 3-16 alphanumeric/underscore characters", 400);
      }
      const { data: taken } = await service
        .from("profiles")
        .select("id")
        .eq("username_normalized", clean.toLowerCase())
        .neq("id", user.id)
        .maybeSingle();

      if (taken) return errorResponse("USERNAME_TAKEN", "Username already taken", 409);

      const updates: Record<string, unknown> = { username: clean };
      if (body.age != null && body.age >= 5 && body.age <= 120) {
        updates.age = Math.trunc(body.age);
      }
      await service.from("profiles").update(updates).eq("id", user.id);
    }

    if (action === "RECORD_LINK" || action === "PROMOTE_GUEST") {
      const provider = String(body.provider ?? (user.app_metadata?.provider === "google" ? "google" : "heaven"));
      const accountType = provider === "google" ? "google" : "heaven";

      await service.from("profiles").update({
        account_type: accountType,
        email_verified: Boolean(user.email_confirmed_at),
      }).eq("id", user.id);

      await service.from("account_links").upsert({
        user_id: user.id,
        provider,
        provider_subject: user.id,
        provider_email: body.provider_email ?? user.email ?? null,
        is_primary: true,
      }, { onConflict: "user_id,provider" });
    }
  }

  const [profile, links] = await Promise.all([
    service.from("profiles").select("*").eq("id", user.id).single(),
    service.from("account_links").select("*").eq("user_id", user.id),
  ]);

  return jsonResponse({
    profile: profile.data,
    account_links: links.data ?? [],
  });
});
