package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.core.DestructibleObject
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
        // Always update active shockwaves smoothly
        for (ring in boss.shockwaves) {
            if (!ring.active) continue
            ring.progress += dt * 1.45f
            ring.radius = 6f + (ring.maxRadius - 6f) * ring.progress.coerceIn(0f, 1f)
            if (ring.progress >= 1f) {
                ring.active = false
            }
        }

        if (boss.hitFlashTimer > 0f) boss.hitFlashTimer = max(0f, boss.hitFlashTimer - dt)
        if (boss.hitInvulnTimer > 0f) boss.hitInvulnTimer = max(0f, boss.hitInvulnTimer - dt)
        if (boss.attackCooldown > 0f) boss.attackCooldown = max(0f, boss.attackCooldown - dt)

        if (boss.state == VorakBossState.DEFEATED && boss.isPermanentlyDefeated) {
            boss.vx = 0f
            boss.vy = 0f
            return
        }

        val playerCenterX = dragonX + dragonW * 0.5f
        val playerCenterY = dragonY + dragonH * 0.5f
        val bossCenterX = boss.x + boss.width * 0.5f

        when (boss.state) {
            VorakBossState.DORMANT -> {
                boss.driver.step(dt)
                if (!dragonDead && playerCenterX >= boss.triggerX) {
                    boss.hasAwakened = true
                    boss.state = VorakBossState.AWAKENING
                    boss.stateTimer = VorakAnimationId.AWAKENING.durationSec
                    boss.facingRight = playerCenterX >= bossCenterX
                    boss.animState = boss.animState.transition(VorakAnimationId.AWAKENING)
                    boss.driver.setAnimation(VorakAnimationId.AWAKENING)
                    onAwakened()
                }
                return
            }
            VorakBossState.AWAKENING -> {
                boss.stateTimer -= dt
                boss.driver.step(dt)
                if (boss.stateTimer <= 0f) {
                    boss.state = VorakBossState.COMBAT
                    boss.animState = boss.animState.completeOneShot()
                    boss.driver.setAnimation(VorakAnimationId.IDLE)
                }
                return
            }
            VorakBossState.PHASE_TRANSITION -> {
                boss.vx = 0f
                boss.isTransitionImmune = true
                boss.stateTimer -= dt
                boss.driver.step(dt)
                if (boss.stateTimer <= 0f) {
                    boss.isTransitionImmune = false
                    boss.state = VorakBossState.COMBAT
                    boss.animState = boss.animState.completeOneShot()
                    boss.driver.setAnimation(VorakAnimationId.IDLE)
                    val phaseCfg = boss.config.phaseForHp(boss.hp)
                    val impact = VorakImpactEvent(
                        x = bossCenterX,
                        y = boss.y + boss.height,
                        radius = 96f,
                        destructionForce = 2.6f,
                        phaseMultiplier = phaseCfg.destructionMultiplier,
                        allowGroundCracks = true,
                        shakeStrength = 0.24f
                    )
                    boss.spawnShockwave(impact.x, impact.y, impact.radius * phaseCfg.shockwaveScale, boss.currentPhase)
                    onImpactWave(impact)
                }
                return
            }
            VorakBossState.DYING -> {
                boss.vx = 0f
                boss.vy = 0f
                boss.isTransitionImmune = true
                boss.isDefending = false
                boss.stateTimer -= dt
                boss.driver.step(dt)
                if (boss.stateTimer <= 0f) {
                    boss.state = VorakBossState.DEFEATED
                    boss.isPermanentlyDefeated = true
                    boss.isTransitionImmune = false
                    onDefeatCompleted()
                }
                return
            }
            VorakBossState.DEFEATED -> {
                boss.vx = 0f
                boss.vy = 0f
                boss.isPermanentlyDefeated = true
                return
            }
            VorakBossState.COMBAT -> {
                // Handled below
            }
        }

        if (dragonDead) {
            boss.vx = 0f
            boss.isDefending = false
            boss.activeAttack = null
            boss.driver.setAnimation(VorakAnimationId.IDLE)
            boss.driver.step(dt)
            return
        }

        val phaseCfg = boss.config.phaseForHp(boss.hp)
        boss.driver.runtime.phase = boss.currentPhase
        val distX = playerCenterX - bossCenterX
        val absDistX = abs(distX)
        val distY = abs(playerCenterY - (boss.y + boss.height * 0.5f))

        // Active attack execution
        val currentAtk = boss.activeAttack
        if (currentAtk != null) {
            val atkCfg = boss.config.attackConfigFor(currentAtk)
            boss.attackElapsed += dt
            boss.isDefending = (currentAtk == VorakAnimationId.DEFEND)

            if (currentAtk == VorakAnimationId.CHARGE) {
                val dir = if (boss.facingRight) 1f else -1f
                boss.vx = if (boss.attackElapsed >= atkCfg.windupSec && boss.attackElapsed <= atkCfg.activeEndSec) {
                    dir * boss.config.chargeSpeed * phaseCfg.speedMultiplier
                } else {
                    0f
                }
            } else {
                boss.vx = 0f
            }

            if (!boss.attackHitApplied && boss.attackElapsed >= atkCfg.windupSec) {
                boss.attackHitApplied = true
                if (currentAtk != VorakAnimationId.DEFEND) {
                    val footY = boss.y + boss.height
                    val impactX = bossCenterX + (if (boss.facingRight) 18f else -18f)
                    if (atkCfg.shockwaveRadius > 0f) {
                        val radius = atkCfg.shockwaveRadius * phaseCfg.shockwaveScale
                        boss.spawnShockwave(impactX, footY, radius, boss.currentPhase)
                        onImpactWave(
                            VorakImpactEvent(
                                x = impactX,
                                y = footY,
                                radius = atkCfg.shockwaveRadius,
                                destructionForce = atkCfg.destructionForce,
                                phaseMultiplier = phaseCfg.destructionMultiplier,
                                allowGroundCracks = currentAtk == VorakAnimationId.GROUND_SLAM || currentAtk == VorakAnimationId.STOMP,
                                shakeStrength = atkCfg.shake
                            )
                        )
                    }
                    // Melee / shockwave hit check against player
                    val reachLeft = if (boss.facingRight) boss.x else boss.x - atkCfg.reachX
                    val reachRight = if (boss.facingRight) boss.x + boss.width + atkCfg.reachX else boss.x + boss.width
                    val reachTop = boss.y + boss.height - atkCfg.reachY - 12f
                    val reachBottom = boss.y + boss.height + 6f
                    val hitPlayer = dragonX + dragonW > reachLeft && dragonX < reachRight &&
                        dragonY + dragonH > reachTop && dragonY < reachBottom
                    if (hitPlayer) {
                        onAttackHitPlayer(atkCfg.damage)
                    }
                }
            }

            boss.driver.step(dt)
            if (boss.attackElapsed >= atkCfg.durationSec) {
                boss.activeAttack = null
                boss.isDefending = false
                boss.attackCooldown = atkCfg.cooldownSec * phaseCfg.cooldownMultiplier
                boss.animState = boss.animState.completeOneShot()
                boss.driver.setAnimation(VorakAnimationId.IDLE)
            }
        } else {
            boss.facingRight = distX >= 0f
            val desiredStopDist = 36f
            if (boss.attackCooldown <= 0f && absDistX <= 120f && distY <= 68f) {
                val chosen = chooseAttack(boss, absDistX)
                boss.activeAttack = chosen
                boss.attackElapsed = 0f
                boss.attackHitApplied = false
                boss.vx = 0f
                boss.animState = boss.animState.transition(chosen)
                boss.driver.setAnimation(chosen)
            } else if (absDistX > desiredStopDist) {
                val dir = if (distX >= 0f) 1f else -1f
                boss.vx = dir * boss.config.walkSpeed * phaseCfg.speedMultiplier
                boss.driver.setAnimation(VorakAnimationId.WALK)
            } else {
                boss.vx = 0f
                boss.driver.setAnimation(VorakAnimationId.IDLE)
            }
            boss.driver.step(dt)
        }

        // Apply horizontal motion & arena bounds (with Boss route destructible blocking check)
        val minBoundX = if (boss.config.pursueOutsideArena) boss.pursuitMinX else boss.arenaMinX
        val maxBoundX = min(boss.maxWorldX - boss.width, boss.arenaMaxX - boss.width).coerceAtLeast(minBoundX)
        var nextX = (boss.x + boss.vx * dt).coerceIn(minBoundX, maxBoundX)

        // Respect solid blocking destructibles & solid grid tiles
        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isSolid || !obj.blocksBossRoute) continue
            if (boss.y + boss.height > obj.y + 4f && boss.y < obj.y + obj.height - 4f) {
                if (nextX + boss.width > obj.x && nextX < obj.x + obj.width) {
                    nextX = if (boss.vx >= 0f) obj.x - boss.width else obj.x + obj.width
                    boss.vx = 0f
                }
            }
        }

        val ts = GameConstants.TILE_SIZE
        val topRow = (boss.y / ts).toInt().coerceIn(0, levelRows - 1)
        val botRow = ((boss.y + boss.height - 2f) / ts).toInt().coerceIn(0, levelRows - 1)
        val checkCol = if (nextX >= boss.x) {
            ((nextX + boss.width - 0.1f) / ts).toInt().coerceIn(0, levelCols - 1)
        } else {
            (nextX / ts).toInt().coerceIn(0, levelCols - 1)
        }
        var blockedByTile = false
        for (r in topRow..botRow) {
            if (grid[r][checkCol].solid) {
                blockedByTile = true
                break
            }
        }
        if (!blockedByTile) {
            boss.x = nextX
        } else {
            boss.vx = 0f
        }
    }

    private fun chooseAttack(boss: VorakBossEntity, absDistX: Float): VorakAnimationId {
        boss.attackCycleIndex = (boss.attackCycleIndex + 1) % 6
        return when {
            absDistX > 72f -> VorakAnimationId.CHARGE
            boss.currentPhase >= 2 && boss.attackCycleIndex == 1 -> VorakAnimationId.GROUND_SLAM
            boss.attackCycleIndex == 2 -> VorakAnimationId.HORIZONTAL_SWEEP
            boss.attackCycleIndex == 3 -> VorakAnimationId.STOMP
            boss.currentPhase >= 2 && boss.attackCycleIndex == 5 -> VorakAnimationId.DEFEND
            else -> VorakAnimationId.BASIC_ATTACK
        }
    }

    fun applyFlameDamage(
        boss: VorakBossEntity,
        damage: Int,
        playerCenterX: Float,
        onPhaseChanged: (Int, String) -> Unit,
        onImpactWave: (VorakImpactEvent) -> Unit,
        bypassInvuln: Boolean = false,
        invulnOverrideSec: Float = -1f
    ): Boolean {
        if (boss.state == VorakBossState.DORMANT ||
            boss.state == VorakBossState.AWAKENING ||
            boss.state == VorakBossState.PHASE_TRANSITION ||
            boss.state == VorakBossState.DYING ||
            boss.state == VorakBossState.DEFEATED ||
            boss.isPermanentlyDefeated ||
            boss.isTransitionImmune ||
            (!bypassInvuln && boss.hitInvulnTimer > 0f)
        ) {
            return false
        }

        // Defend blocks frontal flames lightly (still allow 1 dmg every second or block?)
        // To ensure fair playability while honoring Defend, reduce or allow normal hit if behind
        val bossCenterX = boss.x + boss.width * 0.5f
        val hitFromFront = (playerCenterX >= bossCenterX) == boss.facingRight
        if (!bypassInvuln && boss.isDefending && hitFromFront) {
            boss.hitInvulnTimer = if (invulnOverrideSec > 0f) invulnOverrideSec else boss.config.hitInvulnSec
            boss.hitFlashTimer = boss.config.hitFlashSec * 0.5f
            return false
        }

        boss.hp = max(0, boss.hp - max(1, damage))
        boss.hitInvulnTimer = if (invulnOverrideSec > 0f) invulnOverrideSec else boss.config.hitInvulnSec
        boss.hitFlashTimer = boss.config.hitFlashSec

        if (boss.hp <= 0) {
            boss.hp = 0
            boss.state = VorakBossState.DYING
            boss.stateTimer = VorakAnimationId.DEATH.durationSec
            boss.activeAttack = null
            boss.isDefending = false
            boss.isTransitionImmune = true
            boss.animState = boss.animState.transition(VorakAnimationId.DEATH)
            boss.driver.setAnimation(VorakAnimationId.DEATH)
            return true
        }

        val newPhaseCfg = boss.config.phaseForHp(boss.hp)
        if (newPhaseCfg.phase > boss.currentPhase) {
            boss.currentPhase = newPhaseCfg.phase
            boss.phaseTitle = newPhaseCfg.title
            boss.state = VorakBossState.PHASE_TRANSITION
            boss.stateTimer = boss.config.transitionDurationSec
            boss.isTransitionImmune = boss.config.transitionImmune
            boss.activeAttack = null
            boss.isDefending = false
            boss.animState = boss.animState.transition(VorakAnimationId.PHASE_TRANSITION)
            boss.driver.setAnimation(VorakAnimationId.PHASE_TRANSITION)
            onPhaseChanged(boss.currentPhase, boss.phaseTitle)
            onImpactWave(
                VorakImpactEvent(
                    x = bossCenterX,
                    y = boss.y + boss.height,
                    radius = 84f,
                    destructionForce = 2.0f,
                    phaseMultiplier = newPhaseCfg.destructionMultiplier,
                    allowGroundCracks = false,
                    shakeStrength = 0.22f
                )
            )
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
        if (dragonDead) return
        if (boss.state == VorakBossState.DORMANT ||
            boss.state == VorakBossState.DYING ||
            boss.state == VorakBossState.DEFEATED ||
            boss.isPermanentlyDefeated
        ) {
            return
        }
        val pad = 3f
        val overlaps = dragonX + dragonW > boss.x + pad &&
            dragonX < boss.x + boss.width - pad &&
            dragonY + dragonH > boss.y + pad &&
            dragonY < boss.y + boss.height
        if (overlaps) {
            onHitPlayer()
        }
    }
}
