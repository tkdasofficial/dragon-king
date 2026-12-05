package com.dragonking.android.core

import com.dragonking.android.entities.dragons.DragonAbilityIconKind

enum class TileType(val solid: Boolean, val burnable: Boolean = false, val lethal: Boolean = false) {
    EMPTY(solid = false),
    GRASS_TOP(solid = true),
    DIRT(solid = true),
    STONE(solid = true),
    MOSS_STONE(solid = true),
    CRACKED_STONE(solid = true, burnable = true),
    CRATE(solid = true, burnable = true),
    SPIKE(solid = false, lethal = true),
    BRAZIER_OFF(solid = false),
    BRAZIER_ON(solid = false),
    GEM(solid = false),
    CHECKPOINT_OFF(solid = false),
    CHECKPOINT_ON(solid = false),
    GOAL(solid = false)
}

enum class LevelBiome {
    EMERALD_FOOTHILLS,
    OBSIDIAN_CRAGS,
    FORSAKEN_CITADEL,
    SHATTERED_ABYSS,
    CINDERHEART_CRUCIBLE
}

enum class CollapsingPlatformState {
    INTACT,
    SHAKING,
    COLLAPSED
}

data class CollapsingPlatform(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float = 10f,
    val shakeDelay: Float = 0.48f,
    val respawnDelay: Float = 2.6f,
    val isFalseFloor: Boolean = false
) {
    var state: CollapsingPlatformState = CollapsingPlatformState.INTACT
    var timer: Float = 0f

    val isSolid: Boolean
        get() = state != CollapsingPlatformState.COLLAPSED

    fun reset() {
        state = CollapsingPlatformState.INTACT
        timer = 0f
    }
}

data class SwingingHazard(
    val id: Int,
    val pivotX: Float,
    val pivotY: Float,
    val lengthPx: Float,
    val maxAngleRad: Float,
    val speedRadPerSec: Float,
    val phaseOffset: Float = 0f,
    val bobRadiusPx: Float = 6f
) {
    var angleRad: Float = 0f
    var bobX: Float = pivotX
    var bobY: Float = pivotY + lengthPx
    var renderPrevBobX: Float = bobX
    var renderPrevBobY: Float = bobY

    fun reset() {
        angleRad = maxAngleRad * kotlin.math.sin(phaseOffset)
        bobX = pivotX + kotlin.math.sin(angleRad) * lengthPx
        bobY = pivotY + kotlin.math.cos(angleRad) * lengthPx
        renderPrevBobX = bobX
        renderPrevBobY = bobY
    }
}

enum class FallingRockState {
    IDLE,
    WARNING,
    FALLING,
    COOLDOWN
}

data class FallingRockHazard(
    val id: Int,
    val x: Float,
    val startY: Float,
    val width: Float = 14f,
    val height: Float = 14f,
    val triggerRangeX: Float = 42f,
    val warningDelay: Float = 0.55f,
    val fallSpeed: Float = 148f,
    val cooldownDelay: Float = 2.6f
) {
    var y: Float = startY
    var vy: Float = 0f
    var stopY: Float = 176f
    var state: FallingRockState = FallingRockState.IDLE
    var timer: Float = 0f
    var renderPrevY: Float = startY

    fun reset() {
        y = startY
        vy = 0f
        state = FallingRockState.IDLE
        timer = 0f
        renderPrevY = startY
    }
}

data class InteractiveSwitch(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetGateId: Int
) {
    var activated: Boolean = false

    fun reset() {
        activated = false
    }
}

data class LockedGate(
    val id: Int,
    val col: Int,
    val topRow: Int,
    val bottomRow: Int
) {
    var isOpen: Boolean = false
    var openProgress: Float = 0f

    fun reset() {
        isOpen = false
        openProgress = 0f
    }
}

data class MovingPlatform(
    val id: Int,
    var x: Float,
    var y: Float,
    val width: Float,
    val height: Float,
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val speedX: Float = 0f,
    val speedY: Float = 0f,
    val pauseSeconds: Float = 0.28f,
    val startReversed: Boolean = false
) {
    val initialX: Float = x
    val initialY: Float = y
    var dir: Float = if (startReversed) -1f else 1f
    var pauseTimer: Float = 0f
    var dx: Float = 0f
    var dy: Float = 0f
    var renderPrevX: Float = initialX
    var renderPrevY: Float = initialY

    fun reset() {
        x = initialX
        y = initialY
        dir = if (startReversed) -1f else 1f
        pauseTimer = 0f
        dx = 0f
        dy = 0f
        renderPrevX = initialX
        renderPrevY = initialY
    }
}

enum class ParticleKind {
    FLAME,
    AMBIENT_SPARK,
    SPARK,
    SMOKE,
    WOOD_ASH,
    TAIL_SHOCK
}

