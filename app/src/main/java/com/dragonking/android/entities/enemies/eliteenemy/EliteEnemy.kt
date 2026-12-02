package com.dragonking.android.entities.enemies.eliteenemy

/**
 * Dedicated, independent runtime entity state for the Elite Enemy warrior.
 * Features red-black 3D blocky armor, 3× Basic Enemy HP, 2× Basic Enemy damage,
 * and platform-aware group-capable combat AI.
 */
class EliteEnemy(
    val id: Int,
    var x: Float,
    var y: Float,
    val startX: Float,
    val patrolMinX: Float,
    val patrolMaxX: Float,
    var facingRight: Boolean = false,
    var hp: Int = MAX_HP,
    val maxHp: Int = MAX_HP,
    val config: EliteEnemyConfig = EliteEnemyConfig.defaultElite()
) {
    companion object {
        const val WIDTH = 13f
        const val HEIGHT = 24f
        const val MAX_HP = EliteEnemyConfig.BASELINE_BASIC_HP * EliteEnemyConfig.HP_MULTIPLIER // 9
        const val ATTACK_DAMAGE = EliteEnemyConfig.BASELINE_BASIC_DAMAGE * EliteEnemyConfig.DAMAGE_MULTIPLIER // 2
    }

    val width: Float = WIDTH
    val height: Float = HEIGHT
    val isPermanentlyDead: Boolean
        get() = lifecycleState != EliteEnemyLifecycleState.ALIVE || !alive || hp <= 0 || aiState == EliteEnemyAiState.DEAD

    var lifecycleState: EliteEnemyLifecycleState = EliteEnemyLifecycleState.ALIVE
    var corpseLingerTimer: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var alive: Boolean = true
    var renderPrevX: Float = x
    var renderPrevY: Float = y

    var aiState: EliteEnemyAiState = EliteEnemyAiState.PATROL
    val animPlayer = EliteEnemyAnimationPlayer().apply {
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

    var currentSpan: EliteWalkableSpan? = null
    var cachedSpanFloorRow: Int = -1
    var cachedSpanCenterCol: Int = -1
    var cachedSpanGridRevision: Int = -1

    var losCheckCooldownTimer: Float = 0f
    var cachedSeesPlayer: Boolean = false

    // Group-combat slot index / separation offset updated by EliteEnemyController
    var groupSlotOffsetX: Float = 0f
}
