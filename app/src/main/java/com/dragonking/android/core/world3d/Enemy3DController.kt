package com.dragonking.android.core.world3d

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.LevelSessionManager
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemyLifecycleState
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAiState
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyLifecycleState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Wraps existing [BasicEnemy] / [EliteEnemy] data & animation rigs with full 3D position/yaw
 * coordinates so Level 1 encounters reuse Dragon King's enemy models & combat logic seamlessly.
 */
class Enemy3DInstance(
    val id: Int,
    val isElite: Boolean,
    val encounterSection: Int,
    val spawnX: Float,
    val spawnY: Float,
    val spawnZ: Float,
    val patrolRadius: Float,
    val initialYawRad: Float,
    val basicModel: BasicEnemy? = null,
    val eliteModel: EliteEnemy? = null
) {
    var x: Float = spawnX
    var y: Float = spawnY
    var z: Float = spawnZ
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var yawRad: Float = initialYawRad

    var stateTimer: Float = 0f
    var attackCooldown: Float = 0f
    var didSwingHit: Boolean = false
    var aiState3D: Int = STATE_PATROL // 0=patrol, 1=chase, 2=windup, 3=swing, 4=recover, 5=hit, 6=dead
    var hitFlashTimer: Float = 0f
    var invulnTimer: Float = 0f
    var animTime: Float = 0f
    var permanentlyDead: Boolean = false
    var patrolDir: Float = 1f

    val hp: Int get() = if (isElite) (eliteModel?.hp ?: 0) else (basicModel?.hp ?: 0)
    val maxHp: Int get() = if (isElite) (eliteModel?.maxHp ?: 1) else (basicModel?.maxHp ?: 1)
    val isAlive: Boolean get() = !permanentlyDead && hp > 0
    val hitRadius: Float get() = if (isElite) 2.2f else 1.6f
    val height: Float get() = if (isElite) 5.2f else 4.0f
    val attackReach: Float get() = if (isElite) 5.6f else 4.3f
    val aggroRange: Float get() = if (isElite) 38f else 28f

    fun syncRig(dt: Float) {
        animTime += dt
        if (isElite && eliteModel != null) {
            eliteModel.x = x
            eliteModel.y = y
            eliteModel.hitFlashTimer = hitFlashTimer
            eliteModel.hitInvulnTimer = invulnTimer
            eliteModel.facingRight = sin(yawRad) >= 0f
            eliteModel.aiState = when {
                permanentlyDead -> EliteEnemyAiState.DEAD
                aiState3D == STATE_HIT -> EliteEnemyAiState.HIT
                aiState3D == STATE_WINDUP || aiState3D == STATE_SWING -> EliteEnemyAiState.ATTACK_SLASH
                aiState3D == STATE_CHASE -> EliteEnemyAiState.CHASE
                else -> EliteEnemyAiState.PATROL
            }
            val clipId = when {
                permanentlyDead -> "death"
                aiState3D == STATE_HIT -> "hit"
                aiState3D == STATE_WINDUP || aiState3D == STATE_SWING -> "slash1"
                hypot(vx, vz) > 1.5f -> if (aiState3D == STATE_CHASE) "run" else "walk"
                else -> "lowered"
            }
            if (eliteModel.animPlayer.clip.id != clipId) {
                if (clipId == "death" || clipId == "hit") {
                    eliteModel.animPlayer.forcePlay(clipId)
                } else {
                    eliteModel.animPlayer.play(clipId, restartIfSame = clipId == "slash1")
                }
            }
            eliteModel.animPlayer.update(dt)
        } else if (basicModel != null) {
            basicModel.x = x
            basicModel.y = y
            basicModel.hitFlashTimer = hitFlashTimer
            basicModel.hitInvulnTimer = invulnTimer
            basicModel.facingRight = sin(yawRad) >= 0f
            basicModel.aiState = when {
                permanentlyDead -> BasicEnemyAiState.DEAD
                aiState3D == STATE_HIT -> BasicEnemyAiState.HIT
                aiState3D == STATE_WINDUP || aiState3D == STATE_SWING -> BasicEnemyAiState.ATTACK_SLASH
                aiState3D == STATE_CHASE -> BasicEnemyAiState.CHASE
                else -> BasicEnemyAiState.PATROL
            }
            val clipId = when {
                permanentlyDead -> "death"
                aiState3D == STATE_HIT -> "hit"
                aiState3D == STATE_WINDUP || aiState3D == STATE_SWING -> "slash1"
                hypot(vx, vz) > 1.2f -> if (aiState3D == STATE_CHASE) "run" else "walk"
                else -> "lowered"
            }
            if (basicModel.animPlayer.clip.id != clipId) {
                if (clipId == "death" || clipId == "hit") {
                    basicModel.animPlayer.forcePlay(clipId)
                } else {
                    basicModel.animPlayer.play(clipId, restartIfSame = clipId == "slash1")
                }
            }
            basicModel.animPlayer.update(dt)
        }
    }

    fun resetFull() {
        x = spawnX
        y = spawnY
        z = spawnZ
        vx = 0f
        vy = 0f
        vz = 0f
        yawRad = initialYawRad
        stateTimer = 0f
        attackCooldown = 0f
        didSwingHit = false
        aiState3D = STATE_PATROL
        hitFlashTimer = 0f
        invulnTimer = 0f
        permanentlyDead = false
        patrolDir = 1f
        basicModel?.apply {
            hp = maxHp
            alive = true
            lifecycleState = EnemyLifecycleState.ALIVE
            aiState = BasicEnemyAiState.PATROL
            animPlayer.reset()
        }
        eliteModel?.apply {
            hp = maxHp
            alive = true
            lifecycleState = EliteEnemyLifecycleState.ALIVE
            aiState = EliteEnemyAiState.PATROL
            animPlayer.reset()
        }
        syncRig(0f)
    }

    fun relocateToHomeIfAlive() {
        if (permanentlyDead) return
        x = spawnX
        y = spawnY
        z = spawnZ
        vx = 0f
        vy = 0f
        vz = 0f
        aiState3D = STATE_PATROL
        stateTimer = 0f
        attackCooldown = 0.6f
        didSwingHit = false
    }

    companion object {
        const val STATE_PATROL = 0
        const val STATE_CHASE = 1
        const val STATE_WINDUP = 2
        const val STATE_SWING = 3
        const val STATE_RECOVER = 4
        const val STATE_HIT = 5
        const val STATE_DEAD = 6

        fun fromSpawn(spawn: Enemy3DSpawn): Enemy3DInstance {
            return if (spawn.isElite) {
                val cfg = EliteEnemyConfig(
                    maxHp = spawn.hpOverride ?: 18,
                    chaseSpeed = 12.2f,
                    lungeSpeed = 18.0f,
                    attackDamage = 1
                )
                val model = EliteEnemy(
                    id = spawn.id,
                    x = spawn.x,
                    y = spawn.y,
                    startX = spawn.x,
                    patrolMinX = spawn.x - spawn.patrolRadius,
                    patrolMaxX = spawn.x + spawn.patrolRadius,
                    facingRight = true,
                    hp = cfg.maxHp,
                    maxHp = cfg.maxHp,
                    config = cfg
                )
                Enemy3DInstance(
                    id = spawn.id,
                    isElite = true,
                    encounterSection = spawn.encounterSection,
                    spawnX = spawn.x,
                    spawnY = spawn.y,
                    spawnZ = spawn.z,
                    patrolRadius = spawn.patrolRadius,
                    initialYawRad = spawn.facingYawRad,
                    eliteModel = model
                )
            } else {
                val cfg = EnemyConfig.forArchetype(spawn.archetype).copy(
                    maxHp = spawn.hpOverride ?: when (spawn.archetype) {
                        BasicEnemyArchetype.BRUTE -> 6
                        BasicEnemyArchetype.SENTINEL -> 5
                        else -> 3
                    }
                )
                val model = BasicEnemy(
                    id = spawn.id,
                    x = spawn.x,
                    y = spawn.y,
                    startX = spawn.x,
                    patrolMinX = spawn.x - spawn.patrolRadius,
                    patrolMaxX = spawn.x + spawn.patrolRadius,
                    facingRight = true,
                    hp = cfg.maxHp,
                    maxHp = cfg.maxHp,
                    config = cfg,
                    isElite = false
                )
                Enemy3DInstance(
                    id = spawn.id,
                    isElite = false,
                    encounterSection = spawn.encounterSection,
                    spawnX = spawn.x,
                    spawnY = spawn.y,
                    spawnZ = spawn.z,
                    patrolRadius = spawn.patrolRadius,
                    initialYawRad = spawn.facingYawRad,
                    basicModel = model
                )
            }
        }
    }
}

