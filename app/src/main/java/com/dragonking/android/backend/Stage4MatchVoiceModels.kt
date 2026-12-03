package com.dragonking.android.backend

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class MatchParticipantLifeState {
    ALIVE,
    ELIMINATED,
    SPECTATOR,
    LEFT;

    val isSpectating: Boolean get() = this == ELIMINATED || this == SPECTATOR

    companion object {
        fun fromRaw(raw: String?): MatchParticipantLifeState = when (raw?.trim()?.uppercase()) {
            "ELIMINATED" -> ELIMINATED
            "SPECTATOR" -> SPECTATOR
            "LEFT" -> LEFT
            else -> ALIVE
        }
    }
}

enum class MatchParticipantConnectionState {
    PREPARING,
    READY,
    CONNECTED,
    DISCONNECTED,
    LEFT;

    companion object {
        fun fromRaw(raw: String?): MatchParticipantConnectionState = when (raw?.trim()?.uppercase()) {
            "PREPARING" -> PREPARING
            "READY" -> READY
            "DISCONNECTED" -> DISCONNECTED
            "LEFT" -> LEFT
            else -> CONNECTED
        }
    }
}

enum class PlayerReportReason(val code: String, val label: String) {
    TOXIC_BEHAVIOR("TOXIC_BEHAVIOR", "Toxic Behavior"),
    GRIEFING("GRIEFING", "Griefing / Sabotage"),
    CHEATING("CHEATING", "Cheating / Exploiting"),
    VOICE_ABUSE("VOICE_ABUSE", "Voice Abuse"),
    INAPPROPRIATE_NAME("INAPPROPRIATE_NAME", "Inappropriate Name"),
    OTHER("OTHER", "Other")
}

data class MatchParticipantLifecycle(
    val userId: String,
    val playerUid: String = "",
    val username: String = "DragonHero",
    val avatarId: String = "avatar_red_dragon",
    val role: String = "MEMBER",
    val playerNumber: Int = 1,
    val connectionStatus: MatchParticipantConnectionState = MatchParticipantConnectionState.CONNECTED,
    val heartsRemaining: Int = 3,
    val maxHearts: Int = 3,
    val lifeState: MatchParticipantLifeState = MatchParticipantLifeState.ALIVE,
    val explicitLeave: Boolean = false,
    val reconnectAllowed: Boolean = true,
    val protectedUntilIso: String? = null,
    val posX: Float = 32f,
    val posY: Float = 140f,
    val checkpointId: String? = null,
    val spectatingTargetUserId: String? = null,
    val reconnectToken: String? = null,
    val reconnectTokenVersion: Int = 1
) {
    val isEligibleSpectateTarget: Boolean
        get() = lifeState == MatchParticipantLifeState.ALIVE &&
            heartsRemaining > 0 &&
            !explicitLeave &&
            connectionStatus != MatchParticipantConnectionState.LEFT
}

data class MatchRoundResult(
    val outcome: String = "DEFEAT_ALL_ELIMINATED",
    val endedAtIso: String = "",
    val activeSurvivorsCount: Int = 0,
    val eliminatedCount: Int = 0,
    val endServerTick: Long = 0L
)

data class MatchLifecycleSnapshot(
    val matchId: String,
    val teamId: String? = null,
    val leaderId: String = "",
    val teamMode: String = "SOLO",
    val levelId: String = "level-1",
    val levelNumber: Int = 1,
    val status: String = "ACTIVE",
    val roundStatus: String = "ACTIVE",
    val roundEndedAtIso: String? = null,
    val roundEndReason: String? = null,
    val reconnectGraceSeconds: Int = 45,
    val reconnectWindowSeconds: Int = 180,
    val serverTick: Long = 0L,
    val checkpointId: String? = null,
    val objectiveProgressJson: String = "{}",
    val worldStateJson: String = "{}",
    val roundResult: MatchRoundResult? = null,
    val participants: List<MatchParticipantLifecycle> = emptyList()
) {
    val isActiveMatch: Boolean
        get() = status.equals("ACTIVE", ignoreCase = true) && roundStatus.equals("ACTIVE", ignoreCase = true)

    fun activeAliveSurvivors(): List<MatchParticipantLifecycle> =
        participants.filter { it.isEligibleSpectateTarget }.sortedBy { it.playerNumber }

    fun participantById(userId: String): MatchParticipantLifecycle? =
        participants.firstOrNull { it.userId == userId }
}

