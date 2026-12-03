package com.dragonking.android

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.MainLobbyOverlay
import com.dragonking.android.ui.TeamMode
import com.dragonking.android.ui.theme.DragonKingTheme
import com.dragonking.android.world.LevelRegistry
import java.util.UUID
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h400dp-land")
class Stage1BatchCWorldRequestsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testCfg = SupabaseRuntimeConfig(
        url = "https://mockproj.supabase.co",
        anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
        googleWebClientId = "test-client-id"
    )

    @After
    fun tearDown() {
        SupabaseConfig.setOverrideForTests(null)
    }

    private data class SimPlayer(
        val userId: String,
        val playerUid: String,
        val username: String,
        val accountLevel: Int
    )

    private data class SimTeam(
        val teamId: String,
        var leaderId: String,
        var teamMode: String,
        var maxCapacity: Int,
        var status: String = "OPEN",
        val members: MutableList<String> = mutableListOf()
    )

    private data class SimWorldRequest(
        val requestId: String,
        val teamId: String,
        val creatorId: String,
        val requestedMode: String,
        var status: String = "ACTIVE",
        var expiresAtEpochMs: Long
    )

    private class FakeWorldRequestBackend(
        var configuredTtlSeconds: Int = 420
    ) {
        val players = linkedMapOf(
            "user-a" to SimPlayer("user-a", "DK-ALPHA1", "DragonAlpha", 8),
            "user-b" to SimPlayer("user-b", "DK-WYVER2", "SkyWyvern", 6),
            "user-c" to SimPlayer("user-c", "DK-EMBER3", "EmberKnight", 5),
            "user-d" to SimPlayer("user-d", "DK-FLAME4", "FlameWarden", 4),
            "user-e" to SimPlayer("user-e", "DK-FROST5", "FrostDraco", 3)
        )
        val teams = linkedMapOf<String, SimTeam>()
        val membershipByUser = linkedMapOf<String, String>() // userId -> teamId
        val requests = mutableListOf<SimWorldRequest>()
        val friendshipsCreated = linkedSetOf<Pair<String, String>>()
        var nowEpochMs: Long = 1_750_000_000_000L

        private fun sweepExpired() {
            requests.filter { it.status == "ACTIVE" && it.expiresAtEpochMs <= nowEpochMs }
                .forEach { it.status = "EXPIRED" }
        }

        private fun teamStateJson(viewerId: String): JSONObject {
            val teamId = membershipByUser[viewerId]
            val team = teamId?.let { teams[it] }
            if (team == null) {
                return JSONObject().apply {
                    put("team_id", JSONObject.NULL)
                    put("team_mode", "SOLO")
                    put("max_capacity", 1)
                    put("status", "OPEN")
                    put("leader_id", viewerId)
                    put("members", JSONArray())
                    put("has_active_world_request", false)
                }
            }
            val membersArr = JSONArray()
            team.members.forEach { uid ->
                val p = players[uid] ?: return@forEach
                membersArr.put(
                    JSONObject().apply {
                        put("user_id", p.userId)
                        put("player_uid", p.playerUid)
                        put("username", p.username)
                        put("avatar_id", "avatar_red_dragon")
                        put("account_level", p.accountLevel)
                        put("role", if (uid == team.leaderId) "LEADER" else "MEMBER")
                    }
                )
            }
            val hasActive = requests.any {
                it.teamId == team.teamId && it.status == "ACTIVE" && it.expiresAtEpochMs > nowEpochMs
            }
            return JSONObject().apply {
                put("team_id", team.teamId)
                put("team_mode", team.teamMode)
                put("max_capacity", team.maxCapacity)
                put("status", team.status)
                put("leader_id", team.leaderId)
                put("members", membersArr)
                put("has_active_world_request", hasActive)
            }
        }

        private fun feedArray(): JSONArray {
            sweepExpired()
            val arr = JSONArray()
            requests.asReversed().forEach { r ->
                if (r.status != "ACTIVE" || r.expiresAtEpochMs <= nowEpochMs) return@forEach
                val team = teams[r.teamId] ?: return@forEach
                if (team.status != "OPEN" || team.members.size >= team.maxCapacity) return@forEach
                val creator = players[r.creatorId] ?: return@forEach
                arr.put(
                    JSONObject().apply {
                        put("request_id", r.requestId)
                        put("team_id", r.teamId)
                        put("creator_id", r.creatorId)
                        put("creator_player_uid", creator.playerUid)
                        put("creator_username", creator.username)
                        put("creator_avatar_id", "avatar_red_dragon")
                        put("creator_account_level", creator.accountLevel)
                        put("requested_mode", r.requestedMode)
                        put("current_team_size", team.members.size)
                        put("max_capacity", team.maxCapacity)
                        put("created_at", "2026-12-02T12:00:00Z")
                        put("expires_at", "2026-12-02T12:07:00Z")
                    }
                )
            }
            return arr
        }

        private fun snapshotJson(
            viewerId: String,
            switchedFromSoloToSquad: Boolean = false
        ): JSONObject = JSONObject().apply {
            put("team_state", teamStateJson(viewerId))
            put("world_requests", feedArray())
            put("ttl_seconds", configuredTtlSeconds)
            put("switched_from_solo_to_squad", switchedFromSoloToSquad)
        }

        fun buildOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val token = req.header("Authorization").orEmpty().removePrefix("Bearer ").trim()
                val viewerId = when (token) {
                    "token-a" -> "user-a"
                    "token-b" -> "user-b"
                    "token-c" -> "user-c"
                    "token-d" -> "user-d"
                    "token-e" -> "user-e"
                    else -> "user-a"
                }
                val raw = req.body?.let { b ->
                    val buf = Buffer()
                    b.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()
                val body = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }

                when {
                    path.endsWith("/auth/v1/health") ->
                        jsonResp(req, 200, JSONObject().put("ok", true))
                    path.endsWith("/auth/v1/user") ->
                        jsonResp(req, 200, JSONObject().put("id", viewerId))
                    path.endsWith("/functions/v1/team-world-requests") ->
                        handleTeamWorldRequests(req, viewerId, body)
                    else ->
                        jsonResp(req, 200, JSONObject().put("ok", true))
                }
            })
            .build()

        private fun handleTeamWorldRequests(
            req: okhttp3.Request,
            viewerId: String,
            body: JSONObject
        ): Response {
            val action = body.optString("action").ifBlank {
                if (req.method.equals("GET", ignoreCase = true)) "LIST_WORLD_REQUESTS" else ""
            }.uppercase()

            return when (action) {
                "LIST_WORLD_REQUESTS", "GET_TEAM_STATE" ->
                    jsonResp(req, 200, snapshotJson(viewerId))

                "SET_TEAM_MODE" -> {
                    val mode = body.optString("team_mode").trim().uppercase()
                    if (mode !in setOf("SOLO", "DUO", "SQUAD")) {
                        return errorResp(req, 400, "INVALID_TEAM_MODE", "Mode must be SOLO, DUO, or SQUAD")
                    }
                    val existingTeamId = membershipByUser[viewerId]
                    val existingTeam = existingTeamId?.let { teams[it] }
                    if (existingTeam != null && existingTeam.leaderId != viewerId) {
                        return errorResp(req, 403, "NOT_TEAM_LEADER", "Only leader can change team mode")
                    }
                    if (mode == "SOLO") {
                        if (existingTeam != null) {
                            if (existingTeam.members.size > 1) {
                                return errorResp(req, 409, "TEAM_EXCEEDS_CAPACITY", "Leave or disband multi-player team first")
                            }
                            requests.filter { it.teamId == existingTeam.teamId && it.status == "ACTIVE" }
                                .forEach { it.status = "CANCELLED" }
                            membershipByUser.remove(viewerId)
                            teams.remove(existingTeam.teamId)
                        }
                        return jsonResp(req, 200, snapshotJson(viewerId))
                    }
                    val maxCap = if (mode == "DUO") 2 else 4
                    if (existingTeam == null) {
                        val newTeamId = "team-${UUID.randomUUID().toString().take(8)}"
                        teams[newTeamId] = SimTeam(
                            teamId = newTeamId,
                            leaderId = viewerId,
                            teamMode = mode,
                            maxCapacity = maxCap,
                            members = mutableListOf(viewerId)
                        )
                        membershipByUser[viewerId] = newTeamId
                    } else {
                        if (existingTeam.members.size > maxCap) {
                            return errorResp(req, 409, "TEAM_EXCEEDS_CAPACITY", "Current team has more members than DUO capacity")
                        }
                        existingTeam.teamMode = mode
                        existingTeam.maxCapacity = maxCap
                    }
                    jsonResp(req, 200, snapshotJson(viewerId))
                }

                "CREATE_WORLD_REQUEST" -> {
                    sweepExpired()
                    val existingTeamId = membershipByUser[viewerId]
                    var team = existingTeamId?.let { teams[it] }
                    var switched = false

                    if (team == null) {
                        // Feature 16: Solo creator auto-switches SOLO -> SQUAD
                        switched = true
                        val newTeamId = "team-${UUID.randomUUID().toString().take(8)}"
                        team = SimTeam(
                            teamId = newTeamId,
                            leaderId = viewerId,
                            teamMode = "SQUAD",
                            maxCapacity = 4,
                            members = mutableListOf(viewerId)
                        )
                        teams[newTeamId] = team
                        membershipByUser[viewerId] = newTeamId
                    } else {
                        if (team.leaderId != viewerId) {
                            return errorResp(req, 403, "NOT_TEAM_LEADER", "Only leader can publish World Request")
                        }
                        if (team.status != "OPEN") {
                            return errorResp(req, 409, "MATCH_ALREADY_STARTED", "Match already started")
                        }
                        if (team.teamMode == "SOLO") {
                            switched = true
                            team.teamMode = "SQUAD"
                            team.maxCapacity = 4
                        }
                    }

                    if (team.members.size >= team.maxCapacity) {
                        return errorResp(req, 409, "TEAM_FULL", "Your team is already full")
                    }
                    val duplicate = requests.any {
                        it.status == "ACTIVE" &&
                            it.expiresAtEpochMs > nowEpochMs &&
                            (it.teamId == team.teamId || it.creatorId == viewerId)
                    }
                    if (duplicate) {
                        return errorResp(req, 409, "DUPLICATE_ACTIVE_REQUEST", "Active World Request already exists")
                    }
                    val created = SimWorldRequest(
                        requestId = "wreq-${UUID.randomUUID().toString().take(8)}",
                        teamId = team.teamId,
                        creatorId = viewerId,
                        requestedMode = team.teamMode,
                        status = "ACTIVE",
                        expiresAtEpochMs = nowEpochMs + configuredTtlSeconds * 1000L
                    )
                    requests += created
                    jsonResp(req, 200, snapshotJson(viewerId, switchedFromSoloToSquad = switched))
                }

                "JOIN_WORLD_REQUEST" -> {
                    val reqId = body.optString("request_id").trim()
                    val targetReq = requests.firstOrNull { it.requestId == reqId }
                        ?: return errorResp(req, 404, "REQUEST_NOT_FOUND", "World Request not found")
                    if (targetReq.status == "EXPIRED" || targetReq.expiresAtEpochMs <= nowEpochMs) {
                        targetReq.status = "EXPIRED"
                        return errorResp(req, 404, "REQUEST_EXPIRED", "This World Request has expired")
                    }
                    if (targetReq.status != "ACTIVE") {
                        return errorResp(req, 404, "REQUEST_NOT_FOUND", "This World Request is no longer active")
                    }
                    val targetTeam = teams[targetReq.teamId]
                        ?: return errorResp(req, 404, "REQUEST_NOT_FOUND", "Target team no longer exists")
                    if (targetTeam.status != "OPEN") {
                        return errorResp(req, 409, "MATCH_ALREADY_STARTED", "Team match has already started")
                    }
                    val currentTeamId = membershipByUser[viewerId]
                    if (currentTeamId != null) {
                        return if (currentTeamId == targetTeam.teamId) {
                            errorResp(req, 409, "DUPLICATE_JOIN", "You are already in this team")
                        } else {
                            errorResp(req, 409, "ALREADY_IN_ANOTHER_TEAM", "Leave your current team before joining another")
                        }
                    }
                    if (targetTeam.members.size >= targetTeam.maxCapacity) {
                        return errorResp(req, 409, "TEAM_FULL", "This team is already full")
                    }
                    targetTeam.members += viewerId
                    membershipByUser[viewerId] = targetTeam.teamId
                    if (targetTeam.members.size >= targetTeam.maxCapacity) {
                        targetReq.status = "FILLED"
                    }
                    jsonResp(req, 200, snapshotJson(viewerId))
                }

                "CANCEL_WORLD_REQUEST" -> {
                    requests.filter { it.creatorId == viewerId && it.status == "ACTIVE" }
                        .forEach { it.status = "CANCELLED" }
                    jsonResp(req, 200, snapshotJson(viewerId))
                }

                "LEAVE_TEAM" -> {
                    val tid = membershipByUser.remove(viewerId)
                    val team = tid?.let { teams[it] }
                    if (team != null) {
                        team.members.remove(viewerId)
                        if (team.members.isEmpty()) {
                            requests.filter { it.teamId == team.teamId && it.status == "ACTIVE" }
                                .forEach { it.status = "CANCELLED" }
                            teams.remove(team.teamId)
                        } else if (team.leaderId == viewerId) {
                            team.leaderId = team.members.first()
                        }
                    }
                    jsonResp(req, 200, snapshotJson(viewerId))
                }

                else -> errorResp(req, 400, "UNSUPPORTED_ACTION", "Unknown action")
            }
        }

        private fun jsonResp(req: okhttp3.Request, status: Int, body: JSONObject): Response =
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("OK")
                .body(body.toString().toResponseBody("application/json".toMediaType()))
                .build()

        private fun errorResp(req: okhttp3.Request, status: Int, code: String, message: String): Response =
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message(code)
                .body(
                    JSONObject()
                        .put("error", JSONObject().put("code", code).put("message", message))
                        .toString()
                        .toResponseBody("application/json".toMediaType())
                )
                .build()
    }

    private suspend fun createSignedInVm(
        backend: FakeWorldRequestBackend,
        dispatcher: TestDispatcher,
        userId: String,
        token: String
    ): GameViewModel {
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }
        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = token,
                refreshToken = "refresh-$userId",
                userId = userId,
                accountType = "HEAVEN_EMAIL",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L,
                emailVerified = true
            )
        )
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(
                sessionManager = sessionManager,
                httpClient = backend.buildOkHttpClient(),
                ioDispatcher = dispatcher
            )
        )
        return GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = false,
            strictOnlineMode = true,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
    }

    @Test
    fun batchC_worldRequests_soloToSquad_instantJoin_andServerValidationRules() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeWorldRequestBackend(configuredTtlSeconds = 420)

        val vmA = createSignedInVm(backend, dispatcher, "user-a", "token-a")
        val vmB = createSignedInVm(backend, dispatcher, "user-b", "token-b")
        val vmC = createSignedInVm(backend, dispatcher, "user-c", "token-c")
        val vmD = createSignedInVm(backend, dispatcher, "user-d", "token-d")
        val vmE = createSignedInVm(backend, dispatcher, "user-e", "token-e")

        // Render Player B's lobby UI so we verify layout, carousel, and instant join button end-to-end
        composeRule.setContent {
            DragonKingTheme {
                val teamMode by vmB.teamMode.collectAsState()
                val teamExpanded by vmB.teamPanelExpanded.collectAsState()
                val worldOpen by vmB.worldRequestsPanelOpen.collectAsState()
                val worldReqs by vmB.worldRequests.collectAsState()
                val teamState by vmB.teamState.collectAsState()
                val worldBusy by vmB.worldRequestsBusy.collectAsState()
                val worldFeedback by vmB.worldRequestFeedback.collectAsState()
                val selectedLevelId by vmB.selectedLevelId.collectAsState()
                val stars by vmB.bestStarsByLevel.collectAsState()
                val allLevels = LevelRegistry.all
                val idx = allLevels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)

                MainLobbyOverlay(
                    selectedLevelNumber = idx + 1,
                    stageName = allLevels[idx].config.name,
                    bestStars = stars[selectedLevelId] ?: 0,
                    soundEnabled = true,
                    playerName = "SkyWyvern",
                    activePlaceholder = null,
                    onSelectPlaceholder = {},
                    onDismissPlaceholder = {},
                    onToggleSound = {},
                    onOpenProfile = {},
                    onOpenModeSelection = {},
                    onStartGame = {},
                    selectedTeamMode = teamMode,
                    teamPanelExpanded = teamExpanded,
                    onToggleTeamPanel = { vmB.toggleTeamPanel() },
                    onSelectTeamMode = { vmB.selectTeamMode(it) },
                    worldRequestsPanelOpen = worldOpen,
                    worldRequests = worldReqs,
                    teamState = teamState,
                    currentUserId = "user-b",
                    worldRequestsBusy = worldBusy,
                    worldRequestFeedback = worldFeedback,
                    onOpenWorldRequestsPanel = { vmB.openWorldRequestsPanel() },
                    onCloseWorldRequestsPanel = { vmB.closeWorldRequestsPanel() },
                    onCreateWorldRequest = { vmB.createWorldRequest() },
                    onCancelWorldRequest = { vmB.cancelWorldRequest() },
                    onInstantJoinWorldRequest = { vmB.joinWorldRequestInstant(it) },
                    onLeaveTeam = { vmB.leaveTeam() },
                    onClearWorldRequestFeedback = { vmB.clearWorldRequestFeedback() }
                )
            }
        }

        // Feature 14: Bottom-left World Requests button does not overlap Events button above it or Friends button
        val eventsBounds = composeRule.onNodeWithTag("lobby_events_button").getUnclippedBoundsInRoot()
        val worldBtnBounds = composeRule.onNodeWithTag("lobby_world_requests_button").getUnclippedBoundsInRoot()
        val friendsBtnBounds = composeRule.onNodeWithTag("lobby_friends_button").getUnclippedBoundsInRoot()
        assertTrue(
            "World Requests button must sit below left Events button without vertical overlap",
            eventsBounds.bottom <= worldBtnBounds.top
        )
        assertTrue(
            "World Requests button must be on the left side opposite Friends button",
            worldBtnBounds.right < friendsBtnBounds.left
        )

        // Features 15 & 16: Solo Player A creates a World Request -> auto-switches SOLO -> SQUAD (max 4)
        assertEquals(TeamMode.SOLO, vmA.teamMode.value)
        vmA.createWorldRequest()
        advanceUntilIdle()

        assertEquals(TeamMode.SQUAD, vmA.teamMode.value)
        assertEquals("SQUAD", vmA.teamState.value.teamMode)
        assertEquals(4, vmA.teamState.value.maxCapacity)
        assertTrue(vmA.teamState.value.hasActiveWorldRequest)
        val reqA = vmA.worldRequests.value.firstOrNull { it.creatorId == "user-a" }
        assertNotNull("Player A's World Request must appear in feed", reqA)
        assertEquals(1, reqA!!.currentTeamSize)
        assertEquals(4, reqA.maxCapacity)
        assertEquals(420, vmA.worldRequestTtlSeconds.value)

        // Feature 18 rule: Duplicate active World Request is rejected
        vmA.createWorldRequest()
        advanceUntilIdle()
        assertEquals("Active World Request already exists", vmA.worldRequestFeedback.value)

        // Feature 14 & 17: Player B taps bottom-left World Requests button -> opens vertical carousel -> taps '+' for instant join
        composeRule.onNodeWithTag("lobby_world_requests_button").performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lobby_world_requests_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("world_requests_vertical_carousel").assertIsDisplayed()
        composeRule.onNodeWithTag("world_request_card_${reqA.requestId}").assertIsDisplayed()
        composeRule.onNodeWithTag("world_request_size_${reqA.requestId}", useUnmergedTree = true).assertTextContains("1/4")
        composeRule.onNodeWithText("DragonAlpha").assertIsDisplayed()
        composeRule.onNodeWithText("SQUAD").assertIsDisplayed()
        composeRule.onNodeWithTag("create_world_request_button").assertIsDisplayed()

        // Tap '+' -> instant join with zero confirmation dialog
        composeRule.onNodeWithTag("join_world_request_btn_${reqA.requestId}").assertIsDisplayed().performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        assertEquals(reqA.teamId, vmB.teamState.value.teamId)
        assertEquals(TeamMode.SQUAD, vmB.teamMode.value)
        assertEquals(2, vmB.teamState.value.members.size)
        assertEquals(420, vmB.worldRequestTtlSeconds.value)
        composeRule.onNodeWithTag("world_requests_team_status_bar").assertTextContains("TEAM: SQUAD (2/4)")

        // Player A refreshes and sees team size updated to 2/4
        vmA.refreshWorldRequests()
        advanceUntilIdle()
        assertEquals(2, vmA.teamState.value.members.size)

        // Feature 18 rule: Duplicate join by already-member Player B is rejected by server
        vmB.joinWorldRequestInstant(reqA.requestId)
        advanceUntilIdle()
        assertEquals("You are already in this team", vmB.worldRequestFeedback.value)

        // Player C sets DUO (max 2) and publishes a DUO World Request
        vmC.selectTeamMode(TeamMode.DUO)
        advanceUntilIdle()
        vmC.createWorldRequest()
        advanceUntilIdle()
        val reqC = vmC.worldRequests.value.firstOrNull { it.creatorId == "user-c" }
        assertNotNull(reqC)
        assertEquals("DUO", reqC!!.requestedMode)
        assertEquals(2, reqC.maxCapacity)

        // Feature 18 rule: Player B is already in Player A's team -> joining Player C's team is rejected (ALREADY_IN_ANOTHER_TEAM)
        vmB.joinWorldRequestInstant(reqC.requestId)
        advanceUntilIdle()
        assertEquals("Leave your current team before joining another", vmB.worldRequestFeedback.value)
        assertEquals(reqA.teamId, vmB.teamState.value.teamId)

        // Player D joins Player C's DUO request -> DUO team reaches 2/2 (full) -> request removed from active feed
        vmD.joinWorldRequestInstant(reqC.requestId)
        advanceUntilIdle()
        assertEquals(reqC.teamId, vmD.teamState.value.teamId)
        assertEquals(2, vmD.teamState.value.members.size)
        assertTrue(vmD.worldRequests.value.none { it.requestId == reqC.requestId })

        // Feature 18 rule: Full team rejection (TEAM_FULL) when request is still targeted directly
        // Simulate another DUO team (Player C's team still full while request flagged ACTIVE for race condition check)
        backend.requests.first { it.requestId == reqC.requestId }.status = "ACTIVE"
        vmE.joinWorldRequestInstant(reqC.requestId)
        advanceUntilIdle()
        assertEquals("This team is already full", vmE.worldRequestFeedback.value)

        // Feature 18 rule: Match already started rejection (MATCH_ALREADY_STARTED)
        backend.teams[reqA.teamId]!!.status = "IN_MATCH"
        vmE.joinWorldRequestInstant(reqA.requestId)
        advanceUntilIdle()
        assertEquals("Team match has already started", vmE.worldRequestFeedback.value)
        backend.teams[reqA.teamId]!!.status = "OPEN"

        // Feature 18 rule: Expired request rejection (REQUEST_EXPIRED) & swept from feed
        backend.nowEpochMs += 421_000L
        vmE.joinWorldRequestInstant(reqA.requestId)
        advanceUntilIdle()
        assertEquals("This World Request has expired", vmE.worldRequestFeedback.value)
        assertTrue(vmE.worldRequests.value.none { it.requestId == reqA.requestId })

        // Player B leaves team via UI button -> resets to SOLO cleanly & closes drawer
        composeRule.onNodeWithTag("world_requests_leave_team_button").assertIsDisplayed().performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()
        assertEquals(TeamMode.SOLO, vmB.teamMode.value)
        assertTrue(vmB.teamState.value.members.isEmpty())

        // Player A creates a fresh request (at new timestamp) and then cancels it cleanly
        vmA.createWorldRequest()
        advanceUntilIdle()
        assertTrue(vmA.teamState.value.hasActiveWorldRequest)
        vmA.cancelWorldRequest()
        advanceUntilIdle()
        assertFalse(vmA.teamState.value.hasActiveWorldRequest)

        // Feature 18 rule: World Requests & team joins never create friendships
        assertTrue(backend.friendshipsCreated.isEmpty())

        // Close drawer cleanly
        composeRule.onNodeWithTag("world_requests_close_button").performClick()
        composeRule.waitForIdle()
        assertFalse(vmB.worldRequestsPanelOpen.value)
        composeRule.onAllNodesWithTag("lobby_world_requests_panel").assertCountEquals(0)
    }
}
