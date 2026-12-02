package com.dragonking.android.core

import com.dragonking.android.settings.GraphicsQuality
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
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
    var maxLife: Float = 1.2f,
    var alpha: Float = 1f,
    var suspended: Boolean = false,
    var canHurtPlayer: Boolean = false
)

class DebrisFragmentPool(capacity: Int = 96) {
    val items: Array<DebrisFragment> = Array(capacity) { DebrisFragment() }

    fun spawn(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        size: Float = 3f,
        angularVel: Float = 3f,
        material: DestructibleMaterial = DestructibleMaterial.STONE,
        maxLife: Float = 1.2f,
        suspended: Boolean = false,
        canHurtPlayer: Boolean = false,
        quality: GraphicsQuality = GraphicsQuality.HD
    ) {
        val activeCap = when (quality) {
            GraphicsQuality.SMOOTH -> items.size / 3
            GraphicsQuality.STANDARD -> items.size / 2
            else -> items.size
        }
        var activeCount = 0
        var freeSlot: DebrisFragment? = null
        for (i in items.indices) {
            val slot = items[i]
            if (slot.active) {
                activeCount++
            } else if (freeSlot == null) {
                freeSlot = slot
            }
        }
        if (activeCount >= activeCap || freeSlot == null) return

        freeSlot.active = true
        freeSlot.x = x
        freeSlot.y = y
        freeSlot.prevX = x
        freeSlot.prevY = y
        freeSlot.vx = vx
        freeSlot.vy = vy
        freeSlot.size = size
        freeSlot.angle = 0f
        freeSlot.angularVel = angularVel
        freeSlot.material = material
        freeSlot.life = 0f
        freeSlot.maxLife = maxLife
        freeSlot.alpha = 1f
        freeSlot.suspended = suspended
        freeSlot.canHurtPlayer = canHurtPlayer
    }

