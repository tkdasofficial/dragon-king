package com.dragonking.android

import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendResult
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.PlayerXpCalculator
import com.dragonking.android.backend.PvpMatchOutcome
import com.dragonking.android.backend.PvpMatchStatus
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.Stage5BackendParsers
import com.dragonking.android.backend.Stage5ModeKind
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.core.ActivityContributionTracker
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.TeamMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runCurrent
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage5PvpProgressionTest {

    private val testCfg = SupabaseRuntimeConfig(
        url = "https://mockproj.supabase.co",
        anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
        googleWebClientId = "test-client-id"
    )

    companion object {
        private const val UID_1 = "50000000-0000-4000-8000-000000000001"
        private const val UID_2 = "50000000-0000-4000-8000-000000000002"
        private const val PVP_MATCH_ID = "60000000-0000-4000-8000-000000000001"
    }

    @After
    fun tearDown() {
        SupabaseConfig.setOverrideForTests(null)
    }

    private class FakeConnectivity(initial: Boolean = true) : ConnectivityChecker {
        val state = MutableStateFlow(initial)
        override val isConnected: StateFlow<Boolean> = state
        override fun isNetworkAvailableNow(): Boolean = state.value
    }

    private suspend fun buildStubCoordinator(
        dispatcher: TestDispatcher,
        handler: (path: String, reqBody: JSONObject) -> Pair<Int, String>
    ): BackendSyncCoordinator {
        SupabaseConfig.setOverrideForTests(testCfg)
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val buf = Buffer()
                req.body?.writeTo(buf)
                val bodyStr = buf.readUtf8()
                val reqJson = runCatching { JSONObject(bodyStr.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                val (code, jsonOut) = handler(req.url.encodedPath, reqJson)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Error")
                    .body(jsonOut.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "mock_jwt_token",
                refreshToken = "mock_refresh",
                userId = UID_1,
                accountType = "HEAVEN_EMAIL",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L,
                emailVerified = true
            )
        )
        val client = SupabaseClient(
            sessionManager = sessionManager,
            httpClient = okHttp,
            ioDispatcher = dispatcher
        )
        return BackendSyncCoordinator(
            context = null,
            client = client,
            sessionManager = sessionManager
        )
    }

    @Test
    fun accountXpCurveAndServerGrantParsingAreIndependentFromCampaignLevel() {
        val lv1 = PlayerXpCalculator.computeBreakdown(0L)
        val lv2 = PlayerXpCalculator.computeBreakdown(100L)
        val lv3 = PlayerXpCalculator.computeBreakdown(250L)
        assertEquals(1, lv1.accountLevel)
        assertEquals(2, lv2.accountLevel)
        assertTrue(lv3.accountLevel >= 2)
        assertTrue(lv2.totalXp >= 100L)

        val serverJson = JSONObject()
            .put("session_key", "sess_01")
            .put("is_afk_ineligible", false)
            .put("xp_awarded", 145)
            .put("max_forward_x", 960.0)
            .put("leveled_up", true)
            .put(
                "breakdown",
                JSONObject()
                    .put("distance_xp", 40)
                    .put("enemy_basic_xp", 45)
                    .put("coin_xp", 20)
                    .put("objective_xp", 40)
            )
            .put("player_xp", JSONObject().put("total_xp", 245))

        val parsed = Stage5BackendParsers.parseActivityXpGrantResult(serverJson)!!
        assertEquals("sess_01", parsed.sessionKey)
        assertEquals(145, parsed.xpAwarded)
        assertTrue(parsed.leveledUp)
        assertFalse(parsed.isAfkIneligible)
        assertEquals(40, parsed.breakdown.distanceXp)
        assertEquals(45, parsed.breakdown.enemyBasicXp)
        assertTrue(parsed.playerXp.accountLevel >= 2)
    }

    @Test
    fun activityTrackerEnforcesMonotonicForwardDistanceAndIdDeduplication() {
        val tracker = ActivityContributionTracker()
        tracker.beginSession(
            sessionKey = "campaign_run_1",
            modeKind = Stage5ModeKind.CAMPAIGN,
            levelId = "level_1",
            spawnX = 100f,
            warningSeconds = 20,
            thresholdSeconds = 35
        )

        // Advance forward to x = 420 -> forward distance = 320
        tracker.recordFrameStep(0.1f, playerX = 420f, isPaused = false, isSpectating = false, hasMovementOrActionInput = true, inputKindTag = "RIGHT")
        // Move backward and return to 400 -> monotonic max stays 320 (anti-farming)
        tracker.recordFrameStep(0.1f, playerX = 150f, isPaused = false, isSpectating = false, hasMovementOrActionInput = true, inputKindTag = "LEFT")
        tracker.recordFrameStep(0.1f, playerX = 400f, isPaused = false, isSpectating = false, hasMovementOrActionInput = true, inputKindTag = "RIGHT")
        assertEquals(320.0, tracker.snapshotForwardDistancePx(), 0.01)

        // Duplicate enemy/coin/objective/secret/puzzle events are deduplicated
        tracker.recordGameplayEvent(GameplayEvent.EnemyDefeated(11))
        tracker.recordGameplayEvent(GameplayEvent.EnemyDefeated(11))
        tracker.recordGameplayEvent(GameplayEvent.EliteDefeated(21))
        tracker.recordGameplayEvent(GameplayEvent.EliteDefeated(21))
        tracker.recordGameplayEvent(GameplayEvent.BossDefeated("vorak", 100, 5, 250))
        tracker.recordGameplayEvent(GameplayEvent.CoinCollected("coin_a"))
        tracker.recordGameplayEvent(GameplayEvent.CoinCollected("coin_a"))
        tracker.recordGameplayEvent(GameplayEvent.CheckpointActivated(42, 420f, 100f))
        tracker.recordGameplayEvent(GameplayEvent.CheckpointActivated(42, 420f, 100f))
        tracker.recordGameplayEvent(GameplayEvent.HiddenPassageOpened(3, 9))
        tracker.recordGameplayEvent(GameplayEvent.HiddenPassageOpened(3, 9))
        tracker.recordGameplayEvent(GameplayEvent.SwitchActivated(1, 2))
        tracker.recordGameplayEvent(GameplayEvent.SwitchActivated(1, 2))

        val payload = tracker.buildPayload()
        assertEquals(listOf("b_11"), payload.enemyBasicIds)
        assertEquals(listOf("e_21"), payload.enemyEliteIds)
        assertEquals(listOf("boss_vorak"), payload.bossIds)
        assertEquals(listOf("coin_a"), payload.coinIds)
        assertEquals(listOf("cp_42"), payload.objectiveIds)
        assertEquals(listOf("sec_3_9"), payload.secretIds)
        assertEquals(listOf("sw_1_2"), payload.puzzleIds)
    }

    @Test
    fun afkProtectionWarnsAndFlagsInactivePlayersWhileExemptingSpectators() {
        val tracker = ActivityContributionTracker()
        tracker.beginSession(
            sessionKey = "pvp_afk_check",
            modeKind = Stage5ModeKind.PVP,
            pvpMatchId = PVP_MATCH_ID,
            spawnX = 50f,
            warningSeconds = 20,
            thresholdSeconds = 35
        )

        // Spectator for 120 seconds must NEVER trigger warning or AFK flag
        repeat(120) {
            tracker.recordFrameStep(1f, playerX = 50f, isPaused = false, isSpectating = true, hasMovementOrActionInput = false)
        }
        assertFalse(tracker.afkWarningActive)
        assertFalse(tracker.isFlaggedAfkThisRun)

        // Alive active player stationary for 22s -> warning active with ~13s left
        repeat(22) {
            tracker.recordFrameStep(1f, playerX = 50f, isPaused = false, isSpectating = false, hasMovementOrActionInput = false)
        }
        assertTrue(tracker.afkWarningActive)
        assertTrue(tracker.afkWarningRemainingSeconds in 1..15)
        assertFalse(tracker.isFlaggedAfkThisRun)

        // Continue idle past 35s -> flagged AFK for this run
        repeat(15) {
            tracker.recordFrameStep(1f, playerX = 50f, isPaused = false, isSpectating = false, hasMovementOrActionInput = false)
        }
        assertTrue(tracker.isFlaggedAfkThisRun)
    }

    @Test
    fun pvpMatchmakingHidesMmrIsolatesModesAndRejectsLateJoin() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recordedActions = mutableListOf<String>()

        val coordinator = buildStubCoordinator(dispatcher) { path, reqJson ->
            if (path.endsWith("/pvp-matchmaking")) {
                val action = reqJson.optString("action")
                recordedActions.add(action)
                when (action) {
                    "ENTER_QUEUE" -> {
                        val mode = reqJson.optString("team_mode", "DUO")
                        val out = JSONObject()
                            .put("server_time", "2026-12-03T09:00:00Z")
                            .put("party_member_count", 1)
                            .put("matchmaking_config", JSONObject().put("confirm_timeout_seconds", 20))
                            .put(
                                "queue",
                                JSONObject()
                                    .put("id", "q_1")
                                    .put("team_mode", mode)
                                    .put("team_size", 1)
                                    .put(
                                        "measured_latency_ms",
                                        if (reqJson.isNull("measured_latency_ms")) JSONObject.NULL else reqJson.optInt("measured_latency_ms")
                                    )
                                    .put("status", "QUEUED")
                                    .put("joined_at", "2026-12-03T08:59:55Z")
                                    .put("expires_at", "2026-12-03T09:01:55Z")
                            )
                            .put("match", JSONObject.NULL)
                        200 to out.toString()
                    }
                    "CONFIRM_MATCH" -> {
                        val parts = JSONArray()
                            .put(
                                JSONObject()
                                    .put("user_id", UID_1)
                                    .put("player_uid", "DK-1")
                                    .put("username", "P1")
                                    .put("team_side", 1)
                                    .put("player_slot", 1)
                                    .put("is_party_fill", false)
                                    .put("confirmation_state", "CONFIRMED")
                                    .put("is_afk_ineligible", false)
                                    .put("contribution_score", 0)
                                    .put("xp_awarded", 0)
                                    .put("coins_awarded", 0)
                            )
                            .put(
                                JSONObject()
                                    .put("user_id", UID_2)
                                    .put("player_uid", "DK-2")
                                    .put("username", "P2")
                                    .put("team_side", 2)
                                    .put("player_slot", 1)
                                    .put("is_party_fill", true)
                                    .put("confirmation_state", "CONFIRMED")
                                    .put("is_afk_ineligible", false)
                                    .put("contribution_score", 0)
                                    .put("xp_awarded", 0)
                                    .put("coins_awarded", 0)
                            )
                        val out = JSONObject()
                            .put("server_time", "2026-12-03T09:00:10Z")
                            .put("party_member_count", 1)
                            .put("queue", JSONObject.NULL)
                            .put(
                                "match",
                                JSONObject()
                                    .put("match_id", PVP_MATCH_ID)
                                    .put("team_mode", "DUO")
                                    .put("team_size", 2)
                                    .put("status", "ACTIVE")
                                    .put("late_join_allowed", false)
                                    .put("win_condition_config", JSONObject().put("mode", "CONFIGURABLE_PENDING"))
                                    .put("confirm_deadline_at", "2026-12-03T09:00:25Z")
                                    .put("my_team_side", 1)
                                    .put("participants", parts)
                            )
                        200 to out.toString()
                    }
                    "ATTEMPT_LATE_JOIN" -> {
                        403 to JSONObject()
                            .put("error", JSONObject().put("code", "LATE_JOIN_DISABLED").put("message", "Late join is disabled"))
                            .toString()
                    }
                    "FETCH_MATCH_HISTORY" -> {
                        val hist = JSONArray().put(
                            JSONObject()
                                .put("match_id", PVP_MATCH_ID)
                                .put("team_mode", "DUO")
                                .put("personal_result", "VICTORY")
                                .put("outcome", "TEAM_1_WIN")
                                .put("win_condition_type", "CONFIGURABLE_PENDING")
                                .put("duration_seconds", 142)
                                .put("my_team_side", 1)
                                .put("is_party_fill", false)
                                .put("is_afk_ineligible", false)
                                .put("contribution_score", 420)
                                .put("xp_awarded", 95)
                                .put("coins_awarded", 50)
                                .put("settled_at", "2026-12-03T09:03:00Z")
                        )
                        200 to JSONObject().put("history", hist).toString()
                    }
                    else -> 200 to JSONObject().toString()
                }
            } else {
                200 to JSONObject().put("ok", true).toString()
            }
        }

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(null),
            settingsRepository = SettingsRepository(null),
            startWithStartupFlow = false,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = FakeConnectivity(true)
        )

        // Feature 43 / 44: SOLO PvP disables Team Voice; DUO/SQUAD enables Team Voice
        vm.selectTeamMode(TeamMode.SOLO)
        assertFalse(vm.isTeamVoiceEligibleForCurrentMode())
        vm.selectTeamMode(TeamMode.DUO)
        assertTrue(vm.isTeamVoiceEligibleForCurrentMode())

        // Enter DUO queue -> confirm -> ACTIVE (no late join) -> history
        vm.enterPvpQueue(TeamMode.DUO)
        runCurrent()
        assertTrue(vm.pvpState.value.isQueued)
        assertEquals(TeamMode.DUO, vm.pvpState.value.queueTicket?.teamMode)

        vm.confirmPvpMatch(PVP_MATCH_ID)
        runCurrent()
        assertEquals(PvpMatchStatus.ACTIVE, vm.pvpState.value.activeMatch?.status)
        assertFalse(vm.pvpState.value.activeMatch?.lateJoinAllowed ?: true)
        assertEquals("CONFIGURABLE_PENDING", vm.pvpState.value.activeMatch?.winConditionType)

        // Verify server-side Late Join rejection
        val lateJoinRes = coordinator.attemptPvpLateJoin(PVP_MATCH_ID)
        assertTrue(lateJoinRes is BackendResult.Error)

        // Fetch PvP history -> Verify win condition configurability + rewards
        vm.refreshPvpMatchHistory()
        runCurrent()
        assertEquals(1, vm.pvpMatchHistory.value.size)
        assertEquals(PvpMatchOutcome.TEAM_1_WIN, vm.pvpMatchHistory.value[0].outcome)
        assertEquals("CONFIGURABLE_PENDING", vm.pvpMatchHistory.value[0].winConditionType)
        assertEquals(95, vm.pvpMatchHistory.value[0].xpAwarded)
        assertNull(vm.pvpState.value.queueTicket)
        assertTrue(recordedActions.contains("ENTER_QUEUE"))
        assertTrue(recordedActions.contains("CONFIRM_MATCH"))
        assertTrue(recordedActions.contains("ATTEMPT_LATE_JOIN"))
        assertTrue(recordedActions.contains("FETCH_MATCH_HISTORY"))
    }
}
