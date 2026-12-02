package com.dragonking.android.entities.enemies.eliteenemy

/**
 * Independent configuration profile for [EliteEnemy].
 * Baseline statistics strictly enforce 3× Basic Enemy Health (9 HP) and 2× Basic Enemy Attack Damage (2 DMG),
 * with balanced movement and combat timings adapted from Basic Enemy.
 */
data class EliteEnemyConfig(
    val maxHp: Int = BASELINE_BASIC_HP * HP_MULTIPLIER,
    val attackDamage: Int = BASELINE_BASIC_DAMAGE * DAMAGE_MULTIPLIER,
    val patrolSpeed: Float = 34f,
    val chaseSpeed: Float = 94f,
    val searchSpeed: Float = 54f,
    val lungeSpeed: Float = 126f,
    val accelGround: Float = 560f,
    val decelGround: Float = 640f,
    val meleeAttackRangeX: Float = 29f,
    val meleeAttackRangeY: Float = 25f,
    val antiAirRangeY: Float = 33f,
    val meleeReachX: Float = 30f,
    val attackCooldown: Float = 0.46f,
    val alertLookDuration: Float = 0.05f,
    val drawSpeedScale: Float = 2.0f,
    val slashSpeedScale: Float = 1.36f,
    val recoverSpeedScale: Float = 1.60f,
    val maxComboHits: Int = 2,
    val hitInvulnDuration: Float = 0.24f,
    val hitFlashDuration: Float = 0.16f,
    val searchLookDuration: Float = 2.1f,
    val patrolEdgePause: Float = 0.42f,
    val turnDeadbandPx: Float = 4f,
    val knockbackSpeed: Float = 28f,
    val canDefend: Boolean = true,
    val defendDuration: Float = 0.72f,
    val defendCooldown: Float = 1.70f,
    val maxGuardHits: Int = 2,
    val stunDuration: Float = 1.05f
) {
    companion object {
        const val BASELINE_BASIC_HP = 3
        const val BASELINE_BASIC_DAMAGE = 1
        const val HP_MULTIPLIER = 3
        const val DAMAGE_MULTIPLIER = 2

        fun defaultElite(): EliteEnemyConfig = EliteEnemyConfig()
    }
}

/**
 * Data-driven Elite Enemy spawn placement entry for level blueprints.
 */
data class EliteEnemySpawnConfig(
    val id: Int,
    val col: Int,
    val row: Int,
    val patrolMinCol: Int,
    val patrolMaxCol: Int,
    val facingRight: Boolean = false,
    val config: EliteEnemyConfig = EliteEnemyConfig.defaultElite()
)
