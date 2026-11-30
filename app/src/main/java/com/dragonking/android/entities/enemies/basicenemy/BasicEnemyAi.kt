package com.dragonking.android.entities.enemies.basicenemy

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Platform-aware, visibility-driven AI & two-handed sword combat controller for [BasicEnemy].
 *
 * Guarantees:
 * - No jumping, flying, or teleporting across ravines.
 * - Mutual visibility strictly gated by camera frustum + solid-tile line-of-sight.
 * - Full usage of all 13 extracted animations (`idle`, `walk`, `run`, `draw`, `slash1..3`,
 *   `recover`, `look`, `lowered`, `sheath`, `hit`, `death`) with speed-matched locomotion.
 */
object BasicEnemyAi {
    private const val PATROL_SPEED = 28f
    private const val CHASE_SPEED = 78f
    private const val SEARCH_SPEED = 42f
    private const val ACCEL_GROUND = 420f
    private const val DECEL_GROUND = 520f

    private const val MELEE_ATTACK_RANGE_X = 25f
    private const val MELEE_ATTACK_RANGE_Y = 22f
    private const val ATTACK_COOLDOWN = 0.65f
    private const val SEARCH_LOOK_DURATION = 2.4f
    private const val PATROL_EDGE_PAUSE = 0.7f
    private const val TURN_DEADBAND_PX = 6f

    private val SLASH_CYCLE = arrayOf("slash1", "slash2", "slash3")

