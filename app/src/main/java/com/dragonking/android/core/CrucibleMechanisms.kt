package com.dragonking.android.core

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class ForgeCartPhase {
    MOVING,
    WARNING,
    PAUSED
}

class ForgeCart(
    val id: Int,
    val minX: Float,
    val maxX: Float,
    val y: Float,
    val width: Float,
    val height: Float = 14f,
    val speed: Float = 54f,
    val warningSec: Float = 0.65f,
    val pauseSec: Float = 0.55f,
    val startReversed: Boolean = false
) {
    var x: Float = if (startReversed) maxX else minX
    var renderPrevX: Float = x
    var dx: Float = 0f
    var phase: ForgeCartPhase = ForgeCartPhase.MOVING
    private var dir: Float = if (startReversed) -1f else 1f
    private var timer: Float = 0f

    fun reset() {
        x = if (startReversed) maxX else minX
        renderPrevX = x
        dx = 0f
        dir = if (startReversed) -1f else 1f
        phase = ForgeCartPhase.MOVING
        timer = 0f
    }

    fun snapshotRenderPositions() {
        renderPrevX = x
    }

    fun step(dt: Float) {
        val oldX = x
        when (phase) {
            ForgeCartPhase.MOVING -> {
                var nx = x + dir * speed * dt
                if (nx >= maxX) {
                    nx = maxX
                    dir = -1f
                    phase = ForgeCartPhase.PAUSED
                    timer = pauseSec
                } else if (nx <= minX) {
                    nx = minX
                    dir = 1f
                    phase = ForgeCartPhase.PAUSED
                    timer = pauseSec
                }
                x = nx
            }
            ForgeCartPhase.PAUSED -> {
                timer -= dt
                if (timer <= 0f) {
                    phase = ForgeCartPhase.WARNING
                    timer = warningSec
                }
            }
            ForgeCartPhase.WARNING -> {
                timer -= dt
                if (timer <= 0f) {
                    phase = ForgeCartPhase.MOVING
                }
            }
        }
        dx = x - oldX
    }
}

enum class SteamVentPhase {
    IDLE,
    WARNING,
    ACTIVE
}

class SteamVentHazard(
    val id: Int,
    val x: Float,
    val nozzleY: Float,
    val width: Float = 12f,
    val jetHeight: Float = 40f,
    val idleSec: Float = 1.65f,
    val warningSec: Float = 0.65f,
    val activeSec: Float = 1.0f,
    val phaseOffset: Float = 0f,
    val isFireVent: Boolean = false
) {
    var phase: SteamVentPhase = SteamVentPhase.IDLE
    var jetRatio: Float = 0f
    private var timer: Float = 0f

    fun reset() {
        phase = SteamVentPhase.IDLE
        jetRatio = 0f
        timer = phaseOffset % max(0.1f, idleSec)
    }

    fun step(dt: Float) {
        when (phase) {
            SteamVentPhase.IDLE -> {
                jetRatio = max(0f, jetRatio - dt * 6f)
                timer += dt
                if (timer >= idleSec) {
                    phase = SteamVentPhase.WARNING
                    timer = warningSec
                }
            }
            SteamVentPhase.WARNING -> {
                timer -= dt
                if (timer <= 0f) {
                    phase = SteamVentPhase.ACTIVE
                    timer = activeSec
                }
            }
            SteamVentPhase.ACTIVE -> {
                jetRatio = min(1f, jetRatio + dt * 8f)
                timer -= dt
                if (timer <= 0f) {
                    phase = SteamVentPhase.IDLE
                    timer = 0f
                }
            }
        }
    }
}

class LavaChannel(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val initiallyActive: Boolean = true
) {
    var active: Boolean = initiallyActive
    var fillLevel: Float = if (initiallyActive) 0.9f else 0f

    val isLethal: Boolean
        get() = fillLevel > 0.35f

    fun reset() {
        active = initiallyActive
        fillLevel = if (initiallyActive) 0.9f else 0f
    }

    fun toggle() {
        active = !active
    }

    fun step(dt: Float) {
        val target = if (active) 0.9f else 0f
        fillLevel = if (fillLevel < target) {
            min(target, fillLevel + dt * 1.4f)
        } else {
            max(target, fillLevel - dt * 1.4f)
        }
    }
}

