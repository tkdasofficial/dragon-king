package com.dragonking.android.backend

import org.json.JSONArray
import org.json.JSONObject

data class CoopParticipantInfo(
    val userId: String,
    val username: String = "DragonHero",
    val role: String = "MEMBER",
    val connectionStatus: String = "PREPARING",
    val preMatchHighestLevel: Int = 1,
    val eligibleForUnlock: Boolean = false
)

data class CoopMatchSnapshotInfo(
    val matchId: String,
    val userId: String,
    val preMatchHighestUnlockedLevel: Int,
    val preMatchSelectedLevelUnlocked: Boolean,
    val teamLeaderId: String,
    val selectedLevelId: String,
    val selectedLevelNumber: Int,
    val eligibleForUnlock: Boolean,
    val snapshotCapturedAt: String = ""
)

data class CoopMatchAssignment(
    val matchId: String,
    val teamId: String? = null,
    val leaderId: String,
    val teamMode: String = "SOLO",
    val maxCapacity: Int = 1,
    val levelId: String = "level-1",
    val levelNumber: Int = 1,
    val status: String = "PREPARING",
    val dedicatedServerRequired: Boolean = true,
    val dedicatedServerUrl: String? = null,
    val abortReason: String? = null,
    val createdAt: String = "",
    val startedAt: String? = null,
    val participants: List<CoopParticipantInfo> = emptyList(),
    val mySnapshot: CoopMatchSnapshotInfo? = null
)

data class CoopCompletionOutcome(
    val matchId: String,
    val levelId: String,
    val levelNumber: Int,
    val eligibleForUnlock: Boolean,
    val unlockGranted: Boolean,
    val unlockReason: String,
    val unlockedLevelId: String? = null,
    val preMatchHighestUnlockedLevel: Int = 1,
    val postMatchHighestUnlockedLevel: Int = 1,
    val coinsGranted: Int = 0,
    val gemsGranted: Int = 0,
    val walletCoins: Int? = null,
    val walletGems: Int? = null
)

data class CoopCampaignState(
    val teamState: PlayerTeamState = PlayerTeamState(),
    val selectedLevelId: String = "level-1",
    val leaderId: String = "",
    val serverEndpointConfigured: Boolean = false,
    val dedicatedServerWsUrl: String? = null,
    val activeMatch: CoopMatchAssignment? = null
)

