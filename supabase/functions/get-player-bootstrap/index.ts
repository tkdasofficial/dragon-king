import {
  buildSafeAuthMeta,
  corsHeaders,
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

  const body = req.method === "POST"
    ? await parseJsonBody<{ username?: string; age?: number; account_type?: string; device_id?: string; app_version?: string }>(req)
    : {};

  await ensurePlayerInitialized(service, user, body.username, body.age ?? null, body.account_type);

  // Record/refresh active session metadata if device_id provided
  if (body.device_id) {
    await service.from("player_sessions").insert({
      user_id: user.id,
      device_id: String(body.device_id).slice(0, 64),
      app_version: body.app_version ?? req.headers.get("x-app-version") ?? "1.0",
      session_state: "active",
    });
  }

  // Parallel bootstrap fetch across all game domains
  const [
    profileRes,
    linksRes,
    walletRes,
    xpRes,
    progressRes,
    levelProgressRes,
    settingsRes,
    hudRes,
    equipRes,
    charactersRes,
    skinsRes,
    inventoryRes,
    itemCatalogRes,
    charCatalogRes,
    skinCatalogRes,
    abilityCatalogRes,
    assetRegistryRes,
    levelCatalogRes,
    xpRulesRes,
    storeOffersRes,
    royaleCfgRes,
    royalePoolRes,
    passSeasonRes,
    passTiersRes,
    passProgressRes,
    passClaimsRes,
    eventsRes,
    eventMissionsRes,
    eventProgressRes,
    mailRes,
    achievementsCatRes,
    achievementsPlayerRes,
    leaderboardsRes,
    flagsRes,
    configRes,
  ] = await Promise.all([
    service.from("profiles").select("*").eq("id", user.id).single(),
    service.from("account_links").select("*").eq("user_id", user.id),
    service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    service.from("player_xp").select("*").eq("user_id", user.id).single(),
    service.from("player_progress").select("*").eq("user_id", user.id).single(),
    service.from("player_level_progress").select("*").eq("user_id", user.id),
    service.from("player_settings").select("*").eq("user_id", user.id).single(),
    service.from("player_hud_settings").select("*").eq("user_id", user.id),
    service.from("player_equipment").select("*").eq("user_id", user.id).maybeSingle(),
    service.from("player_characters").select("*").eq("user_id", user.id),
    service.from("player_skins").select("*").eq("user_id", user.id),
    service.from("player_inventory").select("*").eq("user_id", user.id),
    service.from("item_catalog").select("*").eq("is_active", true),
    service.from("character_catalog").select("*").eq("is_active", true),
    service.from("skin_catalog").select("*").eq("is_active", true),
    service.from("ability_catalog").select("*").eq("is_active", true).order("slot_index"),
    service.from("apk_asset_registry").select("*"),
    service.from("level_catalog").select("*").order("level_number"),
    service.from("xp_rules").select("*").eq("is_active", true),
    service.from("store_offers").select("*").eq("is_active", true).order("sort_order"),
    service.from("royale_configs").select("*").eq("is_active", true),
    service.from("royale_prize_pools").select("*").eq("is_active", true),
    service.from("pass_seasons").select("*").eq("is_active", true).limit(1).maybeSingle(),
    service.from("pass_tiers").select("*").order("tier_number"),
    service.from("player_pass_progress").select("*").eq("user_id", user.id),
    service.from("pass_claims").select("*").eq("user_id", user.id),
    service.from("events").select("*").eq("is_active", true).order("sort_order"),
    service.from("event_missions").select("*").order("sort_order"),
    service.from("player_event_progress").select("*").eq("user_id", user.id),
    service.from("player_mail").select("*, mail_attachments(*)").eq("user_id", user.id).eq("is_deleted", false).order("created_at", { ascending: false }),
    service.from("achievement_catalog").select("*").eq("is_active", true).order("sort_order"),
    service.from("player_achievements").select("*").eq("user_id", user.id),
    service.from("leaderboard_definitions").select("*").eq("is_active", true),
    service.from("feature_flags").select("*"),
    service.from("game_config").select("*"),
  ]);

  return jsonResponse({
    server_time: new Date().toISOString(),
    profile: profileRes.data,
    account_links: linksRes.data ?? [],
    auth_meta: buildSafeAuthMeta(user, profileRes.data),
    wallet: walletRes.data,
    xp: xpRes.data,
    progress: progressRes.data,
    level_progress: levelProgressRes.data ?? [],
    settings: settingsRes.data,
    hud_settings: hudRes.data ?? [],
    equipment: equipRes.data,
    owned_characters: charactersRes.data ?? [],
    owned_skins: skinsRes.data ?? [],
    inventory: inventoryRes.data ?? [],
    catalogs: {
      items: itemCatalogRes.data ?? [],
      characters: charCatalogRes.data ?? [],
      skins: skinCatalogRes.data ?? [],
      abilities: abilityCatalogRes.data ?? [],
      apk_asset_registry: assetRegistryRes.data ?? [],
      levels: levelCatalogRes.data ?? [],
      xp_rules: xpRulesRes.data ?? [],
      store_offers: storeOffersRes.data ?? [],
      royale_configs: royaleCfgRes.data ?? [],
      royale_pools: royalePoolRes.data ?? [],
    },
    dragon_pass: {
      season: passSeasonRes.data,
      tiers: passTiersRes.data ?? [],
      progress: (passProgressRes.data ?? [])[0] ?? null,
      claims: passClaimsRes.data ?? [],
    },
    events: {
      events: eventsRes.data ?? [],
      missions: eventMissionsRes.data ?? [],
      progress: eventProgressRes.data ?? [],
    },
    mail: mailRes.data ?? [],
    achievements: {
      catalog: achievementsCatRes.data ?? [],
      progress: achievementsPlayerRes.data ?? [],
    },
    leaderboards: leaderboardsRes.data ?? [],
    feature_flags: flagsRes.data ?? [],
    game_config: configRes.data ?? [],
  });
});
