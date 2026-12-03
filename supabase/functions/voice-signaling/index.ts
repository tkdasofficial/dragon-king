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

function errorStatusForCode(code: string): number {
  switch (code) {
    case "VOICE_TEAM_ISOLATION_VIOLATION":
    case "NOT_MATCH_PARTICIPANT":
    case "NOT_TEAM_MEMBER":
    case "PAIRWISE_MUTE_BLOCKED":
      return 403;
    case "MATCH_NOT_FOUND":
    case "ROOM_NOT_FOUND":
      return 404;
    case "VOICE_TEAM_MODE_ONLY":
      return 409;
    default:
      return 400;
  }
}

function resolveIceServerConfigFromEnv() {
  const stunRaw = (Deno.env.get("DRAGON_KING_STUN_URLS") ?? "stun:stun.l.google.com:19302").trim();
  const turnRaw = (Deno.env.get("DRAGON_KING_TURN_URLS") ?? "").trim();
  const turnUser = (Deno.env.get("DRAGON_KING_TURN_USERNAME") ?? "").trim();
  const turnCred = (Deno.env.get("DRAGON_KING_TURN_CREDENTIAL") ?? "").trim();

  const stunUrls = stunRaw
    .split(",")
    .map((s) => s.trim())
    .filter((s) => s.length > 0);
  const turnUrls = turnRaw
    .split(",")
    .map((s) => s.trim())
    .filter((s) => s.length > 0);

  const iceServers: Array<Record<string, unknown>> = [];
  if (stunUrls.length > 0) {
    iceServers.push({ urls: stunUrls });
  }
  const turnConfigured = turnUrls.length > 0 && turnUser.length > 0 && turnCred.length > 0;
  if (turnConfigured) {
    iceServers.push({
      urls: turnUrls,
      username: turnUser,
      credential: turnCred,
    });
  }

  return {
    turn_configured: turnConfigured,
    ice_servers: iceServers,
  };
}