class Enemy3DController {
    val instances = mutableListOf<Enemy3DInstance>()

    fun loadSpawns(spawns: List<Enemy3DSpawn>) {
        instances.clear()
        for (s in spawns) {
            instances.add(Enemy3DInstance.fromSpawn(s))
        }
    }

    fun resetAll() {
        for (i in instances.indices) instances[i].resetFull()
    }

    fun relocateAliveOnRespawn() {
        for (i in instances.indices) instances[i].relocateToHomeIfAlive()
    }

    fun aliveElite(): Enemy3DInstance? {
        for (i in instances.indices) {
            val e = instances[i]
            if (e.isElite && e.isAlive) return e
        }
        return null
    }

    fun hasAliveElite(): Boolean = aliveElite() != null

    fun stepAll(
        dt: Float,
        dragonX: Float,
        dragonY: Float,
        dragonZ: Float,
        dragonDead: Boolean,
        world: World3DLevel?,
        onHitPlayer: (fromX: Float, fromZ: Float, damage: Int) -> Unit
    ) {
        for (i in instances.indices) {
            val e = instances[i]
            if (e.hitFlashTimer > 0f) e.hitFlashTimer = max(0f, e.hitFlashTimer - dt)
            if (e.invulnTimer > 0f) e.invulnTimer = max(0f, e.invulnTimer - dt)
            if (e.attackCooldown > 0f) e.attackCooldown = max(0f, e.attackCooldown - dt)

            if (e.permanentlyDead) {
                e.vx = 0f; e.vz = 0f
                e.syncRig(dt)
                continue
            }

            val dx = dragonX - e.x
            val dy = dragonY - e.y
            val dz = dragonZ - e.z
            val distXZ = hypot(dx, dz)

            // Skip heavy AI ticks when far from player (>95m)
            if (distXZ > 95f && e.aiState3D == Enemy3DInstance.STATE_PATROL) {
                continue
            }

            val chaseSpeed = if (e.isElite) 12.2f else 8.6f
            val patrolSpeed = if (e.isElite) 4.2f else 3.6f

            when (e.aiState3D) {
                Enemy3DInstance.STATE_HIT -> {
                    e.stateTimer -= dt
                    e.vx *= 0.88f
                    e.vz *= 0.88f
                    if (e.stateTimer <= 0f) {
                        e.aiState3D = Enemy3DInstance.STATE_CHASE
                    }
                }
                Enemy3DInstance.STATE_WINDUP -> {
                    e.vx *= 0.80f
                    e.vz *= 0.80f
                    e.yawRad = atan2(dx, dz)
                    e.stateTimer -= dt
                    if (e.stateTimer <= 0f) {
                        e.aiState3D = Enemy3DInstance.STATE_SWING
                        e.stateTimer = if (e.isElite) 0.24f else 0.20f
                        e.didSwingHit = false
                        val lunge = if (e.isElite) 16f else 11f
                        e.vx = sin(e.yawRad) * lunge
                        e.vz = cos(e.yawRad) * lunge
                    }
                }
                Enemy3DInstance.STATE_SWING -> {
                    e.vx *= 0.90f
                    e.vz *= 0.90f
                    if (!dragonDead && !e.didSwingHit && distXZ <= e.attackReach && abs(dy) <= 3.6f) {
                        e.didSwingHit = true
                        onHitPlayer(e.x, e.z, 1)
                    }
                    e.stateTimer -= dt
                    if (e.stateTimer <= 0f) {
                        e.aiState3D = Enemy3DInstance.STATE_RECOVER
                        e.stateTimer = if (e.isElite) 0.42f else 0.55f
                        e.attackCooldown = if (e.isElite) 0.75f else 1.05f
                    }
                }
                Enemy3DInstance.STATE_RECOVER -> {
                    e.vx *= 0.85f
                    e.vz *= 0.85f
                    e.stateTimer -= dt
                    if (e.stateTimer <= 0f) {
                        e.aiState3D = Enemy3DInstance.STATE_CHASE
                    }
                }
                Enemy3DInstance.STATE_CHASE -> {
                    val homeDist = hypot(e.x - e.spawnX, e.z - e.spawnZ)
                    val maxLeash = if (e.isElite) 42f else 34f
                    if (dragonDead || distXZ > e.aggroRange * 1.35f || homeDist > maxLeash) {
                        e.aiState3D = Enemy3DInstance.STATE_PATROL
                    } else if (distXZ <= e.attackReach * 0.82f && abs(dy) <= 3.5f && e.attackCooldown <= 0f) {
                        e.aiState3D = Enemy3DInstance.STATE_WINDUP
                        e.stateTimer = if (e.isElite) 0.30f else 0.36f
                    } else {
                        val inv = 1f / distXZ.coerceAtLeast(0.01f)
                        val dirX = dx * inv
                        val dirZ = dz * inv
                        e.vx = dirX * chaseSpeed
                        e.vz = dirZ * chaseSpeed
                        e.yawRad = atan2(dirX, dirZ)
                    }
                }
                else -> { // PATROL
                    if (!dragonDead && distXZ <= e.aggroRange && abs(dy) <= 10f) {
                        e.aiState3D = Enemy3DInstance.STATE_CHASE
                    } else {
                        val targetOffset = e.patrolDir * e.patrolRadius
                        val targetX = e.spawnX + targetOffset
                        val deltaX = targetX - e.x
                        if (abs(deltaX) < 1.0f) {
                            e.patrolDir = -e.patrolDir
                        }
                        val signX = if (deltaX >= 0f) 1f else -1f
                        e.vx = signX * patrolSpeed
                        e.vz = (e.spawnZ - e.z).coerceIn(-1f, 1f) * patrolSpeed * 0.5f
                        e.yawRad = atan2(e.vx, e.vz.takeIf { abs(it) > 0.05f } ?: 0.05f)
                    }
                }
            }

            // Integrate XZ + keep within home arena & snap to floor height
            val nextX = e.x + e.vx * dt
            val nextZ = e.z + e.vz * dt
            if (world == null) {
                e.x = nextX
                e.z = nextZ
                e.y = max(0f, e.y)
            } else {
                // Keep patrol/chase over solid walkable ground near spawn Y
                val supportY = findWalkableFloorY(world, nextX, nextZ, e.y + 1.8f)
                if (supportY > world.pitY + 4f && abs(supportY - e.spawnY) <= 8f) {
                    e.x = nextX
                    e.z = nextZ
                    e.y = supportY
                } else {
                    e.vx = -e.vx * 0.5f
                    e.vz = -e.vz * 0.5f
                    e.patrolDir = -e.patrolDir
                }
            }

            e.syncRig(dt)
        }
    }