data class AuthoritativeRestoredMatchState(
    val matchId: String,
    val userId: String,
    val playerNumber: Int = 1,
    val levelId: String = "level-1",
    val levelNumber: Int = 1,
    val teamMode: String = "SOLO",
    val posX: Float = 32f,
    val posY: Float = 140f,
    val checkpointId: String? = null,
    val heartsRemaining: Int = 3,
    val maxHearts: Int = 3,
    val lifeState: MatchParticipantLifeState = MatchParticipantLifeState.ALIVE,
    val itemsJson: String = "[]",
    val objectiveProgressJson: String = "{}",
    val worldStateJson: String = "{}",
    val serverTick: Long = 0L,
    val spectatingTargetUserId: String? = null,
    val reconnectToken: String? = null,
    val reconnectTokenVersion: Int = 1,
    val staleClientRejected: Boolean = false,
    val lifecycleSnapshot: MatchLifecycleSnapshot? = null
)

data class ExplicitLeaveResult(
    val matchId: String,
    val userId: String,
    val idempotent: Boolean = false,
    val explicitLeave: Boolean = true,
    val reconnectAllowed: Boolean = false,
    val roundEnded: Boolean = false,
    val lifecycleSnapshot: MatchLifecycleSnapshot? = null
)

data class MatchHeartChangeResult(
    val matchId: String,
    val userId: String,
    val heartsRemaining: Int,
    val maxHearts: Int,
    val lifeState: MatchParticipantLifeState,
    val spectatingTargetUserId: String? = null,
    val roundEnded: Boolean = false,
    val lifecycleSnapshot: MatchLifecycleSnapshot? = null
)

data class PlayerReportSubmissionResult(
    val reportId: String,
    val status: String = "PENDING_REVIEW",
    val message: String = "Report submitted for moderation review"
)

data class ActiveMatchRecoveryRecord(
    val matchId: String,
    val userId: String,
    val teamId: String? = null,
    val teamMode: String = "SOLO",
    val levelId: String = "level-1",
    val reconnectToken: String = "",
    val lastServerTick: Long = 0L,
    val explicitLeft: Boolean = false,
    val savedAtEpochMillis: Long = System.currentTimeMillis()
)

/**
 * Durable active-match recovery persistence across app restarts / process deaths / crashes.
 * Cleared explicitly when the player confirms LEAVE MATCH or when the match ends.
 */
class ActiveMatchRecoveryStore(context: Context? = null) {
    private val prefs = context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    @Volatile
    private var memoryRecord: ActiveMatchRecoveryRecord? = null

    fun save(record: ActiveMatchRecoveryRecord) {
        memoryRecord = record
        prefs?.edit()?.apply {
            putString(KEY_MATCH_ID, record.matchId)
            putString(KEY_USER_ID, record.userId)
            putString(KEY_TEAM_ID, record.teamId)
            putString(KEY_TEAM_MODE, record.teamMode)
            putString(KEY_LEVEL_ID, record.levelId)
            putString(KEY_RECONNECT_TOKEN, record.reconnectToken)
            putLong(KEY_LAST_TICK, record.lastServerTick)
            putBoolean(KEY_EXPLICIT_LEFT, record.explicitLeft)
            putLong(KEY_SAVED_AT, record.savedAtEpochMillis)
            apply()
        }
    }

    fun load(): ActiveMatchRecoveryRecord? {
        val p = prefs ?: return memoryRecord
        val matchId = p.getString(KEY_MATCH_ID, null)?.takeIf { it.isNotBlank() } ?: return memoryRecord
        val userId = p.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() } ?: return memoryRecord
        return ActiveMatchRecoveryRecord(
            matchId = matchId,
            userId = userId,
            teamId = p.getString(KEY_TEAM_ID, null),
            teamMode = p.getString(KEY_TEAM_MODE, "SOLO") ?: "SOLO",
            levelId = p.getString(KEY_LEVEL_ID, "level-1") ?: "level-1",
            reconnectToken = p.getString(KEY_RECONNECT_TOKEN, "") ?: "",
            lastServerTick = p.getLong(KEY_LAST_TICK, 0L),
            explicitLeft = p.getBoolean(KEY_EXPLICIT_LEFT, false),
            savedAtEpochMillis = p.getLong(KEY_SAVED_AT, 0L)
        ).also { memoryRecord = it }
    }

    fun updateServerTick(tick: Long, reconnectToken: String? = null) {
        val current = load() ?: return
        save(
            current.copy(
                lastServerTick = maxOf(current.lastServerTick, tick),
                reconnectToken = reconnectToken?.takeIf { it.isNotBlank() } ?: current.reconnectToken,
                savedAtEpochMillis = System.currentTimeMillis()
            )
        )
    }

    fun markExplicitLeaveAndClear() {
        memoryRecord = null
        prefs?.edit()?.clear()?.apply()
    }

    companion object {
        private const val PREFS_NAME = "dragon_king_active_match_recovery"
        private const val KEY_MATCH_ID = "match_id"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_TEAM_ID = "team_id"
        private const val KEY_TEAM_MODE = "team_mode"
        private const val KEY_LEVEL_ID = "level_id"
        private const val KEY_RECONNECT_TOKEN = "reconnect_token"
        private const val KEY_LAST_TICK = "last_server_tick"
        private const val KEY_EXPLICIT_LEFT = "explicit_left"
        private const val KEY_SAVED_AT = "saved_at_epoch_ms"
    }
}

