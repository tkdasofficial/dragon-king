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

function errorStatusForCode(code: string): number {
  switch (code) {
    case "EXPLICIT_LEAVE_NO_RECONNECT":
    case "SPECTATOR_ACTION_FORBIDDEN":
    case "NOT_MATCH_PARTICIPANT":
    case "NOT_A_SPECTATOR":
    case "INVALID_RECONNECT_TOKEN":
    case "HEART_AUTO_RESTORE_FORBIDDEN":
      return 403;
    case "MATCH_NOT_FOUND":
    case "SPECTATOR_TARGET_UNAVAILABLE":
      return 404;
    case "MATCH_ALREADY_ENDED":
    case "DISCONNECT_PROTECTION_ACTIVE":
    case "STALE_CLIENT_STATE":
    case "ALREADY_REPORTED_IN_MATCH":
      return 409;
    default:
      return 400;
  }
}

async function loadMatchLifecycleState(
  service: ReturnType<typeof getServiceClient>,
  userId: string,
  matchId: string,
) {
  const [matchRes, partRes, roundRes] = await Promise.all([
    service
      .from("campaign_matches")
      .select("id, team_id, leader_id, team_mode, max_capacity, level_id, level_number, status, round_status, round_ended_at, round_end_reason, reconnect_grace_seconds, reconnect_window_seconds, checkpoint_id, objective_progress_json, world_state_json, server_tick, started_at")
      .eq("id", matchId)
      .maybeSingle(),
    service
      .from("campaign_match_participants")
      .select("user_id, role, player_number, connection_status, hearts_remaining, max_hearts, life_state, explicit_leave, reconnect_allowed, protected_until, disconnect_grace_expires_at, reconnect_token, reconnect_token_version, last_server_tick, pos_x, pos_y, checkpoint_id, items_json, spectating_target_user_id")
      .eq("match_id", matchId)
      .order("player_number", { ascending: true }),
    service
      .from("campaign_match_round_results")
      .select("outcome, ended_at, active_survivors_count, eliminated_count, end_server_tick")
      .eq("match_id", matchId)
      .maybeSingle(),
  ]);

  const match = matchRes.data;
  if (!match) return null;

  const participantIds = (partRes.data ?? []).map((p) => String(p.user_id));
  const profilesRes = participantIds.length > 0
    ? await service
        .from("profiles")
        .select("id, player_uid, username, avatar_id")
        .in("id", participantIds)
    : { data: [] };

  const profileMap = new Map<string, Record<string, unknown>>();
  for (const prof of profilesRes.data ?? []) {
    profileMap.set(String(prof.id), prof);
  }

  const participants = (partRes.data ?? []).map((p) => {
    const uid = String(p.user_id);
    const prof = profileMap.get(uid);
    return {
      user_id: uid,
      player_uid: String(prof?.player_uid ?? ""),
      username: String(prof?.username ?? "DragonHero"),
      avatar_id: String(prof?.avatar_id ?? "avatar_red_dragon"),
      role: String(p.role ?? "MEMBER"),
      player_number: Number(p.player_number ?? 1),
      connection_status: String(p.connection_status ?? "CONNECTED"),
      hearts_remaining: Number(p.hearts_remaining ?? 3),
      max_hearts: Number(p.max_hearts ?? 3),
      life_state: String(p.life_state ?? "ALIVE"),
      explicit_leave: Boolean(p.explicit_leave),
      reconnect_allowed: Boolean(p.reconnect_allowed),
      protected_until: p.protected_until ? String(p.protected_until) : null,
      pos_x: Number(p.pos_x ?? 32),
      pos_y: Number(p.pos_y ?? 140),
      checkpoint_id: p.checkpoint_id ? String(p.checkpoint_id) : null,
      spectating_target_user_id: p.spectating_target_user_id ? String(p.spectating_target_user_id) : null,
      reconnect_token: uid === userId ? String(p.reconnect_token ?? "") : undefined,
      reconnect_token_version: uid === userId ? Number(p.reconnect_token_version ?? 1) : undefined,
    };
  });

  return {
    match_id: String(match.id),
    team_id: match.team_id ? String(match.team_id) : null,
    leader_id: String(match.leader_id),
    team_mode: String(match.team_mode),
    level_id: String(match.level_id),
    level_number: Number(match.level_number ?? 1),
    status: String(match.status),
    round_status: String(match.round_status ?? "ACTIVE"),
    round_ended_at: match.round_ended_at ? String(match.round_ended_at) : null,
    round_end_reason: match.round_end_reason ? String(match.round_end_reason) : null,
    reconnect_grace_seconds: Number(match.reconnect_grace_seconds ?? 45),
    reconnect_window_seconds: Number(match.reconnect_window_seconds ?? 180),
    server_tick: Number(match.server_tick ?? 0),
    checkpoint_id: match.checkpoint_id ? String(match.checkpoint_id) : null,
    objective_progress_json: match.objective_progress_json ?? {},
    world_state_json: match.world_state_json ?? {},
    round_result: roundRes.data ?? null,
    participants,
  };
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") {
    return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);
  }

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  await ensurePlayerInitialized(service, user);

  const body = await parseJsonBody<Record<string, unknown>>(req);
  const action = String(body.action ?? "").trim().toUpperCase();
  const matchId = String(body.match_id ?? "").trim();

  const rateErr = await enforceRateLimit(service, user.id, `lifecycle_${action || "DEFAULT"}`, 60, 60);
  if (rateErr) return rateErr;

  if (action === "GET_MATCH_STATE") {
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id required", 400);
    }
    const state = await loadMatchLifecycleState(service, user.id, matchId);
    if (!state) return errorResponse("MATCH_NOT_FOUND", "Match not found", 404);
    const isParticipant = state.participants.some((p) => p.user_id === user.id);
    if (!isParticipant) {
      return errorResponse("NOT_MATCH_PARTICIPANT", "Not assigned to this match", 403);
    }
    return jsonResponse({ lifecycle_state: state });
  }

  if (action === "EXPLICIT_LEAVE") {
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_match_explicit_leave", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_client_tick: Number(body.client_tick ?? 0),
    });
    if (rpcErr) return errorResponse("LIFECYCLE_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "LEAVE_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to leave match"), errorStatusForCode(code));
    }
    const lifecycle_state = await loadMatchLifecycleState(service, user.id, matchId);
    return jsonResponse({ ...rpcRes, lifecycle_state });
  }

  if (action === "UNEXPECTED_DISCONNECT") {
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_match_unexpected_disconnect", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_client_tick: Number(body.client_tick ?? 0),
    });
    if (rpcErr) return errorResponse("LIFECYCLE_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "DISCONNECT_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to mark disconnect"), errorStatusForCode(code));
    }
    const lifecycle_state = await loadMatchLifecycleState(service, user.id, matchId);
    return jsonResponse({ ...rpcRes, lifecycle_state });
  }

  if (action === "ATTEMPT_RECONNECT") {
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id required", 400);
    }
    const token = typeof body.reconnect_token === "string" ? body.reconnect_token.trim() : null;
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_match_attempt_reconnect", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_reconnect_token: token && token.length > 0 ? token : null,
      p_last_client_tick: Number(body.last_client_tick ?? 0),
    });
    if (rpcErr) return errorResponse("LIFECYCLE_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "RECONNECT_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to reconnect to match"), errorStatusForCode(code));
    }
    const lifecycle_state = await loadMatchLifecycleState(service, user.id, matchId);
    return jsonResponse({ ...rpcRes, lifecycle_state });
  }

  if (action === "REPORT_HEART_CHANGE") {
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id required", 400);
    }
    const delta = Number(body.delta ?? -1);
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_match_report_heart_change", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_delta: delta,
      p_pos_x: typeof body.pos_x === "number" ? body.pos_x : null,
      p_pos_y: typeof body.pos_y === "number" ? body.pos_y : null,
      p_checkpoint_id: typeof body.checkpoint_id === "string" ? body.checkpoint_id : null,
      p_client_tick: Number(body.client_tick ?? 0),
      p_items_json: Array.isArray(body.items_json) ? body.items_json : null,
      p_objective_progress_json: typeof body.objective_progress_json === "object" && body.objective_progress_json !== null
        ? body.objective_progress_json
        : null,
      p_world_state_json: typeof body.world_state_json === "object" && body.world_state_json !== null
        ? body.world_state_json
        : null,
    });
    if (rpcErr) return errorResponse("LIFECYCLE_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "HEART_UPDATE_FAILED");
      if (code === "SPECTATOR_ACTION_FORBIDDEN") {
        await logSecurityEvent(service, user.id, "SPECTATOR_MUTATION_REJECTED", "MEDIUM", "match-lifecycle:HEART", {
          match_id: matchId,
        });
      }
      return errorResponse(code, String(rpcRes?.message ?? "Heart update rejected"), errorStatusForCode(code));
    }
    const lifecycle_state = await loadMatchLifecycleState(service, user.id, matchId);
    return jsonResponse({ ...rpcRes, lifecycle_state });
  }

  if (action === "SWITCH_SPECTATOR_TARGET") {
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id required", 400);
    }
    const targetUserId = String(body.target_user_id ?? "").trim();
    if (!UUID_REGEX.test(targetUserId)) {
      return errorResponse("INVALID_TARGET", "Valid target_user_id required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_match_switch_spectator_target", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_target_user_id: targetUserId,
    });
    if (rpcErr) return errorResponse("LIFECYCLE_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "SWITCH_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to switch spectator POV"), errorStatusForCode(code));
    }
    const lifecycle_state = await loadMatchLifecycleState(service, user.id, matchId);
    return jsonResponse({ ...rpcRes, lifecycle_state });
  }

  if (action === "SPECTATOR_ACTION") {
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id required", 400);
    }
    const { data: part } = await service
      .from("campaign_match_participants")
      .select("life_state, explicit_leave")
      .eq("match_id", matchId)
      .eq("user_id", user.id)
      .maybeSingle();
    if (!part) {
      return errorResponse("NOT_MATCH_PARTICIPANT", "Not assigned to this match", 403);
    }
    if (part.life_state !== "ALIVE" || part.explicit_leave) {
      await logSecurityEvent(service, user.id, "SPECTATOR_MUTATION_REJECTED", "LOW", "match-lifecycle:ACTION", {
        match_id: matchId,
        attempted_action: String(body.command_type ?? "UNKNOWN"),
      });
      return errorResponse("SPECTATOR_ACTION_FORBIDDEN", "Spectators cannot move, attack, collect items, or interact", 403);
    }
    return jsonResponse({ ok: true, allowed: true });
  }

  if (action === "SUBMIT_PLAYER_REPORT") {
    const reportedUserId = String(body.reported_user_id ?? "").trim();
    if (!UUID_REGEX.test(reportedUserId)) {
      return errorResponse("INVALID_TARGET", "Valid reported_user_id required", 400);
    }
    const optMatchId = UUID_REGEX.test(matchId) ? matchId : null;
    const reasonCode = String(body.reason_code ?? "TOXIC_BEHAVIOR").trim();
    const details = String(body.details ?? "").trim();

    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_submit_player_report", {
      p_reporter_id: user.id,
      p_reported_id: reportedUserId,
      p_match_id: optMatchId,
      p_reason_code: reasonCode,
      p_details: details,
    });
    if (rpcErr) return errorResponse("REPORT_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "REPORT_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to submit report"), errorStatusForCode(code));
    }
    return jsonResponse(rpcRes);
  }

  return errorResponse("UNSUPPORTED_ACTION", "Unsupported match-lifecycle action", 400);
});
