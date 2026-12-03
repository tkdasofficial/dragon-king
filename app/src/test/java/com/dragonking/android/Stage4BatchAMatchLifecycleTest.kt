package com.dragonking.android

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.dragonking.android.backend.ActiveMatchRecoveryStore
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.AuthoritativeRestoredMatchState
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.CoopMatchAssignment
import com.dragonking.android.backend.MatchParticipantConnectionState
import com.dragonking.android.backend.MatchParticipantLifeState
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
import com.dragonking.android.ui.LeaveMatchConfirmationDialog
import com.dragonking.android.ui.PauseMenuOverlay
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
class Stage4BatchAMatchLifecycleTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testCfg = SupabaseRuntimeConfig(
        url = "https://mockproj.supabase.co",
        anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
        googleWebClientId = "test-client-id"
    )

    companion object {
        private const val UID_A = "10000000-0000-4000-8000-000000000001"
        private const val UID_B = "10000000-0000-4000-8000-000000000002"
        private const val MATCH_ID = "44444444-0000-4000-8000-000000000001"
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

    private class FakeStage4Server {
        var explicitLeaveCalls = 0
        var disconnectReportCalls = 0
        var reconnectAttemptCalls = 0
        var matchStatus = "ACTIVE"
        var roundStatus = "ACTIVE"
        var serverTick = 125L
        var leaderExplicitLeave = false
        var leaderConnectionStatus = "CONNECTED"
        var leaderLifeState = "ALIVE"
        var leaderHearts = 2
        var leaderMaxHearts = 4
        var leaderPosX = 480f
        var leaderPosY = 120f
        var leaderCheckpointId: String? = "cp_2"
        var leaderProtectedUntil: String? = null
        var spectatingTargetUserId: String? = UID_B
        var reconnectToken = "tok-v2"

        fun handleFunction(fnName: String, body: JSONObject): Pair<Int, JSONObject> {
            if (fnName != "match-lifecycle") {
                return 404 to JSONObject().put("error", "UNKNOWN_FN").put("message", fnName)
            }
            val action = body.optString("action")
            return when (action) {
                "EXPLICIT_LEAVE" -> {
                    explicitLeaveCalls++
                    val alreadyLeft = leaderExplicitLeave
                    leaderExplicitLeave = true
                    leaderConnectionStatus = "LEFT"
                    leaderLifeState = "LEFT"
                    200 to JSONObject()
                        .put("ok", true)
                        .put("match_id", MATCH_ID)
                        .put("user_id", UID_A)
                        .put("idempotent", alreadyLeft)
                        .put("explicit_leave", true)
                        .put("reconnect_allowed", false)
                        .put("lifecycle_state", buildLifecycleJson())
                }
                "UNEXPECTED_DISCONNECT" -> {
                    disconnectReportCalls++
                    if (!leaderExplicitLeave) {
                        leaderConnectionStatus = "DISCONNECTED"
                        leaderProtectedUntil = "2026-12-03T00:05:00Z"
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("lifecycle_state", buildLifecycleJson())
                }
                "ATTEMPT_RECONNECT" -> {
                    reconnectAttemptCalls++
                    if (leaderExplicitLeave) {
                        return 403 to JSONObject().put(
                            "error",
                            JSONObject()
                                .put("code", "EXPLICIT_LEAVE_NO_RECONNECT")
                                .put("message", "You explicitly left this match and cannot auto-reconnect.")
                        )
                    }
                    if (matchStatus != "ACTIVE" || roundStatus != "ACTIVE") {
                        return 409 to JSONObject().put(
                            "error",
                            JSONObject()
                                .put("code", "MATCH_ALREADY_ENDED")
                                .put("message", "This multiplayer match has already ended.")
                        )
                    }
                    leaderConnectionStatus = "CONNECTED"
                    leaderProtectedUntil = null
                    200 to JSONObject()
                        .put("ok", true)
                        .put("stale_client_rejected", false)
                        .put("authoritative_state", JSONObject()
                            .put("match_id", MATCH_ID)
                            .put("user_id", UID_A)
                            .put("player_number", 1)
                            .put("level_id", "level-1")
                            .put("level_number", 1)
                            .put("team_mode", "DUO")
                            .put("pos_x", leaderPosX.toDouble())
                            .put("pos_y", leaderPosY.toDouble())
                            .put("checkpoint_id", leaderCheckpointId ?: JSONObject.NULL)
                            .put("hearts_remaining", leaderHearts)
                            .put("max_hearts", leaderMaxHearts)
                            .put("life_state", leaderLifeState)
                            .put("items_json", JSONArray())
                            .put("objective_progress_json", JSONObject())
                            .put("world_state_json", JSONObject())
                            .put("server_tick", serverTick)
                            .put("spectating_target_user_id", spectatingTargetUserId ?: JSONObject.NULL)
                            .put("reconnect_token", reconnectToken)
                            .put("reconnect_token_version", 2)
                        )
                        .put("lifecycle_state", buildLifecycleJson())
                }
                else -> 400 to JSONObject().put("error", "UNKNOWN_ACTION").put("message", action)
            }
        }

        private fun buildLifecycleJson(): JSONObject = JSONObject()
            .put("match_id", MATCH_ID)
            .put("team_id", "team-duo-1")
            .put("leader_id", UID_A)
            .put("team_mode", "DUO")
            .put("level_id", "level-1")
            .put("level_number", 1)
            .put("status", matchStatus)
            .put("round_status", roundStatus)
            .put("reconnect_grace_seconds", 45)
            .put("reconnect_window_seconds", 180)
            .put("server_tick", serverTick)
            .put("participants", JSONArray()
                .put(JSONObject()
                    .put("user_id", UID_A)
                    .put("player_uid", "DK-A1")
                    .put("username", "LeaderAlpha")
                    .put("role", "LEADER")
                    .put("player_number", 1)
                    .put("connection_status", leaderConnectionStatus)
                    .put("hearts_remaining", leaderHearts)
                    .put("max_hearts", leaderMaxHearts)
                    .put("life_state", leaderLifeState)
                    .put("explicit_leave", leaderExplicitLeave)
                    .put("reconnect_allowed", !leaderExplicitLeave)
                    .put("protected_until", leaderProtectedUntil ?: JSONObject.NULL)
                    .put("pos_x", leaderPosX.toDouble())
                    .put("pos_y", leaderPosY.toDouble())
                    .put("checkpoint_id", leaderCheckpointId ?: JSONObject.NULL)
                    .put("spectating_target_user_id", spectatingTargetUserId ?: JSONObject.NULL)
                )
                .put(JSONObject()
                    .put("user_id", UID_B)
                    .put("player_uid", "DK-B2")
                    .put("username", "MateBeta")
                    .put("role", "MEMBER")
                    .put("player_number", 2)
                    .put("connection_status", "CONNECTED")
                    .put("hearts_remaining", 3)
                    .put("max_hearts", 3)
                    .put("life_state", "ALIVE")
                    .put("explicit_leave", false)
                    .put("reconnect_allowed", true)
                    .put("pos_x", 540.0)
                    .put("pos_y", 140.0)
                )
            )
    }

    private suspend fun createCoordinator(
        server: FakeStage4Server,
        dispatcher: TestDispatcher,
        userId: String = UID_A
    ): BackendSyncCoordinator {
        SupabaseConfig.setOverrideForTests(testCfg)
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            val bodyStr = Buffer().also { req.body?.writeTo(it) }.readUtf8()
            val json = runCatching { JSONObject(bodyStr.ifBlank { "{}" }) }.getOrDefault(JSONObject())
            val (code, resp) = when {
                path.startsWith("/functions/v1/") -> {
                    val fn = path.substringAfter("/functions/v1/", "")
                    server.handleFunction(fn, json)
                }
                else -> 200 to JSONObject().put("status", "ok")
            }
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
        server: FakeStage4Server = FakeStage4Server(),
        connectivity: FakeConnectivity = FakeConnectivity(true),
        recoveryStore: ActiveMatchRecoveryStore = ActiveMatchRecoveryStore(null),
        userId: String = UID_A
    ): Pair<GameViewModel, FakeStage4Server> {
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
            connectivityCheckerOverride = connectivity,
            strictOnlineMode = true,
            activeMatchRecoveryStoreOverride = recoveryStore
        )
        return vm to server
    }

    @Test
    fun feature23_personalPauseOverlay_keepsMultiplayerWorldRunningAndVulnerable_whileBlockingInputs() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (vm, _) = createViewModel(dispatcher)

        // Single-player control check: Pause freezes time completely
        vm.startGame()
        assertFalse(vm.isMultiplayerMatchActive.value)
        val soloStartX = vm.engine.dragonX
        vm.togglePause()
        assertTrue(vm.isPaused.value)
        vm.inputController.setTouchRight(true)
        vm.tick(1f / 60f)
        assertEquals(0f, vm.engine.runTimeSeconds, 0.0001f)
        assertEquals(soloStartX, vm.engine.dragonX, 0.0001f)

        // Multiplayer Personal Pause: World & vulnerability continue running, paused player controls ignored
        vm.resumeGame()
        vm.enterMultiplayerMatchSession(
            CoopMatchAssignment(
                matchId = MATCH_ID,
                teamId = "team-duo-1",
                leaderId = UID_A,
                teamMode = "DUO",
                levelId = "level-1",
                status = "ACTIVE"
            )
        )
        assertTrue(vm.isMultiplayerMatchActive.value)
        val initialX = vm.engine.dragonX
        val initialHp = vm.engine.hp
        // Place an overlapping BasicEnemy to test live vulnerability while paused
        vm.engine.enemies.add(
            BasicEnemy(
                id = 999,
                x = vm.engine.dragonX,
                y = vm.engine.dragonY,
                startX = vm.engine.dragonX,
                patrolMinX = vm.engine.dragonX - 10f,
                patrolMaxX = vm.engine.dragonX + 10f
            )
        )

        vm.togglePause()
        assertTrue(vm.isPaused.value)
        vm.inputController.setTouchRight(true)
        vm.inputController.setTouchJump(true)
        // Allow BasicEnemy time to alert, draw sword, and complete an attack slash while player stays paused.
        repeat(70) {
            vm.tick(1f / 60f)
        }
        assertTrue("World clock must keep running during personal multiplayer pause", vm.engine.runTimeSeconds > 0.5f)
        assertTrue("Paused player must remain vulnerable in multiplayer", vm.engine.hp < initialHp)
        // Enemy hit applies backward knockback, confirming live vulnerability while right-input movement stayed blocked
        assertTrue("Paused player right-input movement must stay blocked behind overlay", vm.engine.dragonX <= initialX)

        // Closing personal pause restores local gameplay controls
        vm.resumeGame()
        assertFalse(vm.isPaused.value)
        vm.inputController.setTouchRight(true)
        repeat(15) {
            vm.tick(1f / 60f)
        }
        assertTrue("Resuming must restore local controls", vm.engine.dragonX > initialX + 2f)
    }

    @Test
    fun feature23_24_multiplayerPauseMenuUi_hidesRestart_relabelsLeaveMatch_andHandlesCancelVsConfirm() {
        var leaveRequestedCount = 0
        var resumeCount = 0
        var confirmedCount = 0
        var cancelledCount = 0

        composeRule.setContent {
            var dialogVisible by remember { mutableStateOf(false) }
            DragonKingTheme {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    PauseMenuOverlay(
                        soundEnabled = true,
                        isMultiplayer = true,
                        onResume = { resumeCount++ },
                        onRestart = {},
                        onToggleSound = {},
                        onOpenSettings = {},
                        onHome = {},
                        onLeaveMatch = {
                            leaveRequestedCount++
                            dialogVisible = true
                        }
                    )
                    if (dialogVisible) {
                        LeaveMatchConfirmationDialog(
                            busy = false,
                            onConfirm = { confirmedCount++ },
                            onCancel = {
                                cancelledCount++
                                dialogVisible = false
                            }
                        )
                    }
                }
            }
        }

        // In multiplayer: Restart is hidden, Pause notice shown, Home relabeled to LEAVE MATCH
        assertTrue(composeRule.onAllNodesWithTag("restart_button").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("multiplayer_pause_running_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_home_button").assertTextContains("LEAVE MATCH")

        // Tap LEAVE MATCH -> dialog opens
        composeRule.onNodeWithTag("pause_home_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, leaveRequestedCount)
        composeRule.onNodeWithTag("leave_match_confirm_dialog").assertIsDisplayed()

        // Tap CANCEL -> dialog closes, stay in match
        composeRule.onNodeWithTag("leave_match_cancel_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, cancelledCount)
        assertEquals(0, confirmedCount)
        assertTrue(composeRule.onAllNodesWithTag("leave_match_confirm_dialog").fetchSemanticsNodes().isEmpty())

        // Tap LEAVE MATCH then CONFIRM -> confirmed callback fires
        composeRule.onNodeWithTag("pause_home_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("leave_match_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, confirmedCount)
    }

    @Test
    fun feature24_leaveMatchConfirmation_cancelVsConfirm_isIdempotentAndDisablesAutoReconnect() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server = FakeStage4Server()
        val store = ActiveMatchRecoveryStore(null)
        val (vm, _) = createViewModel(dispatcher, server = server, recoveryStore = store)

        vm.enterMultiplayerMatchSession(
            CoopMatchAssignment(
                matchId = MATCH_ID,
                teamId = "team-duo-1",
                leaderId = UID_A,
                teamMode = "DUO",
                levelId = "level-1",
                status = "ACTIVE"
            )
        )
        vm.togglePause()
        vm.requestLeaveMatchConfirmation()
        assertTrue(vm.leaveMatchDialogVisible.value)

        // CANCEL keeps player inside match & preserves recovery record
        vm.cancelLeaveMatchConfirmation()
        assertFalse(vm.leaveMatchDialogVisible.value)
        assertTrue(vm.isMultiplayerMatchActive.value)
        assertEquals(0, server.explicitLeaveCalls)
        assertNotNull(store.load())

        // CONFIRM leaves explicitly, prevents auto-reconnect, and returns to Lobby
        vm.requestLeaveMatchConfirmation()
        vm.confirmLeaveMultiplayerMatch()
        // Duplicate confirm while busy/done must not fire duplicate network leaves
        vm.confirmLeaveMultiplayerMatch()
        advanceUntilIdle()

        assertEquals(1, server.explicitLeaveCalls)
        assertFalse(vm.isMultiplayerMatchActive.value)
        assertFalse(vm.leaveMatchDialogVisible.value)
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertNull("Recovery record must be cleared permanently after explicit leave", store.load())

        // Even after explicit leave, reconnect refuses
        assertFalse(vm.attemptAutoReconnectNow())
        assertEquals(0, server.reconnectAttemptCalls)
    }

    @Test
    fun feature25_26_27_unexpectedDisconnect_protectsAndAutoReconnectsWithAuthoritativeState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server = FakeStage4Server()
        val connectivity = FakeConnectivity(true)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val sharedStore = ActiveMatchRecoveryStore(ctx).apply { markExplicitLeaveAndClear() }

        val (vm1, _) = createViewModel(
            dispatcher = dispatcher,
            server = server,
            connectivity = connectivity,
            recoveryStore = sharedStore
        )

        vm1.enterMultiplayerMatchSession(
            CoopMatchAssignment(
                matchId = MATCH_ID,
                teamId = "team-duo-1",
                leaderId = UID_A,
                teamMode = "DUO",
                levelId = "level-1",
                status = "ACTIVE"
            )
        )

        // Simulate unexpected disconnect (network loss / background / crash)
        vm1.onUnexpectedDisconnectDetected("Socket dropped")
        advanceUntilIdle()

        assertEquals(1, server.disconnectReportCalls)
        assertTrue(vm1.disconnectProtectionActive.value)
        assertEquals("2026-12-03T00:05:00Z", vm1.disconnectProtectionUntilIso.value)
        // Verify zero AI bots added to participants
        val participants = vm1.matchLifecycleState.value?.participants.orEmpty()
        assertEquals(2, participants.size)
        assertEquals(MatchParticipantConnectionState.DISCONNECTED, participants.first { it.userId == UID_A }.connectionStatus)
        assertNotNull("Recovery store must persist across app restart", sharedStore.load())

        // Simulate app restart with a fresh ViewModel using the persisted recovery store
        val (vmRestarted, _) = createViewModel(
            dispatcher = dispatcher,
            server = server,
            connectivity = connectivity,
            recoveryStore = sharedStore
        )
        val reconnected = vmRestarted.attemptAutoReconnectNow()
        advanceUntilIdle()

        assertTrue(reconnected)
        assertEquals(1, server.reconnectAttemptCalls)
        assertTrue(vmRestarted.isMultiplayerMatchActive.value)
        assertFalse(vmRestarted.disconnectProtectionActive.value)
        assertEquals(GameScreenMode.PLAYING, vmRestarted.screenMode.value)
        // Feature 26: Authoritative state restored accurately
        assertEquals(480f, vmRestarted.engine.dragonX, 0.01f)
        assertEquals(120f, vmRestarted.engine.dragonY, 0.01f)
        assertEquals(2, vmRestarted.engine.hp)
        assertEquals(4, vmRestarted.engine.maxHp)
        assertEquals(125L, vmRestarted.multiplayerClientTick.value)

        // Stale client tick rejection check (lower serverTick <= current 125 must be rejected)
        val staleApplied = vmRestarted.applyAuthoritativeRestoredMatchState(
            AuthoritativeRestoredMatchState(
                matchId = MATCH_ID,
                userId = UID_A,
                levelId = "level-1",
                posX = 50f,
                posY = 50f,
                heartsRemaining = 3,
                maxHearts = 4,
                lifeState = MatchParticipantLifeState.ALIVE,
                serverTick = 90L
            )
        )
        assertFalse("Stale older state tick must be rejected", staleApplied)
        assertEquals(480f, vmRestarted.engine.dragonX, 0.01f)

        // Eliminated player reconnects ONLY in SPECTATOR state
        server.leaderHearts = 0
        server.leaderLifeState = "SPECTATOR"
        server.serverTick = 200L
        assertTrue(vmRestarted.attemptAutoReconnectNow())
        assertTrue(vmRestarted.isSpectating.value)
        assertTrue(vmRestarted.engine.isSpectatingMode)
        assertTrue(vmRestarted.engine.isDead)
        assertEquals(UID_B, vmRestarted.spectatingTargetUserId.value)

        // Ended match rejects reconnect and clears recovery record
        server.matchStatus = "ENDED"
        server.roundStatus = "ENDED"
        assertFalse(vmRestarted.attemptAutoReconnectNow())
        assertFalse(vmRestarted.isMultiplayerMatchActive.value)
        assertNull(sharedStore.load())
    }

    @Test
    fun feature25_27_appPauseTriggersDisconnectProtection_andExplicitLeaveCodeBlocksReconnect() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server = FakeStage4Server()
        val store = ActiveMatchRecoveryStore(null)
        val (vm, _) = createViewModel(dispatcher, server = server, recoveryStore = store)

        vm.enterMultiplayerMatchSession(
            CoopMatchAssignment(
                matchId = MATCH_ID,
                teamId = "team-duo-1",
                leaderId = UID_A,
                teamMode = "DUO",
                levelId = "level-1",
                status = "ACTIVE"
            )
        )
        vm.onAppPause()
        advanceUntilIdle()
        assertTrue(vm.disconnectProtectionActive.value)
        assertEquals(1, server.disconnectReportCalls)

        // Simulate server marking explicit leave even if a stale client recovery record still existed
        server.leaderExplicitLeave = true
        assertFalse(vm.attemptAutoReconnectNow())
        assertFalse(vm.isMultiplayerMatchActive.value)
        assertNull(store.load())
    }
}
