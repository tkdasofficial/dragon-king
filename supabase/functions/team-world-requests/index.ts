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

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface MemberProfileSummary {
  user_id: string;
  player_uid: string;
  username: string;
  avatar_id: string;
  frame_id: string;
  account_level: number;
}

async function fetchProfileMap(
  service: ReturnType<typeof getServiceClient>,
  userIds: string[],
): Promise<Map<string, MemberProfileSummary>> {
  const uniqueIds = Array.from(new Set(userIds.filter((id) => UUID_REGEX.test(id))));
  const out = new Map<string, MemberProfileSummary>();
  if (uniqueIds.length === 0) return out;

  const [profilesRes, xpRes] = await Promise.all([
    service
      .from("profiles")
      .select("id, player_uid, username, avatar_id, frame_id, is_banned")
      .in("id", uniqueIds),
    service
      .from("player_xp")
      .select("user_id, current_level")
      .in("user_id", uniqueIds),
  ]);

  const lvlMap = new Map<string, number>();
  for (const row of xpRes.data ?? []) {
    lvlMap.set(String(row.user_id), Number(row.current_level ?? 1));
  }

  for (const p of profilesRes.data ?? []) {
    if (p.is_banned) continue;
    const uid = String(p.id);
    out.set(uid, {
      user_id: uid,
      player_uid: String(p.player_uid ?? ""),
      username: String(p.username ?? "DragonHero"),
      avatar_id: String(p.avatar_id ?? "avatar_red_dragon"),
      frame_id: String(p.frame_id ?? "frame_obsidian_gold"),
      account_level: lvlMap.get(uid) ?? 1,
    });
  }
  return out;
}

async function loadTeamState(
  service: ReturnType<typeof getServiceClient>,
  userId: string,
) {
  const { data: membership } = await service
    .from("team_members")
    .select("team_id")
    .eq("user_id", userId)
    .maybeSingle();

  if (!membership?.team_id) {
    return {
      team_id: null,
      team_mode: "SOLO",
      max_capacity: 1,
      status: "OPEN",
      leader_id: userId,
      selected_level_id: "level-1",
      active_match_id: null,
      members: [],
      has_active_world_request: false,
    };
  }

  const teamId = String(membership.team_id);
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
  if (!team) {
    return {
      team_id: null,
      team_mode: "SOLO",
      max_capacity: 1,
      status: "OPEN",
      leader_id: userId,
      selected_level_id: "level-1",
      active_match_id: null,
      members: [],
      has_active_world_request: false,
    };
  }

  const memberIds = (membersRes.data ?? []).map((m) => String(m.user_id));
  const profileMap = await fetchProfileMap(service, memberIds);
  const members = (membersRes.data ?? []).map((m) => {
    const uid = String(m.user_id);
    const prof = profileMap.get(uid);
    return {
      user_id: uid,
      player_uid: prof?.player_uid ?? "",
      username: prof?.username ?? "DragonHero",
      avatar_id: prof?.avatar_id ?? "avatar_red_dragon",
      account_level: prof?.account_level ?? 1,
      role: String(m.role ?? "MEMBER"),
    };
  });

  return {
    team_id: String(team.id),
    team_mode: String(team.team_mode ?? "SOLO"),
    max_capacity: Number(team.max_capacity ?? 1),
    status: String(team.status ?? "OPEN"),
    leader_id: String(team.leader_id ?? userId),
    selected_level_id: String(team.selected_level_id ?? "level-1"),
    active_match_id: team.active_match_id ? String(team.active_match_id) : null,
    members,
    has_active_world_request: Boolean(activeReqRes.data?.id),
  };
}

async function loadActiveWorldRequests(
  service: ReturnType<typeof getServiceClient>,
) {
  await service.rpc("fn_sweep_expired_world_requests");

  const { data: cfgRow } = await service
    .from("game_config")
    .select("value")
    .eq("key", "world_request_config")
    .maybeSingle();

  const ttlSeconds = Number((cfgRow?.value as Record<string, unknown> | null)?.ttl_seconds ?? 300);
  const maxFeedLimit = Math.min(
    50,
    Math.max(1, Number((cfgRow?.value as Record<string, unknown> | null)?.max_feed_limit ?? 25)),
  );

  const nowIso = new Date().toISOString();
  const { data: rows } = await service
    .from("world_requests")
    .select("id, team_id, creator_id, requested_mode, status, created_at, expires_at")
    .eq("status", "ACTIVE")
    .gt("expires_at", nowIso)
    .order("created_at", { ascending: false })
    .limit(maxFeedLimit);

  const reqRows = rows ?? [];
  if (reqRows.length === 0) {
    return { world_requests: [], ttl_seconds: ttlSeconds };
  }

  const teamIds = Array.from(new Set(reqRows.map((r) => String(r.team_id))));
  const creatorIds = Array.from(new Set(reqRows.map((r) => String(r.creator_id))));

  const [teamsRes, membersRes, creatorMap] = await Promise.all([
    service
      .from("player_teams")
      .select("id, team_mode, max_capacity, status")
      .in("id", teamIds),
    service
      .from("team_members")
      .select("team_id, user_id")
      .in("team_id", teamIds),
    fetchProfileMap(service, creatorIds),
  ]);

  const teamMap = new Map<string, { team_mode: string; max_capacity: number; status: string }>();
  for (const t of teamsRes.data ?? []) {
    teamMap.set(String(t.id), {
      team_mode: String(t.team_mode ?? "SQUAD"),
      max_capacity: Number(t.max_capacity ?? 4),
      status: String(t.status ?? "OPEN"),
    });
  }

  const sizeMap = new Map<string, number>();
  for (const m of membersRes.data ?? []) {
    const tid = String(m.team_id);
    sizeMap.set(tid, (sizeMap.get(tid) ?? 0) + 1);
  }

  const world_requests = reqRows
    .map((r) => {
      const tid = String(r.team_id);
      const cid = String(r.creator_id);
      const team = teamMap.get(tid);
      const creator = creatorMap.get(cid);
      if (!team || team.status !== "OPEN" || !creator) return null;
      const currentSize = sizeMap.get(tid) ?? 1;
      const maxCap = team.max_capacity;
      if (currentSize >= maxCap) return null;

      return {
        request_id: String(r.id),
        team_id: tid,
        creator_id: cid,
        creator_player_uid: creator.player_uid,
        creator_username: creator.username,
        creator_avatar_id: creator.avatar_id,
        creator_account_level: creator.account_level,
        requested_mode: String(r.requested_mode),
        current_team_size: currentSize,
        max_capacity: maxCap,
        created_at: String(r.created_at),
        expires_at: String(r.expires_at),
      };
    })
    .filter(Boolean);

  return { world_requests, ttl_seconds: ttlSeconds };
}

