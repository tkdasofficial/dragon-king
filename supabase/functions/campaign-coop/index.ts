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
    case "NOT_TEAM_LEADER":
    case "LEVEL_LOCKED":
    case "LEADER_LEVEL_LOCKED":
    case "NOT_MATCH_PARTICIPANT":
    case "MEMBER_INELIGIBLE":
    case "ACCOUNT_UNAVAILABLE":
      return 403;
    case "MATCH_NOT_FOUND":
    case "TEAM_NOT_FOUND":
    case "LEVEL_NOT_AVAILABLE":
      return 404;
    case "PLAYER_ALREADY_IN_ACTIVE_MATCH":
    case "TEAM_ALREADY_IN_MATCH":
    case "TEAM_EXCEEDS_CAPACITY":
    case "TEAM_CAPACITY_MISMATCH":
    case "MATCH_ALREADY_STARTED":
    case "DUPLICATE_COMPLETION_CLAIM":
    case "PARTICIPANTS_NOT_READY":
    case "PLAYER_DISCONNECTED_DURING_PREP":
    case "TEAM_MEMBERSHIP_CHANGED":
    case "MATCH_NOT_ACTIVE":
    case "MATCH_NOT_PREPARING":
    case "INVALID_MATCH_STATE":
      return 409;
    default:
      return 400;
  }
}

async function fetchHighestUnlockedMap(
  service: ReturnType<typeof getServiceClient>,
  userIds: string[],
): Promise<Map<string, number>> {
  const uniqueIds = Array.from(new Set(userIds.filter((id) => UUID_REGEX.test(id))));
  const out = new Map<string, number>();
  if (uniqueIds.length === 0) return out;

  const [aggRes, lvlRes, catalogRes] = await Promise.all([
    service
      .from("player_progress")
      .select("user_id, highest_unlocked_level")
      .in("user_id", uniqueIds),
    service
      .from("player_level_progress")
      .select("user_id, level_id, unlocked")
      .in("user_id", uniqueIds)
      .eq("unlocked", true),
    service
      .from("level_catalog")
      .select("id, level_number, is_released")
      .eq("is_released", true),
  ]);

  const lvlNumById = new Map<string, number>();
  for (const c of catalogRes.data ?? []) {
    lvlNumById.set(String(c.id), Number(c.level_number ?? 1));
  }

  for (const id of uniqueIds) {
    out.set(id, 1);
  }
  for (const r of aggRes.data ?? []) {
    const uid = String(r.user_id);
    out.set(uid, Math.max(out.get(uid) ?? 1, Number(r.highest_unlocked_level ?? 1)));
  }
  for (const r of lvlRes.data ?? []) {
    const uid = String(r.user_id);
    const num = lvlNumById.get(String(r.level_id)) ?? 1;
    out.set(uid, Math.max(out.get(uid) ?? 1, num));
  }
  return out;
}

