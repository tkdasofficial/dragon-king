package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.entities.bosses.vorak.animations.VorakAnimationDriver
import com.dragonking.android.entities.bosses.vorak.animations.VorakVfxEvent

enum class VorakBossState {
    DORMANT,
    AWAKENING,
    PURSUIT,
    ATTACKING,
    DEFENDING,
    HIT,
    STAGGER,
    PHASE_TRANSITION,
    DYING,
    DEFEATED
}

data class VorakShockwaveRing(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var radius: Float = 4f,
    var maxRadius: Float = 72f,
    var life: Float = 0f,
    var maxLife: Float = 0.65f,
    var phase: Int = 1
) {
    val progress: Float
        get() = if (maxLife <= 0f) 1f else (life / maxLife).coerceIn(0f, 1f)
}

/**
 * Runtime state container for the VORAK boss encounter in Level 4.
 * All combat tuning, HP (45 = 15x baseline), phase thresholds, and rewards come from [config].
 */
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
    val width: Float = config.hitboxWidth
    val height: Float = config.hitboxHeight
    val maxHp: Int = config.maxHp

    val driver: VorakAnimationDriver = bundle.createDriver(VorakAnimationId.IDLE)
    val vfxScratch = mutableListOf<VorakVfxEvent>()
    val shockwaves = Array(6) { VorakShockwaveRing() }

    var x: Float = spawnX
    var y: Float = spawnY
    var prevX: Float = spawnX
    var prevY: Float = spawnY
    var vx: Float = 0f
    var vy: Float = 0f
    var facingRight: Boolean = false
    var onGround: Boolean = false

    var hp: Int = config.maxHp
    var currentPhase: Int = 1
    var state: VorakBossState = VorakBossState.DORMANT
    var activeAttack: VorakAnimationId = VorakAnimationId.BASIC_ATTACK

    var hasAwakened: Boolean = false
    var isTransitionImmune: Boolean = false
    var isDefending: Boolean = false
    var isPermanentlyDefeated: Boolean = false

    var hitFlashTimer: Float = 0f
    var hitInvulnTimer: Float = 0f
    var attackCooldownTimer: Float = 0f
    var defendCooldownTimer: Float = 0f
    var stateTimer: Float = 0f
    var attackElapsed: Float = 0f
    var attackImpactFired: Boolean = false
    var chargeTickTimer: Float = 0f
    var guardHitsBlocked: Int = 0
    var attackStepCounter: Int = 0

    val activePhaseConfig: VorakPhaseConfig
        get() = config.phaseForHp(hp)

    val phaseTitle: String
        get() = activePhaseConfig.title

    val isActiveEncounter: Boolean
        get() = hasAwakened && !isPermanentlyDefeated && state != VorakBossState.DEFEATED

    val isCombatDangerous: Boolean
        get() = hasAwakened &&
            state != VorakBossState.DORMANT &&
            state != VorakBossState.DYING &&
            state != VorakBossState.DEFEATED &&
            !isPermanentlyDefeated

    fun resetAll() {
        isPermanentlyDefeated = false
        resetEncounterPreservingPermanentDefeat()
    }

    fun resetEncounterPreservingPermanentDefeat() {
        for (i in shockwaves.indices) shockwaves[i].active = false
        vfxScratch.clear()

        if (isPermanentlyDefeated) {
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
        facingRight = false
        onGround = false

        hp = config.maxHp
        currentPhase = 1
        state = VorakBossState.DORMANT
        activeAttack = VorakAnimationId.BASIC_ATTACK
        hasAwakened = false
        isTransitionImmune = false
        isDefending = false

        hitFlashTimer = 0f
        hitInvulnTimer = 0f
        attackCooldownTimer = 0f
        defendCooldownTimer = 0f
        stateTimer = 0f
        attackElapsed = 0f
        attackImpactFired = false
        chargeTickTimer = 0f
        guardHitsBlocked = 0
        attackStepCounter = 0

        driver.rig.weaponDetached = false
        driver.rig.attachWeaponToHand()
        driver.runtime.phase = 1
        driver.setAnimation(VorakAnimationId.IDLE, resetElapsed = true)
    }

    fun snapshotRenderPositions() {
        prevX = x
        prevY = y
    }

    fun spawnShockwave(cx: Float, cy: Float, maxRadius: Float, duration: Float) {
        val slot = shockwaves.firstOrNull { !it.active } ?: shockwaves[0]
        slot.active = true
        slot.x = cx
        slot.y = cy
        slot.radius = 6f
        slot.maxRadius = maxRadius
        slot.life = 0f
        slot.maxLife = duration.coerceAtLeast(0.2f)
        slot.phase = currentPhase
    }

    fun stepShockwaves(dt: Float) {
        for (i in shockwaves.indices) {
            val ring = shockwaves[i]
            if (!ring.active) continue
            ring.life += dt
            if (ring.life >= ring.maxLife) {
                ring.active = false
            } else {
                ring.radius = 6f + (ring.maxRadius - 6f) * ring.progress
            }
        }
    }
}
