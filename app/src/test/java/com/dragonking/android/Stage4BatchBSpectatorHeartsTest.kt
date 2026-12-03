package com.dragonking.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.dragonking.android.backend.ActiveMatchRecoveryStore
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendResult
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.CoopMatchAssignment
import com.dragonking.android.backend.MatchLifecycleSnapshot
import com.dragonking.android.backend.MatchParticipantConnectionState
import com.dragonking.android.backend.MatchParticipantLifeState
import com.dragonking.android.backend.MatchParticipantLifecycle
import com.dragonking.android.backend.MatchRoundResult
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.network.MultiplayerEndpointConfig
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.RoundEndedOverlay
import com.dragonking.android.ui.SpectatorHudAndDetailsLayer
import com.dragonking.android.ui.SpectatorReportDialog
import com.dragonking.android.ui.theme.DragonKingTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h400dp-land")
class Stage4BatchBSpectatorHeartsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testCfg = SupabaseRuntimeConfig(
        url = "https://mockproj.supabase.co",
        anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
        googleWebClientId = "test-client-id"
    )

    companion object {
        private const val UID_A = "20000000-0000-4000-8000-000000000001"
        private const val UID_B = "20000000-0000-4000-8000-000000000002"
        private const val UID_C = "20000000-0000-4000-8000-000000000003"
        private const val MATCH_ID = "55555555-0000-4000-8000-000000000001"
    }

    @After
    fun tearDown() {
        SupabaseConfig.setOverrideForTests(null)
        MultiplayerEndpointConfig.setOverrideForTests(null)
    }

    private class FakeConnectivity(initial: Boolean = true) : ConnectivityChecker {
        val state = MutableStateFlow(initial)
        override val isConnected: StateFlow<Boolean> = state
        override fun isNetworkAvailableNow(): Boolean = state.value
    }

    private data class SimParticipant(
        val userId: String,
        val playerUid: String,
        val username: String,
        val role: String,
        val playerNumber: Int,
        var connectionStatus: String = "CONNECTED",
        var heartsRemaining: Int = 3,
        var maxHearts: Int = 3,
        var lifeState: String = "ALIVE",
        var explicitLeave: Boolean = false,
        var posX: Float = 240f,
        var posY: Float = 140f,
        var spectatingTargetUserId: String? = null
    ) {
        val isAlive: Boolean
            get() = lifeState == "ALIVE" && heartsRemaining > 0 && !explicitLeave && connectionStatus != "LEFT"
    }

    private class FakeBatchBServer {
        var serverTick = 400L
        var roundEnded = false
        var roundEndCallCount = 0
        var switchTargetCalls = 0
        var spectatorActionCalls = 0
        var likeCalls = 0
        var reportCalls = 0
        var forceReportError = false
        val likedTargets = mutableSetOf<String>()
        val reportedTargets = mutableSetOf<String>()

        val players = mutableListOf(
            SimParticipant(UID_A, "DK-A1", "DragonOne", "LEADER", 1, heartsRemaining = 3, maxHearts = 3, posX = 120f, posY = 140f),
            SimParticipant(UID_B, "DK-B2", "MateBeta", "MEMBER", 2, heartsRemaining = 3, maxHearts = 3, posX = 420f, posY = 140f),
            SimParticipant(UID_C, "DK-C3", "MateGamma", "MEMBER", 3, heartsRemaining = 4, maxHearts = 4, posX = 760f, posY = 140f)
        )

        fun handleFunction(fnName: String, body: JSONObject, callerId: String): Pair<Int, JSONObject> {
            val action = body.optString("action")
            return when (fnName) {
                "social-friends" -> {
                    when (action) {
                        "LIKE_PROFILE" -> {
                            likeCalls++
                            val targetId = body.optString("target_user_id")
                            val already = !likedTargets.add(targetId)
                            200 to JSONObject()
                                .put("already_liked", already)
                                .put("likes_count", 1)
                        }
                        else -> 400 to errorObj("UNKNOWN_SOCIAL_ACTION", action)
                    }
                }
                "match-lifecycle" -> {
                    when (action) {
                        "FETCH_LIFECYCLE_STATE" -> 200 to JSONObject().put("lifecycle_state", buildLifecycleJson())
                        "REPORT_HEART_CHANGE" -> {
                            val delta = body.optInt("delta", -1)
                            if (delta > 0) {
                                return 403 to errorObj(
                                    "HEART_AUTO_RESTORE_FORBIDDEN",
                                    "Match hearts cannot be auto-restored mid-round."
                                )
                            }
                            if (roundEnded) {
                                return 409 to errorObj(
                                    "MATCH_ALREADY_ENDED",
                                    "Round already ended."
                                )
                            }
                            val p = players.firstOrNull { it.userId == callerId }
                                ?: return 404 to errorObj("PARTICIPANT_NOT_FOUND", "Unknown participant")
                            serverTick++
                            p.heartsRemaining = (p.heartsRemaining + delta).coerceAtLeast(0)
                            if (p.heartsRemaining == 0) {
                                val nextSurvivor = players.firstOrNull { it.userId != callerId && it.isAlive }
                                if (nextSurvivor != null) {
                                    p.lifeState = "SPECTATOR"
                                    p.spectatingTargetUserId = nextSurvivor.userId
                                } else {
                                    p.lifeState = "ELIMINATED"
                                    p.spectatingTargetUserId = null
                                    roundEnded = true
                                    roundEndCallCount++
                                }
                            }
                            200 to JSONObject()
                                .put("match_id", MATCH_ID)
                                .put("user_id", p.userId)
                                .put("hearts_remaining", p.heartsRemaining)
                                .put("max_hearts", p.maxHearts)
                                .put("life_state", p.lifeState)
                                .put("spectating_target_user_id", p.spectatingTargetUserId ?: JSONObject.NULL)
                                .put("round_result", JSONObject().put("round_ended", roundEnded))
                                .put("lifecycle_state", buildLifecycleJson())
                        }
                        "SWITCH_SPECTATOR_TARGET" -> {
                            switchTargetCalls++
                            val targetId = body.optString("target_user_id")
                            val p = players.firstOrNull { it.userId == callerId }
                            val target = players.firstOrNull { it.userId == targetId && it.isAlive }
                                ?: return 400 to errorObj("INVALID_SPECTATOR_TARGET", "Target is not an active survivor")
                            if (p != null) {
                                p.spectatingTargetUserId = target.userId
                            }
                            200 to JSONObject().put("lifecycle_state", buildLifecycleJson())
                        }
                        "SPECTATOR_ACTION" -> {
                            spectatorActionCalls++
                            val p = players.firstOrNull { it.userId == callerId }
                            if (p != null && (p.lifeState != "ALIVE" || p.heartsRemaining <= 0)) {
                                403 to errorObj("SPECTATOR_ACTION_FORBIDDEN", "Spectators cannot perform gameplay actions.")
                            } else {
                                200 to JSONObject().put("allowed", true)
                            }
                        }
                        "SUBMIT_PLAYER_REPORT" -> {
                            if (forceReportError) {
                                return 500 to errorObj("REPORT_BACKEND_ERROR", "Moderation service temporarily unreachable.")
                            }
                            reportCalls++
                            val targetId = body.optString("reported_user_id")
                            if (!reportedTargets.add(targetId)) {
                                return 409 to errorObj("ALREADY_REPORTED_IN_MATCH", "Already reported in this match.")
                            }
                            200 to JSONObject()
                                .put("report_id", "rep-$reportCalls")
                                .put("status", "PENDING_REVIEW")
                                .put("message", "Report submitted for moderation review.")
                        }
                        else -> 400 to errorObj("UNKNOWN_LIFECYCLE_ACTION", action)
                    }
                }
                else -> 404 to errorObj("UNKNOWN_FN", fnName)
            }
        }

        private fun errorObj(code: String, message: String): JSONObject =
            JSONObject().put("error", JSONObject().put("code", code).put("message", message))

        fun buildLifecycleJson(): JSONObject {
            val arr = JSONArray()
            for (p in players) {
                arr.put(
                    JSONObject()
                        .put("user_id", p.userId)
                        .put("player_uid", p.playerUid)
                        .put("username", p.username)
                        .put("role", p.role)
                        .put("player_number", p.playerNumber)
                        .put("connection_status", p.connectionStatus)
                        .put("hearts_remaining", p.heartsRemaining)
                        .put("max_hearts", p.maxHearts)
                        .put("life_state", p.lifeState)
                        .put("explicit_leave", p.explicitLeave)
                        .put("reconnect_allowed", !p.explicitLeave)
                        .put("pos_x", p.posX.toDouble())
                        .put("pos_y", p.posY.toDouble())
                        .put("spectating_target_user_id", p.spectatingTargetUserId ?: JSONObject.NULL)
                )
            }
            val rr = if (roundEnded) {
                JSONObject()
                    .put("outcome", "DEFEAT_ALL_ELIMINATED")
                    .put("ended_at", "2026-12-03T00:10:00Z")
                    .put("active_survivors_count", players.count { it.isAlive })
                    .put("eliminated_count", players.count { !it.isAlive })
                    .put("end_server_tick", serverTick)
            } else null

            return JSONObject()
                .put("match_id", MATCH_ID)
                .put("team_id", "team-squad-1")
                .put("leader_id", UID_A)
                .put("team_mode", "SQUAD")
                .put("level_id", "level-1")
                .put("level_number", 1)
                .put("status", if (roundEnded) "COMPLETED" else "ACTIVE")
                .put("round_status", if (roundEnded) "ROUND_ENDED" else "ACTIVE")
                .put("server_tick", serverTick)
                .put("participants", arr)
                .apply {
                    if (rr != null) put("round_result", rr)
                }
        }
    }

    private suspend fun createCoordinator(
        server: FakeBatchBServer,
        dispatcher: TestDispatcher,
        userId: String = UID_A
    ): BackendSyncCoordinator {
        SupabaseConfig.setOverrideForTests(testCfg)
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            val bodyStr = Buffer().also { req.body?.writeTo(it) }.readUtf8()
            val json = runCatching { JSONObject(bodyStr.ifBlank { "{}" }) }.getOrDefault(JSONObject())
            val fn = path.substringAfter("/functions/v1/", "")
            val caller = req.header("Authorization")
                ?.removePrefix("Bearer ")
                ?.removePrefix("tok-")
                ?.ifBlank { userId }
                ?: userId
            val (code, resp) = server.handleFunction(fn, json, caller)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code < 400) "OK" else "ERR")
                .body(resp.toString().toResponseBody("application/json".toMediaType()))
                .build()
        }
        val http = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val sessionMgr = SessionManager(null)
        sessionMgr.save(
            AuthSessionState(
                accessToken = "tok-$userId",
                refreshToken = "ref-$userId",
                userId = userId,
                accountType = "HEAVEN_EMAIL",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L,
                emailVerified = true
            )
        )
        val client = SupabaseClient(sessionManager = sessionMgr, httpClient = http, ioDispatcher = dispatcher)
        return BackendSyncCoordinator(context = null, client = client, sessionManager = sessionMgr)
    }

    private suspend fun createViewModel(
        dispatcher: TestDispatcher,
        server: FakeBatchBServer = FakeBatchBServer(),
        userId: String = UID_A
    ): Pair<GameViewModel, FakeBatchBServer> {
        val coord = createCoordinator(server, dispatcher, userId)
        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(null),
            settingsRepository = SettingsRepository(null),
            startWithStartupFlow = false,
            useLevelLoadingScreen = false,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coord,
            connectivityCheckerOverride = FakeConnectivity(true),
            strictOnlineMode = true,
            activeMatchRecoveryStoreOverride = ActiveMatchRecoveryStore(null)
        )
        return vm to server
    }

    private fun enterSquadMatch(vm: GameViewModel, server: FakeBatchBServer) {
        vm.enterMultiplayerMatchSession(
            CoopMatchAssignment(
                matchId = MATCH_ID,
                teamId = "team-squad-1",
                leaderId = UID_A,
                teamMode = "SQUAD",
                levelId = "level-1",
                status = "ACTIVE"
            )
        )
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
    }

    private fun lifecycleFromServer(server: FakeBatchBServer): MatchLifecycleSnapshot {
        return MatchLifecycleSnapshot(
            matchId = MATCH_ID,
            teamId = "team-squad-1",
            leaderId = UID_A,
            teamMode = "SQUAD",
            levelId = "level-1",
            levelNumber = 1,
            status = if (server.roundEnded) "COMPLETED" else "ACTIVE",
            roundStatus = if (server.roundEnded) "ROUND_ENDED" else "ACTIVE",
            serverTick = server.serverTick,
            roundResult = if (server.roundEnded) {
                MatchRoundResult(
                    outcome = "DEFEAT_ALL_ELIMINATED",
                    activeSurvivorsCount = server.players.count { it.isAlive },
                    eliminatedCount = server.players.count { !it.isAlive },
                    endServerTick = server.serverTick
                )
            } else null,
            participants = server.players.map {
                MatchParticipantLifecycle(
                    userId = it.userId,
                    playerUid = it.playerUid,
                    username = it.username,
                    role = it.role,
                    playerNumber = it.playerNumber,
                    connectionStatus = MatchParticipantConnectionState.fromRaw(it.connectionStatus),
                    heartsRemaining = it.heartsRemaining,
                    maxHearts = it.maxHearts,
                    lifeState = MatchParticipantLifeState.fromRaw(it.lifeState),
                    explicitLeave = it.explicitLeave,
                    posX = it.posX,
                    posY = it.posY,
                    spectatingTargetUserId = it.spectatingTargetUserId
                )
            }
        )
    }

    @Test
    fun feature28_individualHearts_default3_upgraded4or5_maxCapped5_andAutoRestoreRejected() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (vm, _) = createViewModel(dispatcher)
        val server = FakeBatchBServer()
        val coord = createCoordinator(server, dispatcher, UID_A)

        // Default character level -> 3 hearts
        vm.enterMultiplayerMatchSession(
            CoopMatchAssignment(matchId = MATCH_ID, teamId = "team-squad-1", leaderId = UID_A, teamMode = "SQUAD", levelId = "level-1")
        )
        assertEquals(3, vm.engine.maxHp)
        assertEquals(3, vm.engine.hp)

        // Simulated upgraded level 4 -> 4 hearts, level 5 -> 5 hearts, level 9 -> capped at 5
        vm.engine.syncAuthoritativeHearts(heartsRemaining = 4, validatedMaxHearts = 4, lifeState = "ALIVE")
        assertEquals(4, vm.engine.maxHp)
        assertEquals(4, vm.engine.hp)

        vm.engine.syncAuthoritativeHearts(heartsRemaining = 7, validatedMaxHearts = 8, lifeState = "ALIVE")
        assertEquals(5, vm.engine.maxHp)
        assertEquals(5, vm.engine.hp)

        // Server rejects mid-round positive auto-restore delta
        val restoreAttempt = coord.reportMatchHeartChange(MATCH_ID, delta = +1)
        assertTrue(restoreAttempt is BackendResult.Error)
        assertEquals("HEART_AUTO_RESTORE_FORBIDDEN", (restoreAttempt as BackendResult.Error).code)
    }

    @Test
    fun feature29_eliminationAtZeroHearts_entersSpectatorAndDisablesRespawnOrGameplay() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (vm, server) = createViewModel(dispatcher)
        enterSquadMatch(vm, server)

        // Drain player A to 1 heart, then deal final lethal hit via live enemy combat in engine loop
        vm.engine.syncAuthoritativeHearts(1, 3, "ALIVE")
        server.players.first { it.userId == UID_A }.heartsRemaining = 1

        vm.engine.enemies.add(
            BasicEnemy(
                id = 998,
                x = vm.engine.dragonX,
                y = vm.engine.dragonY,
                startX = vm.engine.dragonX,
                patrolMinX = vm.engine.dragonX - 10f,
                patrolMaxX = vm.engine.dragonX + 10f
            )
        )
        repeat(75) {
            vm.tick(1f / 60f)
        }
        advanceUntilIdle()

        assertTrue("Zero-heart player must enter spectator mode while teammates live", vm.isSpectating.value)
        assertTrue(vm.engine.isSpectatingMode)
        assertTrue(vm.engine.isDead)
        assertEquals(0, vm.engine.hp)
        assertNull("Round must stay active while MateBeta & MateGamma are alive", vm.roundResult.value)
        assertEquals(UID_B, vm.spectatingTargetUserId.value)

        // Respawn & restart attempts must be blocked in multiplayer
        vm.retryFromDefeat()
        vm.resetLevel()
        assertTrue(vm.isSpectating.value)
        assertTrue(vm.engine.isDead)
        assertEquals(0, vm.engine.hp)

        // Gameplay inputs during spectator mode are ignored
        val beforeX = vm.engine.dragonX
        vm.inputController.setTouchRight(true)
        vm.inputController.setTouchJump(true)
        vm.inputController.setTouchFire(true)
        repeat(20) { vm.tick(1f / 60f) }
        assertEquals("Eliminated spectator must not move dragon", beforeX, vm.engine.dragonX, 0.001f)
        assertFalse(vm.attemptSpectatorGameplayCommand("FIRE"))
        advanceUntilIdle()
        assertEquals(1, server.spectatorActionCalls)
    }

    @Test
    fun feature30_roundContinuesWhileTeammateAlive_endsIdempotentlyOnlyWhenLastDies() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (vm, server) = createViewModel(dispatcher)
        enterSquadMatch(vm, server)

        // Eliminate Player A while B & C alive -> match continues
        server.players[0].apply {
            heartsRemaining = 0
            lifeState = "SPECTATOR"
            spectatingTargetUserId = UID_B
        }
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
        assertTrue(vm.isSpectating.value)
        assertNull(vm.roundResult.value)

        // Eliminate Player B -> Player C still alive -> auto-switches spectator & round continues
        server.players[1].apply {
            heartsRemaining = 0
            lifeState = "SPECTATOR"
        }
        server.serverTick++
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
        assertTrue(vm.isSpectating.value)
        assertEquals(UID_C, vm.spectatingTargetUserId.value)
        assertNull(vm.roundResult.value)

        // Eliminate last survivor Player C -> Round ends cleanly and idempotently
        server.players[2].apply {
            heartsRemaining = 0
            lifeState = "ELIMINATED"
        }
        server.roundEnded = true
        server.serverTick++
        val endedSnap = lifecycleFromServer(server)
        vm.applyLifecycleSnapshot(endedSnap)
        val firstResult = vm.roundResult.value
        assertNotNull(firstResult)
        assertFalse(vm.isSpectating.value)
        assertEquals(0, firstResult!!.activeSurvivorsCount)
        assertEquals(3, firstResult.eliminatedCount)

        // Duplicate late end snapshot does not duplicate or overwrite ended round result
        vm.applyLifecycleSnapshot(endedSnap.copy(serverTick = endedSnap.serverTick + 5))
        assertEquals(firstResult, vm.roundResult.value)
    }

    @Test
    fun feature31_32_spectatorPovSwitching_autoSwitchOnDisconnect_andCameraClampedToWorldBounds() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (vm, server) = createViewModel(dispatcher)
        enterSquadMatch(vm, server)

        // Eliminate Player A -> watches B (playerNumber 2)
        server.players[0].apply {
            heartsRemaining = 0
            lifeState = "SPECTATOR"
            spectatingTargetUserId = UID_B
        }
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
        assertEquals(UID_B, vm.spectatingTargetUserId.value)

        // Manual NEXT & PREV cycling between B and C
        vm.switchSpectatorTarget(1)
        assertEquals(UID_C, vm.spectatingTargetUserId.value)
        vm.switchSpectatorTarget(-1)
        assertEquals(UID_B, vm.spectatingTargetUserId.value)
        advanceUntilIdle()
        assertTrue(server.switchTargetCalls >= 2)

        // Watched target B disconnects -> tick auto-switches to connected alive C
        server.players[1].connectionStatus = "DISCONNECTED"
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
        vm.tick(1f / 60f)
        assertEquals(UID_C, vm.spectatingTargetUserId.value)

        // Out-of-bounds target positions keep spectator camera strictly inside world bounds
        server.players[2].posX = -5000f
        server.players[2].posY = -5000f
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
        vm.tick(1f)
        assertTrue(vm.engine.cameraX >= 0f)
        assertTrue(vm.engine.cameraY >= 0f)

        val maxCamX = (vm.engine.worldWidth - vm.renderer.virtualWidth).coerceAtLeast(0f)
        val maxCamY = (vm.engine.worldHeight - vm.renderer.virtualHeight).coerceAtLeast(0f)
        server.players[2].posX = 999999f
        server.players[2].posY = 999999f
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
        vm.tick(1f)
        assertTrue(vm.engine.cameraX <= maxCamX + 0.01f)
        assertTrue(vm.engine.cameraY <= maxCamY + 0.01f)
    }

    @Test
    fun feature33_spectatorHudAndDetailsUi_prevNext_likeDuplicateGuard_reportDialog_andRoundEndLobbyReturn() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (vm, server) = createViewModel(dispatcher)
        enterSquadMatch(vm, server)

        server.players[0].apply {
            heartsRemaining = 0
            lifeState = "SPECTATOR"
            spectatingTargetUserId = UID_B
        }
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))

        composeRule.setContent {
            val isSpectating by vm.isSpectating.collectAsState()
            val spectatingTargetUserId by vm.spectatingTargetUserId.collectAsState()
            val matchLifecycleState by vm.matchLifecycleState.collectAsState()
            val roundResult by vm.roundResult.collectAsState()
            val reportOpen by vm.spectatorReportDialogOpen.collectAsState()
            val reportBusy by vm.spectatorReportBusy.collectAsState()
            val likeBusy by vm.spectatorLikeBusy.collectAsState()
            val feedback by vm.spectatorFeedbackMessage.collectAsState()
            val likedIds by vm.likedInCurrentMatchUserIds.collectAsState()
            val reportedIds by vm.reportedInCurrentMatchUserIds.collectAsState()

            val observed = remember(matchLifecycleState, spectatingTargetUserId) {
                val s = matchLifecycleState
                if (s == null) null else (spectatingTargetUserId?.let { s.participantById(it) } ?: s.activeAliveSurvivors().firstOrNull())
            }
            val targetId = observed?.userId.orEmpty()

            DragonKingTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isSpectating && roundResult == null) {
                        SpectatorHudAndDetailsLayer(
                            observedPlayer = observed,
                            canSwitchTarget = (matchLifecycleState?.activeAliveSurvivors()?.size ?: 0) > 1,
                            likedAlready = targetId in likedIds,
                            reportedAlready = targetId in reportedIds,
                            likeBusy = likeBusy,
                            feedbackMessage = feedback,
                            onPrevTarget = { vm.switchSpectatorTarget(-1) },
                            onNextTarget = { vm.switchSpectatorTarget(1) },
                            onLikeTarget = { vm.likeSpectatedPlayer() },
                            onOpenReport = { vm.openSpectatorReportDialog() }
                        )
                    }
                    if (isSpectating && reportOpen && roundResult == null) {
                        SpectatorReportDialog(
                            targetUsername = observed?.username ?: "Teammate",
                            busy = reportBusy,
                            errorMessage = feedback,
                            onSubmit = { reason, details -> vm.submitSpectatorReport(reason, details) },
                            onCancel = { vm.dismissSpectatorReportDialog() }
                        )
                    }
                    if (roundResult != null) {
                        RoundEndedOverlay(
                            roundResult = roundResult!!,
                            onReturnLobby = { vm.returnToLobbyFromEndedRound() }
                        )
                    }
                }
            }
        }

        // Observed MateBeta shows in HUD & Bottom-Right panel
        composeRule.onNodeWithTag("spectator_hud_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("spectator_player_details_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("spectator_observed_username").assertTextContains("MateBeta")
        composeRule.onNodeWithTag("spectator_observed_userid").assertTextContains("DK-B2", substring = true)

        // Switch POV via NEXT button -> MateGamma
        composeRule.onNodeWithTag("spectator_next_button").performClick()
        dispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spectator_observed_username").assertTextContains("MateGamma")
        composeRule.onNodeWithTag("spectator_observed_userid").assertTextContains("DK-C3", substring = true)

        // LIKE once -> backend liked & button updates; second click blocked locally
        composeRule.onNodeWithTag("spectator_like_button").performClick()
        dispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        assertEquals(1, server.likeCalls)
        composeRule.onNodeWithTag("spectator_like_button").assertTextContains("LIKED")
        composeRule.onNodeWithTag("spectator_like_button").performClick()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, server.likeCalls)

        // Failure case check first: backend error surfaces honest failure message & keeps dialog open
        server.forceReportError = true
        composeRule.onNodeWithTag("spectator_report_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spectator_report_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("report_reason_griefing").performClick()
        composeRule.onNodeWithTag("report_details_input").performTextInput("Repeatedly blocking bridge")
        composeRule.onNodeWithTag("report_submit_button").performClick()
        dispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spectator_report_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("report_dialog_error_text").assertTextContains("Moderation service", substring = true)

        // Retry when backend is healthy -> succeeds, closes dialog, prevents duplicate
        server.forceReportError = false
        composeRule.onNodeWithTag("report_submit_button").performClick()
        dispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        assertEquals(1, server.reportCalls)
        assertTrue(composeRule.onAllNodesWithTag("spectator_report_dialog").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("spectator_report_button").assertTextContains("REPORTED")
        composeRule.onNodeWithTag("spectator_report_button").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("spectator_report_dialog").fetchSemanticsNodes().isEmpty())

        // Round ends -> RoundEndedOverlay renders and Return to Lobby returns to HOME
        server.players[1].heartsRemaining = 0
        server.players[1].lifeState = "ELIMINATED"
        server.players[2].heartsRemaining = 0
        server.players[2].lifeState = "ELIMINATED"
        server.roundEnded = true
        vm.applyLifecycleSnapshot(lifecycleFromServer(server))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("spectator_round_ended_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("spectator_return_lobby_button").performClick()
        composeRule.waitForIdle()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertFalse(vm.isMultiplayerMatchActive.value)
    }
}
