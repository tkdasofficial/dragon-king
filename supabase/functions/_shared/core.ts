// Shared utilities for Dragon King Supabase Edge Functions (Deno runtime)
import { createClient, SupabaseClient, User } from "https://esm.sh/@supabase/supabase-js@2.49.1";

export const corsHeaders: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, x-idempotency-key, x-app-version",
  "Access-Control-Allow-Methods": "GET, POST, PATCH, OPTIONS",
};

export function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json",
    },
  });
}

export function errorResponse(code: string, message: string, status = 400, extra?: Record<string, unknown>): Response {
  return jsonResponse({ error: { code, message, ...(extra ?? {}) } }, status);
}

export function getServiceClient(): SupabaseClient {
  const url = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!url || !serviceRoleKey) {
    throw new Error("Missing SUPABASE_URL or SUPABASE_SERVICE_ROLE_KEY");
  }
  return createClient(url, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

export async function requireAuthenticatedUser(req: Request, service: SupabaseClient): Promise<{ user: User; jwt: string } | Response> {
  const authHeader = req.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return errorResponse("UNAUTHORIZED", "Missing or invalid Bearer token", 401);
  }
  const jwt = authHeader.slice(7).trim();
  if (!jwt) {
    return errorResponse("UNAUTHORIZED", "Empty access token", 401);
  }

  const { data, error } = await service.auth.getUser(jwt);
  if (error || !data?.user) {
    return errorResponse("UNAUTHORIZED", "Session expired or invalid", 401);
  }

  const { data: profile } = await service
    .from("profiles")
    .select("is_banned, ban_reason")
    .eq("id", data.user.id)
    .maybeSingle();

  if (profile?.is_banned) {
    return errorResponse("ACCOUNT_BANNED", profile.ban_reason ?? "Account suspended", 403);
  }

  return { user: data.user, jwt };
}

export async function enforceRateLimit(
  service: SupabaseClient,
  userId: string,
  actionKey: string,
  maxRequests = 30,
  windowSeconds = 60,
): Promise<Response | null> {
  const now = new Date();
  const { data: existing } = await service
    .from("edge_rate_limits")
    .select("window_start, request_count")
    .eq("user_id", userId)
    .eq("action_key", actionKey)
    .maybeSingle();

  if (!existing) {
    await service.from("edge_rate_limits").insert({
      user_id: userId,
      action_key: actionKey,
      window_start: now.toISOString(),
      request_count: 1,
    });
    return null;
  }

  const windowStart = new Date(existing.window_start);
  const elapsedSec = (now.getTime() - windowStart.getTime()) / 1000;

  if (elapsedSec > windowSeconds) {
    await service
      .from("edge_rate_limits")
      .update({ window_start: now.toISOString(), request_count: 1 })
      .eq("user_id", userId)
      .eq("action_key", actionKey);
    return null;
  }

  if (existing.request_count >= maxRequests) {
    await logSecurityEvent(service, userId, "RATE_LIMIT_EXCEEDED", "WARN", actionKey, {
      count: existing.request_count,
      windowSeconds,
    });
    return errorResponse("RATE_LIMITED", "Too many requests. Please wait a moment.", 429);
  }

  await service
    .from("edge_rate_limits")
    .update({ request_count: existing.request_count + 1 })
    .eq("user_id", userId)
    .eq("action_key", actionKey);
  return null;
}

export async function checkIdempotency(
  service: SupabaseClient,
  userId: string,
  endpoint: string,
  idempotencyKey: string | null | undefined,
): Promise<Response | null> {
  if (!idempotencyKey) return null;
  const { data } = await service
    .from("edge_idempotency_cache")
    .select("status_code, response_body")
    .eq("user_id", userId)
    .eq("endpoint", endpoint)
    .eq("idempotency_key", idempotencyKey)
    .maybeSingle();

  if (data) {
    return jsonResponse(data.response_body, data.status_code);
  }
  return null;
}

export async function storeIdempotency(
  service: SupabaseClient,
  userId: string,
  endpoint: string,
  idempotencyKey: string | null | undefined,
  statusCode: number,
  body: unknown,
): Promise<void> {
  if (!idempotencyKey) return;
  await service.from("edge_idempotency_cache").upsert({
    user_id: userId,
    endpoint,
    idempotency_key: idempotencyKey,
    status_code: statusCode,
    response_body: body,
  });
}

