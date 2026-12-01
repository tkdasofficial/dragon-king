package com.dragonking.android.graphics

import com.dragonking.android.settings.TargetFps
import kotlin.math.roundToInt

data class PerformanceTelemetrySnapshot(
    val currentFps: Int = 60,
    val averageFps: Int = 60,
    val avgFrameTimeMs: Float = 16.6f,
    val p95FrameTimeMs: Float = 16.6f,
    val droppedFrames: Int = 0,
    val frameTimeSpikes: Int = 0,
    val dynamicScaleFactor: Float = 1.0f,
    val isDynamicScalingActive: Boolean = false,
    val memoryUsageFraction: Float = 0f,
    val memoryPressureWarning: Boolean = false,
    val activeInternalWidth: Int = 1280,
    val activeInternalHeight: Int = 720,
    val isHdrBufferActive: Boolean = false,
    val fallbackNotification: String? = null
)

/**
 * Zero-allocation circular frame-time tracker that monitors real frame delivery,
 * drives Dynamic Resolution Scaling, and triggers optional Auto FPS Fallback alerts.
 */
class FramePerformanceMonitor {
    private val frameTimesMs = FloatArray(60)
    private var sampleIndex = 0
    private var sampleCount = 0

    private var droppedFrames = 0
    private var spikeCount = 0
    private var consecutiveSlowWindows = 0
    private var consecutiveFastWindows = 0

    @Volatile
    var dynamicScaleFactor: Float = 1.0f
        private set

    @Volatile
    var latestTelemetry: PerformanceTelemetrySnapshot = PerformanceTelemetrySnapshot()
        private set

    fun reset(initialWidth: Int = 1280, initialHeight: Int = 720) {
        sampleIndex = 0
        sampleCount = 0
        droppedFrames = 0
        spikeCount = 0
        consecutiveSlowWindows = 0
        consecutiveFastWindows = 0
        dynamicScaleFactor = 1.0f
        latestTelemetry = PerformanceTelemetrySnapshot(
            activeInternalWidth = initialWidth,
            activeInternalHeight = initialHeight
        )
    }

