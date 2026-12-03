package com.dragonking.android.network

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

sealed interface NetworkConnectionState {
    data object Disconnected : NetworkConnectionState
    data object Connecting : NetworkConnectionState
    data object Connected : NetworkConnectionState
    data class Reconnecting(val attempt: Int, val maxAttempts: Int) : NetworkConnectionState
    data class Failed(val reason: String) : NetworkConnectionState
}

sealed interface NetworkEvent {
    data class ConnectionStateChanged(
        val previous: NetworkConnectionState,
        val current: NetworkConnectionState
    ) : NetworkEvent

    data class LatencyUpdated(val snapshot: NetworkLatencySnapshot) : NetworkEvent
    data class HeartbeatTimeout(val seq: Long, val consecutiveTimeouts: Int) : NetworkEvent
    data class TransportFailure(val reason: String, val isRecoverable: Boolean) : NetworkEvent
}

data class NetworkStateSnapshot(
    val connectionState: NetworkConnectionState = NetworkConnectionState.Disconnected,
    val endpointConfigured: Boolean = false,
    val latencyMs: Long? = null,
    val displayPingText: String = "-- ms",
    val quality: NetworkQuality = NetworkQuality.UNAVAILABLE,
    val isStale: Boolean = true,
    val lastSuccessfulPongMonotonicNs: Long? = null,
    val consecutiveTimeouts: Int = 0,
    val packetLossRatio: Float = 0f,
    val statusDetail: String = "Dedicated multiplayer server not configured"
)

/**
 * Manages the dedicated multiplayer transport lifecycle, heartbeat PING/PONG scheduling,
 * RTT & quality calculation, reconnection backoff, background/foreground transitions, and safe cleanup.
 *
 * Completely independent from [com.dragonking.android.graphics.PixelRenderer] and
 * [com.dragonking.android.core.GameEngine].
 */
