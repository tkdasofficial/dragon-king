package com.dragonking.android.backend

import com.dragonking.android.ui.TeamMode
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import kotlin.math.max

enum class Stage5ModeKind {
    CAMPAIGN,
    COOP,
    PVP
}

data class Stage5ProgressionConfig(
    val distanceChunkPx: Float = 120f,
    val afkWarningSeconds: Int = 20,
    val afkThresholdSeconds: Int = 35
)

data class ActivityContributionPayload(
    val sessionKey: String,
    val modeKind: Stage5ModeKind,
    val levelId: String? = null,
    val pvpMatchId: String? = null,
    val campaignMatchId: String? = null,
    val maxForwardX: Double = 0.0,
    val enemyBasicIds: List<String> = emptyList(),
    val enemyEliteIds: List<String> = emptyList(),
    val bossIds: List<String> = emptyList(),
    val coinIds: List<String> = emptyList(),
    val objectiveIds: List<String> = emptyList(),
    val secretIds: List<String> = emptyList(),
    val puzzleIds: List<String> = emptyList(),
    val idleSeconds: Int = 0,
    val meaningfulActions: Int = 0,
    val distinctInputKinds: Int = 0,
    val maxConsecutiveSameInput: Int = 0,
    val isSpectator: Boolean = false,
    val isLosingTeam: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject()
        .put("session_key", sessionKey)
        .put("mode_kind", modeKind.name)
        .apply {
            if (!levelId.isNullOrBlank()) put("level_id", levelId)
            if (!pvpMatchId.isNullOrBlank()) put("pvp_match_id", pvpMatchId)
            if (!campaignMatchId.isNullOrBlank()) put("campaign_match_id", campaignMatchId)
        }
        .put("max_forward_x", maxForwardX.coerceAtLeast(0.0))
        .put("enemy_basic_ids", JSONArray(enemyBasicIds))
        .put("enemy_elite_ids", JSONArray(enemyEliteIds))
        .put("boss_ids", JSONArray(bossIds))
        .put("coin_ids", JSONArray(coinIds))
        .put("objective_ids", JSONArray(objectiveIds))
        .put("secret_ids", JSONArray(secretIds))
        .put("puzzle_ids", JSONArray(puzzleIds))
        .put("idle_seconds", idleSeconds.coerceAtLeast(0))
        .put("meaningful_actions", meaningfulActions.coerceAtLeast(0))
        .put("distinct_input_kinds", distinctInputKinds.coerceAtLeast(0))
        .put("max_consecutive_same_input", maxConsecutiveSameInput.coerceAtLeast(0))
        .put("is_spectator", isSpectator)
        .put("is_losing_team", isLosingTeam)
}

data class ActivityXpBreakdown(
    val distanceXp: Int = 0,
    val enemyBasicXp: Int = 0,
    val enemyEliteXp: Int = 0,
    val enemyBossXp: Int = 0,
    val coinXp: Int = 0,
    val objectiveXp: Int = 0,
    val secretXp: Int = 0,
    val puzzleXp: Int = 0
)

data class ActivityXpGrantResult(
    val sessionKey: String,
    val isAfkIneligible: Boolean,
    val afkReason: String?,
    val xpAwarded: Int,
    val breakdown: ActivityXpBreakdown,
    val maxForwardX: Double,
    val leveledUp: Boolean,
    val playerXp: XpLevelBreakdown
)

enum class PvpQueueStatus {
    IDLE,
    QUEUED,
    MATCH_FOUND,
    CONFIRMED,
    IN_MATCH,
    CANCELLED,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): PvpQueueStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: IDLE
    }
}

enum class PvpMatchStatus {
    CONFIRMING,
    ACTIVE,
    COMPLETED,
    CANCELLED,
    ABORTED;

    companion object {
        fun fromRaw(raw: String?): PvpMatchStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: CANCELLED
    }
}

enum class PvpConfirmationState {
    PENDING,
    CONFIRMED,
    DECLINED,
    TIMED_OUT;