    /**
     * Records a completed frame duration in nanoseconds and updates dynamic resolution scaling.
     * Returns an optional lower [TargetFps] if [autoFpsFallbackEnabled] is active and sustained
     * frame pacing fails even at minimum dynamic scale.
     */
    fun recordFrame(
        frameDurationNs: Long,
        targetFps: TargetFps,
        dynamicResolutionEnabled: Boolean,
        autoFpsFallbackEnabled: Boolean,
        renderSpec: RenderResolutionSpec?,
        displayRefreshHz: Float = 90f
    ): TargetFps? {
        val frameMs = (frameDurationNs / 1_000_000f).coerceIn(4f, 250f)
        val requestedFrameMs = 1000f / targetFps.fps.toFloat()
        val effectivePanelHz = displayRefreshHz.coerceAtLeast(30f)
        val maxReportableFps = effectivePanelHz.roundToInt().coerceIn(30, 144)
        val panelFrameMs = 1000f / effectivePanelHz
        val targetFrameMs = maxOf(requestedFrameMs, panelFrameMs)

        frameTimesMs[sampleIndex] = frameMs
        sampleIndex = (sampleIndex + 1) % frameTimesMs.size
        if (sampleCount < frameTimesMs.size) sampleCount++

        if (frameMs > targetFrameMs * 1.45f) {
            droppedFrames++
        }
        if (frameMs > targetFrameMs * 2.0f) {
            spikeCount++
        }

        var suggestedFallbackFps: TargetFps? = null
        var notice: String? = latestTelemetry.fallbackNotification

        // Evaluate stability every 20 samples (~0.3–0.6s)
        if (sampleCount >= 20 && sampleIndex % 20 == 0) {
            var sum = 0f
            var maxMs = 0f
            for (i in 0 until sampleCount) {
                val t = frameTimesMs[i]
                sum += t
                if (t > maxMs) maxMs = t
            }
            val avgMs = sum / sampleCount.toFloat()

            if (dynamicResolutionEnabled) {
                if (avgMs > targetFrameMs * 1.18f) {
                    consecutiveSlowWindows++
                    consecutiveFastWindows = 0
                    if (consecutiveSlowWindows >= 2) {
                        if (dynamicScaleFactor > MIN_DYNAMIC_SCALE) {
                            dynamicScaleFactor = (dynamicScaleFactor - SCALE_STEP).coerceAtLeast(MIN_DYNAMIC_SCALE)
                            consecutiveSlowWindows = 0
                        } else if (autoFpsFallbackEnabled) {
                            val lowerFps = targetFps.fallbackLower()
                            if (lowerFps != null) {
                                suggestedFallbackFps = lowerFps
                                notice = "Auto-adjusted FPS from ${targetFps.label} to ${lowerFps.label} for stability"
                                consecutiveSlowWindows = 0
                            }
                        }
                    }
                } else if (avgMs < targetFrameMs * 0.80f && dynamicScaleFactor < 1.0f) {
                    consecutiveFastWindows++
                    consecutiveSlowWindows = 0
                    if (consecutiveFastWindows >= 4) {
                        dynamicScaleFactor = (dynamicScaleFactor + SCALE_STEP).coerceAtMost(1.0f)
                        consecutiveFastWindows = 0
                    }
                } else {
                    consecutiveSlowWindows = 0
                }
            } else {
                dynamicScaleFactor = 1.0f
                if (autoFpsFallbackEnabled && avgMs > targetFrameMs * 1.25f) {
                    consecutiveSlowWindows++
                    if (consecutiveSlowWindows >= 3) {
                        val lowerFps = targetFps.fallbackLower()
                        if (lowerFps != null) {
                            suggestedFallbackFps = lowerFps
                            notice = "Auto-adjusted FPS from ${targetFps.label} to ${lowerFps.label} for stability"
                            consecutiveSlowWindows = 0
                        }
                    }
                } else {
                    consecutiveSlowWindows = 0
                }
            }

            val runtime = Runtime.getRuntime()
            val maxMem = runtime.maxMemory().coerceAtLeast(1L)
            val usedMem = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
            val memFraction = (usedMem.toFloat() / maxMem.toFloat()).coerceIn(0f, 1f)
            val avgFps = (1000f / avgMs).roundToInt().coerceIn(1, maxReportableFps)
            val currentFps = (1000f / frameMs).roundToInt().coerceIn(1, maxReportableFps)

            latestTelemetry = PerformanceTelemetrySnapshot(
                currentFps = currentFps,
                averageFps = avgFps,
                avgFrameTimeMs = avgMs,
                p95FrameTimeMs = maxMs,
                droppedFrames = droppedFrames,
                frameTimeSpikes = spikeCount,
                dynamicScaleFactor = dynamicScaleFactor,
                isDynamicScalingActive = dynamicResolutionEnabled && dynamicScaleFactor < 0.99f,
                memoryUsageFraction = memFraction,
                memoryPressureWarning = memFraction > 0.85f,
                activeInternalWidth = renderSpec?.internalWidth ?: latestTelemetry.activeInternalWidth,
                activeInternalHeight = renderSpec?.internalHeight ?: latestTelemetry.activeInternalHeight,
                isHdrBufferActive = renderSpec?.isHdrSurface == true,
                fallbackNotification = notice
            )
        } else {
            val currentFps = (1000f / frameMs).roundToInt().coerceIn(1, maxReportableFps)
            latestTelemetry = latestTelemetry.copy(
                currentFps = currentFps,
                droppedFrames = droppedFrames,
                frameTimeSpikes = spikeCount,
                dynamicScaleFactor = if (dynamicResolutionEnabled) dynamicScaleFactor else 1.0f,
                isDynamicScalingActive = dynamicResolutionEnabled && dynamicScaleFactor < 0.99f,
                activeInternalWidth = renderSpec?.internalWidth ?: latestTelemetry.activeInternalWidth,
                activeInternalHeight = renderSpec?.internalHeight ?: latestTelemetry.activeInternalHeight,
                isHdrBufferActive = renderSpec?.isHdrSurface == true
            )
        }

        return suggestedFallbackFps
    }

    fun clearFallbackNotice() {
        latestTelemetry = latestTelemetry.copy(fallbackNotification = null)
    }

    companion object {
        const val MIN_DYNAMIC_SCALE = 0.60f
        const val SCALE_STEP = 0.05f
    }
}
