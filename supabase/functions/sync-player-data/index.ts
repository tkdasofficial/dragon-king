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

// Delta & safe offline-queue sync endpoint for equipment, selected level, checkpoints & settings
Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "sync-player-data", 30, 60);
  if (rateErr) return rateErr;

  await ensurePlayerInitialized(service, user);

  const body = await parseJsonBody<{
    selected_level_id?: string;
    equipped_character_id?: string;
    equipped_skin_id?: string;
    toggle_equip_item_id?: string;
    checkpoint?: { level_id: string; checkpoint_index: number; spawn_x: number; spawn_y: number };
  }>(req);

  if (body.selected_level_id) {
    const { data: lvl } = await service
      .from("player_level_progress")
      .select("unlocked")
      .eq("user_id", user.id)
      .eq("level_id", body.selected_level_id)
      .maybeSingle();

    if (lvl?.unlocked || body.selected_level_id === "level-1") {
      await service
        .from("player_progress")
        .update({ selected_level_id: body.selected_level_id })
        .eq("user_id", user.id);
    }
  }

  if (body.equipped_character_id) {
    const { data: ownedChar } = await service
      .from("player_characters")
      .select("character_id")
      .eq("user_id", user.id)
      .eq("character_id", body.equipped_character_id)
      .maybeSingle();

    if (ownedChar) {
      await service
        .from("player_equipment")
        .update({ equipped_character_id: body.equipped_character_id })
        .eq("user_id", user.id);
    }
  }

  if (body.equipped_skin_id) {
    const { data: ownedSkin } = await service
      .from("player_skins")
      .select("skin_id")
      .eq("user_id", user.id)
      .eq("skin_id", body.equipped_skin_id)
      .maybeSingle();

    if (ownedSkin) {
      await service
        .from("player_equipment")
        .update({ equipped_skin_id: body.equipped_skin_id })
        .eq("user_id", user.id);
    }
  }

  if (body.toggle_equip_item_id) {
    const { data: inv } = await service
      .from("player_inventory")
      .select("id, is_equipped")
      .eq("user_id", user.id)
      .eq("item_id", body.toggle_equip_item_id)
      .maybeSingle();

    if (inv) {
      const nextEquipped = !inv.is_equipped;
      await service.from("player_inventory").update({ is_equipped: nextEquipped }).eq("id", inv.id);
      const { data: equippedRows } = await service
        .from("player_inventory")
        .select("item_id")
        .eq("user_id", user.id)
        .eq("is_equipped", true);
      const equippedIds = (equippedRows ?? []).map((r) => String(r.item_id));
      await service
        .from("player_equipment")
        .update({ equipped_cosmetic_ids: equippedIds })
        .eq("user_id", user.id);
    }
  }

  if (body.checkpoint?.level_id) {
    await service.from("player_checkpoints").upsert({
      user_id: user.id,
      level_id: body.checkpoint.level_id,
      checkpoint_index: Math.max(0, Math.trunc(Number(body.checkpoint.checkpoint_index ?? 0))),
      spawn_x: Number(body.checkpoint.spawn_x ?? 0),
      spawn_y: Number(body.checkpoint.spawn_y ?? 0),
      saved_at: new Date().toISOString(),
    }, { onConflict: "user_id,level_id" });
  }

  await service.from("profiles").update({ last_sync_at: new Date().toISOString() }).eq("id", user.id);

  const [progress, equipment, inventory] = await Promise.all([
    service.from("player_progress").select("*").eq("user_id", user.id).single(),
    service.from("player_equipment").select("*").eq("user_id", user.id).single(),
    service.from("player_inventory").select("*").eq("user_id", user.id),
  ]);

  return jsonResponse({
    synced_at: new Date().toISOString(),
    progress: progress.data,
    equipment: equipment.data,
    inventory: inventory.data ?? [],
  });
});
