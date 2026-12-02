import {
  checkIdempotency,
  corsHeaders,
  enforceRateLimit,
  ensurePlayerInitialized,
  errorResponse,
  getServiceClient,
  jsonResponse,
  logRewardAudit,
  logSecurityEvent,
  parseJsonBody,
  requireAuthenticatedUser,
  storeIdempotency,
} from "../_shared/core.ts";

interface CompleteLevelRequest {
  level_id?: string;
  stars_earned?: number;
  hearts_remaining?: number;
  coins_collected?: number;
  enemies_defeated?: number;
  boss_defeated?: boolean;
  crates_burned?: number;
  braziers_lit?: number;
  run_duration_seconds?: number;
  score?: number;
  idempotency_key?: string;
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return errorResponse("METHOD_NOT_ALLOWED", "Use POST", 405);

  const service = getServiceClient();
  const auth = await requireAuthenticatedUser(req, service);
  if (auth instanceof Response) return auth;
  const { user } = auth;

  const rateErr = await enforceRateLimit(service, user.id, "complete-level", 20, 60);
  if (rateErr) return rateErr;

  const body = await parseJsonBody<CompleteLevelRequest>(req);
  const levelId = String(body.level_id ?? "").trim();
  const idempotencyKey = body.idempotency_key ?? req.headers.get("x-idempotency-key");
  if (!levelId) return errorResponse("INVALID_INPUT", "level_id is required", 400);

  const cached = await checkIdempotency(service, user.id, "complete-level", idempotencyKey);
  if (cached) return cached;

  await ensurePlayerInitialized(service, user);

  const { data: levelDef } = await service
    .from("level_catalog")
    .select("*")
    .eq("id", levelId)
    .maybeSingle();

  if (!levelDef || !levelDef.is_released) {
    return errorResponse("LEVEL_NOT_AVAILABLE", "Stage is not released or does not exist", 404);
  }

  // Verify stage unlock progression server-side
  const { data: currentLvlProg } = await service
    .from("player_level_progress")
    .select("*")
    .eq("user_id", user.id)
    .eq("level_id", levelId)
    .maybeSingle();

  if (!currentLvlProg?.unlocked && levelDef.level_number > 1) {
    await logSecurityEvent(service, user.id, "LOCKED_LEVEL_COMPLETE_ATTEMPT", "HIGH", "complete-level", { levelId });
    return errorResponse("LEVEL_LOCKED", "Stage is locked for this account", 403);
  }

  // Clamp & sanity-check run metrics server-side
  const stars = Math.min(3, Math.max(1, Math.trunc(Number(body.stars_earned ?? 1))));
  const hearts = Math.min(8, Math.max(0, Math.trunc(Number(body.hearts_remaining ?? 1))));
  const coinsCollected = Math.min(300, Math.max(0, Math.trunc(Number(body.coins_collected ?? 0))));
  const enemiesDefeated = Math.min(120, Math.max(0, Math.trunc(Number(body.enemies_defeated ?? 0))));
  const cratesBurned = Math.min(60, Math.max(0, Math.trunc(Number(body.crates_burned ?? 0))));
  const braziersLit = Math.min(40, Math.max(0, Math.trunc(Number(body.braziers_lit ?? 0))));
  const runDurationSec = Math.min(7200, Math.max(5, Math.trunc(Number(body.run_duration_seconds ?? 30))));
  const bossDefeated = Boolean(body.boss_defeated) && levelDef.is_boss_level;

  // Reject impossible speed-clears
  if (runDurationSec < 5) {
    await service.from("integrity_checks").insert({
      user_id: user.id,
      check_type: "RUN_DURATION",
      passed: false,
      client_payload: body as unknown as Record<string, unknown>,
      server_notes: "Run duration implausibly short",
    });
    return errorResponse("INTEGRITY_CHECK_FAILED", "Invalid run duration", 422);
  }

  const isFirstClear = !(currentLvlProg?.completed ?? false);
  const clearCoins = (isFirstClear ? levelDef.first_clear_coin_reward : levelDef.repeat_clear_coin_reward) + coinsCollected;
  const clearGems = isFirstClear ? levelDef.first_clear_gem_reward : 0;
  let xpEarned = isFirstClear ? levelDef.first_clear_xp : levelDef.repeat_clear_xp;
  if (stars === 3) xpEarned += levelDef.perfect_three_star_bonus_xp;
  if (bossDefeated) xpEarned += levelDef.boss_defeat_bonus_xp;
  xpEarned += Math.min(15, Math.floor(coinsCollected / 10));

  const computedScore = Math.max(
    Number(body.score ?? 0),
    (stars * 500) + (enemiesDefeated * 35) + (coinsCollected * 5) + (bossDefeated ? 1000 : 0),
  );

  // Upsert stage progress
  await service.from("player_level_progress").upsert({
    user_id: user.id,
    level_id: levelId,
    unlocked: true,
    completed: true,
    completion_count: (currentLvlProg?.completion_count ?? 0) + 1,
    best_stars: Math.max(currentLvlProg?.best_stars ?? 0, stars),
    best_hearts_remaining: Math.max(currentLvlProg?.best_hearts_remaining ?? 0, hearts),
    best_score: Math.max(currentLvlProg?.best_score ?? 0, computedScore),
    best_time_seconds: currentLvlProg?.best_time_seconds != null
      ? Math.min(currentLvlProg.best_time_seconds, runDurationSec)
      : runDurationSec,
    first_completed_at: currentLvlProg?.first_completed_at ?? new Date().toISOString(),
    last_completed_at: new Date().toISOString(),
  }, { onConflict: "user_id,level_id" });

