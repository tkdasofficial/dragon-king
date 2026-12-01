package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.core.DestructibleObject
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.bosses.vorak.animations.VorakVfxEvent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class VorakImpactEvent(
    val x: Float,
    val y: Float,
    val radius: Float,
    val destructionForce: Float,
    val phaseMultiplier: Float,
    val shakeStrength: Float,
    val allowGroundCracks: Boolean
)

/**
 * Deterministic fixed-step boss AI, combat phases (1..3), damage & phase-transition immunity,
 * pursuit (including outside original arena bounds if player retreats), destructible smashing,
 * and death completion lock release for VORAK.
 */
object VorakBossAi {

    fun step(
        boss: VorakBossEntity,
        dt: Float,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        dragonX: Float,
        dragonY: Float,
        dragonW: Float,
        dragonH: Float,
        dragonDead: Boolean,
        destructibles: List<DestructibleObject>,
        onAwakened: () -> Unit,
        onAttackHitPlayer: (Int) -> Unit,
        onImpactWave: (VorakImpactEvent) -> Unit,
        onDefeatCompleted: () -> Unit
    ) {
        boss.stepShockwaves(dt)

        if (boss.state == VorakBossState.DEFEATED || boss.isPermanentlyDefeated) {
            return
        }

        if (boss.hitFlashTimer > 0f) boss.hitFlashTimer = max(0f, boss.hitFlashTimer - dt)
        if (boss.hitInvulnTimer > 0f) boss.hitInvulnTimer = max(0f, boss.hitInvulnTimer - dt)
        if (boss.attackCooldownTimer > 0f) boss.attackCooldownTimer = max(0f, boss.attackCooldownTimer - dt)
        if (boss.defendCooldownTimer > 0f) boss.defendCooldownTimer = max(0f, boss.defendCooldownTimer - dt)

        val playerCenterX = dragonX + dragonW * 0.5f
        val playerCenterY = dragonY + dragonH * 0.5f
        val bossCenterX = boss.x + boss.width * 0.5f
        val bossFeetY = boss.y + boss.height

        if (boss.state == VorakBossState.DORMANT) {
            val triggerCrossed = playerCenterX >= boss.triggerX && abs(playerCenterY - bossFeetY) < 120f
            if (triggerCrossed && !dragonDead) {
                awakenBoss(boss, onAwakened)
            } else {
                applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
                stepDriver(boss, dt, onImpactWave)
                return
            }
        }

        when (boss.state) {
            VorakBossState.AWAKENING -> {
                boss.vx = 0f
                boss.stateTimer -= dt
                applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
                stepDriver(boss, dt, onImpactWave)
                if (boss.stateTimer <= 0f) {
                    boss.state = VorakBossState.PURSUIT
                    boss.driver.setAnimation(VorakAnimationId.WALK, resetElapsed = true)
                    onImpactWave(
                        VorakImpactEvent(
                            x = bossCenterX,
                            y = bossFeetY,
                            radius = 78f,
                            destructionForce = 1.6f,
                            phaseMultiplier = boss.activePhaseConfig.destructionMultiplier,
                            shakeStrength = 0.22f,
                            allowGroundCracks = false
                        )
                    )
                }
                return
            }

            VorakBossState.PHASE_TRANSITION -> {
                boss.vx = 0f
                boss.isTransitionImmune = boss.config.transitionImmune
                boss.stateTimer -= dt
                if (!boss.attackImpactFired && boss.stateTimer <= boss.config.transitionDurationSec * 0.55f) {
                    boss.attackImpactFired = true
                    boss.spawnShockwave(bossCenterX, bossFeetY - 2f, 118f, 0.9f)
                    onImpactWave(
                        VorakImpactEvent(
                            x = bossCenterX,
                            y = bossFeetY,
                            radius = 128f,
                            destructionForce = 3.8f,
                            phaseMultiplier = boss.activePhaseConfig.destructionMultiplier,
                            shakeStrength = 0.34f,
                            allowGroundCracks = true
                        )
                    )
                }
                applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
                stepDriver(boss, dt, onImpactWave)
                if (boss.stateTimer <= 0f) {
                    boss.isTransitionImmune = false
                    boss.state = VorakBossState.PURSUIT
                    boss.attackCooldownTimer = 0.12f
                    boss.driver.setAnimation(VorakAnimationId.WALK, resetElapsed = true)
                }
                return
            }

            VorakBossState.DYING -> {
                boss.vx = 0f
                boss.isTransitionImmune = true
                boss.isDefending = false
                boss.stateTimer -= dt
                applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
                stepDriver(boss, dt, onImpactWave)
                if (boss.stateTimer <= 0f) {
                    boss.state = VorakBossState.DEFEATED
                    boss.isPermanentlyDefeated = true
                    boss.isTransitionImmune = false
                    onDefeatCompleted()
                }
                return
            }

            VorakBossState.HIT, VorakBossState.STAGGER -> {
                boss.vx *= 0.85f
                boss.isDefending = false
                boss.stateTimer -= dt
                applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
                stepDriver(boss, dt, onImpactWave)
                if (boss.stateTimer <= 0f) {
                    boss.state = VorakBossState.PURSUIT
                    boss.driver.setAnimation(VorakAnimationId.WALK, resetElapsed = true)
                }
                return
            }

            VorakBossState.DEFENDING -> {
                boss.vx = 0f
                boss.isDefending = true
                boss.facingRight = playerCenterX >= bossCenterX
                boss.stateTimer -= dt
                applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
                stepDriver(boss, dt, onImpactWave)
                if (boss.stateTimer <= 0f) {
                    boss.isDefending = false
                    boss.defendCooldownTimer = boss.config.defend.cooldownSec
                    boss.state = VorakBossState.PURSUIT
                    boss.driver.setAnimation(VorakAnimationId.WALK, resetElapsed = true)
                }
                return
            }

            VorakBossState.ATTACKING -> {
                stepAttackingState(
                    boss = boss,
                    dt = dt,
                    grid = grid,
                    levelRows = levelRows,
                    levelCols = levelCols,
                    dragonX = dragonX,
                    dragonY = dragonY,
                    dragonW = dragonW,
                    dragonH = dragonH,
                    dragonDead = dragonDead,
                    destructibles = destructibles,
                    onAttackHitPlayer = onAttackHitPlayer,
                    onImpactWave = onImpactWave
                )
                return
            }

            VorakBossState.PURSUIT -> {
                stepPursuitState(
                    boss = boss,
                    dt = dt,
                    grid = grid,
                    levelRows = levelRows,
                    levelCols = levelCols,
                    dragonX = dragonX,
                    dragonY = dragonY,
                    dragonW = dragonW,
                    dragonH = dragonH,
                    dragonDead = dragonDead,
                    destructibles = destructibles,
                    onImpactWave = onImpactWave
                )
            }

            VorakBossState.DORMANT, VorakBossState.DEFEATED -> Unit
        }
    }