// -----------------------------------------------------------------------------
// Batch C — Team Voice Chat Models
// -----------------------------------------------------------------------------

enum class VoiceConnectionStatus(val label: String) {
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    MUTED("Muted"),
    DISCONNECTED("Disconnected");

    companion object {
        fun fromRaw(raw: String?): VoiceConnectionStatus = when (raw?.trim()?.uppercase()) {
            "CONNECTING" -> CONNECTING
            "CONNECTED" -> CONNECTED
            "MUTED" -> MUTED
            else -> DISCONNECTED
        }
    }
}

enum class VoiceAudioRoute(val label: String) {
    SPEAKER("Speaker"),
    EARPIECE("Earpiece"),
    BLUETOOTH("Bluetooth");

    companion object {
        fun fromRaw(raw: String?): VoiceAudioRoute = when (raw?.trim()?.uppercase()) {
            "EARPIECE" -> EARPIECE
            "BLUETOOTH" -> BLUETOOTH
            else -> SPEAKER
        }
    }
}

data class VoiceIceServer(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null
)

data class VoiceIceConfig(
    val turnConfigured: Boolean = false,
    val iceServers: List<VoiceIceServer> = emptyList()
)

data class VoiceParticipantSnapshot(
    val userId: String,
    val playerUid: String = "",
    val username: String = "DragonHero",
    val playerNumber: Int = 1,
    val micEnabled: Boolean = false,
    val connectionState: VoiceConnectionStatus = VoiceConnectionStatus.DISCONNECTED,
    val isSpeaking: Boolean = false,
    val audioRoute: VoiceAudioRoute = VoiceAudioRoute.SPEAKER,
    val pairwiseMuted: Boolean = false,
    val pairwiseMutedByUserId: String? = null
) {
    val playerTag: String get() = "P${playerNumber.coerceIn(1, 4)}"
}

data class VoiceRoomSnapshot(
    val roomId: String,
    val matchId: String? = null,
    val teamId: String? = null,
    val roomScope: String = "SQUAD",
    val status: String = "ACTIVE",
    val participants: List<VoiceParticipantSnapshot> = emptyList(),
    val iceConfig: VoiceIceConfig = VoiceIceConfig()
)

data class VoiceSignalMessage(
    val id: Long,
    val senderUserId: String,
    val signalType: String,
    val payloadJson: String = "{}",
    val createdAtIso: String = ""
)

data class VoicePairwiseMuteResult(
    val roomId: String,
    val userLowId: String,
    val userHighId: String,
    val muted: Boolean,
    val bidirectional: Boolean = true,
    val voiceRoom: VoiceRoomSnapshot? = null
)