internal object CoopCampaignParsers {
    private fun JSONObject.optNullableString(key: String): String? {
        if (isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    fun parseCoopState(root: JSONObject?): CoopCampaignState {
        if (root == null) return CoopCampaignState()
        val stateObj = root.optJSONObject("coop_state") ?: root
        val teamState = Stage1SocialParsers.parseTeamState(stateObj.optJSONObject("team_state"))
        val selectedLevelId = stateObj.optNullableString("selected_level_id")
            ?: teamState.selectedLevelId
            ?: "level-1"
        val leaderId = stateObj.optNullableString("leader_id") ?: teamState.leaderId
        val serverConfigured = stateObj.optBoolean("server_endpoint_configured", false)
        val serverWsUrl = stateObj.optNullableString("dedicated_server_ws_url")
        val activeMatch = parseMatchAssignment(stateObj.optJSONObject("active_match"))
        return CoopCampaignState(
            teamState = teamState,
            selectedLevelId = selectedLevelId,
            leaderId = leaderId,
            serverEndpointConfigured = serverConfigured,
            dedicatedServerWsUrl = serverWsUrl,
            activeMatch = activeMatch
        )
    }

    fun parseMatchAssignment(obj: JSONObject?): CoopMatchAssignment? {
        if (obj == null) return null
        val matchId = obj.optNullableString("match_id") ?: return null
        val participantsArr = obj.optJSONArray("participants") ?: JSONArray()
        val participants = buildList {
            for (i in 0 until participantsArr.length()) {
                val p = participantsArr.optJSONObject(i) ?: continue
                val uid = p.optNullableString("user_id") ?: continue
                add(
                    CoopParticipantInfo(
                        userId = uid,
                        username = p.optNullableString("username") ?: "DragonHero",
                        role = p.optNullableString("role") ?: "MEMBER",
                        connectionStatus = p.optNullableString("connection_status") ?: "PREPARING",
                        preMatchHighestLevel = p.optInt("pre_match_highest_level", 1).coerceAtLeast(1),
                        eligibleForUnlock = p.optBoolean("eligible_for_unlock", false)
                    )
                )
            }
        }
        val snapObj = obj.optJSONObject("my_snapshot")
        val mySnapshot = if (snapObj != null) {
            CoopMatchSnapshotInfo(
                matchId = snapObj.optNullableString("match_id") ?: matchId,
                userId = snapObj.optNullableString("user_id") ?: "",
                preMatchHighestUnlockedLevel = snapObj.optInt("pre_match_highest_unlocked_level", 1).coerceAtLeast(1),
                preMatchSelectedLevelUnlocked = snapObj.optBoolean("pre_match_selected_level_unlocked", false),
                teamLeaderId = snapObj.optNullableString("team_leader_id") ?: "",
                selectedLevelId = snapObj.optNullableString("selected_level_id") ?: "level-1",
                selectedLevelNumber = snapObj.optInt("selected_level_number", 1).coerceAtLeast(1),
                eligibleForUnlock = snapObj.optBoolean("eligible_for_unlock", false),
                snapshotCapturedAt = snapObj.optNullableString("snapshot_captured_at") ?: ""
            )
        } else {
            null
        }
        return CoopMatchAssignment(
            matchId = matchId,
            teamId = obj.optNullableString("team_id"),
            leaderId = obj.optNullableString("leader_id") ?: "",
            teamMode = obj.optNullableString("team_mode")?.uppercase() ?: "SOLO",
            maxCapacity = obj.optInt("max_capacity", 1).coerceIn(1, 4),
            levelId = obj.optNullableString("level_id") ?: "level-1",
            levelNumber = obj.optInt("level_number", 1).coerceAtLeast(1),
            status = obj.optNullableString("status")?.uppercase() ?: "PREPARING",
            dedicatedServerRequired = obj.optBoolean("dedicated_server_required", true),
            dedicatedServerUrl = obj.optNullableString("dedicated_server_url"),
            abortReason = obj.optNullableString("abort_reason"),
            createdAt = obj.optNullableString("created_at") ?: "",
            startedAt = obj.optNullableString("started_at"),
            participants = participants,
            mySnapshot = mySnapshot
        )
    }

    fun parseCompletionOutcome(root: JSONObject): CoopCompletionOutcome {
        val rewards = root.optJSONObject("rewards")
        val wallet = root.optJSONObject("wallet")
        return CoopCompletionOutcome(
            matchId = root.optNullableString("match_id") ?: "",
            levelId = root.optNullableString("level_id") ?: "level-1",
            levelNumber = root.optInt("level_number", 1).coerceAtLeast(1),
            eligibleForUnlock = root.optBoolean("eligible_for_unlock", false),
            unlockGranted = root.optBoolean("unlock_granted", false),
            unlockReason = root.optNullableString("unlock_reason") ?: "",
            unlockedLevelId = root.optNullableString("unlocked_level_id"),
            preMatchHighestUnlockedLevel = root.optInt("pre_match_highest_unlocked_level", 1).coerceAtLeast(1),
            postMatchHighestUnlockedLevel = root.optInt("post_match_highest_unlocked_level", 1).coerceAtLeast(1),
            coinsGranted = rewards?.optInt("coins", 0) ?: 0,
            gemsGranted = rewards?.optInt("gems", 0) ?: 0,
            walletCoins = wallet?.takeIf { !it.isNull("coins") }?.optInt("coins"),
            walletGems = wallet?.takeIf { !it.isNull("gems") }?.optInt("gems")
        )
    }
}
