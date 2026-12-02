package com.dragonking.android.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class AirPocket(
    val x: Float,
    val y: Float,
    val radius: Float = 18f
)

class WaterZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val currentVx: Float = 0f,
    val currentVy: Float = 0f,
    val tideAmplitude: Float = 0f,
    val tidePeriodSec: Float = 6f,
    val phaseOffset: Float = 0f,
    val airPockets: List<AirPocket> = emptyList()
) {
    var surfaceY: Float = y
        private set

    fun containsCenter(cx: Float, cy: Float): Boolean {
        return cx >= x && cx <= x + width && cy >= surfaceY && cy <= y + height
    }

    fun step(animTime: Float) {
        if (tideAmplitude != 0f && tidePeriodSec > 0.001f) {
            val omega = (2f * PI.toFloat()) / tidePeriodSec
            val rawSurface = y + sin(animTime * omega + phaseOffset) * tideAmplitude
            val minY = y - abs(tideAmplitude)
            val maxY = max(y, y + height - 6f)
            surfaceY = rawSurface.coerceIn(minY, maxY)
        } else {
            surfaceY = y
        }
    }

    fun reset() {
        surfaceY = y
    }
}

class WindZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val baseDirX: Float,
    val baseDirY: Float,
    val strength: Float,
    val cycleSec: Float = 6.5f,
    val activeSec: Float = 3.2f,
    val warningLeadSec: Float = 1.1f,
    val isStorm: Boolean = false,
    val phaseOffset: Float = 0f
) {
    private val normDirX: Float
    private val normDirY: Float

    var forceX: Float = 0f
        private set
    var forceY: Float = 0f
        private set
    var warningIntensity: Float = 0f
        private set
    var isActive: Boolean = false
        private set
    private var wasActive: Boolean = false

    init {
        val len = sqrt(baseDirX * baseDirX + baseDirY * baseDirY)
        if (len > 0.0001f) {
            normDirX = baseDirX / len
            normDirY = baseDirY / len
        } else {
            normDirX = 0f
            normDirY = 0f
        }
    }

    fun containsCenter(cx: Float, cy: Float): Boolean {
        return cx >= x && cx <= x + width && cy >= y && cy <= y + height
    }

    fun step(animTime: Float): Boolean {
        if (cycleSec <= 0.001f || activeSec >= cycleSec) {
            val newlyStarted = !wasActive
            isActive = true
            wasActive = true
            forceX = normDirX * strength
            forceY = normDirY * strength
            warningIntensity = 0f
            return newlyStarted
        }

        val phase = (((animTime + phaseOffset) % cycleSec) + cycleSec) % cycleSec
        val warnStart = max(0f, cycleSec - warningLeadSec)

        if (phase < activeSec) {
            isActive = true
            forceX = normDirX * strength
            forceY = normDirY * strength
            warningIntensity = 0f
        } else {
            isActive = false
            forceX = 0f
            forceY = 0f
            warningIntensity = if (warningLeadSec > 0.001f && phase >= warnStart) {
                ((phase - warnStart) / warningLeadSec).coerceIn(0f, 1f)
            } else {
                0f
            }
        }

        val gustStarted = isActive && !wasActive
        wasActive = isActive
        return gustStarted
    }

    fun reset() {
        forceX = 0f
        forceY = 0f
        warningIntensity = 0f
        isActive = false
        wasActive = false
    }
}

data class GlideZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val liftMultiplier: Float = 1f
) {
    fun containsCenter(cx: Float, cy: Float): Boolean {
        return cx >= x && cx <= x + width && cy >= y && cy <= y + height
    }
}
