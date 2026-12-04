package com.dragonking.android.graphics

import android.app.ActivityManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.os.PowerManager
import android.view.Display
import android.view.WindowManager
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyPose
import com.dragonking.android.entities.enemies.basicenemy.VoxelBasicEnemyRasterizer
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.TargetFps
import kotlin.math.roundToInt

enum class DeviceTier(val label: String, val summary: String) {
    LOW_END("Low-End", "Prioritizes stable frame pacing, compact memory, and battery efficiency"),
    MID_RANGE("Mid-Range", "Balanced GPU & memory for Standard or HD rendering up to 60 FPS"),
    HIGH_END("High-End", "Strong GPU & memory for HD/Full HD/HDR and high-refresh modes"),
    FLAGSHIP("Flagship", "Peak GPU & display capability for Ultra HDR, Extreme, and 90 FPS")
}

enum class ThermalState(val label: String) {
    NOMINAL("Nominal"),
    LIGHT("Warm"),
    MODERATE("Moderate"),
    SEVERE("Throttling"),
    UNKNOWN("Unavailable")
}

data class GraphicsBenchmarkResult(
    val avgFrameMs: Float,
    val p95FrameMs: Float,
    val estimatedSustainableFps: Int,
    val passed60Fps: Boolean,
    val passed90Fps: Boolean,
    val score: Int,
    val completedAtMs: Long = System.currentTimeMillis()
)

data class DeviceCapabilityProfile(
    val gpuRenderer: String = "Unknown GPU",
    val gpuVendor: String = "Unknown",
    val glVersion: String = "OpenGL ES",
    val maxTextureSize: Int = 4096,
    val supportsRgbaF16: Boolean = false,
    val cpuCores: Int = 4,
    val is64Bit: Boolean = true,
    val totalRamMb: Long = 4096L,
    val availableRamMb: Long = 2048L,
    val lowRamDevice: Boolean = false,
    val maxHeapMb: Long = 256L,
    val androidApiLevel: Int = 34,
    val currentRefreshRateHz: Float = 60f,
    val maxRefreshRateHz: Float = 60f,
    val supports90HzPlus: Boolean = false,
    val isPhysicalHdrDisplay: Boolean = false,
    val thermalStatus: ThermalState = ThermalState.NOMINAL,
    val deviceTier: DeviceTier = DeviceTier.MID_RANGE,
    val recommendedPreset: GraphicsQuality = GraphicsQuality.STANDARD,
    val recommendedFps: TargetFps = TargetFps.FPS_60,
    val benchmarkResult: GraphicsBenchmarkResult? = null
) {
    val hardwareSummary: String
        get() = "${String.format(java.util.Locale.US, "%.1f", totalRamMb / 1024f)} GB RAM • ${cpuCores}C • ${maxRefreshRateHz.roundToInt()}Hz • $gpuRenderer"
}

object DeviceCapabilityDetector {

    private data class GlProbeInfo(
        val renderer: String,
        val vendor: String,
        val version: String,
        val maxTextureSize: Int
    )

    fun detect(context: Context?, existingBenchmark: GraphicsBenchmarkResult? = null): DeviceCapabilityProfile {
        if (context == null) {
            return classify(
                gpuRenderer = "JVM Reference Renderer",
                gpuVendor = "Host JVM",
                glVersion = "Software",
                maxTextureSize = 4096,
                supportsRgbaF16 = false,
                cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
                is64Bit = true,
                totalRamMb = 4096L,
                availableRamMb = 2048L,
                lowRamDevice = false,
                maxHeapMb = (Runtime.getRuntime().maxMemory() / (1024L * 1024L)).coerceAtLeast(128L),
                androidApiLevel = 34,
                currentRefreshRateHz = 60f,
                maxRefreshRateHz = 60f,
                isPhysicalHdrDisplay = false,
                thermalStatus = ThermalState.NOMINAL,
                benchmarkResult = existingBenchmark
            )
        }

        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val hasMemInfo = runCatching { am?.getMemoryInfo(memInfo); am != null }.getOrDefault(false)
        val totalRamMb = if (hasMemInfo) (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L) else 4096L
        val availRamMb = if (hasMemInfo) (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(128L) else 2048L
        val lowRamDevice = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val maxHeapMb = (Runtime.getRuntime().maxMemory() / (1024L * 1024L)).coerceAtLeast(64L)
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()

        val display = resolvePrimaryDisplay(appContext)
        val currentHz = runCatching { display?.refreshRate ?: 60f }.getOrDefault(60f).coerceAtLeast(30f)
        val maxHz = runCatching {
            if (display != null) {
                display.supportedModes.maxOfOrNull { it.refreshRate } ?: currentHz
            } else {
                currentHz
            }
        }.getOrDefault(currentHz).coerceAtLeast(currentHz)

        val isPhysicalHdr = runCatching {
            val configHdr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.resources.configuration.isScreenHdr
            } else {
                false
            }
            val displayHdr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && display != null) {
                @Suppress("DEPRECATION")
                display.isHdr
            } else {
                false
            }
            configHdr || displayHdr
        }.getOrDefault(false)

