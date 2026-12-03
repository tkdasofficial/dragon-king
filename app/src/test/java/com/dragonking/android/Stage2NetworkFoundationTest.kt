package com.dragonking.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.core.HudSnapshot
import com.dragonking.android.network.HeartbeatWireMessage
import com.dragonking.android.network.MonotonicClock
import com.dragonking.android.network.MultiplayerEndpoint
import com.dragonking.android.network.MultiplayerEndpointConfig
import com.dragonking.android.network.MultiplayerMessageCodec
import com.dragonking.android.network.MultiplayerTransport
import com.dragonking.android.network.NetworkConnectionManager
import com.dragonking.android.network.NetworkConnectionState
import com.dragonking.android.network.NetworkEvent
import com.dragonking.android.network.NetworkLatencySnapshot
import com.dragonking.android.network.NetworkLatencyTracker
import com.dragonking.android.network.NetworkQuality
import com.dragonking.android.network.NetworkStateSnapshot
import com.dragonking.android.network.OkHttpWebSocketTransport
import com.dragonking.android.network.TransportChannelReliability
import com.dragonking.android.network.TransportConnectionEvent
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.TopHudBar
import com.dragonking.android.ui.theme.DragonKingTheme
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
class Stage2NetworkFoundationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        MultiplayerEndpointConfig.setOverrideForTests(null)
    }

    private class FakeMonotonicClock(initialNs: Long = 1_000_000_000L) : MonotonicClock {
        private val now = AtomicLong(initialNs)
        override fun elapsedNanos(): Long = now.get()
        fun advanceMs(ms: Long) {
            now.addAndGet(ms * 1_000_000L)
        }
    }

    /**
     * Lightweight RFC-6455 WebSocket loopback server using java.net.ServerSocket so
     * OkHttpWebSocketTransport is exercised over real TCP sockets without external dependencies.
     */
    private class LoopbackWebSocketServer : AutoCloseable {
        private val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val running = AtomicBoolean(true)
        private val sockets = CopyOnWriteArrayList<Socket>()
        @Volatile
        var echoPongs: Boolean = true
        @Volatile
        var artificialDelayMs: Long = 0L

        val wsUrl: String get() = "ws://127.0.0.1:${serverSocket.localPort}/v1/session"

        private val acceptThread = Thread {
            while (running.get() && !serverSocket.isClosed) {
                try {
                    val client = serverSocket.accept()
                    sockets += client
                    Thread { handleClient(client) }.apply { isDaemon = true; start() }
                } catch (_: Throwable) {
                    break
                }
            }
        }.apply { isDaemon = true; start() }

        fun dropActiveConnections() {
            sockets.forEach { sock -> runCatching { sock.close() } }
            sockets.clear()
        }

        private fun handleClient(socket: Socket) {
            try {
                val input = BufferedInputStream(socket.getInputStream())
                val output = BufferedOutputStream(socket.getOutputStream())
                val headers = readHttpHeaders(input)
                val keyLine = headers.lines().firstOrNull {
                    it.startsWith("Sec-WebSocket-Key:", ignoreCase = true)
                } ?: return
                val wsKey = keyLine.substringAfter(":").trim()
                val accept = Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-1")
                        .digest((wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(StandardCharsets.UTF_8))
                )
                val handshake = "HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Accept: $accept\r\n\r\n"
                output.write(handshake.toByteArray(StandardCharsets.UTF_8))
                output.flush()

                while (running.get() && !socket.isClosed) {
                    val frame = readFrame(input) ?: break
                    when (frame.opcode) {
                        0x8 -> { // Close
                            writeFrame(output, 0x8, ByteArray(0))
                            break
                        }
                        0x9 -> { // WS Ping -> WS Pong
                            writeFrame(output, 0xA, frame.payload)
                        }
                        0x1 -> { // Text frame
                            val text = String(frame.payload, StandardCharsets.UTF_8)
                            val msg = MultiplayerMessageCodec.tryDecodeHeartbeat(text)
                            if (msg is HeartbeatWireMessage.Ping && echoPongs) {
                                val delayMs = artificialDelayMs
                                if (delayMs > 0L) Thread.sleep(delayMs)
                                val pong = MultiplayerMessageCodec.encodePong(
                                    HeartbeatWireMessage.Pong(
                                        seq = msg.seq,
                                        clientMonotonicNs = msg.clientMonotonicNs,
                                        serverTimeMs = System.currentTimeMillis()
                                    )
                                )
                                writeFrame(output, 0x1, pong.toByteArray(StandardCharsets.UTF_8))
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // Connection closed
            } finally {
                runCatching { socket.close() }
                sockets.remove(socket)
            }
        }

        private fun readHttpHeaders(input: BufferedInputStream): String {
            val sb = StringBuilder()
            while (true) {
                val b = input.read()
                if (b == -1) break
                sb.append(b.toChar())
                if (sb.endsWith("\r\n\r\n")) break
            }
            return sb.toString()
        }

        private data class WsFrame(val opcode: Int, val payload: ByteArray)

        private fun readFrame(input: BufferedInputStream): WsFrame? {
            val b0 = input.read()
            if (b0 == -1) return null
            val b1 = input.read()
            if (b1 == -1) return null
            val opcode = b0 and 0x0F
            val masked = (b1 and 0x80) != 0
            var len = (b1 and 0x7F).toLong()
            if (len == 126L) {
                val hi = input.read()
                val lo = input.read()
                if (hi == -1 || lo == -1) return null
                len = ((hi shl 8) or lo).toLong()
            } else if (len == 127L) {
                len = 0L
                repeat(8) {
                    val v = input.read()
                    if (v == -1) return null
                    len = (len shl 8) or v.toLong()
                }
            }
            val mask = if (masked) ByteArray(4).also { readFully(input, it) } else null
            val payload = ByteArray(len.toInt())
            readFully(input, payload)
            if (mask != null) {
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
                }
            }
            return WsFrame(opcode, payload)
        }

        private fun readFully(input: BufferedInputStream, dest: ByteArray) {
            var offset = 0
            while (offset < dest.size) {
                val n = input.read(dest, offset, dest.size - offset)
                if (n < 0) throw EOFException("Unexpected EOF")
                offset += n
            }
        }

        private fun writeFrame(output: BufferedOutputStream, opcode: Int, payload: ByteArray) {
            synchronized(output) {
                output.write(0x80 or (opcode and 0x0F))
                val len = payload.size
                when {
                    len < 126 -> output.write(len)
                    len <= 65535 -> {
                        output.write(126)
                        output.write((len ushr 8) and 0xFF)
                        output.write(len and 0xFF)
                    }
                    else -> {
                        output.write(127)
                        for (shift in 56 downTo 0 step 8) {
                            output.write(((len.toLong() ushr shift) and 0xFFL).toInt())
                        }
                    }
                }
                output.write(payload)
                output.flush()
            }
        }

        override fun close() {
            running.set(false)
            dropActiveConnections()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.interrupt() }
        }
    }

    @Test
    fun latencyTracker_computesMonotonicRtt_clampsRange_andInvalidatesStaleValues() {
        val clock = FakeMonotonicClock(10_000_000_000L)
        val tracker = NetworkLatencyTracker(
            pingTimeoutMs = 3_000L,
            staleAfterMs = 8_000L,
            staleAfterConsecutiveTimeouts = 2
        )

        // Sub-1ms RTT clamps to 1 ms and maps to GOOD
        tracker.recordPingSent(1L, clock.elapsedNanos())
        clock.advanceMs(0L)
        val subMs = tracker.recordPongReceived(1L, clock.elapsedNanos(), echoedSentMonotonicNs = 10_000_000_000L)
        assertNotNull(subMs)
        assertEquals(1L, subMs!!.latencyMs)
        assertEquals("1 ms", subMs.displayText)
        assertEquals(NetworkQuality.GOOD, subMs.quality)
        assertFalse(subMs.isStale)

        // 32 ms -> GOOD (Green)
        val sent2 = clock.elapsedNanos()
        tracker.recordPingSent(2L, sent2)
        clock.advanceMs(32L)
        val goodSnap = tracker.recordPongReceived(2L, clock.elapsedNanos(), sent2)!!
        assertEquals(32L, goodSnap.latencyMs)
        assertEquals("32 ms", goodSnap.displayText)
        assertEquals(NetworkQuality.GOOD, goodSnap.quality)

        // 115 ms -> MODERATE (Yellow)
        val sent3 = clock.elapsedNanos()
        tracker.recordPingSent(3L, sent3)
        clock.advanceMs(115L)
        val modSnap = tracker.recordPongReceived(3L, clock.elapsedNanos(), sent3)!!
        assertEquals(115L, modSnap.latencyMs)
        assertEquals("115 ms", modSnap.displayText)
        assertEquals(NetworkQuality.MODERATE, modSnap.quality)

        // 240 ms -> POOR (Red)
        val sent4 = clock.elapsedNanos()
        tracker.recordPingSent(4L, sent4)
        clock.advanceMs(240L)
        val poorSnap = tracker.recordPongReceived(4L, clock.elapsedNanos(), sent4)!!
        assertEquals(240L, poorSnap.latencyMs)
        assertEquals("240 ms", poorSnap.displayText)
        assertEquals(NetworkQuality.POOR, poorSnap.quality)

        // 1450 ms (> 999 ms) -> "999+ ms" & POOR (Red)
        val sent5 = clock.elapsedNanos()
        tracker.recordPingSent(5L, sent5)
        clock.advanceMs(1_450L)
        val highSnap = tracker.recordPongReceived(5L, clock.elapsedNanos(), sent5)!!
        assertEquals(1_450L, highSnap.latencyMs)
        assertEquals("999+ ms", highSnap.displayText)
        assertEquals(NetworkQuality.POOR, highSnap.quality)

        // Mismatched or unknown seq rejected
        assertNull(tracker.recordPongReceived(999L, clock.elapsedNanos()))

        // 2 consecutive packet timeouts invalidate stale latency -> "-- ms" & POOR
        val sent6 = clock.elapsedNanos()
        tracker.recordPingSent(6L, sent6)
        clock.advanceMs(3_100L)
        val sweep1 = tracker.sweepExpiredPings(clock.elapsedNanos())
        assertEquals(listOf(6L), sweep1.timedOutSeqs)
        assertEquals(1, sweep1.snapshot.consecutiveTimeouts)

        val sent7 = clock.elapsedNanos()
        tracker.recordPingSent(7L, sent7)
        clock.advanceMs(3_100L)
        val sweep2 = tracker.sweepExpiredPings(clock.elapsedNanos())
        assertEquals(listOf(7L), sweep2.timedOutSeqs)
        assertTrue(sweep2.snapshot.isStale)
        assertNull(sweep2.snapshot.latencyMs)
        assertEquals("-- ms", sweep2.snapshot.displayText)
        assertEquals(NetworkQuality.POOR, sweep2.snapshot.quality)
    }

    @Test
    fun realWebSocketTransport_measuresActualLoopbackRtt_handlesTimeouts_andReconnects() {
        runBlocking {
        LoopbackWebSocketServer().use { server ->
            val transport = OkHttpWebSocketTransport()
            val manager = NetworkConnectionManager(
                transport = transport,
                endpointProvider = { MultiplayerEndpoint(server.wsUrl) },
                heartbeatIntervalMs = 250L,
                pingTimeoutMs = 450L,
                staleThresholdMs = 1_200L,
                reconnectBaseDelayMs = 150L,
                maxReconnectAttempts = 3
            )

            val receivedEvents = CopyOnWriteArrayList<NetworkEvent>()
            val eventCollector = launch(Dispatchers.Default, start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                manager.events.collect { receivedEvents += it }
            }

            try {
                // Connect and verify live RTT measured over actual TCP WebSocket loopback
                manager.onGameplaySessionStarted()
                withTimeout(5_000L) {
                    manager.state.first {
                        it.connectionState is NetworkConnectionState.Connected &&
                            it.latencyMs != null &&
                            !it.isStale
                    }
                }
                val liveSnap = manager.state.value
                assertTrue("Live RTT must be >= 1 ms", (liveSnap.latencyMs ?: 0L) >= 1L)
                assertTrue(liveSnap.displayPingText.endsWith(" ms"))
                withTimeout(2_000L) {
                    while (receivedEvents.none { it is NetworkEvent.LatencyUpdated }) delay(20L)
                }

                // Simulate packet loss (server stops sending PONGs) -> timeouts clear stale ping
                server.echoPongs = false
                withTimeout(5_000L) {
                    manager.state.first { it.consecutiveTimeouts >= 2 && it.isStale && it.latencyMs == null }
                }
                assertEquals("-- ms", manager.state.value.displayPingText)
                withTimeout(2_000L) {
                    while (receivedEvents.none { it is NetworkEvent.HeartbeatTimeout }) delay(20L)
                }

                // Restore PONGs and verify live measurement recovers
                server.echoPongs = true
                withTimeout(5_000L) {
                    manager.state.first { !it.isStale && it.latencyMs != null && it.consecutiveTimeouts == 0 }
                }

                // Simulate abrupt socket drop -> automatic Reconnecting -> Connected
                server.dropActiveConnections()
                withTimeout(5_000L) {
                    manager.state.first {
                        it.connectionState is NetworkConnectionState.Reconnecting ||
                            it.connectionState is NetworkConnectionState.Disconnected
                    }
                }
                withTimeout(6_000L) {
                    manager.state.first {
                        it.connectionState is NetworkConnectionState.Connected &&
                            it.latencyMs != null &&
                            !it.isStale
                    }
                }
                withTimeout(2_000L) {
                    while (receivedEvents.none {
                        it is NetworkEvent.ConnectionStateChanged &&
                            it.current is NetworkConnectionState.Reconnecting
                    }) delay(20L)
                }

                // Background -> disconnects & clears ping; Foreground -> reconnects cleanly
                manager.onAppBackground()
                withTimeout(3_000L) {
                    manager.state.first {
                        it.connectionState is NetworkConnectionState.Disconnected &&
                            it.latencyMs == null &&
                            it.displayPingText == "-- ms"
                    }
                }

                manager.onAppForeground()
                withTimeout(5_000L) {
                    manager.state.first {
                        it.connectionState is NetworkConnectionState.Connected &&
                            it.latencyMs != null &&
                            !it.isStale
                    }
                }

                // Device offline -> clears connection and marks stale; Device online -> reconnects
                manager.onDeviceConnectivityChanged(false)
                withTimeout(3_000L) {
                    manager.state.first {
                        it.connectionState is NetworkConnectionState.Disconnected &&
                            it.latencyMs == null
                    }
                }
                manager.onDeviceConnectivityChanged(true)
                withTimeout(5_000L) {
                    manager.state.first { it.connectionState is NetworkConnectionState.Connected }
                }
            } finally {
                eventCollector.cancel()
                manager.release()
                assertFalse(transport.isOpen)
                assertEquals(NetworkConnectionState.Disconnected, manager.state.value.connectionState)
                assertNull(manager.state.value.latencyMs)
                assertEquals("-- ms", manager.state.value.displayPingText)
            }
        }
        }
    }

    @Test
    fun missingDedicatedServerEndpoint_doesNotFabricatePing_andLifecycleHooksCleanUp() {
        MultiplayerEndpointConfig.setOverrideForTests(null)
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = false,
            strictOnlineMode = true,
            connectivityCheckerOverride = connectivity
        )

        try {
            vm.startGame()
            val net = vm.networkState.value
            assertFalse("No dedicated game server is deployed yet", net.endpointConfigured)
            assertEquals(NetworkConnectionState.Disconnected, net.connectionState)
            assertNull("Must never fabricate numeric ping without server", net.latencyMs)
            assertEquals("-- ms", net.displayPingText)
            assertEquals(NetworkQuality.UNAVAILABLE, net.quality)
        } finally {
            vm.release()
        }
    }

    @Test
    fun livePingIndicator_sitsRightOfHearts_neverOverlaps_andRendersAllQualityStates() {
        val netFlow = MutableStateFlow(
            NetworkStateSnapshot(
                connectionState = NetworkConnectionState.Connected,
                endpointConfigured = true,
                latencyMs = 32L,
                displayPingText = "32 ms",
                quality = NetworkQuality.GOOD,
                isStale = false
            )
        )
        val hud = HudSnapshot(hp = 3, maxHp = 3, gems = 5, totalGems = 12, elapsedSeconds = 45)

        composeRule.setContent {
            DragonKingTheme {
                val netState by netFlow.collectAsState()
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp)
                ) {
                    TopHudBar(
                        hud = hud,
                        networkState = netState,
                        pauseTransform = HudElementTransform(),
                        pauseAreaWidth = maxWidth,
                        pauseAreaHeight = maxHeight,
                        onPauseClick = {},
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val pauseBounds = composeRule.onNodeWithTag("pause_button").getUnclippedBoundsInRoot()
        val heartsBounds = composeRule.onNodeWithTag("hearts_hud_card").getUnclippedBoundsInRoot()
        val pingBounds = composeRule.onNodeWithTag("live_ping_indicator").getUnclippedBoundsInRoot()
        val rightHudBounds = composeRule.onNodeWithTag("top_right_hud").getUnclippedBoundsInRoot()

        assertTrue("Hearts must sit to the right of Pause", heartsBounds.left >= pauseBounds.right)
        assertTrue("Ping indicator must sit immediately to the right of Hearts", pingBounds.left >= heartsBounds.right)
        assertTrue("Ping indicator must not overlap top-right Coins/Timer HUD", pingBounds.right <= rightHudBounds.left)
        assertTrue(
            "Ping indicator must share vertical band with Hearts card",
            abs(pingBounds.top.value - heartsBounds.top.value) <= 2f
        )

        composeRule.onNodeWithTag("live_ping_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("live_ping_text", useUnmergedTree = true).assertTextEquals("32 ms")

        // Moderate quality (85 ms)
        netFlow.value = netFlow.value.copy(
            latencyMs = 85L,
            displayPingText = "85 ms",
            quality = NetworkQuality.MODERATE
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_ping_text", useUnmergedTree = true).assertTextEquals("85 ms")

        // Poor quality (185 ms)
        netFlow.value = netFlow.value.copy(
            latencyMs = 185L,
            displayPingText = "185 ms",
            quality = NetworkQuality.POOR
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_ping_text", useUnmergedTree = true).assertTextEquals("185 ms")

        // Above 999 ms -> 999+ ms
        netFlow.value = netFlow.value.copy(
            latencyMs = 1420L,
            displayPingText = NetworkLatencySnapshot.formatPingMs(1420L),
            quality = NetworkQuality.POOR
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_ping_text", useUnmergedTree = true).assertTextEquals("999+ ms")

        // Offline / stale -> -- ms
        netFlow.value = NetworkStateSnapshot()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_ping_text", useUnmergedTree = true).assertTextEquals("-- ms")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
    fun livePingIndicator_compactScreen_doesNotOverlapHeartsOrRightHud() {
        val netState = NetworkStateSnapshot(
            connectionState = NetworkConnectionState.Connected,
            endpointConfigured = true,
            latencyMs = 999L,
            displayPingText = "999+ ms",
            quality = NetworkQuality.POOR,
            isStale = false
        )
        val hud = HudSnapshot(hp = 3, maxHp = 3, gems = 12, totalGems = 20, elapsedSeconds = 125)

        composeRule.setContent {
            DragonKingTheme {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp)
                ) {
                    TopHudBar(
                        hud = hud,
                        networkState = netState,
                        pauseTransform = HudElementTransform(),
                        pauseAreaWidth = maxWidth,
                        pauseAreaHeight = maxHeight,
                        onPauseClick = {},
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val heartsBounds = composeRule.onNodeWithTag("hearts_hud_card").getUnclippedBoundsInRoot()
        val pingBounds = composeRule.onNodeWithTag("live_ping_indicator").getUnclippedBoundsInRoot()
        val rightHudBounds = composeRule.onNodeWithTag("top_right_hud").getUnclippedBoundsInRoot()

        assertTrue(pingBounds.left >= heartsBounds.right)
        assertTrue(pingBounds.right <= rightHudBounds.left)
        composeRule.onNodeWithTag("live_ping_text", useUnmergedTree = true).assertTextEquals("999+ ms")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1280dp-h800dp-land")
    fun livePingIndicator_tabletScreen_doesNotOverlapAndIsReadable() {
        val netState = NetworkStateSnapshot(
            connectionState = NetworkConnectionState.Connected,
            endpointConfigured = true,
            latencyMs = 145L,
            displayPingText = "145 ms",
            quality = NetworkQuality.MODERATE,
            isStale = false
        )
        val hud = HudSnapshot(hp = 3, maxHp = 3, gems = 8, totalGems = 15, elapsedSeconds = 90)

        composeRule.setContent {
            DragonKingTheme {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp)
                ) {
                    TopHudBar(
                        hud = hud,
                        networkState = netState,
                        pauseTransform = HudElementTransform(),
                        pauseAreaWidth = maxWidth,
                        pauseAreaHeight = maxHeight,
                        onPauseClick = {},
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val heartsBounds = composeRule.onNodeWithTag("hearts_hud_card").getUnclippedBoundsInRoot()
        val pingBounds = composeRule.onNodeWithTag("live_ping_indicator").getUnclippedBoundsInRoot()
        val rightHudBounds = composeRule.onNodeWithTag("top_right_hud").getUnclippedBoundsInRoot()

        assertTrue(pingBounds.left >= heartsBounds.right)
        assertTrue(pingBounds.right <= rightHudBounds.left)
        composeRule.onNodeWithTag("live_ping_text", useUnmergedTree = true).assertTextEquals("145 ms")
    }
}
