package com.dragonking.android.network

import android.os.Build
import android.os.SystemClock

fun interface MonotonicClock {
    fun elapsedNanos(): Long
}

/**
 * Uses [SystemClock.elapsedRealtimeNanos] on real Android devices and falls back safely
 * to [System.nanoTime] under Robolectric or bare JVM unit tests where [SystemClock] is
 * simulated/stubbed and does not advance on background IO threads.
 */
object SystemMonotonicClock : MonotonicClock {
    @Volatile
    private var useNanoFallback = false

    override fun elapsedNanos(): Long {
        if (useNanoFallback) return System.nanoTime()
        return try {
            if ("robolectric".equals(Build.FINGERPRINT, ignoreCase = true)) {
                useNanoFallback = true
                System.nanoTime()
            } else {
                SystemClock.elapsedRealtimeNanos()
            }
        } catch (_: Throwable) {
            useNanoFallback = true
            System.nanoTime()
        }
    }
}

enum class NetworkQuality {
    GOOD,
    MODERATE,
    POOR,
    CONNECTING,
    UNAVAILABLE
}

data class NetworkLatencySnapshot(
    val latencyMs: Long? = null,
    val displayText: String = "-- ms",
    val quality: NetworkQuality = NetworkQuality.UNAVAILABLE,
    val isStale: Boolean = true,
    val lastSuccessfulPongMonotonicNs: Long? = null,
    val consecutiveTimeouts: Int = 0,
    val packetsSent: Long = 0L,
    val packetsLost: Long = 0L,
    val packetLossRatio: Float = 0f
) {
    companion object {
        fun formatPingMs(latencyMs: Long?): String {
            if (latencyMs == null) return "-- ms"
            return if (latencyMs > 999L) "999+ ms" else "${latencyMs.coerceAtLeast(1L)} ms"
        }
    }
}

/**
 * Tracks in-flight heartbeat requests, computes RTT from monotonic send/receive timestamps,
 * handles packet loss & timeouts, and invalidates stale measurements so outdated values are
 * never presented as live latency.
 */
