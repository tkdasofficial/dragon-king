import {
  corsHeaders,
  enforceRateLimit,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  logSecurityEvent,
  parseJsonBody,
  requireAuthenticatedUser,
} from "../_shared/core.ts";

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface ActivityProgressionRequest {
  action?: string;
  session_key?: string;
  mode_kind?: string;
  level_id?: string | null;
  pvp_match_id?: string | null;
  campaign_match_id?: string | null;
  max_forward_x?: number;
  enemy_basic_ids?: string[];
  enemy_elite_ids?: string[];
  boss_ids?: string[];
  coin_ids?: string[];
  objective_ids?: string[];
  secret_ids?: string[];
  puzzle_ids?: string[];
  idle_seconds?: number;
  meaningful_actions?: number;
  distinct_input_kinds?: number;
  max_consecutive_same_input?: number;
  is_spectator?: boolean;
  is_losing_team?: boolean;
}

function cleanStringArray(arr: unknown, maxLen: number): string[] {
  if (!Array.isArray(arr)) return [];
  const out: string[] = [];
  const seen = new Set<string>();
  for (const raw of arr) {
    if (out.length >= maxLen) break;
    const s = String(raw ?? "").trim().slice(0, 80);
    if (!s || seen.has(s)) continue;
    seen.add(s);
    out.push(s);
  }
  return out;
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "activity-progression", 90, 60);
  if (rateErr) return rateErr;

  await ensurePlayerInitialized(service, user);
  const body = await parseJsonBody<ActivityProgressionRequest>(req);
  const action = String(body.action ?? "FETCH_PROGRESSION_SUMMARY").toUpperCase().trim();

  if (action === "FETCH_PROGRESSION_SUMMARY") {
    const [xpRes, rulesRes, cfgRes, txRes] = await Promise.all([
      service.from("player_xp").select("*").eq("user_id", user.id).single(),
      service.from("xp_rules").select("*").eq("is_active", true),
      service.from("game_config").select("value").eq("key", "stage5_progression_config").maybeSingle(),
      service
        .from("xp_transactions")
        .select("id, source_type, source_ref, xp_granted, total_xp_after, level_before, level_after, created_at")
        .eq("user_id", user.id)
        .order("created_at", { ascending: false })
        .limit(20),
    ]);

    return jsonResponse({
      player_xp: xpRes.data,
      xp_rules: rulesRes.data ?? [],
      progression_config: cfgRes.data?.value ?? {},
      recent_xp_transactions: txRes.data ?? [],
    });
  }

  if (action === "SUBMIT_GAMEPLAY_CONTRIBUTION" || action === "HEARTBEAT_ACTIVITY") {
    const sessionKey = String(body.session_key ?? "").trim().slice(0, 120);
    if (!sessionKey) {
      return errorResponse("INVALID_INPUT", "session_key is required", 400);
    }

    const modeKind = String(body.mode_kind ?? "CAMPAIGN").toUpperCase().trim();
    if (!["CAMPAIGN", "COOP", "PVP"].includes(modeKind)) {
      return errorResponse("INVALID_MODE", "mode_kind must be CAMPAIGN, COOP, or PVP", 400);
    }

    const pvpMatchId = body.pvp_match_id && UUID_REGEX.test(body.pvp_match_id) ? body.pvp_match_id : null;
    const campaignMatchId = body.campaign_match_id && UUID_REGEX.test(body.campaign_match_id) ? body.campaign_match_id : null;

    if (modeKind === "PVP" && !pvpMatchId) {
      return errorResponse("INVALID_INPUT", "pvp_match_id is required for PVP progression", 400);
    }

    // Never trust client-submitted XP values; accept only raw verifiable activity events/ids
    const { data, error } = await service.rpc("fn_stage5_validate_and_grant_activity_xp", {
      p_user_id: user.id,
      p_session_key: sessionKey,
      p_mode_kind: modeKind,
      p_level_id: body.level_id ?? null,
      p_pvp_match_id: pvpMatchId,
      p_campaign_match_id: campaignMatchId,
      p_max_forward_x: Math.max(0, Number(body.max_forward_x ?? 0) || 0),
      p_enemy_basic_ids: cleanStringArray(body.enemy_basic_ids, 80),
      p_enemy_elite_ids: cleanStringArray(body.enemy_elite_ids, 15),
      p_boss_ids: cleanStringArray(body.boss_ids, 3),
      p_coin_ids: cleanStringArray(body.coin_ids, 150),
      p_objective_ids: cleanStringArray(body.objective_ids, 25),
      p_secret_ids: cleanStringArray(body.secret_ids, 15),
      p_puzzle_ids: cleanStringArray(body.puzzle_ids, 20),
      p_idle_seconds: Math.max(0, Math.trunc(Number(body.idle_seconds ?? 0) || 0)),
      p_meaningful_actions: Math.max(0, Math.trunc(Number(body.meaningful_actions ?? 0) || 0)),
      p_distinct_input_kinds: Math.max(0, Math.trunc(Number(body.distinct_input_kinds ?? 0) || 0)),
      p_max_consecutive_same_input: Math.max(0, Math.trunc(Number(body.max_consecutive_same_input ?? 0) || 0)),
      p_is_spectator: Boolean(body.is_spectator),
      p_is_losing_team: Boolean(body.is_losing_team),
    });

    if (error) {
      if (error.message.includes("NOT_PVP_PARTICIPANT")) {
        await logSecurityEvent(service, user.id, "UNAUTHORIZED_PVP_XP_CLAIM", "HIGH", "activity-progression", {
          sessionKey,
          pvpMatchId,
        });
        return errorResponse("FORBIDDEN", "Not a participant of the specified PvP match", 403);
      }
      return errorResponse("ACTIVITY_XP_ERROR", error.message, 400);
    }

    if (data?.is_afk_ineligible) {
      await logSecurityEvent(service, user.id, "STAGE5_AFK_OR_FARM_DENIED", "INFO", "activity-progression", {
        sessionKey,
        reason: data.afk_reason ?? "AFK",
      });
    }

    return jsonResponse(data);
  }

  return errorResponse("UNKNOWN_ACTION", `Unsupported action: ${action}`, 400);
});