        val thermal = detectThermalStatus(appContext)
        val glInfo = probeOpenGlInfo()
        val supportsF16 = probeRgbaF16Support()

        return classify(
            gpuRenderer = glInfo.renderer,
            gpuVendor = glInfo.vendor,
            glVersion = glInfo.version,
            maxTextureSize = glInfo.maxTextureSize,
            supportsRgbaF16 = supportsF16,
            cpuCores = cpuCores,
            is64Bit = is64Bit,
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            lowRamDevice = lowRamDevice,
            maxHeapMb = maxHeapMb,
            androidApiLevel = Build.VERSION.SDK_INT,
            currentRefreshRateHz = currentHz,
            maxRefreshRateHz = maxHz,
            isPhysicalHdrDisplay = isPhysicalHdr,
            thermalStatus = thermal,
            benchmarkResult = existingBenchmark
        )
    }

    fun classify(
        gpuRenderer: String,
        gpuVendor: String,
        glVersion: String,
        maxTextureSize: Int,
        supportsRgbaF16: Boolean,
        cpuCores: Int,
        is64Bit: Boolean,
        totalRamMb: Long,
        availableRamMb: Long,
        lowRamDevice: Boolean,
        maxHeapMb: Long,
        androidApiLevel: Int,
        currentRefreshRateHz: Float,
        maxRefreshRateHz: Float,
        isPhysicalHdrDisplay: Boolean,
        thermalStatus: ThermalState,
        benchmarkResult: GraphicsBenchmarkResult? = null
    ): DeviceCapabilityProfile {
        val supports90HzPlus = maxRefreshRateHz >= 85f
        val gpuScore = estimateGpuCapabilityScore(gpuRenderer, maxTextureSize, supportsRgbaF16)

        var points = 0
        points += when {
            totalRamMb >= 10_000L -> 4
            totalRamMb >= 7_000L -> 3
            totalRamMb >= 4_500L -> 2
            totalRamMb >= 3_000L -> 1
            else -> 0
        }
        points += when {
            maxHeapMb >= 512L -> 2
            maxHeapMb >= 256L -> 1
            else -> 0
        }
        points += when {
            cpuCores >= 8 && is64Bit -> 2
            cpuCores >= 6 && is64Bit -> 1
            else -> 0
        }
        points += gpuScore
        if (supports90HzPlus) points += 1

        // Incorporate actual measured benchmark throughput when present
        val benchPointsAdjust = when {
            benchmarkResult == null -> 0
            benchmarkResult.passed90Fps && benchmarkResult.score >= 85 -> 2
            benchmarkResult.passed60Fps && benchmarkResult.score >= 60 -> 1
            benchmarkResult.estimatedSustainableFps < 40 -> -2
            benchmarkResult.estimatedSustainableFps < 55 -> -1
            else -> 0
        }
        val effectivePoints = (points + benchPointsAdjust).coerceAtLeast(0)

        val tier = when {
            lowRamDevice || totalRamMb <= 2560L || maxHeapMb <= 128L || maxTextureSize < 2048 || effectivePoints <= 3 ->
                DeviceTier.LOW_END
            effectivePoints <= 6 || totalRamMb < 5500L ->
                DeviceTier.MID_RANGE
            effectivePoints <= 9 || totalRamMb < 7500L ->
                DeviceTier.HIGH_END
            else ->
                DeviceTier.FLAGSHIP
        }

        val recPreset = when (tier) {
            DeviceTier.LOW_END -> GraphicsQuality.SMOOTH
            DeviceTier.MID_RANGE -> GraphicsQuality.STANDARD
            DeviceTier.HIGH_END -> if (supportsRgbaF16) GraphicsQuality.HDR else GraphicsQuality.FULL_HD
            DeviceTier.FLAGSHIP -> if (supportsRgbaF16) GraphicsQuality.ULTRA_HDR else GraphicsQuality.FULL_HD
        }

        val recFps = when (tier) {
            DeviceTier.LOW_END -> {
                if (benchmarkResult != null && benchmarkResult.passed60Fps && thermalStatus != ThermalState.SEVERE) {
                    TargetFps.FPS_60
                } else {
                    TargetFps.FPS_30
                }
            }
            DeviceTier.MID_RANGE -> TargetFps.FPS_60
            DeviceTier.HIGH_END, DeviceTier.FLAGSHIP -> {
                val can90 = supports90HzPlus &&
                    thermalStatus != ThermalState.SEVERE &&
                    (benchmarkResult?.passed90Fps == true)
                if (can90) TargetFps.FPS_90 else TargetFps.FPS_60
            }
        }

        return DeviceCapabilityProfile(
            gpuRenderer = gpuRenderer,
            gpuVendor = gpuVendor,
            glVersion = glVersion,
            maxTextureSize = maxTextureSize,
            supportsRgbaF16 = supportsRgbaF16,
            cpuCores = cpuCores,
            is64Bit = is64Bit,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            lowRamDevice = lowRamDevice,
            maxHeapMb = maxHeapMb,
            androidApiLevel = androidApiLevel,
            currentRefreshRateHz = currentRefreshRateHz,
            maxRefreshRateHz = maxRefreshRateHz,
            supports90HzPlus = supports90HzPlus,
            isPhysicalHdrDisplay = isPhysicalHdrDisplay,
            thermalStatus = thermalStatus,
            deviceTier = tier,
            recommendedPreset = recPreset,
            recommendedFps = recFps,
            benchmarkResult = benchmarkResult
        )
    }

    private fun estimateGpuCapabilityScore(
        renderer: String,
        maxTextureSize: Int,
        supportsRgbaF16: Boolean
    ): Int {
        val lower = renderer.lowercase()
        var score = when {
            maxTextureSize >= 8192 -> 2
            maxTextureSize >= 4096 -> 1
            else -> 0
        }
        if (supportsRgbaF16) score += 1
        // Evaluate known GPU families strictly as capability hints alongside memory/benchmark
        val isFlagshipGpu = Regex("""adreno\s*\(tm\)\s*(7[3-9]0|8\d0)|adreno\s*(7[3-9]0|8\d0)|immortalis|mali-g7[2-9]\d|xclipse\s*9\d0""").containsMatchIn(lower)
        val isLowGpu = Regex("""adreno\s*(3\d\d|50[0-8]|610)|mali-g3\d|mali-4\d\d|powervr\s*ge8|swiftshader|llvmpipe""").containsMatchIn(lower)
        if (isFlagshipGpu) score += 2
        else if (isLowGpu) score -= 1
        return score.coerceIn(0, 4)
    }

    private fun resolvePrimaryDisplay(context: Context): Display? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val defaultDisp = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            if (defaultDisp != null) return defaultDisp
        }
        @Suppress("DEPRECATION")
        return (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
    }

    private fun detectThermalStatus(context: Context): ThermalState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalState.UNKNOWN
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalState.NOMINAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalState.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalState.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE,
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalState.SEVERE
                else -> ThermalState.UNKNOWN
            }
        }.getOrDefault(ThermalState.UNKNOWN)
    }

    private fun probeRgbaF16Support(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.RGBA_F16)
            val canvas = Canvas(bmp)
            canvas.drawColor(android.graphics.Color.BLACK)
            val ok = !bmp.isRecycled && bmp.config == Bitmap.Config.RGBA_F16
            bmp.recycle()
            ok
        }.getOrDefault(false)
    }

    private fun probeOpenGlInfo(): GlProbeInfo {
        return runCatching {
            val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (dpy == EGL14.EGL_NO_DISPLAY) return GlProbeInfo("Hardware Canvas", "Android", "GLES", 4096)
            val vers = IntArray(2)
            if (!EGL14.eglInitialize(dpy, vers, 0, vers, 1)) {
                return GlProbeInfo("Hardware Canvas", "Android", "GLES", 4096)
            }
            val configAttrib = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(dpy, configAttrib, 0, configs, 0, 1, numConfigs, 0)
            val cfg = configs[0] ?: return GlProbeInfo("Hardware Canvas", "Android", "GLES", 4096)
            val surfAttrib = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            val surf = EGL14.eglCreatePbufferSurface(dpy, cfg, surfAttrib, 0)
            val ctxAttrib = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            val ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, ctxAttrib, 0)
            EGL14.eglMakeCurrent(dpy, surf, surf, ctx)

            val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.takeIf { it.isNotBlank() } ?: "Hardware GPU"
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.takeIf { it.isNotBlank() } ?: "Android"
            val version = GLES20.glGetString(GLES20.GL_VERSION)?.takeIf { it.isNotBlank() } ?: "OpenGL ES 2.0"
            val maxTex = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
            val safeMaxTex = maxTex[0].takeIf { it >= 512 } ?: 4096

            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(dpy, surf)
            EGL14.eglDestroyContext(dpy, ctx)
            EGL14.eglTerminate(dpy)
            GlProbeInfo(renderer, vendor, version, safeMaxTex)
        }.getOrDefault(GlProbeInfo("Android GPU", "Android", "OpenGL ES", 4096))
    }
}

