import {
  buildSafeAuthMeta,
  corsHeaders,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  maskEmail,
  parseJsonBody,
  requireAuthenticatedUser,
  resolveAccountTypeFromUser,
} from "../_shared/core.ts";

const USERNAME_REGEX = /^[A-Za-z0-9]{3,16}$/;

// Handles username availability checks, username claiming, guest-to-permanent promotion,
// account-link listing, and safe non-sensitive account status retrieval.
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

    if (action === "CHECK_USERNAME") {
      const clean = String(body.username ?? "").trim();
      if (!USERNAME_REGEX.test(clean)) {
        return jsonResponse({
          available: false,
          username: clean,
          reason: "INVALID_USERNAME",
          message: "Username must be 3-16 letters or numbers with no spaces.",
        });
      }
      const { data: taken } = await service
        .from("profiles")
        .select("id")
        .eq("username_normalized", clean.toLowerCase())
        .neq("id", user.id)
        .maybeSingle();

      return jsonResponse({
        available: !taken,
        username: clean,
        reason: taken ? "USERNAME_TAKEN" : null,
        message: taken ? "That username is already taken. Please choose another." : "Username available.",
      });
    }

    if (action === "UPDATE_GUEST_PROFILE" || action === "CLAIM_USERNAME") {
      const clean = String(body.username ?? "").trim();
      if (!USERNAME_REGEX.test(clean)) {
        return errorResponse(
          "INVALID_USERNAME",
          "Username must be 3-16 letters or numbers with no spaces or symbols.",
          400,
        );
      }
      const { data: taken } = await service
        .from("profiles")
        .select("id")
        .eq("username_normalized", clean.toLowerCase())
        .neq("id", user.id)
        .maybeSingle();

      if (taken) return errorResponse("USERNAME_TAKEN", "That username is already taken. Please choose another.", 409);

      const resolvedType = resolveAccountTypeFromUser(user, body.provider);
      const updates: Record<string, unknown> = {
        username: clean,
        username_claimed: true,
        account_type: resolvedType,
        email_verified: Boolean(user.email_confirmed_at),
      };
      if (body.age != null && body.age >= 5 && body.age <= 120) {
        updates.age = Math.trunc(body.age);
      }
      const { error: updErr } = await service.from("profiles").update(updates).eq("id", user.id);
      if (updErr) {
        return errorResponse("USERNAME_TAKEN", "That username is already taken. Please choose another.", 409);
      }
    }

    if (action === "RECORD_LINK" || action === "PROMOTE_GUEST") {
      if (user.is_anonymous && !user.email_confirmed_at && body.provider !== "guest") {
        return errorResponse("LINK_NOT_VERIFIED", "Complete account verification before linking.", 400);
      }
      const requestedProvider = String(body.provider ?? "").toLowerCase();
      const provider = requestedProvider === "google"
        ? "google"
        : (requestedProvider === "heaven" || user.email ? "heaven" : resolveAccountTypeFromUser(user));
      const accountType = provider === "google" ? "google" : (provider === "guest" ? "guest" : "heaven");

      const identities = Array.isArray(user.identities) ? user.identities : [];
      const matchingIdentity = identities.find((id) => id.provider === (provider === "heaven" ? "email" : provider));

      if (provider !== "guest") {
        await service.rpc("fn_promote_anonymous_user_identity", {
          p_user_id: user.id,
          p_provider: provider === "google" ? "google" : "email",
          p_provider_subject: String(matchingIdentity?.id ?? user.id),
          p_email: body.provider_email ?? user.email ?? null,
        });
      }

      const profileUpdates: Record<string, unknown> = {
        account_type: accountType,
        email_verified: Boolean(user.email_confirmed_at),
      };

      if (body.username) {
        const clean = String(body.username).trim();
        if (!USERNAME_REGEX.test(clean)) {
          return errorResponse("INVALID_USERNAME", "Username must be 3-16 letters or numbers.", 400);
        }
        const { data: taken } = await service
          .from("profiles")
          .select("id")
          .eq("username_normalized", clean.toLowerCase())
          .neq("id", user.id)
          .maybeSingle();
        if (taken) return errorResponse("USERNAME_TAKEN", "That username is already taken.", 409);
        profileUpdates.username = clean;
        profileUpdates.username_claimed = true;
      }

      await service.from("profiles").update(profileUpdates).eq("id", user.id);

      const masked = maskEmail(body.provider_email ?? user.email);

      await service.from("account_links").upsert({
        user_id: user.id,
        provider,
        provider_subject: String(matchingIdentity?.id ?? user.id),
        provider_email: masked,
        is_primary: true,
      }, { onConflict: "user_id,provider" });
    }

    if (action === "LINK_GUEST_GOOGLE") {
      if (!user.is_anonymous) {
        return errorResponse("ALREADY_LINKED", "This account is already permanently linked.", 400);
      }
      const idToken = String((body as Record<string, unknown>).id_token ?? "").trim();
      const rawNonce = String((body as Record<string, unknown>).nonce ?? "").trim();
      if (!idToken) {
        return errorResponse("MISSING_ID_TOKEN", "Google ID token is required.", 400);
      }

      const tokenInfoResp = await fetch(`https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(idToken)}`);
      if (!tokenInfoResp.ok) {
        return errorResponse("INVALID_GOOGLE_TOKEN", "Google sign-in token could not be verified.", 401);
      }
      const tokenInfo = await tokenInfoResp.json() as Record<string, string>;
      const allowedAuds = [
        "722400605431-qrjd1pbj3a44dfrjj19m5dnup0b15dme.apps.googleusercontent.com",
        "722400605431-dl497841g5s8mvg4qtualdad48dqc5ki.apps.googleusercontent.com",
      ];
      if (!allowedAuds.includes(String(tokenInfo.aud ?? ""))) {
        return errorResponse("INVALID_GOOGLE_AUDIENCE", "Google token audience mismatch.", 401);
      }
      if (String(tokenInfo.email_verified ?? "") !== "true" || !tokenInfo.email || !tokenInfo.sub) {
        return errorResponse("GOOGLE_EMAIL_UNVERIFIED", "A verified Google email address is required.", 400);
      }

      if (rawNonce && tokenInfo.nonce) {
        const digestBuf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(rawNonce));
        const expectedHex = Array.from(new Uint8Array(digestBuf)).map((b) => b.toString(16).padStart(2, "0")).join("");
        if (tokenInfo.nonce !== expectedHex && tokenInfo.nonce !== rawNonce) {
          return errorResponse("INVALID_NONCE", "Google sign-in security nonce mismatch.", 401);
        }
      }

      const { data: hasConflict } = await service.rpc("fn_check_auth_link_conflict", {
        p_current_user_id: user.id,
        p_email: tokenInfo.email,
        p_google_sub: tokenInfo.sub,
      });

      if (hasConflict === true) {
        return errorResponse(
          "ACCOUNT_ALREADY_EXISTS",
          "This Google account is already linked to another Dragon King account. Your Guest progress has been preserved.",
          409,
        );
      }

      const { error: adminErr } = await service.auth.admin.updateUserById(user.id, {
        email: tokenInfo.email,
        email_confirm: true,
        app_metadata: { provider: "google", providers: ["google"] },
        user_metadata: {
          ...(user.user_metadata ?? {}),
          full_name: tokenInfo.name ?? null,
          google_sub: tokenInfo.sub,
        },
      });
      if (adminErr) {
        return errorResponse("LINK_FAILED", adminErr.message || "Unable to link Google account.", 409);
      }

      await service.rpc("fn_promote_anonymous_user_identity", {
        p_user_id: user.id,
        p_provider: "google",
        p_provider_subject: tokenInfo.sub,
        p_email: tokenInfo.email,
      });

      await service.from("profiles").update({
        account_type: "google",
        email_verified: true,
      }).eq("id", user.id);

      await service.from("account_links").upsert({
        user_id: user.id,
        provider: "google",
        provider_subject: tokenInfo.sub,
        provider_email: maskEmail(tokenInfo.email),
        is_primary: true,
      }, { onConflict: "user_id,provider" });

      const { data: refreshedUserRes } = await service.auth.admin.getUserById(user.id);
      const updatedUser = refreshedUserRes?.user ?? user;
      const [profile, links] = await Promise.all([
        service.from("profiles").select("*").eq("id", user.id).single(),
        service.from("account_links").select("*").eq("user_id", user.id),
      ]);
      return jsonResponse({
        profile: profile.data,
        account_links: links.data ?? [],
        auth_meta: buildSafeAuthMeta(updatedUser, profile.data),
      });
    }
  }

  const { data: latestUserRes } = await service.auth.admin.getUserById(user.id);
  const currentUser = latestUserRes?.user ?? user;
  const [profile, links] = await Promise.all([
    service.from("profiles").select("*").eq("id", user.id).single(),
    service.from("account_links").select("*").eq("user_id", user.id),
  ]);

  return jsonResponse({
    profile: profile.data,
    account_links: links.data ?? [],
    auth_meta: buildSafeAuthMeta(currentUser, profile.data),
  });
});