    fun applyDamage(
        enemy: Enemy3DInstance,
        damage: Int,
        knockFromX: Float,
        knockFromZ: Float,
        knockMult: Float,
        bypassInvuln: Boolean,
        session: LevelSessionManager,
        onDefeatedBurst: (Float, Float, Float) -> Unit
    ): Boolean {
        if (enemy.permanentlyDead) return false
        if (!bypassInvuln && enemy.invulnTimer > 0f) return false

        val dmg = damage.coerceAtLeast(1)
        val newHp: Int
        if (enemy.isElite && enemy.eliteModel != null) {
            newHp = (enemy.eliteModel.hp - dmg).coerceAtLeast(0)
            enemy.eliteModel.hp = newHp
        } else if (enemy.basicModel != null) {
            newHp = (enemy.basicModel.hp - dmg).coerceAtLeast(0)
            enemy.basicModel.hp = newHp
        } else {
            return false
        }

        enemy.hitFlashTimer = 0.16f
        enemy.invulnTimer = if (bypassInvuln) 0.08f else GameConstants.NORMAL_FIRE_HIT_INTERVAL
        val dx = enemy.x - knockFromX
        val dz = enemy.z - knockFromZ
        val d = hypot(dx, dz).coerceAtLeast(0.01f)
        enemy.vx = (dx / d) * 10f * knockMult
        enemy.vz = (dz / d) * 10f * knockMult

        if (newHp <= 0) {
            enemy.permanentlyDead = true
            enemy.aiState3D = Enemy3DInstance.STATE_DEAD
            enemy.vx = 0f
            enemy.vz = 0f
            enemy.basicModel?.apply {
                alive = false
                lifecycleState = EnemyLifecycleState.DEAD
                aiState = BasicEnemyAiState.DEAD
            }
            enemy.eliteModel?.apply {
                alive = false
                lifecycleState = EliteEnemyLifecycleState.DEAD
                aiState = EliteEnemyAiState.DEAD
            }
            session.emit(GameplayEvent.EnemyDefeated(enemy.id))
            if (enemy.isElite) {
                session.emit(GameplayEvent.EliteDefeated(enemy.id))
            }
            onDefeatedBurst(enemy.x, enemy.y + 2.2f, enemy.z)
        } else {
            enemy.aiState3D = Enemy3DInstance.STATE_HIT
            enemy.stateTimer = 0.22f
        }
        return true
    }

    private fun findWalkableFloorY(world: World3DLevel, qx: Float, qz: Float, maxTopY: Float): Float {
        var best = Float.NEGATIVE_INFINITY
        world.forEachChunkNearZ(qz - 8f, qz + 8f) { chunk ->
            for (i in chunk.solids.indices) {
                val b = chunk.solids[i]
                if (!b.decorativeOnly && b.containsXZ(qx, qz, 0.2f) && b.maxY <= maxTopY && b.maxY > best) {
                    best = b.maxY
                }
            }
            for (i in chunk.ramps.indices) {
                val rp = chunk.ramps[i]
                if (rp.containsXZ(qx, qz, 0.2f)) {
                    val sy = rp.surfaceYAt(qz)
                    if (sy <= maxTopY + 0.5f && sy > best) best = sy
                }
            }
        }
        return best
    }
}
