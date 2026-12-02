package com.dragonking.android.entities.enemies.eliteenemy

import com.dragonking.android.core.DestructibleObject
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Independent platform-aware, visibility-driven AI & greatsword combat controller for [EliteEnemy].
 * Adapts Basic Enemy's combat state machine with 2× attack damage, destructible barrier clamping,
 * and group encounter spacing / attack staggering so multiple Elites fight cohesively without overlapping.
 */
object EliteEnemyAi {
    private val SLASH_CYCLE = arrayOf("slash1", "slash2", "slash3")
    private const val FAR_LOS_THROTTLE_PX = 145f
    private const val FAR_LOS_INTERVAL = 0.08f

    fun update(
        enemy: EliteEnemy,
        dt: Float,
        grid: Array<Array<TileType>>,
        levelCols: Int,
        levelRows: Int,
        dragonX: Float,
        dragonY: Float,
        dragonWidth: Float,
        dragonHeight: Float,
        dragonOnGround: Boolean,
        dragonDead: Boolean,
        cameraX: Float,
        cameraY: Float,
        virtualWidth: Int,
        virtualHeight: Int,
        onHitPlayer: (Int) -> Unit,
        gridRevision: Int = 0,
        dragonAttacking: Boolean = false,
        destructibles: List<DestructibleObject> = emptyList(),
        peerSlashingNearby: Boolean = false
    ) {
        // 1. Authoritative non-ALIVE lifecycle sink: DYING -> DEAD -> CLEANUP.
        if (enemy.isPermanentlyDead) {
            enemy.alive = false
            enemy.hp = 0
            enemy.vx = 0f
            enemy.vy = 0f
            enemy.hitInvulnTimer = 0f
            enemy.attackCooldownTimer = 0f
            enemy.defendCooldownTimer = 0f
            enemy.hasHitPlayerThisSwing = true
            enemy.hasLastSeen = false
            enemy.trackedHeadRx = 0f
            enemy.trackedHeadRy = 0f
            enemy.aiState = EliteEnemyAiState.DEAD

            when (enemy.lifecycleState) {
                EliteEnemyLifecycleState.ALIVE -> {
                    enemy.lifecycleState = EliteEnemyLifecycleState.DYING
                    enemy.corpseLingerTimer = 0f
                    enemy.animPlayer.forcePlay("death")
                    enemy.animPlayer.update(dt)
                }
                EliteEnemyLifecycleState.DYING -> {
                    if (enemy.animPlayer.clip.id != "death") {
                        enemy.animPlayer.forcePlay("death")
                    }
                    enemy.animPlayer.update(dt)
                    if (enemy.animPlayer.finished) {
                        enemy.lifecycleState = EliteEnemyLifecycleState.DEAD
                        enemy.corpseLingerTimer = 0.85f
                    }
                }
                EliteEnemyLifecycleState.DEAD -> {
                    if (enemy.animPlayer.clip.id != "death") {
                        enemy.animPlayer.forcePlay("death")
                    }
                    if (!enemy.animPlayer.finished) {
                        enemy.animPlayer.update(dt)
                    }
                    enemy.corpseLingerTimer = max(0f, enemy.corpseLingerTimer - dt)
                    if (enemy.corpseLingerTimer <= 0f) {
                        enemy.lifecycleState = EliteEnemyLifecycleState.CLEANUP
                    }
                }
                EliteEnemyLifecycleState.CLEANUP -> Unit
            }
            return
        }

        if (enemy.hitFlashTimer > 0f) {
            enemy.hitFlashTimer = max(0f, enemy.hitFlashTimer - dt)
        }
        if (enemy.hitInvulnTimer > 0f) {
            enemy.hitInvulnTimer = max(0f, enemy.hitInvulnTimer - dt)
        }
        if (enemy.attackCooldownTimer > 0f) {
            enemy.attackCooldownTimer = max(0f, enemy.attackCooldownTimer - dt)
        }
        if (enemy.defendCooldownTimer > 0f) {
            enemy.defendCooldownTimer = max(0f, enemy.defendCooldownTimer - dt)
        }
        if (enemy.losCheckCooldownTimer > 0f) {
            enemy.losCheckCooldownTimer = max(0f, enemy.losCheckCooldownTimer - dt)
        }

        val cfg = enemy.config

        // 2. Cached platform walkable span on current platform
        val ts = GameConstants.TILE_SIZE
        val centerCol = ((enemy.x + enemy.width * 0.5f) / ts).toInt().coerceIn(0, levelCols - 1)
        val floorRow = ((enemy.y + enemy.height + 0.5f) / ts).toInt().coerceIn(1, levelRows - 1)
        val cachedSpan = enemy.currentSpan
        val span = if (
            cachedSpan != null &&
            enemy.cachedSpanFloorRow == floorRow &&
            enemy.cachedSpanCenterCol == centerCol &&
            enemy.cachedSpanGridRevision == gridRevision
        ) {
            cachedSpan
        } else {
            EliteEnemyPlatformNav.computeWalkableSpan(
                grid = grid,
                levelCols = levelCols,
                levelRows = levelRows,
                enemyX = enemy.x,
                enemyY = enemy.y,
                enemyWidth = enemy.width,
                enemyHeight = enemy.height
            ).also {
                enemy.currentSpan = it
                enemy.cachedSpanFloorRow = floorRow
                enemy.cachedSpanCenterCol = centerCol
                enemy.cachedSpanGridRevision = gridRevision
            }
        }

        val enemyCenterX = enemy.x + enemy.width * 0.5f
        val enemyEyeY = enemy.y + 6f
        val dragonCenterX = dragonX + dragonWidth * 0.5f
        val dragonCenterY = dragonY + dragonHeight * 0.5f
        val dxToPlayer = dragonCenterX - enemyCenterX
        val dyToPlayer = dragonCenterY - (enemy.y + enemy.height * 0.5f)

        // 3. Mutual visibility evaluation (camera frustum + solid tile occlusion)
        val inFrustum = !dragonDead && EliteEnemyVisibility.isWithinCameraFrustum(
            enemyX = enemy.x,
            enemyY = enemy.y,
            enemyWidth = enemy.width,
            enemyHeight = enemy.height,
            cameraX = cameraX,
            cameraY = cameraY,
            virtualWidth = virtualWidth,
            virtualHeight = virtualHeight
        )
        val seesPlayer: Boolean = if (!inFrustum) {
            enemy.cachedSeesPlayer = false
            false
        } else {
            val isPassive = enemy.aiState == EliteEnemyAiState.PATROL || enemy.aiState == EliteEnemyAiState.IDLE
            if (isPassive && abs(dxToPlayer) > FAR_LOS_THROTTLE_PX && enemy.losCheckCooldownTimer > 0f) {
                enemy.cachedSeesPlayer
            } else {
                enemy.losCheckCooldownTimer = FAR_LOS_INTERVAL
                EliteEnemyVisibility.canMutuallySeePlayer(
                    enemy = enemy,
                    dragonX = dragonX,
                    dragonY = dragonY,
                    dragonWidth = dragonWidth,
                    dragonHeight = dragonHeight,
                    dragonDead = dragonDead,
                    cameraX = cameraX,
                    cameraY = cameraY,
                    virtualWidth = virtualWidth,
                    virtualHeight = virtualHeight,
                    grid = grid,
                    levelCols = levelCols,
                    levelRows = levelRows
                ).also { enemy.cachedSeesPlayer = it }
            }
        }

        if (seesPlayer) {
            enemy.lastSeenPlayerX = dragonCenterX
            enemy.lastSeenPlayerY = dragonCenterY
            enemy.hasLastSeen = true
        }

        val samePlatform = if (seesPlayer) {
            EliteEnemyPlatformNav.isPlayerOnSameReachablePlatform(
                span = span,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonWidth = dragonWidth,
                dragonHeight = dragonHeight,
                dragonOnGround = dragonOnGround
            )
        } else {
            false
        }

        val enemySpanCheck = enemy.x in (span.minX - 0.5f)..(span.maxX + 0.5f)
        val inGroundAttackRange = seesPlayer &&
            abs(dxToPlayer) <= cfg.meleeAttackRangeX &&
            abs(dyToPlayer) <= cfg.meleeAttackRangeY &&
            (samePlatform || (!dragonOnGround && enemySpanCheck))

        val inAntiAirRange = seesPlayer &&
            !dragonOnGround &&
            enemySpanCheck &&
            abs(dxToPlayer) <= cfg.meleeAttackRangeX * 1.25f &&
            dyToPlayer in -cfg.antiAirRangeY..cfg.meleeAttackRangeY

        val inAttackRange = inGroundAttackRange || inAntiAirRange

        // Group target X includes peer spacing offset when multiple Elites engage simultaneously
        val chaseDesiredX = (dragonCenterX + enemy.groupSlotOffsetX - enemy.width * 0.5f)
            .coerceIn(span.minX, span.maxX)

        // 4. State Transitions & Desired Velocity
        var targetVx = 0f
        var animSpeedScale = 1f

        when (enemy.aiState) {
            EliteEnemyAiState.STUNNED -> {
                targetVx = 0f
                enemy.animPlayer.play("stunned")
                enemy.stateTimer -= dt
                if (enemy.stateTimer <= 0f) {
                    enemy.guardHitsBlocked = 0
                    enemy.stunnedVulnerableBonus = false
                    enemy.defendCooldownTimer = cfg.defendCooldown
                    enemy.aiState = when {
                        seesPlayer && inAttackRange && enemy.attackCooldownTimer <= 0f && !peerSlashingNearby -> {
                            startSlash(enemy, dxToPlayer, resetCombo = true)
                            EliteEnemyAiState.ATTACK_SLASH
                        }
                        seesPlayer -> EliteEnemyAiState.CHASE
                        else -> EliteEnemyAiState.SEARCH.also { enemy.stateTimer = cfg.searchLookDuration }
                    }
                }
            }

            EliteEnemyAiState.HIT -> {
                targetVx = 0f
                enemy.animPlayer.play("hit")
                animSpeedScale = 1.45f
                if (enemy.animPlayer.finished) {
                    if (seesPlayer) {
                        faceToward(enemy, dxToPlayer)
                        val shouldDefendAfterHit =
                            cfg.canDefend &&
                            enemy.hasDrawnSword &&
                            dragonAttacking &&
                            enemy.defendCooldownTimer <= 0f &&
                            abs(dxToPlayer) <= 96f
                        if (shouldDefendAfterHit) {
                            enterDefend(enemy, cfg)
                        } else if (enemy.hasDrawnSword && inAttackRange && enemy.attackCooldownTimer <= 0f && !peerSlashingNearby) {
                            startSlash(enemy, dxToPlayer, resetCombo = true)
                            enemy.aiState = EliteEnemyAiState.ATTACK_SLASH
                        } else {
                            enemy.aiState = if (enemy.hasDrawnSword) {
                                EliteEnemyAiState.CHASE
                            } else {
                                enemy.animPlayer.play("draw", restartIfSame = true)
                                EliteEnemyAiState.DRAW_SWORD
                            }
                        }
                    } else {
                        enemy.aiState = EliteEnemyAiState.SEARCH
                        enemy.stateTimer = cfg.searchLookDuration
                    }
                }
            }

            EliteEnemyAiState.DEFEND -> {
                targetVx = 0f
                enemy.animPlayer.play("defend")
                enemy.stateTimer -= dt
                if (seesPlayer) {
                    faceToward(enemy, dxToPlayer)
                }
                if (seesPlayer && inAttackRange && enemy.attackCooldownTimer <= 0f && !dragonAttacking && !peerSlashingNearby) {
                    enemy.guardHitsBlocked = 0
                    enemy.defendCooldownTimer = cfg.defendCooldown
                    startSlash(enemy, dxToPlayer, resetCombo = true)
                    enemy.aiState = EliteEnemyAiState.ATTACK_SLASH
                } else if (enemy.stateTimer <= 0f || !seesPlayer) {
                    enemy.guardHitsBlocked = 0
                    enemy.defendCooldownTimer = cfg.defendCooldown
                    enemy.aiState = if (seesPlayer) {
                        if (inAttackRange && enemy.attackCooldownTimer <= 0f && !peerSlashingNearby) {
                            startSlash(enemy, dxToPlayer, resetCombo = true)
                            EliteEnemyAiState.ATTACK_SLASH
                        } else {
                            EliteEnemyAiState.CHASE
                        }
                    } else {
                        enemy.stateTimer = cfg.searchLookDuration
                        EliteEnemyAiState.SEARCH
                    }
                }
            }

            EliteEnemyAiState.IDLE,
            EliteEnemyAiState.PATROL -> {
                if (seesPlayer) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = EliteEnemyAiState.ALERT_LOOK
                    enemy.stateTimer = cfg.alertLookDuration
                    enemy.animPlayer.play("look")
                    animSpeedScale = 2.0f
                    targetVx = 0f
                } else {
                    enemy.hasDrawnSword = false
                    enemy.guardHitsBlocked = 0
                    val pMin = max(span.minX, enemy.patrolMinX).coerceAtMost(span.maxX)
                    val pMax = min(span.maxX, enemy.patrolMaxX).coerceAtLeast(pMin)
                    if (pMax - pMin < 4f) {
                        enemy.aiState = EliteEnemyAiState.IDLE
                        enemy.animPlayer.play("idle")
                        targetVx = 0f
                    } else if (enemy.patrolPauseTimer > 0f) {
                        enemy.patrolPauseTimer -= dt
                        enemy.aiState = EliteEnemyAiState.IDLE
                        enemy.animPlayer.play("idle")
                        targetVx = 0f
                    } else {
                        enemy.aiState = EliteEnemyAiState.PATROL
                        if (enemy.x <= pMin + 0.5f && enemy.patrolDir < 0f) {
                            enemy.patrolDir = 1f
                            enemy.patrolPauseTimer = cfg.patrolEdgePause
                        } else if (enemy.x >= pMax - 0.5f && enemy.patrolDir > 0f) {
                            enemy.patrolDir = -1f
                            enemy.patrolPauseTimer = cfg.patrolEdgePause
                        }
                        if (enemy.patrolPauseTimer > 0f) {
                            enemy.aiState = EliteEnemyAiState.IDLE
                            enemy.animPlayer.play("idle")
                            targetVx = 0f
                        } else {
                            enemy.facingRight = enemy.patrolDir > 0f
                            targetVx = enemy.patrolDir * cfg.patrolSpeed
                            enemy.animPlayer.play("walk")
                            animSpeedScale = (abs(enemy.vx) / max(1f, cfg.patrolSpeed)).coerceIn(0.65f, 1.25f)
                        }
                    }
                }
            }

            EliteEnemyAiState.ALERT_LOOK -> {
                targetVx = 0f
                if (!seesPlayer) {
                    enemy.aiState = EliteEnemyAiState.SEARCH
                    enemy.stateTimer = cfg.searchLookDuration
                    enemy.animPlayer.play("look")
                } else {
                    faceToward(enemy, dxToPlayer)
                    enemy.stateTimer -= dt
                    enemy.animPlayer.play("look")
                    animSpeedScale = 2.0f
                    if (enemy.stateTimer <= 0f) {
                        if (enemy.hasDrawnSword) {
                            enemy.aiState = EliteEnemyAiState.CHASE
                        } else {
                            enemy.aiState = EliteEnemyAiState.DRAW_SWORD
                            enemy.animPlayer.play("draw", restartIfSame = true)
                        }
                    }
                }
            }

            EliteEnemyAiState.DRAW_SWORD -> {
                animSpeedScale = cfg.drawSpeedScale
                if (seesPlayer) {
                    faceToward(enemy, dxToPlayer)
                }
                enemy.animPlayer.play("draw")
                if (enemy.animPlayer.progress >= 0.36f) {
                    enemy.hasDrawnSword = true
                }
                targetVx = if (seesPlayer && enemy.hasDrawnSword && samePlatform && !inAttackRange) {
                    val deltaX = chaseDesiredX - enemy.x
                    if (abs(deltaX) > 3f) sign(deltaX) * (cfg.chaseSpeed * 0.65f) else 0f
                } else {
                    0f
                }

                if (enemy.animPlayer.finished) {
                    enemy.hasDrawnSword = true
                    enemy.aiState = if (!seesPlayer) {
                        EliteEnemyAiState.SEARCH.also { enemy.stateTimer = cfg.searchLookDuration }
                    } else if (inAttackRange && enemy.attackCooldownTimer <= 0f && !peerSlashingNearby) {
                        startSlash(enemy, dxToPlayer, resetCombo = true)
                        EliteEnemyAiState.ATTACK_SLASH
                    } else {
                        EliteEnemyAiState.CHASE
                    }
                }
            }

            EliteEnemyAiState.CHASE -> {
                if (!seesPlayer) {
                    enemy.aiState = EliteEnemyAiState.SEARCH
                    enemy.stateTimer = cfg.searchLookDuration
                } else if (!enemy.hasDrawnSword) {
                    enemy.aiState = EliteEnemyAiState.DRAW_SWORD
                    enemy.animPlayer.play("draw", restartIfSame = true)
                } else if (
                    cfg.canDefend &&
                    dragonAttacking &&
                    enemy.defendCooldownTimer <= 0f &&
                    abs(dxToPlayer) in 22f..104f &&
                    abs(dyToPlayer) <= 32f
                ) {
                    faceToward(enemy, dxToPlayer)
                    enterDefend(enemy, cfg)
                } else if (inAttackRange && enemy.attackCooldownTimer <= 0f) {
                    if (peerSlashingNearby) {
                        enemy.attackCooldownTimer = 0.18f
                        faceToward(enemy, dxToPlayer)
                        enemy.aiState = EliteEnemyAiState.LOWERED_TRACK
                        enemy.animPlayer.play("lowered")
                        targetVx = 0f
                    } else {
                        startSlash(enemy, dxToPlayer, resetCombo = true)
                        enemy.aiState = EliteEnemyAiState.ATTACK_SLASH
                    }
                } else if (inAttackRange && enemy.attackCooldownTimer > 0f) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = EliteEnemyAiState.LOWERED_TRACK
                    enemy.animPlayer.play("lowered")
                    targetVx = 0f
                } else {
                    val deltaToTargetX = chaseDesiredX - enemy.x
                    if (abs(deltaToTargetX) > 3.5f) {
                        val moveDir = sign(deltaToTargetX)
                        enemy.facingRight = moveDir > 0f
                        val arrivalScale = (abs(deltaToTargetX) / 12f).coerceIn(0.28f, 1f)
                        targetVx = moveDir * cfg.chaseSpeed * arrivalScale
                        enemy.animPlayer.play("run")
                        animSpeedScale = (abs(enemy.vx) / max(1f, cfg.chaseSpeed)).coerceIn(0.75f, 1.35f)
                    } else {
                        faceToward(enemy, dxToPlayer)
                        targetVx = 0f
                        enemy.aiState = if (!samePlatform) {
                            EliteEnemyAiState.WAIT_AT_EDGE
                        } else {
                            EliteEnemyAiState.LOWERED_TRACK
                        }
                        enemy.animPlayer.play("lowered")
                    }
                }
            }