    private fun awakenBoss(boss: VorakBossEntity, onAwakened: () -> Unit) {
        if (boss.hasAwakened) return
        boss.hasAwakened = true
        boss.state = VorakBossState.AWAKENING
        boss.stateTimer = VorakAnimationId.AWAKENING.durationSec
        boss.driver.setAnimation(VorakAnimationId.AWAKENING, resetElapsed = true)
        onAwakened()
    }

    private fun stepPursuitState(
        boss: VorakBossEntity,
        dt: Float,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        dragonX: Float,
        dragonY: Float,
        dragonW: Float,
        dragonH: Float,
        dragonDead: Boolean,
        destructibles: List<DestructibleObject>,
        onImpactWave: (VorakImpactEvent) -> Unit
    ) {
        if (dragonDead) {
            boss.vx = 0f
            if (boss.driver.runtime.current != VorakAnimationId.IDLE) {
                boss.driver.setAnimation(VorakAnimationId.IDLE, resetElapsed = true)
            }
            applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
            stepDriver(boss, dt, onImpactWave)
            return
        }

        val phaseCfg = boss.activePhaseConfig
        val playerCenterX = dragonX + dragonW * 0.5f
        val playerCenterY = dragonY + dragonH * 0.5f
        val bossCenterX = boss.x + boss.width * 0.5f
        val bossCenterY = boss.y + boss.height * 0.5f
        val dx = playerCenterX - bossCenterX
        val absDx = abs(dx)
        val absDy = abs(playerCenterY - (boss.y + boss.height - 16f))

        boss.facingRight = dx >= 0f

        // Check blocking destructible objects right in front of VORAK and smash them proactively
        val smashTarget = findBlockingDestructible(boss, destructibles)
        if (smashTarget != null && boss.attackCooldownTimer <= 0.1f) {
            startAttack(boss, VorakAnimationId.BASIC_ATTACK)
            applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
            stepDriver(boss, dt, onImpactWave)
            return
        }

        // High aggression (9.5 / 10): relentless chase and attack selection
        val aggressionFactor = (boss.config.aggression / 10f).coerceIn(0.5f, 1.2f)
        val speed = boss.config.walkSpeed * phaseCfg.speedMultiplier * (0.85f + 0.2f * aggressionFactor)
        val minAllowedX = if (boss.config.pursueOutsideArena) boss.pursuitMinX else boss.arenaMinX

        if (absDx > 18f) {
            val moveDir = if (dx > 0f) 1f else -1f
            if ((moveDir < 0f && boss.x > minAllowedX) || (moveDir > 0f && boss.x + boss.width < boss.maxWorldX)) {
                boss.vx = moveDir * speed
                if (boss.driver.runtime.current != VorakAnimationId.WALK) {
                    boss.driver.setAnimation(VorakAnimationId.WALK, resetElapsed = true)
                }
            } else {
                boss.vx = 0f
            }
        } else {
            boss.vx = 0f
        }

        // Jump over low terrain steps or if player is elevated
        if (boss.onGround && (isWallAhead(boss, grid, levelRows, levelCols) || (playerCenterY < boss.y - 10f && absDx < 110f))) {
            boss.vy = boss.config.jumpVelocity
            boss.onGround = false
        }

        if (boss.attackCooldownTimer <= 0f) {
            val chosen = chooseAttack(boss, absDx, absDy)
            if (chosen != null) {
                if (chosen == VorakAnimationId.DEFEND) {
                    boss.state = VorakBossState.DEFENDING
                    boss.stateTimer = boss.config.defend.durationSec
                    boss.isDefending = true
                    boss.guardHitsBlocked = 0
                    boss.driver.setAnimation(VorakAnimationId.DEFEND, resetElapsed = true)
                } else {
                    startAttack(boss, chosen)
                }
            }
        }

        applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
        stepDriver(boss, dt, onImpactWave)
    }

