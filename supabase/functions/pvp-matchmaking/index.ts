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

interface PvpMatchmakingRequest {
  action?: string;
  team_mode?: string;
  measured_latency_ms?: number | null;
  match_id?: string;
  accept?: boolean;
  // Optional server/mode win condition parameters for configurable settlement
  requested_outcome?: string;
  win_condition_type?: string;
  duration_seconds?: number;
  summary?: Record<string, unknown>;
}

function statusForRpcError(msg: string): { code: string; status: number } {
  if (msg.includes("SOLO_PVP_REQUIRES_SINGLE_PLAYER")) return { code: "SOLO_PVP_REQUIRES_SINGLE_PLAYER", status: 409 };
  if (msg.includes("ONLY_TEAM_LEADER_CAN_QUEUE")) return { code: "ONLY_TEAM_LEADER_CAN_QUEUE", status: 403 };
  if (msg.includes("TEAM_EXCEEDS_MODE_CAPACITY")) return { code: "TEAM_EXCEEDS_MODE_CAPACITY", status: 409 };
  if (msg.includes("ALREADY_IN_QUEUE_OR_MATCH")) return { code: "ALREADY_IN_QUEUE_OR_MATCH", status: 409 };
  if (msg.includes("ALREADY_IN_ACTIVE_PVP_MATCH")) return { code: "ALREADY_IN_ACTIVE_PVP_MATCH", status: 409 };
  if (msg.includes("LATE_JOIN")) return { code: "LATE_JOIN_FORBIDDEN", status: 403 };
  if (msg.includes("PVP_MATCH_NOT_FOUND")) return { code: "PVP_MATCH_NOT_FOUND", status: 404 };
  if (msg.includes("INVALID_")) return { code: "INVALID_INPUT", status: 400 };
  return { code: "PVP_MATCHMAKING_ERROR", status: 400 };
}

// Note: Hidden MMR is NEVER returned to player-facing client payloads (Feature 43)
async function buildPlayerPvpState(
  service: ReturnType<typeof getServiceClient>,
  userId: string,
) {
  await service.rpc("fn_pvp_sweep_expired_states");

  const [queueRes, activePartRes, mmCfgRes, teamMemRes] = await Promise.all([
    service
      .from("pvp_matchmaking_queue")
      .select("id, party_group_id, team_id, team_mode, team_size, measured_latency_ms, status, matched_pvp_match_id, joined_at, expires_at")
      .eq("user_id", userId)
      .in("status", ["QUEUED", "MATCH_FOUND", "CONFIRMED", "IN_MATCH"])
      .order("joined_at", { ascending: false })
      .limit(1)
      .maybeSingle(),
    service
      .from("pvp_match_participants")
      .select("match_id")
      .eq("user_id", userId)
      .eq("is_active", true)
      .limit(1)
      .maybeSingle(),
    service.from("game_config").select("value").eq("key", "stage5_matchmaking_config").maybeSingle(),
    service.from("team_members").select("team_id, role").eq("user_id", userId).maybeSingle(),
  ]);

  const queueRow = queueRes.data;
  const activeMatchId = activePartRes.data?.match_id ?? queueRow?.matched_pvp_match_id ?? null;

  let matchPayload: Record<string, unknown> | null = null;
  if (activeMatchId) {
    const [mRes, partsRes, resRes] = await Promise.all([
      service
        .from("pvp_matches")
        .select("id, team_mode, team_size, status, late_join_allowed, win_condition_config, confirm_deadline_at, started_at, ended_at")
        .eq("id", activeMatchId)
        .maybeSingle(),
      service
        .from("pvp_match_participants")
        .select("user_id, party_group_id, team_side, player_slot, is_party_fill, confirmation_state, confirmed_at, is_afk_ineligible, contribution_score, xp_awarded, coins_awarded")
        .eq("match_id", activeMatchId)
        .order("team_side", { ascending: true })
        .order("player_slot", { ascending: true }),
      service.from("pvp_match_results").select("*").eq("match_id", activeMatchId).maybeSingle(),
    ]);

    if (mRes.data) {
      const uids = (partsRes.data ?? []).map((p) => String(p.user_id));
      const profRes = uids.length > 0
        ? await service.from("profiles").select("id, player_uid, username").in("id", uids)
        : { data: [] };
      const profMap = new Map<string, Record<string, unknown>>();
      for (const p of profRes.data ?? []) profMap.set(String(p.id), p);

      const participants = (partsRes.data ?? []).map((p) => {
        const uid = String(p.user_id);
        const prof = profMap.get(uid);
        return {
          user_id: uid,
          player_uid: String(prof?.player_uid ?? ""),
          username: String(prof?.username ?? "DragonHero"),
          team_side: Number(p.team_side),
          player_slot: Number(p.player_slot),
          is_party_fill: Boolean(p.is_party_fill),
          confirmation_state: String(p.confirmation_state),
          is_afk_ineligible: Boolean(p.is_afk_ineligible),
          contribution_score: Number(p.contribution_score ?? 0),
          xp_awarded: Number(p.xp_awarded ?? 0),
          coins_awarded: Number(p.coins_awarded ?? 0),
        };
      });

      const myParticipant = participants.find((p) => p.user_id === userId) ?? null;

      matchPayload = {
        match_id: mRes.data.id,
        team_mode: mRes.data.team_mode,
        team_size: mRes.data.team_size,
        status: mRes.data.status,
        late_join_allowed: Boolean(mRes.data.late_join_allowed),
        win_condition_config: mRes.data.win_condition_config,
        confirm_deadline_at: mRes.data.confirm_deadline_at,
        started_at: mRes.data.started_at,
        ended_at: mRes.data.ended_at,
        my_team_side: myParticipant?.team_side ?? null,
        participants,
        result: resRes.data ?? null,
      };
    }
  }

  // Also load team voice eligibility context (SOLO has no team voice)
  let partyMemberCount = 1;
  if (teamMemRes.data?.team_id) {
    const { count } = await service
      .from("team_members")
      .select("*", { count: "exact", head: true })
      .eq("team_id", teamMemRes.data.team_id);
    partyMemberCount = Math.max(1, count ?? 1);
  }

  return {
    server_time: new Date().toISOString(),
    queue: queueRow,
    match: matchPayload,
    party_member_count: partyMemberCount,
    matchmaking_config: mmCfgRes.data?.value ?? {},
  };
}