            EliteEnemyAiState.WAIT_AT_EDGE,
            EliteEnemyAiState.LOWERED_TRACK -> {
                targetVx = 0f
                if (!seesPlayer) {
                    enemy.aiState = EliteEnemyAiState.SEARCH
                    enemy.stateTimer = cfg.searchLookDuration
                } else {
                    faceToward(enemy, dxToPlayer)
                    if (
                        cfg.canDefend &&
                        dragonAttacking &&
                        enemy.defendCooldownTimer <= 0f &&
                        abs(dxToPlayer) <= 98f &&
                        abs(dyToPlayer) <= 32f
                    ) {
                        enterDefend(enemy, cfg)
                    } else if (inAttackRange && enemy.attackCooldownTimer <= 0f) {
                        if (peerSlashingNearby) {
                            enemy.attackCooldownTimer = 0.16f
                            enemy.animPlayer.play("lowered")
                        } else {
                            startSlash(enemy, dxToPlayer, resetCombo = true)
                            enemy.aiState = EliteEnemyAiState.ATTACK_SLASH
                        }
                    } else {
                        if (samePlatform && abs(chaseDesiredX - enemy.x) > 7f && abs(dxToPlayer) > cfg.meleeAttackRangeX) {
                            enemy.aiState = EliteEnemyAiState.CHASE
                            enemy.animPlayer.play("run")
                        } else if (!samePlatform && abs(chaseDesiredX - enemy.x) > 8f) {
                            enemy.aiState = EliteEnemyAiState.CHASE
                            enemy.animPlayer.play("run")
                        } else {
                            enemy.animPlayer.play("lowered")
                        }
                    }
                }
            }