class SluiceGate(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val initiallyOpen: Boolean = true
) {
    var isOpen: Boolean = initiallyOpen
    var openProgress: Float = if (initiallyOpen) 1f else 0f

    fun reset() {
        isOpen = initiallyOpen
        openProgress = if (initiallyOpen) 1f else 0f
    }

    fun toggle() {
        isOpen = !isOpen
    }

    fun step(dt: Float) {
        openProgress = if (isOpen) {
            min(1f, openProgress + dt * 2.5f)
        } else {
            max(0f, openProgress - dt * 2.5f)
        }
    }
}

class SluiceSwitch(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetGateIds: List<Int>,
    val targetChannelIds: List<Int>,
    val retriggerCooldownSec: Float = 0.55f
) {
    var toggled: Boolean = false
    var cooldownTimer: Float = 0f

    fun reset() {
        toggled = false
        cooldownTimer = 0f
    }
}

class ThermalUpdraftZone(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val liftAccel: Float = 980f,
    val maxRiseSpeed: Float = 128f
) {
    fun containsCenter(cx: Float, cy: Float): Boolean =
        cx >= x && cx <= x + width && cy >= y && cy <= y + height
}

class RotatingForgeHammer(
    val id: Int,
    val pivotX: Float,
    val pivotY: Float,
    val armLengthPx: Float = 54f,
    val headWidth: Float = 18f,
    val headHeight: Float = 13f,
    val speedRadPerSec: Float = 1.75f,
    val phaseOffset: Float = 0f
) {
    var angleRad: Float = phaseOffset
    var headCenterX: Float = pivotX + cos(angleRad) * armLengthPx
    var headCenterY: Float = pivotY + sin(angleRad) * armLengthPx
    var renderPrevHeadX: Float = headCenterX
    var renderPrevHeadY: Float = headCenterY
    var isWarningSweep: Boolean = false

    fun reset() {
        angleRad = phaseOffset
        headCenterX = pivotX + cos(angleRad) * armLengthPx
        headCenterY = pivotY + sin(angleRad) * armLengthPx
        renderPrevHeadX = headCenterX
        renderPrevHeadY = headCenterY
        isWarningSweep = false
    }

    fun snapshotRenderPositions() {
        renderPrevHeadX = headCenterX
        renderPrevHeadY = headCenterY
    }

    fun step(dt: Float) {
        angleRad += speedRadPerSec * dt
        headCenterX = pivotX + cos(angleRad) * armLengthPx
        headCenterY = pivotY + sin(angleRad) * armLengthPx
        val norm = ((angleRad % (2f * PI.toFloat())) + 2f * PI.toFloat()) % (2f * PI.toFloat())
        isWarningSweep = norm in 0.4f..2.6f
    }
}

class QuirkSlagLauncher(
    val id: Int,
    val x: Float,
    val y: Float,
    val intervalSec: Float = 3.2f
) {
    var timer: Float = 0f

    fun reset() {
        timer = 0f
    }
}

class CrucibleMechanismCoordinator {
    val forgeCarts = mutableListOf<ForgeCart>()
    val steamVents = mutableListOf<SteamVentHazard>()
    val lavaChannels = mutableListOf<LavaChannel>()
    val sluiceGates = mutableListOf<SluiceGate>()
    val sluiceSwitches = mutableListOf<SluiceSwitch>()
    val thermalUpdrafts = mutableListOf<ThermalUpdraftZone>()
    val rotatingHammers = mutableListOf<RotatingForgeHammer>()
    val quirkLaunchers = mutableListOf<QuirkSlagLauncher>()

    fun clearAndLoad(
        carts: List<ForgeCart>,
        vents: List<SteamVentHazard>,
        channels: List<LavaChannel>,
        gates: List<SluiceGate>,
        switches: List<SluiceSwitch>,
        updrafts: List<ThermalUpdraftZone>,
        hammers: List<RotatingForgeHammer>,
        launchers: List<QuirkSlagLauncher>
    ) {
        forgeCarts.clear()
        forgeCarts.addAll(carts)
        for (c in forgeCarts) c.reset()

        steamVents.clear()
        steamVents.addAll(vents)
        for (v in steamVents) v.reset()

        lavaChannels.clear()
        lavaChannels.addAll(channels)
        for (ch in lavaChannels) ch.reset()

        sluiceGates.clear()
        sluiceGates.addAll(gates)
        for (g in sluiceGates) g.reset()

        sluiceSwitches.clear()
        sluiceSwitches.addAll(switches)
        for (sw in sluiceSwitches) sw.reset()

        thermalUpdrafts.clear()
        thermalUpdrafts.addAll(updrafts)

        rotatingHammers.clear()
        rotatingHammers.addAll(hammers)
        for (h in rotatingHammers) h.reset()

        quirkLaunchers.clear()
        quirkLaunchers.addAll(launchers)
        for (l in quirkLaunchers) l.reset()
    }

