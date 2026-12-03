package com.dragonking.android.backend

import android.content.Context
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.CharacterProgressionEntry
import com.dragonking.android.progression.GuestAccountValidator
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.progression.localdb.BackendCacheEntity
import com.dragonking.android.progression.localdb.DragonKingDatabase
import com.dragonking.android.progression.localdb.PendingSyncOpEntity
import com.dragonking.android.progression.localdb.PlayerLocalDao
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.HudElementId
import com.dragonking.android.ui.PlayerProfileStats
import com.dragonking.android.ui.TeamMode
import com.dragonking.android.world.LevelRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CloudSyncStatus(
    val isConfigured: Boolean = false,
    val isSyncing: Boolean = false,
    val pendingQueueCount: Int = 0,
    val lastSyncEpochMillis: Long = 0L,
    val lastSyncMessage: String = "Connecting..."
)

data class BootstrapHydrationResult(
    val bundle: PersistedPlayerBundle,
    val remoteCatalog: RemoteServerCatalogSnapshot,
    val missingAssets: List<MissingAssetReport>,
    val authMeta: AuthMetaInfo = AuthMetaInfo()
)

/**
 * Coordinates offline-first Room sync queue, local JSON bootstrap cache,
 * server-authoritative Edge Function invocations, conflict resolution, and XP 1..100 updates.
 */