            EliteEnemyAiState.ATTACK_SLASH -> {
                animSpeedScale = cfg.slashSpeedScale
                val clip = enemy.animPlayer.clip
                val p = enemy.animPlayer.progress
                val strikeStart = if (clip.id == "slash3") 0.50f else 0.46f
                val strikeEnd = if (clip.id == "slash3") 0.82f else 0.78f

                targetVx = if (p in 0.24f..0.68f && abs(dxToPlayer) > 10f && (samePlatform || !dragonOnGround)) {
                    val lungeDir = if (enemy.facingRight) 1f else -1f
                    lungeDir * cfg.lungeSpeed
                } else {
                    0f
                }

                if (!enemy.hasHitPlayerThisSwing && p in strikeStart..strikeEnd) {
                    if (checkSlashHitbox(
                            enemy = enemy,
                            reachX = cfg.meleeReachX,
                            dragonX = dragonX,
                            dragonY = dragonY,
                            dragonWidth = dragonWidth,
                            dragonHeight = dragonHeight,
                            dragonDead = dragonDead,
                            grid = grid,
                            levelCols = levelCols,
                            levelRows = levelRows
                        )
                    ) {
                        enemy.hasHitPlayerThisSwing = true
                        onHitPlayer(cfg.attackDamage)
                    }
                }

                if (enemy.animPlayer.finished) {
                    val canFollowCombo = seesPlayer &&
                        enemy.comboChainRemaining > 0 &&
                        abs(dxToPlayer) <= cfg.meleeAttackRangeX * 1.35f &&
                        abs(dyToPlayer) <= cfg.antiAirRangeY
                    if (canFollowCombo) {
                        enemy.comboChainRemaining--
                        startSlash(enemy, dxToPlayer, resetCombo = false)
                    } else {
                        enemy.aiState = EliteEnemyAiState.ATTACK_RECOVER
                        enemy.attackCooldownTimer = cfg.attackCooldown
                        enemy.animPlayer.play("recover", restartIfSame = true)
                    }
                }
            }

