package com.dragonking.android.core

import kotlin.math.max

enum class DestructibleMaterial {
    WOOD,
    STONE,
    METAL,
    ABYSSAL_CRYSTAL,
    CRATE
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
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val material: DestructibleMaterial = DestructibleMaterial.STONE,
    maxIntegrity: Float = 6f,
    val isFloatingPlatform: Boolean = false,
    val blocksBossRoute: Boolean = false,
    val canHurtOnFall: Boolean = false,
    val breakableByFlame: Boolean = true,
    val minImpactForce: Float = 0f,
    maxHp: Int? = null
) {
    val maxIntegrity: Float = (maxHp?.toFloat() ?: maxIntegrity).coerceAtLeast(1f)
    var integrity: Float = this.maxIntegrity
        private set
    var stage: DestructionStage = DestructionStage.INTACT
        private set
    var shakeTimer: Float = 0f
        private set
    var shakeAmp: Float = 0f
        private set
    var hitFlashTimer: Float = 0f
        private set
    var breakingTimer: Float = 0f
        private set
    val breakingDurationSec: Float = 0.24f

    val isSolid: Boolean
        get() = stage != DestructionStage.BREAKING && stage != DestructionStage.DESTROYED

    val isVisible: Boolean
        get() = stage != DestructionStage.DESTROYED

    fun reset() {
        integrity = maxIntegrity
        stage = DestructionStage.INTACT
        shakeTimer = 0f
        shakeAmp = 0f
        hitFlashTimer = 0f
        breakingTimer = 0f
    }

    fun step(dt: Float): Boolean {
        if (shakeTimer > 0f) {
            shakeTimer = max(0f, shakeTimer - dt)
            if (shakeTimer <= 0f) shakeAmp = 0f
        }
        if (hitFlashTimer > 0f) {
            hitFlashTimer = max(0f, hitFlashTimer - dt)
        }
        if (stage == DestructionStage.BREAKING) {
            breakingTimer = max(0f, breakingTimer - dt)
            if (breakingTimer <= 0f) {
                stage = DestructionStage.DESTROYED
                return true
            }
        }
        return false
    }

    fun applyDamage(amount: Float, force: Float = 1f, shakeStrength: Float = 0.1f): Boolean {
        if (stage == DestructionStage.BREAKING || stage == DestructionStage.DESTROYED) return false
        if (force < minImpactForce) return false

        integrity = max(0f, integrity - max(0.1f, amount))
        hitFlashTimer = 0.12f
        if (shakeStrength > 0f) {
            shakeTimer = max(shakeTimer, 0.16f)
            shakeAmp = max(shakeAmp, shakeStrength * 6f).coerceAtMost(2.5f)
        }

        if (integrity <= 0f) {
            stage = DestructionStage.BREAKING
            breakingTimer = breakingDurationSec
            return false
        }

        val ratio = integrity / maxIntegrity
        stage = when {
            ratio <= 0.35f -> DestructionStage.CRACKED
            ratio <= 0.72f -> DestructionStage.DAMAGED
            else -> DestructionStage.INTACT
        }
        return false
    }
}
