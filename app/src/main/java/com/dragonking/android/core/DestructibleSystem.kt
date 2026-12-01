package com.dragonking.android.core

import com.dragonking.android.settings.GraphicsQuality
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

enum class DestructibleMaterial {
    WOOD,
    STONE,
    METAL,
    ABYSSAL_CRYSTAL
}

enum class DestructionStage {
    INTACT,
    DAMAGED,
    CRACKED,
    BREAKING,
    DESTROYED
}

/**
 * Reusable multi-stage destructible platform, wall, pillar, or environmental barrier.
 * Transitions deterministically across INTACT -> DAMAGED -> CRACKED -> BREAKING -> DESTROYED.
 * Solid collision disables immediately upon BREAKING/DESTROYED so neither player nor boss
 * can stand on broken geometry.
 */
data class DestructibleObject(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val material: DestructibleMaterial,
    val maxIntegrity: Float,
    val isFloatingPlatform: Boolean = false,
    val blocksBossRoute: Boolean = false,
    val canHurtOnFall: Boolean = false,
    val breakableByFlame: Boolean = true,
    val minImpactForce: Float = 0f,
    val breakingDurationSec: Float = 0.24f
) {
    var integrity: Float = maxIntegrity
    var stage: DestructionStage = DestructionStage.INTACT
    var breakingTimer: Float = 0f
    var shakeTimer: Float = 0f
    var shakeAmp: Float = 0f
    var hitFlashTimer: Float = 0f

    val isSolid: Boolean
        get() = stage != DestructionStage.BREAKING && stage != DestructionStage.DESTROYED

    val isDestroyed: Boolean
        get() = stage == DestructionStage.DESTROYED

    val isVisible: Boolean
        get() = stage != DestructionStage.DESTROYED

    val damageRatio: Float
        get() = if (maxIntegrity <= 0f) 1f else (1f - (integrity / maxIntegrity)).coerceIn(0f, 1f)

    fun reset() {
        integrity = maxIntegrity
        stage = DestructionStage.INTACT
        breakingTimer = 0f
        shakeTimer = 0f
        shakeAmp = 0f
        hitFlashTimer = 0f
    }

    /**
     * Applies damage from VORAK impacts, flame breath, or triggered traps.
     * Returns true if this call newly transitioned the object into [DestructionStage.BREAKING].
     */
    fun applyDamage(amount: Float, force: Float = amount, shakeStrength: Float = 0.16f): Boolean {
        if (stage == DestructionStage.BREAKING || stage == DestructionStage.DESTROYED) return false
        if (force < minImpactForce && amount < maxIntegrity * 0.85f) {
            shakeTimer = max(shakeTimer, shakeStrength * 0.45f)
            shakeAmp = max(shakeAmp, 0.7f)
            hitFlashTimer = 0.08f
            return false
        }

        val previousStage = stage
        integrity = max(0f, integrity - max(0f, amount))
        hitFlashTimer = 0.12f
        shakeTimer = max(shakeTimer, shakeStrength)
        shakeAmp = max(shakeAmp, 1.4f)

        val ratio = if (maxIntegrity <= 0f) 0f else integrity / maxIntegrity
        stage = when {
            ratio <= 0f -> {
                breakingTimer = breakingDurationSec
                DestructionStage.BREAKING
            }
            ratio <= 0.36f -> DestructionStage.CRACKED
            ratio <= 0.74f -> DestructionStage.DAMAGED
            else -> DestructionStage.INTACT
        }
        return previousStage != DestructionStage.BREAKING && stage == DestructionStage.BREAKING
    }

    fun step(dt: Float): Boolean {
        if (hitFlashTimer > 0f) hitFlashTimer = max(0f, hitFlashTimer - dt)
        if (shakeTimer > 0f) {
            shakeTimer = max(0f, shakeTimer - dt)
            if (shakeTimer <= 0f) shakeAmp = 0f
        }
        if (stage == DestructionStage.BREAKING) {
            breakingTimer = max(0f, breakingTimer - dt)
            if (breakingTimer <= 0f) {
                stage = DestructionStage.DESTROYED
                return true
            }
        }
        return false
    }
}

