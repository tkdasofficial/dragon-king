package com.dragonking.android.graphics

import com.dragonking.android.settings.GraphicsQuality
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Planned internal rendering target & aspect-preserving viewport geometry.
 */
data class RenderResolutionSpec(
    val requestedQuality: GraphicsQuality,
    val effectiveQuality: GraphicsQuality,
    val internalWidth: Int,
    val internalHeight: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val viewportLeft: Float,
    val viewportTop: Float,
    val viewportDrawWidth: Float,
    val viewportDrawHeight: Float,
    val isLetterboxed: Boolean,
    val isFallbackActive: Boolean,
    val dynamicScaleFactor: Float = 1.0f,
    val isDynamicScaled: Boolean = false,
    val isHdrSurface: Boolean = false
)

/**
 * Computes aspect-ratio-safe internal rendering resolutions from 16:9 quality presets
 * (960x540 up to 3840x2160), applies optional Dynamic Resolution Scaling, and gracefully
 * scales or falls back if device bitmap or heap limits are exceeded.
 */
object RenderResolutionPlanner {
    const val MIN_WORLD_ASPECT = 4f / 3f
    const val MAX_WORLD_ASPECT = 21f / 9f
    const val REFERENCE_ASPECT = 16f / 9f
    const val DEFAULT_MAX_BITMAP_DIM = 4096
    const val DEFAULT_MAX_BUFFER_PIXELS = 9_000_000

    fun maxBufferPixelsForHeap(maxHeapBytes: Long): Int {
        return when {
            maxHeapBytes <= 0L -> DEFAULT_MAX_BUFFER_PIXELS
            maxHeapBytes <= 64L * 1024L * 1024L -> 1_050_000
            maxHeapBytes <= 128L * 1024L * 1024L -> 1_800_000
            maxHeapBytes <= 256L * 1024L * 1024L -> 3_800_000
            else -> DEFAULT_MAX_BUFFER_PIXELS
        }
    }

    fun plan(
        requestedQuality: GraphicsQuality,
        screenWidth: Int,
        screenHeight: Int,
        maxSupportedDimension: Int = DEFAULT_MAX_BITMAP_DIM,
        maxBufferPixels: Int = DEFAULT_MAX_BUFFER_PIXELS,
        dynamicScaleFactor: Float = 1.0f,
        wantsHdrSurface: Boolean = false,
        supportsHdrSurface: Boolean = false
    ): RenderResolutionSpec {
        val safeScreenW = screenWidth.coerceAtLeast(1)
        val safeScreenH = screenHeight.coerceAtLeast(1)
        val safeMaxDim = maxSupportedDimension.coerceAtLeast(64)
        val safeMaxPixels = maxBufferPixels.coerceAtLeast(64 * 64)
        val clampedDynScale = dynamicScaleFactor.coerceIn(0.60f, 1.0f)

        val screenAspect = safeScreenW.toFloat() / safeScreenH.toFloat()
        val worldAspect = screenAspect.coerceIn(MIN_WORLD_ASPECT, MAX_WORLD_ASPECT)

        // HDR half-float F16 uses 8 bytes/pixel instead of 4; account for it in pixel budget
        val useHdr = wantsHdrSurface && supportsHdrSurface
        val effectivePixelBudget = if (useHdr) (safeMaxPixels / 2).coerceAtLeast(64 * 64) else safeMaxPixels

        var currentQuality = requestedQuality
        var internalW: Int
        var internalH: Int

        while (true) {
            val basePair = computeForAspect(currentQuality, worldAspect)
            internalW = (basePair.first * clampedDynScale).roundToInt().coerceAtLeast(64)
            internalH = (basePair.second * clampedDynScale).roundToInt().coerceAtLeast(48)

            val fitsDims = internalW <= safeMaxDim && internalH <= safeMaxDim
            val fitsPixels = internalW.toLong() * internalH.toLong() <= effectivePixelBudget.toLong()
            if (fitsDims && fitsPixels) {
                break
            }
            val lower = currentQuality.fallbackLower()
            if (lower != null) {
                currentQuality = lower
            } else {
                // Even SMOOTH exceeded constrained hardware limits: scale down preserving aspect ratio
                val dimScale = minOf(
                    safeMaxDim.toFloat() / internalW.toFloat(),
                    safeMaxDim.toFloat() / internalH.toFloat()
                )
                val pixScale = sqrt(
                    effectivePixelBudget.toFloat() / (internalW.toFloat() * internalH.toFloat())
                )
                val factor = minOf(dimScale, pixScale, 1f)
                internalW = (internalW * factor).roundToInt().coerceAtLeast(64)
                internalH = (internalH * factor).roundToInt().coerceAtLeast(48)
                break
            }
        }

        val fitScale = minOf(
            safeScreenW.toFloat() / internalW.toFloat(),
            safeScreenH.toFloat() / internalH.toFloat()
        )
        val drawW = internalW.toFloat() * fitScale
        val drawH = internalH.toFloat() * fitScale
        val left = (safeScreenW.toFloat() - drawW) * 0.5f
        val top = (safeScreenH.toFloat() - drawH) * 0.5f
        val letterboxed = abs(drawW - safeScreenW.toFloat()) > 1.5f ||
            abs(drawH - safeScreenH.toFloat()) > 1.5f

        return RenderResolutionSpec(
            requestedQuality = requestedQuality,
            effectiveQuality = currentQuality,
            internalWidth = internalW,
            internalHeight = internalH,
            screenWidth = safeScreenW,
            screenHeight = safeScreenH,
            viewportLeft = left,
            viewportTop = top,
            viewportDrawWidth = drawW,
            viewportDrawHeight = drawH,
            isLetterboxed = letterboxed,
            isFallbackActive = currentQuality != requestedQuality,
            dynamicScaleFactor = clampedDynScale,
            isDynamicScaled = clampedDynScale < 0.99f,
            isHdrSurface = useHdr
        )
    }

    private fun computeForAspect(quality: GraphicsQuality, aspect: Float): Pair<Int, Int> {
        return if (aspect >= REFERENCE_ASPECT) {
            val h = quality.referenceHeight
            val w = (h * aspect).roundToInt().coerceAtLeast(16)
            w to h
        } else {
            val w = quality.referenceWidth
            val h = (w / aspect).roundToInt().coerceAtLeast(16)
            w to h
        }
    }
}