class NetworkConnectionManager(
    private val transport: MultiplayerTransport = OkHttpWebSocketTransport(),
    private val clock: MonotonicClock = SystemMonotonicClock,
    private val endpointProvider: () -> MultiplayerEndpoint? = { MultiplayerEndpointConfig.current() },
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val heartbeatIntervalMs: Long = DEFAULT_HEARTBEAT_INTERVAL_MS,
    pingTimeoutMs: Long = NetworkLatencyTracker.DEFAULT_PING_TIMEOUT_MS,
    staleThresholdMs: Long = NetworkLatencyTracker.DEFAULT_STALE_THRESHOLD_MS,
    private val reconnectBaseDelayMs: Long = DEFAULT_RECONNECT_BASE_DELAY_MS,
    private val maxReconnectAttempts: Int = DEFAULT_MAX_RECONNECT_ATTEMPTS
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val stateMutex = Mutex()
    private val latencyTracker = NetworkLatencyTracker(
        pingTimeoutMs = pingTimeoutMs,
        staleAfterMs = staleThresholdMs
    )
    private val seqGenerator = AtomicLong(0L)

    private val _state = MutableStateFlow(initialSnapshot())
    val state: StateFlow<NetworkStateSnapshot> = _state.asStateFlow()

    private val _events = MutableSharedFlow<NetworkEvent>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<NetworkEvent> = _events.asSharedFlow()

    @Volatile
    private var appInForeground: Boolean = true
    @Volatile
    private var deviceOnline: Boolean = true
    @Volatile
    private var sessionActiveDesired: Boolean = false
    @Volatile
    private var activeEndpoint: MultiplayerEndpoint? = null
    @Volatile
    private var released: Boolean = false

    private var transportEventsJob: Job? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    init {
        transportEventsJob = scope.launch {
            transport.events.collect { event ->
                handleTransportEvent(event)
            }
        }
    }

    private fun initialSnapshot(): NetworkStateSnapshot {
        val ep = runCatching { endpointProvider() }.getOrNull()
        val configured = ep != null && ep.isValidWebSocketUrl
        return NetworkStateSnapshot(
            connectionState = NetworkConnectionState.Disconnected,
            endpointConfigured = configured,
            latencyMs = null,
            displayPingText = "-- ms",
            quality = NetworkQuality.UNAVAILABLE,
            isStale = true,
            statusDetail = if (configured) "Disconnected" else "Dedicated multiplayer server not configured"
        )
    }

    fun onGameplaySessionStarted() {
        if (released) return
        sessionActiveDesired = true
        scope.launch {
            connectIfReady()
        }
    }

    fun onGameplaySessionEnded() {
        sessionActiveDesired = false
        scope.launch {
            disconnectInternal(reason = "Gameplay session ended")
        }
    }

    fun connect(endpoint: MultiplayerEndpoint) {
        if (released) return
        activeEndpoint = endpoint
        sessionActiveDesired = true
        scope.launch {
            connectInternal(endpoint)
        }
    }

    fun disconnect(reason: String = "Client disconnect") {
        sessionActiveDesired = false
        scope.launch {
            disconnectInternal(reason)
        }
    }

    fun onAppBackground() {
        appInForeground = false
        scope.launch {
            stateMutex.withLock {
                heartbeatJob?.cancel()
                heartbeatJob = null
                reconnectJob?.cancel()
                reconnectJob = null
                val cleared = latencyTracker.invalidate(quality = NetworkQuality.UNAVAILABLE)
                if (transport.isOpen || _state.value.connectionState != NetworkConnectionState.Disconnected) {
                    runCatching { transport.disconnect(1000, "App backgrounded") }
                    transitionStateLocked(
                        nextState = NetworkConnectionState.Disconnected,
                        latency = cleared,
                        detail = "Paused in background"
                    )
                } else {
                    updateLatencyOnlyLocked(cleared)
                }
            }
        }
    }

    fun onAppForeground() {
        if (released) return
        appInForeground = true
        scope.launch {
            if (sessionActiveDesired && deviceOnline) {
                connectIfReady()
            }
        }
    }

    fun onDeviceConnectivityChanged(isConnected: Boolean) {
        deviceOnline = isConnected
        if (released) return
        scope.launch {
            if (!isConnected) {
                stateMutex.withLock {
                    heartbeatJob?.cancel()
                    heartbeatJob = null
                    reconnectJob?.cancel()
                    reconnectJob = null
                    transport.closeImmediate()
                    val cleared = latencyTracker.invalidate(quality = NetworkQuality.POOR)
                    val ep = activeEndpoint ?: endpointProvider()
                    transitionStateLocked(
                        nextState = NetworkConnectionState.Disconnected,
                        latency = cleared,
                        detail = if (ep != null) "Device offline" else "Dedicated multiplayer server not configured",
                        endpointConfiguredOverride = ep?.isValidWebSocketUrl == true
                    )
                }
            } else if (sessionActiveDesired && appInForeground) {
                connectIfReady()
            }
        }
    }

    /**
     * Triggers an immediate heartbeat PING if currently connected (useful for tests or manual probe).
     */
    suspend fun sendSingleHeartbeatNow(): Boolean {
        if (!transport.isOpen) return false
        val seq = seqGenerator.incrementAndGet()
        val sentNs = clock.elapsedNanos()
        latencyTracker.recordPingSent(seq, sentNs)
        val payload = MultiplayerMessageCodec.encodePing(
            HeartbeatWireMessage.Ping(seq = seq, clientMonotonicNs = sentNs)
        )
        val sent = transport.sendText(payload, TransportChannelReliability.RELIABLE_ORDERED)
        if (!sent) {
            stateMutex.withLock {
                val sweep = latencyTracker.sweepExpiredPings(clock.elapsedNanos())
                updateLatencyOnlyLocked(sweep.snapshot)
            }
        }
        return sent
    }

    fun release() {
        if (released) return
        released = true
        sessionActiveDesired = false
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        transportEventsJob?.cancel()
        transport.closeImmediate()
        val cleared = latencyTracker.invalidate(quality = NetworkQuality.UNAVAILABLE, resetCounters = true)
        _state.value = NetworkStateSnapshot(
            connectionState = NetworkConnectionState.Disconnected,
            endpointConfigured = false,
            latencyMs = null,
            displayPingText = "-- ms",
            quality = cleared.quality,
            isStale = true,
            statusDetail = "Network manager released"
        )
        scope.cancel()
    }

    private suspend fun connectIfReady() {
        if (released || !appInForeground || !deviceOnline) return
        val endpoint = activeEndpoint ?: endpointProvider()
        if (endpoint == null || !endpoint.isValidWebSocketUrl) {
            stateMutex.withLock {
                val cleared = latencyTracker.invalidate(quality = NetworkQuality.UNAVAILABLE)
                transitionStateLocked(
                    nextState = NetworkConnectionState.Disconnected,
                    latency = cleared,
                    detail = "Dedicated multiplayer server not configured",
                    endpointConfiguredOverride = false
                )
            }
            return
        }
        connectInternal(endpoint)
    }

    private suspend fun connectInternal(endpoint: MultiplayerEndpoint) {
        if (released) return
        stateMutex.withLock {
            if (!endpoint.isValidWebSocketUrl) {
                val cleared = latencyTracker.invalidate(quality = NetworkQuality.UNAVAILABLE)
                transitionStateLocked(
                    nextState = NetworkConnectionState.Failed("Invalid multiplayer endpoint"),
                    latency = cleared,
                    detail = "Invalid multiplayer endpoint",
                    endpointConfiguredOverride = false
                )
                return
            }
            if (!deviceOnline) {
                val cleared = latencyTracker.invalidate(quality = NetworkQuality.POOR)
                transitionStateLocked(
                    nextState = NetworkConnectionState.Disconnected,
                    latency = cleared,
                    detail = "Device offline",
                    endpointConfiguredOverride = true
                )
                return
            }
            val currentConn = _state.value.connectionState
            if (currentConn is NetworkConnectionState.Connected && transport.isOpen) {
                return
            }
            reconnectJob?.cancel()
            reconnectJob = null
            activeEndpoint = endpoint
            val connectingLatency = latencyTracker.invalidate(quality = NetworkQuality.CONNECTING)
            transitionStateLocked(
                nextState = NetworkConnectionState.Connecting,
                latency = connectingLatency,
                detail = "Connecting to game server...",
                endpointConfiguredOverride = true
            )
        }

        val result = transport.connect(endpoint)
        if (result.isFailure) {
            val err = result.exceptionOrNull()
            handleConnectionFailure(
                reason = err?.message ?: "Unable to connect to multiplayer server",
                isRecoverable = true
            )
        }
    }

    private suspend fun disconnectInternal(reason: String) {
        stateMutex.withLock {
            heartbeatJob?.cancel()
            heartbeatJob = null
            reconnectJob?.cancel()
            reconnectJob = null
            runCatching { transport.disconnect(1000, reason) }
            val ep = activeEndpoint ?: endpointProvider()
            val configured = ep != null && ep.isValidWebSocketUrl
            val cleared = latencyTracker.invalidate(quality = NetworkQuality.UNAVAILABLE)
            transitionStateLocked(
                nextState = NetworkConnectionState.Disconnected,
                latency = cleared,
                detail = if (configured) reason else "Dedicated multiplayer server not configured",
                endpointConfiguredOverride = configured
            )
        }
    }

    private suspend fun handleTransportEvent(event: TransportConnectionEvent) {
        if (released) return
        when (event) {
            is TransportConnectionEvent.Connecting -> {
                stateMutex.withLock {
                    if (_state.value.connectionState !is NetworkConnectionState.Reconnecting) {
                        val snap = latencyTracker.invalidate(quality = NetworkQuality.CONNECTING)
                        transitionStateLocked(
                            nextState = NetworkConnectionState.Connecting,
                            latency = snap,
                            detail = "Connecting...",
                            endpointConfiguredOverride = true
                        )
                    }
                }
            }
            is TransportConnectionEvent.Connected -> {
                stateMutex.withLock {
                    reconnectJob?.cancel()
                    reconnectJob = null
                    val snap = latencyTracker.invalidate(quality = NetworkQuality.CONNECTING, resetCounters = false)
                    transitionStateLocked(
                        nextState = NetworkConnectionState.Connected,
                        latency = snap,
                        detail = "Connected",
                        endpointConfiguredOverride = true
                    )
                    startHeartbeatLoopLocked()
                }
                // Send immediate initial ping so HUD displays live RTT without waiting a full interval
                sendSingleHeartbeatNow()
            }
            is TransportConnectionEvent.MessageReceived -> {
                val text = event.textPayload ?: return
                val wire = MultiplayerMessageCodec.tryDecodeHeartbeat(text) ?: return
                when (wire) {
                    is HeartbeatWireMessage.Pong -> {
                        val updated = latencyTracker.recordPongReceived(
                            seq = wire.seq,
                            receivedAtMonotonicNs = event.receivedAtMonotonicNs,
                            echoedSentMonotonicNs = wire.clientMonotonicNs
                        )
                        if (updated != null) {
                            stateMutex.withLock {
                                if (_state.value.connectionState is NetworkConnectionState.Connected) {
                                    updateLatencyOnlyLocked(updated)
                                }
                            }
                            _events.tryEmit(NetworkEvent.LatencyUpdated(updated))
                        }
                    }
                    is HeartbeatWireMessage.Ping -> {
                        // Future server-initiated ping echo if required
                        val pong = MultiplayerMessageCodec.encodePong(
                            HeartbeatWireMessage.Pong(
                                seq = wire.seq,
                                clientMonotonicNs = wire.clientMonotonicNs
                            )
                        )
                        transport.sendText(pong, TransportChannelReliability.RELIABLE_ORDERED)
                    }
                }
            }
            is TransportConnectionEvent.Closing -> Unit
            is TransportConnectionEvent.Closed -> {
                if (sessionActiveDesired && appInForeground && deviceOnline && event.code != 1000) {
                    scheduleReconnect("Connection closed (${event.code})")
                } else {
                    stateMutex.withLock {
                        heartbeatJob?.cancel()
                        heartbeatJob = null
                        val cleared = latencyTracker.invalidate(quality = NetworkQuality.UNAVAILABLE)
                        transitionStateLocked(
                            nextState = NetworkConnectionState.Disconnected,
                            latency = cleared,
                            detail = event.reason.ifBlank { "Disconnected" }
                        )
                    }
                }
            }
            is TransportConnectionEvent.Failure -> {
                _events.tryEmit(NetworkEvent.TransportFailure(event.reason, event.isRecoverable))
                handleConnectionFailure(event.reason, event.isRecoverable)
            }
        }
    }

    private suspend fun handleConnectionFailure(reason: String, isRecoverable: Boolean) {
        if (released) return
        if (isRecoverable && sessionActiveDesired && appInForeground && deviceOnline && activeEndpoint != null) {
            scheduleReconnect(reason)
        } else {
            stateMutex.withLock {
                heartbeatJob?.cancel()
                heartbeatJob = null
                reconnectJob?.cancel()
                reconnectJob = null
                val cleared = latencyTracker.invalidate(quality = NetworkQuality.POOR)
                transitionStateLocked(
                    nextState = NetworkConnectionState.Failed(reason),
                    latency = cleared,
                    detail = reason
                )
            }
        }
    }

    private fun startHeartbeatLoopLocked() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            val sweepStepMs = minOf(heartbeatIntervalMs, 1_000L).coerceAtLeast(100L)
            var elapsedSincePingMs = 0L
            while (isActive && !released && appInForeground && deviceOnline) {
                delay(sweepStepMs)
                elapsedSincePingMs += sweepStepMs

                val sweep = latencyTracker.sweepExpiredPings(clock.elapsedNanos())
                if (sweep.timedOutSeqs.isNotEmpty()) {
                    sweep.timedOutSeqs.forEach { seq ->
                        _events.tryEmit(NetworkEvent.HeartbeatTimeout(seq, sweep.snapshot.consecutiveTimeouts))
                    }
                }
                stateMutex.withLock {
                    if (_state.value.connectionState is NetworkConnectionState.Connected) {
                        updateLatencyOnlyLocked(sweep.snapshot)
                    }
                }

                if (elapsedSincePingMs >= heartbeatIntervalMs && transport.isOpen) {
                    elapsedSincePingMs = 0L
                    sendSingleHeartbeatNow()
                }
            }
        }
    }

    private suspend fun scheduleReconnect(reason: String) {
        val endpoint = activeEndpoint ?: endpointProvider() ?: return
        stateMutex.withLock {
            heartbeatJob?.cancel()
            heartbeatJob = null
            if (reconnectJob?.isActive == true) return
            val invalidated = latencyTracker.invalidate(quality = NetworkQuality.CONNECTING)
            reconnectJob = scope.launch {
                for (attempt in 1..maxReconnectAttempts) {
                    if (!isActive || released || !sessionActiveDesired || !appInForeground || !deviceOnline) {
                        return@launch
                    }
                    stateMutex.withLock {
                        transitionStateLocked(
                            nextState = NetworkConnectionState.Reconnecting(attempt, maxReconnectAttempts),
                            latency = invalidated,
                            detail = "Reconnecting ($attempt/$maxReconnectAttempts): $reason",
                            endpointConfiguredOverride = true
                        )
                    }
                    val backoffMs = (reconnectBaseDelayMs * (1L shl (attempt - 1).coerceAtMost(4)))
                        .coerceAtMost(MAX_RECONNECT_BACKOFF_MS)
                    delay(backoffMs)
                    if (!isActive || released || !sessionActiveDesired || !appInForeground || !deviceOnline) {
                        return@launch
                    }
                    val res = transport.connect(endpoint)
                    if (res.isSuccess) {
                        return@launch
                    }
                }
                stateMutex.withLock {
                    val failedLatency = latencyTracker.invalidate(quality = NetworkQuality.POOR)
                    transitionStateLocked(
                        nextState = NetworkConnectionState.Failed("Unable to reconnect: $reason"),
                        latency = failedLatency,
                        detail = "Connection lost",
                        endpointConfiguredOverride = true
                    )
                }
            }
        }
    }

    private fun transitionStateLocked(
        nextState: NetworkConnectionState,
        latency: NetworkLatencySnapshot,
        detail: String,
        endpointConfiguredOverride: Boolean? = null
    ) {
        val prev = _state.value
        val configured = endpointConfiguredOverride ?: prev.endpointConfigured
        _state.value = NetworkStateSnapshot(
            connectionState = nextState,
            endpointConfigured = configured,
            latencyMs = latency.latencyMs,
            displayPingText = latency.displayText,
            quality = latency.quality,
            isStale = latency.isStale,
            lastSuccessfulPongMonotonicNs = latency.lastSuccessfulPongMonotonicNs,
            consecutiveTimeouts = latency.consecutiveTimeouts,
            packetLossRatio = latency.packetLossRatio,
            statusDetail = detail
        )
        if (prev.connectionState != nextState) {
            _events.tryEmit(NetworkEvent.ConnectionStateChanged(prev.connectionState, nextState))
        }
    }

    private fun updateLatencyOnlyLocked(latency: NetworkLatencySnapshot) {
        val prev = _state.value
        _state.value = prev.copy(
            latencyMs = latency.latencyMs,
            displayPingText = latency.displayText,
            quality = latency.quality,
            isStale = latency.isStale,
            lastSuccessfulPongMonotonicNs = latency.lastSuccessfulPongMonotonicNs,
            consecutiveTimeouts = latency.consecutiveTimeouts,
            packetLossRatio = latency.packetLossRatio
        )
    }

    companion object {
        const val DEFAULT_HEARTBEAT_INTERVAL_MS = 2_000L
        const val DEFAULT_RECONNECT_BASE_DELAY_MS = 1_000L
        const val MAX_RECONNECT_BACKOFF_MS = 15_000L
        const val DEFAULT_MAX_RECONNECT_ATTEMPTS = 5
    }
}