export async function logSecurityEvent(
  service: SupabaseClient,
  userId: string | null,
  eventType: string,
  severity: "INFO" | "WARN" | "HIGH" | "CRITICAL",
  endpoint: string,
  details: Record<string, unknown>,
): Promise<void> {
  await service.from("security_events").insert({
    user_id: userId,
    event_type: eventType,
    severity,
    endpoint,
    details,
  });
}

export async function logRewardAudit(
  service: SupabaseClient,
  userId: string,
  sourceFunction: string,
  rewardType: string,
  rewardPayload: Record<string, unknown>,
  idempotencyKey?: string | null,
): Promise<void> {
  await service.from("reward_audit_logs").insert({
    user_id: userId,
    source_function: sourceFunction,
    reward_type: rewardType,
    reward_payload: rewardPayload,
    idempotency_key: idempotencyKey ?? null,
  });
}

export async function grantItemToPlayer(
  service: SupabaseClient,
  userId: string,
  itemId: string,
  quantity: number,
  reason: string,
  sourceRef: string,
  idempotencyKey?: string | null,
): Promise<{ alreadyOwnedUnique: boolean; item: Record<string, unknown> | null }> {
  const { data: item } = await service
    .from("item_catalog")
    .select("*")
    .eq("id", itemId)
    .maybeSingle();

  if (!item) {
    return { alreadyOwnedUnique: false, item: null };
  }

  const { data: existingInv } = await service
    .from("player_inventory")
    .select("quantity")
    .eq("user_id", userId)
    .eq("item_id", itemId)
    .maybeSingle();

  if (!item.stackable && existingInv) {
    return { alreadyOwnedUnique: true, item };
  }

  const newQty = Math.min(item.max_stack ?? 999999, (existingInv?.quantity ?? 0) + quantity);

  await service.from("player_items").upsert(
    { user_id: userId, item_id: itemId, source: reason },
    { onConflict: "user_id,item_id" },
  );

  await service.from("player_inventory").upsert(
    { user_id: userId, item_id: itemId, quantity: newQty },
    { onConflict: "user_id,item_id" },
  );

  await service.from("inventory_transactions").insert({
    user_id: userId,
    item_id: itemId,
    delta: quantity,
    balance_after: newQty,
    reason,
    source_ref: sourceRef,
    idempotency_key: idempotencyKey ?? null,
  });

  // If item maps to a skin, also unlock in player_skins
  const { data: skin } = await service
    .from("skin_catalog")
    .select("id, character_id")
    .or(`id.eq.${itemId},item_id.eq.${itemId}`)
    .maybeSingle();

  if (skin) {
    await service.from("player_skins").upsert(
      { user_id: userId, skin_id: skin.id, character_id: skin.character_id },
      { onConflict: "user_id,skin_id" },
    );
  }

  return { alreadyOwnedUnique: false, item };
}

export function maskEmail(email: string | null | undefined): string | null {
  if (!email || !email.includes("@")) return null;
  const parts = email.split("@");
  if (parts.length !== 2) return null;
  const [local, domain] = parts;
  if (!local || !domain) return null;
  const visible = local.length <= 2 ? local.slice(0, 1) : local.slice(0, 2);
  return `${visible}***@${domain}`;
}

export function resolveAccountTypeFromUser(user: User, explicitType?: string): "heaven" | "google" | "guest" {
  if (explicitType === "google") return "google";
  if (explicitType === "heaven") return "heaven";
  const providers = Array.isArray(user.app_metadata?.providers)
    ? (user.app_metadata.providers as unknown[]).map((p) => String(p).toLowerCase())
    : [];
  const primaryProvider = String(user.app_metadata?.provider ?? "").toLowerCase();
  const identities = Array.isArray(user.identities) ? user.identities : [];
  const hasGoogle = primaryProvider === "google" || providers.includes("google") ||
    identities.some((id) => id.provider === "google");
  if (hasGoogle) return "google";
  const hasVerifiedEmail = Boolean(user.email && user.email_confirmed_at) ||
    primaryProvider === "email" || providers.includes("email") ||
    identities.some((id) => id.provider === "email");
  if (hasVerifiedEmail) return "heaven";
  if (explicitType === "guest" || user.is_anonymous) return "guest";
  return "heaven";
}

