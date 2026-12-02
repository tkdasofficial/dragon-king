package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.entities.bosses.vorak.animations.VorakAnimationDriver
import kotlin.math.max

class VorakBossEntity(
    val config: VorakConfig,
    val bundle: VorakAssetBundle,
    val spawnX: Float,
    val spawnY: Float,
    val triggerX: Float,
    val arenaMinX: Float,
    val arenaMaxX: Float,
    val pursuitMinX: Float,
    val maxWorldX: Float
) {
    var x: Float = spawnX
    var y: Float = spawnY
    var prevX: Float = spawnX
    var prevY: Float = spawnY
    var vx: Float = 0f
    var vy: Float = 0f
    val width: Float = config.hitboxWidth
    val height: Float = config.hitboxHeight

    var hp: Int = config.maxHp
    val maxHp: Int = config.maxHp
    var currentPhase: Int = 1
    var phaseTitle: String = config.phaseTitles.firstOrNull() ?: "The Abyssal King"
    var state: VorakBossState = VorakBossState.DORMANT
    var hasAwakened: Boolean = false
    var isPermanentlyDefeated: Boolean = false
    var isTransitionImmune: Boolean = false
    var isDefending: Boolean = false
    var hitFlashTimer: Float = 0f
    var hitInvulnTimer: Float = 0f
    var facingRight: Boolean = false

    val driver: VorakAnimationDriver = bundle.createDriver(VorakAnimationId.IDLE)
    val shockwaves: Array<VorakShockwave> = Array(6) { VorakShockwave() }

    internal var activeAttack: VorakAnimationId? = null
    internal var attackElapsed: Float = 0f
    internal var attackHitApplied: Boolean = false
    internal var attackCooldown: Float = 0f
    internal var stateTimer: Float = 0f
    internal var attackCycleIndex: Int = 0
    internal var animState: VorakState = VorakState(VorakAnimationId.IDLE)

    fun resetAll() {
        x = spawnX
        y = spawnY
        prevX = spawnX
        prevY = spawnY
        vx = 0f
        vy = 0f
        hp = config.maxHp
        currentPhase = 1
        phaseTitle = config.phaseTitles.firstOrNull() ?: "The Abyssal King"
        state = VorakBossState.DORMANT
        hasAwakened = false
        isPermanentlyDefeated = false
        isTransitionImmune = false
        isDefending = false
        hitFlashTimer = 0f
        hitInvulnTimer = 0f
        facingRight = false
        activeAttack = null
        attackElapsed = 0f
        attackHitApplied = false
        attackCooldown = 0f
        stateTimer = 0f
        attackCycleIndex = 0
        animState = VorakState(VorakAnimationId.IDLE)
        driver.forceReset(VorakAnimationId.IDLE)
        for (ring in shockwaves) ring.active = false
    }

    fun resetEncounterPreservingPermanentDefeat() {
        if (isPermanentlyDefeated || state == VorakBossState.DYING || hp <= 0) {
            isPermanentlyDefeated = true
            state = VorakBossState.DEFEATED
            hp = 0
            vx = 0f
            vy = 0f
            isTransitionImmune = false
            isDefending = false
            return
        }
        x = spawnX
        y = spawnY
        prevX = spawnX
        prevY = spawnY
        vx = 0f
        vy = 0f
        isTransitionImmune = false
        isDefending = false
        hitFlashTimer = 0f
        hitInvulnTimer = 0f
        activeAttack = null
        attackElapsed = 0f
        attackHitApplied = false
        attackCooldown = 0.35f
        stateTimer = 0f
        if (hasAwakened) {
            state = VorakBossState.COMBAT
            animState = VorakState(VorakAnimationId.IDLE)
            driver.setAnimation(VorakAnimationId.IDLE)
        } else {
            state = VorakBossState.DORMANT
            animState = VorakState(VorakAnimationId.IDLE)
            driver.forceReset(VorakAnimationId.IDLE)
        }
        for (ring in shockwaves) ring.active = false
    }

    fun snapshotRenderPositions() {
        prevX = x
        prevY = y
    }

    fun spawnShockwave(cx: Float, footY: Float, maxRadius: Float, phase: Int) {
        val slot = shockwaves.firstOrNull { !it.active } ?: shockwaves[0]
        slot.active = true
        slot.x = cx
        slot.y = footY
        slot.radius = 6f
        slot.maxRadius = max(24f, maxRadius)
        slot.progress = 0f
        slot.phase = phase
    }
}
