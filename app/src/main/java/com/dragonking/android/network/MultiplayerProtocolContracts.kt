package com.dragonking.android.network

import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

/**
 * Delivery guarantee hint for future multiplayer channels.
 * Note: WebSocket over TCP is inherently ordered/reliable; when a UDP/ENet/WebTransport
 * transport is introduced in Stage 3+, UNRELIABLE_SEQUENCED will map to datagrams.
 */
enum class TransportChannelReliability {
    RELIABLE_ORDERED,
    UNRELIABLE_SEQUENCED
}

data class MultiplayerEndpoint(
    val url: String,
    val matchId: String? = null,
    val reconnectToken: String? = null,
    val accessTokenProvider: (() -> String?)? = null
) {
    val isValidWebSocketUrl: Boolean
        get() = url.startsWith("wss://", ignoreCase = true) ||
            url.startsWith("ws://", ignoreCase = true)
}

/**
 * Runtime endpoint registry for the dedicated authoritative multiplayer game server.
 * Remains null until a dedicated game server is deployed; never points at Supabase REST/Edge Functions
 * and never fabricates a local simulated endpoint in production.
 */
object MultiplayerEndpointConfig {
    @Volatile
    private var configuredEndpoint: MultiplayerEndpoint? = null

    @Volatile
    private var testOverride: MultiplayerEndpoint? = null

    fun current(): MultiplayerEndpoint? = testOverride ?: configuredEndpoint

    fun configureServerEndpoint(endpoint: MultiplayerEndpoint?) {
        configuredEndpoint = endpoint?.takeIf { it.isValidWebSocketUrl }
    }

    fun setOverrideForTests(endpoint: MultiplayerEndpoint?) {
        testOverride = endpoint
    }
}

sealed interface HeartbeatWireMessage {
    val seq: Long
    val clientMonotonicNs: Long

    data class Ping(
        override val seq: Long,
        override val clientMonotonicNs: Long
    ) : HeartbeatWireMessage

    data class Pong(
        override val seq: Long,
        override val clientMonotonicNs: Long,
        val serverTimeMs: Long? = null
    ) : HeartbeatWireMessage
}

object MultiplayerMessageCodec {
    fun encodePing(ping: HeartbeatWireMessage.Ping): String =
        JSONObject().apply {
            put("type", "PING")
            put("seq", ping.seq)
            put("client_monotonic_ns", ping.clientMonotonicNs)
        }.toString()

    fun encodePong(pong: HeartbeatWireMessage.Pong): String =
        JSONObject().apply {
            put("type", "PONG")
            put("seq", pong.seq)
            put("client_monotonic_ns", pong.clientMonotonicNs)
            if (pong.serverTimeMs != null) {
                put("server_time_ms", pong.serverTimeMs)
            }
        }.toString()

    fun tryDecodeHeartbeat(raw: String): HeartbeatWireMessage? {
        if (raw.isBlank() || !raw.trimStart().startsWith("{")) return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val type = obj.optString("type").uppercase()
        val seq = obj.optLong("seq", -1L)
        val sentNs = obj.optLong("client_monotonic_ns", -1L)
        if (seq < 0L || sentNs <= 0L) return null
        return when (type) {
            "PONG" -> HeartbeatWireMessage.Pong(
                seq = seq,
                clientMonotonicNs = sentNs,
                serverTimeMs = if (obj.has("server_time_ms") && !obj.isNull("server_time_ms")) {
                    obj.optLong("server_time_ms")
                } else null
            )
            "PING" -> HeartbeatWireMessage.Ping(
                seq = seq,
                clientMonotonicNs = sentNs
            )
            else -> null
        }
    }
}

// =============================================================================
// Future Multiplayer Readiness Contracts (Stage 3 & Stage 4 — Interfaces Only)
// =============================================================================

data class PlayerStateSyncMessage(
    val playerId: String,
    val serverTick: Long,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val facingRight: Boolean,
    val animationState: String
)

data class MatchStateSyncMessage(
    val matchId: String,
    val serverTick: Long,
    val phase: String,
    val levelId: String,
    val activePlayersCount: Int
)

data class AuthoritativeCommand(
    val commandId: String,
    val commandType: String,
    val clientTick: Long,
    val payloadJson: String
)

data class ReconnectHandshakeRequest(
    val matchId: String,
    val playerId: String,
    val reconnectToken: String,
    val lastAckServerTick: Long
)

data class ReconnectHandshakeResult(
    val accepted: Boolean,
    val resumedServerTick: Long = 0L,
    val failureReason: String? = null
)

/** Stage 3+ contract for unreliable/sequenced player state replication. */
interface PlayerStateSyncChannel {
    val incomingStates: Flow<PlayerStateSyncMessage>
    suspend fun publishLocalState(state: PlayerStateSyncMessage): Boolean
}

/** Stage 3+ contract for reliable authoritative match state replication. */
interface MatchStateSyncChannel {
    val incomingMatchStates: Flow<MatchStateSyncMessage>
}

/** Stage 3+ contract for sending server-authoritative gameplay commands. */
interface AuthoritativeCommandDispatcher {
    suspend fun sendCommand(command: AuthoritativeCommand): Boolean
}

/** Stage 4 contract for match session reconnection and snapshot recovery. */
interface SessionReconnectContract {
    suspend fun attemptSessionRestore(request: ReconnectHandshakeRequest): ReconnectHandshakeResult
}
