package com.dragonking.android.entities.enemies.basicenemy

/**
 * Reusable configuration profile for Basic Enemy stats, movement speeds, combat ranges,
 * defensive guard behavior, combo aggression, and timers.
 */
data class EnemyConfig(
    val archetype: BasicEnemyArchetype = BasicEnemyArchetype.GUARD,
    val maxHp: Int = BasicEnemy.MAX_HP,
    val patrolSpeed: Float = 32f,
    val chaseSpeed: Float = 90f,
    val searchSpeed: Float = 52f,
    val lungeSpeed: Float = 122f,
    val accelGround: Float = 540f,
    val decelGround: Float = 620f,
    val meleeAttackRangeX: Float = 27f,
    val meleeAttackRangeY: Float = 24f,
    val antiAirRangeY: Float = 32f,
    val meleeReachX: Float = 28f,
    val attackCooldown: Float = 0.42f,
    val alertLookDuration: Float = 0.05f,
    val drawSpeedScale: Float = 2.0f,
    val slashSpeedScale: Float = 1.38f,
    val recoverSpeedScale: Float = 1.65f,
    val maxComboHits: Int = 2,
    val hitInvulnDuration: Float = 0.24f,
    val hitFlashDuration: Float = 0.16f,
    val searchLookDuration: Float = 2.0f,
    val patrolEdgePause: Float = 0.45f,
    val turnDeadbandPx: Float = 4f,
    val knockbackSpeed: Float = 38f,
    val canDefend: Boolean = true,
    val defendDuration: Float = 0.72f,
    val defendCooldown: Float = 1.6f,
    val maxGuardHits: Int = 2,
    val stunDuration: Float = 1.0f
) {
    companion object {
        fun forArchetype(archetype: BasicEnemyArchetype): EnemyConfig = when (archetype) {
            BasicEnemyArchetype.GUARD -> EnemyConfig(
                archetype = BasicEnemyArchetype.GUARD,
                maxHp = 3,
                patrolSpeed = 32f,
                chaseSpeed = 90f,
                searchSpeed = 52f,
                lungeSpeed = 122f,
                meleeAttackRangeX = 27f,
                meleeAttackRangeY = 24f,
                antiAirRangeY = 32f,
                meleeReachX = 28f,
                attackCooldown = 0.42f,
                maxComboHits = 2,
                canDefend = true,
                maxGuardHits = 2
            )
            BasicEnemyArchetype.SKIRMISHER -> EnemyConfig(
                archetype = BasicEnemyArchetype.SKIRMISHER,
                maxHp = 3,
                patrolSpeed = 40f,
                chaseSpeed = 108f,
                searchSpeed = 62f,
                lungeSpeed = 142f,
                accelGround = 640f,
                decelGround = 680f,
                meleeAttackRangeX = 28f,
                meleeAttackRangeY = 26f,
                antiAirRangeY = 34f,
                meleeReachX = 28f,
                attackCooldown = 0.30f,
                alertLookDuration = 0.04f,
                drawSpeedScale = 2.4f,
                slashSpeedScale = 1.52f,
                recoverSpeedScale = 1.85f,
                maxComboHits = 3,
                turnDeadbandPx = 3f,
                knockbackSpeed = 42f,
                canDefend = false,
                maxGuardHits = 1
            )
            BasicEnemyArchetype.BRUTE -> EnemyConfig(
                archetype = BasicEnemyArchetype.BRUTE,
                maxHp = 4,
                patrolSpeed = 26f,
                chaseSpeed = 78f,
                searchSpeed = 46f,
                lungeSpeed = 112f,
                accelGround = 480f,
                decelGround = 580f,
                meleeAttackRangeX = 29f,
                meleeAttackRangeY = 25f,
                antiAirRangeY = 30f,
                meleeReachX = 30f,
                attackCooldown = 0.48f,
                drawSpeedScale = 1.8f,
                slashSpeedScale = 1.25f,
                recoverSpeedScale = 1.45f,
                maxComboHits = 2,
                hitInvulnDuration = 0.22f,
                knockbackSpeed = 24f,
                canDefend = true,
                defendDuration = 0.90f,
                defendCooldown = 1.25f,
                maxGuardHits = 3,
                stunDuration = 1.2f
            )
            BasicEnemyArchetype.SENTINEL -> EnemyConfig(
                archetype = BasicEnemyArchetype.SENTINEL,
                maxHp = 3,
                patrolSpeed = 30f,
                chaseSpeed = 94f,
                searchSpeed = 54f,
                lungeSpeed = 128f,
                meleeAttackRangeX = 28f,
                meleeAttackRangeY = 28f,
                antiAirRangeY = 36f,
                meleeReachX = 29f,
                attackCooldown = 0.36f,
                alertLookDuration = 0.04f,
                drawSpeedScale = 2.2f,
                slashSpeedScale = 1.44f,
                recoverSpeedScale = 1.75f,
                maxComboHits = 2,
                canDefend = true,
                defendDuration = 0.65f,
                defendCooldown = 1.4f,
                maxGuardHits = 2,
                stunDuration = 0.95f
            )
        }
    }
}

/**
 * Data-driven enemy spawn placement entry for level blueprints.
 */
data class EnemySpawnConfig(
    val id: Int,
    val col: Int,
    val row: Int,
    val patrolMinCol: Int,
    val patrolMaxCol: Int,
    val facingRight: Boolean = false,
    val config: EnemyConfig = EnemyConfig(),
    val isElite: Boolean = false
)