data class FireParticle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 0.35f,
    var size: Int = 2,
    var kind: ParticleKind = ParticleKind.FLAME,
    var deadlyToEnemies: Boolean = true,
    var damage: Int = GameConstants.NORMAL_FIRE_DAMAGE,
    var isFireBlast: Boolean = false,
    var blastId: Int = 0,
    var spawnOriginX: Float = 0f,
    var spawnOriginZ: Float = 0f,
    var maxTravelRange: Float = GameConstants.FIRE_RANGE_X
)

data class InputState(
    val moveLeft: Boolean = false,
    val moveRight: Boolean = false,
    val moveX: Float = 0f,
    val moveY: Float = 0f,
    val runHeld: Boolean = false,
    val cameraDeltaYawRad: Float = 0f,
    val cameraDeltaPitchRad: Float = 0f,
    val jumpHeld: Boolean = false,
    val jumpJustPressed: Boolean = false,
    val jumpJustReleased: Boolean = false,
    val fireHeld: Boolean = false,
    val fireJustPressed: Boolean = false,
    val abilityHeldMask: Int = 0,
    val abilityJustPressedMask: Int = 0
) {
    fun isAbilityHeld(slotIndex: Int): Boolean {
        if (slotIndex < 0 || slotIndex >= 31) return false
        return (abilityHeldMask and (1 shl slotIndex)) != 0 || (slotIndex == 0 && fireHeld)
    }

    fun isAbilityJustPressed(slotIndex: Int): Boolean {
        if (slotIndex < 0 || slotIndex >= 31) return false
        return (abilityJustPressedMask and (1 shl slotIndex)) != 0 || (slotIndex == 0 && fireJustPressed)
    }
}

data class HudAbilitySlotSnapshot(
    val abilityId: String,
    val slotIndex: Int,
    val name: String,
    val iconKind: DragonAbilityIconKind,
    val cooldownTotal: Float,
    val cooldownRemaining: Float,
    val isActive: Boolean = false
) {
    val isReady: Boolean get() = cooldownRemaining <= 0.001f
    val cooldownFraction: Float
        get() = if (cooldownTotal <= 0f) 0f else (cooldownRemaining / cooldownTotal).coerceIn(0f, 1f)
}

data class HudSnapshot(
    val hp: Int = GameConstants.MAX_HP,
    val maxHp: Int = GameConstants.MAX_HP,
    val gems: Int = 0,
    val totalGems: Int = 0,
    val cratesBurned: Int = 0,
    val braziersLit: Int = 0,
    val slimesDefeated: Int = 0,
    val isDead: Boolean = false,
    val levelCleared: Boolean = false,
    val distancePercent: Int = 0,
    val elapsedSeconds: Int = 0,
    val victoryStars: Int = 0,
    val hasCheckpoint: Boolean = false,
    val checkpointActivatedRecently: Boolean = false,
    val goalLocked: Boolean = false,
    val dragonZ: Float = 0f,
    val cameraYawRad: Float = 0f,
    val sectionIndex: Int = 0,
    val sectionTitle: String = "",
    val objectiveHint: String = "",
    val silverGateOpen: Boolean = false,
    val goldenGateOpen: Boolean = false,
    val secretsFound: Int = 0,
    val totalSecrets: Int = 0,
    val recentSecretTitle: String = "",
    val xpEarned: Int = 0,
    val eliteActive: Boolean = false,
    val eliteTitle: String = "",
    val eliteRemainingCount: Int = 0,
    val eliteTotalCount: Int = 0,
    val eliteHp: Int = 0,
    val eliteMaxHp: Int = 0,
    val bossActive: Boolean = false,
    val bossName: String = "",
    val bossTitle: String = "",
    val bossHp: Int = 0,
    val bossMaxHp: Int = 0,
    val bossPhase: Int = 1,
    val isUnderwater: Boolean = false,
    val oxygenRatio: Float = 1f,
    val isGliding: Boolean = false,
    val isFreefalling: Boolean = false,
    val windForceX: Float = 0f,
    val windWarning: Float = 0f,
    val tailSwipeTimer: Float = 0f,
    val tailSwipeDuration: Float = GameConstants.TAIL_SWIPE_DURATION,
    val abilitySlots: List<HudAbilitySlotSnapshot> = emptyList()
) {
    val enemiesDefeated: Int get() = slimesDefeated
}

fun calculateVictoryStars(
    gems: Int,
    totalGems: Int,
    hp: Int,
    maxHp: Int,
    elapsedSeconds: Int,
    parTimeSeconds: Int
): Int {
    val coinRatio = if (totalGems <= 0) 1f else gems.toFloat() / totalGems.toFloat()
    var bonusPoints = 0
    if (coinRatio >= 0.70f) {
        bonusPoints += 2
    } else if (coinRatio >= 0.35f) {
        bonusPoints += 1
    }
    if (hp >= maxHp) {
        bonusPoints += 1
    }
    if (elapsedSeconds <= parTimeSeconds) {
        bonusPoints += 1
    }
    return when {
        bonusPoints >= 3 -> 3
        bonusPoints >= 1 -> 2
        else -> 1
    }
}
