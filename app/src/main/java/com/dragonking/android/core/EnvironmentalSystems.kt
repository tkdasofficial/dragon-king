package com.dragonking.android.core

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

enum class DestructibleMaterial {
    WOOD,
    CRATE,
    STONE,
    METAL,
    ABYSSAL_CRYSTAL
}

enum class DestructionStage {
    INTACT,
    DAMAGED,
    CRACKED,
    BREAKING,
    DESTROYED
}

class DestructibleObject(
    val id: Int,
    var x: Float,
    var y: Float,
    val width: Float,
    val height: Float,
    val material: DestructibleMaterial = DestructibleMaterial.STONE,
    val maxIntegrity: Float = 6f,
    val isFloatingPlatform: Boolean = false,
    val blocksBossRoute: Boolean = false,
    val canHurtOnFall: Boolean = false,
    val breakableByFlame: Boolean = true,
    val minImpactForce: Float = 0f,
    val breakingDurationSec: Float = 0.28f
) {
    var integrity: Float = maxIntegrity
        private set
    var stage: DestructionStage = DestructionStage.INTACT
        private set
    var breakingTimer: Float = 0f
        private set
    var hitFlashTimer: Float = 0f
        private set
    var shakeTimer: Float = 0f
        private set
    var shakeAmp: Float = 0f
        private set

    val isSolid: Boolean
        get() = stage != DestructionStage.BREAKING && stage != DestructionStage.DESTROYED

    val isVisible: Boolean
        get() = stage != DestructionStage.DESTROYED

    fun reset() {
        integrity = maxIntegrity
        stage = DestructionStage.INTACT
        breakingTimer = 0f
        hitFlashTimer = 0f
        shakeTimer = 0f
        shakeAmp = 0f
    }

    fun applyDamage(amount: Float, force: Float = 0f, shakeStrength: Float = 0.1f): Boolean {
        if (stage == DestructionStage.BREAKING || stage == DestructionStage.DESTROYED) return false
        if (force < minImpactForce && amount <= 0f) return false

        integrity = max(0f, integrity - max(0f, amount))
        hitFlashTimer = 0.12f
        shakeTimer = 0.18f
        shakeAmp = max(shakeAmp, shakeStrength * 12f).coerceIn(0.6f, 2.5f)

        if (integrity <= 0f) {
            stage = DestructionStage.BREAKING
            breakingTimer = breakingDurationSec
            return false
        }

        val ratio = integrity / max(0.01f, maxIntegrity)
        stage = when {
            ratio <= 0.38f -> DestructionStage.CRACKED
            ratio <= 0.72f -> DestructionStage.DAMAGED
            else -> DestructionStage.INTACT
        }
        return false
    }

    fun step(dt: Float): Boolean {
        if (hitFlashTimer > 0f) hitFlashTimer = max(0f, hitFlashTimer - dt)
        if (shakeTimer > 0f) shakeTimer = max(0f, shakeTimer - dt)
        if (stage == DestructionStage.BREAKING) {
            breakingTimer = max(0f, breakingTimer - dt)
            if (breakingTimer <= 0f) {
                stage = DestructionStage.DESTROYED
                return true
            }
        }
        return false
    }
}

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

    fun reset() {
        surfaceY = y
    }

    fun step(animTime: Float) {
        surfaceY = if (tideAmplitude > 0f && tidePeriodSec > 0.05f) {
            val phase = (animTime / tidePeriodSec) * (2f * PI.toFloat()) + phaseOffset
            (y + sin(phase) * tideAmplitude).coerceIn(y - tideAmplitude, y + height - 8f)
        } else {
            y
        }
    }

    fun containsCenter(cx: Float, cy: Float): Boolean =
        cx >= x && cx <= x + width && cy >= surfaceY && cy <= y + height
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
    var forceX: Float = 0f
        private set
    var forceY: Float = 0f
        private set
    var warningIntensity: Float = 0f
        private set
    var isActive: Boolean = false
        private set

    fun reset() {
        forceX = 0f
        forceY = 0f
        warningIntensity = 0f
        isActive = false
    }

    fun step(animTime: Float): Boolean {
        val period = max(0.5f, cycleSec)
        val t = (animTime + phaseOffset) % period
        val idleTime = max(0f, period - activeSec)
        val warnStart = max(0f, idleTime - warningLeadSec)

        val wasActive = isActive
        if (t >= idleTime) {
            isActive = true
            warningIntensity = 0f
            forceX = baseDirX * strength
            forceY = baseDirY * strength
        } else if (t >= warnStart && warningLeadSec > 0.01f) {
            isActive = false
            warningIntensity = ((t - warnStart) / warningLeadSec).coerceIn(0f, 1f)
            forceX = 0f
            forceY = 0f
        } else {
            isActive = false
            warningIntensity = 0f
            forceX = 0f
            forceY = 0f
        }
        return !wasActive && isActive
    }

    fun containsCenter(cx: Float, cy: Float): Boolean =
        cx >= x && cx <= x + width && cy >= y && cy <= y + height
}

class GlideZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val liftMultiplier: Float = 1f
) {
    fun containsCenter(cx: Float, cy: Float): Boolean =
        cx >= x && cx <= x + width && cy >= y && cy <= y + height
}