  // Unlock next released level if applicable
  const { data: nextLevel } = await service
    .from("level_catalog")
    .select("id, level_number")
    .eq("unlock_requirement_level_id", levelId)
    .eq("is_released", true)
    .maybeSingle();

  let highestUnlocked = levelDef.level_number;
  if (nextLevel) {
    highestUnlocked = Math.max(highestUnlocked, nextLevel.level_number);
    await service.from("player_level_progress").upsert({
      user_id: user.id,
      level_id: nextLevel.id,
      unlocked: true,
    }, { onConflict: "user_id,level_id" });
  }

  // Update aggregate progress
  const { data: agg } = await service.from("player_progress").select("*").eq("user_id", user.id).single();
  const { count: completedCount } = await service
    .from("player_level_progress")
    .select("*", { count: "exact", head: true })
    .eq("user_id", user.id)
    .eq("completed", true);

  const newStats = {
    highest_unlocked_level: Math.max(agg?.highest_unlocked_level ?? 1, highestUnlocked),
    total_levels_completed: completedCount ?? (agg?.total_levels_completed ?? 0),
    total_clears: (agg?.total_clears ?? 0) + 1,
    total_coins_collected: (agg?.total_coins_collected ?? 0) + coinsCollected,
    total_enemies_defeated: (agg?.total_enemies_defeated ?? 0) + enemiesDefeated,
    total_bosses_defeated: (agg?.total_bosses_defeated ?? 0) + (bossDefeated ? 1 : 0),
    total_crates_burned: (agg?.total_crates_burned ?? 0) + cratesBurned,
    total_braziers_lit: (agg?.total_braziers_lit ?? 0) + braziersLit,
    total_play_time_seconds: (agg?.total_play_time_seconds ?? 0) + runDurationSec,
  };
  await service.from("player_progress").update(newStats).eq("user_id", user.id);

  // Grant coins, optional gems, and XP atomically
  const coinRes = await service.rpc("fn_adjust_wallet_atomic", {
    p_user_id: user.id,
    p_currency_id: "coins",
    p_delta: clearCoins,
    p_tx_type: "EARN",
    p_reason: `stage_clear:${levelId}`,
    p_reference_id: levelId,
    p_idempotency_key: idempotencyKey ? `${idempotencyKey}:coins` : null,
  });

  if (clearGems > 0) {
    await service.rpc("fn_adjust_wallet_atomic", {
      p_user_id: user.id,
      p_currency_id: "gems",
      p_delta: clearGems,
      p_tx_type: "EARN",
      p_reason: `stage_first_clear:${levelId}`,
      p_reference_id: levelId,
      p_idempotency_key: idempotencyKey ? `${idempotencyKey}:gems` : null,
    });
  }

  const xpRes = await service.rpc("fn_grant_xp_atomic", {
    p_user_id: user.id,
    p_source_type: isFirstClear ? "LEVEL_CLEAR_FIRST" : "LEVEL_CLEAR_REPEAT",
    p_source_ref: levelId,
    p_xp_amount: xpEarned,
    p_idempotency_key: idempotencyKey ? `${idempotencyKey}:xp` : null,
  });

  // Update mission & achievement metrics
  const metricValues: Record<string, number> = {
    levels_completed: newStats.total_levels_completed,
    enemies_defeated: newStats.total_enemies_defeated,
    bosses_defeated: newStats.total_bosses_defeated,
    coins_collected: newStats.total_coins_collected,
  };

  const { data: missions } = await service.from("event_missions").select("*");
  for (const m of missions ?? []) {
    const val = metricValues[m.metric_key];
    if (val !== undefined) {
      await service.from("player_event_progress").upsert({
        user_id: user.id,
        event_id: m.event_id,
        mission_id: m.id,
        progress_value: val,
      }, { onConflict: "user_id,mission_id" });
    }
  }

  const { data: achCatalog } = await service.from("achievement_catalog").select("*").eq("is_active", true);
  for (const ach of achCatalog ?? []) {
    const val = metricValues[ach.metric_key];
    if (val !== undefined) {
      const unlocked = val >= ach.target_value;
      await service.from("player_achievements").upsert({
        user_id: user.id,
        achievement_id: ach.id,
        progress_value: Math.min(ach.target_value, val),
        unlocked,
        unlocked_at: unlocked ? new Date().toISOString() : null,
      }, { onConflict: "user_id,achievement_id" });
    }
  }

  // Update XP & high score leaderboards server-side
  const { data: latestXp } = await service.from("player_xp").select("*").eq("user_id", user.id).single();
  const { data: wallet } = await service.from("player_wallets").select("*").eq("user_id", user.id).single();

  if (latestXp) {
    await service.from("leaderboard_entries").upsert({
      leaderboard_id: "lb_total_xp",
      user_id: user.id,
      score: latestXp.total_xp,
      achieved_at: new Date().toISOString(),
    }, { onConflict: "leaderboard_id,user_id" });
  }

  const responsePayload = {
    level_id: levelId,
    is_first_clear: isFirstClear,
    stars_earned: stars,
    next_unlocked_level_id: nextLevel?.id ?? null,
    rewards: {
      coins: clearCoins,
      gems: clearGems,
      xp: xpEarned,
    },
    wallet: wallet ?? coinRes.data,
    xp: xpRes.data,
    progress: newStats,
    computed_score: computedScore,
  };

  await logRewardAudit(service, user.id, "complete-level", "STAGE_CLEAR", responsePayload, idempotencyKey);
  await storeIdempotency(service, user.id, "complete-level", idempotencyKey, 200, responsePayload);
  return jsonResponse(responsePayload);
});