    fun update(
        enemy: BasicEnemy,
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
        onHitPlayer: () -> Unit
    ) {
        if (enemy.hitFlashTimer > 0f) {
            enemy.hitFlashTimer = max(0f, enemy.hitFlashTimer - dt)
        }
        if (enemy.hitInvulnTimer > 0f) {
            enemy.hitInvulnTimer = max(0f, enemy.hitInvulnTimer - dt)
        }
        if (enemy.attackCooldownTimer > 0f) {
            enemy.attackCooldownTimer = max(0f, enemy.attackCooldownTimer - dt)
        }

        // 1. Dead state: finish death animation and permanently stay inactive
        if (!enemy.alive || enemy.aiState == BasicEnemyAiState.DEAD) {
            enemy.vx = 0f
            enemy.aiState = BasicEnemyAiState.DEAD
            if (enemy.animPlayer.clip.id != "death") {
                enemy.animPlayer.forcePlay("death")
            }
            enemy.animPlayer.update(dt)
            return
        }

        // 2. Compute safe walkable ground span on current platform (NO JUMPING!)
        val span = BasicEnemyPlatformNav.computeWalkableSpan(
            grid = grid,
            levelCols = levelCols,
            levelRows = levelRows,
            enemyX = enemy.x,
            enemyY = enemy.y,
            enemyWidth = enemy.width,
            enemyHeight = enemy.height
        )
        enemy.currentSpan = span

        // 3. Evaluate true mutual visibility (camera frustum + solid tile occlusion)
        val seesPlayer = BasicEnemyVisibility.canMutuallySeePlayer(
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
        )

        val enemyCenterX = enemy.x + enemy.width * 0.5f
        val enemyEyeY = enemy.y + 5f
        val dragonCenterX = dragonX + dragonWidth * 0.5f
        val dragonCenterY = dragonY + dragonHeight * 0.5f

        if (seesPlayer) {
            enemy.lastSeenPlayerX = dragonCenterX
            enemy.lastSeenPlayerY = dragonCenterY
            enemy.hasLastSeen = true
        }

        val samePlatform = if (seesPlayer) {
            BasicEnemyPlatformNav.isPlayerOnSameReachablePlatform(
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

        val dxToPlayer = dragonCenterX - enemyCenterX
        val dyToPlayer = dragonCenterY - (enemy.y + enemy.height * 0.5f)
        val inAttackRange = seesPlayer &&
            abs(dxToPlayer) <= MELEE_ATTACK_RANGE_X &&
            abs(dyToPlayer) <= MELEE_ATTACK_RANGE_Y &&
            (samePlatform || !dragonOnGround && abs(dxToPlayer) <= MELEE_ATTACK_RANGE_X && enemy.x in span.minX..span.maxX)

        // 4. State Transitions & Desired Velocity
        var targetVx = 0f
        var animSpeedScale = 1f

        when (enemy.aiState) {
            BasicEnemyAiState.HIT -> {
                targetVx = 0f
                enemy.animPlayer.play("hit")
                if (enemy.animPlayer.finished) {
                    enemy.aiState = if (seesPlayer) {
                        if (enemy.hasDrawnSword) BasicEnemyAiState.CHASE else BasicEnemyAiState.DRAW_SWORD
                    } else {
                        BasicEnemyAiState.SEARCH
                    }
                    enemy.stateTimer = SEARCH_LOOK_DURATION
                }
            }

            BasicEnemyAiState.IDLE,
            BasicEnemyAiState.PATROL -> {
                if (seesPlayer) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = BasicEnemyAiState.ALERT_LOOK
                    enemy.stateTimer = 0.14f
                    enemy.animPlayer.play("look")
                    targetVx = 0f
                } else {
                    enemy.hasDrawnSword = false
                    val pMin = max(span.minX, enemy.patrolMinX).coerceAtMost(span.maxX)
                    val pMax = min(span.maxX, enemy.patrolMaxX).coerceAtLeast(pMin)
                    if (pMax - pMin < 4f) {
                        enemy.aiState = BasicEnemyAiState.IDLE
                        enemy.animPlayer.play("idle")
                        targetVx = 0f
                    } else if (enemy.patrolPauseTimer > 0f) {
                        enemy.patrolPauseTimer -= dt
                        enemy.aiState = BasicEnemyAiState.IDLE
                        enemy.animPlayer.play("idle")
                        targetVx = 0f
                    } else {
                        enemy.aiState = BasicEnemyAiState.PATROL
                        if (enemy.x <= pMin + 0.5f && enemy.patrolDir < 0f) {
                            enemy.patrolDir = 1f
                            enemy.patrolPauseTimer = PATROL_EDGE_PAUSE
                        } else if (enemy.x >= pMax - 0.5f && enemy.patrolDir > 0f) {
                            enemy.patrolDir = -1f
                            enemy.patrolPauseTimer = PATROL_EDGE_PAUSE
                        }
                        if (enemy.patrolPauseTimer > 0f) {
                            enemy.aiState = BasicEnemyAiState.IDLE
                            enemy.animPlayer.play("idle")
                            targetVx = 0f
                        } else {
                            enemy.facingRight = enemy.patrolDir > 0f
                            targetVx = enemy.patrolDir * PATROL_SPEED
                            enemy.animPlayer.play("walk")
                            animSpeedScale = (abs(enemy.vx) / PATROL_SPEED).coerceIn(0.6f, 1.15f)
                        }
                    }
                }
            }

            BasicEnemyAiState.ALERT_LOOK -> {
                targetVx = 0f
                if (!seesPlayer) {
                    enemy.aiState = BasicEnemyAiState.SEARCH
                    enemy.stateTimer = SEARCH_LOOK_DURATION
                    enemy.animPlayer.play("look")
                } else {
                    faceToward(enemy, dxToPlayer)
                    enemy.stateTimer -= dt
                    enemy.animPlayer.play("look")
                    if (enemy.stateTimer <= 0f) {
                        if (enemy.hasDrawnSword) {
                            enemy.aiState = BasicEnemyAiState.CHASE
                        } else {
                            enemy.aiState = BasicEnemyAiState.DRAW_SWORD
                            enemy.animPlayer.play("draw", restartIfSame = true)
                        }
                    }
                }
            }

            BasicEnemyAiState.DRAW_SWORD -> {
                targetVx = 0f
                if (seesPlayer) {
                    faceToward(enemy, dxToPlayer)
                }
                enemy.animPlayer.play("draw")
                if (enemy.animPlayer.progress >= 0.38f) {
                    enemy.hasDrawnSword = true
                }
                if (enemy.animPlayer.finished) {
                    enemy.hasDrawnSword = true
                    enemy.aiState = if (!seesPlayer) {
                        BasicEnemyAiState.SEARCH.also { enemy.stateTimer = SEARCH_LOOK_DURATION }
                    } else if (inAttackRange && enemy.attackCooldownTimer <= 0f) {
                        startSlash(enemy, dxToPlayer)
                        BasicEnemyAiState.ATTACK_SLASH
                    } else if (samePlatform) {
                        BasicEnemyAiState.CHASE
                    } else {
                        BasicEnemyAiState.CHASE
                    }
                }
            }

            BasicEnemyAiState.CHASE -> {
                if (!seesPlayer) {
                    enemy.aiState = BasicEnemyAiState.SEARCH
                    enemy.stateTimer = SEARCH_LOOK_DURATION
                } else if (!enemy.hasDrawnSword) {
                    enemy.aiState = BasicEnemyAiState.DRAW_SWORD
                    enemy.animPlayer.play("draw", restartIfSame = true)
                } else if (inAttackRange && enemy.attackCooldownTimer <= 0f) {
                    startSlash(enemy, dxToPlayer)
                    enemy.aiState = BasicEnemyAiState.ATTACK_SLASH
                } else if (inAttackRange && enemy.attackCooldownTimer > 0f) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = BasicEnemyAiState.LOWERED_TRACK
                    enemy.animPlayer.play("lowered")
                    targetVx = 0f
                } else {
                    // Desired X is Player's center X clamped strictly inside safe walkable span
                    val desiredX = (dragonCenterX - enemy.width * 0.5f).coerceIn(span.minX, span.maxX)
                    val deltaToTargetX = desiredX - enemy.x

                    if (abs(deltaToTargetX) > 2.5f) {
                        val moveDir = sign(deltaToTargetX)
                        enemy.facingRight = moveDir > 0f
                        targetVx = moveDir * CHASE_SPEED
                        enemy.animPlayer.play("run")
                        animSpeedScale = (abs(enemy.vx) / CHASE_SPEED).coerceIn(0.65f, 1.2f)
                    } else {
                        // Reached safe platform edge or standing directly beneath airborne player
                        faceToward(enemy, dxToPlayer)
                        targetVx = 0f
                        enemy.aiState = if (!samePlatform) {
                            BasicEnemyAiState.WAIT_AT_EDGE
                        } else {
                            BasicEnemyAiState.LOWERED_TRACK
                        }
                        enemy.animPlayer.play("lowered")
                    }
                }
            }

            BasicEnemyAiState.WAIT_AT_EDGE,
            BasicEnemyAiState.LOWERED_TRACK -> {
                targetVx = 0f
                if (!seesPlayer) {
                    enemy.aiState = BasicEnemyAiState.SEARCH
                    enemy.stateTimer = SEARCH_LOOK_DURATION
                } else {
                    faceToward(enemy, dxToPlayer)
                    if (inAttackRange && enemy.attackCooldownTimer <= 0f) {
                        startSlash(enemy, dxToPlayer)
                        enemy.aiState = BasicEnemyAiState.ATTACK_SLASH
                    } else {
                        val desiredX = (dragonCenterX - enemy.width * 0.5f).coerceIn(span.minX, span.maxX)
                        if (samePlatform && abs(desiredX - enemy.x) > 4f && abs(dxToPlayer) > MELEE_ATTACK_RANGE_X) {
                            enemy.aiState = BasicEnemyAiState.CHASE
                            enemy.animPlayer.play("run")
                        } else if (!samePlatform && abs(desiredX - enemy.x) > 4f) {
                            // Player moved to opposite side of gap -> run across platform toward that edge
                            enemy.aiState = BasicEnemyAiState.CHASE
                            enemy.animPlayer.play("run")
                        } else {
                            enemy.animPlayer.play("lowered")
                        }
                    }
                }
            }

            BasicEnemyAiState.ATTACK_SLASH -> {
                targetVx = 0f
                val clip = enemy.animPlayer.clip
                val p = enemy.animPlayer.progress
                val strikeStart = if (clip.id == "slash3") 0.52f else 0.50f
                val strikeEnd = if (clip.id == "slash3") 0.80f else 0.76f

                if (!enemy.hasHitPlayerThisSwing && p in strikeStart..strikeEnd) {
                    if (checkSlashHitbox(enemy, dragonX, dragonY, dragonWidth, dragonHeight, dragonDead)) {
                        enemy.hasHitPlayerThisSwing = true
                        onHitPlayer()
                    }
                }

                if (enemy.animPlayer.finished) {
                    enemy.aiState = BasicEnemyAiState.ATTACK_RECOVER
                    enemy.attackCooldownTimer = ATTACK_COOLDOWN
                    enemy.animPlayer.play("recover", restartIfSame = true)
                }
            }

            BasicEnemyAiState.ATTACK_RECOVER -> {
                targetVx = 0f
                enemy.animPlayer.play("recover")
                if (enemy.animPlayer.finished) {
                    enemy.aiState = when {
                        !seesPlayer -> {
                            enemy.stateTimer = SEARCH_LOOK_DURATION
                            BasicEnemyAiState.SEARCH
                        }
                        inAttackRange -> BasicEnemyAiState.LOWERED_TRACK
                        else -> BasicEnemyAiState.CHASE
                    }
                }
            }

            BasicEnemyAiState.SEARCH -> {
                if (seesPlayer) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = if (enemy.hasDrawnSword) BasicEnemyAiState.CHASE else BasicEnemyAiState.DRAW_SWORD
                    if (!enemy.hasDrawnSword) enemy.animPlayer.play("draw", restartIfSame = true)
                } else {
                    val lastX = if (enemy.hasLastSeen) {
                        (enemy.lastSeenPlayerX - enemy.width * 0.5f).coerceIn(span.minX, span.maxX)
                    } else {
                        enemy.x
                    }
                    val deltaLast = lastX - enemy.x
                    if (abs(deltaLast) > 3f && enemy.stateTimer > SEARCH_LOOK_DURATION * 0.55f) {
                        val moveDir = sign(deltaLast)
                        enemy.facingRight = moveDir > 0f
                        targetVx = moveDir * SEARCH_SPEED
                        enemy.animPlayer.play("walk")
                        animSpeedScale = (abs(enemy.vx) / PATROL_SPEED).coerceIn(0.6f, 1.3f)
                    } else {
                        targetVx = 0f
                        enemy.stateTimer -= dt
                        enemy.animPlayer.play("look")
                        if (enemy.stateTimer <= 0f) {
                            if (enemy.hasDrawnSword) {
                                enemy.aiState = BasicEnemyAiState.RETURN_SHEATH
                                enemy.animPlayer.play("sheath", restartIfSame = true)
                            } else {
                                enemy.aiState = BasicEnemyAiState.PATROL
                            }
                        }
                    }
                }
            }

            BasicEnemyAiState.RETURN_SHEATH -> {
                targetVx = 0f
                if (seesPlayer && !enemy.animPlayer.clip.isLocked(enemy.animPlayer.progress)) {
                    faceToward(enemy, dxToPlayer)
                    enemy.aiState = BasicEnemyAiState.DRAW_SWORD
                    enemy.animPlayer.play("draw", restartIfSame = true)
                } else {
                    enemy.animPlayer.play("sheath")
                    if (enemy.animPlayer.progress >= 0.66f) {
                        enemy.hasDrawnSword = false
                    }
                    if (enemy.animPlayer.finished) {
                        enemy.hasDrawnSword = false
                        enemy.hasLastSeen = false
                        enemy.aiState = BasicEnemyAiState.PATROL
                        enemy.animPlayer.play("walk")
                    }
                }
            }

            BasicEnemyAiState.DEAD -> {
                targetVx = 0f
            }
        }