data class DebrisFragment(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var prevX: Float = 0f,
    var prevY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var size: Float = 4f,
    var angle: Float = 0f,
    var angularVel: Float = 0f,
    var material: DestructibleMaterial = DestructibleMaterial.STONE,
    var life: Float = 0f,
    var maxLife: Float = 2.4f,
    var suspended: Boolean = false,
    var canHurtPlayer: Boolean = false,
    var baseAnchorX: Float = 0f,
    var baseAnchorY: Float = 0f,
    var hoverPhase: Float = 0f
) {
    val alpha: Float
        get() {
            val rem = (maxLife - life)
            return if (suspended) 1f else (rem / 0.45f).coerceIn(0f, 1f)
        }
}

/**
 * Fixed-size pooled debris simulation — zero per-frame allocations.
 */
class DebrisFragmentPool(val capacity: Int = 96) {
    val items = Array(capacity) { DebrisFragment() }

    fun clear() {
        for (i in items.indices) items[i].active = false
    }

    fun spawn(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        size: Float,
        angularVel: Float,
        material: DestructibleMaterial,
        maxLife: Float = 2.2f,
        suspended: Boolean = false,
        canHurtPlayer: Boolean = false,
        quality: GraphicsQuality = GraphicsQuality.HD
    ) {
        val activeCap = qualityCap(quality)
        var currentActive = 0
        var freeSlot: DebrisFragment? = null
        var oldestDynamic: DebrisFragment? = null
        var oldestLife = -1f
        for (i in items.indices) {
            val f = items[i]
            if (f.active) {
                currentActive++
                if (!f.suspended && f.life > oldestLife) {
                    oldestLife = f.life
                    oldestDynamic = f
                }
            } else if (freeSlot == null) {
                freeSlot = f
            }
        }

        val target = if (currentActive < activeCap && freeSlot != null) {
            freeSlot
        } else if (oldestDynamic != null) {
            oldestDynamic
        } else {
            return
        }

        target.active = true
        target.x = x
        target.y = y
        target.prevX = x
        target.prevY = y
        target.vx = vx
        target.vy = vy
        target.size = size
        target.angle = 0f
        target.angularVel = angularVel
        target.material = material
        target.life = 0f
        target.maxLife = maxLife
        target.suspended = suspended
        target.canHurtPlayer = canHurtPlayer
        target.baseAnchorX = x
        target.baseAnchorY = y
        target.hoverPhase = (x * 0.13f + y * 0.07f)
    }

    fun snapshotRenderPositions() {
        for (i in items.indices) {
            val f = items[i]
            if (f.active) {
                f.prevX = f.x
                f.prevY = f.y
            }
        }
    }

    fun step(
        dt: Float,
        animTime: Float,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        windForceX: Float,
        windForceY: Float,
        dragonX: Float,
        dragonY: Float,
        onFallingFragmentHitPlayer: () -> Unit
    ) {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val dLeft = dragonX + 2f
        val dRight = dragonX + GameConstants.DRAGON_WIDTH - 2f
        val dTop = dragonY + 2f
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT - 1f

        for (i in items.indices) {
            val f = items[i]
            if (!f.active) continue

            if (!f.suspended) {
                f.life += dt
                if (f.life >= f.maxLife) {
                    f.active = false
                    continue
                }
                f.vx += windForceX * 0.38f * dt
                f.vy += (280f + windForceY * 0.2f) * dt
                f.x += f.vx * dt
                f.y += f.vy * dt
                f.angle += f.angularVel * dt

                val col = (f.x / ts).toInt()
                val row = ((f.y + f.size * 0.5f) / ts).toInt()
                if (row in 0 until levelRows && col in 0 until levelCols && grid[row][col].solid) {
                    if (f.vy > 45f) {
                        f.y = row * ts - f.size * 0.5f
                        f.vy = -f.vy * 0.28f
                        f.vx *= 0.68f
                        f.angularVel *= 0.65f
                        f.canHurtPlayer = false
                    } else {
                        f.vy = 0f
                        f.vx *= 0.85f
                        f.angularVel = 0f
                        f.canHurtPlayer = false
                    }
                }

                if (f.canHurtPlayer && f.vy > 35f &&
                    f.x + f.size > dLeft && f.x - f.size < dRight &&
                    f.y + f.size > dTop && f.y - f.size < dBottom
                ) {
                    f.canHurtPlayer = false
                    onFallingFragmentHitPlayer()
                }
            } else {
                // Suspended ambient abyssal fragments drift slightly and react when knocked by waves
                val hoverY = f.baseAnchorY + kotlin.math.sin(animTime * 1.9f + f.hoverPhase) * 3.5f
                f.vx += ((f.baseAnchorX - f.x) * 2.1f + windForceX * 0.18f) * dt
                f.vy += ((hoverY - f.y) * 2.4f) * dt
                f.vx *= 0.94f
                f.vy *= 0.94f
                f.x += f.vx * dt
                f.y += f.vy * dt
                f.angle += f.angularVel * dt
            }
        }
    }

