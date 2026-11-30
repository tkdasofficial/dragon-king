package com.dragonking.android.graphics

import com.dragonking.android.settings.AntiAliasingMode
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.TargetFps

enum class CompatibilityMatrixTier(val label: String) {
    SUPPORTED("Supported"),
    HIGH_END_DEVICES("High-End Devices"),
    FLAGSHIP_ONLY("Flagship Only"),
    FLAGSHIP_BENCHMARK_REQUIRED("Flagship + Benchmark")
}

enum class CompatibilityStatus {
    SUPPORTED,
    CAUTION_HIGH_END,
    FLAGSHIP_BENCHMARK_REQUIRED,
    WARNING_REFRESH_RATE_LIMITED,
    WARNING_THERMAL_OR_MEMORY,
    WARNING_UNSTABLE
}

data class CompatibilityEvaluation(
    val quality: GraphicsQuality,
    val targetFps: TargetFps,
    val matrixTier: CompatibilityMatrixTier,
    val status: CompatibilityStatus,
    val headline: String,
    val detail: String,
    val requiresConfirmationWarning: Boolean,
    val recommendedQuality: GraphicsQuality,
    val recommendedFps: TargetFps
) {
    val isCleanlySupported: Boolean
        get() = status == CompatibilityStatus.SUPPORTED
}

object GraphicsCompatibilityMatrix {

    fun matrixEntry(quality: GraphicsQuality, fps: TargetFps): CompatibilityMatrixTier {
        return when (quality) {
            GraphicsQuality.SMOOTH -> CompatibilityMatrixTier.SUPPORTED
            GraphicsQuality.STANDARD -> CompatibilityMatrixTier.SUPPORTED
            GraphicsQuality.HD,
            GraphicsQuality.FULL_HD,
            GraphicsQuality.HDR -> when (fps) {
                TargetFps.FPS_30, TargetFps.FPS_60 -> CompatibilityMatrixTier.SUPPORTED
                TargetFps.FPS_90 -> CompatibilityMatrixTier.HIGH_END_DEVICES
            }
            GraphicsQuality.ULTRA_HDR -> when (fps) {
                TargetFps.FPS_30 -> CompatibilityMatrixTier.SUPPORTED
                TargetFps.FPS_60 -> CompatibilityMatrixTier.HIGH_END_DEVICES
                TargetFps.FPS_90 -> CompatibilityMatrixTier.FLAGSHIP_ONLY
            }
            GraphicsQuality.EXTREME -> when (fps) {
                TargetFps.FPS_30 -> CompatibilityMatrixTier.SUPPORTED
                TargetFps.FPS_60 -> CompatibilityMatrixTier.HIGH_END_DEVICES
                TargetFps.FPS_90 -> CompatibilityMatrixTier.FLAGSHIP_BENCHMARK_REQUIRED
            }
        }
    }