        // 5. Smooth horizontal acceleration / deceleration + strict platform edge clamping
        if (abs(targetVx) > 0.1f) {
            val deltaV = targetVx - enemy.vx
            val maxChange = ACCEL_GROUND * dt
            enemy.vx = if (abs(deltaV) <= maxChange) targetVx else enemy.vx + sign(deltaV) * maxChange
        } else {
            val maxDecel = DECEL_GROUND * dt
            enemy.vx = if (abs(enemy.vx) <= maxDecel) 0f else enemy.vx - sign(enemy.vx) * maxDecel
        }

        val nextX = (enemy.x + enemy.vx * dt).coerceIn(span.minX, span.maxX)
        if (nextX == span.minX && enemy.vx < 0f) enemy.vx = 0f
        if (nextX == span.maxX && enemy.vx > 0f) enemy.vx = 0f
        enemy.x = nextX

        // Snap feet cleanly onto floor row surface
        enemy.y = span.floorRow * GameConstants.TILE_SIZE.toFloat() - enemy.height

        // 6. Step Animation Player
        val pose = enemy.animPlayer.update(dt, animSpeedScale)

        // 7. Dynamic vertical/horizontal head tracking toward visible Player
        val targetHeadRx: Float
        if (seesPlayer && enemy.aiState in TRACKING_STATES) {
            val horiz = max(abs(dxToPlayer), 10f)
            val dyEye = dragonCenterY - enemyEyeY
            targetHeadRx = atan2(dyEye, horiz).coerceIn(-0.48f, 0.42f)
        } else {
            targetHeadRx = pose.headRx
        }
        enemy.trackedHeadRx += (targetHeadRx - enemy.trackedHeadRx) * min(1f, dt * 10f)
        if (seesPlayer && enemy.aiState in TRACKING_STATES) {
            pose.headRx = enemy.trackedHeadRx
        }
    }

    fun applyDamage(enemy: BasicEnemy, amount: Int, knockbackDir: Float): Boolean {
        if (!enemy.alive || enemy.aiState == BasicEnemyAiState.DEAD) return false
        if (enemy.hitInvulnTimer > 0f) return false

        enemy.hp = max(0, enemy.hp - amount)
        enemy.hitInvulnTimer = 0.30f
        enemy.hitFlashTimer = 0.18f

        if (enemy.hp <= 0) {
            enemy.alive = false
            enemy.vx = 0f
            enemy.aiState = BasicEnemyAiState.DEAD
            enemy.animPlayer.forcePlay("death")
            return true // killed
        }

        // Non-lethal hit reaction
        enemy.aiState = BasicEnemyAiState.HIT
        enemy.vx = knockbackDir * 42f
        val span = enemy.currentSpan
        if (span != null) {
            enemy.x = enemy.x.coerceIn(span.minX, span.maxX)
        }
        enemy.animPlayer.forcePlay("hit")
        return false
    }

    private fun startSlash(enemy: BasicEnemy, dxToPlayer: Float) {
        faceToward(enemy, dxToPlayer)
        val clipId = SLASH_CYCLE[enemy.slashComboIndex % SLASH_CYCLE.size]
        enemy.slashComboIndex++
        enemy.activeSlashId = clipId
        enemy.hasHitPlayerThisSwing = false
        enemy.hasDrawnSword = true
        enemy.animPlayer.forcePlay(clipId)
    }

    private fun faceToward(enemy: BasicEnemy, dx: Float) {
        if (abs(dx) >= TURN_DEADBAND_PX) {
            enemy.facingRight = dx > 0f
        }
    }

    private fun checkSlashHitbox(
        enemy: BasicEnemy,
        dragonX: Float,
        dragonY: Float,
        dragonWidth: Float,
        dragonHeight: Float,
        dragonDead: Boolean
    ): Boolean {
        if (dragonDead) return false
        val cx = enemy.x + enemy.width * 0.5f
        val reach = 26f
        val strikeLeft = if (enemy.facingRight) cx - 2f else cx - reach
        val strikeRight = if (enemy.facingRight) cx + reach else cx + 2f
        val strikeTop = enemy.y - 4f
        val strikeBottom = enemy.y + enemy.height + 2f

        return dragonX + dragonWidth > strikeLeft &&
            dragonX < strikeRight &&
            dragonY + dragonHeight > strikeTop &&
            dragonY < strikeBottom
    }

    private val TRACKING_STATES = setOf(
        BasicEnemyAiState.ALERT_LOOK,
        BasicEnemyAiState.DRAW_SWORD,
        BasicEnemyAiState.CHASE,
        BasicEnemyAiState.WAIT_AT_EDGE,
        BasicEnemyAiState.LOWERED_TRACK
    )
}