object GraphicsBenchmarkRunner {

    fun runControlledBenchmark(
        profile: DeviceCapabilityProfile,
        onProgress: ((Float) -> Unit)? = null
    ): GraphicsBenchmarkResult {
        val dragonModel = RedDragonModel()
        val dragonRasterizer = VoxelDragonRasterizer()
        val enemyRasterizer = VoxelBasicEnemyRasterizer()
        val enemyPose = BasicEnemyPose()

        // Test controlled Canvas + Bitmap rendering workload when Android Bitmap is available
        val benchBmp = runCatching {
            Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        }.getOrNull()
        val benchCanvas = benchBmp?.let { runCatching { Canvas(it) }.getOrNull() }
        val spriteBmp = runCatching {
            Bitmap.createBitmap(VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H, Bitmap.Config.ARGB_8888)
        }.getOrNull()
        val paint = runCatching {
            Paint().apply {
                isAntiAlias = true
                isFilterBitmap = true
                shader = LinearGradient(
                    0f, 0f, 0f, 720f,
                    intArrayOf(0xFF141B30.toInt(), 0xFF3E689C.toInt(), 0xFFEB9866.toInt()),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
        }.getOrNull()

        val frameSamplesMs = FloatArray(18)
        try {
            // 2 warmup passes to avoid JIT cold bias
            repeat(2) {
                dragonModel.step(0.016f, walking = true, mouthOpen = false, attacking = false)
                dragonRasterizer.rasterizeHighRes(dragonModel, facingRight = true)
            }

            for (i in frameSamplesMs.indices) {
                val startNs = System.nanoTime()
                dragonModel.step(0.016f, walking = true, mouthOpen = (i % 3 == 0), attacking = (i % 4 == 0))
                val hiDragon = dragonRasterizer.rasterizeHighRes(dragonModel, facingRight = true)
                enemyRasterizer.rasterizeHighRes(enemyPose, facingRight = false)

                if (benchCanvas != null && spriteBmp != null && paint != null) {
                    benchCanvas.drawRect(0f, 0f, 1280f, 720f, paint)
                    spriteBmp.setPixels(
                        hiDragon, 0, VoxelDragonRasterizer.HI_W,
                        0, 0, VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H
                    )
                    benchCanvas.drawBitmap(spriteBmp, 320f, 220f, paint)
                }
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000f).coerceAtLeast(0.25f)
                frameSamplesMs[i] = elapsedMs
                onProgress?.invoke((i + 1).toFloat() / frameSamplesMs.size.toFloat())
            }
        } finally {
            benchBmp?.let { if (!it.isRecycled) it.recycle() }
            spriteBmp?.let { if (!it.isRecycled) it.recycle() }
        }

        val sorted = frameSamplesMs.sortedArray()
        val avgMs = frameSamplesMs.average().toFloat().coerceAtLeast(0.25f)
        val p95Index = (kotlin.math.ceil(sorted.size * 0.95).toInt() - 1).coerceIn(0, sorted.lastIndex)
        val p95Ms = sorted[p95Index]

        // Blend measured CPU/Canvas frame time with display refresh & GPU capability
        val rawFpsEstimate = (1000f / avgMs).roundToInt().coerceIn(15, 144)
        val thermalCap = when (profile.thermalStatus) {
            ThermalState.SEVERE -> 45
            ThermalState.MODERATE -> 60
            else -> 120
        }
        val effectiveSustainableFps = rawFpsEstimate
            .coerceAtMost(profile.maxRefreshRateHz.roundToInt().coerceAtLeast(30))
            .coerceAtMost(thermalCap)

        val passed60 = p95Ms <= 16.8f && effectiveSustainableFps >= 55
        val passed90 = profile.supports90HzPlus && p95Ms <= 11.2f && effectiveSustainableFps >= 85
        val score = (100f * (12.0f / avgMs.coerceAtLeast(8.0f)) *
            if (profile.totalRamMb >= 6000L) 1.0f else 0.85f).roundToInt().coerceIn(20, 100)

        return GraphicsBenchmarkResult(
            avgFrameMs = avgMs,
            p95FrameMs = p95Ms,
            estimatedSustainableFps = effectiveSustainableFps,
            passed60Fps = passed60,
            passed90Fps = passed90,
            score = score
        )
    }
}