class NetworkLatencyTracker(
    private val pingTimeoutMs: Long = DEFAULT_PING_TIMEOUT_MS,
    private val staleAfterMs: Long = DEFAULT_STALE_THRESHOLD_MS,
    private val staleAfterConsecutiveTimeouts: Int = DEFAULT_STALE_TIMEOUT_COUNT,
    private val goodThresholdMs: Long = DEFAULT_GOOD_THRESHOLD_MS,
    private val moderateThresholdMs: Long = DEFAULT_MODERATE_THRESHOLD_MS
) {
    private val lock = Any()
    private val inFlightPings = LinkedHashMap<Long, Long>() // seq -> sentMonotonicNs
    private val recentOutcomes = ArrayDeque<Boolean>(LOSS_WINDOW_SIZE) // true = received, false = lost

    private var lastLatencyMs: Long? = null
    private var lastSuccessfulPongNs: Long? = null
    private var consecutiveTimeouts: Int = 0
    private var packetsSent: Long = 0L
    private var packetsLost: Long = 0L
    private var isStale: Boolean = true

    fun recordPingSent(seq: Long, sentAtMonotonicNs: Long) {
        synchronized(lock) {
            if (inFlightPings.size >= MAX_IN_FLIGHT) {
                val oldestKey = inFlightPings.entries.firstOrNull()?.key
                if (oldestKey != null) {
                    inFlightPings.remove(oldestKey)
                }
            }
            inFlightPings[seq] = sentAtMonotonicNs
            packetsSent++
        }
    }

    /**
     * Records a PONG matching [seq] and computes RTT from [receivedAtMonotonicNs] minus the
     * original client monotonic send timestamp. Returns the updated [NetworkLatencySnapshot],
     * or null if [seq] was unknown/expired or timestamps were invalid.
     */
    fun recordPongReceived(
        seq: Long,
        receivedAtMonotonicNs: Long,
        echoedSentMonotonicNs: Long? = null
    ): NetworkLatencySnapshot? {
        synchronized(lock) {
            val sentNs = inFlightPings.remove(seq) ?: return null
            if (echoedSentMonotonicNs != null && echoedSentMonotonicNs != sentNs) {
                return null
            }
            val rttNs = receivedAtMonotonicNs - sentNs
            if (rttNs < 0L) return null

            val rttMs = (rttNs / 1_000_000L).coerceAtLeast(1L)
            lastLatencyMs = rttMs
            lastSuccessfulPongNs = receivedAtMonotonicNs
            consecutiveTimeouts = 0
            isStale = false
            pushLossOutcome(received = true)

            return buildSnapshotLocked(nowNs = receivedAtMonotonicNs, overrideQuality = null)
        }
    }

    /**
     * Sweeps in-flight pings older than [pingTimeoutMs], recording packet loss and invalidating
     * stale latency if consecutive timeouts or idle age exceed configured thresholds.
     */
    fun sweepExpiredPings(nowMonotonicNs: Long): TimeoutSweepResult {
        synchronized(lock) {
            val timeoutNs = pingTimeoutMs * 1_000_000L
            val expiredSeqs = mutableListOf<Long>()
            val iterator = inFlightPings.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (nowMonotonicNs - entry.value >= timeoutNs) {
                    expiredSeqs += entry.key
                    iterator.remove()
                }
            }

            if (expiredSeqs.isNotEmpty()) {
                packetsLost += expiredSeqs.size.toLong()
                consecutiveTimeouts += expiredSeqs.size
                repeat(expiredSeqs.size) { pushLossOutcome(received = false) }
            }

            val lastPong = lastSuccessfulPongNs
            val idleExpired = lastPong != null && (nowMonotonicNs - lastPong) >= (staleAfterMs * 1_000_000L)
            if (consecutiveTimeouts >= staleAfterConsecutiveTimeouts || idleExpired) {
                isStale = true
                lastLatencyMs = null
            }

            val snapshot = buildSnapshotLocked(nowNs = nowMonotonicNs, overrideQuality = null)
            return TimeoutSweepResult(
                timedOutSeqs = expiredSeqs,
                snapshot = snapshot
            )
        }
    }

    fun invalidate(
        quality: NetworkQuality = NetworkQuality.UNAVAILABLE,
        resetCounters: Boolean = false
    ): NetworkLatencySnapshot {
        synchronized(lock) {
            inFlightPings.clear()
            lastLatencyMs = null
            isStale = true
            if (resetCounters) {
                lastSuccessfulPongNs = null
                consecutiveTimeouts = 0
                packetsSent = 0L
                packetsLost = 0L
                recentOutcomes.clear()
            }
            return NetworkLatencySnapshot(
                latencyMs = null,
                displayText = NetworkLatencySnapshot.formatPingMs(null),
                quality = quality,
                isStale = true,
                lastSuccessfulPongMonotonicNs = lastSuccessfulPongNs,
                consecutiveTimeouts = consecutiveTimeouts,
                packetsSent = packetsSent,
                packetsLost = packetsLost,
                packetLossRatio = computeLossRatioLocked()
            )
        }
    }

    fun currentSnapshot(nowMonotonicNs: Long): NetworkLatencySnapshot {
        synchronized(lock) {
            val lastPong = lastSuccessfulPongNs
            if (!isStale && lastPong != null && (nowMonotonicNs - lastPong) >= (staleAfterMs * 1_000_000L)) {
                isStale = true
                lastLatencyMs = null
            }
            return buildSnapshotLocked(nowNs = nowMonotonicNs, overrideQuality = null)
        }
    }

    private fun pushLossOutcome(received: Boolean) {
        if (recentOutcomes.size >= LOSS_WINDOW_SIZE) {
            recentOutcomes.removeFirst()
        }
        recentOutcomes.addLast(received)
    }

    private fun computeLossRatioLocked(): Float {
        if (recentOutcomes.isEmpty()) return 0f
        val lost = recentOutcomes.count { !it }
        return lost.toFloat() / recentOutcomes.size.toFloat()
    }

    private fun buildSnapshotLocked(
        nowNs: Long,
        overrideQuality: NetworkQuality?
    ): NetworkLatencySnapshot {
        val lossRatio = computeLossRatioLocked()
        val liveMs = if (isStale) null else lastLatencyMs
        val computedQuality = overrideQuality ?: when {
            consecutiveTimeouts >= staleAfterConsecutiveTimeouts -> NetworkQuality.POOR
            liveMs == null -> NetworkQuality.UNAVAILABLE
            lossRatio >= 0.25f -> NetworkQuality.POOR
            liveMs <= goodThresholdMs && consecutiveTimeouts == 0 -> NetworkQuality.GOOD
            liveMs <= moderateThresholdMs -> NetworkQuality.MODERATE
            else -> NetworkQuality.POOR
        }
        return NetworkLatencySnapshot(
            latencyMs = liveMs,
            displayText = NetworkLatencySnapshot.formatPingMs(liveMs),
            quality = computedQuality,
            isStale = isStale || liveMs == null,
            lastSuccessfulPongMonotonicNs = lastSuccessfulPongNs,
            consecutiveTimeouts = consecutiveTimeouts,
            packetsSent = packetsSent,
            packetsLost = packetsLost,
            packetLossRatio = lossRatio
        )
    }

    data class TimeoutSweepResult(
        val timedOutSeqs: List<Long>,
        val snapshot: NetworkLatencySnapshot
    )

    companion object {
        const val DEFAULT_PING_TIMEOUT_MS = 3_000L
        const val DEFAULT_STALE_THRESHOLD_MS = 8_000L
        const val DEFAULT_STALE_TIMEOUT_COUNT = 2
        const val DEFAULT_GOOD_THRESHOLD_MS = 80L
        const val DEFAULT_MODERATE_THRESHOLD_MS = 150L
        private const val LOSS_WINDOW_SIZE = 20
        private const val MAX_IN_FLIGHT = 32
    }
}
