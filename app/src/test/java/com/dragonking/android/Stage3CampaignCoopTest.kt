package com.dragonking.android

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendResult
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.network.MultiplayerEndpoint
import com.dragonking.android.network.MultiplayerEndpointConfig
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.MainLobbyOverlay
import com.dragonking.android.ui.ModeSelectionPage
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
class Stage3CampaignCoopTest {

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
        private const val UID_C = "10000000-0000-4000-8000-000000000003"
        private const val UID_D = "10000000-0000-4000-8000-000000000004"
        private const val UID_E = "10000000-0000-4000-8000-000000000005"
    }

    @After
    fun tearDown() {
        SupabaseConfig.setOverrideForTests(null)
        MultiplayerEndpointConfig.setOverrideForTests(null)
    }

    private data class SimPlayer(
        val userId: String,
        val playerUid: String,
        val username: String,
        val unlockedLevels: MutableSet<String> = mutableSetOf("level-1"),
        val completedLevels: MutableSet<String> = mutableSetOf(),
        var highestUnlockedLevel: Int = 1,
        var coins: Int = 100,
        var gems: Int = 10
    )

    private data class SimTeam(
        val teamId: String,
        var leaderId: String,
        var teamMode: String,
        var maxCapacity: Int,
        var status: String = "OPEN",
        var selectedLevelId: String = "level-1",
        var activeMatchId: String? = null,
        val members: MutableList<String> = mutableListOf()
    )

    private data class SimWorldRequest(
        val requestId: String,
        val teamId: String,
        val creatorId: String,
        val requestedMode: String,
        var status: String = "ACTIVE"
    )

    private data class SimParticipant(
        val userId: String,
        val role: String,
        var connectionStatus: String,
        var isActiveAssignment: Boolean = true
    )

    private data class SimSnapshot(
        val matchId: String,
        val userId: String,
        val teamLeaderId: String,
        val selectedLevelId: String,
        val selectedLevelNumber: Int,
        val preMatchHighestUnlockedLevel: Int,
        val preMatchSelectedLevelUnlocked: Boolean,
        val preMatchSelectedLevelCompleted: Boolean,
        val eligibleForUnlock: Boolean,
        val snapshotCapturedAt: String
    )

    private data class SimMatch(
        val matchId: String,
        val teamId: String?,
        val leaderId: String,
        val teamMode: String,
        val maxCapacity: Int,
        val levelId: String,
        val levelNumber: Int,
        var status: String = "PREPARING",
        val dedicatedServerRequired: Boolean = true,
        var dedicatedServerUrl: String? = null,
        var abortReason: String? = null,
        val createdAt: String = "2026-12-02T22:00:00Z",
        var startedAt: String? = null,
        val participants: MutableMap<String, SimParticipant> = linkedMapOf(),
        val snapshots: MutableMap<String, SimSnapshot> = linkedMapOf(),
        val completionClaims: MutableSet<String> = mutableSetOf()
    )

    private class FakeCoopBackend(
        var dedicatedServerWsUrl: String? = null
    ) {
        val players = linkedMapOf(
            UID_A to SimPlayer(UID_A, "DK-A1", "LeaderAlpha").apply {
                unlockedLevels += listOf("level-1", "level-2", "level-3", "level-4")
                completedLevels += listOf("level-1", "level-2", "level-3")
                highestUnlockedLevel = 4
            },
            UID_B to SimPlayer(UID_B, "DK-B2", "RookieWyvern").apply {
                unlockedLevels += listOf("level-1")
                highestUnlockedLevel = 1
            },
            UID_C to SimPlayer(UID_C, "DK-C3", "EligibleEmber").apply {
                unlockedLevels += listOf("level-1", "level-2", "level-3")
                completedLevels += listOf("level-1", "level-2")
                highestUnlockedLevel = 3
            },
            UID_D to SimPlayer(UID_D, "DK-D4", "VeteranFlame").apply {
                unlockedLevels += listOf("level-1", "level-2", "level-3", "level-4", "level-5")
                completedLevels += listOf("level-1", "level-2", "level-3", "level-4")
                highestUnlockedLevel = 5
            },
            UID_E to SimPlayer(UID_E, "DK-E5", "ExtraFrost").apply {
                unlockedLevels += listOf("level-1", "level-2")
                completedLevels += listOf("level-1")
                highestUnlockedLevel = 2
            }
        )
        val teams = linkedMapOf<String, SimTeam>()
        val membershipByUser = linkedMapOf<String, String>()
        val worldRequests = mutableListOf<SimWorldRequest>()
        val matches = linkedMapOf<String, SimMatch>()
        val tamperAttempts = mutableListOf<String>()

        private fun levelNumberFor(levelId: String): Int {
            return levelId.removePrefix("level-").toIntOrNull() ?: 1
        }

        private fun nextLevelIdFor(levelNum: Int): String? {
            return if (levelNum in 1..4) "level-${levelNum + 1}" else null
        }

        private fun teamStateJson(viewerId: String): JSONObject {
            val tid = membershipByUser[viewerId]
            val team = tid?.let { teams[it] }
            if (team == null) {
                return JSONObject().apply {
                    put("team_id", JSONObject.NULL)
                    put("team_mode", "SOLO")
                    put("max_capacity", 1)
                    put("status", "OPEN")
                    put("leader_id", viewerId)
                    put("selected_level_id", "level-1")
                    put("active_match_id", JSONObject.NULL)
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
                        put("account_level", 5)
                        put("role", if (uid == team.leaderId) "LEADER" else "MEMBER")
                        put("highest_unlocked_level", p.highestUnlockedLevel)
                    }
                )
            }
            return JSONObject().apply {
                put("team_id", team.teamId)
                put("team_mode", team.teamMode)
                put("max_capacity", team.maxCapacity)
                put("status", team.status)
                put("leader_id", team.leaderId)
                put("selected_level_id", team.selectedLevelId)
                put("active_match_id", team.activeMatchId ?: JSONObject.NULL)
                put("members", membersArr)
                put("has_active_world_request", worldRequests.any { it.teamId == team.teamId && it.status == "ACTIVE" })
            }
        }

        private fun activeMatchFor(viewerId: String): SimMatch? {
            val activeParticipantMatch = matches.values.firstOrNull { m ->
                (m.status == "PREPARING" || m.status == "ACTIVE") &&
                    m.participants[viewerId]?.isActiveAssignment == true
            }
            if (activeParticipantMatch != null) return activeParticipantMatch
            val tid = membershipByUser[viewerId] ?: return null
            val mid = teams[tid]?.activeMatchId ?: return null
            return matches[mid]?.takeIf { it.status == "PREPARING" || it.status == "ACTIVE" }
        }

        private fun coopStateJson(viewerId: String): JSONObject {
            val teamJson = teamStateJson(viewerId)
            val tid = membershipByUser[viewerId]
            val team = tid?.let { teams[it] }
            val match = activeMatchFor(viewerId)

            val matchJson = if (match == null) {
                JSONObject.NULL
            } else {
                val pArr = JSONArray()
                match.participants.values.forEach { part ->
                    val pl = players[part.userId] ?: return@forEach
                    val snap = match.snapshots[part.userId]
                    val preHighest = snap?.preMatchHighestUnlockedLevel ?: pl.highestUnlockedLevel
                    val eligible = snap?.eligibleForUnlock ?: (preHighest >= match.levelNumber)
                    pArr.put(
                        JSONObject().apply {
                            put("user_id", part.userId)
                            put("username", pl.username)
                            put("role", part.role)
                            put("connection_status", part.connectionStatus)
                            put("pre_match_highest_level", preHighest)
                            put("eligible_for_unlock", eligible)
                        }
                    )
                }
                val mySnap = match.snapshots[viewerId]?.let { s ->
                    JSONObject().apply {
                        put("match_id", s.matchId)
                        put("user_id", s.userId)
                        put("pre_match_highest_unlocked_level", s.preMatchHighestUnlockedLevel)
                        put("pre_match_selected_level_unlocked", s.preMatchSelectedLevelUnlocked)
                        put("team_leader_id", s.teamLeaderId)
                        put("selected_level_id", s.selectedLevelId)
                        put("selected_level_number", s.selectedLevelNumber)
                        put("eligible_for_unlock", s.eligibleForUnlock)
                        put("snapshot_captured_at", s.snapshotCapturedAt)
                    }
                } ?: JSONObject.NULL
                JSONObject().apply {
                    put("match_id", match.matchId)
                    put("team_id", match.teamId ?: JSONObject.NULL)
                    put("leader_id", match.leaderId)
                    put("team_mode", match.teamMode)
                    put("max_capacity", match.maxCapacity)
                    put("level_id", match.levelId)
                    put("level_number", match.levelNumber)
                    put("status", match.status)
                    put("dedicated_server_required", match.dedicatedServerRequired)
                    put("dedicated_server_url", match.dedicatedServerUrl ?: dedicatedServerWsUrl ?: JSONObject.NULL)
                    put("abort_reason", match.abortReason ?: JSONObject.NULL)
                    put("created_at", match.createdAt)
                    put("started_at", match.startedAt ?: JSONObject.NULL)
                    put("participants", pArr)
                    put("my_snapshot", mySnap)
                }
            }

            return JSONObject().apply {
                put("team_state", teamJson)
                put("selected_level_id", team?.selectedLevelId ?: "level-1")
                put("leader_id", team?.leaderId ?: viewerId)
                put("server_endpoint_configured", !dedicatedServerWsUrl.isNullOrBlank())
                put("dedicated_server_ws_url", dedicatedServerWsUrl ?: JSONObject.NULL)
                put("active_match", matchJson)
            }
        }

        private fun feedJson(): JSONArray {
            val arr = JSONArray()
            worldRequests.filter { it.status == "ACTIVE" }.forEach { req ->
                val team = teams[req.teamId] ?: return@forEach
                if (team.status != "OPEN" || team.members.size >= team.maxCapacity) return@forEach
                val creator = players[req.creatorId] ?: return@forEach
                arr.put(
                    JSONObject().apply {
                        put("request_id", req.requestId)
                        put("team_id", req.teamId)
                        put("creator_id", req.creatorId)
                        put("creator_player_uid", creator.playerUid)
                        put("creator_username", creator.username)
                        put("creator_avatar_id", "avatar_red_dragon")
                        put("creator_account_level", 5)
                        put("requested_mode", req.requestedMode)
                        put("current_team_size", team.members.size)
                        put("max_capacity", team.maxCapacity)
                        put("created_at", "2026-12-02T22:00:00Z")
                        put("expires_at", "2026-12-02T22:07:00Z")
                    }
                )
            }
            return arr
        }

        private fun err(code: String, message: String, status: Int): Pair<Int, String> =
            status to JSONObject().put(
                "error",
                JSONObject().put("code", code).put("message", message)
            ).toString()

        fun handleRequest(functionName: String, method: String, token: String, body: JSONObject): Pair<Int, String> {
            val viewerId = when (token) {
                "token-a" -> UID_A
                "token-b" -> UID_B
                "token-c" -> UID_C
                "token-d" -> UID_D
                "token-e" -> UID_E
                else -> return err("UNAUTHORIZED", "Invalid token", 401)
            }

            return when (functionName) {
                "team-world-requests" -> handleTeamWorldRequests(viewerId, method, body)
                "campaign-coop" -> handleCampaignCoop(viewerId, method, body)
                else -> err("NOT_FOUND", "Unknown function $functionName", 404)
            }
        }

        private fun handleTeamWorldRequests(viewerId: String, method: String, body: JSONObject): Pair<Int, String> {
            if (method == "GET") {
                return 200 to JSONObject()
                    .put("team_state", teamStateJson(viewerId))
                    .put("world_requests", feedJson())
                    .put("ttl_seconds", 300)
                    .toString()
            }
            return when (body.optString("action").uppercase()) {
                "SET_TEAM_MODE" -> {
                    val mode = body.optString("team_mode").uppercase()
                    val cap = when (mode) {
                        "SOLO" -> 1
                        "DUO" -> 2
                        "SQUAD" -> 4
                        else -> return err("INVALID_TEAM_MODE", "Invalid team mode", 400)
                    }
                    val existingTid = membershipByUser[viewerId]
                    if (existingTid == null) {
                        val tid = UUID.randomUUID().toString()
                        teams[tid] = SimTeam(tid, viewerId, mode, cap, members = mutableListOf(viewerId))
                        membershipByUser[viewerId] = tid
                    } else {
                        val t = teams[existingTid]!!
                        if (t.leaderId != viewerId) return err("NOT_TEAM_LEADER", "Only leader can change team mode", 403)
                        if (t.status != "OPEN") return err("MATCH_ALREADY_STARTED", "Team is already in match", 409)
                        if (t.members.size > cap) return err("TEAM_EXCEEDS_CAPACITY", "Team size exceeds target capacity", 409)
                        t.teamMode = mode
                        t.maxCapacity = cap
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("team_state", teamStateJson(viewerId))
                        .put("world_requests", feedJson())
                        .put("ttl_seconds", 300)
                        .toString()
                }
                "CREATE_WORLD_REQUEST" -> {
                    var tid = membershipByUser[viewerId]
                    var switched = false
                    if (tid == null) {
                        tid = UUID.randomUUID().toString()
                        teams[tid] = SimTeam(tid, viewerId, "SQUAD", 4, members = mutableListOf(viewerId))
                        membershipByUser[viewerId] = tid
                        switched = true
                    } else {
                        val t = teams[tid]!!
                        if (t.teamMode == "SOLO") {
                            t.teamMode = "SQUAD"
                            t.maxCapacity = 4
                            switched = true
                        }
                    }
                    val team = teams[tid]!!
                    val req = SimWorldRequest(UUID.randomUUID().toString(), tid, viewerId, team.teamMode)
                    worldRequests.add(0, req)
                    200 to JSONObject()
                        .put("ok", true)
                        .put("switched_from_solo_to_squad", switched)
                        .put("team_state", teamStateJson(viewerId))
                        .put("world_requests", feedJson())
                        .put("ttl_seconds", 300)
                        .toString()
                }
                "JOIN_WORLD_REQUEST" -> {
                    val reqId = body.optString("request_id")
                    val req = worldRequests.firstOrNull { it.requestId == reqId } ?: return err("REQUEST_NOT_FOUND", "Not found", 404)
                    val team = teams[req.teamId]!!
                    if (membershipByUser[viewerId] != null) return err("ALREADY_IN_ANOTHER_TEAM", "Already in another team", 409)
                    if (team.status != "OPEN") return err("MATCH_ALREADY_STARTED", "Team match started", 409)
                    if (team.members.size >= team.maxCapacity) return err("TEAM_FULL", "Team is full", 409)
                    team.members.add(viewerId)
                    membershipByUser[viewerId] = team.teamId
                    if (team.members.size >= team.maxCapacity) {
                        worldRequests.filter { it.teamId == team.teamId && it.status == "ACTIVE" }.forEach { it.status = "FILLED" }
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("team_state", teamStateJson(viewerId))
                        .put("world_requests", feedJson())
                        .put("ttl_seconds", 300)
                        .toString()
                }
                "LEAVE_TEAM" -> {
                    val tid = membershipByUser.remove(viewerId)
                    if (tid != null) {
                        val t = teams[tid]
                        t?.members?.remove(viewerId)
                        if (t != null && t.members.isEmpty()) teams.remove(tid)
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("team_state", teamStateJson(viewerId))
                        .put("world_requests", feedJson())
                        .put("ttl_seconds", 300)
                        .toString()
                }
                else -> 200 to JSONObject()
                    .put("team_state", teamStateJson(viewerId))
                    .put("world_requests", feedJson())
                    .put("ttl_seconds", 300)
                    .toString()
            }
        }

        private fun handleCampaignCoop(viewerId: String, method: String, body: JSONObject): Pair<Int, String> {
            if (method == "GET") {
                return 200 to JSONObject().put("coop_state", coopStateJson(viewerId)).toString()
            }
            return when (body.optString("action").uppercase()) {
                "GET_COOP_STATE" -> {
                    200 to JSONObject().put("coop_state", coopStateJson(viewerId)).toString()
                }
                "SELECT_CAMPAIGN_LEVEL" -> {
                    val levelId = body.optString("level_id").trim()
                    val levelNum = levelNumberFor(levelId)
                    if (levelNum !in 1..5) return err("LEVEL_NOT_AVAILABLE", "Invalid campaign level", 404)
                    val tid = membershipByUser[viewerId]
                    val team = tid?.let { teams[it] }
                    if (team != null) {
                        if (team.leaderId != viewerId) {
                            return err("NOT_TEAM_LEADER", "Only the Team Leader can select the campaign level", 403)
                        }
                        if (team.status != "OPEN") {
                            return err("MATCH_ALREADY_STARTED", "Match already preparing or active", 409)
                        }
                    }
                    val player = players[viewerId]!!
                    if (levelId !in player.unlockedLevels) {
                        return err("LEVEL_LOCKED", "Selected campaign level is locked for the Team Leader", 403)
                    }
                    if (team != null) {
                        team.selectedLevelId = levelId
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("selected_level_id", levelId)
                        .put("coop_state", coopStateJson(viewerId))
                        .toString()
                }
                "PREPARE_CAMPAIGN_MATCH" -> {
                    if (body.has("eligible_for_unlock") || body.has("pre_match_highest_unlocked_level")) {
                        tamperAttempts += "PREPARE:$viewerId"
                    }
                    if (matches.values.any { it.participants[viewerId]?.isActiveAssignment == true }) {
                        return err("PLAYER_ALREADY_IN_ACTIVE_MATCH", "Player already has an active match", 409)
                    }
                    val tid = membershipByUser[viewerId]
                    val team = tid?.let { teams[it] }
                    val mode: String
                    val cap: Int
                    val memberIds: List<String>
                    val targetLevelId: String
                    val dedicatedReq: Boolean

                    if (team == null) {
                        mode = "SOLO"
                        cap = 1
                        memberIds = listOf(viewerId)
                        targetLevelId = body.optString("level_id").takeIf { it.isNotBlank() } ?: "level-1"
                        dedicatedReq = false
                    } else {
                        if (team.leaderId != viewerId) {
                            return err("NOT_TEAM_LEADER", "Only the Team Leader can start a campaign match", 403)
                        }
                        if (team.status != "OPEN") {
                            return err("TEAM_ALREADY_IN_MATCH", "Team already has an active match", 409)
                        }
                        mode = team.teamMode
                        cap = team.maxCapacity
                        if (team.members.size > cap) {
                            return err("TEAM_EXCEEDS_CAPACITY", "Team exceeds mode capacity", 409)
                        }
                        memberIds = team.members.toList()
                        targetLevelId = body.optString("level_id").takeIf { it.isNotBlank() } ?: team.selectedLevelId
                        dedicatedReq = mode != "SOLO"
                    }

                    val levelNum = levelNumberFor(targetLevelId)
                    if (levelNum !in 1..5) return err("LEVEL_NOT_AVAILABLE", "Stage not available", 404)
                    val leaderPlayer = players[viewerId]!!
                    if (targetLevelId !in leaderPlayer.unlockedLevels) {
                        return err("LEADER_LEVEL_LOCKED", "Team Leader has not unlocked $targetLevelId", 403)
                    }

                    val discArr = body.optJSONArray("disconnected_user_ids") ?: JSONArray()
                    val disconnectedSet = buildSet {
                        for (i in 0 until discArr.length()) add(discArr.optString(i))
                    }
                    for (uid in memberIds) {
                        if (uid in disconnectedSet) {
                            return err("PLAYER_DISCONNECTED_DURING_PREP", "Participant $uid is disconnected during preparation", 409)
                        }
                        if (matches.values.any { it.participants[uid]?.isActiveAssignment == true }) {
                            return err("PLAYER_ALREADY_IN_ACTIVE_MATCH", "Teammate $uid is already in another active match", 409)
                        }
                    }

                    val autoReadyArr = body.optJSONArray("auto_ready_member_ids") ?: JSONArray()
                    val autoReadySet = buildSet {
                        for (i in 0 until autoReadyArr.length()) add(autoReadyArr.optString(i))
                    }

                    val matchId = UUID.randomUUID().toString()
                    val participants = linkedMapOf<String, SimParticipant>()
                    memberIds.forEach { uid ->
                        val conn = if (uid == viewerId || uid in autoReadySet) "READY" else "PREPARING"
                        participants[uid] = SimParticipant(
                            userId = uid,
                            role = if (uid == viewerId) "LEADER" else "MEMBER",
                            connectionStatus = conn,
                            isActiveAssignment = true
                        )
                    }
                    val match = SimMatch(
                        matchId = matchId,
                        teamId = tid,
                        leaderId = viewerId,
                        teamMode = mode,
                        maxCapacity = cap,
                        levelId = targetLevelId,
                        levelNumber = levelNum,
                        status = "PREPARING",
                        dedicatedServerRequired = dedicatedReq,
                        dedicatedServerUrl = dedicatedServerWsUrl,
                        participants = participants
                    )
                    matches[matchId] = match
                    if (team != null) {
                        team.status = "IN_MATCH"
                        team.selectedLevelId = targetLevelId
                        team.activeMatchId = matchId
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("match_id", matchId)
                        .put("coop_state", coopStateJson(viewerId))
                        .toString()
                }
                "CONFIRM_PARTICIPANT_READY" -> {
                    val matchId = body.optString("match_id")
                    val match = matches[matchId] ?: return err("MATCH_NOT_FOUND", "Match not found", 404)
                    if (match.status != "PREPARING") return err("MATCH_NOT_PREPARING", "Match is not preparing", 409)
                    val part = match.participants[viewerId] ?: return err("NOT_MATCH_PARTICIPANT", "Not participant", 403)
                    part.connectionStatus = "READY"
                    200 to JSONObject()
                        .put("ok", true)
                        .put("match_id", matchId)
                        .put("coop_state", coopStateJson(viewerId))
                        .toString()
                }
                "MARK_PREP_DISCONNECTED", "CANCEL_MATCH_PREPARATION" -> {
                    val matchId = body.optString("match_id")
                    val match = matches[matchId] ?: return err("MATCH_NOT_FOUND", "Match not found", 404)
                    if (match.status != "PREPARING") return err("MATCH_ALREADY_STARTED", "Already started", 409)
                    if (match.participants[viewerId] == null && match.leaderId != viewerId) {
                        return err("NOT_MATCH_PARTICIPANT", "Unauthorized", 403)
                    }
                    val reason = if (body.optString("action").uppercase() == "CANCEL_MATCH_PREPARATION") {
                        "CANCELLED_BY_LEADER"
                    } else {
                        body.optString("reason", "PLAYER_DISCONNECTED_DURING_PREP")
                    }
                    val discUid = body.optString("disconnected_user_id").takeIf { it.isNotBlank() } ?: viewerId
                    if (reason != "CANCELLED_BY_LEADER") {
                        match.participants[discUid]?.connectionStatus = "DISCONNECTED"
                        match.status = "ABORTED"
                    } else {
                        match.status = "CANCELLED"
                    }
                    match.abortReason = reason
                    match.participants.values.forEach { it.isActiveAssignment = false }
                    match.teamId?.let { tid ->
                        teams[tid]?.let { t ->
                            t.status = "OPEN"
                            t.activeMatchId = null
                        }
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("match_id", matchId)
                        .put("status", match.status)
                        .put("coop_state", coopStateJson(viewerId))
                        .toString()
                }
                "START_CAMPAIGN_MATCH" -> {
                    val matchId = body.optString("match_id")
                    val match = matches[matchId] ?: return err("MATCH_NOT_FOUND", "Match not found", 404)
                    if (match.leaderId != viewerId) return err("NOT_TEAM_LEADER", "Only leader can start", 403)
                    if (match.status != "PREPARING") return err("INVALID_MATCH_STATE", "Match not preparing", 409)
                    if (match.participants.values.any { it.connectionStatus == "DISCONNECTED" || it.connectionStatus == "LEFT" }) {
                        match.status = "ABORTED"
                        match.abortReason = "PLAYER_DISCONNECTED_DURING_PREP"
                        match.participants.values.forEach { it.isActiveAssignment = false }
                        match.teamId?.let { teams[it]?.apply { status = "OPEN"; activeMatchId = null } }
                        return err("PLAYER_DISCONNECTED_DURING_PREP", "Aborted on disconnect", 409)
                    }
                    if (match.participants.values.any { it.connectionStatus != "READY" }) {
                        return err("PARTICIPANTS_NOT_READY", "All participants must be READY", 409)
                    }

                    // Capture immutable Match Start Snapshots (Feature 22B)
                    match.participants.keys.forEach { uid ->
                        val pl = players[uid]!!
                        val unlocked = match.levelNumber == 1 ||
                            match.levelId in pl.unlockedLevels ||
                            pl.highestUnlockedLevel >= match.levelNumber
                        val completed = match.levelId in pl.completedLevels
                        match.snapshots.putIfAbsent(
                            uid,
                            SimSnapshot(
                                matchId = match.matchId,
                                userId = uid,
                                teamLeaderId = match.leaderId,
                                selectedLevelId = match.levelId,
                                selectedLevelNumber = match.levelNumber,
                                preMatchHighestUnlockedLevel = pl.highestUnlockedLevel,
                                preMatchSelectedLevelUnlocked = unlocked,
                                preMatchSelectedLevelCompleted = completed,
                                eligibleForUnlock = unlocked,
                                snapshotCapturedAt = "2026-12-02T22:01:00Z"
                            )
                        )
                    }
                    match.status = "ACTIVE"
                    match.startedAt = "2026-12-02T22:01:00Z"
                    match.dedicatedServerUrl = dedicatedServerWsUrl
                    200 to JSONObject()
                        .put("ok", true)
                        .put("match_id", match.matchId)
                        .put("status", "ACTIVE")
                        .put("coop_state", coopStateJson(viewerId))
                        .toString()
                }
                "COMPLETE_COOP_MATCH" -> {
                    val matchId = body.optString("match_id")
                    val match = matches[matchId] ?: return err("MATCH_NOT_FOUND", "Match not found", 404)
                    if (match.status !in listOf("ACTIVE", "COMPLETED")) {
                        return err("MATCH_NOT_ACTIVE", "Match not active", 409)
                    }
                    val snap = match.snapshots[viewerId]
                        ?: return err("NOT_MATCH_PARTICIPANT", "No immutable snapshot", 403)
                    if (viewerId in match.completionClaims) {
                        return err("DUPLICATE_COMPLETION_CLAIM", "Already claimed for this match", 409)
                    }

                    // Detect & ignore any client tamper attempts (spoofing unlock/progression)
                    val forbiddenKeys = listOf(
                        "eligible_for_unlock",
                        "unlock_granted",
                        "unlocked_level_id",
                        "pre_match_highest_unlocked_level",
                        "highest_unlocked_level",
                        "coins_granted",
                        "gems_granted"
                    )
                    if (forbiddenKeys.any { body.has(it) }) {
                        tamperAttempts += "COMPLETE:$viewerId"
                    }

                    val player = players[viewerId]!!
                    val coinsCollected = body.optInt("coins_collected", 0).coerceIn(0, 300)
                    val unlockGranted: Boolean
                    val unlockReason: String
                    val unlockedLevelId: String?
                    val coinsGranted: Int
                    val gemsGranted: Int

                    if (snap.eligibleForUnlock) {
                        val firstClear = !snap.preMatchSelectedLevelCompleted && snap.selectedLevelId !in player.completedLevels
                        player.completedLevels += snap.selectedLevelId
                        player.unlockedLevels += snap.selectedLevelId
                        coinsGranted = (if (firstClear) 150 else 75) + coinsCollected
                        gemsGranted = if (firstClear) 15 else 0
                        val nextId = nextLevelIdFor(snap.selectedLevelNumber)
                        if (nextId != null) {
                            player.unlockedLevels += nextId
                            val nextNum = snap.selectedLevelNumber + 1
                            player.highestUnlockedLevel = maxOf(player.highestUnlockedLevel, nextNum)
                            if (snap.preMatchHighestUnlockedLevel >= nextNum) {
                                unlockGranted = false
                                unlockReason = "HIGHER_PROGRESSION_PRESERVED"
                                unlockedLevelId = null
                            } else {
                                unlockGranted = true
                                unlockReason = "NEXT_LEVEL_UNLOCKED"
                                unlockedLevelId = nextId
                            }
                        } else {
                            unlockGranted = false
                            unlockReason = "FINAL_RELEASED_STAGE"
                            unlockedLevelId = null
                        }
                    } else {
                        // Rule 2: Ineligible lower-progression player receives participation coins ONLY, NO unlock!
                        unlockGranted = false
                        unlockReason = "INELIGIBLE_PRE_MATCH_LEVEL_LOCKED"
                        unlockedLevelId = null
                        coinsGranted = 38 + minOf(coinsCollected, 100)
                        gemsGranted = 0
                        player.highestUnlockedLevel = maxOf(player.highestUnlockedLevel, snap.preMatchHighestUnlockedLevel)
                    }

                    player.coins += coinsGranted
                    player.gems += gemsGranted
                    match.completionClaims += viewerId
                    match.status = "COMPLETED"
                    match.participants.values.forEach { it.isActiveAssignment = false }
                    match.teamId?.let { tid ->
                        teams[tid]?.let { t ->
                            t.status = "OPEN"
                            t.activeMatchId = null
                        }
                    }

                    200 to JSONObject()
                        .put("ok", true)
                        .put("match_id", matchId)
                        .put("level_id", snap.selectedLevelId)
                        .put("level_number", snap.selectedLevelNumber)
                        .put("eligible_for_unlock", snap.eligibleForUnlock)
                        .put("unlock_granted", unlockGranted)
                        .put("unlock_reason", unlockReason)
                        .put("unlocked_level_id", unlockedLevelId ?: JSONObject.NULL)
                        .put("pre_match_highest_unlocked_level", snap.preMatchHighestUnlockedLevel)
                        .put("post_match_highest_unlocked_level", player.highestUnlockedLevel)
                        .put(
                            "rewards",
                            JSONObject().put("coins", coinsGranted).put("gems", gemsGranted)
                        )
                        .put(
                            "wallet",
                            JSONObject().put("coins", player.coins).put("gems", player.gems)
                        )
                        .put("coop_state", coopStateJson(viewerId))
                        .toString()
                }
                else -> err("UNSUPPORTED_ACTION", "Unsupported action", 400)
            }
        }
    }

    private suspend fun createSignedInVm(
        backend: FakeCoopBackend,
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
        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val fnName = path.substringAfter("/functions/v1/", "")
                val rawBody = if (req.body != null) {
                    val buf = Buffer()
                    req.body!!.writeTo(buf)
                    buf.readUtf8()
                } else {
                    "{}"
                }
                val bodyJson = runCatching { JSONObject(rawBody.ifBlank { "{}" }) }.getOrElse { JSONObject() }
                val authHeader = req.header("Authorization").orEmpty().removePrefix("Bearer ").trim()
                val (code, respBody) = backend.handleRequest(fnName, req.method, authHeader, bodyJson)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(respBody.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(
                sessionManager = sessionManager,
                httpClient = okClient,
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

    // -------------------------------------------------------------------------
    // Scenario 1: SOLO campaign mode selection & valid match creation (1 player)
    // -------------------------------------------------------------------------
    @Test
    fun scenario01_soloModeSelection_andValidMatchCreation() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeCoopBackend()
        val vmA = createSignedInVm(backend, dispatcher, UID_A, "token-a")

        vmA.selectTeamMode(TeamMode.SOLO)
        advanceUntilIdle()
        assertEquals(TeamMode.SOLO, vmA.teamMode.value)

        vmA.startAuthoritativeCoopMatch()
        advanceUntilIdle()

        val match = vmA.coopCampaignState.value.activeMatch
        assertNotNull(match)
        assertEquals("SOLO", match!!.teamMode)
        assertEquals(1, match.maxCapacity)
        assertEquals(1, match.participants.size)
        assertEquals(UID_A, match.participants.single().userId)
        assertEquals("ACTIVE", match.status)
    }

    // -------------------------------------------------------------------------
    // Scenarios 2 & 3: DUO (max 2) & SQUAD (max 4) capacity enforcement + no non-member auto-add
    // -------------------------------------------------------------------------
    @Test
    fun scenario02_03_duoAndSquadCapacityEnforcement_noAutoAddNonMembers() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeCoopBackend()
        val vmA = createSignedInVm(backend, dispatcher, UID_A, "token-a")
        val vmB = createSignedInVm(backend, dispatcher, UID_B, "token-b")
        val vmC = createSignedInVm(backend, dispatcher, UID_C, "token-c")
        val vmD = createSignedInVm(backend, dispatcher, UID_D, "token-d")
        val vmE = createSignedInVm(backend, dispatcher, UID_E, "token-e")

        // DUO mode: max 2
        vmA.selectTeamMode(TeamMode.DUO)
        advanceUntilIdle()
        vmA.createWorldRequest()
        advanceUntilIdle()
        val reqDuo = vmA.worldRequests.value.first { it.creatorId == UID_A }

        vmB.joinWorldRequestInstant(reqDuo.requestId)
        advanceUntilIdle()
        assertEquals(2, vmB.teamState.value.members.size)

        // 3rd player rejected from DUO team
        val thirdJoin = vmC.backendSyncCoordinator.joinWorldRequestInstant(reqDuo.requestId)
        assertTrue(thirdJoin is BackendResult.Error)

        // Switching DUO -> SQUAD allows up to 4
        vmA.selectTeamMode(TeamMode.SQUAD)
        advanceUntilIdle()
        assertEquals(TeamMode.SQUAD, vmA.teamMode.value)
        assertEquals(4, vmA.teamState.value.maxCapacity)

        vmA.createWorldRequest()
        advanceUntilIdle()
        val reqSquad = vmA.worldRequests.value.first { it.creatorId == UID_A }
        vmC.joinWorldRequestInstant(reqSquad.requestId)
        vmD.joinWorldRequestInstant(reqSquad.requestId)
        advanceUntilIdle()

        vmA.refreshWorldRequests()
        advanceUntilIdle()
        assertEquals(4, vmA.teamState.value.members.size)

        // Attempting to shrink SQUAD (4 members) down to DUO (2 max) or SOLO (1 max) is rejected cleanly
        vmA.selectTeamMode(TeamMode.DUO)
        advanceUntilIdle()
        assertEquals(TeamMode.SQUAD, vmA.teamMode.value)
        assertTrue(vmA.coopMatchFeedback.value!!.contains("cannot switch", ignoreCase = true))

        // 5th player cannot join full SQUAD
        val fifthJoin = vmE.backendSyncCoordinator.joinWorldRequestInstant(reqSquad.requestId)
        assertTrue(fifthJoin is BackendResult.Error)

        // Starting match only includes the 4 team members (never auto-adds Player E)
        val prep = vmA.backendSyncCoordinator.prepareCoopCampaignMatch(
            levelId = "level-1",
            autoReadyMemberIds = listOf(UID_B, UID_C, UID_D)
        )
        assertTrue(prep is BackendResult.Success)
        val match = (prep as BackendResult.Success).data.activeMatch!!
        assertEquals(4, match.participants.size)
        assertFalse(match.participants.any { it.userId == UID_E })
    }

    // -------------------------------------------------------------------------
    // Scenarios 4, 5, 6: Team Leader level selection vs Non-leader rejection & Locked level rejection + UI Lock
    // -------------------------------------------------------------------------
    @Test
    fun scenario04_05_06_leaderLevelSelection_nonLeaderBlocked_lockedLevelRejected_uiVerified() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeCoopBackend()
        val vmA = createSignedInVm(backend, dispatcher, UID_A, "token-a") // Leader unlocked up to 4
        val vmB = createSignedInVm(backend, dispatcher, UID_B, "token-b") // Member unlocked level-1 only

        vmA.selectTeamMode(TeamMode.DUO)
        advanceUntilIdle()
        vmA.createWorldRequest()
        advanceUntilIdle()
        val req = vmA.worldRequests.value.first { it.creatorId == UID_A }
        vmB.joinWorldRequestInstant(req.requestId)
        advanceUntilIdle()

        // Scenario 6: Leader attempts locked stage (level-5) -> rejected by server (403 LEVEL_LOCKED)
        val lockedSel = vmA.backendSyncCoordinator.selectCoopCampaignLevel("level-5")
        assertTrue(lockedSel is BackendResult.Error)
        assertEquals("LEVEL_LOCKED", (lockedSel as BackendResult.Error).code)

        // Scenario 4: Leader selects unlocked campaign level (level-3) -> succeeds
        val okSel = vmA.backendSyncCoordinator.selectCoopCampaignLevel("level-3")
        assertTrue(okSel is BackendResult.Success)
        assertEquals("level-3", (okSel as BackendResult.Success).data.selectedLevelId)

        // Refresh member B state -> sees leader's selected level-3 & sees eligibility notice without unlocking level-3
        vmB.refreshCoopCampaignState()
        advanceUntilIdle()
        assertEquals("level-3", vmB.selectedLevelId.value)
        assertFalse("level-3" in vmB.unlockedLevelIds.value)

        // Scenario 5: Non-leader B attempting to select level or start match -> rejected cleanly
        val memberSel = vmB.backendSyncCoordinator.selectCoopCampaignLevel("level-1")
        assertTrue(memberSel is BackendResult.Error)
        assertEquals("NOT_TEAM_LEADER", (memberSel as BackendResult.Error).code)

        vmB.startGame()
        advanceUntilIdle()
        assertEquals("Only the Team Leader can start the campaign match.", vmB.coopMatchFeedback.value)

        // Verify UI lock & eligibility notice in Compose
        composeRule.setContent {
            DragonKingTheme {
                val teamState by vmB.teamState.collectAsState()
                val selLevelId by vmB.selectedLevelId.collectAsState()
                ModeSelectionPage(
                    levels = LevelRegistry.all,
                    unlockedLevelIds = setOf("level-1"),
                    selectedLevelId = selLevelId,
                    bestStarsByLevel = emptyMap(),
                    onSelectLevel = { vmB.selectLevel(it) },
                    onClose = {},
                    isTeamLeader = vmB.isCurrentPlayerTeamLeader(),
                    teamMode = TeamMode.DUO,
                    teamSize = teamState.members.size.coerceAtLeast(1)
                )
            }
        }
        composeRule.onNodeWithTag("campaign_leader_lock_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_select_team_capacity_badge").assertTextContains("DUO 2/2")
        composeRule.onNodeWithTag("mode_level_node_level-1").assertIsNotEnabled()
    }

    // -------------------------------------------------------------------------
    // Scenarios 7, 8, 9: Single Active Match, Identical Match Assignment & Safe Prep Disconnect
    // -------------------------------------------------------------------------
    @Test
    fun scenario07_08_09_activeMatchRestriction_identicalAssignment_andSafePrepDisconnect() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeCoopBackend(dedicatedServerWsUrl = "wss://game.dragonking.invalid/ws")
        MultiplayerEndpointConfig.setOverrideForTests(MultiplayerEndpoint("wss://game.dragonking.invalid/ws"))

        val vmA = createSignedInVm(backend, dispatcher, UID_A, "token-a")
        val vmB = createSignedInVm(backend, dispatcher, UID_B, "token-b")

        vmA.selectTeamMode(TeamMode.DUO)
        advanceUntilIdle()
        vmA.createWorldRequest()
        advanceUntilIdle()
        val req = vmA.worldRequests.value.first { it.creatorId == UID_A }
        vmB.joinWorldRequestInstant(req.requestId)
        advanceUntilIdle()

        vmA.backendSyncCoordinator.selectCoopCampaignLevel("level-3")

        // Scenario 9a: Disconnect during initial preparation attempt aborts cleanly without active match
        val discPrep = vmA.backendSyncCoordinator.prepareCoopCampaignMatch(
            levelId = "level-3",
            disconnectedUserIds = listOf(UID_B)
        )
        assertTrue(discPrep is BackendResult.Error)
        assertEquals("PLAYER_DISCONNECTED_DURING_PREP", (discPrep as BackendResult.Error).code)
        vmA.refreshCoopCampaignState()
        advanceUntilIdle()
        assertEquals("OPEN", vmA.teamState.value.status)
        assertNull(vmA.coopCampaignState.value.activeMatch)

        // Scenario 9b: Prepare succeeds -> Member B disconnects before start -> match aborted cleanly, team unlocked
        val prep1 = vmA.backendSyncCoordinator.prepareCoopCampaignMatch(levelId = "level-3")
        assertTrue(prep1 is BackendResult.Success)
        val tempMatchId = (prep1 as BackendResult.Success).data.activeMatch!!.matchId
        val abortRes = vmB.backendSyncCoordinator.markCoopPrepDisconnected(tempMatchId)
        assertTrue(abortRes is BackendResult.Success)
        vmA.refreshCoopCampaignState()
        advanceUntilIdle()
        assertEquals("OPEN", vmA.teamState.value.status)
        assertNull(vmA.coopCampaignState.value.activeMatch)

        // Scenario 8: Valid preparation & start -> identical matchId, levelId, teamMode & startedAt across A and B
        val prep2 = vmA.backendSyncCoordinator.prepareCoopCampaignMatch(levelId = "level-3")
        assertTrue(prep2 is BackendResult.Success)
        val matchId = (prep2 as BackendResult.Success).data.activeMatch!!.matchId

        val readyB = vmB.backendSyncCoordinator.confirmCoopParticipantReady(matchId)
        assertTrue(readyB is BackendResult.Success)

        val started = vmA.backendSyncCoordinator.startCoopCampaignMatch(matchId)
        assertTrue(started is BackendResult.Success)
        vmA.refreshCoopCampaignState()
        vmB.refreshCoopCampaignState()
        advanceUntilIdle()

        val matchA = vmA.coopCampaignState.value.activeMatch!!
        val matchB = vmB.coopCampaignState.value.activeMatch!!
        assertEquals(matchId, matchA.matchId)
        assertEquals(matchA.matchId, matchB.matchId)
        assertEquals("level-3", matchA.levelId)
        assertEquals(matchA.levelId, matchB.levelId)
        assertEquals("DUO", matchA.teamMode)
        assertEquals(matchA.teamMode, matchB.teamMode)
        assertEquals("ACTIVE", matchA.status)
        assertNotNull(matchA.startedAt)
        assertEquals(matchA.startedAt, matchB.startedAt)

        // Scenario 7: Player already in active match cannot create/start another match
        val dupStart = vmA.backendSyncCoordinator.prepareCoopCampaignMatch(levelId = "level-1")
        assertTrue(dupStart is BackendResult.Error)
        assertEquals("PLAYER_ALREADY_IN_ACTIVE_MATCH", (dupStart as BackendResult.Error).code)
        val dupMember = vmB.backendSyncCoordinator.prepareCoopCampaignMatch(levelId = "level-1")
        assertTrue(dupMember is BackendResult.Error)
        assertEquals("PLAYER_ALREADY_IN_ACTIVE_MATCH", (dupMember as BackendResult.Error).code)
    }

    // -------------------------------------------------------------------------
    // Scenarios 10, 11, 12, 13, 14: Snapshots, Eligibility, Unlock Rules, Anti-Skip,
    // Higher Progression Preservation, Duplicate Claims & Client Spoof Rejection
    // -------------------------------------------------------------------------
    @Test
    fun scenario10_11_12_13_14_snapshots_unlockRules_antiSkip_duplicateClaim_andTamperDefense() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeCoopBackend(dedicatedServerWsUrl = "wss://game.dragonking.invalid/ws")

        // Team SQUAD on level-3:
        // - Leader A (pre-match highest = 4, eligible for level-3 -> already unlocked 4, preserves 4)
        // - Member B (pre-match highest = 1, INELIGIBLE -> lower progression: NO unlock of 3 or 4, participation coins ONLY)
        // - Member C (pre-match highest = 3, ELIGIBLE -> unlocks level-4!)
        // - Member D (pre-match highest = 5, HIGHER progression -> preserves 5, receives normal rewards!)
        val vmA = createSignedInVm(backend, dispatcher, UID_A, "token-a")
        val vmB = createSignedInVm(backend, dispatcher, UID_B, "token-b")
        val vmC = createSignedInVm(backend, dispatcher, UID_C, "token-c")
        val vmD = createSignedInVm(backend, dispatcher, UID_D, "token-d")

        vmA.selectTeamMode(TeamMode.SQUAD)
        advanceUntilIdle()
        vmA.createWorldRequest()
        advanceUntilIdle()
        val req = vmA.worldRequests.value.first { it.creatorId == UID_A }

        vmB.joinWorldRequestInstant(req.requestId)
        vmC.joinWorldRequestInstant(req.requestId)
        vmD.joinWorldRequestInstant(req.requestId)
        advanceUntilIdle()

        vmA.backendSyncCoordinator.selectCoopCampaignLevel("level-3")
        val prep = vmA.backendSyncCoordinator.prepareCoopCampaignMatch(
            levelId = "level-3",
            autoReadyMemberIds = listOf(UID_B, UID_C, UID_D)
        )
        val matchId = (prep as BackendResult.Success).data.activeMatch!!.matchId
        val start = vmA.backendSyncCoordinator.startCoopCampaignMatch(matchId)
        assertTrue(start is BackendResult.Success)

        // Scenario 10: Verify immutable snapshots captured accurately per player
        val snapB = vmB.backendSyncCoordinator.fetchCoopCampaignState()
        val snapC = vmC.backendSyncCoordinator.fetchCoopCampaignState()
        val snapD = vmD.backendSyncCoordinator.fetchCoopCampaignState()
        val mySnapB = (snapB as BackendResult.Success).data.activeMatch!!.mySnapshot!!
        val mySnapC = (snapC as BackendResult.Success).data.activeMatch!!.mySnapshot!!
        val mySnapD = (snapD as BackendResult.Success).data.activeMatch!!.mySnapshot!!

        assertEquals(1, mySnapB.preMatchHighestUnlockedLevel)
        assertFalse(mySnapB.preMatchSelectedLevelUnlocked)
        assertFalse(mySnapB.eligibleForUnlock)
        assertEquals(UID_A, mySnapB.teamLeaderId)
        assertEquals("level-3", mySnapB.selectedLevelId)

        assertEquals(3, mySnapC.preMatchHighestUnlockedLevel)
        assertTrue(mySnapC.preMatchSelectedLevelUnlocked)
        assertTrue(mySnapC.eligibleForUnlock)

        assertEquals(5, mySnapD.preMatchHighestUnlockedLevel)
        assertTrue(mySnapD.eligibleForUnlock)

        // Verify Lobby Eligibility Notice renders for lower-progression Member B
        vmB.refreshCoopCampaignState()
        advanceUntilIdle()
        composeRule.setContent {
            DragonKingTheme {
                val teamState by vmB.teamState.collectAsState()
                val coopState by vmB.coopCampaignState.collectAsState()
                MainLobbyOverlay(
                    selectedLevelNumber = 3,
                    stageName = "The Forsaken Citadel",
                    bestStars = 0,
                    soundEnabled = true,
                    playerName = "RookieWyvern",
                    activePlaceholder = null,
                    onSelectPlaceholder = {},
                    onDismissPlaceholder = {},
                    onToggleSound = {},
                    onOpenProfile = {},
                    onOpenModeSelection = {},
                    onStartGame = {},
                    teamState = teamState,
                    currentUserId = UID_B,
                    coopCampaignState = coopState
                )
            }
        }
        composeRule.onNodeWithTag("lobby_coop_team_badge").assertTextContains("SQUAD 4/4", substring = true)
        composeRule.onNodeWithTag("coop_eligibility_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("coop_match_status_card").assertIsDisplayed()

        // Scenario 11 & 14: Lower-progression Member B completes match AND tries to spoof unlock fields ->
        // server logs tamper attempt, grants ONLY participation coins (0 gems), NEVER unlocks 3 or 4!
        val spoofClient = vmB.backendSyncCoordinator.client
        val spoofRes = spoofClient.invokeFunction(
            "campaign-coop",
            JSONObject()
                .put("action", "COMPLETE_COOP_MATCH")
                .put("match_id", matchId)
                .put("stars_earned", 3)
                .put("hearts_remaining", 5)
                .put("coins_collected", 40)
                .put("enemies_defeated", 5)
                .put("boss_defeated", true)
                .put("crates_burned", 2)
                .put("braziers_lit", 2)
                .put("run_duration_seconds", 90)
                .put("eligible_for_unlock", true)
                .put("unlocked_level_id", "level-4")
                .put("highest_unlocked_level", 4)
        )
        assertTrue(spoofRes is BackendResult.Success)
        val bOutcome = com.dragonking.android.backend.CoopCampaignParsers.parseCompletionOutcome((spoofRes as BackendResult.Success).data)
        assertFalse(bOutcome.eligibleForUnlock)
        assertFalse(bOutcome.unlockGranted)
        assertNull(bOutcome.unlockedLevelId)
        assertEquals(1, bOutcome.postMatchHighestUnlockedLevel)
        assertTrue(bOutcome.coinsGranted > 0)
        assertEquals(0, bOutcome.gemsGranted)
        assertEquals(setOf("level-1"), backend.players[UID_B]!!.unlockedLevels)
        assertTrue("COMPLETE:$UID_B" in backend.tamperAttempts)

        // Scenario 14: Duplicate completion claim by Member B rejected with 409
        val dupClaimB = vmB.backendSyncCoordinator.completeCoopCampaignMatch(
            matchId = matchId,
            starsEarned = 3,
            heartsRemaining = 5,
            coinsCollected = 40,
            enemiesDefeated = 5,
            bossDefeated = true,
            cratesBurned = 2,
            braziersLit = 2,
            runDurationSeconds = 90
        )
        assertTrue(dupClaimB is BackendResult.Error)
        assertEquals("DUPLICATE_COMPLETION_CLAIM", (dupClaimB as BackendResult.Error).code)

        // Scenario 12: Eligible Member C (pre-match level 3) unlocks level-4!
        val cRes = vmC.backendSyncCoordinator.completeCoopCampaignMatch(
            matchId = matchId,
            starsEarned = 3,
            heartsRemaining = 4,
            coinsCollected = 50,
            enemiesDefeated = 8,
            bossDefeated = true,
            cratesBurned = 3,
            braziersLit = 3,
            runDurationSeconds = 90
        )
        assertTrue(cRes is BackendResult.Success)
        val cOutcome = (cRes as BackendResult.Success).data.first
        assertTrue(cOutcome.eligibleForUnlock)
        assertTrue(cOutcome.unlockGranted)
        assertEquals("level-4", cOutcome.unlockedLevelId)
        assertEquals(4, cOutcome.postMatchHighestUnlockedLevel)
        assertEquals(4, backend.players[UID_C]!!.highestUnlockedLevel)
        assertTrue("level-4" in backend.players[UID_C]!!.unlockedLevels)

        // Scenario 13: Higher-progression Member D (pre-match level 5) keeps level 5 & earns normal rewards!
        val dRes = vmD.backendSyncCoordinator.completeCoopCampaignMatch(
            matchId = matchId,
            starsEarned = 3,
            heartsRemaining = 5,
            coinsCollected = 50,
            enemiesDefeated = 9,
            bossDefeated = true,
            cratesBurned = 3,
            braziersLit = 3,
            runDurationSeconds = 90
        )
        assertTrue(dRes is BackendResult.Success)
        val dOutcome = (dRes as BackendResult.Success).data.first
        assertTrue(dOutcome.eligibleForUnlock)
        assertFalse(dOutcome.unlockGranted)
        assertEquals("HIGHER_PROGRESSION_PRESERVED", dOutcome.unlockReason)
        assertEquals(5, dOutcome.postMatchHighestUnlockedLevel)
        assertEquals(5, backend.players[UID_D]!!.highestUnlockedLevel)
        assertTrue(dOutcome.coinsGranted > 0)
    }

    // -------------------------------------------------------------------------
    // Honest Missing Dedicated Game Server Check (DUO without server URL)
    // -------------------------------------------------------------------------
    @Test
    fun duoMatchWithoutDedicatedServer_reportsHonestServerBlocker_neverFakesMultiplayer() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeCoopBackend(dedicatedServerWsUrl = null) // Dedicated server not deployed
        MultiplayerEndpointConfig.setOverrideForTests(null)

        val vmA = createSignedInVm(backend, dispatcher, UID_A, "token-a")
        val vmB = createSignedInVm(backend, dispatcher, UID_B, "token-b")

        vmA.selectTeamMode(TeamMode.DUO)
        advanceUntilIdle()
        vmA.createWorldRequest()
        advanceUntilIdle()
        val req = vmA.worldRequests.value.first { it.creatorId == UID_A }
        vmB.joinWorldRequestInstant(req.requestId)
        advanceUntilIdle()

        vmA.startAuthoritativeCoopMatch(autoReadyMemberIds = listOf(UID_B))
        advanceUntilIdle()

        // Authoritative Supabase match was started with immutable snapshots, but client did NOT launch fake local bots
        assertEquals("ACTIVE", vmA.coopCampaignState.value.activeMatch?.status)
        assertTrue(
            vmA.coopMatchFeedback.value!!.contains("dedicated game server", ignoreCase = true)
        )
        assertEquals(com.dragonking.android.ui.GameScreenMode.HOME, vmA.screenMode.value)
    }
}