async function fetchMatchHistoryForUser(
  service: ReturnType<typeof getServiceClient>,
  userId: string,
) {
  const { data: myParts } = await service
    .from("pvp_match_participants")
    .select("match_id, team_side, player_slot, is_party_fill, is_afk_ineligible, contribution_score, xp_awarded, coins_awarded, joined_at")
    .eq("user_id", userId)
    .order("joined_at", { ascending: false })
    .limit(25);

  const matchIds = (myParts ?? []).map((p) => String(p.match_id));
  if (matchIds.length === 0) return [];

  const [matchesRes, resultsRes] = await Promise.all([
    service
      .from("pvp_matches")
      .select("id, team_mode, team_size, status, created_at, started_at, ended_at")
      .in("id", matchIds),
    service
      .from("pvp_match_results")
      .select("match_id, team_mode, outcome, winner_side, win_condition_type, duration_seconds, summary_json, settled_at")
      .in("match_id", matchIds),
  ]);

  const matchMap = new Map<string, Record<string, unknown>>();
  for (const m of matchesRes.data ?? []) matchMap.set(String(m.id), m);
  const resMap = new Map<string, Record<string, unknown>>();
  for (const r of resultsRes.data ?? []) resMap.set(String(r.match_id), r);

  return (myParts ?? [])
    .filter((p) => resMap.has(String(p.match_id)) || ["COMPLETED", "CANCELLED", "ABORTED"].includes(String(matchMap.get(String(p.match_id))?.status ?? "")))
    .map((p) => {
      const mid = String(p.match_id);
      const m = matchMap.get(mid);
      const r = resMap.get(mid);
      const winnerSide = r?.winner_side != null ? Number(r.winner_side) : null;
      const mySide = Number(p.team_side);
      const outcomeStr = String(r?.outcome ?? "CANCELLED");
      const personalResult =
        outcomeStr === "CANCELLED" || outcomeStr === "VOID"
          ? outcomeStr
          : winnerSide == null
          ? "DRAW"
          : winnerSide === mySide
          ? "VICTORY"
          : "DEFEAT";

      return {
        match_id: mid,
        team_mode: String(r?.team_mode ?? m?.team_mode ?? "SOLO"),
        personal_result: personalResult,
        outcome: outcomeStr,
        win_condition_type: String(r?.win_condition_type ?? "CONFIGURABLE_PENDING"),
        duration_seconds: Number(r?.duration_seconds ?? 0),
        my_team_side: mySide,
        is_party_fill: Boolean(p.is_party_fill),
        is_afk_ineligible: Boolean(p.is_afk_ineligible),
        contribution_score: Number(p.contribution_score ?? 0),
        xp_awarded: Number(p.xp_awarded ?? 0),
        coins_awarded: Number(p.coins_awarded ?? 0),
        settled_at: r?.settled_at ?? m?.ended_at ?? m?.created_at,
      };
    });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "pvp-matchmaking", 90, 60);
  if (rateErr) return rateErr;

  await ensurePlayerInitialized(service, user);
  const body = await parseJsonBody<PvpMatchmakingRequest>(req);
  const action = String(body.action ?? "FETCH_PVP_STATE").toUpperCase().trim();

  if (action === "FETCH_PVP_STATE") {
    const state = await buildPlayerPvpState(service, user.id);
    return jsonResponse(state);
  }

  if (action === "FETCH_MATCH_HISTORY") {
    const history = await fetchMatchHistoryForUser(service, user.id);
    return jsonResponse({ history });
  }

  if (action === "ENTER_QUEUE") {
    const mode = String(body.team_mode ?? "SOLO").toUpperCase().trim();
    const rawLatency = body.measured_latency_ms;
    const latency =
      rawLatency != null && Number.isFinite(Number(rawLatency)) && Number(rawLatency) >= 0
        ? Math.min(5000, Math.trunc(Number(rawLatency)))
        : null;

    const { error } = await service.rpc("fn_pvp_enter_queue", {
      p_user_id: user.id,
      p_team_mode: mode,
      p_measured_latency_ms: latency,
    });
    if (error) {
      const mapped = statusForRpcError(error.message);
      return errorResponse(mapped.code, error.message, mapped.status);
    }

    // Attempt immediate match formation strictly within requested mode
    await service.rpc("fn_pvp_try_matchmake", { p_team_mode: mode });
    const state = await buildPlayerPvpState(service, user.id);
    return jsonResponse(state);
  }

  if (action === "POLL_QUEUE_AND_MATCH") {
    const mode = String(body.team_mode ?? "SOLO").toUpperCase().trim();
    if (["SOLO", "DUO", "SQUAD"].includes(mode)) {
      await service.rpc("fn_pvp_try_matchmake", { p_team_mode: mode });
    }
    const state = await buildPlayerPvpState(service, user.id);
    return jsonResponse(state);
  }

  if (action === "CANCEL_QUEUE") {
    const { data, error } = await service.rpc("fn_pvp_cancel_queue", {
      p_user_id: user.id,
    });
    if (error) {
      const mapped = statusForRpcError(error.message);
      return errorResponse(mapped.code, error.message, mapped.status);
    }
    const state = await buildPlayerPvpState(service, user.id);
    return jsonResponse({ ...state, cancel_result: data });
  }

  if (action === "CONFIRM_MATCH" || action === "DECLINE_MATCH") {
    const matchId = String(body.match_id ?? "").trim();
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_INPUT", "Valid match_id UUID is required", 400);
    }
    const accept = action === "CONFIRM_MATCH" ? (body.accept ?? true) : false;

    const { error } = await service.rpc("fn_pvp_respond_match_confirmation", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_accept: Boolean(accept),
    });
    if (error) {
      if (error.message.includes("LATE_JOIN")) {
        await logSecurityEvent(service, user.id, "PVP_LATE_JOIN_BLOCKED", "WARN", "pvp-matchmaking", { matchId });
      }
      const mapped = statusForRpcError(error.message);
      return errorResponse(mapped.code, error.message, mapped.status);
    }

    const state = await buildPlayerPvpState(service, user.id);
    return jsonResponse(state);
  }

  if (action === "ATTEMPT_LATE_JOIN") {
    const matchId = String(body.match_id ?? "").trim();
    await logSecurityEvent(service, user.id, "PVP_LATE_JOIN_BLOCKED", "WARN", "pvp-matchmaking", { matchId });
    return errorResponse("LATE_JOIN_FORBIDDEN", "Late joining into active PvP matches is disabled.", 403);
  }

  if (action === "SUBMIT_PVP_RESULT") {
    // Only authorized dedicated game server webhook (or participant verification in absence of standalone server?
    // Strict rule: Never trust client-submitted match results! Only allow when caller presents valid
    // dedicated-server secret OR restrict client calls strictly to querying settled results / cancelling own pre-start).
    const matchId = String(body.match_id ?? "").trim();
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_INPUT", "Valid match_id UUID is required", 400);
    }

    const serverSecret = (Deno.env.get("DRAGON_KING_PVP_SERVER_SECRET") ?? "").trim();
    const providedSecret = (req.headers.get("x-pvp-server-secret") ?? "").trim();
    const isAuthoritativeServer = serverSecret.length > 0 && providedSecret === serverSecret;

    if (!isAuthoritativeServer) {
      // Security rule (Feature 47): Do not trust client-submitted PvP match results or rewards!
      await logSecurityEvent(
        service,
        user.id,
        "CLIENT_PVP_RESULT_SUBMIT_REJECTED",
        "WARN",
        "pvp-matchmaking",
        { matchId, requestedOutcome: body.requested_outcome ?? null },
      );
      return errorResponse(
        "SERVER_AUTHORITY_REQUIRED",
        "PvP match outcomes require the dedicated authoritative game server.",
        403,
      );
    }

    const outcome = String(body.requested_outcome ?? "VOID").toUpperCase().trim();
    const winConditionType = String(body.win_condition_type ?? "CONFIGURABLE_PENDING").trim();
    const durationSec = Math.max(0, Math.trunc(Number(body.duration_seconds ?? 0) || 0));

    const { data, error } = await service.rpc("fn_pvp_settle_match_result", {
      p_match_id: matchId,
      p_outcome: outcome,
      p_win_condition_type: winConditionType,
      p_duration_seconds: durationSec,
      p_summary_json: body.summary ?? {},
    });
    if (error) {
      const mapped = statusForRpcError(error.message);
      return errorResponse(mapped.code, error.message, mapped.status);
    }

    const [xpRes, walletRes] = await Promise.all([
      service.from("player_xp").select("*").eq("user_id", user.id).single(),
      service.from("player_wallets").select("*").eq("user_id", user.id).single(),
    ]);
    return jsonResponse({
      settlement: data,
      player_xp: xpRes.data,
      wallet: walletRes.data,
    });
  }

  return errorResponse("UNKNOWN_ACTION", `Unsupported action: ${action}`, 400);
});