    private fun chooseAttack(boss: VorakBossEntity, absDx: Float, absDy: Float): VorakAnimationId? {
        val phase = boss.currentPhase
        boss.attackStepCounter = (boss.attackStepCounter + 1) % 7
        return when {
            absDx > 82f && absDy < 64f -> {
                if (boss.attackStepCounter % 3 == 0 && phase >= 2) {
                    VorakAnimationId.GROUND_SLAM
                } else {
                    VorakAnimationId.CHARGE
                }
            }
            absDx <= 42f && absDy < 54f -> {
                when (boss.attackStepCounter % 4) {
                    0 -> VorakAnimationId.STOMP
                    1 -> VorakAnimationId.BASIC_ATTACK
                    2 -> if (boss.defendCooldownTimer <= 0f && phase <= 2) VorakAnimationId.DEFEND else VorakAnimationId.HORIZONTAL_SWEEP
                    else -> VorakAnimationId.GROUND_SLAM
                }
            }
            absDx <= 82f && absDy < 72f -> {
                when (boss.attackStepCounter % 4) {
                    0 -> VorakAnimationId.HORIZONTAL_SWEEP
                    1 -> VorakAnimationId.GROUND_SLAM
                    2 -> VorakAnimationId.BASIC_ATTACK
                    else -> if (phase >= 2) VorakAnimationId.CHARGE else VorakAnimationId.HORIZONTAL_SWEEP
                }
            }
            else -> null
        }
    }

