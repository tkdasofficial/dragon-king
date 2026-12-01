package com.dragonking.android.core

import com.dragonking.android.settings.GraphicsQuality
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Water/tide zone supporting full 4-way swimming, currents, tide oscillation, and air pockets.
 */
data class WaterZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val currentVx: Float = 0f,
    val currentVy: Float = 0f,
    val tideAmplitude: Float = 0f,
    val tidePeriodSec: Float = 6f,
    val phaseOffset: Float = 0f,
    val airPockets: List<AirPocket> = emptyList()
) {
    var surfaceY: Float = y

    fun reset() {
        surfaceY = y
    }

    fun step(animTime: Float) {
        surfaceY = if (tideAmplitude > 0f && tidePeriodSec > 0.1f) {
            y + sin((animTime / tidePeriodSec) * (2f * PI.toFloat()) + phaseOffset) * tideAmplitude
        } else {
            y
        }
    }

    fun containsCenter(px: Float, py: Float): Boolean =
        px >= x && px <= x + width && py >= surfaceY && py <= y + height
}

data class AirPocket(
    val x: Float,
    val y: Float,
    val radius: Float = 18f
)

/**
 * Designated wing-gliding region (e.g. vertical shaft / wind chasm).
 */
data class GlideZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val liftMultiplier: Float = 1f
) {
    fun containsCenter(px: Float, py: Float): Boolean =
        px in x..(x + width) && py in y..(y + height)
}

/**
 * Directional wind / storm zone with explicit pre-gust warning telegraphs so players can brace.
 */