    companion object {
        fun fromRaw(raw: String?): PvpConfirmationState =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

enum class PvpMatchOutcome {
    TEAM_1_WIN,
    TEAM_2_WIN,
    DRAW,
    VOID,
    CANCELLED;

    companion object {
        fun fromRaw(raw: String?): PvpMatchOutcome =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: VOID
    }
}

data class PvpParticipantSnapshot(
    val userId: String,
    val playerUid: String,
    val username: String,
    val teamSide: Int,
    val playerSlot: Int,
    val isPartyFill: Boolean,
    val confirmationState: PvpConfirmationState,
    val isAfkIneligible: Boolean,
    val contributionScore: Int,
    val xpAwarded: Int,
    val coinsAwarded: Int
)

data class PvpMatchResultSnapshot(
    val matchId: String,
    val teamMode: TeamMode,
    val outcome: PvpMatchOutcome,
    val winnerSide: Int?,
    val winConditionType: String,
    val durationSeconds: Int,
    val settledAtIso: String
)

data class PvpMatchSnapshot(
    val matchId: String,
    val teamMode: TeamMode,
    val teamSize: Int,
    val status: PvpMatchStatus,
    val lateJoinAllowed: Boolean,
    val winConditionType: String,
    val confirmDeadlineAtIso: String,
    val confirmRemainingSeconds: Int,
    val startedAtIso: String?,
    val endedAtIso: String?,
    val myTeamSide: Int?,
    val participants: List<PvpParticipantSnapshot>,
    val result: PvpMatchResultSnapshot?
)

data class PvpQueueTicket(
    val queueId: String,
    val teamMode: TeamMode,
    val teamSize: Int,
    val measuredLatencyMs: Int?,
    val status: PvpQueueStatus,
    val matchedPvpMatchId: String?,
    val joinedAtIso: String,
    val expiresAtIso: String,
    val elapsedQueueSeconds: Int
)

data class PvpMatchmakingStateSnapshot(
    val queueTicket: PvpQueueTicket? = null,
    val activeMatch: PvpMatchSnapshot? = null,
    val partyMemberCount: Int = 1,
    val confirmTimeoutSeconds: Int = 20
) {
    val isQueued: Boolean
        get() = queueTicket?.status == PvpQueueStatus.QUEUED
    val isConfirmingMatch: Boolean
        get() = activeMatch?.status == PvpMatchStatus.CONFIRMING
    val isActiveMatch: Boolean
        get() = activeMatch?.status == PvpMatchStatus.ACTIVE
}

data class PvpMatchHistoryEntry(
    val matchId: String,
    val teamMode: TeamMode,
    val personalResult: String,
    val outcome: PvpMatchOutcome,
    val winConditionType: String,
    val durationSeconds: Int,
    val myTeamSide: Int,
    val isPartyFill: Boolean,
    val isAfkIneligible: Boolean,
    val contributionScore: Int,
    val xpAwarded: Int,
    val coinsAwarded: Int,
    val settledAtIso: String
)

object Stage5BackendParsers {

    fun parseProgressionConfig(obj: JSONObject?): Stage5ProgressionConfig {
        if (obj == null) return Stage5ProgressionConfig()
        return Stage5ProgressionConfig(
            distanceChunkPx = obj.optDouble("distance_chunk_px", 120.0).toFloat().coerceAtLeast(24f),
            afkWarningSeconds = obj.optInt("afk_warning_seconds", 20).coerceIn(5, 120),
            afkThresholdSeconds = obj.optInt("afk_threshold_seconds", 35).coerceIn(10, 180)
        )
    }

    fun parseActivityXpGrantResult(obj: JSONObject?): ActivityXpGrantResult? {
        if (obj == null) return null
        val bdObj = obj.optJSONObject("breakdown")
        val breakdown = ActivityXpBreakdown(
            distanceXp = bdObj?.optInt("distance_xp", 0) ?: 0,
            enemyBasicXp = bdObj?.optInt("enemy_basic_xp", 0) ?: 0,
            enemyEliteXp = bdObj?.optInt("enemy_elite_xp", 0) ?: 0,
            enemyBossXp = bdObj?.optInt("enemy_boss_xp", 0) ?: 0,
            coinXp = bdObj?.optInt("coin_xp", 0) ?: 0,
            objectiveXp = bdObj?.optInt("objective_xp", 0) ?: 0,
            secretXp = bdObj?.optInt("secret_xp", 0) ?: 0,
            puzzleXp = bdObj?.optInt("puzzle_xp", 0) ?: 0
        )
        val xpObj = obj.optJSONObject("player_xp")
        val totalXp = xpObj?.optLong("total_xp", 0L)?.coerceAtLeast(0L) ?: 0L
        return ActivityXpGrantResult(
            sessionKey = obj.optString("session_key", ""),
            isAfkIneligible = obj.optBoolean("is_afk_ineligible", false),
            afkReason = obj.optString("afk_reason").takeIf { it.isNotBlank() && it != "null" },
            xpAwarded = obj.optInt("xp_awarded", 0).coerceAtLeast(0),
            breakdown = breakdown,
            maxForwardX = obj.optDouble("max_forward_x", 0.0).coerceAtLeast(0.0),
            leveledUp = obj.optBoolean("leveled_up", false),
            playerXp = PlayerXpCalculator.computeBreakdown(totalXp)
        )
    }

    fun parsePvpMatchmakingState(obj: JSONObject?): PvpMatchmakingStateSnapshot {
        if (obj == null) return PvpMatchmakingStateSnapshot()
        val serverNowMs = parseIsoMillis(obj.optString("server_time")) ?: System.currentTimeMillis()
        val mmCfg = obj.optJSONObject("matchmaking_config")
        val confirmTimeoutSec = mmCfg?.optInt("confirm_timeout_seconds", 20)?.coerceIn(10, 60) ?: 20
        val partyCount = obj.optInt("party_member_count", 1).coerceIn(1, 4)

        val qObj = obj.optJSONObject("queue")
        val queueTicket = qObj?.let { q ->
            val joinedIso = q.optString("joined_at", "")
            val joinedMs = parseIsoMillis(joinedIso) ?: serverNowMs
            val elapsedSec = ((serverNowMs - joinedMs) / 1000L).toInt().coerceAtLeast(0)
            PvpQueueTicket(
                queueId = q.optString("id", ""),
                teamMode = parseTeamMode(q.optString("team_mode")),
                teamSize = q.optInt("team_size", 1).coerceIn(1, 4),
                measuredLatencyMs = if (q.isNull("measured_latency_ms")) null else q.optInt("measured_latency_ms"),
                status = PvpQueueStatus.fromRaw(q.optString("status")),
                matchedPvpMatchId = q.optString("matched_pvp_match_id").takeIf { it.isNotBlank() && it != "null" },
                joinedAtIso = joinedIso,
                expiresAtIso = q.optString("expires_at", ""),
                elapsedQueueSeconds = elapsedSec
            )
        }

        val mObj = obj.optJSONObject("match")
        val activeMatch = mObj?.let { m ->
            val deadlineIso = m.optString("confirm_deadline_at", "")
            val deadlineMs = parseIsoMillis(deadlineIso) ?: serverNowMs
            val remainingSec = max(0, ((deadlineMs - serverNowMs) / 1000L).toInt())
            val winCfgObj = m.optJSONObject("win_condition_config")
            val winCondType = winCfgObj?.optString("mode", "CONFIGURABLE_PENDING") ?: "CONFIGURABLE_PENDING"

            val partsArr = m.optJSONArray("participants") ?: JSONArray()
            val participants = buildList {
                for (i in 0 until partsArr.length()) {
                    val p = partsArr.optJSONObject(i) ?: continue
                    add(
                        PvpParticipantSnapshot(
                            userId = p.optString("user_id", ""),
                            playerUid = p.optString("player_uid", ""),
                            username = p.optString("username", "DragonHero"),
                            teamSide = p.optInt("team_side", 1).coerceIn(1, 2),
                            playerSlot = p.optInt("player_slot", 1).coerceIn(1, 4),
                            isPartyFill = p.optBoolean("is_party_fill", false),
                            confirmationState = PvpConfirmationState.fromRaw(p.optString("confirmation_state")),
                            isAfkIneligible = p.optBoolean("is_afk_ineligible", false),
                            contributionScore = p.optInt("contribution_score", 0),
                            xpAwarded = p.optInt("xp_awarded", 0),
                            coinsAwarded = p.optInt("coins_awarded", 0)
                        )
                    )
                }
            }

            val rObj = m.optJSONObject("result")
            val resultSnapshot = rObj?.let { r ->
                PvpMatchResultSnapshot(
                    matchId = r.optString("match_id", m.optString("match_id", "")),
                    teamMode = parseTeamMode(r.optString("team_mode", m.optString("team_mode"))),
                    outcome = PvpMatchOutcome.fromRaw(r.optString("outcome")),
                    winnerSide = if (r.isNull("winner_side")) null else r.optInt("winner_side"),
                    winConditionType = r.optString("win_condition_type", "CONFIGURABLE_PENDING"),
                    durationSeconds = r.optInt("duration_seconds", 0).coerceAtLeast(0),
                    settledAtIso = r.optString("settled_at", "")
                )
            }

            PvpMatchSnapshot(
                matchId = m.optString("match_id", ""),
                teamMode = parseTeamMode(m.optString("team_mode")),
                teamSize = m.optInt("team_size", 1).coerceIn(1, 4),
                status = PvpMatchStatus.fromRaw(m.optString("status")),
                lateJoinAllowed = m.optBoolean("late_join_allowed", false),
                winConditionType = winCondType,
                confirmDeadlineAtIso = deadlineIso,
                confirmRemainingSeconds = remainingSec,
                startedAtIso = m.optString("started_at").takeIf { it.isNotBlank() && it != "null" },
                endedAtIso = m.optString("ended_at").takeIf { it.isNotBlank() && it != "null" },
                myTeamSide = if (m.isNull("my_team_side")) null else m.optInt("my_team_side"),
                participants = participants,
                result = resultSnapshot
            )
        }

        return PvpMatchmakingStateSnapshot(
            queueTicket = queueTicket,
            activeMatch = activeMatch,
            partyMemberCount = partyCount,
            confirmTimeoutSeconds = confirmTimeoutSec
        )
    }

    fun parsePvpHistory(obj: JSONObject?): List<PvpMatchHistoryEntry> {
        val arr = obj?.optJSONArray("history") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val h = arr.optJSONObject(i) ?: continue
                add(
                    PvpMatchHistoryEntry(
                        matchId = h.optString("match_id", ""),
                        teamMode = parseTeamMode(h.optString("team_mode")),
                        personalResult = h.optString("personal_result", "DRAW"),
                        outcome = PvpMatchOutcome.fromRaw(h.optString("outcome")),
                        winConditionType = h.optString("win_condition_type", "CONFIGURABLE_PENDING"),
                        durationSeconds = h.optInt("duration_seconds", 0).coerceAtLeast(0),
                        myTeamSide = h.optInt("my_team_side", 1).coerceIn(1, 2),
                        isPartyFill = h.optBoolean("is_party_fill", false),
                        isAfkIneligible = h.optBoolean("is_afk_ineligible", false),
                        contributionScore = h.optInt("contribution_score", 0),
                        xpAwarded = h.optInt("xp_awarded", 0),
                        coinsAwarded = h.optInt("coins_awarded", 0),
                        settledAtIso = h.optString("settled_at", "")
                    )
                )
            }
        }
    }

    private fun parseTeamMode(raw: String?): TeamMode =
        TeamMode.entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: TeamMode.SOLO

    private fun parseIsoMillis(iso: String?): Long? {
        if (iso.isNullOrBlank() || iso == "null") return null
        return runCatching { Instant.parse(iso.trim()).toEpochMilli() }.getOrNull()
    }
}
