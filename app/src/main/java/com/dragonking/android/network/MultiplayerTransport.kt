package com.dragonking.android.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

sealed interface TransportConnectionEvent {
    data class Connecting(val endpointUrl: String) : TransportConnectionEvent
    data class Connected(val endpointUrl: String) : TransportConnectionEvent
    data class MessageReceived(
        val textPayload: String? = null,
        val binaryPayload: ByteArray? = null,
        val receivedAtMonotonicNs: Long,
        val channel: TransportChannelReliability = TransportChannelReliability.RELIABLE_ORDERED
    ) : TransportConnectionEvent

    data class Closing(val code: Int, val reason: String) : TransportConnectionEvent
    data class Closed(val code: Int, val reason: String) : TransportConnectionEvent
    data class Failure(
        val error: Throwable? = null,
        val reason: String,
        val isRecoverable: Boolean = true
    ) : TransportConnectionEvent
}

/**
 * Asynchronous real-time transport abstraction decoupled from UI and PixelRenderer.
 */
interface MultiplayerTransport {
    val events: SharedFlow<TransportConnectionEvent>
    val isOpen: Boolean

    suspend fun connect(endpoint: MultiplayerEndpoint): Result<Unit>
    suspend fun sendText(
        message: String,
        channel: TransportChannelReliability = TransportChannelReliability.RELIABLE_ORDERED
    ): Boolean

    suspend fun sendBinary(
        bytes: ByteArray,
        channel: TransportChannelReliability = TransportChannelReliability.UNRELIABLE_SEQUENCED
    ): Boolean

    suspend fun disconnect(code: Int = 1000, reason: String = "Client disconnect")
    fun closeImmediate()
}

/**
 * Persistent WebSocket transport built on OkHttp.
 * Never blocks the Android main thread and timestamps inbound messages on arrival
 * using [MonotonicClock] before dispatching downstream.
 */
