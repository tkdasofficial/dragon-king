package com.dragonking.android.entities.enemies.basicenemy

/**
 * Runtime entity state for the Basic Enemy warrior replacing the old slime enemy.
 * Holds world transform, health/combat timers, AI state, visibility memory, and animation player.
 */
class BasicEnemy(
    val id: Int,
    var x: Float,
    var y: Float,
    val startX: Float,
    val patrolMinX: Float,
    val patrolMaxX: Float,
    var facingRight: Boolean = false,
    var hp: Int = MAX_HP,
    val maxHp: Int = MAX_HP,
    val config: EnemyConfig = EnemyConfig(),
    val isElite: Boolean = false
) {
    companion object {
        const val WIDTH = 12f
        const val HEIGHT = 22f
        const val MAX_HP = 3
    }

    val width: Float = WIDTH
    val height: Float = HEIGHT
    val isPermanentlyDead: Boolean
        get() = lifecycleState != EnemyLifecycleState.ALIVE || !alive || hp <= 0 || aiState == BasicEnemyAiState.DEAD

    var lifecycleState: EnemyLifecycleState = EnemyLifecycleState.ALIVE
    var corpseLingerTimer: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var alive: Boolean = true
    var renderPrevX: Float = x
    var renderPrevY: Float = y

    var aiState: BasicEnemyAiState = BasicEnemyAiState.PATROL
    val animPlayer = BasicEnemyAnimationPlayer().apply {
        play("walk")
    }

    var hasDrawnSword: Boolean = false
    var hasHitPlayerThisSwing: Boolean = false
    var attackCooldownTimer: Float = 0f
    var stateTimer: Float = 0f
    var hitInvulnTimer: Float = 0f
    var hitFlashTimer: Float = 0f

    var lastSeenPlayerX: Float = startX
    var lastSeenPlayerY: Float = y
    var hasLastSeen: Boolean = false

    var patrolDir: Float = if (facingRight) 1f else -1f
    var patrolPauseTimer: Float = 0f
    var slashComboIndex: Int = 0
    var comboChainRemaining: Int = 0
    var activeSlashId: String = "slash1"

    var defendCooldownTimer: Float = 0f
    var guardHitsBlocked: Int = 0
    var stunnedVulnerableBonus: Boolean = false

    var trackedHeadRx: Float = 0f
    var trackedHeadRy: Float = 0f

    var currentSpan: WalkableSpan? = null
    var cachedSpanFloorRow: Int = -1
    var cachedSpanCenterCol: Int = -1
    var cachedSpanGridRevision: Int = -1

    var losCheckCooldownTimer: Float = 0f
    var cachedSeesPlayer: Boolean = false
}