    fun evaluate(
        settings: GraphicsSettingsState,
        device: DeviceCapabilityProfile
    ): CompatibilityEvaluation {
        val quality = settings.quality
        val fps = settings.targetFps
        val matrixTier = matrixEntry(quality, fps)
        val bench = device.benchmarkResult

        val recQuality = device.recommendedPreset
        val recFps = device.recommendedFps

        // 1. Display refresh rate gate for 90 FPS (never confuse refresh rate or fake 90 FPS on 60Hz)
        if (fps == TargetFps.FPS_90 && !device.supports90HzPlus) {
            return CompatibilityEvaluation(
                quality = quality,
                targetFps = fps,
                matrixTier = matrixTier,
                status = CompatibilityStatus.WARNING_REFRESH_RATE_LIMITED,
                headline = "Display capped at ${device.maxRefreshRateHz.toInt()} Hz",
                detail = "90 FPS cannot be displayed on a ${device.maxRefreshRateHz.toInt()} Hz screen. Actual output will be capped by your display; 60 FPS is recommended.",
                requiresConfirmationWarning = true,
                recommendedQuality = recQuality,
                recommendedFps = TargetFps.FPS_60
            )
        }

        // 2. Thermal throttling or low-memory pressure
        if (device.thermalStatus == ThermalState.SEVERE && (fps >= TargetFps.FPS_60 || quality >= GraphicsQuality.HD)) {
            return CompatibilityEvaluation(
                quality = quality,
                targetFps = fps,
                matrixTier = matrixTier,
                status = CompatibilityStatus.WARNING_THERMAL_OR_MEMORY,
                headline = "Thermal throttling detected",
                detail = "Device temperature is elevated. Sustained ${quality.label} at ${fps.label} may stutter; Smooth/Standard at 30 FPS is recommended.",
                requiresConfirmationWarning = true,
                recommendedQuality = GraphicsQuality.STANDARD,
                recommendedFps = TargetFps.FPS_30
            )
        }

        val estimatedBufferPixels = quality.referenceWidth.toLong() * quality.referenceHeight.toLong()
        val maxAllowedHeapPixels = RenderResolutionPlanner.maxBufferPixelsForHeap(device.maxHeapMb * 1024L * 1024L)
        if (device.lowRamDevice || estimatedBufferPixels > maxAllowedHeapPixels * 2L) {
            if (quality >= GraphicsQuality.ULTRA_HDR || (device.deviceTier == DeviceTier.LOW_END && quality >= GraphicsQuality.FULL_HD)) {
                return CompatibilityEvaluation(
                    quality = quality,
                    targetFps = fps,
                    matrixTier = matrixTier,
                    status = CompatibilityStatus.WARNING_THERMAL_OR_MEMORY,
                    headline = "Memory & GPU limit exceeded",
                    detail = "${quality.label} exceeds available memory/GPU budget on this ${device.deviceTier.label} device. Internal scaling or fallback to ${recPresetLabel(recQuality)} is advised.",
                    requiresConfirmationWarning = true,
                    recommendedQuality = recQuality,
                    recommendedFps = recFps
                )
            }
        }

        // 3. Matrix tier checks against detected device tier + benchmark
        if (matrixTier == CompatibilityMatrixTier.FLAGSHIP_BENCHMARK_REQUIRED) {
            val isFlagship = device.deviceTier == DeviceTier.FLAGSHIP
            val benchPassed = bench?.passed90Fps == true
            if (!isFlagship || !benchPassed) {
                val reason = when {
                    !isFlagship -> "${quality.label} at ${fps.label} is designed for Flagship devices (detected: ${device.deviceTier.label})."
                    bench == null -> "Run the graphics benchmark to verify sustained 90 FPS stability before using ${quality.label}."
                    else -> "Benchmark measured ${bench.estimatedSustainableFps} FPS (${String.format(java.util.Locale.US, "%.1f", bench.p95FrameMs)} ms p95), below 90 FPS target."
                }
                return CompatibilityEvaluation(
                    quality = quality,
                    targetFps = fps,
                    matrixTier = matrixTier,
                    status = CompatibilityStatus.FLAGSHIP_BENCHMARK_REQUIRED,
                    headline = if (bench == null) "Benchmark required for Extreme 90 FPS" else "Unstable Extreme 90 FPS risk",
                    detail = reason,
                    requiresConfirmationWarning = true,
                    recommendedQuality = recQuality,
                    recommendedFps = recFps
                )
            }
        }

        if (matrixTier == CompatibilityMatrixTier.FLAGSHIP_ONLY && device.deviceTier != DeviceTier.FLAGSHIP) {
            return CompatibilityEvaluation(
                quality = quality,
                targetFps = fps,
                matrixTier = matrixTier,
                status = CompatibilityStatus.WARNING_UNSTABLE,
                headline = "Flagship tier recommended",
                detail = "${quality.label} at ${fps.label} requires Flagship GPU bandwidth (detected: ${device.deviceTier.label}). Expect frame drops or Dynamic Resolution scaling.",
                requiresConfirmationWarning = true,
                recommendedQuality = recQuality,
                recommendedFps = recFps
            )
        }

        if (matrixTier == CompatibilityMatrixTier.HIGH_END_DEVICES &&
            device.deviceTier != DeviceTier.HIGH_END &&
            device.deviceTier != DeviceTier.FLAGSHIP
        ) {
            return CompatibilityEvaluation(
                quality = quality,
                targetFps = fps,
                matrixTier = matrixTier,
                status = CompatibilityStatus.CAUTION_HIGH_END,
                headline = "High-End device recommended",
                detail = "${quality.label} at ${fps.label} exceeds ${device.deviceTier.label} recommendations. Lowering FPS or quality improves stability.",
                requiresConfirmationWarning = true,
                recommendedQuality = recQuality,
                recommendedFps = recFps
            )
        }

        // 4. Low-end device selecting demanding preset/FPS even where matrix marks Supported
        if (device.deviceTier == DeviceTier.LOW_END &&
            (quality >= GraphicsQuality.HD || fps == TargetFps.FPS_90)
        ) {
            return CompatibilityEvaluation(
                quality = quality,
                targetFps = fps,
                matrixTier = matrixTier,
                status = CompatibilityStatus.WARNING_UNSTABLE,
                headline = "Heavy load for Low-End device",
                detail = "Your device is classified as Low-End. ${quality.label} (${fps.label}) may drop frames; ${recQuality.label} at ${recFps.label} is recommended.",
                requiresConfirmationWarning = true,
                recommendedQuality = recQuality,
                recommendedFps = recFps
            )
        }

        // 5. Benchmark explicitly failed target FPS
        if (bench != null) {
            if (fps == TargetFps.FPS_90 && !bench.passed90Fps) {
                return CompatibilityEvaluation(
                    quality = quality,
                    targetFps = fps,
                    matrixTier = matrixTier,
                    status = CompatibilityStatus.WARNING_UNSTABLE,
                    headline = "90 FPS stability warning",
                    detail = "Benchmark sustained ${bench.estimatedSustainableFps} FPS (p95 ${String.format(java.util.Locale.US, "%.1f", bench.p95FrameMs)} ms). 60 FPS is recommended for smooth pacing.",
                    requiresConfirmationWarning = true,
                    recommendedQuality = recQuality,
                    recommendedFps = TargetFps.FPS_60
                )
            }
            if (fps == TargetFps.FPS_60 && !bench.passed60Fps && quality >= GraphicsQuality.HD) {
                return CompatibilityEvaluation(
                    quality = quality,
                    targetFps = fps,
                    matrixTier = matrixTier,
                    status = CompatibilityStatus.WARNING_UNSTABLE,
                    headline = "60 FPS load warning",
                    detail = "Benchmark measured ${bench.estimatedSustainableFps} FPS. Enable Dynamic Resolution or use ${recQuality.label} for locked pacing.",
                    requiresConfirmationWarning = true,
                    recommendedQuality = recQuality,
                    recommendedFps = recFps
                )
            }
        }

        // 6. HDR hardware note (honest reporting: tone-mapped pipeline when physical HDR display is absent)
        if (settings.effectiveUseHdrPipeline && !device.isPhysicalHdrDisplay) {
            return CompatibilityEvaluation(
                quality = quality,
                targetFps = fps,
                matrixTier = matrixTier,
                status = CompatibilityStatus.SUPPORTED,
                headline = "Supported (Software HDR Tone-Mapping)",
                detail = "Internal HDR lighting, bloom, and wide color grading active. Display is SDR (no physical HDR10 panel detected).",
                requiresConfirmationWarning = false,
                recommendedQuality = recQuality,
                recommendedFps = recFps
            )
        }

        // Check expensive AA + TAA advice
        if (settings.advanced.antiAliasing == AntiAliasingMode.TAA && device.deviceTier <= DeviceTier.MID_RANGE) {
            return CompatibilityEvaluation(
                quality = quality,
                targetFps = fps,
                matrixTier = matrixTier,
                status = CompatibilityStatus.CAUTION_HIGH_END,
                headline = "TAA may add frame overhead",
                detail = "Temporal Anti-Aliasing is active on a ${device.deviceTier.label} device. FXAA offers smoother frame pacing.",
                requiresConfirmationWarning = false,
                recommendedQuality = recQuality,
                recommendedFps = recFps
            )
        }

        return CompatibilityEvaluation(
            quality = quality,
            targetFps = fps,
            matrixTier = matrixTier,
            status = CompatibilityStatus.SUPPORTED,
            headline = "Supported (${matrixTier.label})",
            detail = "${quality.label} at ${fps.label} matches your ${device.deviceTier.label} device capabilities.",
            requiresConfirmationWarning = false,
            recommendedQuality = recQuality,
            recommendedFps = recFps
        )
    }

    private fun recPresetLabel(q: GraphicsQuality): String = q.label
}
