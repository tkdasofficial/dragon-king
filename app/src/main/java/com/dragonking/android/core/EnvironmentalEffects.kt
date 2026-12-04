package com.dragonking.android.core

import com.dragonking.android.settings.GraphicsQuality
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class DebrisFragment(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var prevX: Float = 0f,
    var prevY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var size: Float = 3f,
    var angle: Float = 0f,
    var angularVel: Float = 0f,
    var material: DestructibleMaterial = DestructibleMaterial.STONE,
    var life: Float = 0f,
    var maxLife: Float = 1.6f,
    var alpha: Float = 1f,
    var suspended: Boolean = false,
    var canHurtPlayer: Boolean = false
)

class DebrisFragmentPool(capacity: Int = 96) {
    val items = Array(capacity) { DebrisFragment() }
    private var writeIdx = 0

    fun clear() {
        for (f in items) f.active = false
        writeIdx = 0
    }

    fun snapshotRenderPositions() {
        for (f in items) {
            if (!f.active) continue
            f.prevX = f.x
            f.prevY = f.y
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun spawn(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        size: Float,
        angularVel: Float,
        material: DestructibleMaterial,
        maxLife: Float,
        suspended: Boolean,
        canHurtPlayer: Boolean,
        quality: GraphicsQuality
    ) {
        var slot: DebrisFragment? = null
        for (i in items.indices) {
            if (!items[i].active) {
                slot = items[i]
                break
            }
        }
        if (slot == null) {
            slot = items[writeIdx]
            writeIdx = (writeIdx + 1) % items.size
        }
        slot.active = true
        slot.x = x
        slot.y = y
        slot.prevX = x
        slot.prevY = y
        slot.vx = vx
        slot.vy = vy
        slot.size = size
        slot.angle = 0f
        slot.angularVel = angularVel
        slot.material = material
        slot.life = 0f
        slot.maxLife = maxLife
        slot.alpha = 1f
        slot.suspended = suspended
        slot.canHurtPlayer = canHurtPlayer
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
        for (f in items) {
            if (!f.active) continue
            if (f.suspended) {
                f.angle += f.angularVel * dt
                f.y += sin(animTime * 2.2f + f.x * 0.1f) * 3.5f * dt
                continue
            }

            f.life += dt
            if (f.life >= f.maxLife) {
                f.active = false
                continue
            }

            f.vx += windForceX * 0.12f * dt
            f.vy += (280f + windForceY * 0.12f) * dt
            f.x += f.vx * dt
            f.y += f.vy * dt
            f.angle += f.angularVel * dt
            f.alpha = (1f - (f.life / f.maxLife)).coerceIn(0f, 1f)

            val col = (f.x / ts).toInt()
            val row = (f.y / ts).toInt()
            if (row in 0 until levelRows && col in 0 until levelCols && grid[row][col].solid) {
                f.vy = -abs(f.vy) * 0.35f
                f.vx *= 0.6f
                f.canHurtPlayer = false
            }

            if (f.canHurtPlayer && f.vy > 10f) {
                if (f.x + f.size > dragonX && f.x - f.size < dragonX + GameConstants.DRAGON_WIDTH &&
                    f.y + f.size > dragonY && f.y - f.size < dragonY + GameConstants.DRAGON_HEIGHT
                ) {
                    f.canHurtPlayer = false
                    onFallingFragmentHitPlayer()
                }
            }
        }
    }
}

data class GroundCrack(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var width: Float = 24f,
    var severity: Float = 1f,
    var life: Float = 0f,
    var maxLife: Float = 6f
)

class GroundCrackPool(capacity: Int = 24) {
    val items = Array(capacity) { GroundCrack() }
    private var writeIdx = 0

    fun clear() {
        for (c in items) c.active = false
        writeIdx = 0
    }

    fun spawn(x: Float, y: Float, width: Float, severity: Float, maxLife: Float = 6f) {
        val slot = items.firstOrNull { !it.active } ?: items[writeIdx].also {
            writeIdx = (writeIdx + 1) % items.size
        }
        slot.active = true
        slot.x = x
        slot.y = y
        slot.width = width
        slot.severity = severity
        slot.life = 0f
        slot.maxLife = maxLife
    }

    fun step(dt: Float) {
        for (c in items) {
            if (!c.active) continue
            c.life += dt
            if (c.life >= c.maxLife) {
                c.active = false
            }
        }
    }
}

enum class AtmosphereParticleKind {
    WIND_STREAK,
    STORM_RAIN,
    BUBBLE,
    ASH,
    SPORE,
    DUST
}

data class AtmosphereParticle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var size: Float = 2f,
    var life: Float = 0f,
    var maxLife: Float = 1.5f,
    var kind: AtmosphereParticleKind = AtmosphereParticleKind.DUST
)

class AtmosphericParticlePool(capacity: Int = 72) {
    val items = Array(capacity) { AtmosphereParticle() }
    var lightningFlashAlpha: Float = 0f
        private set
    private var spawnAccum = 0f
    private var lightningTimer = 5f
    private val rng = Random(1337)

    fun reset() {
        for (p in items) p.active = false
        lightningFlashAlpha = 0f
        spawnAccum = 0f
        lightningTimer = 5f
    }

