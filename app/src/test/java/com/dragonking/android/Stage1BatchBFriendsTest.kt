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
import androidx.compose.ui.test.performTextInput
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.LeaderboardEntryViewModel
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.MainLobbyOverlay
import com.dragonking.android.ui.OtherPlayerProfileDialog
import com.dragonking.android.ui.PlayerProfilePage
import com.dragonking.android.ui.PlayerProfileStats
import com.dragonking.android.ui.TeamMode
import com.dragonking.android.ui.theme.DragonKingTheme
import com.dragonking.android.world.LevelRegistry
import java.util.UUID
import kotlin.math.abs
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
class Stage1BatchBFriendsTest {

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
        val accountLevel: Int,
        val totalClears: Int,
        val totalStars: Int,
        var likesCount: Int = 0
    )

    private data class SimRequest(
        val id: String,
        val senderId: String,
        val receiverId: String,
        var status: String = "PENDING"
    )

    private class FakeSocialBackend {
        val players = linkedMapOf(
            "user-a" to SimPlayer("user-a", "DK-ALPHA1", "DragonAlpha", 7, 12, 30, 0),
            "user-b" to SimPlayer("user-b", "DK-WYVER2", "SkyWyvern", 5, 8, 21, 0),
            "user-c" to SimPlayer("user-c", "DK-EMBER3", "EmberKnight", 4, 5, 14, 2)
        )
        val friendships = linkedSetOf<Pair<String, String>>()
        val requests = mutableListOf<SimRequest>()
        val likes = linkedSetOf<Pair<String, String>>() // (likerId, targetId)

        private fun canonicalPair(u1: String, u2: String): Pair<String, String> =
            if (u1 < u2) u1 to u2 else u2 to u1

        fun areFriends(u1: String, u2: String): Boolean = canonicalPair(u1, u2) in friendships

        private fun summaryJson(viewerId: String, target: SimPlayer): JSONObject {
            val incoming = requests.firstOrNull {
                it.senderId == target.userId && it.receiverId == viewerId && it.status == "PENDING"
            }
            val outgoing = requests.firstOrNull {
                it.senderId == viewerId && it.receiverId == target.userId && it.status == "PENDING"
            }
            return JSONObject().apply {
                put("user_id", target.userId)
                put("player_uid", target.playerUid)
                put("username", target.username)
                put("avatar_id", "default_dragon")
                put("frame_id", "default_frame")
                put("title_id", "title_novice")
                put("account_level", target.accountLevel)
                put("total_level_clears", target.totalClears)
                put("likes_count", target.likesCount)
                put("is_friend", areFriends(viewerId, target.userId))
                if (incoming != null) put("incoming_request_id", incoming.id) else put("incoming_request_id", JSONObject.NULL)
                if (outgoing != null) put("outgoing_request_id", outgoing.id) else put("outgoing_request_id", JSONObject.NULL)
            }
        }

        private fun listEnvelopeJson(viewerId: String, extra: Map<String, Any?> = emptyMap()): JSONObject {
            val friendsArr = JSONArray()
            friendships.forEach { (low, high) ->
                val otherId = when (viewerId) {
                    low -> high
                    high -> low
                    else -> null
                }
                if (otherId != null) {
                    players[otherId]?.let { friendsArr.put(summaryJson(viewerId, it)) }
                }
            }
            val incomingArr = JSONArray()
            requests.filter { it.receiverId == viewerId && it.status == "PENDING" }.forEach { req ->
                val sender = players[req.senderId] ?: return@forEach
                incomingArr.put(
                    JSONObject().apply {
                        put("request_id", req.id)
                        put("created_at", "2026-12-02T12:00:00Z")
                        put("sender", summaryJson(viewerId, sender))
                    }
                )
            }
            val outgoingArr = JSONArray()
            requests.filter { it.senderId == viewerId && it.status == "PENDING" }.forEach { req ->
                val receiver = players[req.receiverId] ?: return@forEach
                outgoingArr.put(
                    JSONObject().apply {
                        put("request_id", req.id)
                        put("created_at", "2026-12-02T12:00:00Z")
                        put("receiver", summaryJson(viewerId, receiver))
                    }
                )
            }
            return JSONObject().apply {
                put("friends", friendsArr)
                put("incoming_requests", incomingArr)
                put("outgoing_requests", outgoingArr)
                extra.forEach { (k, v) -> put(k, v) }
            }
        }

        fun buildOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val req = chain.request()
                    val path = req.url.encodedPath
                    val token = req.header("Authorization").orEmpty().removePrefix("Bearer ").trim()
                    val viewerId = when (token) {
                        "token-a" -> "user-a"
                        "token-b" -> "user-b"
                        "token-c" -> "user-c"
                        else -> "user-a"
                    }
                    val raw = req.body?.let { body ->
                        val buf = Buffer()
                        body.writeTo(buf)
                        buf.readUtf8()
                    }.orEmpty()
                    val body = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }

                    when {
                        path.endsWith("/auth/v1/health") ->
                            jsonResp(req, 200, JSONObject().put("ok", true))
                        path.endsWith("/auth/v1/user") ->
                            jsonResp(req, 200, JSONObject().put("id", viewerId))
                        path.endsWith("/functions/v1/social-friends") ->
                            handleSocialFriends(req, viewerId, body)
                        path.endsWith("/functions/v1/get-player-profile") ->
                            handleGetPlayerProfile(req, viewerId, body)
                        else ->
                            jsonResp(req, 200, JSONObject().put("ok", true))
                    }
                })
                .build()
        }

        private fun handleSocialFriends(req: okhttp3.Request, viewerId: String, body: JSONObject): Response {
            val action = body.optString("action").ifBlank {
                if (req.method.equals("GET", ignoreCase = true)) "LIST" else ""
            }.uppercase()
            return when (action) {
                "LIST" -> jsonResp(req, 200, listEnvelopeJson(viewerId))
                "SEARCH_PLAYERS" -> {
                    val q = body.optString("query").trim().lowercase()
                    val arr = JSONArray()
                    players.values
                        .filter { it.userId != viewerId }
                        .filter { q.isBlank() || it.username.lowercase().contains(q) || it.playerUid.lowercase().contains(q) }
                        .forEach { arr.put(summaryJson(viewerId, it)) }
                    jsonResp(req, 200, JSONObject().put("players", arr))
                }
                "SEND_REQUEST" -> {
                    val targetId = body.optString("target_user_id")
                    if (targetId == viewerId || targetId !in players) {
                        return jsonResp(req, 400, JSONObject().put("error", "INVALID_TARGET"))
                    }
                    if (areFriends(viewerId, targetId)) {
                        return jsonResp(req, 409, JSONObject().put("error", "ALREADY_FRIENDS"))
                    }
                    val reverse = requests.firstOrNull {
                        it.senderId == targetId && it.receiverId == viewerId && it.status == "PENDING"
                    }
                    if (reverse != null) {
                        reverse.status = "ACCEPTED"
                        friendships += canonicalPair(viewerId, targetId)
                        return jsonResp(req, 200, listEnvelopeJson(viewerId, mapOf("outcome" to "AUTO_ACCEPTED_REVERSE_REQUEST")))
                    }
                    val existing = requests.firstOrNull {
                        it.senderId == viewerId && it.receiverId == targetId && it.status == "PENDING"
                    }
                    if (existing != null) {
                        return jsonResp(req, 409, JSONObject().put("error", "FRIEND_REQUEST_ALREADY_SENT"))
                    }
                    val created = SimRequest("req-${UUID.randomUUID().toString().take(8)}", viewerId, targetId)
                    requests += created
                    jsonResp(
                        req,
                        200,
                        listEnvelopeJson(viewerId, mapOf("request_id" to created.id, "outcome" to "REQUEST_SENT"))
                    )
                }
                "RESPOND_REQUEST" -> {
                    val requestId = body.optString("request_id")
                    val decision = body.optString("decision").lowercase()
                    val existing = requests.firstOrNull { it.id == requestId && it.status == "PENDING" }
                        ?: return jsonResp(req, 404, JSONObject().put("error", "FRIEND_REQUEST_NOT_FOUND"))
                    if (decision == "accept") {
                        if (existing.receiverId != viewerId) {
                            return jsonResp(req, 403, JSONObject().put("error", "NOT_RECEIVER"))
                        }
                        existing.status = "ACCEPTED"
                        friendships += canonicalPair(existing.senderId, existing.receiverId)
                        jsonResp(req, 200, listEnvelopeJson(viewerId, mapOf("outcome" to "ACCEPTED")))
                    } else {
                        if (existing.receiverId != viewerId && existing.senderId != viewerId) {
                            return jsonResp(req, 403, JSONObject().put("error", "FORBIDDEN"))
                        }
                        existing.status = "REJECTED"
                        jsonResp(req, 200, listEnvelopeJson(viewerId, mapOf("outcome" to "REJECTED")))
                    }
                }
                "DELETE_FRIEND" -> {
                    val targetId = body.optString("target_user_id")
                    val removed = friendships.remove(canonicalPair(viewerId, targetId))
                    if (!removed) {
                        return jsonResp(req, 404, JSONObject().put("error", "NOT_FRIENDS"))
                    }
                    jsonResp(req, 200, listEnvelopeJson(viewerId, mapOf("outcome" to "FRIENDSHIP_DELETED")))
                }
                "LIKE_PROFILE" -> {
                    val targetId = body.optString("target_user_id")
                    val target = players[targetId]
                        ?: return jsonResp(req, 404, JSONObject().put("error", "PLAYER_NOT_FOUND"))
                    val pair = viewerId to targetId
                    val alreadyLiked = pair in likes
                    if (!alreadyLiked) {
                        likes += pair
                        target.likesCount += 1
                    }
                    jsonResp(
                        req,
                        200,
                        JSONObject().apply {
                            put("target_user_id", targetId)
                            put("already_liked", alreadyLiked)
                            put("likes_count", target.likesCount)
                        }
                    )
                }
                else -> jsonResp(req, 400, JSONObject().put("error", "UNKNOWN_ACTION"))
            }
        }

        private fun handleGetPlayerProfile(req: okhttp3.Request, viewerId: String, body: JSONObject): Response {
            val targetId = req.url.queryParameter("target_user_id")
                ?.takeIf { it.isNotBlank() }
                ?: body.optString("target_user_id")
            val target = players[targetId]
                ?: return jsonResp(req, 404, JSONObject().put("error", "PLAYER_NOT_FOUND"))
            val summary = summaryJson(viewerId, target)
            summary.put("bio", "Defender of the Dragon Citadel")
            summary.put("total_xp", target.accountLevel * 500L)
            summary.put("highest_unlocked_level", 4)
            summary.put("total_stars", target.totalStars)
            summary.put("equipped_character_id", "char_dragon_king")
            summary.put("equipped_cosmetic_id", JSONObject.NULL)
            summary.put("liked_by_me", (viewerId to targetId) in likes)
            return jsonResp(req, 200, JSONObject().put("player_profile", summary))
        }

        private fun jsonResp(req: okhttp3.Request, status: Int, body: JSONObject): Response =
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message(if (status < 400) "OK" else "Error")
                .body(body.toString().toResponseBody("application/json".toMediaType()))
                .build()
    }

    private suspend fun createSignedInVm(
        backend: FakeSocialBackend,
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
    fun batchB_endToEndFriendsFlow_sendAcceptRejectProfileLikeDelete_andTeamSeparation() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeSocialBackend()

        val vmA = createSignedInVm(backend, dispatcher, "user-a", "token-a")
        val vmB = createSignedInVm(backend, dispatcher, "user-b", "token-b")
        val vmC = createSignedInVm(backend, dispatcher, "user-c", "token-c")

        composeRule.setContent {
            DragonKingTheme {
                val screenMode by vmA.screenMode.collectAsState()
                val friendsOpen by vmA.friendsPanelOpen.collectAsState()
                val friends by vmA.friendsList.collectAsState()
                val incoming by vmA.incomingFriendRequests.collectAsState()
                val searchResults by vmA.socialSearchResults.collectAsState()
                val searchQuery by vmA.socialSearchQuery.collectAsState()
                val socialBusy by vmA.socialBusy.collectAsState()
                val feedback by vmA.socialFeedbackMessage.collectAsState()
                val inspected by vmA.inspectedPlayerProfile.collectAsState()
                val inspectedBusy by vmA.inspectedPlayerBusy.collectAsState()
                val teamMode by vmA.teamMode.collectAsState()
                val teamExpanded by vmA.teamPanelExpanded.collectAsState()
                val selectedLevelId by vmA.selectedLevelId.collectAsState()
                val unlocked by vmA.unlockedLevelIds.collectAsState()
                val stars by vmA.bestStarsByLevel.collectAsState()
                val allLevels = LevelRegistry.all
                val idx = allLevels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)

                when (screenMode) {
                    GameScreenMode.HOME -> MainLobbyOverlay(
                        selectedLevelNumber = idx + 1,
                        stageName = allLevels[idx].config.name,
                        bestStars = stars[selectedLevelId] ?: 0,
                        soundEnabled = true,
                        playerName = "DragonAlpha",
                        activePlaceholder = null,
                        onSelectPlaceholder = {},
                        onDismissPlaceholder = {},
                        onToggleSound = {},
                        onOpenProfile = { vmA.openProfile() },
                        onOpenModeSelection = {},
                        onStartGame = {},
                        selectedTeamMode = teamMode,
                        teamPanelExpanded = teamExpanded,
                        onToggleTeamPanel = { vmA.toggleTeamPanel() },
                        onSelectTeamMode = { vmA.selectTeamMode(it) },
                        friendsPanelOpen = friendsOpen,
                        friendsList = friends,
                        incomingFriendRequests = incoming,
                        socialSearchResults = searchResults,
                        socialSearchQuery = searchQuery,
                        socialBusy = socialBusy,
                        socialFeedbackMessage = feedback,
                        onOpenFriendsPanel = { vmA.openFriendsPanel() },
                        onCloseFriendsPanel = { vmA.closeFriendsPanel() },
                        onSocialSearchQueryChange = { vmA.updateSocialSearchQuery(it) },
                        onSocialSearchSubmit = { vmA.searchSocialPlayers(it) },
                        onAcceptFriendRequest = { vmA.acceptFriendRequest(it) },
                        onRejectFriendRequest = { vmA.rejectFriendRequest(it) },
                        onSendFriendRequest = { vmA.sendFriendRequest(it) },
                        onInspectPlayerProfile = { vmA.viewPlayerProfile(it) },
                        onClearSocialFeedback = { vmA.clearSocialFeedback() }
                    )
                    GameScreenMode.PROFILE -> PlayerProfilePage(
                        stats = PlayerProfileStats(playerId = "DK-ALPHA1", accountLevel = 7),
                        levels = allLevels,
                        unlockedLevelIds = unlocked,
                        selectedLevelId = selectedLevelId,
                        bestStarsByLevel = stars,
                        onClose = { vmA.closeProfile() },
                        playerName = "DragonAlpha",
                        achievements = vmA.effectiveAchievements(),
                        leaderboardEntries = listOf(
                            LeaderboardEntryViewModel(1, "user-b", "DK-WYVER2", "SkyWyvern", 2500L),
                            LeaderboardEntryViewModel(2, "user-a", "DK-ALPHA1", "DragonAlpha", 1800L)
                        ),
                        currentUserId = "user-a",
                        onInspectPlayerProfile = { vmA.viewPlayerProfile(it) }
                    )
                    else -> Unit
                }

                inspected?.let { prof ->
                    OtherPlayerProfileDialog(
                        profile = prof,
                        isBusy = inspectedBusy || socialBusy,
                        feedbackMessage = feedback,
                        onSendFriendRequest = { vmA.sendFriendRequest(it) },
                        onAcceptRequest = { vmA.acceptFriendRequest(it) },
                        onDeleteFriend = { vmA.deleteFriend(it) },
                        onLikePlayer = { vmA.likeInspectedPlayer(it) },
                        onDismiss = { vmA.dismissPlayerProfile() }
                    )
                }
            }
        }

        // Feature 13 rule check: Team mode selection never creates friendships
        vmA.selectTeamMode(TeamMode.SQUAD)
        vmA.selectTeamMode(TeamMode.DUO)
        assertTrue(backend.friendships.isEmpty())

        // Feature 8: Right-side Lobby Friends button opens scrollable Friends Panel
        val topBarBounds = composeRule.onNodeWithTag("lobby_settings_button").getUnclippedBoundsInRoot()
        val friendsBtnBounds = composeRule.onNodeWithTag("lobby_friends_button").getUnclippedBoundsInRoot()
        assertTrue("Friends button sits on the right side below top bar", friendsBtnBounds.top >= topBarBounds.bottom)

        composeRule.onNodeWithTag("lobby_friends_button").performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lobby_friends_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("friends_panel_scroll_area").assertIsDisplayed()

        // Search Player B -> tap card -> Feature 10: OtherPlayerProfileDialog offers ADD FRIEND
        composeRule.onNodeWithTag("search_players_input").performTextInput("SkyWyvern")
        composeRule.onNodeWithTag("search_players_button").performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search_player_card_user-b").assertIsDisplayed().performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("other_player_profile_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("other_player_username_text").assertTextContains("SkyWyvern")
        composeRule.onNodeWithTag("add_friend_button").assertIsDisplayed().performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        assertEquals(1, vmA.outgoingFriendRequests.value.size)
        composeRule.onNodeWithTag("profile_pending_friend_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("other_player_profile_close_button").performClick()
        composeRule.waitForIdle()

        // Also verify tapping Leaderboard player on ProfileScreen opens player details
        composeRule.onNodeWithTag("friends_panel_close_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lobby_profile_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_tab_achievements").performClick()
        composeRule.onNodeWithTag("profile_subtab_leaderboard").performClick()
        composeRule.onNodeWithTag("leaderboard_player_row_user-b").performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("other_player_profile_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("other_player_profile_close_button").performClick()
        composeRule.onNodeWithTag("profile_close_button").performClick()
        composeRule.waitForIdle()

        // Feature 11: Player C sends friend request to Player A -> Player A sees 16:9 card in horizontal carousel and REJECTS it
        vmC.sendFriendRequest("user-a")
        advanceUntilIdle()
        vmA.openFriendsPanel()
        advanceUntilIdle()
        composeRule.waitForIdle()

        val reqFromC = vmA.incomingFriendRequests.value.firstOrNull { it.sender.userId == "user-c" }
        assertNotNull("Incoming request from Player C must appear", reqFromC)
        val reqCId = reqFromC!!.requestId

        composeRule.onNodeWithTag("incoming_friend_requests_carousel").assertIsDisplayed()
        val cardBounds = composeRule.onNodeWithTag("incoming_request_card_$reqCId").getUnclippedBoundsInRoot()
        val cardRatio = (cardBounds.right - cardBounds.left).value / (cardBounds.bottom - cardBounds.top).value
        assertTrue(
            "Incoming request card must maintain 16:9 ratio (~1.777), was $cardRatio",
            abs(cardRatio - (16f / 9f)) <= 0.15f
        )

        composeRule.onNodeWithTag("reject_friend_request_btn_$reqCId").performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()
        assertFalse(backend.areFriends("user-a", "user-c"))
        assertTrue(vmA.incomingFriendRequests.value.none { it.requestId == reqCId })

        // Feature 11: Player B accepts Player A's request -> Canonical bilateral friendship (no duplicates)
        vmB.refreshFriendsData(includeSearch = false)
        advanceUntilIdle()
        val reqForB = vmB.incomingFriendRequests.value.firstOrNull { it.sender.userId == "user-a" }
        assertNotNull(reqForB)
        vmB.acceptFriendRequest(reqForB!!.requestId)
        advanceUntilIdle()

        vmA.refreshFriendsData(includeSearch = true)
        advanceUntilIdle()
        composeRule.waitForIdle()

        assertEquals(1, vmA.friendsList.value.size)
        assertEquals("user-b", vmA.friendsList.value.first().userId)
        assertEquals(1, vmB.friendsList.value.size)
        assertEquals("user-a", vmB.friendsList.value.first().userId)
        assertEquals(1, backend.friendships.size)

        // Feature 12: View Friend Profile -> LIKE once (1-like-per-user rule) -> DELETE FRIEND removes for both
        composeRule.onNodeWithTag("friend_card_user-b").assertIsDisplayed().performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("other_player_profile_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("other_player_likes_count").assertIsDisplayed()
        composeRule.onNodeWithTag("other_player_likes_count").assertTextContains("0", substring = true)

        // First like increments 0 -> 1
        composeRule.onNodeWithTag("like_player_profile_button").performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()
        assertEquals(1, backend.players["user-b"]?.likesCount)
        assertTrue(vmA.inspectedPlayerProfile.value?.likedByMe == true)
        composeRule.onNodeWithTag("other_player_likes_count").assertTextContains("1", substring = true)
        composeRule.onNodeWithText("LIKED").assertIsDisplayed()

        // Second like click does NOT increment past 1 (enforced both UI & server)
        composeRule.onNodeWithTag("like_player_profile_button").performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()
        assertEquals(1, backend.players["user-b"]?.likesCount)

        // Feature 13: DELETE FRIEND removes friendship bilaterally on both Player A & Player B
        composeRule.onNodeWithTag("delete_friend_button").assertIsDisplayed().performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        assertFalse(backend.areFriends("user-a", "user-b"))
        assertTrue(vmA.friendsList.value.isEmpty())
        vmB.refreshFriendsData(includeSearch = false)
        advanceUntilIdle()
        assertTrue(vmB.friendsList.value.isEmpty())
        assertNull(vmA.inspectedPlayerProfile.value?.takeIf { it.isFriend })
        composeRule.onNodeWithTag("add_friend_button").assertIsDisplayed()

        // Close inspected profile & friends panel cleanly
        composeRule.onNodeWithTag("other_player_profile_close_button").performClick()
        composeRule.onNodeWithTag("friends_panel_close_button").performClick()
        composeRule.waitForIdle()
        assertFalse(vmA.friendsPanelOpen.value)
        composeRule.onAllNodesWithTag("lobby_friends_panel").assertCountEquals(0)
    }
}
