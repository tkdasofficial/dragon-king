package com.dragonking.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
import com.dragonking.android.backend.TeamMemberInfo
import com.dragonking.android.backend.PlayerTeamState
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.ui.TeamMode
import com.dragonking.android.backend.VoiceAudioRoute
import com.dragonking.android.backend.VoiceAudioRouter
import com.dragonking.android.backend.VoiceConnectionStatus
import com.dragonking.android.backend.VoiceIceServer
import com.dragonking.android.backend.VoiceParticipantSnapshot
import com.dragonking.android.backend.VoiceRoomSnapshot
import com.dragonking.android.backend.VoiceTransport
import com.dragonking.android.core.HudSnapshot
import com.dragonking.android.network.MultiplayerEndpointConfig
import com.dragonking.android.network.NetworkStateSnapshot
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.MainLobbyOverlay
import com.dragonking.android.ui.TeamAudioControlPanel
import com.dragonking.android.ui.TopHudBar
import com.dragonking.android.ui.theme.DragonKingTheme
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentHashMap

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h400dp-land")
class Stage4BatchCVoiceChatTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testCfg = SupabaseRuntimeConfig(
        url = "https://mockproj.supabase.co",
        anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
        googleWebClientId = "test-client-id"
    )

    companion object {
        private const val UID_A = "30000000-0000-4000-8000-000000000001"
        private const val UID_B = "30000000-0000-4000-8000-000000000002"
        private const val UID_C = "30000000-0000-4000-8000-000000000003"
        private const val OUTSIDER_UID = "30000000-0000-4000-8000-000000000099"
        private const val TEAM_ID = "77777777-0000-4000-8000-000000000001"
        private const val MATCH_ID = "88888888-0000-4000-8000-000000000001"
        private const val ROOM_ID = "99999999-0000-4000-8000-000000000001"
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

    private class FakeVoiceAudioRouter : VoiceAudioRouter {
        val configuredRoutes = mutableListOf<VoiceAudioRoute>()
        var currentRoute: VoiceAudioRoute = VoiceAudioRoute.SPEAKER
        var releaseCount: Int = 0

        override fun configureForVoiceCall(requestedRoute: VoiceAudioRoute): VoiceAudioRoute {
            currentRoute = requestedRoute
            configuredRoutes += requestedRoute
            return requestedRoute
        }

        override fun releaseToNormalAudio() {
            releaseCount++
        }
    }

    private class FakeVoiceTransport : VoiceTransport {
        var initialized = false
        var initCount = 0
        var shutdownCount = 0
        var micActive = false
        val peers = mutableSetOf<String>()
        private val inboundMuted = ConcurrentHashMap.newKeySet<String>()
        private val outboundMuted = ConcurrentHashMap.newKeySet<String>()
        val incomingSignalsHandled = mutableListOf<Triple<String, String, JSONObject>>()
        private var onPeerConnChanged: ((String, VoiceConnectionStatus) -> Unit)? = null
        private var onRemoteAudio: ((String, Boolean) -> Unit)? = null

        override fun initialize(
            myUserId: String,
            iceServers: List<VoiceIceServer>,
            onSignalOutgoing: (targetUserId: String, signalType: String, payload: JSONObject) -> Unit,
            onPeerConnectionChanged: (peerUserId: String, state: VoiceConnectionStatus) -> Unit,
            onRemoteAudioActivity: (peerUserId: String, active: Boolean) -> Unit
        ): Boolean {
            initialized = true
            initCount++
            this.onPeerConnChanged = onPeerConnectionChanged
            this.onRemoteAudio = onRemoteAudioActivity
            return true
        }

        override fun ensurePeerConnection(peerUserId: String, initiateOffer: Boolean) {
            if (peers.add(peerUserId)) {
                onPeerConnChanged?.invoke(peerUserId, VoiceConnectionStatus.CONNECTED)
            }
        }

        override fun removePeerConnection(peerUserId: String) {
            peers.remove(peerUserId)
            inboundMuted.remove(peerUserId)
            outboundMuted.remove(peerUserId)
            onPeerConnChanged?.invoke(peerUserId, VoiceConnectionStatus.DISCONNECTED)
        }

        override fun handleIncomingSignal(senderUserId: String, signalType: String, payload: JSONObject) {
            incomingSignalsHandled += Triple(senderUserId, signalType, payload)
            if (signalType.equals("BYE", ignoreCase = true)) {
                removePeerConnection(senderUserId)
            }
        }

        override fun setLocalMicEnabled(enabled: Boolean) {
            micActive = enabled
        }

        override fun setPeerBidirectionalMute(peerUserId: String, muted: Boolean) {
            if (muted) {
                inboundMuted.add(peerUserId)
                outboundMuted.add(peerUserId)
                onRemoteAudio?.invoke(peerUserId, false)
            } else {
                inboundMuted.remove(peerUserId)
                outboundMuted.remove(peerUserId)
            }
        }

        override fun isPeerInboundMuted(peerUserId: String): Boolean = peerUserId in inboundMuted

        override fun isPeerOutboundMuted(peerUserId: String): Boolean =
            !micActive || peerUserId in outboundMuted

        override fun connectedPeerIds(): Set<String> = peers.toSet()

        override fun shutdown() {
            shutdownCount++
            initialized = false
            micActive = false
            peers.clear()
            inboundMuted.clear()
            outboundMuted.clear()
        }
    }

    private data class SimVoiceMember(
        val userId: String,
        val playerUid: String,
        val username: String,
        val playerNumber: Int,
        var micEnabled: Boolean = false,
        var connectionState: String = "MUTED",
        var isSpeaking: Boolean = false,
        var audioRoute: String = "SPEAKER",
        var leftRoom: Boolean = false
    )

    private data class SimSignal(
        val id: Long,
        val senderUserId: String,
        val targetUserId: String,
        val signalType: String,
        val payloadJson: JSONObject,
        var consumed: Boolean = false
    )

    private class FakeBatchCVoiceServer {
        var roomScope: String = "SQUAD"
        var ensureRoomCalls = 0
        var leaveRoomCalls = 0
        var setMicCalls = 0
        var setPairwiseMuteCalls = 0
        var leaveMatchCalls = 0
        val sentSignals = mutableListOf<SimSignal>()
        private var nextSignalId = 1L

        val members = mutableListOf(
            SimVoiceMember(UID_A, "DK-A1", "DragonOne", 1),
            SimVoiceMember(UID_B, "DK-B2", "MateBeta", 2, micEnabled = true, connectionState = "CONNECTED", isSpeaking = true),
            SimVoiceMember(UID_C, "DK-C3", "MateGamma", 3, micEnabled = true, connectionState = "CONNECTED", isSpeaking = true)
        )

        val pairwiseMutes = mutableMapOf<Pair<String, String>, Pair<Boolean, String>>()

        fun queueIncomingSignalFor(senderId: String, targetId: String, type: String, payload: JSONObject) {
            sentSignals += SimSignal(
                id = nextSignalId++,
                senderUserId = senderId,
                targetUserId = targetId,
                signalType = type,
                payloadJson = payload
            )
        }

        fun handleFunction(fnName: String, body: JSONObject, callerId: String): Pair<Int, JSONObject> {
            val action = body.optString("action")
            return when (fnName) {
                "voice-signaling" -> handleVoice(action, body, callerId)
                "team-world-requests" -> handleWorldRequests(action, body)
                "match-lifecycle" -> when (action) {
                    "EXPLICIT_LEAVE", "LEAVE_MATCH" -> {
                        leaveMatchCalls++
                        200 to JSONObject()
                            .put("ok", true)
                            .put("explicit_leave", true)
                            .put("reconnect_allowed", false)
                    }
                    "FETCH_LIFECYCLE_STATE" -> 200 to JSONObject().put("lifecycle_state", buildLifecycleJson())
                    else -> 200 to JSONObject().put("ok", true)
                }
                else -> 404 to errorObj("UNKNOWN_FN", fnName)
            }
        }

        private fun handleWorldRequests(action: String, body: JSONObject): Pair<Int, JSONObject> {
            if (action == "SET_TEAM_MODE") {
                val requested = body.optString("team_mode", roomScope).trim().uppercase()
                if (requested in listOf("SOLO", "DUO", "SQUAD")) {
                    roomScope = requested
                }
            }
            val emptyTeam = JSONObject()
                .put("team_id", JSONObject.NULL)
                .put("team_mode", "SOLO")
                .put("max_capacity", 1)
                .put("status", "OPEN")
                .put("leader_id", "")
                .put("members", JSONArray())
            val activeTeam = JSONObject()
                .put("team_id", TEAM_ID)
                .put("team_mode", roomScope)
                .put("max_capacity", if (roomScope == "DUO") 2 else 4)
                .put("status", "OPEN")
                .put("leader_id", UID_A)
                .put("has_active_world_request", action == "CREATE_WORLD_REQUEST")
                .put(
                    "members",
                    JSONArray().put(
                        JSONObject()
                            .put("user_id", UID_A)
                            .put("player_uid", "DK-A1")
                            .put("username", "DragonOne")
                            .put("role", "LEADER")
                    )
                )
            return when (action) {
                "LEAVE_TEAM" -> 200 to JSONObject()
                    .put("team_state", emptyTeam)
                    .put("world_requests", JSONArray())
                    .put("ttl_seconds", 300)
                else -> 200 to JSONObject()
                    .put("team_state", activeTeam)
                    .put("world_requests", JSONArray())
                    .put("ttl_seconds", 300)
            }
        }

        private fun handleVoice(action: String, body: JSONObject, callerId: String): Pair<Int, JSONObject> {
            if (roomScope == "SOLO" && action == "ENSURE_VOICE_ROOM") {
                return 409 to errorObj("VOICE_TEAM_MODE_ONLY", "Team voice chat is only available in Duo and Squad modes.")
            }
            if (members.none { it.userId == callerId }) {
                return 403 to errorObj("VOICE_TEAM_ISOLATION_VIOLATION", "You do not belong to this active team voice room.")
            }

            return when (action) {
                "ENSURE_VOICE_ROOM" -> {
                    ensureRoomCalls++
                    val micEnabled = body.optBoolean("mic_enabled", false)
                    members.firstOrNull { it.userId == callerId }?.let { me ->
                        me.leftRoom = false
                        me.micEnabled = micEnabled
                        me.connectionState = if (micEnabled) "CONNECTED" else "MUTED"
                        me.isSpeaking = micEnabled
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("room_id", ROOM_ID)
                        .put("voice_room", buildVoiceRoomJson(callerId))
                }
                "GET_VOICE_ROOM" -> {
                    200 to JSONObject().put("voice_room", buildVoiceRoomJson(callerId))
                }
                "SET_MIC_STATE" -> {
                    setMicCalls++
                    val micEnabled = body.optBoolean("mic_enabled", false)
                    val route = body.optString("audio_route", "SPEAKER")
                    members.firstOrNull { it.userId == callerId }?.let { me ->
                        me.micEnabled = micEnabled
                        me.connectionState = if (micEnabled) "CONNECTED" else "MUTED"
                        me.isSpeaking = micEnabled && body.optBoolean("is_speaking", micEnabled)
                        me.audioRoute = route
                    }
                    200 to JSONObject().put("ok", true).put("voice_room", buildVoiceRoomJson(callerId))
                }
                "SET_PAIRWISE_MUTE" -> {
                    setPairwiseMuteCalls++
                    val peerId = body.optString("peer_user_id")
                    val muted = body.optBoolean("muted", true)
                    if (members.none { it.userId == peerId }) {
                        return 403 to errorObj("VOICE_TEAM_ISOLATION_VIOLATION", "Target is not in team.")
                    }
                    val key = if (callerId < peerId) callerId to peerId else peerId to callerId
                    pairwiseMutes[key] = muted to callerId
                    queueIncomingSignalFor(
                        senderId = callerId,
                        targetId = peerId,
                        type = "MUTE_SYNC",
                        payload = JSONObject().put("muted", muted).put("bidirectional", true)
                    )
                    200 to JSONObject()
                        .put("ok", true)
                        .put("muted", muted)
                        .put("voice_room", buildVoiceRoomJson(callerId))
                }
                "SEND_SIGNAL" -> {
                    val targetId = body.optString("target_user_id")
                    val sigType = body.optString("signal_type")
                    if (members.none { it.userId == targetId }) {
                        return 403 to errorObj("VOICE_TEAM_ISOLATION_VIOLATION", "Target player is not in your team voice room")
                    }
                    val sig = SimSignal(
                        id = nextSignalId++,
                        senderUserId = callerId,
                        targetUserId = targetId,
                        signalType = sigType,
                        payloadJson = body.optJSONObject("payload") ?: JSONObject()
                    )
                    sentSignals += sig
                    200 to JSONObject().put("ok", true).put("signal_id", sig.id)
                }
                "POLL_SIGNALS" -> {
                    val arr = JSONArray()
                    for (sig in sentSignals) {
                        if (sig.targetUserId == callerId && !sig.consumed) {
                            sig.consumed = true
                            arr.put(
                                JSONObject()
                                    .put("id", sig.id)
                                    .put("sender_user_id", sig.senderUserId)
                                    .put("signal_type", sig.signalType)
                                    .put("payload_json", sig.payloadJson)
                                    .put("created_at", "2026-12-03T00:00:00Z")
                            )
                        }
                    }
                    200 to JSONObject().put("ok", true).put("signals", arr)
                }
                "LEAVE_VOICE_ROOM" -> {
                    leaveRoomCalls++
                    members.firstOrNull { it.userId == callerId }?.let { me ->
                        me.micEnabled = false
                        me.connectionState = "DISCONNECTED"
                        me.isSpeaking = false
                        me.leftRoom = true
                    }
                    200 to JSONObject().put("ok", true).put("room_id", ROOM_ID)
                }
                else -> 400 to errorObj("UNSUPPORTED_ACTION", action)
            }
        }

        fun buildVoiceRoomJson(viewerUserId: String): JSONObject {
            val arr = JSONArray()
            for (m in members.filter { !it.leftRoom }) {
                val key = if (viewerUserId < m.userId) viewerUserId to m.userId else m.userId to viewerUserId
                val muteInfo = if (m.userId == viewerUserId) null else pairwiseMutes[key]
                arr.put(
                    JSONObject()
                        .put("user_id", m.userId)
                        .put("player_uid", m.playerUid)
                        .put("username", m.username)
                        .put("player_number", m.playerNumber)
                        .put("mic_enabled", m.micEnabled)
                        .put("connection_state", m.connectionState)
                        .put("is_speaking", m.isSpeaking)
                        .put("audio_route", m.audioRoute)
                        .put("pairwise_muted", muteInfo?.first == true)
                        .put("pairwise_muted_by_user_id", if (muteInfo?.first == true) muteInfo.second else JSONObject.NULL)
                )
            }
            return JSONObject()
                .put("room_id", ROOM_ID)
                .put("match_id", MATCH_ID)
                .put("team_id", TEAM_ID)
                .put("room_scope", roomScope)
                .put("status", "ACTIVE")
                .put("participants", arr)
                .put(
                    "ice_config",
                    JSONObject()
                        .put("turn_configured", false)
                        .put("ice_servers", JSONArray().put(JSONObject().put("urls", JSONArray().put("stun:stun.l.google.com:19302"))))
                )
        }

        private fun buildLifecycleJson(): JSONObject {
            val arr = JSONArray()
            for (m in members) {
                arr.put(
                    JSONObject()
                        .put("user_id", m.userId)
                        .put("player_uid", m.playerUid)
                        .put("username", m.username)
                        .put("role", if (m.playerNumber == 1) "LEADER" else "MEMBER")
                        .put("player_number", m.playerNumber)
                        .put("connection_status", "CONNECTED")
                        .put("hearts_remaining", 3)
                        .put("max_hearts", 3)
                        .put("life_state", "ALIVE")
                        .put("explicit_leave", false)
                        .put("reconnect_allowed", true)
                        .put("pos_x", 200.0)
                        .put("pos_y", 140.0)
                )
            }
            return JSONObject()
                .put("match_id", MATCH_ID)
                .put("team_id", TEAM_ID)
                .put("leader_id", UID_A)
                .put("team_mode", roomScope)
                .put("level_id", "level-1")
                .put("level_number", 1)
                .put("status", "ACTIVE")
                .put("round_status", "ACTIVE")
                .put("server_tick", 10L)
                .put("participants", arr)
        }

        private fun errorObj(code: String, message: String): JSONObject =
            JSONObject().put("error", JSONObject().put("code", code).put("message", message))
    }

    private suspend fun createCoordinator(
        server: FakeBatchCVoiceServer,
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
        server: FakeBatchCVoiceServer = FakeBatchCVoiceServer(),
        router: FakeVoiceAudioRouter = FakeVoiceAudioRouter(),
        transport: FakeVoiceTransport = FakeVoiceTransport(),
        userId: String = UID_A
    ): Triple<GameViewModel, FakeVoiceAudioRouter, FakeVoiceTransport> {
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
            activeMatchRecoveryStoreOverride = ActiveMatchRecoveryStore(null),
            voiceAudioRouterOverride = router,
            voiceTransportOverride = transport
        )
        return Triple(vm, router, transport)
    }

    private fun squadMatchAssignment(): CoopMatchAssignment = CoopMatchAssignment(
        matchId = MATCH_ID,
        teamId = TEAM_ID,
        leaderId = UID_A,
        levelId = "level-1",
        levelNumber = 1,
        teamMode = "SQUAD",
        status = "ACTIVE"
    )

    private fun squadLifecycle(): MatchLifecycleSnapshot = MatchLifecycleSnapshot(
        matchId = MATCH_ID,
        teamId = TEAM_ID,
        leaderId = UID_A,
        teamMode = "SQUAD",
        levelId = "level-1",
        levelNumber = 1,
        status = "ACTIVE",
        roundStatus = "ACTIVE",
        serverTick = 10L,
        participants = listOf(
            MatchParticipantLifecycle(
                userId = UID_A,
                playerUid = "DK-A1",
                username = "DragonOne",
                role = "LEADER",
                playerNumber = 1,
                connectionStatus = MatchParticipantConnectionState.CONNECTED,
                heartsRemaining = 3,
                maxHearts = 3,
                lifeState = MatchParticipantLifeState.ALIVE
            ),
            MatchParticipantLifecycle(
                userId = UID_B,
                playerUid = "DK-B2",
                username = "MateBeta",
                role = "MEMBER",
                playerNumber = 2,
                connectionStatus = MatchParticipantConnectionState.CONNECTED,
                heartsRemaining = 3,
                maxHearts = 3,
                lifeState = MatchParticipantLifeState.ALIVE
            ),
            MatchParticipantLifecycle(
                userId = UID_C,
                playerUid = "DK-C3",
                username = "MateGamma",
                role = "MEMBER",
                playerNumber = 3,
                connectionStatus = MatchParticipantConnectionState.CONNECTED,
                heartsRemaining = 3,
                maxHearts = 3,
                lifeState = MatchParticipantLifeState.ALIVE
            )
        )
    )

    @Test
    fun feature34_soloModeExcludesVoiceAndOutsiderRejected() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server = FakeBatchCVoiceServer().apply { roomScope = "SOLO" }
        val (vm, _, transport) = createViewModel(dispatcher, server)
        try {
            // Default mode is SOLO -> voice is excluded
            assertFalse(vm.isTeamVoiceEligibleForCurrentMode())
            vm.toggleTeamVoiceMic(hasRecordPermission = true)
            runCurrent()
            assertFalse(vm.voicePreferredMicEnabled.value)
            assertNull(vm.voiceRoomSnapshot.value)
            assertEquals(0, server.ensureRoomCalls)

            // Switching to DUO and forming a Duo team enables Lobby/Match voice; switching back to SOLO cleans up cleanly
            server.roomScope = "DUO"
            vm.selectTeamMode(TeamMode.DUO)
            vm.createWorldRequest()
            runCurrent()
            assertTrue(vm.isTeamVoiceEligibleForCurrentMode())
            vm.toggleTeamVoiceMic(hasRecordPermission = true)
            runCurrent()
            assertTrue(vm.voicePreferredMicEnabled.value)
            assertNotNull(vm.voiceRoomSnapshot.value)
            assertTrue(transport.initialized)

            vm.selectTeamMode(TeamMode.SOLO)
            runCurrent()
            assertFalse(vm.isTeamVoiceEligibleForCurrentMode())
            assertNull(vm.voiceRoomSnapshot.value)
            assertEquals(VoiceConnectionStatus.DISCONNECTED, vm.voiceConnectionStatus.value)
            assertTrue(transport.shutdownCount >= 1)

            // Non-team outsider is strictly rejected with VOICE_TEAM_ISOLATION_VIOLATION on an active DUO room
            server.roomScope = "DUO"
            val outsiderCoord = createCoordinator(server, dispatcher, OUTSIDER_UID)
            val outsiderRes = outsiderCoord.ensureVoiceRoom(MATCH_ID, TEAM_ID, micEnabled = true)
            assertTrue(outsiderRes is BackendResult.Error)
            assertEquals("VOICE_TEAM_ISOLATION_VIOLATION", (outsiderRes as BackendResult.Error).code)
        } finally {
            vm.release()
        }
    }

    @Test
    fun feature35a_lobbyMicToggleHonorsPermissionAndPreservesPreferenceIntoMatch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server = FakeBatchCVoiceServer()
        val (vm, _, transport) = createViewModel(dispatcher, server)
        vm.selectTeamMode(TeamMode.SQUAD)
        vm.createWorldRequest()
        runCurrent()

        // 1. Permission denied: mic stays OFF and honest feedback shown
        vm.toggleTeamVoiceMic(hasRecordPermission = false)
        runCurrent()
        assertFalse(vm.voicePreferredMicEnabled.value)
        assertNotNull(vm.voicePermissionFeedback.value)

        // 2. Permission granted: lobby toggle enables mic and syncs to team room
        vm.toggleTeamVoiceMic(hasRecordPermission = true)
        runCurrent()
        assertTrue(vm.voicePreferredMicEnabled.value)
        assertNull(vm.voicePermissionFeedback.value)
        assertTrue(transport.micActive)

        // 3. Preference persists cleanly when match starts
        vm.enterMultiplayerMatchSession(squadMatchAssignment(), squadLifecycle())
        runCurrent()
        assertTrue(vm.voicePreferredMicEnabled.value)
        assertEquals(VoiceConnectionStatus.CONNECTED, vm.voiceConnectionStatus.value)
        assertTrue(transport.micActive)
        vm.release()
    }

    @Test
    fun feature35b_lobbyMicButtonRenderedOnlyInDuoAndSquadModes() {
        var uiMode by mutableStateOf(TeamMode.SOLO)
        var micOn by mutableStateOf(true)
        composeRule.setContent {
            DragonKingTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (uiMode == TeamMode.DUO || uiMode == TeamMode.SQUAD) {
                        com.dragonking.android.ui.LobbyVoiceMicButton(
                            micEnabled = micOn,
                            connectionStatus = if (micOn) VoiceConnectionStatus.CONNECTED else VoiceConnectionStatus.MUTED,
                            isSpeaking = micOn,
                            onClick = { micOn = !micOn }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("lobby_voice_mic_button").fetchSemanticsNodes().size)

        composeRule.runOnUiThread { uiMode = TeamMode.DUO }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lobby_voice_mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("lobby_voice_mic_status_text", useUnmergedTree = true)
            .assertTextContains("MIC ON", substring = true)

        composeRule.onNodeWithTag("lobby_voice_mic_button").performClick()
        composeRule.waitForIdle()
        assertFalse(micOn)
        composeRule.onNodeWithTag("lobby_voice_mic_status_text", useUnmergedTree = true)
            .assertTextContains("MIC OFF", substring = true)
    }

    @Test
    fun feature36And37_gameplayHudButtonsAndTeamAudioPanelDisplayPlayersByNumber() {
        var micOn by mutableStateOf(true)
        var panelOpen by mutableStateOf(false)
        val room = VoiceRoomSnapshot(
            roomId = ROOM_ID,
            matchId = MATCH_ID,
            teamId = TEAM_ID,
            roomScope = "SQUAD",
            status = "ACTIVE",
            participants = listOf(
                VoiceParticipantSnapshot(UID_A, "DK-A1", "DragonOne", 1, true, VoiceConnectionStatus.CONNECTED, true),
                VoiceParticipantSnapshot(UID_B, "DK-B2", "MateBeta", 2, true, VoiceConnectionStatus.CONNECTED, true),
                VoiceParticipantSnapshot(UID_C, "DK-C3", "MateGamma", 3, false, VoiceConnectionStatus.MUTED, false)
            )
        )

        composeRule.setContent {
            DragonKingTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    TopHudBar(
                        hud = HudSnapshot(hp = 3, maxHp = 3),
                        networkState = NetworkStateSnapshot(),
                        pauseTransform = HudElementTransform(),
                        pauseAreaWidth = androidx.compose.ui.unit.Dp(800f),
                        pauseAreaHeight = androidx.compose.ui.unit.Dp(400f),
                        onPauseClick = {},
                        showVoiceHudControls = true,
                        voiceMicEnabled = micOn,
                        voiceConnectionStatus = if (micOn) VoiceConnectionStatus.CONNECTED else VoiceConnectionStatus.MUTED,
                        voiceLocalSpeaking = micOn,
                        voiceTeammateSpeaking = true,
                        voiceTeamAudioPanelOpen = panelOpen,
                        onToggleVoiceMic = { micOn = !micOn },
                        onToggleTeamAudioPanel = { panelOpen = !panelOpen }
                    )
                    if (panelOpen) {
                        TeamAudioControlPanel(
                            currentUserId = UID_A,
                            voiceRoom = room,
                            localMicEnabled = micOn,
                            connectionStatus = if (micOn) VoiceConnectionStatus.CONNECTED else VoiceConnectionStatus.MUTED,
                            audioRoute = VoiceAudioRoute.SPEAKER,
                            activeSpeakingUserIds = setOf(UID_A, UID_B),
                            feedbackMessage = null,
                            onToggleOwnMic = { micOn = !micOn },
                            onTogglePeerMute = {},
                            onSelectAudioRoute = {},
                            onClose = { panelOpen = false }
                        )
                    }
                }
            }
        }

        // Dedicated mic button and separate Team Audio button on HUD
        composeRule.onNodeWithTag("gameplay_voice_mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("gameplay_team_audio_button").assertIsDisplayed()

        // Toggling own mic does not open Team Audio panel
        composeRule.onNodeWithTag("gameplay_voice_mic_button").performClick()
        composeRule.waitForIdle()
        assertFalse(micOn)
        assertFalse(panelOpen)

        // Opening Team Audio panel lists players P1..P3 with status and speaking cues
        composeRule.onNodeWithTag("gameplay_team_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("team_audio_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_peer_number_p1").assertTextContains("P1")
        composeRule.onNodeWithTag("voice_peer_number_p2").assertTextContains("P2")
        composeRule.onNodeWithTag("voice_peer_number_p3").assertTextContains("P3")
        composeRule.onNodeWithTag("voice_peer_status_p2").assertTextContains("Connected")
        composeRule.onNodeWithTag("voice_peer_status_p3").assertTextContains("Muted")
        composeRule.onNodeWithTag("voice_peer_speaking_p2").assertIsDisplayed()
    }

    @Test
    fun feature38_pairwiseBidirectionalMuteIsolatesAAndBWithoutAffectingC() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server = FakeBatchCVoiceServer()
        val (vm, _, transport) = createViewModel(dispatcher, server, userId = UID_A)

        vm.selectTeamMode(TeamMode.SQUAD)
        vm.enterMultiplayerMatchSession(squadMatchAssignment(), squadLifecycle())
        vm.toggleTeamVoiceMic(hasRecordPermission = true)
        runCurrent()

        // Initially neither B nor C is muted
        assertFalse(transport.isPeerInboundMuted(UID_B))
        assertFalse(transport.isPeerOutboundMuted(UID_B))
        assertFalse(transport.isPeerInboundMuted(UID_C))
        assertFalse(transport.isPeerOutboundMuted(UID_C))

        // Pairwise mute B -> A & B cannot hear/speak to each other, C remains unaffected
        vm.toggleVoicePeerPairwiseMute(UID_B)
        runCurrent()

        assertTrue(transport.isPeerInboundMuted(UID_B))
        assertTrue(transport.isPeerOutboundMuted(UID_B))
        assertFalse(transport.isPeerInboundMuted(UID_C))
        assertFalse(transport.isPeerOutboundMuted(UID_C))
        assertEquals(1, server.setPairwiseMuteCalls)
        assertTrue(server.sentSignals.any { it.targetUserId == UID_B && it.signalType == "MUTE_SYNC" })

        val snapshotB = vm.voiceRoomSnapshot.value?.participants?.firstOrNull { it.userId == UID_B }
        val snapshotC = vm.voiceRoomSnapshot.value?.participants?.firstOrNull { it.userId == UID_C }
        assertTrue(snapshotB?.pairwiseMuted == true)
        assertFalse(snapshotC?.pairwiseMuted == true)
        assertFalse(UID_B in vm.voiceSpeakingUserIds.value)
        assertTrue(UID_C in vm.voiceSpeakingUserIds.value)

        // Unmuting B restores bidirectional communication with B
        vm.toggleVoicePeerPairwiseMute(UID_B)
        runCurrent()
        assertFalse(transport.isPeerInboundMuted(UID_B))
        assertFalse(transport.isPeerOutboundMuted(UID_B))
        vm.release()
    }

    @Test
    fun feature39_audioRoutingAndCleanSessionTeardown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server = FakeBatchCVoiceServer()
        val (vm, router, transport) = createViewModel(dispatcher, server, userId = UID_A)

        vm.selectTeamMode(TeamMode.SQUAD)
        vm.enterMultiplayerMatchSession(squadMatchAssignment(), squadLifecycle())
        vm.toggleTeamVoiceMic(hasRecordPermission = true)
        runCurrent()

        assertEquals(VoiceAudioRoute.SPEAKER, vm.voiceAudioRoute.value)
        vm.setVoiceAudioRoute(VoiceAudioRoute.EARPIECE)
        runCurrent()
        assertEquals(VoiceAudioRoute.EARPIECE, vm.voiceAudioRoute.value)

        vm.setVoiceAudioRoute(VoiceAudioRoute.BLUETOOTH)
        runCurrent()
        assertEquals(VoiceAudioRoute.BLUETOOTH, vm.voiceAudioRoute.value)
        assertTrue(router.configuredRoutes.containsAll(listOf(VoiceAudioRoute.SPEAKER, VoiceAudioRoute.EARPIECE, VoiceAudioRoute.BLUETOOTH)))

        // Leaving match cleans up voice session, closes WebRTC transport, resets AudioManager, notifies server
        vm.confirmLeaveMultiplayerMatch()
        runCurrent()

        assertEquals(VoiceConnectionStatus.DISCONNECTED, vm.voiceConnectionStatus.value)
        assertNull(vm.voiceRoomSnapshot.value)
        assertTrue(vm.voiceSpeakingUserIds.value.isEmpty())
        assertTrue(transport.shutdownCount >= 1)
        assertTrue(router.releaseCount >= 1)
        assertTrue(server.leaveRoomCalls >= 1)
        assertTrue(server.sentSignals.any { it.signalType == "BYE" })
        assertEquals(1, server.leaveMatchCalls)
        vm.release()
    }
}
