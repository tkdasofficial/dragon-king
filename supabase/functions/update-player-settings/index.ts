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

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST" && req.method !== "PATCH") {
    return errorResponse("METHOD_NOT_ALLOWED", "Use POST or PATCH", 405);
  }

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "update-player-settings", 40, 60);
  if (rateErr) return rateErr;

  await ensurePlayerInitialized(service, user);

  const body = await parseJsonBody<{
    settings?: Record<string, unknown>;
    hud_elements?: Array<{ element_id: string; offset_x_dp: number; offset_y_dp: number; scale: number; alpha: number }>;
  }>(req);

  if (body.settings) {
    const s = body.settings;
    const upsertRow: Record<string, unknown> = { user_id: user.id };
    if (s.movement_control_mode) upsertRow.movement_control_mode = String(s.movement_control_mode);
    if (s.joystick_mode) upsertRow.joystick_mode = String(s.joystick_mode);
    if (s.jump_control_mode) upsertRow.jump_control_mode = String(s.jump_control_mode);
    if (s.view_distance != null) upsertRow.view_distance = Math.min(1.5, Math.max(0.7, Number(s.view_distance)));
    if (s.control_opacity != null) upsertRow.control_opacity = Math.min(1.0, Math.max(0.25, Number(s.control_opacity)));
    if (s.graphics_quality) upsertRow.graphics_quality = String(s.graphics_quality);
    if (s.target_fps != null && [30, 60, 90].includes(Number(s.target_fps))) upsertRow.target_fps = Number(s.target_fps);
    if (s.shadows_enabled != null) upsertRow.shadows_enabled = Boolean(s.shadows_enabled);
    if (s.dynamic_resolution != null) upsertRow.dynamic_resolution = Boolean(s.dynamic_resolution);
    if (s.auto_fps_fallback != null) upsertRow.auto_fps_fallback = Boolean(s.auto_fps_fallback);
    if (s.fps_overlay != null) upsertRow.fps_overlay = Boolean(s.fps_overlay);
    if (s.advanced_graphics_json) upsertRow.advanced_graphics_json = s.advanced_graphics_json;
    if (s.sound_settings_json) upsertRow.sound_settings_json = s.sound_settings_json;
    if (s.vibration_settings_json) upsertRow.vibration_settings_json = s.vibration_settings_json;
    if (s.notification_settings_json) upsertRow.notification_settings_json = s.notification_settings_json;

    await service.from("player_settings").upsert(upsertRow, { onConflict: "user_id" });
  }

  if (Array.isArray(body.hud_elements)) {
    const validRows = body.hud_elements
      .filter((e) => e && typeof e.element_id === "string" && e.element_id.length <= 40)
      .map((e) => ({
        user_id: user.id,
        element_id: e.element_id,
        offset_x_dp: Math.min(800, Math.max(-800, Number(e.offset_x_dp ?? 0))),
        offset_y_dp: Math.min(800, Math.max(-800, Number(e.offset_y_dp ?? 0))),
        scale: Math.min(1.8, Math.max(0.5, Number(e.scale ?? 1))),
        alpha: Math.min(1.0, Math.max(0.2, Number(e.alpha ?? 0.9))),
      }));

    if (validRows.length > 0) {
      await service.from("player_hud_settings").upsert(validRows, { onConflict: "user_id,element_id" });
    }
  }

  const [settingsRes, hudRes] = await Promise.all([
    service.from("player_settings").select("*").eq("user_id", user.id).single(),
    service.from("player_hud_settings").select("*").eq("user_id", user.id),
  ]);

  return jsonResponse({
    settings: settingsRes.data,
    hud_settings: hudRes.data ?? [],
  });
});