function errorStatusForCode(code: string): number {
  switch (code) {
    case "TEAM_FULL":
    case "MATCH_ALREADY_STARTED":
    case "ALREADY_IN_ANOTHER_TEAM":
    case "DUPLICATE_JOIN":
    case "DUPLICATE_ACTIVE_REQUEST":
    case "TEAM_EXCEEDS_CAPACITY":
      return 409;
    case "REQUEST_NOT_FOUND":
    case "REQUEST_EXPIRED":
      return 404;
    case "NOT_TEAM_LEADER":
      return 403;
    default:
      return 400;
  }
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
    const [team_state, feed] = await Promise.all([
      loadTeamState(service, user.id),
      loadActiveWorldRequests(service),
    ]);
    return jsonResponse({ team_state, ...feed });
  }

  const body = await parseJsonBody<{
    action?: string;
    team_mode?: string;
    request_id?: string;
  }>(req);
  const action = String(body.action ?? "LIST_WORLD_REQUESTS").toUpperCase();

  if (action === "GET_TEAM_STATE") {
    const team_state = await loadTeamState(service, user.id);
    return jsonResponse({ team_state });
  }

  if (action === "LIST_WORLD_REQUESTS") {
    const [team_state, feed] = await Promise.all([
      loadTeamState(service, user.id),
      loadActiveWorldRequests(service),
    ]);
    return jsonResponse({ team_state, ...feed });
  }

  const rateErr = await enforceRateLimit(service, user.id, `world_req_${action}`, 40, 60);
  if (rateErr) return rateErr;

  if (action === "SET_TEAM_MODE") {
    const mode = String(body.team_mode ?? "").trim().toUpperCase();
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_set_player_team_mode", {
      p_user_id: user.id,
      p_team_mode: mode,
    });
    if (rpcErr) return errorResponse("TEAM_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "TEAM_ERROR");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to update team mode"), errorStatusForCode(code));
    }
    const [team_state, feed] = await Promise.all([
      loadTeamState(service, user.id),
      loadActiveWorldRequests(service),
    ]);
    return jsonResponse({ ...rpcRes, team_state, ...feed });
  }

  if (action === "CREATE_WORLD_REQUEST") {
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_create_world_request", {
      p_user_id: user.id,
    });
    if (rpcErr) return errorResponse("WORLD_REQUEST_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "CREATE_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to create World Request"), errorStatusForCode(code));
    }
    const [team_state, feed] = await Promise.all([
      loadTeamState(service, user.id),
      loadActiveWorldRequests(service),
    ]);
    return jsonResponse({ ...rpcRes, team_state, ...feed });
  }

  if (action === "JOIN_WORLD_REQUEST") {
    const requestId = String(body.request_id ?? "").trim();
    if (!UUID_REGEX.test(requestId)) {
      return errorResponse("INVALID_REQUEST_ID", "Valid request_id is required", 400);
    }
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_join_world_request_instant", {
      p_user_id: user.id,
      p_request_id: requestId,
    });
    if (rpcErr) return errorResponse("WORLD_REQUEST_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "JOIN_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to join team"), errorStatusForCode(code));
    }
    const [team_state, feed] = await Promise.all([
      loadTeamState(service, user.id),
      loadActiveWorldRequests(service),
    ]);
    return jsonResponse({ ...rpcRes, team_state, ...feed });
  }

  if (action === "CANCEL_WORLD_REQUEST") {
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_cancel_world_request", {
      p_user_id: user.id,
    });
    if (rpcErr) return errorResponse("WORLD_REQUEST_ERROR", rpcErr.message, 500);
    const [team_state, feed] = await Promise.all([
      loadTeamState(service, user.id),
      loadActiveWorldRequests(service),
    ]);
    return jsonResponse({ ...rpcRes, team_state, ...feed });
  }

  if (action === "LEAVE_TEAM") {
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_leave_team", {
      p_user_id: user.id,
    });
    if (rpcErr) return errorResponse("TEAM_ERROR", rpcErr.message, 500);
    const [team_state, feed] = await Promise.all([
      loadTeamState(service, user.id),
      loadActiveWorldRequests(service),
    ]);
    return jsonResponse({ ...rpcRes, team_state, ...feed });
  }

  return errorResponse("UNSUPPORTED_ACTION", "Unsupported team/world-request action", 400);
});