    fun step(
        dt: Float,
        cameraX: Float,
        cameraY: Float,
        virtualWidth: Int,
        virtualHeight: Int,
        windZones: List<WindZone>,
        waterZones: List<WaterZone>,
        quality: GraphicsQuality,
        isAbyssBiome: Boolean
    ) {
        if (lightningFlashAlpha > 0f) {
            lightningFlashAlpha = max(0f, lightningFlashAlpha - dt * 2.8f)
        }
        if (isAbyssBiome) {
            lightningTimer -= dt
            if (lightningTimer <= 0f) {
                lightningTimer = 6f + rng.nextFloat() * 7f
                lightningFlashAlpha = 0.45f
            }
        }

        for (p in items) {
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
        }

        val spawnInterval = when {
            quality.ordinal >= GraphicsQuality.ULTRA_HDR.ordinal -> 0.045f
            quality.ordinal >= GraphicsQuality.HD.ordinal -> 0.075f
            else -> 0.14f
        }
        spawnAccum += dt
        while (spawnAccum >= spawnInterval) {
            spawnAccum -= spawnInterval
            val slot = items.firstOrNull { !it.active } ?: break
            val sx = cameraX + rng.nextFloat() * virtualWidth
            val sy = cameraY + rng.nextFloat() * virtualHeight
            val inWater = waterZones.any { it.containsCenter(sx, sy) }
            val activeWind = windZones.firstOrNull { it.isActive && it.containsCenter(sx, sy) }

            slot.active = true
            slot.x = sx
            slot.y = sy
            slot.life = 0f
            when {
                inWater -> {
                    slot.kind = AtmosphereParticleKind.BUBBLE
                    slot.vx = (rng.nextFloat() - 0.5f) * 8f
                    slot.vy = -18f - rng.nextFloat() * 16f
                    slot.size = 1.6f
                    slot.maxLife = 1.1f
                }
                activeWind != null -> {
                    slot.kind = if (activeWind.isStorm) AtmosphereParticleKind.STORM_RAIN else AtmosphereParticleKind.WIND_STREAK
                    slot.vx = activeWind.forceX * 0.9f + 40f
                    slot.vy = if (activeWind.isStorm) 140f else activeWind.forceY * 0.5f
                    slot.size = 2f
                    slot.maxLife = 0.65f
                }
                isAbyssBiome -> {
                    slot.kind = AtmosphereParticleKind.ASH
                    slot.vx = -12f + rng.nextFloat() * 24f
                    slot.vy = 10f + rng.nextFloat() * 14f
                    slot.size = 1.8f
                    slot.maxLife = 1.8f
                }
                else -> {
                    slot.kind = AtmosphereParticleKind.DUST
                    slot.vx = -6f + rng.nextFloat() * 12f
                    slot.vy = -4f + rng.nextFloat() * 8f
                    slot.size = 1.4f
                    slot.maxLife = 2.0f
                }
            }
        }
    }
}

object EnvironmentalReactionManager {
    private val rng = Random(9001)

    fun spawnFragmentsForObject(
        obj: DestructibleObject,
        count: Int,
        fragmentPool: DebrisFragmentPool,
        quality: GraphicsQuality
    ) {
        val cx = obj.x + obj.width * 0.5f
        val cy = obj.y + obj.height * 0.5f
        for (i in 0 until count) {
            val angle = (i.toFloat() / max(1, count)) * 3.14159f + rng.nextFloat() * 0.5f
            fragmentPool.spawn(
                x = cx + (rng.nextFloat() - 0.5f) * obj.width * 0.5f,
                y = cy + (rng.nextFloat() - 0.5f) * obj.height * 0.4f,
                vx = cos(angle) * (45f + rng.nextFloat() * 55f),
                vy = -50f - rng.nextFloat() * 65f,
                size = 2.5f + rng.nextFloat() * 1.8f,
                angularVel = (rng.nextFloat() - 0.5f) * 8f,
                material = obj.material,
                maxLife = 1.4f,
                suspended = false,
                canHurtPlayer = obj.canHurtOnFall,
                quality = quality
            )
        }
    }

    @Suppress("UNUSED_PARAMETER")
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
        onCameraShake(shakeStrength)
        onRumble(shakeStrength)
        onBurst(impactX, impactY - 4f, ParticleKind.WOOD_ASH, 10)

        if (allowCracks) {
            crackPool.spawn(
                x = impactX,
                y = impactY - 1f,
                width = min(48f, radius * 0.65f),
                severity = 0.8f + bossPhase * 0.3f
            )
        }

        val force = destructionForce * phaseMultiplier
        for (obj in destructibles) {
            if (!obj.isSolid) continue
            val cx = obj.x + obj.width * 0.5f
            val cy = obj.y + obj.height * 0.5f
            val dx = cx - impactX
            val dy = cy - impactY
            val dist = sqrt(dx * dx + dy * dy)
            if (dist <= radius) {
                val prevStage = obj.stage
                val dmg = (2.2f * force * (1f - (dist / max(1f, radius)) * 0.45f)).coerceAtLeast(1f)
                val destroyed = obj.applyDamage(dmg, force = force, shakeStrength = shakeStrength)
                if (obj.stage != prevStage) {
                    onObjectDamaged(obj)
                    spawnFragmentsForObject(obj, count = 4, fragmentPool = fragmentPool, quality = quality)
                }
                if (destroyed) {
                    onObjectDestroyed(obj)
                }
            }
        }
    }
}