async function loadVoiceRoomState(
  service: ReturnType<typeof getServiceClient>,
  roomId: string,
  viewerUserId: string,
) {
  const [roomRes, partRes, mutesRes] = await Promise.all([
    service
      .from("voice_rooms")
      .select("id, match_id, team_id, room_scope, status, created_at")
      .eq("id", roomId)
      .maybeSingle(),
    service
      .from("voice_room_participants")
      .select("user_id, player_number, mic_enabled, connection_state, is_speaking, audio_route, left_at")
      .eq("room_id", roomId)
      .order("player_number", { ascending: true }),
    service
      .from("voice_pairwise_mutes")
      .select("user_low_id, user_high_id, initiated_by_user_id, muted")
      .eq("room_id", roomId),
  ]);

  const room = roomRes.data;
  if (!room) return null;

  const userIds = (partRes.data ?? []).map((p) => String(p.user_id));
  const profRes = userIds.length > 0
    ? await service.from("profiles").select("id, player_uid, username").in("id", userIds)
    : { data: [] };
  const profMap = new Map<string, Record<string, unknown>>();
  for (const prof of profRes.data ?? []) profMap.set(String(prof.id), prof);

  const mutesByPeer = new Map<string, { muted: boolean; initiatedBy: string }>();
  for (const row of mutesRes.data ?? []) {
    const low = String(row.user_low_id);
    const high = String(row.user_high_id);
    if (low === viewerUserId || high === viewerUserId) {
      const peer = low === viewerUserId ? high : low;
      mutesByPeer.set(peer, {
        muted: Boolean(row.muted),
        initiatedBy: String(row.initiated_by_user_id ?? ""),
      });
    }
  }

  const participants = (partRes.data ?? []).map((p) => {
    const uid = String(p.user_id);
    const prof = profMap.get(uid);
    const muteInfo = mutesByPeer.get(uid);
    return {
      user_id: uid,
      player_uid: String(prof?.player_uid ?? ""),
      username: String(prof?.username ?? "DragonHero"),
      player_number: Number(p.player_number ?? 1),
      mic_enabled: Boolean(p.mic_enabled),
      connection_state: String(p.connection_state ?? "DISCONNECTED"),
      is_speaking: Boolean(p.is_speaking),
      audio_route: String(p.audio_route ?? "SPEAKER"),
      pairwise_muted: muteInfo?.muted ?? false,
      pairwise_muted_by_user_id: muteInfo?.muted ? muteInfo.initiatedBy : null,
    };
  });

  return {
    room_id: String(room.id),
    match_id: room.match_id ? String(room.match_id) : null,
    team_id: room.team_id ? String(room.team_id) : null,
    room_scope: String(room.room_scope),
    status: String(room.status),
    participants,
    ice_config: resolveIceServerConfigFromEnv(),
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

  const rateErr = await enforceRateLimit(service, user.id, `voice_${action || "DEFAULT"}`, 120, 60);
  if (rateErr) return rateErr;

  if (action === "GET_ICE_CONFIG") {
    return jsonResponse({ ice_config: resolveIceServerConfigFromEnv() });
  }

  if (action === "ENSURE_VOICE_ROOM") {
    const pvpMatchId = typeof body.pvp_match_id === "string" && UUID_REGEX.test(body.pvp_match_id.trim())
      ? body.pvp_match_id.trim()
      : null;
    const matchId = typeof body.match_id === "string" && UUID_REGEX.test(body.match_id.trim())
      ? body.match_id.trim()
      : null;
    const teamId = typeof body.team_id === "string" && UUID_REGEX.test(body.team_id.trim())
      ? body.team_id.trim()
      : null;
    const micEnabled = Boolean(body.mic_enabled ?? false);

    const { data: rpcRes, error: rpcErr } = pvpMatchId
      ? await service.rpc("fn_voice_ensure_pvp_room", {
          p_user_id: user.id,
          p_pvp_match_id: pvpMatchId,
          p_mic_enabled: micEnabled,
        })
      : await service.rpc("fn_voice_ensure_room", {
          p_user_id: user.id,
          p_match_id: matchId,
          p_team_id: teamId,
          p_mic_enabled: micEnabled,
        });
    if (rpcErr) return errorResponse("VOICE_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "VOICE_ROOM_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to initialize voice room"), errorStatusForCode(code));
    }

    const roomState = await loadVoiceRoomState(service, String(rpcRes.room_id), user.id);
    return jsonResponse({ ...rpcRes, voice_room: roomState });
  }

  const roomId = String(body.room_id ?? "").trim();
  if (!UUID_REGEX.test(roomId)) {
    return errorResponse("INVALID_ROOM_ID", "Valid room_id required", 400);
  }

  // Enforce strict team/match room membership for all subsequent actions
  const { data: selfPart } = await service
    .from("voice_room_participants")
    .select("room_id, user_id, left_at")
    .eq("room_id", roomId)
    .eq("user_id", user.id)
    .maybeSingle();

  if (!selfPart || selfPart.left_at) {
    return errorResponse("VOICE_TEAM_ISOLATION_VIOLATION", "You do not belong to this active team voice room", 403);
  }

  if (action === "GET_VOICE_ROOM") {
    const voice_room = await loadVoiceRoomState(service, roomId, user.id);
    if (!voice_room) return errorResponse("ROOM_NOT_FOUND", "Voice room not found", 404);
    return jsonResponse({ voice_room });
  }

  if (action === "SET_MIC_STATE") {
    const micEnabled = Boolean(body.mic_enabled ?? false);
    const connStateRaw = String(body.connection_state ?? (micEnabled ? "CONNECTED" : "MUTED")).toUpperCase();
    const connState = ["CONNECTING", "CONNECTED", "MUTED", "DISCONNECTED"].includes(connStateRaw)
      ? connStateRaw
      : (micEnabled ? "CONNECTED" : "MUTED");
    const isSpeaking = micEnabled && Boolean(body.is_speaking ?? false);
    const routeRaw = String(body.audio_route ?? "SPEAKER").toUpperCase();
    const audioRoute = ["SPEAKER", "EARPIECE", "BLUETOOTH"].includes(routeRaw) ? routeRaw : "SPEAKER";

    await service
      .from("voice_room_participants")
      .update({
        mic_enabled: micEnabled,
        connection_state: connState,
        is_speaking: isSpeaking,
        audio_route: audioRoute,
        updated_at: new Date().toISOString(),
      })
      .eq("room_id", roomId)
      .eq("user_id", user.id);

    const voice_room = await loadVoiceRoomState(service, roomId, user.id);
    return jsonResponse({ ok: true, voice_room });
  }

  if (action === "SET_PAIRWISE_MUTE") {
    const peerUserId = String(body.peer_user_id ?? "").trim();
    if (!UUID_REGEX.test(peerUserId)) {
      return errorResponse("INVALID_TARGET", "Valid peer_user_id required", 400);
    }
    const muted = Boolean(body.muted ?? true);
    const { data: rpcRes, error: rpcErr } = await service.rpc("fn_voice_set_pairwise_mute", {
      p_user_id: user.id,
      p_room_id: roomId,
      p_peer_user_id: peerUserId,
      p_muted: muted,
    });
    if (rpcErr) return errorResponse("VOICE_ERROR", rpcErr.message, 500);
    if (!rpcRes?.ok) {
      const code = String(rpcRes?.code ?? "PAIRWISE_MUTE_FAILED");
      return errorResponse(code, String(rpcRes?.message ?? "Unable to update pairwise mute"), errorStatusForCode(code));
    }

    // Notify peer with a reliable control signal so both directions update immediately
    await service.from("voice_signaling_messages").insert({
      room_id: roomId,
      sender_user_id: user.id,
      target_user_id: peerUserId,
      signal_type: "MUTE_SYNC",
      payload_json: { muted, initiated_by_user_id: user.id, bidirectional: true },
    });

    const voice_room = await loadVoiceRoomState(service, roomId, user.id);
    return jsonResponse({ ...rpcRes, voice_room });
  }

  if (action === "SEND_SIGNAL") {
    const targetUserId = String(body.target_user_id ?? "").trim();
    const signalType = String(body.signal_type ?? "").trim().toUpperCase();
    if (!UUID_REGEX.test(targetUserId) || targetUserId === user.id) {
      return errorResponse("INVALID_TARGET", "Valid teammate target_user_id required", 400);
    }
    if (!["OFFER", "ANSWER", "ICE_CANDIDATE", "BYE"].includes(signalType)) {
      return errorResponse("INVALID_SIGNAL_TYPE", "Unsupported signal_type", 400);
    }

    // Validate target is in exact same voice room (team-only isolation)
    const { data: targetPart } = await service
      .from("voice_room_participants")
      .select("user_id, left_at")
      .eq("room_id", roomId)
      .eq("user_id", targetUserId)
      .maybeSingle();

    if (!targetPart || targetPart.left_at) {
      return errorResponse("VOICE_TEAM_ISOLATION_VIOLATION", "Target player is not in your team voice room", 403);
    }

    // Respect symmetric pairwise mute: muted pair exchanges zero media offers/ICE
    const lowId = user.id < targetUserId ? user.id : targetUserId;
    const highId = user.id < targetUserId ? targetUserId : user.id;
    const { data: muteRow } = await service
      .from("voice_pairwise_mutes")
      .select("muted")
      .eq("room_id", roomId)
      .eq("user_low_id", lowId)
      .eq("user_high_id", highId)
      .maybeSingle();

    if (muteRow?.muted && signalType !== "BYE") {
      return errorResponse("PAIRWISE_MUTE_BLOCKED", "Voice link blocked by symmetric pairwise mute", 403);
    }

    const payloadJson = typeof body.payload === "object" && body.payload !== null ? body.payload : {};
    const { data: inserted, error: insErr } = await service
      .from("voice_signaling_messages")
      .insert({
        room_id: roomId,
        sender_user_id: user.id,
        target_user_id: targetUserId,
        signal_type: signalType,
        payload_json: payloadJson,
      })
      .select("id, created_at")
      .single();

    if (insErr) return errorResponse("SIGNAL_ERROR", insErr.message, 500);
    return jsonResponse({ ok: true, signal_id: inserted?.id, created_at: inserted?.created_at });
  }

  if (action === "POLL_SIGNALS") {
    const { data: msgs, error: pollErr } = await service
      .from("voice_signaling_messages")
      .select("id, sender_user_id, signal_type, payload_json, created_at")
      .eq("room_id", roomId)
      .eq("target_user_id", user.id)
      .is("consumed_at", null)
      .order("id", { ascending: true })
      .limit(50);

    if (pollErr) return errorResponse("POLL_ERROR", pollErr.message, 500);
    const ids = (msgs ?? []).map((m) => Number(m.id));
    if (ids.length > 0) {
      await service
        .from("voice_signaling_messages")
        .update({ consumed_at: new Date().toISOString() })
        .in("id", ids);
    }
    return jsonResponse({ ok: true, signals: msgs ?? [] });
  }

  if (action === "LEAVE_VOICE_ROOM") {
    await service
      .from("voice_room_participants")
      .update({
        mic_enabled: false,
        connection_state: "DISCONNECTED",
        is_speaking: false,
        left_at: new Date().toISOString(),
        updated_at: new Date().toISOString(),
      })
      .eq("room_id", roomId)
      .eq("user_id", user.id);

    return jsonResponse({ ok: true, room_id: roomId, connection_state: "DISCONNECTED" });
  }

  return errorResponse("UNSUPPORTED_ACTION", "Unsupported voice-signaling action", 400);
});