    fun applyImpulseWave(cx: Float, cy: Float, radius: Float, force: Float) {
        val rSq = radius * radius
        for (i in items.indices) {
            val f = items[i]
            if (!f.active) continue
            val dx = f.x - cx
            val dy = f.y - cy
            val distSq = dx * dx + dy * dy
            if (distSq <= rSq && distSq > 0.01f) {
                val dist = sqrt(distSq)
                val falloff = 1f - (dist / radius)
                f.vx += (dx / dist) * force * falloff
                f.vy += ((dy / dist) - 0.5f) * force * falloff
                f.angularVel += (if (dx >= 0f) 4f else -4f) * falloff
            }
        }
    }

    private fun qualityCap(quality: GraphicsQuality): Int = when (quality) {
        GraphicsQuality.SMOOTH -> 24
        GraphicsQuality.STANDARD -> 36
        GraphicsQuality.HD -> 50
        GraphicsQuality.FULL_HD -> 64
        GraphicsQuality.HDR -> 78
        GraphicsQuality.ULTRA_HDR -> 88
        GraphicsQuality.EXTREME -> capacity
    }
}

data class GroundCrackDecal(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var width: Float = 24f,
    var severity: Float = 1f,
    var life: Float = 0f,
    var maxLife: Float = 14f,
    var seed: Int = 0
)

class GroundCrackPool(val capacity: Int = 32) {
    val items = Array(capacity) { GroundCrackDecal() }
    private var nextSlot = 0

    fun clear() {
        for (i in items.indices) items[i].active = false
        nextSlot = 0
    }

    fun spawn(x: Float, y: Float, width: Float, severity: Float, seed: Int) {
        val slot = items[nextSlot]
        nextSlot = (nextSlot + 1) % capacity
        slot.active = true
        slot.x = x
        slot.y = y
        slot.width = width
        slot.severity = severity.coerceIn(0.4f, 2f)
        slot.life = 0f
        slot.maxLife = 14f
        slot.seed = seed
    }

    fun step(dt: Float) {
        for (i in items.indices) {
            val c = items[i]
            if (!c.active) continue
            c.life += dt
            if (c.life >= c.maxLife) {
                c.active = false
            }
        }
    }
}

/**
 * Coordinates multi-stage environmental damage waves, debris bursts, ground crack decals,
 * camera shake, and rumble audio whenever VORAK strikes, lands, charges, or transforms.
 */
object EnvironmentalReactionManager {
    private val rng = Random(104729)