    private fun startAttack(boss: VorakBossEntity, anim: VorakAnimationId) {
        val cfg = boss.config.attackConfigFor(anim)
        boss.state = VorakBossState.ATTACKING
        boss.activeAttack = anim
        boss.stateTimer = cfg.durationSec
        boss.attackElapsed = 0f
        boss.attackImpactFired = false
        boss.chargeTickTimer = 0f
        boss.isDefending = false
        boss.driver.setAnimation(anim, resetElapsed = true)
    }

    private fun stepAttackingState(
        boss: VorakBossEntity,
        dt: Float,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        dragonX: Float,
        dragonY: Float,
        dragonW: Float,
        dragonH: Float,
        dragonDead: Boolean,
        destructibles: List<DestructibleObject>,
        onAttackHitPlayer: (Int) -> Unit,
        onImpactWave: (VorakImpactEvent) -> Unit
    ) {
        val cfg = boss.config.attackConfigFor(boss.activeAttack)
        val phaseCfg = boss.activePhaseConfig
        boss.attackElapsed += dt
        boss.stateTimer -= dt

        val bossCenterX = boss.x + boss.width * 0.5f
        val bossFeetY = boss.y + boss.height
        val dir = if (boss.facingRight) 1f else -1f

        if (boss.activeAttack == VorakAnimationId.CHARGE) {
            val inDash = boss.attackElapsed in cfg.windupSec..cfg.activeEndSec
            if (inDash) {
                val minAllowedX = if (boss.config.pursueOutsideArena) boss.pursuitMinX else boss.arenaMinX
                val speed = boss.config.chargeSpeed * phaseCfg.speedMultiplier
                boss.vx = dir * speed
                if ((dir < 0f && boss.x <= minAllowedX) || (dir > 0f && boss.x + boss.width >= boss.maxWorldX)) {
                    boss.vx = 0f
                }
                boss.chargeTickTimer -= dt
                if (boss.chargeTickTimer <= 0f) {
                    boss.chargeTickTimer = 0.24f
                    onImpactWave(
                        VorakImpactEvent(
                            x = bossCenterX + dir * (boss.width * 0.45f),
                            y = bossFeetY - 12f,
                            radius = cfg.shockwaveRadius,
                            destructionForce = cfg.destructionForce,
                            phaseMultiplier = phaseCfg.destructionMultiplier,
                            shakeStrength = cfg.shake * 0.7f,
                            allowGroundCracks = false
                        )
                    )
                }
                if (!dragonDead && !boss.attackImpactFired &&
                    overlapsRect(
                        boss.x - 4f, boss.y + 4f, boss.width + 8f, boss.height - 6f,
                        dragonX, dragonY, dragonW, dragonH
                    )
                ) {
                    boss.attackImpactFired = true
                    onAttackHitPlayer(cfg.damage)
                }
            } else {
                boss.vx *= 0.8f
            }
        } else {
            boss.vx *= 0.75f
            if (!boss.attackImpactFired && boss.attackElapsed >= cfg.windupSec) {
                boss.attackImpactFired = true
                val hitCenterX = bossCenterX + dir * (cfg.reachX * 0.52f)
                val hitCenterY = bossFeetY - cfg.reachY * 0.45f
                if (boss.activeAttack == VorakAnimationId.GROUND_SLAM || boss.activeAttack == VorakAnimationId.STOMP) {
                    boss.spawnShockwave(
                        cx = hitCenterX,
                        cy = bossFeetY - 2f,
                        maxRadius = cfg.shockwaveRadius * phaseCfg.shockwaveScale,
                        duration = 0.65f
                    )
                }
                onImpactWave(
                    VorakImpactEvent(
                        x = hitCenterX,
                        y = if (boss.activeAttack == VorakAnimationId.GROUND_SLAM || boss.activeAttack == VorakAnimationId.STOMP) bossFeetY else hitCenterY,
                        radius = cfg.shockwaveRadius * phaseCfg.shockwaveScale,
                        destructionForce = cfg.destructionForce,
                        phaseMultiplier = phaseCfg.destructionMultiplier,
                        shakeStrength = cfg.shake,
                        allowGroundCracks = boss.activeAttack == VorakAnimationId.GROUND_SLAM ||
                            boss.activeAttack == VorakAnimationId.STOMP ||
                            boss.activeAttack == VorakAnimationId.BASIC_ATTACK
                    )
                )

                val strikeLeft = if (boss.activeAttack == VorakAnimationId.STOMP || boss.activeAttack == VorakAnimationId.GROUND_SLAM) {
                    bossCenterX - cfg.reachX * 0.85f
                } else if (boss.facingRight) {
                    bossCenterX - 6f
                } else {
                    bossCenterX - cfg.reachX
                }
                val strikeWidth = if (boss.activeAttack == VorakAnimationId.STOMP || boss.activeAttack == VorakAnimationId.GROUND_SLAM) {
                    cfg.reachX * 1.7f
                } else {
                    cfg.reachX + 6f
                }
                val strikeTop = bossFeetY - cfg.reachY
                if (!dragonDead && overlapsRect(strikeLeft, strikeTop, strikeWidth, cfg.reachY + 8f, dragonX, dragonY, dragonW, dragonH)) {
                    onAttackHitPlayer(cfg.damage)
                }
            }
        }

        applyBossPhysics(boss, dt, grid, levelRows, levelCols, destructibles, onImpactWave)
        stepDriver(boss, dt, onImpactWave)

        if (boss.stateTimer <= 0f) {
            boss.state = VorakBossState.PURSUIT
            boss.attackCooldownTimer = cfg.cooldownSec * phaseCfg.cooldownMultiplier
            boss.driver.setAnimation(VorakAnimationId.WALK, resetElapsed = true)
        }
    }