    fun resetTransientOnRespawn() {
        for (v in steamVents) v.reset()
        for (h in rotatingHammers) h.reset()
        for (l in quirkLaunchers) l.reset()
    }

    fun snapshotRenderPositions() {
        for (c in forgeCarts) c.snapshotRenderPositions()
        for (h in rotatingHammers) h.snapshotRenderPositions()
    }

    @Suppress("UNUSED_PARAMETER")
    fun stepPrePlayer(dt: Float, dragonX: Float, session: LevelSessionManager) {
        for (cart in forgeCarts) {
            cart.step(dt)
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun stepMechanics(
        dt: Float,
        dragonX: Float,
        dragonY: Float,
        particles: Array<FireParticle>,
        enemies: List<BasicEnemy>,
        session: LevelSessionManager,
        debrisPool: DebrisFragmentPool,
        onHazardHit: () -> Unit,
        onBurst: (Float, Float, ParticleKind, Int) -> Unit,
        onRumble: (Float) -> Unit
    ) {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val dLeft = dragonX + 1f
        val dRight = dragonX + GameConstants.DRAGON_WIDTH - 1f
        val dTop = dragonY + 1f
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT - 1f

        for (sw in sluiceSwitches) {
            if (sw.cooldownTimer > 0f) sw.cooldownTimer = max(0f, sw.cooldownTimer - dt)
            val sx = sw.col * ts
            val sy = sw.row * ts
            var hit = dRight > sx && dLeft < sx + ts && dBottom > sy && dTop < sy + ts
            if (!hit) {
                for (p in particles) {
                    if (!p.active || p.kind != ParticleKind.FLAME) continue
                    if (p.x >= sx && p.x <= sx + ts && p.y >= sy && p.y <= sy + ts) {
                        hit = true
                        break
                    }
                }
            }
            if (hit && sw.cooldownTimer <= 0f) {
                sw.cooldownTimer = sw.retriggerCooldownSec
                sw.toggled = !sw.toggled
                for (gId in sw.targetGateIds) {
                    sluiceGates.firstOrNull { it.id == gId }?.toggle()
                }
                for (cId in sw.targetChannelIds) {
                    lavaChannels.firstOrNull { it.id == cId }?.toggle()
                }
                onBurst(sx + ts * 0.5f, sy + ts * 0.5f, ParticleKind.SPARK, 8)
                onRumble(0.08f)
            }
        }

        for (g in sluiceGates) g.step(dt)
        for (ch in lavaChannels) {
            ch.step(dt)
            if (ch.isLethal) {
                val topY = ch.y + ch.height * (1f - ch.fillLevel)
                if (dRight > ch.x + 1f && dLeft < ch.x + ch.width - 1f &&
                    dBottom > topY + 2f && dTop < ch.y + ch.height
                ) {
                    onHazardHit()
                }
            }
        }

        for (v in steamVents) {
            v.step(dt)
            if (v.phase == SteamVentPhase.ACTIVE && v.jetRatio > 0.25f) {
                val jetTop = v.nozzleY - 3f - v.jetHeight * v.jetRatio
                if (dRight > v.x + 1f && dLeft < v.x + v.width - 1f &&
                    dBottom > jetTop && dTop < v.nozzleY
                ) {
                    onHazardHit()
                }
            }
        }

        for (h in rotatingHammers) {
            h.step(dt)
            val hxLeft = h.headCenterX - h.headWidth * 0.5f
            val hxRight = h.headCenterX + h.headWidth * 0.5f
            val hyTop = h.headCenterY - h.headHeight * 0.5f
            val hyBottom = h.headCenterY + h.headHeight * 0.5f
            if (dRight > hxLeft && dLeft < hxRight && dBottom > hyTop && dTop < hyBottom) {
                onHazardHit()
            }
        }

        for (l in quirkLaunchers) {
            l.timer += dt
            if (l.timer >= l.intervalSec) {
                l.timer = 0f
                onBurst(l.x + 8f, l.y + 4f, ParticleKind.SPARK, 6)
            }
        }
    }
}