internal object Stage4BackendParsers {
    private fun JSONObject.optNullableString(key: String): String? {
        if (isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    fun parseLifecycleSnapshot(root: JSONObject?): MatchLifecycleSnapshot? {
        if (root == null) return null
        val obj = root.optJSONObject("lifecycle_state") ?: root
        val matchId = obj.optNullableString("match_id") ?: return null
        val partArr = obj.optJSONArray("participants") ?: JSONArray()
        val participants = buildList {
            for (i in 0 until partArr.length()) {
                val p = partArr.optJSONObject(i) ?: continue
                val uid = p.optNullableString("user_id") ?: continue
                add(
                    MatchParticipantLifecycle(
                        userId = uid,
                        playerUid = p.optNullableString("player_uid") ?: "",
                        username = p.optNullableString("username") ?: "DragonHero",
                        avatarId = p.optNullableString("avatar_id") ?: "avatar_red_dragon",
                        role = p.optNullableString("role") ?: "MEMBER",
                        playerNumber = p.optInt("player_number", 1).coerceIn(1, 4),
                        connectionStatus = MatchParticipantConnectionState.fromRaw(p.optNullableString("connection_status")),
                        heartsRemaining = p.optInt("hearts_remaining", 3).coerceIn(0, 5),
                        maxHearts = p.optInt("max_hearts", 3).coerceIn(3, 5),
                        lifeState = MatchParticipantLifeState.fromRaw(p.optNullableString("life_state")),
                        explicitLeave = p.optBoolean("explicit_leave", false),
                        reconnectAllowed = p.optBoolean("reconnect_allowed", true),
                        protectedUntilIso = p.optNullableString("protected_until"),
                        posX = p.optDouble("pos_x", 32.0).toFloat(),
                        posY = p.optDouble("pos_y", 140.0).toFloat(),
                        checkpointId = p.optNullableString("checkpoint_id"),
                        spectatingTargetUserId = p.optNullableString("spectating_target_user_id"),
                        reconnectToken = p.optNullableString("reconnect_token"),
                        reconnectTokenVersion = p.optInt("reconnect_token_version", 1)
                    )
                )
            }
        }
        val rrObj = obj.optJSONObject("round_result")
        val roundResult = if (rrObj != null && rrObj.length() > 0 && rrObj.has("outcome")) {
            MatchRoundResult(
                outcome = rrObj.optNullableString("outcome") ?: "DEFEAT_ALL_ELIMINATED",
                endedAtIso = rrObj.optNullableString("ended_at") ?: "",
                activeSurvivorsCount = rrObj.optInt("active_survivors_count", 0),
                eliminatedCount = rrObj.optInt("eliminated_count", 0),
                endServerTick = rrObj.optLong("end_server_tick", 0L)
            )
        } else null

        return MatchLifecycleSnapshot(
            matchId = matchId,
            teamId = obj.optNullableString("team_id"),
            leaderId = obj.optNullableString("leader_id") ?: "",
            teamMode = obj.optNullableString("team_mode")?.uppercase() ?: "SOLO",
            levelId = obj.optNullableString("level_id") ?: "level-1",
            levelNumber = obj.optInt("level_number", 1).coerceAtLeast(1),
            status = obj.optNullableString("status")?.uppercase() ?: "ACTIVE",
            roundStatus = obj.optNullableString("round_status")?.uppercase() ?: "ACTIVE",
            roundEndedAtIso = obj.optNullableString("round_ended_at"),
            roundEndReason = obj.optNullableString("round_end_reason"),
            reconnectGraceSeconds = obj.optInt("reconnect_grace_seconds", 45).coerceAtLeast(10),
            reconnectWindowSeconds = obj.optInt("reconnect_window_seconds", 180).coerceAtLeast(30),
            serverTick = obj.optLong("server_tick", 0L),
            checkpointId = obj.optNullableString("checkpoint_id"),
            objectiveProgressJson = obj.optJSONObject("objective_progress_json")?.toString() ?: "{}",
            worldStateJson = obj.optJSONObject("world_state_json")?.toString() ?: "{}",
            roundResult = roundResult,
            participants = participants
        )
    }

    fun parseRestoredState(root: JSONObject): AuthoritativeRestoredMatchState? {
        val stateObj = root.optJSONObject("authoritative_state") ?: return null
        val matchId = stateObj.optNullableString("match_id") ?: return null
        val userId = stateObj.optNullableString("user_id") ?: return null
        return AuthoritativeRestoredMatchState(
            matchId = matchId,
            userId = userId,
            playerNumber = stateObj.optInt("player_number", 1).coerceIn(1, 4),
            levelId = stateObj.optNullableString("level_id") ?: "level-1",
            levelNumber = stateObj.optInt("level_number", 1).coerceAtLeast(1),
            teamMode = stateObj.optNullableString("team_mode")?.uppercase() ?: "SOLO",
            posX = stateObj.optDouble("pos_x", 32.0).toFloat(),
            posY = stateObj.optDouble("pos_y", 140.0).toFloat(),
            checkpointId = stateObj.optNullableString("checkpoint_id"),
            heartsRemaining = stateObj.optInt("hearts_remaining", 3).coerceIn(0, 5),
            maxHearts = stateObj.optInt("max_hearts", 3).coerceIn(3, 5),
            lifeState = MatchParticipantLifeState.fromRaw(stateObj.optNullableString("life_state")),
            itemsJson = stateObj.optJSONArray("items_json")?.toString() ?: "[]",
            objectiveProgressJson = stateObj.optJSONObject("objective_progress_json")?.toString() ?: "{}",
            worldStateJson = stateObj.optJSONObject("world_state_json")?.toString() ?: "{}",
            serverTick = stateObj.optLong("server_tick", 0L),
            spectatingTargetUserId = stateObj.optNullableString("spectating_target_user_id"),
            reconnectToken = stateObj.optNullableString("reconnect_token"),
            reconnectTokenVersion = stateObj.optInt("reconnect_token_version", 1),
            staleClientRejected = root.optBoolean("stale_client_rejected", false),
            lifecycleSnapshot = parseLifecycleSnapshot(root)
        )
    }

    fun parseIceConfig(obj: JSONObject?): VoiceIceConfig {
        if (obj == null) return VoiceIceConfig()
        val arr = obj.optJSONArray("ice_servers") ?: JSONArray()
        val servers = buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val urlsArr = s.optJSONArray("urls")
                val urls = buildList {
                    if (urlsArr != null) {
                        for (j in 0 until urlsArr.length()) {
                            val u = urlsArr.optString(j)
                            if (u.isNotBlank()) add(u)
                        }
                    } else {
                        val single = s.optNullableString("urls")
                        if (!single.isNullOrBlank()) add(single)
                    }
                }
                if (urls.isNotEmpty()) {
                    add(
                        VoiceIceServer(
                            urls = urls,
                            username = s.optNullableString("username"),
                            credential = s.optNullableString("credential")
                        )
                    )
                }
            }
        }
        return VoiceIceConfig(
            turnConfigured = obj.optBoolean("turn_configured", false),
            iceServers = servers
        )
    }