    fun triggerImpactWave(
        impactX: Float,
        impactY: Float,
        radius: Float,
        destructionForce: Float,
        phaseMultiplier: Float,
        bossPhase: Int,
        allowCracks: Boolean,
        quality: GraphicsQuality,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        destructibles: List<DestructibleObject>,
        fragmentPool: DebrisFragmentPool,
        crackPool: GroundCrackPool,
        shakeStrength: Float,
        onCameraShake: (Float) -> Unit,
        onBurst: (Float, Float, ParticleKind, Int) -> Unit,
        onObjectDamaged: (DestructibleObject) -> Unit,
        onObjectDestroyed: (DestructibleObject) -> Unit,
        onRumble: (Float) -> Unit
    ) {
        val scaledRadius = radius * (1f + (bossPhase - 1) * 0.16f)
        val scaledForce = destructionForce * phaseMultiplier
        onCameraShake(shakeStrength * (1f + (bossPhase - 1) * 0.14f))
        onRumble(scaledForce)
        onBurst(impactX, impactY, ParticleKind.WOOD_ASH, (6 + bossPhase * 3).coerceAtMost(16))

        fragmentPool.applyImpulseWave(impactX, impactY, scaledRadius * 1.35f, 110f * phaseMultiplier)

        if (allowCracks) {
            val ts = GameConstants.TILE_SIZE.toFloat()
            val col = (impactX / ts).toInt().coerceIn(0, levelCols - 1)
            val startRow = (impactY / ts).toInt().coerceIn(0, levelRows - 1)
            for (r in startRow until min(levelRows, startRow + 4)) {
                if (grid[r][col].solid) {
                    crackPool.spawn(
                        x = impactX,
                        y = r * ts,
                        width = (22f + bossPhase * 7f).coerceAtMost(48f),
                        severity = 0.8f + bossPhase * 0.35f,
                        seed = rng.nextInt()
                    )
                    break
                }
            }
        }

        val rSq = scaledRadius * scaledRadius
        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isVisible || obj.isDestroyed) continue
            val cx = obj.x + obj.width * 0.5f
            val cy = obj.y + obj.height * 0.5f
            val dx = cx - impactX
            val dy = cy - impactY
            val distSq = dx * dx + dy * dy
            if (distSq > rSq) continue

            val dist = sqrt(distSq)
            val falloff = (1f - (dist / scaledRadius) * 0.65f).coerceIn(0.3f, 1f)
            val dmg = scaledForce * falloff
            val prevStage = obj.stage
            val startedBreaking = obj.applyDamage(dmg, force = scaledForce, shakeStrength = 0.2f)
            if (obj.stage != prevStage) {
                onObjectDamaged(obj)
                spawnFragmentsForObject(obj, count = 3 + bossPhase, fragmentPool = fragmentPool, quality = quality)
            }
            if (startedBreaking) {
                onObjectDestroyed(obj)
                spawnFragmentsForObject(
                    obj = obj,
                    count = 6 + bossPhase * 2,
                    fragmentPool = fragmentPool,
                    quality = quality,
                    impulseX = if (abs(dx) < 2f) 0f else (dx / max(1f, dist)) * 65f
                )
            }
        }
    }

    fun spawnFragmentsForObject(
        obj: DestructibleObject,
        count: Int,
        fragmentPool: DebrisFragmentPool,
        quality: GraphicsQuality,
        impulseX: Float = 0f
    ) {
        val cx = obj.x + obj.width * 0.5f
        val cy = obj.y + obj.height * 0.5f
        for (i in 0 until count) {
            val fx = obj.x + rng.nextFloat() * obj.width
            val fy = obj.y + rng.nextFloat() * obj.height
            val vx = impulseX + (fx - cx) * 2.2f + (rng.nextFloat() - 0.5f) * 85f
            val vy = -55f - rng.nextFloat() * 95f
            val size = when (obj.material) {
                DestructibleMaterial.WOOD -> 3f + rng.nextFloat() * 2.5f
                DestructibleMaterial.STONE -> 3.5f + rng.nextFloat() * 3.5f
                DestructibleMaterial.METAL -> 2.5f + rng.nextFloat() * 2.5f
                DestructibleMaterial.ABYSSAL_CRYSTAL -> 2.8f + rng.nextFloat() * 3.2f
            }
            fragmentPool.spawn(
                x = fx,
                y = fy,
                vx = vx,
                vy = vy,
                size = size,
                angularVel = (rng.nextFloat() - 0.5f) * 11f,
                material = obj.material,
                maxLife = 1.8f + rng.nextFloat() * 1.1f,
                suspended = false,
                canHurtPlayer = obj.canHurtOnFall && obj.y < cy + 8f && rng.nextFloat() < 0.35f,
                quality = quality
            )
        }
    }
}