class OkHttpWebSocketTransport(
    private val httpClient: OkHttpClient = defaultWebSocketHttpClient(),
    private val clock: MonotonicClock = SystemMonotonicClock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeoutMs: Long = 8_000L
) : MultiplayerTransport {

    private val _events = MutableSharedFlow<TransportConnectionEvent>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val events: SharedFlow<TransportConnectionEvent> = _events.asSharedFlow()

    private val socketLock = Any()
    @Volatile
    private var activeSocket: WebSocket? = null
    private val openFlag = AtomicBoolean(false)

    override val isOpen: Boolean
        get() = openFlag.get() && activeSocket != null

    override suspend fun connect(endpoint: MultiplayerEndpoint): Result<Unit> {
        if (!endpoint.isValidWebSocketUrl) {
            val err = IllegalArgumentException("Invalid multiplayer WebSocket endpoint URL")
            _events.tryEmit(TransportConnectionEvent.Failure(err, err.message ?: "Invalid URL", isRecoverable = false))
            return Result.failure(err)
        }

        closeImmediate()

        return withContext(ioDispatcher) {
            val openDeferred = CompletableDeferred<Result<Unit>>()
            _events.tryEmit(TransportConnectionEvent.Connecting(endpoint.url))

            val reqBuilder = Request.Builder().url(endpoint.url)
            val token = endpoint.accessTokenProvider?.invoke()?.takeIf { it.isNotBlank() }
            if (token != null) {
                reqBuilder.addHeader("Authorization", "Bearer $token")
            }
            if (!endpoint.matchId.isNullOrBlank()) {
                reqBuilder.addHeader("x-match-id", endpoint.matchId)
            }
            if (!endpoint.reconnectToken.isNullOrBlank()) {
                reqBuilder.addHeader("x-reconnect-token", endpoint.reconnectToken)
            }

            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    synchronized(socketLock) {
                        if (activeSocket != null && activeSocket !== webSocket) {
                            webSocket.close(1000, "Superseded")
                            return
                        }
                        activeSocket = webSocket
                        openFlag.set(true)
                    }
                    _events.tryEmit(TransportConnectionEvent.Connected(endpoint.url))
                    if (!openDeferred.isCompleted) {
                        openDeferred.complete(Result.success(Unit))
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val receivedNs = clock.elapsedNanos()
                    _events.tryEmit(
                        TransportConnectionEvent.MessageReceived(
                            textPayload = text,
                            receivedAtMonotonicNs = receivedNs,
                            channel = TransportChannelReliability.RELIABLE_ORDERED
                        )
                    )
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val receivedNs = clock.elapsedNanos()
                    _events.tryEmit(
                        TransportConnectionEvent.MessageReceived(
                            binaryPayload = bytes.toByteArray(),
                            receivedAtMonotonicNs = receivedNs,
                            channel = TransportChannelReliability.UNRELIABLE_SEQUENCED
                        )
                    )
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    openFlag.set(false)
                    _events.tryEmit(TransportConnectionEvent.Closing(code, reason))
                    runCatching { webSocket.close(code, reason) }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    synchronized(socketLock) {
                        if (activeSocket === webSocket) {
                            activeSocket = null
                            openFlag.set(false)
                        }
                    }
                    _events.tryEmit(TransportConnectionEvent.Closed(code, reason))
                    if (!openDeferred.isCompleted) {
                        openDeferred.complete(Result.failure(IllegalStateException("Socket closed ($code): $reason")))
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    synchronized(socketLock) {
                        if (activeSocket === webSocket) {
                            activeSocket = null
                            openFlag.set(false)
                        }
                    }
                    val recoverable = response == null || response.code >= 500 || response.code == 429
                    val msg = t.message ?: response?.message ?: "Transport failure"
                    _events.tryEmit(TransportConnectionEvent.Failure(t, msg, isRecoverable = recoverable))
                    if (!openDeferred.isCompleted) {
                        openDeferred.complete(Result.failure(t))
                    }
                }
            }

            val created = synchronized(socketLock) {
                httpClient.newWebSocket(reqBuilder.build(), listener).also {
                    activeSocket = it
                }
            }

            try {
                withTimeout(connectTimeoutMs) {
                    openDeferred.await()
                }
            } catch (t: Throwable) {
                synchronized(socketLock) {
                    if (activeSocket === created) {
                        activeSocket = null
                        openFlag.set(false)
                    }
                }
                runCatching { created.cancel() }
                val msg = t.message ?: "Connection timed out"
                _events.tryEmit(TransportConnectionEvent.Failure(t, msg, isRecoverable = true))
                Result.failure(t)
            }
        }
    }

    override suspend fun sendText(
        message: String,
        channel: TransportChannelReliability
    ): Boolean = withContext(ioDispatcher) {
        val ws = synchronized(socketLock) {
            if (openFlag.get()) activeSocket else null
        } ?: return@withContext false
        runCatching { ws.send(message) }.getOrDefault(false)
    }

    override suspend fun sendBinary(
        bytes: ByteArray,
        channel: TransportChannelReliability
    ): Boolean = withContext(ioDispatcher) {
        val ws = synchronized(socketLock) {
            if (openFlag.get()) activeSocket else null
        } ?: return@withContext false
        runCatching { ws.send(bytes.toByteString()) }.getOrDefault(false)
    }

    override suspend fun disconnect(code: Int, reason: String) {
        withContext(ioDispatcher) {
            val ws = synchronized(socketLock) {
                openFlag.set(false)
                activeSocket.also { activeSocket = null }
            }
            if (ws != null) {
                val closedGracefully = runCatching { ws.close(code, reason) }.getOrDefault(false)
                if (!closedGracefully) {
                    runCatching { ws.cancel() }
                }
            }
        }
    }

    override fun closeImmediate() {
        val ws = synchronized(socketLock) {
            openFlag.set(false)
            activeSocket.also { activeSocket = null }
        }
        if (ws != null) {
            runCatching { ws.cancel() }
        }
    }

    companion object {
        fun defaultWebSocketHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS) // Required for persistent WebSocket streams
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}