    /**
     * Applies flame damage to VORAK. Respects transition immunity, guard shield (DEFEND),
     * phase triggers (30 HP -> Phase 2, 15 HP -> Phase 3), and clean death transition (0 HP).
     */
    fun applyFlameDamage(
        boss: VorakBossEntity,
        damage: Int = 1,
        playerCenterX: Float,
        onPhaseChanged: (Int, String) -> Unit,
        onImpactWave: (VorakImpactEvent) -> Unit
    ): Boolean {
        if (boss.state == VorakBossState.DYING ||
            boss.state == VorakBossState.DEFEATED ||
            boss.isPermanentlyDefeated ||
            boss.isTransitionImmune ||
            boss.hitInvulnTimer > 0f
        ) {
            return false
        }

        if (boss.state == VorakBossState.DORMANT) {
            boss.hasAwakened = true
            boss.state = VorakBossState.PURSUIT
        }

        if (boss.isDefending && boss.state == VorakBossState.DEFENDING) {
            boss.hitInvulnTimer = boss.config.hitInvulnSec * 0.7f
            boss.hitFlashTimer = 0.08f
            boss.guardHitsBlocked++
            if (boss.guardHitsBlocked >= 3) {
                boss.isDefending = false
                boss.state = VorakBossState.STAGGER
                boss.stateTimer = VorakAnimationId.STAGGER.durationSec
                boss.driver.setAnimation(VorakAnimationId.STAGGER, resetElapsed = true)
            }
            return true
        }

        boss.hp = max(0, boss.hp - max(1, damage))
        boss.hitInvulnTimer = boss.config.hitInvulnSec
        boss.hitFlashTimer = boss.config.hitFlashSec
        boss.facingRight = playerCenterX >= boss.x + boss.width * 0.5f

        if (boss.hp <= 0) {
            boss.hp = 0
            boss.vx = 0f
            boss.isDefending = false
            boss.isTransitionImmune = true
            boss.state = VorakBossState.DYING
            boss.stateTimer = VorakAnimationId.DEATH.durationSec
            boss.driver.setAnimation(VorakAnimationId.DEATH, resetElapsed = true)
            onImpactWave(
                VorakImpactEvent(
                    x = boss.x + boss.width * 0.5f,
                    y = boss.y + boss.height,
                    radius = 110f,
                    destructionForce = 3.2f,
                    phaseMultiplier = 1.5f,
                    shakeStrength = 0.3f,
                    allowGroundCracks = true
                )
            )
            return true
        }

        val nextPhaseCfg = boss.config.phaseForHp(boss.hp)
        if (nextPhaseCfg.phase > boss.currentPhase) {
            boss.currentPhase = nextPhaseCfg.phase
            boss.isDefending = false
            boss.isTransitionImmune = boss.config.transitionImmune
            boss.state = VorakBossState.PHASE_TRANSITION
            boss.stateTimer = boss.config.transitionDurationSec
            boss.attackImpactFired = false
            boss.driver.runtime.phase = if (boss.currentPhase >= 2) 2 else 1
            boss.driver.setAnimation(VorakAnimationId.PHASE_TRANSITION, resetElapsed = true)
            onPhaseChanged(boss.currentPhase, nextPhaseCfg.title)
            return true
        }

        if (boss.state == VorakBossState.PURSUIT) {
            boss.state = VorakBossState.HIT
            boss.stateTimer = VorakAnimationId.HIT.durationSec * 0.65f
            boss.driver.setAnimation(VorakAnimationId.HIT, resetElapsed = true)
        }
        return true
    }

