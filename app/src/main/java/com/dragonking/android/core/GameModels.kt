package com.dragonking.android.core

enum class TileType(val solid: Boolean, val burnable: Boolean = false, val lethal: Boolean = false) {
    EMPTY(solid = false),
    GRASS_TOP(solid = true),
    DIRT(solid = true),
    STONE(solid = true),
    MOSS_STONE(solid = true),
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
    OBSIDIAN_CRAGS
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
    WOOD_ASH
}

data class FireParticle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 0.35f,
    var size: Int = 2,
    var kind: ParticleKind = ParticleKind.FLAME,
    var deadlyToEnemies: Boolean = true
)

data class InputState(
    val moveLeft: Boolean = false,
    val moveRight: Boolean = false,
    val jumpHeld: Boolean = false,
    val jumpJustPressed: Boolean = false,
    val jumpJustReleased: Boolean = false,
    val fireHeld: Boolean = false,
    val fireJustPressed: Boolean = false
)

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
    val checkpointActivatedRecently: Boolean = false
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