class BackendSyncCoordinator(
    context: Context? = null,
    val sessionManager: SessionManager = SessionManager(context),
    val client: SupabaseClient = SupabaseClient(sessionManager)
) {
    private val dao: PlayerLocalDao? by lazy {
        context?.applicationContext?.let { DragonKingDatabase.getInstance(it).playerLocalDao() }
    }
    private val queueMutex = Mutex()
    private val memoryQueue = mutableListOf<PendingSyncOpEntity>()

    suspend fun enqueueOperation(
        endpoint: String,
        payload: JSONObject,
        idempotencyKey: String = UUID.randomUUID().toString()
    ) = queueMutex.withLock {
        val op = PendingSyncOpEntity(
            id = UUID.randomUUID().toString(),
            endpoint = endpoint,
            payloadJson = payload.toString(),
            idempotencyKey = idempotencyKey,
            createdAtEpochMillis = System.currentTimeMillis()
        )
        val localDao = dao
        if (localDao != null) {
            withContext(Dispatchers.IO) { localDao.upsertSyncOp(op) }
        } else {
            memoryQueue += op
        }
    }

    suspend fun pendingCount(): Int = queueMutex.withLock {
        val localDao = dao
        if (localDao != null) withContext(Dispatchers.IO) { localDao.getPendingSyncOps().size }
        else memoryQueue.size
    }

    suspend fun clearPendingMemoryQueue() = queueMutex.withLock {
        memoryQueue.clear()
    }

    suspend fun flushPendingQueue(): Int = queueMutex.withLock {
        if (!SupabaseConfig.current().isConfigured || !sessionManager.current.isSignedIn) {
            return@withLock pendingCountUnlocked()
        }
        val ops = loadQueueUnlocked()
        for (op in ops) {
            val payload = runCatching { JSONObject(op.payloadJson) }.getOrElse { JSONObject() }
            when (val res = client.invokeFunction(
                functionName = op.endpoint,
                body = payload,
                idempotencyKey = op.idempotencyKey
            )) {
                is BackendResult.Success -> removeOpUnlocked(op.id)
                is BackendResult.Error -> {
                    if (!res.isNetworkError && res.httpStatus in 400..499 && res.httpStatus != 401 && res.httpStatus != 429) {
                        // Permanent client/conflict rejection (e.g. already claimed idempotently or invalid payload)
                        removeOpUnlocked(op.id)
                    } else {
                        val updated = op.copy(
                            attemptCount = op.attemptCount + 1,
                            lastAttemptEpochMillis = System.currentTimeMillis(),
                            lastError = res.message
                        )
                        upsertOpUnlocked(updated)
                        if (res.isNetworkError) break
                    }
                }
            }
        }
        pendingCountUnlocked()
    }

    suspend fun fetchBootstrap(
        currentBundle: PersistedPlayerBundle,
        deviceId: String,
        appVersion: String
    ): BackendResult<BootstrapHydrationResult> {
        // Flush any queued offline mutations first so server bootstrap includes them
        flushPendingQueue()

        val body = JSONObject().apply {
            if (currentBundle.account.hasValidAccount && currentBundle.account.usernameClaimed) {
                put("username", currentBundle.account.username)
                if (currentBundle.account.age in GuestAccountValidator.MIN_AGE..GuestAccountValidator.MAX_AGE) {
                    put("age", currentBundle.account.age)
                }
                put("account_type", when (currentBundle.account.authProvider) {
                    AuthProvider.EMAIL -> "heaven"
                    AuthProvider.GOOGLE -> "google"
                    else -> "guest"
                })
            }
            put("device_id", deviceId)
            put("app_version", appVersion)
        }

        return when (val res = client.invokeFunction("get-player-bootstrap", body)) {
            is BackendResult.Success -> {
                val hydrated = runCatching {
                    hydrateFromBootstrapJson(res.data, currentBundle)
                }.getOrElse { ex ->
                    return BackendResult.Error(
                        code = "INVALID_BOOTSTRAP",
                        message = ex.message ?: "Incomplete player profile received from server.",
                        httpStatus = 502
                    )
                }
                cacheJson(CACHE_KEY_BOOTSTRAP, res.data)
                BackendResult.Success(hydrated)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun loadCachedBootstrap(currentBundle: PersistedPlayerBundle): BootstrapHydrationResult? {
        val localDao = dao ?: return null
        val cached = withContext(Dispatchers.IO) { localDao.getCacheEntry(CACHE_KEY_BOOTSTRAP) } ?: return null
        val json = runCatching { JSONObject(cached.jsonPayload) }.getOrNull() ?: return null
        return runCatching { hydrateFromBootstrapJson(json, currentBundle) }.getOrNull()
    }

    suspend fun syncLevelCompletion(
        levelId: String,
        starsEarned: Int,
        heartsRemaining: Int,
        coinsCollected: Int,
        enemiesDefeated: Int,
        bossDefeated: Boolean,
        cratesBurned: Int,
        braziersLit: Int,
        runDurationSeconds: Float
    ): BackendResult<JSONObject> {
        val idempKey = UUID.randomUUID().toString()
        val payload = JSONObject().apply {
            put("level_id", levelId)
            put("stars_earned", starsEarned.coerceIn(1, 3))
            put("hearts_remaining", heartsRemaining.coerceAtLeast(0))
            put("coins_collected", coinsCollected.coerceAtLeast(0))
            put("enemies_defeated", enemiesDefeated.coerceAtLeast(0))
            put("boss_defeated", bossDefeated)
            put("crates_burned", cratesBurned.coerceAtLeast(0))
            put("braziers_lit", braziersLit.coerceAtLeast(0))
            put("run_duration_seconds", runDurationSeconds.toInt().coerceAtLeast(5))
            put("idempotency_key", idempKey)
        }

        val res = client.invokeFunction("complete-level", payload, idempotencyKey = idempKey)
        if (res is BackendResult.Error && (res.isNetworkError || res.code == "SUPABASE_NOT_CONFIGURED")) {
            enqueueOperation("complete-level", payload, idempKey)
        }
        return res
    }

    suspend fun syncPlayerSettings(settings: GameSettings): BackendResult<JSONObject> {
        val body = JSONObject().apply {
            put("settings", JSONObject().apply {
                put("movement_control_mode", settings.controls.controlMode.name)
                put("joystick_mode", settings.controls.joystickMode.name)
                put("jump_control_mode", settings.controls.jumpInputMode.name)
                put("view_distance", settings.controls.viewDistance.virtualHeight)
                put("control_opacity", settings.controls.controlOpacity)
                put("graphics_quality", settings.graphics.quality.name)
                put("target_fps", settings.graphics.targetFps.fps)
                put("shadows_enabled", settings.graphics.shadowsEnabled)
                put("dynamic_resolution", settings.graphics.dynamicResolutionEnabled)
                put("auto_fps_fallback", settings.graphics.autoFpsFallbackEnabled)
                put("fps_overlay", settings.graphics.showPerformanceOverlay)
                put("sound_settings_json", JSONObject().apply {
                    put("master_enabled", settings.sound.masterEnabled)
                    put("master_volume", settings.sound.masterVolume)
                })
                put("vibration_settings_json", JSONObject().apply {
                    put("master_enabled", settings.vibration.masterEnabled)
                    put("intensity", settings.vibration.intensity)
                })
            })
            val hudArr = JSONArray()
            HudElementId.entries.forEach { elemId ->
                val tf = settings.controls.hudLayout.get(elemId)
                hudArr.put(JSONObject().apply {
                    put("element_id", elemId.name)
                    put("offset_x_dp", tf.offsetXFraction)
                    put("offset_y_dp", tf.offsetYFraction)
                    put("scale", tf.scale)
                    put("alpha", tf.alpha)
                })
            }
            put("hud_elements", hudArr)
        }
        val res = client.invokeFunction("update-player-settings", body)
        if (res is BackendResult.Error && res.isNetworkError) {
            enqueueOperation("update-player-settings", body)
        }
        return res
    }

    suspend fun syncEquipmentOrStage(
        selectedLevelId: String? = null,
        equippedCharacterId: String? = null,
        toggleEquipItemId: String? = null
    ): BackendResult<JSONObject> {
        val body = JSONObject().apply {
            if (selectedLevelId != null) put("selected_level_id", selectedLevelId)
            if (equippedCharacterId != null) put("equipped_character_id", equippedCharacterId)
            if (toggleEquipItemId != null) put("toggle_equip_item_id", toggleEquipItemId)
        }
        val res = client.invokeFunction("sync-player-data", body)
        if (res is BackendResult.Error && res.isNetworkError) {
            enqueueOperation("sync-player-data", body)
        }
        return res
    }

    suspend fun purchaseStoreOffer(offerId: String): BackendResult<JSONObject> {
        val idemp = UUID.randomUUID().toString()
        val body = JSONObject().put("offer_id", offerId).put("quantity", 1).put("idempotency_key", idemp)
        return client.invokeFunction("purchase-store-item", body, idempotencyKey = idemp)
    }

    suspend fun performRoyaleSpin(royaleId: String, spinCount: Int): BackendResult<JSONObject> {
        val idemp = UUID.randomUUID().toString()
        val body = JSONObject()
            .put("royale_id", royaleId)
            .put("spin_count", spinCount)
            .put("idempotency_key", idemp)
        return client.invokeFunction("perform-royale-spin", body, idempotencyKey = idemp)
    }

    suspend fun claimPassTier(seasonId: String, tierNumber: Int, track: String): BackendResult<JSONObject> {
        val idemp = "pass:$seasonId:$tierNumber:$track"
        val body = JSONObject()
            .put("action", "CLAIM_TIER")
            .put("season_id", seasonId)
            .put("tier_number", tierNumber)
            .put("track", track)
            .put("idempotency_key", idemp)
        return client.invokeFunction("claim-pass-reward", body, idempotencyKey = idemp)
    }

    suspend fun unlockPremiumPass(seasonId: String): BackendResult<JSONObject> {
        val idemp = "pass_unlock:$seasonId:${UUID.randomUUID()}"
        val body = JSONObject()
            .put("action", "UNLOCK_PREMIUM")
            .put("season_id", seasonId)
            .put("idempotency_key", idemp)
        return client.invokeFunction("claim-pass-reward", body, idempotencyKey = idemp)
    }

    suspend fun claimAchievement(achievementId: String): BackendResult<JSONObject> {
        val idemp = "ach:$achievementId"
        val body = JSONObject()
            .put("reward_source", "ACHIEVEMENT")
            .put("target_id", achievementId)
            .put("idempotency_key", idemp)
        return client.invokeFunction("claim-reward", body, idempotencyKey = idemp)
    }

    suspend fun fetchLeaderboard(leaderboardId: String = "lb_total_xp"): BackendResult<List<LeaderboardEntryViewModel>> {
        return when (val res = client.invokeFunction(
            functionName = "get-leaderboard",
            method = "GET",
            queryParams = mapOf("leaderboard_id" to leaderboardId, "limit" to "25"),
            requireAuth = false
        )) {
            is BackendResult.Success -> BackendResult.Success(BackendJsonParsers.parseLeaderboardEntries(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun submitSupportTicket(category: String, subject: String, description: String): BackendResult<SupportTicketViewModel> {
        val body = JSONObject()
            .put("category", category)
            .put("subject", subject)
            .put("description", description)
        return when (val res = client.invokeFunction("support-tickets", body)) {
            is BackendResult.Success -> {
                val t = res.data.optJSONObject("ticket") ?: JSONObject()
                BackendResult.Success(
                    SupportTicketViewModel(
                        id = t.optString("id"),
                        category = t.optString("category", category),
                        subject = t.optString("subject", subject),
                        description = t.optString("description", description),
                        status = t.optString("status", "OPEN"),
                        createdAt = t.optString("created_at"),
                        latestReply = null
                    )
                )
            }
            is BackendResult.Error -> res
        }
    }

    // -------------------------------------------------------------------------
    // Stage 1 Batch B: Friends, Requests, Likes & Other Player Profile
    // -------------------------------------------------------------------------

    suspend fun fetchFriendsSnapshot(): BackendResult<FriendsSnapshot> {
        return when (val res = client.invokeFunction(
            functionName = "social-friends",
            method = "GET"
        )) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseFriendsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun searchSocialPlayers(query: String): BackendResult<List<SocialPlayerSummary>> {
        val body = JSONObject()
            .put("action", "SEARCH_PLAYERS")
            .put("query", query.trim())
        return when (val res = client.invokeFunction("social-friends", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseSearchPlayers(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun sendFriendRequest(targetUserId: String): BackendResult<FriendsSnapshot> {
        val body = JSONObject()
            .put("action", "SEND_REQUEST")
            .put("target_user_id", targetUserId.trim())
        return when (val res = client.invokeFunction("social-friends", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseFriendsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun respondFriendRequest(requestId: String, decision: String): BackendResult<FriendsSnapshot> {
        val body = JSONObject()
            .put("action", "RESPOND_REQUEST")
            .put("request_id", requestId.trim())
            .put("decision", decision.trim().lowercase())
        return when (val res = client.invokeFunction("social-friends", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseFriendsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun deleteFriend(targetUserId: String): BackendResult<FriendsSnapshot> {
        val body = JSONObject()
            .put("action", "DELETE_FRIEND")
            .put("target_user_id", targetUserId.trim())
        return when (val res = client.invokeFunction("social-friends", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseFriendsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun likePlayerProfile(targetUserId: String): BackendResult<Pair<Boolean, Int>> {
        val body = JSONObject()
            .put("action", "LIKE_PROFILE")
            .put("target_user_id", targetUserId.trim())
        return when (val res = client.invokeFunction("social-friends", body)) {
            is BackendResult.Success -> {
                val alreadyLiked = res.data.optBoolean("already_liked", false)
                val likesCount = res.data.optInt("likes_count", 0).coerceAtLeast(0)
                BackendResult.Success(alreadyLiked to likesCount)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun fetchOtherPlayerProfile(targetUserId: String): BackendResult<OtherPlayerProfileDetails> {
        val cleanId = targetUserId.trim()
        return when (val res = client.invokeFunction(
            functionName = "get-player-profile",
            method = "GET",
            queryParams = mapOf("target_user_id" to cleanId)
        )) {
            is BackendResult.Success -> {
                val parsed = Stage1SocialParsers.parseOtherPlayerProfile(res.data)
                if (parsed != null) {
                    BackendResult.Success(parsed)
                } else {
                    BackendResult.Error("PROFILE_NOT_FOUND", "Player profile unavailable.", 404)
                }
            }
            is BackendResult.Error -> res
        }
    }

    // -------------------------------------------------------------------------
    // Stage 1 Batch C: Teams & World Requests (Features 14-18)
    // -------------------------------------------------------------------------

    suspend fun fetchWorldRequestsAndTeamState(): BackendResult<WorldRequestsSnapshot> {
        return when (val res = client.invokeFunction(
            functionName = "team-world-requests",
            method = "GET"
        )) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseWorldRequestsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun setTeamModeRemote(teamMode: String): BackendResult<WorldRequestsSnapshot> {
        val body = JSONObject()
            .put("action", "SET_TEAM_MODE")
            .put("team_mode", teamMode.trim().uppercase())
        return when (val res = client.invokeFunction("team-world-requests", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseWorldRequestsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun createWorldRequest(): BackendResult<WorldRequestsSnapshot> {
        val body = JSONObject()
            .put("action", "CREATE_WORLD_REQUEST")
        return when (val res = client.invokeFunction("team-world-requests", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseWorldRequestsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun joinWorldRequestInstant(requestId: String): BackendResult<WorldRequestsSnapshot> {
        val body = JSONObject()
            .put("action", "JOIN_WORLD_REQUEST")
            .put("request_id", requestId.trim())
        return when (val res = client.invokeFunction("team-world-requests", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseWorldRequestsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun cancelWorldRequest(): BackendResult<WorldRequestsSnapshot> {
        val body = JSONObject()
            .put("action", "CANCEL_WORLD_REQUEST")
        return when (val res = client.invokeFunction("team-world-requests", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseWorldRequestsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun leaveTeam(): BackendResult<WorldRequestsSnapshot> {
        val body = JSONObject()
            .put("action", "LEAVE_TEAM")
        return when (val res = client.invokeFunction("team-world-requests", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage1SocialParsers.parseWorldRequestsSnapshot(res.data))
            is BackendResult.Error -> res
        }
    }

    // -------------------------------------------------------------------------
    // Stage 3: Campaign Co-op System (Features 20-22)
    // -------------------------------------------------------------------------

    suspend fun fetchCoopCampaignState(): BackendResult<CoopCampaignState> {
        return when (val res = client.invokeFunction(
            functionName = "campaign-coop",
            method = "GET"
        )) {
            is BackendResult.Success -> BackendResult.Success(CoopCampaignParsers.parseCoopState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun selectCoopCampaignLevel(levelId: String): BackendResult<CoopCampaignState> {
        val body = JSONObject()
            .put("action", "SELECT_CAMPAIGN_LEVEL")
            .put("level_id", levelId.trim())
        return when (val res = client.invokeFunction("campaign-coop", body)) {
            is BackendResult.Success -> BackendResult.Success(CoopCampaignParsers.parseCoopState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun prepareCoopCampaignMatch(
        levelId: String? = null,
        disconnectedUserIds: List<String> = emptyList(),
        autoReadyMemberIds: List<String> = emptyList()
    ): BackendResult<CoopCampaignState> {
        val body = JSONObject()
            .put("action", "PREPARE_CAMPAIGN_MATCH")
            .apply {
                if (!levelId.isNullOrBlank()) put("level_id", levelId.trim())
                if (disconnectedUserIds.isNotEmpty()) {
                    put("disconnected_user_ids", JSONArray(disconnectedUserIds))
                }
                if (autoReadyMemberIds.isNotEmpty()) {
                    put("auto_ready_member_ids", JSONArray(autoReadyMemberIds))
                }
            }
        return when (val res = client.invokeFunction("campaign-coop", body)) {
            is BackendResult.Success -> BackendResult.Success(CoopCampaignParsers.parseCoopState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun confirmCoopParticipantReady(matchId: String): BackendResult<CoopCampaignState> {
        val body = JSONObject()
            .put("action", "CONFIRM_PARTICIPANT_READY")
            .put("match_id", matchId.trim())
        return when (val res = client.invokeFunction("campaign-coop", body)) {
            is BackendResult.Success -> BackendResult.Success(CoopCampaignParsers.parseCoopState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun markCoopPrepDisconnected(
        matchId: String,
        disconnectedUserId: String? = null,
        reason: String = "PLAYER_DISCONNECTED_DURING_PREP"
    ): BackendResult<CoopCampaignState> {
        val body = JSONObject()
            .put("action", "MARK_PREP_DISCONNECTED")
            .put("match_id", matchId.trim())
            .put("reason", reason)
            .apply {
                if (!disconnectedUserId.isNullOrBlank()) {
                    put("disconnected_user_id", disconnectedUserId.trim())
                }
            }
        return when (val res = client.invokeFunction("campaign-coop", body)) {
            is BackendResult.Success -> BackendResult.Success(CoopCampaignParsers.parseCoopState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun cancelCoopMatchPreparation(matchId: String): BackendResult<CoopCampaignState> {
        val body = JSONObject()
            .put("action", "CANCEL_MATCH_PREPARATION")
            .put("match_id", matchId.trim())
        return when (val res = client.invokeFunction("campaign-coop", body)) {
            is BackendResult.Success -> BackendResult.Success(CoopCampaignParsers.parseCoopState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun startCoopCampaignMatch(matchId: String): BackendResult<CoopCampaignState> {
        val body = JSONObject()
            .put("action", "START_CAMPAIGN_MATCH")
            .put("match_id", matchId.trim())
        return when (val res = client.invokeFunction("campaign-coop", body)) {
            is BackendResult.Success -> BackendResult.Success(CoopCampaignParsers.parseCoopState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun completeCoopCampaignMatch(
        matchId: String,
        starsEarned: Int,
        heartsRemaining: Int,
        coinsCollected: Int,
        enemiesDefeated: Int,
        bossDefeated: Boolean,
        cratesBurned: Int,
        braziersLit: Int,
        runDurationSeconds: Int,
        idempotencyKey: String? = null
    ): BackendResult<Pair<CoopCompletionOutcome, CoopCampaignState>> {
        val key = idempotencyKey ?: "coop:${matchId.trim()}:${UUID.randomUUID()}"
        val body = JSONObject()
            .put("action", "COMPLETE_COOP_MATCH")
            .put("match_id", matchId.trim())
            .put("stars_earned", starsEarned.coerceIn(1, 3))
            .put("hearts_remaining", heartsRemaining.coerceAtLeast(0))
            .put("coins_collected", coinsCollected.coerceAtLeast(0))
            .put("enemies_defeated", enemiesDefeated.coerceAtLeast(0))
            .put("boss_defeated", bossDefeated)
            .put("crates_burned", cratesBurned.coerceAtLeast(0))
            .put("braziers_lit", braziersLit.coerceAtLeast(0))
            .put("run_duration_seconds", runDurationSeconds.coerceAtLeast(5))
            .put("idempotency_key", key)
        return when (val res = client.invokeFunction("campaign-coop", body, idempotencyKey = key)) {
            is BackendResult.Success -> {
                val outcome = CoopCampaignParsers.parseCompletionOutcome(res.data)
                val state = CoopCampaignParsers.parseCoopState(res.data)
                BackendResult.Success(outcome to state)
            }
            is BackendResult.Error -> res
        }
    }

    // -------------------------------------------------------------------------
    // Stage 4: Match Lifecycle, Spectator & Team Voice (Features 23-39)
    // -------------------------------------------------------------------------

    suspend fun fetchMatchLifecycleState(matchId: String): BackendResult<MatchLifecycleSnapshot> {
        val body = JSONObject()
            .put("action", "GET_MATCH_STATE")
            .put("match_id", matchId.trim())
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> {
                val parsed = Stage4BackendParsers.parseLifecycleSnapshot(res.data)
                if (parsed != null) BackendResult.Success(parsed)
                else BackendResult.Error("INVALID_LIFECYCLE", "Malformed lifecycle payload", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun leaveMatchExplicitly(
        matchId: String,
        clientTick: Long = 0L
    ): BackendResult<ExplicitLeaveResult> {
        val body = JSONObject()
            .put("action", "EXPLICIT_LEAVE")
            .put("match_id", matchId.trim())
            .put("client_tick", clientTick.coerceAtLeast(0L))
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> {
                val rr = res.data.optJSONObject("round_result")
                BackendResult.Success(
                    ExplicitLeaveResult(
                        matchId = res.data.optString("match_id", matchId),
                        userId = res.data.optString("user_id", sessionManager.current.userId),
                        idempotent = res.data.optBoolean("idempotent", false),
                        explicitLeave = res.data.optBoolean("explicit_leave", true),
                        reconnectAllowed = res.data.optBoolean("reconnect_allowed", false),
                        roundEnded = rr?.optBoolean("round_ended", false) ?: false,
                        lifecycleSnapshot = Stage4BackendParsers.parseLifecycleSnapshot(res.data)
                    )
                )
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun reportUnexpectedDisconnect(
        matchId: String,
        clientTick: Long = 0L
    ): BackendResult<MatchLifecycleSnapshot> {
        val body = JSONObject()
            .put("action", "UNEXPECTED_DISCONNECT")
            .put("match_id", matchId.trim())
            .put("client_tick", clientTick.coerceAtLeast(0L))
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> {
                val parsed = Stage4BackendParsers.parseLifecycleSnapshot(res.data)
                if (parsed != null) BackendResult.Success(parsed)
                else BackendResult.Error("INVALID_LIFECYCLE", "Malformed disconnect payload", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun attemptMatchReconnect(
        matchId: String,
        reconnectToken: String? = null,
        lastClientTick: Long = 0L
    ): BackendResult<AuthoritativeRestoredMatchState> {
        val body = JSONObject()
            .put("action", "ATTEMPT_RECONNECT")
            .put("match_id", matchId.trim())
            .put("last_client_tick", lastClientTick.coerceAtLeast(0L))
            .apply {
                if (!reconnectToken.isNullOrBlank()) {
                    put("reconnect_token", reconnectToken.trim())
                }
            }
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> {
                val parsed = Stage4BackendParsers.parseRestoredState(res.data)
                if (parsed != null) BackendResult.Success(parsed)
                else BackendResult.Error("INVALID_RESTORE", "Malformed authoritative restore payload", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun reportMatchHeartChange(
        matchId: String,
        delta: Int = -1,
        posX: Float? = null,
        posY: Float? = null,
        checkpointId: String? = null,
        clientTick: Long = 0L
    ): BackendResult<MatchHeartChangeResult> {
        val body = JSONObject()
            .put("action", "REPORT_HEART_CHANGE")
            .put("match_id", matchId.trim())
            .put("delta", delta)
            .put("client_tick", clientTick.coerceAtLeast(0L))
            .apply {
                if (posX != null) put("pos_x", posX.toDouble())
                if (posY != null) put("pos_y", posY.toDouble())
                if (!checkpointId.isNullOrBlank()) put("checkpoint_id", checkpointId.trim())
            }
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> {
                val rr = res.data.optJSONObject("round_result")
                BackendResult.Success(
                    MatchHeartChangeResult(
                        matchId = res.data.optString("match_id", matchId),
                        userId = res.data.optString("user_id", sessionManager.current.userId),
                        heartsRemaining = res.data.optInt("hearts_remaining", 0).coerceIn(0, 5),
                        maxHearts = res.data.optInt("max_hearts", 3).coerceIn(3, 5),
                        lifeState = MatchParticipantLifeState.fromRaw(res.data.optString("life_state")),
                        spectatingTargetUserId = res.data.optString("spectating_target_user_id")
                            .takeIf { it.isNotBlank() && it != "null" },
                        roundEnded = rr?.optBoolean("round_ended", false) ?: false,
                        lifecycleSnapshot = Stage4BackendParsers.parseLifecycleSnapshot(res.data)
                    )
                )
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun switchSpectatorTarget(
        matchId: String,
        targetUserId: String
    ): BackendResult<MatchLifecycleSnapshot> {
        val body = JSONObject()
            .put("action", "SWITCH_SPECTATOR_TARGET")
            .put("match_id", matchId.trim())
            .put("target_user_id", targetUserId.trim())
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> {
                val parsed = Stage4BackendParsers.parseLifecycleSnapshot(res.data)
                if (parsed != null) BackendResult.Success(parsed)
                else BackendResult.Error("INVALID_LIFECYCLE", "Malformed spectator switch payload", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun validateSpectatorAction(
        matchId: String,
        commandType: String
    ): BackendResult<Boolean> {
        val body = JSONObject()
            .put("action", "SPECTATOR_ACTION")
            .put("match_id", matchId.trim())
            .put("command_type", commandType.trim())
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> BackendResult.Success(res.data.optBoolean("allowed", false))
            is BackendResult.Error -> res
        }
    }

    suspend fun submitPlayerReport(
        reportedUserId: String,
        matchId: String? = null,
        reason: PlayerReportReason = PlayerReportReason.TOXIC_BEHAVIOR,
        details: String = ""
    ): BackendResult<PlayerReportSubmissionResult> {
        val body = JSONObject()
            .put("action", "SUBMIT_PLAYER_REPORT")
            .put("reported_user_id", reportedUserId.trim())
            .put("reason_code", reason.code)
            .put("details", details.trim().take(400))
            .apply {
                if (!matchId.isNullOrBlank()) put("match_id", matchId.trim())
            }
        return when (val res = client.invokeFunction("match-lifecycle", body)) {
            is BackendResult.Success -> BackendResult.Success(
                PlayerReportSubmissionResult(
                    reportId = res.data.optString("report_id", ""),
                    status = res.data.optString("status", "PENDING_REVIEW"),
                    message = res.data.optString("message", "Report submitted for moderation review")
                )
            )
            is BackendResult.Error -> res
        }
    }

    suspend fun ensureVoiceRoom(
        matchId: String? = null,
        teamId: String? = null,
        micEnabled: Boolean = false,
        pvpMatchId: String? = null
    ): BackendResult<VoiceRoomSnapshot> {
        val body = JSONObject()
            .put("action", "ENSURE_VOICE_ROOM")
            .put("mic_enabled", micEnabled)
            .apply {
                if (!matchId.isNullOrBlank()) put("match_id", matchId.trim())
                if (!teamId.isNullOrBlank()) put("team_id", teamId.trim())
                if (!pvpMatchId.isNullOrBlank()) put("pvp_match_id", pvpMatchId.trim())
            }
        return when (val res = client.invokeFunction("voice-signaling", body)) {
            is BackendResult.Success -> {
                val room = Stage4BackendParsers.parseVoiceRoom(res.data)
                if (room != null) BackendResult.Success(room)
                else BackendResult.Error("INVALID_VOICE_ROOM", "Malformed voice room response", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun fetchVoiceRoom(roomId: String): BackendResult<VoiceRoomSnapshot> {
        val body = JSONObject()
            .put("action", "GET_VOICE_ROOM")
            .put("room_id", roomId.trim())
        return when (val res = client.invokeFunction("voice-signaling", body)) {
            is BackendResult.Success -> {
                val room = Stage4BackendParsers.parseVoiceRoom(res.data)
                if (room != null) BackendResult.Success(room)
                else BackendResult.Error("INVALID_VOICE_ROOM", "Malformed voice room response", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun updateVoiceMicState(
        roomId: String,
        micEnabled: Boolean,
        connectionStatus: VoiceConnectionStatus,
        isSpeaking: Boolean = false,
        audioRoute: VoiceAudioRoute = VoiceAudioRoute.SPEAKER
    ): BackendResult<VoiceRoomSnapshot> {
        val body = JSONObject()
            .put("action", "SET_MIC_STATE")
            .put("room_id", roomId.trim())
            .put("mic_enabled", micEnabled)
            .put("connection_state", connectionStatus.name)
            .put("is_speaking", micEnabled && isSpeaking)
            .put("audio_route", audioRoute.name)
        return when (val res = client.invokeFunction("voice-signaling", body)) {
            is BackendResult.Success -> {
                val room = Stage4BackendParsers.parseVoiceRoom(res.data)
                if (room != null) BackendResult.Success(room)
                else BackendResult.Error("INVALID_VOICE_ROOM", "Malformed voice room response", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun setVoicePairwiseMute(
        roomId: String,
        peerUserId: String,
        muted: Boolean
    ): BackendResult<VoicePairwiseMuteResult> {
        val body = JSONObject()
            .put("action", "SET_PAIRWISE_MUTE")
            .put("room_id", roomId.trim())
            .put("peer_user_id", peerUserId.trim())
            .put("muted", muted)
        return when (val res = client.invokeFunction("voice-signaling", body)) {
            is BackendResult.Success -> BackendResult.Success(
                VoicePairwiseMuteResult(
                    roomId = res.data.optString("room_id", roomId),
                    userLowId = res.data.optString("user_low_id", ""),
                    userHighId = res.data.optString("user_high_id", ""),
                    muted = res.data.optBoolean("muted", muted),
                    bidirectional = res.data.optBoolean("bidirectional", true),
                    voiceRoom = Stage4BackendParsers.parseVoiceRoom(res.data)
                )
            )
            is BackendResult.Error -> res
        }
    }

    suspend fun sendVoiceSignal(
        roomId: String,
        targetUserId: String,
        signalType: String,
        payload: JSONObject
    ): BackendResult<Long> {
        val body = JSONObject()
            .put("action", "SEND_SIGNAL")
            .put("room_id", roomId.trim())
            .put("target_user_id", targetUserId.trim())
            .put("signal_type", signalType.trim().uppercase())
            .put("payload", payload)
        return when (val res = client.invokeFunction("voice-signaling", body)) {
            is BackendResult.Success -> BackendResult.Success(res.data.optLong("signal_id", 0L))
            is BackendResult.Error -> res
        }
    }

    suspend fun pollVoiceSignals(roomId: String): BackendResult<List<VoiceSignalMessage>> {
        val body = JSONObject()
            .put("action", "POLL_SIGNALS")
            .put("room_id", roomId.trim())
        return when (val res = client.invokeFunction("voice-signaling", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage4BackendParsers.parseVoiceSignals(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun leaveVoiceRoom(roomId: String): BackendResult<Boolean> {
        val body = JSONObject()
            .put("action", "LEAVE_VOICE_ROOM")
            .put("room_id", roomId.trim())
        return when (val res = client.invokeFunction("voice-signaling", body)) {
            is BackendResult.Success -> BackendResult.Success(res.data.optBoolean("ok", true))
            is BackendResult.Error -> res
        }
    }

    // -------------------------------------------------------------------------
    // Stage 5: PvP Matchmaking & Activity-Based Progression (Features 40-47)
    // -------------------------------------------------------------------------

    suspend fun fetchProgressionSummary(): BackendResult<Stage5ProgressionConfig> {
        val body = JSONObject().put("action", "FETCH_PROGRESSION_SUMMARY")
        return when (val res = client.invokeFunction("activity-progression", body)) {
            is BackendResult.Success -> BackendResult.Success(
                Stage5BackendParsers.parseProgressionConfig(res.data.optJSONObject("progression_config"))
            )
            is BackendResult.Error -> res
        }
    }

    suspend fun submitGameplayContribution(
        payload: ActivityContributionPayload
    ): BackendResult<ActivityXpGrantResult> {
        val body = payload.toJson().put("action", "SUBMIT_GAMEPLAY_CONTRIBUTION")
        return when (val res = client.invokeFunction("activity-progression", body)) {
            is BackendResult.Success -> {
                val parsed = Stage5BackendParsers.parseActivityXpGrantResult(res.data)
                if (parsed != null) BackendResult.Success(parsed)
                else BackendResult.Error("INVALID_ACTIVITY_XP", "Malformed activity XP payload", 502)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun fetchPvpState(): BackendResult<PvpMatchmakingStateSnapshot> {
        val body = JSONObject().put("action", "FETCH_PVP_STATE")
        return when (val res = client.invokeFunction("pvp-matchmaking", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage5BackendParsers.parsePvpMatchmakingState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun enterPvpQueue(
        teamMode: TeamMode,
        measuredLatencyMs: Long?
    ): BackendResult<PvpMatchmakingStateSnapshot> {
        val body = JSONObject()
            .put("action", "ENTER_QUEUE")
            .put("team_mode", teamMode.name)
            .apply {
                if (measuredLatencyMs != null && measuredLatencyMs >= 0L) {
                    put("measured_latency_ms", measuredLatencyMs.toInt())
                }
            }
        return when (val res = client.invokeFunction("pvp-matchmaking", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage5BackendParsers.parsePvpMatchmakingState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun pollPvpMatchmaking(
        teamMode: TeamMode
    ): BackendResult<PvpMatchmakingStateSnapshot> {
        val body = JSONObject()
            .put("action", "POLL_QUEUE_AND_MATCH")
            .put("team_mode", teamMode.name)
        return when (val res = client.invokeFunction("pvp-matchmaking", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage5BackendParsers.parsePvpMatchmakingState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun cancelPvpQueue(): BackendResult<PvpMatchmakingStateSnapshot> {
        val body = JSONObject().put("action", "CANCEL_QUEUE")
        return when (val res = client.invokeFunction("pvp-matchmaking", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage5BackendParsers.parsePvpMatchmakingState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun respondPvpMatchConfirmation(
        matchId: String,
        accept: Boolean
    ): BackendResult<PvpMatchmakingStateSnapshot> {
        val body = JSONObject()
            .put("action", if (accept) "CONFIRM_MATCH" else "DECLINE_MATCH")
            .put("match_id", matchId.trim())
            .put("accept", accept)
        return when (val res = client.invokeFunction("pvp-matchmaking", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage5BackendParsers.parsePvpMatchmakingState(res.data))
            is BackendResult.Error -> res
        }
    }

    suspend fun attemptPvpLateJoin(matchId: String): BackendResult<Boolean> {
        val body = JSONObject()
            .put("action", "ATTEMPT_LATE_JOIN")
            .put("match_id", matchId.trim())
        return when (val res = client.invokeFunction("pvp-matchmaking", body)) {
            is BackendResult.Success -> BackendResult.Success(false)
            is BackendResult.Error -> res
        }
    }

    suspend fun fetchPvpMatchHistory(): BackendResult<List<PvpMatchHistoryEntry>> {
        val body = JSONObject().put("action", "FETCH_MATCH_HISTORY")
        return when (val res = client.invokeFunction("pvp-matchmaking", body)) {
            is BackendResult.Success -> BackendResult.Success(Stage5BackendParsers.parsePvpHistory(res.data))
            is BackendResult.Error -> res
        }
    }

    fun hydrateFromBootstrapJson(
        root: JSONObject,
        currentBundle: PersistedPlayerBundle
    ): BootstrapHydrationResult {
        val profileObj = root.optJSONObject("profile")
            ?: error("Missing profile payload from server bootstrap.")
        val walletObj = root.optJSONObject("wallet")
            ?: error("Missing wallet payload from server bootstrap.")
        val xpObj = root.optJSONObject("xp")
            ?: error("Missing XP payload from server bootstrap.")
        val progressObj = root.optJSONObject("progress")
        val levelProgArr = root.optJSONArray("level_progress")
        val inventoryArr = root.optJSONArray("inventory")
        val equipObj = root.optJSONObject("equipment")
        val catalogsObj = root.optJSONObject("catalogs")
        val authMeta = BackendJsonParsers.parseAuthMeta(root)

        val accountTypeStr = profileObj.optString("account_type", "guest").uppercase()
        val authProvider = when (accountTypeStr) {
            "GOOGLE" -> AuthProvider.GOOGLE
            "HEAVEN" -> AuthProvider.EMAIL
            else -> AuthProvider.GUEST
        }

        val resolvedUsername = profileObj.optString("username")
            .takeIf { it.isNotBlank() && it != "null" }
            ?: error("Missing username in server profile.")
        val resolvedUid = profileObj.optString("player_uid")
            .takeIf { it.isNotBlank() && it != "null" }
            ?: error("Missing player UID in server profile.")
        val resolvedAge = if (profileObj.isNull("age")) 0 else profileObj.optInt("age", 0)
        val usernameClaimed = profileObj.optBoolean(
            "username_claimed",
            authProvider == AuthProvider.GUEST ||
                (!resolvedUsername.startsWith("DragonHero") &&
                    !resolvedUsername.matches(Regex("^Dragon[0-9A-Fa-f]{6}$")))
        )

        val totalXp = xpObj.optLong("total_xp", 0L)
        val xpBreakdown = PlayerXpCalculator.computeBreakdown(totalXp)

        val unlockedSet = currentBundle.unlockedLevelIds.toMutableSet()
        val starsMap = currentBundle.bestStarsByLevel.toMutableMap()
        if (levelProgArr != null) {
            for (i in 0 until levelProgArr.length()) {
                val lp = levelProgArr.optJSONObject(i) ?: continue
                val lvlId = lp.optString("level_id")
                if (lvlId.isNotBlank() && lp.optBoolean("unlocked", false)) {
                    unlockedSet += lvlId
                }
                val stars = lp.optInt("best_stars", 0).coerceIn(0, 3)
                if (stars > 0) {
                    starsMap[lvlId] = maxOf(starsMap[lvlId] ?: 0, stars)
                }
            }
        }
        unlockedSet += LevelRegistry.defaultLevel.config.id

        val serverOwnedIds = currentBundle.progression.ownedItemIds.toMutableSet()
        var equippedCosmetic = currentBundle.progression.equippedCosmeticId
        if (inventoryArr != null) {
            for (i in 0 until inventoryArr.length()) {
                val inv = inventoryArr.optJSONObject(i) ?: continue
                val itemId = inv.optString("item_id")
                if (itemId.isNotBlank() && inv.optInt("quantity", 0) > 0) {
                    val resolvedAsset = ApkAssetRegistry.resolveCosmeticOrSkin(itemId)
                    serverOwnedIds += itemId
                    if (resolvedAsset.cosmeticAppearanceId != null) {
                        serverOwnedIds += resolvedAsset.cosmeticAppearanceId
                    }
                    if (inv.optBoolean("is_equipped", false)) {
                        equippedCosmetic = resolvedAsset.cosmeticAppearanceId ?: itemId
                    }
                }
            }
        }

        val equippedCharId = equipObj?.optString("equipped_character_id")
            ?.takeIf { it.isNotBlank() && ApkAssetRegistry.resolveCharacter(it).isAvailableInApk }
            ?: DragonRegistry.RED_DRAGON.id

        val itemPairs = buildList {
            val itemsArr = catalogsObj?.optJSONArray("items")
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val it = itemsArr.optJSONObject(i) ?: continue
                    add(it.optString("id") to it.optString("apk_asset_key"))
                }
            }
        }
        val levelIds = buildList {
            val lvlsArr = catalogsObj?.optJSONArray("levels")
            if (lvlsArr != null) {
                for (i in 0 until lvlsArr.length()) {
                    val l = lvlsArr.optJSONObject(i) ?: continue
                    if (l.optBoolean("is_released", true)) {
                        add(l.optString("id"))
                    }
                }
            }
        }
        val missingAssets = ApkAssetRegistry.auditCatalogBindings(itemPairs, levelIds)

        val updatedBundle = currentBundle.copy(
            progression = currentBundle.progression.copy(
                wallet = PlayerWallet(
                    coins = walletObj?.optInt("coins", currentBundle.progression.wallet.coins)
                        ?: currentBundle.progression.wallet.coins,
                    gems = walletObj?.optInt("gems", currentBundle.progression.wallet.gems)
                        ?: currentBundle.progression.wallet.gems
                ),
                equippedCharacterId = equippedCharId,
                characters = mapOf(
                    DragonRegistry.RED_DRAGON.id to CharacterProgressionEntry(
                        characterId = DragonRegistry.RED_DRAGON.id,
                        level = currentBundle.progression.characterLevel(DragonRegistry.RED_DRAGON.id),
                        owned = true
                    )
                ),
                ownedItemIds = serverOwnedIds + setOf(
                    PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID,
                    PlayerCatalog.COSMETIC_CLASSIC_SCALES
                ),
                equippedCosmeticId = equippedCosmetic,
                dailyLoginStreak = progressObj?.optInt("daily_login_streak", currentBundle.progression.dailyLoginStreak)
                    ?: currentBundle.progression.dailyLoginStreak
            ),
            profileStats = PlayerProfileStats(
                playerId = resolvedUid,
                accountLevel = xpBreakdown.accountLevel,
                currentXp = xpBreakdown.currentLevelXp,
                nextLevelXp = xpBreakdown.xpToNextLevel.coerceAtLeast(1),
                totalPlayTimeSeconds = (progressObj?.optDouble("total_play_time_seconds", 0.0)?.toFloat()
                    ?: currentBundle.profileStats.totalPlayTimeSeconds),
                totalCoinsCollected = maxOf(
                    currentBundle.profileStats.totalCoinsCollected,
                    progressObj?.optInt("total_coins_collected", 0) ?: 0
                ),
                totalEnemiesDefeated = maxOf(
                    currentBundle.profileStats.totalEnemiesDefeated,
                    progressObj?.optInt("total_enemies_defeated", 0) ?: 0
                ),
                totalCratesBurned = maxOf(
                    currentBundle.profileStats.totalCratesBurned,
                    progressObj?.optInt("total_crates_burned", 0) ?: 0
                ),
                totalBraziersLit = maxOf(
                    currentBundle.profileStats.totalBraziersLit,
                    progressObj?.optInt("total_braziers_lit", 0) ?: 0
                ),
                totalLevelClears = maxOf(
                    currentBundle.profileStats.totalLevelClears,
                    progressObj?.optInt("total_clears", 0) ?: 0
                )
            ),
            bestStarsByLevel = starsMap,
            unlockedLevelIds = unlockedSet,
            account = LocalPlayerAccount(
                playerId = resolvedUid,
                username = resolvedUsername,
                age = if (resolvedAge in GuestAccountValidator.MIN_AGE..GuestAccountValidator.MAX_AGE) resolvedAge else 0,
                accountCreated = true,
                authProvider = authProvider,
                createdAtEpochMillis = currentBundle.account.createdAtEpochMillis
                    .takeIf { it > 0L } ?: System.currentTimeMillis(),
                usernameClaimed = usernameClaimed,
                maskedEmail = authMeta.maskedEmail.ifBlank { sessionManager.current.resolveMaskedEmail() },
                createdAtIso = authMeta.createdAtIso.ifBlank { sessionManager.current.createdAtIso },
                lastLoginAtIso = authMeta.lastSignInAtIso.ifBlank { sessionManager.current.lastLoginAtIso }
            )
        )

        val storeOffers = BackendJsonParsers.parseStoreOffers(catalogsObj?.optJSONArray("store_offers"))
            .ifEmpty { RemoteServerCatalogSnapshot.defaultStoreOffers() }
        val royaleConfig = BackendJsonParsers.parseRoyaleConfig(catalogsObj?.optJSONArray("royale_configs"))
            ?: RemoteServerCatalogSnapshot.defaultRoyaleConfig()
        val royalePool = BackendJsonParsers.parseRoyalePool(catalogsObj?.optJSONArray("royale_pools"))
            .ifEmpty { RemoteServerCatalogSnapshot.defaultRoyalePool() }
        val dragonPass = BackendJsonParsers.parseDragonPass(root.optJSONObject("dragon_pass"))
            ?: RemoteServerCatalogSnapshot.defaultDragonPass()
        val achievements = BackendJsonParsers.parseAchievements(root.optJSONObject("achievements"))
        val xpRules = PlayerXpCalculator.parseRules(catalogsObj?.optJSONArray("xp_rules"))

        val flagsMap = buildMap {
            val flagsArr = root.optJSONArray("feature_flags")
            if (flagsArr != null) {
                for (i in 0 until flagsArr.length()) {
                    val f = flagsArr.optJSONObject(i) ?: continue
                    put(f.optString("key"), f.optBoolean("enabled", true))
                }
            }
        }

        val remoteCatalog = RemoteServerCatalogSnapshot(
            xpRules = xpRules,
            storeOffers = storeOffers,
            royaleConfig = royaleConfig,
            royalePool = royalePool,
            dragonPass = dragonPass,
            achievements = achievements,
            featureFlags = flagsMap,
            missingAssetReports = missingAssets,
            lastSyncedLabel = "Synced"
        )

        return BootstrapHydrationResult(
            bundle = updatedBundle,
            remoteCatalog = remoteCatalog,
            missingAssets = missingAssets,
            authMeta = authMeta
        )
    }

    private suspend fun cacheJson(key: String, json: JSONObject) {
        val localDao = dao ?: return
        withContext(Dispatchers.IO) {
            localDao.upsertCacheEntry(
                BackendCacheEntity(
                    cacheKey = key,
                    jsonPayload = json.toString(),
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun loadQueueUnlocked(): List<PendingSyncOpEntity> {
        val localDao = dao
        return if (localDao != null) withContext(Dispatchers.IO) { localDao.getPendingSyncOps() }
        else memoryQueue.toList()
    }

    private suspend fun upsertOpUnlocked(op: PendingSyncOpEntity) {
        val localDao = dao
        if (localDao != null) {
            withContext(Dispatchers.IO) { localDao.upsertSyncOp(op) }
        } else {
            val idx = memoryQueue.indexOfFirst { it.id == op.id }
            if (idx >= 0) memoryQueue[idx] = op else memoryQueue += op
        }
    }

    private suspend fun removeOpUnlocked(id: String) {
        val localDao = dao
        if (localDao != null) {
            withContext(Dispatchers.IO) { localDao.deleteSyncOp(id) }
        } else {
            memoryQueue.removeAll { it.id == id }
        }
    }

    private suspend fun pendingCountUnlocked(): Int {
        val localDao = dao
        return if (localDao != null) withContext(Dispatchers.IO) { localDao.getPendingSyncOps().size }
        else memoryQueue.size
    }

    companion object {
        private const val CACHE_KEY_BOOTSTRAP = "player_bootstrap_v1"
    }
}