    fun checkBodyContactWithPlayer(
        boss: VorakBossEntity,
        dragonX: Float,
        dragonY: Float,
        dragonW: Float,
        dragonH: Float,
        dragonDead: Boolean,
        onHitPlayer: () -> Unit
    ) {
        if (!boss.isCombatDangerous || dragonDead) return
        if (overlapsRect(
                boss.x + 3f, boss.y + 4f, boss.width - 6f, boss.height - 6f,
                dragonX + 1f, dragonY + 1f, dragonW - 2f, dragonH - 2f
            )
        ) {
            onHitPlayer()
        }
    }

    private fun stepDriver(
        boss: VorakBossEntity,
        dt: Float,
        onImpactWave: (VorakImpactEvent) -> Unit
    ) {
        boss.vfxScratch.clear()
        boss.driver.step(dt, boss.vfxScratch)
        // Enhance visual fury in Phase 3 without touching imported VorakAnimations.kt
        if (boss.currentPhase >= 3 && boss.state != VorakBossState.DYING && boss.state != VorakBossState.DEFEATED) {
            boss.driver.rig.coreIntensity = max(boss.driver.rig.coreIntensity, 4.4f)
            boss.driver.rig.eyeIntensity = max(boss.driver.rig.eyeIntensity, 4.8f)
            boss.driver.rig.veinIntensity = max(boss.driver.rig.veinIntensity, 2.8f)
            boss.driver.rig.fragSpread = max(boss.driver.rig.fragSpread, 0.42f)
        }
        val sign = if (boss.facingRight) 1f else -1f
        val baseCx = boss.x + boss.width * 0.5f
        val baseFeet = boss.y + boss.height
        for (i in boss.vfxScratch.indices) {
            val ev = boss.vfxScratch[i]
            if (ev is VorakVfxEvent.Shockwave) {
                boss.spawnShockwave(
                    cx = baseCx + sign * ev.z * 8f,
                    cy = baseFeet - 2f,
                    maxRadius = ev.maxRadius * 16f,
                    duration = ev.duration
                )
                if (boss.state == VorakBossState.AWAKENING) {
                    onImpactWave(
                        VorakImpactEvent(
                            x = baseCx,
                            y = baseFeet,
                            radius = 74f,
                            destructionForce = 1.4f,
                            phaseMultiplier = 1f,
                            shakeStrength = 0.2f,
                            allowGroundCracks = false
                        )
                    )
                }
            }
        }
    }