    fun parseVoiceRoom(root: JSONObject?): VoiceRoomSnapshot? {
        if (root == null) return null
        val obj = root.optJSONObject("voice_room") ?: root
        val roomId = obj.optNullableString("room_id") ?: return null
        val partArr = obj.optJSONArray("participants") ?: JSONArray()
        val participants = buildList {
            for (i in 0 until partArr.length()) {
                val p = partArr.optJSONObject(i) ?: continue
                val uid = p.optNullableString("user_id") ?: continue
                add(
                    VoiceParticipantSnapshot(
                        userId = uid,
                        playerUid = p.optNullableString("player_uid") ?: "",
                        username = p.optNullableString("username") ?: "DragonHero",
                        playerNumber = p.optInt("player_number", 1).coerceIn(1, 4),
                        micEnabled = p.optBoolean("mic_enabled", false),
                        connectionState = VoiceConnectionStatus.fromRaw(p.optNullableString("connection_state")),
                        isSpeaking = p.optBoolean("is_speaking", false),
                        audioRoute = VoiceAudioRoute.fromRaw(p.optNullableString("audio_route")),
                        pairwiseMuted = p.optBoolean("pairwise_muted", false),
                        pairwiseMutedByUserId = p.optNullableString("pairwise_muted_by_user_id")
                    )
                )
            }
        }
        return VoiceRoomSnapshot(
            roomId = roomId,
            matchId = obj.optNullableString("match_id"),
            teamId = obj.optNullableString("team_id"),
            roomScope = obj.optNullableString("room_scope")?.uppercase() ?: "SQUAD",
            status = obj.optNullableString("status")?.uppercase() ?: "ACTIVE",
            participants = participants,
            iceConfig = parseIceConfig(obj.optJSONObject("ice_config"))
        )
    }

    fun parseVoiceSignals(root: JSONObject?): List<VoiceSignalMessage> {
        val arr = root?.optJSONArray("signals") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val sender = s.optNullableString("sender_user_id") ?: continue
                add(
                    VoiceSignalMessage(
                        id = s.optLong("id", 0L),
                        senderUserId = sender,
                        signalType = s.optNullableString("signal_type")?.uppercase() ?: continue,
                        payloadJson = s.optJSONObject("payload_json")?.toString() ?: "{}",
                        createdAtIso = s.optNullableString("created_at") ?: ""
                    )
                )
            }
        }
    }
}