export function buildSafeAuthMeta(user: User, profile?: Record<string, unknown> | null) {
  const identities = Array.isArray(user.identities)
    ? user.identities.map((id) => ({
        provider: String(id.provider ?? ""),
        subject: String(id.id ?? ""),
        created_at: id.created_at ?? null,
        last_sign_in_at: id.last_sign_in_at ?? null,
      }))
    : [];
  const resolvedType = resolveAccountTypeFromUser(user, profile?.account_type as string | undefined);
  const rawProviders = Array.isArray(user.app_metadata?.providers)
    ? (user.app_metadata.providers as unknown[]).map((p) => String(p).toLowerCase())
    : (user.app_metadata?.provider ? [String(user.app_metadata.provider).toLowerCase()] : []);
  const mappedProviders = rawProviders
    .map((p) => (p === "email" ? "heaven" : (p === "anonymous" ? "guest" : p)))
    .filter((p) => Boolean(p) && (resolvedType === "guest" || p !== "guest"));
  const providers = mappedProviders.length > 0 ? Array.from(new Set(mappedProviders)) : [resolvedType];
  const effectiveIsAnonymous = Boolean(user.is_anonymous) && resolvedType === "guest";
  return {
    is_anonymous: effectiveIsAnonymous,
    masked_email: maskEmail(user.email),
    email_verified: Boolean(user.email_confirmed_at),
    providers,
    identities,
    created_at: user.created_at ?? (profile?.created_at as string | null | undefined) ?? null,
    last_sign_in_at: user.last_sign_in_at ?? (profile?.last_login_at as string | null | undefined) ?? null,
  };
}

export async function ensurePlayerInitialized(
  service: SupabaseClient,
  user: User,
  requestedUsername?: string,
  requestedAge?: number | null,
  accountType?: string,
): Promise<void> {
  const inferredType = resolveAccountTypeFromUser(user, accountType);
  const { data: existing } = await service
    .from("profiles")
    .select("id, account_type, email_verified")
    .eq("id", user.id)
    .maybeSingle();

  if (!existing) {
    const baseName = requestedUsername ??
      (user.user_metadata?.username as string | undefined) ??
      "";

    await service.rpc("fn_initialize_player_account", {
      p_user_id: user.id,
      p_username: baseName,
      p_age: requestedAge ?? null,
      p_account_type: inferredType,
    });
  } else {
    const updatePayload: Record<string, unknown> = {
      last_login_at: new Date().toISOString(),
    };
    if (existing.account_type === "guest" && inferredType !== "guest") {
      updatePayload.account_type = inferredType;
    }
    if (!existing.email_verified && Boolean(user.email_confirmed_at)) {
      updatePayload.email_verified = true;
    }
    await service
      .from("profiles")
      .update(updatePayload)
      .eq("id", user.id);
  }

  // Keep account_links aligned with verified auth identities
  if (inferredType === "guest") {
    await service.from("account_links").upsert(
      {
        user_id: user.id,
        provider: "guest",
        provider_subject: user.id,
        provider_email: null,
        is_primary: true,
      },
      { onConflict: "user_id,provider" },
    );
  } else {
    const identities = Array.isArray(user.identities) ? user.identities : [];
    const googleIdentity = identities.find((id) => id.provider === "google");
    const hasEmailIdentity = identities.some((id) => id.provider === "email") || Boolean(user.email);

    if (googleIdentity) {
      await service.from("account_links").upsert(
        {
          user_id: user.id,
          provider: "google",
          provider_subject: String(googleIdentity.id ?? user.id),
          provider_email: maskEmail(user.email),
          is_primary: inferredType === "google",
        },
        { onConflict: "user_id,provider" },
      );
    }
    if (hasEmailIdentity && inferredType === "heaven") {
      await service.from("account_links").upsert(
        {
          user_id: user.id,
          provider: "heaven",
          provider_subject: user.id,
          provider_email: maskEmail(user.email),
          is_primary: true,
        },
        { onConflict: "user_id,provider" },
      );
    }
  }
}

export async function parseJsonBody<T = Record<string, unknown>>(req: Request): Promise<T> {
  try {
    return (await req.json()) as T;
  } catch {
    return {} as T;
  }
}