    private fun applyBossPhysics(
        boss: VorakBossEntity,
        dt: Float,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        destructibles: List<DestructibleObject>,
        onImpactWave: (VorakImpactEvent) -> Unit
    ) {
        val ts = GameConstants.TILE_SIZE
        val minAllowedX = if (boss.config.pursueOutsideArena) boss.pursuitMinX else boss.arenaMinX

        boss.vy = min(380f, boss.vy + GameConstants.GRAVITY_DOWN * dt)
        val impactVy = boss.vy

        // X step
        boss.x = (boss.x + boss.vx * dt).coerceIn(minAllowedX, boss.maxWorldX - boss.width)
        val leftCol = (boss.x / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((boss.x + boss.width - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (boss.y / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((boss.y + boss.height - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                if (grid[r][c].solid) {
                    if (boss.vx > 0f) {
                        boss.x = c * ts - boss.width
                        boss.vx = 0f
                    } else if (boss.vx < 0f) {
                        boss.x = (c + 1) * ts.toFloat()
                        boss.vx = 0f
                    }
                }
            }
        }

        // Break or collide against solid destructible walls/barriers
        val isCharging = boss.state == VorakBossState.ATTACKING && boss.activeAttack == VorakAnimationId.CHARGE
        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isSolid) continue
            if (overlapsRect(boss.x, boss.y + 4f, boss.width, boss.height - 6f, obj.x, obj.y, obj.width, obj.height)) {
                val force = if (isCharging) boss.config.charge.destructionForce else 3.2f
                obj.applyDamage(force * boss.activePhaseConfig.destructionMultiplier, force = force, shakeStrength = 0.22f)
                if (obj.isSolid) {
                    if (boss.vx > 0f) {
                        boss.x = obj.x - boss.width
                        boss.vx = 0f
                    } else if (boss.vx < 0f) {
                        boss.x = obj.x + obj.width
                        boss.vx = 0f
                    }
                }
            }
        }

        // Y step
        val prevFeet = boss.y + boss.height
        val wasOnGround = boss.onGround
        boss.y += boss.vy * dt
        val yLeftCol = (boss.x / ts).toInt().coerceIn(0, levelCols - 1)
        val yRightCol = ((boss.x + boss.width - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val yTopRow = (boss.y / ts).toInt().coerceIn(0, levelRows - 1)
        val yBottomRow = ((boss.y + boss.height - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        var landed = false
        var bestFloorY = Float.POSITIVE_INFINITY
        for (r in yTopRow..yBottomRow) {
            val tileTop = r * ts.toFloat()
            val tileBottom = (r + 1) * ts.toFloat()
            for (c in yLeftCol..yRightCol) {
                if (grid[r][c].solid) {
                    if (boss.vy >= 0f && prevFeet <= tileTop + 6f) {
                        if (tileTop < bestFloorY) bestFloorY = tileTop
                        landed = true
                    } else if (boss.vy < 0f && boss.y < tileBottom && prevFeet > tileBottom) {
                        boss.y = tileBottom
                        boss.vy = 0f
                    }
                }
            }
        }
        if (landed) {
            boss.y = bestFloorY - boss.height
            boss.vy = 0f
        }
        boss.onGround = landed

        if (!wasOnGround && landed && impactVy > 115f && boss.hasAwakened) {
            onImpactWave(
                VorakImpactEvent(
                    x = boss.x + boss.width * 0.5f,
                    y = boss.y + boss.height,
                    radius = 72f,
                    destructionForce = 1.9f,
                    phaseMultiplier = boss.activePhaseConfig.destructionMultiplier,
                    shakeStrength = 0.2f,
                    allowGroundCracks = true
                )
            )
        }
    }

    private fun findBlockingDestructible(
        boss: VorakBossEntity,
        destructibles: List<DestructibleObject>
    ): DestructibleObject? {
        val dir = if (boss.facingRight) 1f else -1f
        val probeX = if (dir > 0f) boss.x + boss.width else boss.x - 18f
        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isSolid) continue
            if (overlapsRect(probeX, boss.y + 4f, 18f, boss.height - 6f, obj.x, obj.y, obj.width, obj.height)) {
                return obj
            }
        }
        return null
    }

    private fun isWallAhead(
        boss: VorakBossEntity,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int
    ): Boolean {
        val ts = GameConstants.TILE_SIZE
        val dir = if (boss.facingRight) 1 else -1
        val probeCol = if (dir > 0) {
            ((boss.x + boss.width + 4f) / ts).toInt()
        } else {
            ((boss.x - 4f) / ts).toInt()
        }.coerceIn(0, levelCols - 1)
        val feetRow = ((boss.y + boss.height - 6f) / ts).toInt().coerceIn(0, levelRows - 1)
        return grid[feetRow][probeCol].solid
    }

    private fun overlapsRect(
        ax: Float,
        ay: Float,
        aw: Float,
        ah: Float,
        bx: Float,
        by: Float,
        bw: Float,
        bh: Float
    ): Boolean = ax + aw > bx && ax < bx + bw && ay + ah > by && ay < by + bh
}