async function loadCoopState(
  service: ReturnType<typeof getServiceClient>,
  userId: string,
) {
  const dedicatedServerWsUrl = (Deno.env.get("DRAGON_KING_GAME_SERVER_WS_URL") ?? "").trim();
  const serverEndpointConfigured = dedicatedServerWsUrl.length > 0;

  const [membershipRes, selfProgressRes, activeAssignmentRes] = await Promise.all([
    service.from("team_members").select("team_id").eq("user_id", userId).maybeSingle(),
    service.from("player_progress").select("selected_level_id, highest_unlocked_level").eq("user_id", userId).maybeSingle(),
    service
      .from("campaign_match_participants")
      .select("match_id")
      .eq("user_id", userId)
      .eq("is_active_assignment", true)
      .maybeSingle(),
  ]);

  let teamState: Record<string, unknown> = {
    team_id: null,
    team_mode: "SOLO",
    max_capacity: 1,
    status: "OPEN",
    leader_id: userId,
    selected_level_id: String(selfProgressRes.data?.selected_level_id ?? "level-1"),
    active_match_id: null,
    members: [],
    has_active_world_request: false,
  };

  let selectedLevelId = String(selfProgressRes.data?.selected_level_id ?? "level-1");
  let leaderId = userId;
  let activeMatchId: string | null = activeAssignmentRes.data?.match_id
    ? String(activeAssignmentRes.data.match_id)
    : null;

  if (membershipRes.data?.team_id) {
    const teamId = String(membershipRes.data.team_id);
    const [teamRes, membersRes, activeReqRes] = await Promise.all([
      service
        .from("player_teams")
        .select("id, leader_id, team_mode, max_capacity, status, selected_level_id, active_match_id")
        .eq("id", teamId)
        .maybeSingle(),
      service
        .from("team_members")
        .select("user_id, role, joined_at")
        .eq("team_id", teamId)
        .order("joined_at", { ascending: true }),
      service
        .from("world_requests")
        .select("id")
        .eq("team_id", teamId)
        .eq("status", "ACTIVE")
        .gt("expires_at", new Date().toISOString())
        .maybeSingle(),
    ]);

    const team = teamRes.data;
    if (team) {
      leaderId = String(team.leader_id ?? userId);
      selectedLevelId = String(team.selected_level_id ?? selectedLevelId ?? "level-1");
      if (!activeMatchId && team.active_match_id) {
        activeMatchId = String(team.active_match_id);
      }

      const memberIds = (membersRes.data ?? []).map((m) => String(m.user_id));
      const [profilesRes, xpRes, highestMap] = await Promise.all([
        memberIds.length > 0
          ? service
              .from("profiles")
              .select("id, player_uid, username, avatar_id")
              .in("id", memberIds)
          : Promise.resolve({ data: [] }),
        memberIds.length > 0
          ? service
              .from("player_xp")
              .select("user_id, current_level")
              .in("user_id", memberIds)
          : Promise.resolve({ data: [] }),
        fetchHighestUnlockedMap(service, memberIds),
      ]);

      const profMap = new Map<string, Record<string, unknown>>();
      for (const p of profilesRes.data ?? []) profMap.set(String(p.id), p);
      const xpMap = new Map<string, number>();
      for (const x of xpRes.data ?? []) xpMap.set(String(x.user_id), Number(x.current_level ?? 1));

      const members = (membersRes.data ?? []).map((m) => {
        const uid = String(m.user_id);
        const prof = profMap.get(uid);
        return {
          user_id: uid,
          player_uid: String(prof?.player_uid ?? ""),
          username: String(prof?.username ?? "DragonHero"),
          avatar_id: String(prof?.avatar_id ?? "avatar_red_dragon"),
          account_level: xpMap.get(uid) ?? 1,
          role: String(m.role ?? "MEMBER"),
          highest_unlocked_level: highestMap.get(uid) ?? 1,
        };
      });

      teamState = {
        team_id: String(team.id),
        team_mode: String(team.team_mode ?? "SOLO"),
        max_capacity: Number(team.max_capacity ?? 1),
        status: String(team.status ?? "OPEN"),
        leader_id: leaderId,
        selected_level_id: selectedLevelId,
        active_match_id: team.active_match_id ? String(team.active_match_id) : null,
        members,
        has_active_world_request: Boolean(activeReqRes.data?.id),
      };
    }
  }

  let activeMatch: Record<string, unknown> | null = null;
  if (activeMatchId && UUID_REGEX.test(activeMatchId)) {
    const [matchRes, partRes, snapRes] = await Promise.all([
      service
        .from("campaign_matches")
        .select("*")
        .eq("id", activeMatchId)
        .maybeSingle(),
      service
        .from("campaign_match_participants")
        .select("user_id, role, connection_status, is_active_assignment, joined_at, ready_at")
        .eq("match_id", activeMatchId)
        .order("joined_at", { ascending: true }),
      service
        .from("campaign_match_progression_snapshots")
        .select("*")
        .eq("match_id", activeMatchId),
    ]);

    const match = matchRes.data;
    if (match && (match.status === "PREPARING" || match.status === "ACTIVE")) {
      const partIds = (partRes.data ?? []).map((p) => String(p.user_id));
      const [profilesRes, highestMap] = await Promise.all([
        partIds.length > 0
          ? service.from("profiles").select("id, username").in("id", partIds)
          : Promise.resolve({ data: [] }),
        fetchHighestUnlockedMap(service, partIds),
      ]);
      const nameMap = new Map<string, string>();
      for (const p of profilesRes.data ?? []) nameMap.set(String(p.id), String(p.username ?? "DragonHero"));
      const snapMap = new Map<string, Record<string, unknown>>();
      for (const s of snapRes.data ?? []) snapMap.set(String(s.user_id), s);

      const levelNum = Number(match.level_number ?? 1);
      const participants = (partRes.data ?? []).map((p) => {
        const uid = String(p.user_id);
        const snap = snapMap.get(uid);
        const preHighest = snap
          ? Number(snap.pre_match_highest_unlocked_level ?? 1)
          : (highestMap.get(uid) ?? 1);
        const eligible = snap
          ? Boolean(snap.eligible_for_unlock)
          : preHighest >= levelNum;
        return {
          user_id: uid,
          username: nameMap.get(uid) ?? "DragonHero",
          role: String(p.role ?? "MEMBER"),
          connection_status: String(p.connection_status ?? "PREPARING"),
          pre_match_highest_level: preHighest,
          eligible_for_unlock: eligible,
        };
      });

      const mySnapRaw = snapMap.get(userId);
      const mySnapshot = mySnapRaw
        ? {
            match_id: String(mySnapRaw.match_id),
            user_id: String(mySnapRaw.user_id),
            pre_match_highest_unlocked_level: Number(mySnapRaw.pre_match_highest_unlocked_level ?? 1),
            pre_match_selected_level_unlocked: Boolean(mySnapRaw.pre_match_selected_level_unlocked),
            team_leader_id: String(mySnapRaw.team_leader_id),
            selected_level_id: String(mySnapRaw.selected_level_id),
            selected_level_number: Number(mySnapRaw.selected_level_number ?? 1),
            eligible_for_unlock: Boolean(mySnapRaw.eligible_for_unlock),
            snapshot_captured_at: String(mySnapRaw.snapshot_captured_at ?? ""),
          }
        : null;

      activeMatch = {
        match_id: String(match.id),
        team_id: match.team_id ? String(match.team_id) : null,
        leader_id: String(match.leader_id),
        team_mode: String(match.team_mode),
        max_capacity: Number(match.max_capacity),
        level_id: String(match.level_id),
        level_number: levelNum,
        status: String(match.status),
        dedicated_server_required: Boolean(match.dedicated_server_required),
        dedicated_server_url: match.dedicated_server_url
          ? String(match.dedicated_server_url)
          : (serverEndpointConfigured ? dedicatedServerWsUrl : null),
        abort_reason: match.abort_reason ? String(match.abort_reason) : null,
        created_at: String(match.created_at),
        started_at: match.started_at ? String(match.started_at) : null,
        participants,
        my_snapshot: mySnapshot,
      };
    }
  }

  return {
    team_state: teamState,
    selected_level_id: selectedLevelId,
    leader_id: leaderId,
    server_endpoint_configured: serverEndpointConfigured,
    dedicated_server_ws_url: serverEndpointConfigured ? dedicatedServerWsUrl : null,
    active_match: activeMatch,
  };
}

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

  if (req.method === "GET") {
    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ coop_state });
  }

  const body = await parseJsonBody<Record<string, unknown>>(req);
  const action = String(body.action ?? "GET_COOP_STATE").trim().toUpperCase();

  if (action === "GET_COOP_STATE") {
    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ coop_state });
  }

  const rateErr = await enforceRateLimit(service, user.id, `coop_${action}`, 40, 60);
  if (rateErr) return rateErr;

  if (action === "SELECT_CAMPAIGN_LEVEL") {
    const levelId = String(body.level_id ?? "").trim();
    if (!levelId) {
      return errorResponse("INVALID_INPUT", "level_id is required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_coop_select_campaign_level", {
      p_user_id: user.id,
      p_level_id: levelId,
    });
    if (rpcErr) return errorResponse("COOP_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "SELECT_LEVEL_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to select campaign level"), errorStatusForCode(code));
    }
    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ ...rpcRes, coop_state });
  }

  if (action === "PREPARE_CAMPAIGN_MATCH") {
    // Reject any client attempt to inject arbitrary player lists or unlock claims
    if ("eligible_for_unlock" in body || "pre_match_highest_unlocked_level" in body) {
      await logSecurityEvent(service, user.id, "CLIENT_PROGRESSION_TAMPER_ATTEMPT", "HIGH", "campaign-coop:PREPARE", {
        attempted_fields: Object.keys(body),
      });
    }

    const levelId = typeof body.level_id === "string" ? body.level_id.trim() : null;
    const rawDisconnected = Array.isArray(body.disconnected_user_ids) ? body.disconnected_user_ids : [];
    const disconnectedUserIds = rawDisconnected
      .map((v) => String(v ?? "").trim())
      .filter((v) => UUID_REGEX.test(v));
    const rawAutoReady = Array.isArray(body.auto_ready_member_ids) ? body.auto_ready_member_ids : [];
    const autoReadyMemberIds = rawAutoReady
      .map((v) => String(v ?? "").trim())
      .filter((v) => UUID_REGEX.test(v));

    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_coop_prepare_campaign_match", {
      p_user_id: user.id,
      p_level_id: levelId && levelId.length > 0 ? levelId : null,
      p_disconnected_user_ids: disconnectedUserIds,
      p_auto_ready_member_ids: autoReadyMemberIds,
    });
    if (rpcErr) return errorResponse("COOP_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "PREPARE_MATCH_FAILED");
      const coop_state = await loadCoopState(service, user.id);
      return errorResponse(code, String(rpcRes?.message ?? "Unable to prepare campaign match"), errorStatusForCode(code), {
        coop_state,
      });
    }
    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ ...rpcRes, coop_state });
  }

  if (action === "CONFIRM_PARTICIPANT_READY") {
    const matchId = String(body.match_id ?? "").trim();
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id is required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_coop_confirm_participant_ready", {
      p_user_id: user.id,
      p_match_id: matchId,
    });
    if (rpcErr) return errorResponse("COOP_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "READY_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to confirm readiness"), errorStatusForCode(code));
    }
    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ ...rpcRes, coop_state });
  }

  if (action === "MARK_PREP_DISCONNECTED" || action === "CANCEL_MATCH_PREPARATION") {
    const matchId = String(body.match_id ?? "").trim();
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id is required", 400);
    }
    const reason = action === "CANCEL_MATCH_PREPARATION"
      ? "CANCELLED_BY_LEADER"
      : String(body.reason ?? "PLAYER_DISCONNECTED_DURING_PREP").trim().slice(0, 80);
    const rawDisconnectedUid = typeof body.disconnected_user_id === "string" ? body.disconnected_user_id.trim() : "";
    const disconnectedUid = UUID_REGEX.test(rawDisconnectedUid) ? rawDisconnectedUid : null;

    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_coop_abort_match_preparation", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_reason: reason,
      p_disconnected_user_id: disconnectedUid,
    });
    if (rpcErr) return errorResponse("COOP_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "ABORT_PREP_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to abort match preparation"), errorStatusForCode(code));
    }
    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ ...rpcRes, coop_state });
  }

  if (action === "START_CAMPAIGN_MATCH") {
    const matchId = String(body.match_id ?? "").trim();
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id is required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_coop_start_campaign_match", {
      p_user_id: user.id,
      p_match_id: matchId,
    });
    if (rpcErr) return errorResponse("COOP_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "START_MATCH_FAILED");
      const coop_state = await loadCoopState(service, user.id);
      return errorResponse(code, String(rpcRes?.message ?? "Unable to start campaign match"), errorStatusForCode(code), {
        coop_state,
      });
    }

    const dedicatedServerWsUrl = (Deno.env.get("DRAGON_KING_GAME_SERVER_WS_URL") ?? "").trim();
    if (dedicatedServerWsUrl) {
      await service
        .from("campaign_matches")
        .update({ dedicated_server_url: dedicatedServerWsUrl })
        .eq("id", matchId);
    }

    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ ...rpcRes, coop_state });
  }

  if (action === "COMPLETE_COOP_MATCH") {
    const matchId = String(body.match_id ?? "").trim();
    if (!UUID_REGEX.test(matchId)) {
      return errorResponse("INVALID_MATCH_ID", "Valid match_id is required", 400);
    }

    // Security audit & ignore if client tries to tamper with snapshot/unlock authority
    const forbiddenFields = [
      "eligible_for_unlock",
      "unlock_granted",
      "unlocked_level_id",
      "pre_match_highest_unlocked_level",
      "highest_unlocked_level",
      "coins_granted",
      "gems_granted",
    ].filter((k) => k in body);
    if (forbiddenFields.length > 0) {
      await logSecurityEvent(service, user.id, "CLIENT_PROGRESSION_TAMPER_ATTEMPT", "HIGH", "campaign-coop:COMPLETE", {
        match_id: matchId,
        forbidden_fields: forbiddenFields,
      });
    }

    const idempotencyKey = req.headers.get("x-idempotency-key") ??
      (typeof body.idempotency_key === "string" ? body.idempotency_key.trim() : null);

    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_coop_complete_campaign_match", {
      p_user_id: user.id,
      p_match_id: matchId,
      p_stars_earned: Number(body.stars_earned ?? 1),
      p_hearts_remaining: Number(body.hearts_remaining ?? 1),
      p_coins_collected: Number(body.coins_collected ?? 0),
      p_enemies_defeated: Number(body.enemies_defeated ?? 0),
      p_boss_defeated: Boolean(body.boss_defeated ?? false),
      p_crates_burned: Number(body.crates_burned ?? 0),
      p_braziers_lit: Number(body.braziers_lit ?? 0),
      p_run_duration_seconds: Number(body.run_duration_seconds ?? 30),
      p_idempotency_key: idempotencyKey,
    });
    if (rpcErr) return errorResponse("COOP_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "COMPLETE_MATCH_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to complete campaign match"), errorStatusForCode(code));
    }

    const coop_state = await loadCoopState(service, user.id);
    return jsonResponse({ ...rpcRes, coop_state });
  }

  return errorResponse("UNSUPPORTED_ACTION", "Unsupported campaign co-op action", 400);
});