    fun snapshotRenderPositions() {
        for (i in items.indices) {
            val f = items[i]
            if (!f.active) continue
            f.prevX = f.x
            f.prevY = f.y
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
        val ts = GameConstants.TILE_SIZE
        val dRight = dragonX + GameConstants.DRAGON_WIDTH
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT

        for (i in items.indices) {
            val f = items[i]
            if (!f.active) continue
            f.life += dt
            if (!f.suspended && f.life >= f.maxLife) {
                f.active = false
                continue
            }

            f.angle += f.angularVel * dt
            if (f.suspended) {
                f.y += sin(animTime * 2.2f + i) * 4.5f * dt
                f.x += cos(animTime * 1.4f + i) * 2.0f * dt
                f.alpha = 0.85f
                continue
            }

            f.vx += windForceX * 0.25f * dt
            f.vy += (260f + windForceY * 0.25f) * dt
            f.x += f.vx * dt
            f.y += f.vy * dt

            val col = (f.x / ts).toInt()
            val row = (f.y / ts).toInt()
            if (row in 0 until levelRows && col in 0 until levelCols && grid[row][col].solid) {
                if (f.vy > 0f) {
                    f.y = row * ts.toFloat() - 0.5f
                    f.vy = -f.vy * 0.35f
                    f.vx *= 0.65f
                    f.canHurtPlayer = false
                }
            }

            if (f.canHurtPlayer && f.vy > 40f) {
                if (f.x >= dragonX && f.x <= dRight && f.y >= dragonY && f.y <= dBottom) {
                    f.canHurtPlayer = false
                    onFallingFragmentHitPlayer()
                }
            }

            val progress = (f.life / f.maxLife).coerceIn(0f, 1f)
            f.alpha = if (progress > 0.7f) ((1f - progress) / 0.3f).coerceIn(0f, 1f) else 1f
        }
    }

    fun clear() {
        for (i in items.indices) {
            items[i].active = false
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
    var maxLife: Float = 3.0f
)

class GroundCrackPool(capacity: Int = 24) {
    val items: Array<GroundCrack> = Array(capacity) { GroundCrack() }

    fun spawn(x: Float, y: Float, width: Float, severity: Float = 1f, maxLife: Float = 3.0f) {
        var target: GroundCrack? = null
        var oldest = items[0]
        for (i in items.indices) {
            val slot = items[i]
            if (!slot.active) {
                target = slot
                break
            }
            if (slot.life > oldest.life) oldest = slot
        }
        val slot = target ?: oldest
        slot.active = true
        slot.x = x
        slot.y = y
        slot.width = width
        slot.severity = severity
        slot.life = 0f
        slot.maxLife = maxLife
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

    fun clear() {
        for (i in items.indices) {
            items[i].active = false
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
    var maxLife: Float = 1f,
    var kind: AtmosphereParticleKind = AtmosphereParticleKind.ASH
)

class AtmosphericParticlePool(capacity: Int = 96) {
    val items: Array<AtmosphereParticle> = Array(capacity) { AtmosphereParticle() }
    var lightningFlashAlpha: Float = 0f
        private set
    private var spawnAccum: Float = 0f
    private var lightningCooldown: Float = 6f
    private val rng = Random(1337)

    fun reset() {
        for (i in items.indices) items[i].active = false
        lightningFlashAlpha = 0f
        spawnAccum = 0f
        lightningCooldown = 6f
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
        if (isAbyssBiome && quality >= GraphicsQuality.STANDARD) {
            lightningCooldown -= dt
            if (lightningCooldown <= 0f) {
                lightningCooldown = 7f + rng.nextFloat() * 8f
                lightningFlashAlpha = 0.55f
            }
        }

        val maxActive = when (quality) {
            GraphicsQuality.SMOOTH -> 16
            GraphicsQuality.STANDARD -> 32
            GraphicsQuality.HD -> 48
            else -> items.size
        }

        var activeCount = 0
        for (i in items.indices) {
            val p = items[i]
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            activeCount++
        }

        val interval = if (quality <= GraphicsQuality.STANDARD) 0.14f else 0.065f
        spawnAccum += dt
        if (spawnAccum < interval || activeCount >= maxActive) return
        spawnAccum = 0f

        val vw = virtualWidth.toFloat().coerceAtLeast(160f)
        val vh = virtualHeight.toFloat().coerceAtLeast(120f)

        // Spawn wind streaks in active wind zones
        for (i in windZones.indices) {
            val wz = windZones[i]
            if (!wz.isActive) continue
            if (wz.x + wz.width < cameraX || wz.x > cameraX + vw) continue
            val slot = items.firstOrNull { !it.active } ?: break
            slot.active = true
            slot.x = wz.x + rng.nextFloat() * wz.width
            slot.y = wz.y + rng.nextFloat() * wz.height
            slot.vx = wz.forceX * 1.4f
            slot.vy = wz.forceY * 1.4f
            slot.size = 1.6f
            slot.life = 0f
            slot.maxLife = 0.55f
            slot.kind = if (wz.isStorm) AtmosphereParticleKind.STORM_RAIN else AtmosphereParticleKind.WIND_STREAK
            return
        }

        // Spawn bubbles in visible water zones
        for (i in waterZones.indices) {
            val wz = waterZones[i]
            if (wz.x + wz.width < cameraX || wz.x > cameraX + vw) continue
            val slot = items.firstOrNull { !it.active } ?: break
            slot.active = true
            slot.x = wz.x + rng.nextFloat() * wz.width
            slot.y = wz.y + wz.height - 6f
            slot.vx = wz.currentVx * 0.4f
            slot.vy = -18f - rng.nextFloat() * 14f
            slot.size = 1.4f + rng.nextFloat() * 1.1f
            slot.life = 0f
            slot.maxLife = 1.1f
            slot.kind = AtmosphereParticleKind.BUBBLE
            return
        }

        if (isAbyssBiome) {
            val slot = items.firstOrNull { !it.active } ?: return
            slot.active = true
            slot.x = cameraX + rng.nextFloat() * vw
            slot.y = cameraY + rng.nextFloat() * vh
            slot.vx = (rng.nextFloat() - 0.5f) * 14f
            slot.vy = -8f - rng.nextFloat() * 10f
            slot.size = 1.6f
            slot.life = 0f
            slot.maxLife = 1.8f
            slot.kind = AtmosphereParticleKind.ASH
        }
    }
}

object EnvironmentalReactionManager {
    private val rng = Random(99)

    fun spawnFragmentsForObject(
        obj: DestructibleObject,
        count: Int,
        fragmentPool: DebrisFragmentPool,
        quality: GraphicsQuality
    ) {
        val cx = obj.x + obj.width * 0.5f
        val cy = obj.y + obj.height * 0.5f
        for (i in 0 until count) {
            val ang = -PI.toFloat() * rng.nextFloat()
            val speed = 42f + rng.nextFloat() * 75f
            fragmentPool.spawn(
                x = cx + (rng.nextFloat() - 0.5f) * obj.width * 0.6f,
                y = cy + (rng.nextFloat() - 0.5f) * obj.height * 0.4f,
                vx = cos(ang) * speed,
                vy = sin(ang) * speed - 25f,
                size = 2.6f + rng.nextFloat() * 2.2f,
                angularVel = (rng.nextFloat() - 0.5f) * 10f,
                material = obj.material,
                maxLife = 1.1f + rng.nextFloat() * 0.5f,
                suspended = false,
                canHurtPlayer = obj.canHurtOnFall,
                quality = quality
            )
        }
    }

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
        onBurst(impactX, impactY, ParticleKind.WOOD_ASH, 8 + bossPhase * 2)

        if (allowCracks) {
            crackPool.spawn(
                x = impactX,
                y = impactY,
                width = min(72f, radius * 0.8f),
                severity = phaseMultiplier,
                maxLife = 3.2f
            )
        }

        val effRadius = radius * phaseMultiplier
        val effForce = destructionForce * phaseMultiplier
        val r2 = effRadius * effRadius

        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isSolid) continue
            val ocx = obj.x + obj.width * 0.5f
            val ocy = obj.y + obj.height * 0.5f
            val dx = ocx - impactX
            val dy = ocy - impactY
            if (dx * dx + dy * dy <= r2) {
                val prevStage = obj.stage
                val destroyed = obj.applyDamage(effForce * 2.2f, force = effForce, shakeStrength = shakeStrength)
                if (obj.stage != prevStage) {
                    onObjectDamaged(obj)
                    spawnFragmentsForObject(obj, count = 4, fragmentPool = fragmentPool, quality = quality)
                }
                if (destroyed) {
                    onObjectDestroyed(obj)
                }
            }
        }
        @Suppress("UNUSED_VARIABLE")
        val unusedGrid = grid.size + levelRows + levelCols
    }
}