            EliteEnemyAiState.ATTACK_RECOVER -> {
                targetVx = 0f
                animSpeedScale = cfg.recoverSpeedScale
                enemy.animPlayer.play("recover")
                if (enemy.animPlayer.finished) {
                    enemy.aiState = when {
                        !seesPlayer -> {
                            enemy.stateTimer = cfg.searchLookDuration
                            EliteEnemyAiState.SEARCH
                        }
                        inAttackRange && enemy.attackCooldownTimer <= 0f && !peerSlashingNearby -> {
                            startSlash(enemy, dxToPlayer, resetCombo = true)
                            EliteEnemyAiState.ATTACK_SLASH
                        }
                        inAttackRange -> EliteEnemyAiState.LOWERED_TRACK
                        else -> EliteEnemyAiState.CHASE
                    }
                }
            }

            EliteEnemyAiState.SEARCH -> {
                if (seesPlayer) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = if (enemy.hasDrawnSword) EliteEnemyAiState.CHASE else EliteEnemyAiState.DRAW_SWORD
                    if (!enemy.hasDrawnSword) enemy.animPlayer.play("draw", restartIfSame = true)
                } else {
                    val lastX = if (enemy.hasLastSeen) {
                        (enemy.lastSeenPlayerX - enemy.width * 0.5f).coerceIn(span.minX, span.maxX)
                    } else {
                        enemy.x
                    }
                    val deltaLast = lastX - enemy.x
                    if (abs(deltaLast) > 3f && enemy.stateTimer > cfg.searchLookDuration * 0.45f) {
                        val moveDir = sign(deltaLast)
                        enemy.facingRight = moveDir > 0f
                        targetVx = moveDir * cfg.searchSpeed
                        enemy.animPlayer.play("walk")
                        animSpeedScale = (abs(enemy.vx) / max(1f, cfg.patrolSpeed)).coerceIn(0.75f, 1.4f)
                    } else {
                        targetVx = 0f
                        enemy.stateTimer -= dt
                        enemy.animPlayer.play("look")
                        animSpeedScale = 1.4f
                        if (enemy.stateTimer <= 0f) {
                            if (enemy.hasDrawnSword) {
                                enemy.aiState = EliteEnemyAiState.RETURN_SHEATH
                                enemy.animPlayer.play("sheath", restartIfSame = true)
                            } else {
                                enemy.aiState = EliteEnemyAiState.PATROL
                            }
                        }
                    }
                }
            }

            EliteEnemyAiState.RETURN_SHEATH -> {
                targetVx = 0f
                animSpeedScale = 1.35f
                if (seesPlayer && !enemy.animPlayer.clip.isLocked(enemy.animPlayer.progress)) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = EliteEnemyAiState.DRAW_SWORD
                    enemy.animPlayer.play("draw", restartIfSame = true)
                } else {
                    enemy.animPlayer.play("sheath")
                    if (enemy.animPlayer.progress >= 0.66f) {
                        enemy.hasDrawnSword = false
                    }
                    if (enemy.animPlayer.finished) {
                        enemy.hasDrawnSword = false
                        enemy.hasLastSeen = false
                        enemy.aiState = EliteEnemyAiState.PATROL
                        enemy.animPlayer.play("walk")
                    }
                }
            }

            EliteEnemyAiState.DEAD -> {
                targetVx = 0f
            }
        }

        // 5. Smooth horizontal acceleration / deceleration + platform & destructible obstacle clamping
        if (abs(targetVx) > 0.1f) {
            val deltaV = targetVx - enemy.vx
            val maxChange = cfg.accelGround * dt
            enemy.vx = if (abs(deltaV) <= maxChange) targetVx else enemy.vx + sign(deltaV) * maxChange
        } else {
            val decelFactor = if (enemy.aiState == EliteEnemyAiState.HIT) 0.45f else 1f
            val maxDecel = cfg.decelGround * decelFactor * dt
            enemy.vx = if (abs(enemy.vx) <= maxDecel) 0f else enemy.vx - sign(enemy.vx) * maxDecel
        }

        var nextX = (enemy.x + enemy.vx * dt).coerceIn(span.minX, span.maxX)
        if (nextX == span.minX && enemy.vx < 0f) enemy.vx = 0f
        if (nextX == span.maxX && enemy.vx > 0f) enemy.vx = 0f

        // Respect solid destructibles (e.g., Abyssal Crystals in Level 4 arena) until destroyed
        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isSolid) continue
            val overlapsY = enemy.y + enemy.height > obj.y + 1f && enemy.y < obj.y + obj.height - 1f
            if (!overlapsY) continue
            if (nextX + enemy.width > obj.x && nextX < obj.x + obj.width) {
                if (enemy.x + enemy.width * 0.5f <= obj.x + obj.width * 0.5f) {
                    nextX = (obj.x - enemy.width - 0.5f).coerceAtLeast(span.minX)
                } else {
                    nextX = (obj.x + obj.width + 0.5f).coerceAtMost(span.maxX)
                }
                enemy.vx = 0f
            }
        }

        enemy.x = nextX
        enemy.y = span.floorRow * ts.toFloat() - enemy.height

        // 6. Step Animation Player
        val pose = enemy.animPlayer.update(dt, animSpeedScale)

        // 7. Dynamic head tracking toward visible Player
        val targetHeadRx: Float
        if (seesPlayer && enemy.aiState in TRACKING_STATES) {
            val horiz = max(abs(dxToPlayer), 10f)
            val dyEye = dragonCenterY - enemyEyeY
            targetHeadRx = atan2(dyEye, horiz).coerceIn(-0.48f, 0.42f)
        } else {
            targetHeadRx = pose.headRx
        }
        enemy.trackedHeadRx += (targetHeadRx - enemy.trackedHeadRx) * min(1f, dt * 12f)
        if (seesPlayer && enemy.aiState in TRACKING_STATES) {
            pose.headRx = enemy.trackedHeadRx
        }
    }

    fun applyDamage(
        enemy: EliteEnemy,
        amount: Int,
        knockbackDir: Float,
        knockbackMultiplier: Float = 1f,
        bypassInvuln: Boolean = false,
        breakGuard: Boolean = false
    ): Boolean {
        if (enemy.isPermanentlyDead) return false
        if (!bypassInvuln && enemy.hitInvulnTimer > 0f) return false

        val cfg = enemy.config

        // Frontal guard blocks incoming flame from facing side until guard meter breaks into STUNNED
        val isFrontalAttack = (enemy.facingRight && knockbackDir < 0f) || (!enemy.facingRight && knockbackDir > 0f)
        if (!breakGuard && enemy.aiState == EliteEnemyAiState.DEFEND && isFrontalAttack) {
            enemy.guardHitsBlocked++
            enemy.hitFlashTimer = 0.08f
            enemy.hitInvulnTimer = 0.14f
            if (enemy.guardHitsBlocked >= cfg.maxGuardHits) {
                enemy.guardHitsBlocked = 0
                enemy.aiState = EliteEnemyAiState.STUNNED
                enemy.stateTimer = cfg.stunDuration
                enemy.stunnedVulnerableBonus = true
                enemy.vx = knockbackDir * (cfg.knockbackSpeed * 0.85f * knockbackMultiplier)
                enemy.animPlayer.forcePlay("stunned")
            } else {
                enemy.vx = knockbackDir * (cfg.knockbackSpeed * 0.35f * knockbackMultiplier)
            }
            val span = enemy.currentSpan
            if (span != null) {
                enemy.x = enemy.x.coerceIn(span.minX, span.maxX)
            }
            return false
        }

        val effectiveDamage = if (enemy.aiState == EliteEnemyAiState.STUNNED && enemy.stunnedVulnerableBonus) {
            (amount + 1).coerceAtLeast(amount)
        } else {
            amount
        }

        enemy.hp = max(0, enemy.hp - effectiveDamage)
        enemy.hitInvulnTimer = cfg.hitInvulnDuration
        enemy.hitFlashTimer = cfg.hitFlashDuration
        enemy.stunnedVulnerableBonus = false
        enemy.guardHitsBlocked = 0

        if (enemy.hp <= 0) {
            enemy.hp = 0
            enemy.alive = false
            enemy.lifecycleState = EliteEnemyLifecycleState.DYING
            enemy.corpseLingerTimer = 0f
            enemy.vx = 0f
            enemy.vy = 0f
            enemy.hitInvulnTimer = 0f
            enemy.attackCooldownTimer = 0f
            enemy.defendCooldownTimer = 0f
            enemy.hasHitPlayerThisSwing = true
            enemy.hasLastSeen = false
            enemy.trackedHeadRx = 0f
            enemy.trackedHeadRy = 0f
            enemy.aiState = EliteEnemyAiState.DEAD
            enemy.animPlayer.forcePlay("death")
            return true
        }

        enemy.aiState = EliteEnemyAiState.HIT
        enemy.vx = knockbackDir * cfg.knockbackSpeed * knockbackMultiplier
        val span = enemy.currentSpan
        if (span != null) {
            enemy.x = enemy.x.coerceIn(span.minX, span.maxX)
        }
        enemy.animPlayer.forcePlay("hit")
        return false
    }

    private fun enterDefend(enemy: EliteEnemy, cfg: EliteEnemyConfig) {
        enemy.aiState = EliteEnemyAiState.DEFEND
        enemy.stateTimer = cfg.defendDuration
        enemy.guardHitsBlocked = 0
        enemy.hasDrawnSword = true
        enemy.animPlayer.play("defend", restartIfSame = true)
    }

    private fun startSlash(enemy: EliteEnemy, dxToPlayer: Float, resetCombo: Boolean) {
        faceToward(enemy, dxToPlayer)
        if (resetCombo) {
            enemy.comboChainRemaining = (enemy.config.maxComboHits - 1).coerceAtLeast(0)
        }
        val clipId = SLASH_CYCLE[enemy.slashComboIndex % SLASH_CYCLE.size]
        enemy.slashComboIndex++
        enemy.activeSlashId = clipId
        enemy.hasHitPlayerThisSwing = false
        enemy.hasDrawnSword = true
        enemy.animPlayer.forcePlay(clipId)
    }

    private fun faceToward(enemy: EliteEnemy, dx: Float) {
        if (abs(dx) >= enemy.config.turnDeadbandPx) {
            enemy.facingRight = dx > 0f
        }
    }

    private fun checkSlashHitbox(
        enemy: EliteEnemy,
        reachX: Float,
        dragonX: Float,
        dragonY: Float,
        dragonWidth: Float,
        dragonHeight: Float,
        dragonDead: Boolean,
        grid: Array<Array<TileType>>,
        levelCols: Int,
        levelRows: Int
    ): Boolean {
        if (dragonDead || enemy.isPermanentlyDead) return false
        val cx = enemy.x + enemy.width * 0.5f
        val reach = max(24f, reachX)
        val strikeLeft = if (enemy.facingRight) cx - 2f else cx - reach
        val strikeRight = if (enemy.facingRight) cx + reach else cx + 2f
        val strikeTop = enemy.y - 6f
        val strikeBottom = enemy.y + enemy.height + 2f

        val overlaps = dragonX + dragonWidth > strikeLeft &&
            dragonX < strikeRight &&
            dragonY + dragonHeight > strikeTop &&
            dragonY < strikeBottom
        if (!overlaps) return false

        return EliteEnemyVisibility.hasLineOfSight(
            grid = grid,
            levelCols = levelCols,
            levelRows = levelRows,
            x0 = cx,
            y0 = enemy.y + 6f,
            x1 = dragonX + dragonWidth * 0.5f,
            y1 = dragonY + dragonHeight * 0.5f
        )
    }

    private val TRACKING_STATES = setOf(
        EliteEnemyAiState.ALERT_LOOK,
        EliteEnemyAiState.DRAW_SWORD,
        EliteEnemyAiState.CHASE,
        EliteEnemyAiState.WAIT_AT_EDGE,
        EliteEnemyAiState.LOWERED_TRACK,
        EliteEnemyAiState.DEFEND
    )
}