data class WindZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val baseDirX: Float,
    val baseDirY: Float,
    val strength: Float,
    val cycleSec: Float = 6.5f,
    val activeSec: Float = 3.2f,
    val warningLeadSec: Float = 1.1f,
    val isStorm: Boolean = false,
    val phaseOffset: Float = 0f
) {
    var activeStrength: Float = 0f
    var warningIntensity: Float = 0f
    var forceX: Float = 0f
    var forceY: Float = 0f
    var wasActive: Boolean = false

    fun reset() {
        activeStrength = 0f
        warningIntensity = 0f
        forceX = 0f
        forceY = 0f
        wasActive = false
    }

    /**
     * Advances cyclic gust timing. Returns true if an active gust newly started this step.
     */
    fun step(animTime: Float): Boolean {
        val period = max(1f, cycleSec)
        val t = ((animTime + phaseOffset) % period + period) % period
        val prevActive = wasActive
        if (t < activeSec) {
            val rampIn = (t / 0.35f).coerceIn(0f, 1f)
            val rampOut = ((activeSec - t) / 0.35f).coerceIn(0f, 1f)
            val envelope = min(rampIn, rampOut)
            activeStrength = strength * envelope
            warningIntensity = 0f
            wasActive = true
        } else {
            activeStrength = 0f
            wasActive = false
            val timeUntilStart = period - t
            warningIntensity = if (timeUntilStart <= warningLeadSec) {
                (1f - (timeUntilStart / max(0.1f, warningLeadSec))).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
        forceX = baseDirX * activeStrength
        forceY = baseDirY * activeStrength
        return !prevActive && wasActive
    }

    fun containsCenter(px: Float, py: Float): Boolean =
        px in x..(x + width) && py in y..(y + height)
}

enum class AtmosphereParticleKind {
    DUST,
    ASH,
    WIND_STREAK,
    STORM_RAIN,
    BUBBLE,
    SPORE
}

data class AtmosphereParticle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 1.4f,
    var size: Float = 1.5f,
    var kind: AtmosphereParticleKind = AtmosphereParticleKind.ASH
)

/**
 * Fixed-size pooled atmospheric particle manager (dust, ash, rain, bubbles, wind ribbons).
 * Scales density smoothly by [GraphicsQuality] while remaining deterministic and GC-free.
 */
class AtmosphericParticlePool(val capacity: Int = 140) {
    val items = Array(capacity) { AtmosphereParticle() }
    private var spawnAccum = 0f
    private var stormLightningCooldown = 4.5f
    var lightningFlashAlpha: Float = 0f
        private set
    private val rng = Random(31337)

    fun reset() {
        for (i in items.indices) items[i].active = false
        spawnAccum = 0f
        stormLightningCooldown = 4.2f
        lightningFlashAlpha = 0f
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

        val activeStorm = windZones.any {
            it.isStorm &&
                it.x + it.width >= cameraX && it.x <= cameraX + virtualWidth &&
                it.y + it.height >= cameraY && it.y <= cameraY + virtualHeight
        }
        if (activeStorm) {
            stormLightningCooldown -= dt
            if (stormLightningCooldown <= 0f) {
                stormLightningCooldown = 5.0f + rng.nextFloat() * 4.5f
                lightningFlashAlpha = 0.38f
            }
        }

        val cap = qualityCap(quality)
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

        if (!isAbyssBiome) return
        val spawnInterval = when (quality) {
            GraphicsQuality.SMOOTH -> 0.14f
            GraphicsQuality.STANDARD -> 0.10f
            GraphicsQuality.HD -> 0.06f
            GraphicsQuality.FULL_HD -> 0.045f
            GraphicsQuality.HDR -> 0.032f
            GraphicsQuality.ULTRA_HDR -> 0.025f
            GraphicsQuality.EXTREME -> 0.018f
        }
        spawnAccum += dt
        var spawnedThisStep = 0
        while (spawnAccum >= spawnInterval && activeCount < cap && spawnedThisStep < 4) {
            spawnAccum -= spawnInterval
            spawnedThisStep++
            val sx = cameraX + rng.nextFloat() * (virtualWidth + 24f) - 12f
            val sy = cameraY + rng.nextFloat() * (virtualHeight + 16f) - 8f

            val water = waterZones.firstOrNull { it.containsCenter(sx, sy) }
            if (water != null) {
                if (spawnOne(
                        x = sx,
                        y = sy,
                        vx = water.currentVx * 0.4f + (rng.nextFloat() - 0.5f) * 8f,
                        vy = -22f - rng.nextFloat() * 18f,
                        maxLife = 1.4f,
                        size = 1.6f,
                        kind = AtmosphereParticleKind.BUBBLE
                    )
                ) activeCount++
                continue
            }

            val wind = windZones.firstOrNull { it.containsCenter(sx, sy) }
            if (wind != null && (wind.activeStrength > 10f || wind.warningIntensity > 0.25f)) {
                val isStormZone = wind.isStorm && wind.activeStrength > 10f
                val kind = if (isStormZone && rng.nextFloat() < 0.45f) {
                    AtmosphereParticleKind.STORM_RAIN
                } else {
                    AtmosphereParticleKind.WIND_STREAK
                }
                val mult = if (wind.activeStrength > 10f) 1.55f else 0.48f
                if (spawnOne(
                        x = sx,
                        y = sy,
                        vx = wind.baseDirX * wind.strength * mult + (if (kind == AtmosphereParticleKind.STORM_RAIN) 35f else 0f),
                        vy = wind.baseDirY * wind.strength * mult + (if (kind == AtmosphereParticleKind.STORM_RAIN) 140f else 0f),
                        maxLife = if (kind == AtmosphereParticleKind.STORM_RAIN) 0.55f else 0.7f,
                        size = if (wind.activeStrength > 10f) 3.5f else 2f,
                        kind = kind
                    )
                ) activeCount++
                continue
            }

            val kind = when {
                rng.nextFloat() < 0.35f -> AtmosphereParticleKind.ASH
                rng.nextFloat() < 0.65f -> AtmosphereParticleKind.DUST
                else -> AtmosphereParticleKind.SPORE
            }
            if (spawnOne(
                    x = sx,
                    y = sy,
                    vx = (rng.nextFloat() - 0.5f) * 14f,
                    vy = if (kind == AtmosphereParticleKind.ASH) -8f - rng.nextFloat() * 8f else 6f + rng.nextFloat() * 8f,
                    maxLife = 1.6f + rng.nextFloat() * 1.1f,
                    size = 1.2f + rng.nextFloat() * 1.2f,
                    kind = kind
                )
            ) activeCount++
        }
    }

    private fun spawnOne(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        maxLife: Float,
        size: Float,
        kind: AtmosphereParticleKind
    ): Boolean {
        for (i in items.indices) {
            val slot = items[i]
            if (!slot.active) {
                slot.active = true
                slot.x = x
                slot.y = y
                slot.vx = vx
                slot.vy = vy
                slot.life = 0f
                slot.maxLife = maxLife
                slot.size = size
                slot.kind = kind
                return true
            }
        }
        return false
    }

    private fun qualityCap(quality: GraphicsQuality): Int = when (quality) {
        GraphicsQuality.SMOOTH -> 22
        GraphicsQuality.STANDARD -> 36
        GraphicsQuality.HD -> 56
        GraphicsQuality.FULL_HD -> 78
        GraphicsQuality.HDR -> 102
        GraphicsQuality.ULTRA_HDR -> 122
        GraphicsQuality.EXTREME -> capacity
    }
}
