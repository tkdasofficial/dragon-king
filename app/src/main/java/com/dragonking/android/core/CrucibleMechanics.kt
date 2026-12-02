package com.dragonking.android.core

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class ForgeCartPhase {
    PAUSED,
    WARNING,
    MOVING
}

/**
 * Industrial rail-guided ore cart with explicit warning telegraph before movement,
 * safe top-surface riding, and clamped horizontal pushing (never clips into solid walls).
 */
class ForgeCart(
    val id: Int,
    val minX: Float,
    val maxX: Float,
    val y: Float,
    val width: Float = 28f,
    val height: Float = 14f,
    val speed: Float = 58f,
    val warningSec: Float = 0.65f,
    val pauseSec: Float = 0.55f,
    val startReversed: Boolean = false
) {
    val initialX: Float = if (startReversed) maxX else minX
    var x: Float = initialX
    var renderPrevX: Float = initialX
    var dx: Float = 0f
    var dir: Float = if (startReversed) -1f else 1f
    var phase: ForgeCartPhase = ForgeCartPhase.PAUSED
    var timer: Float = pauseSec
    var wheelAngle: Float = 0f

    fun reset() {
        x = initialX
        renderPrevX = initialX
        dx = 0f
        dir = if (startReversed) -1f else 1f
        phase = ForgeCartPhase.PAUSED
        timer = pauseSec
        wheelAngle = 0f
    }

    fun snapshotRenderPositions() {
        renderPrevX = x
    }

    fun step(dt: Float, nearPlayer: Boolean): Boolean {
        val oldX = x
        var warningJustStarted = false
        when (phase) {
            ForgeCartPhase.PAUSED -> {
                dx = 0f
                timer -= dt
                if (timer <= 0f) {
                    phase = ForgeCartPhase.WARNING
                    timer = warningSec
                    if (nearPlayer) warningJustStarted = true
                }
            }
            ForgeCartPhase.WARNING -> {
                dx = 0f
                timer -= dt
                if (timer <= 0f) {
                    phase = ForgeCartPhase.MOVING
                }
            }
            ForgeCartPhase.MOVING -> {
                var nextX = x + dir * speed * dt
                var hitBound = false
                if (nextX >= maxX) {
                    nextX = maxX
                    hitBound = true
                } else if (nextX <= minX) {
                    nextX = minX
                    hitBound = true
                }
                x = nextX
                dx = x - oldX
                wheelAngle = (wheelAngle + (dx / 4.5f)) % (2f * PI.toFloat())
                if (hitBound) {
                    dir = -dir
                    phase = ForgeCartPhase.PAUSED
                    timer = pauseSec
                }
            }
        }
        return warningJustStarted
    }
}

enum class SteamVentPhase {
    IDLE,
    WARNING,
    ACTIVE
}

/**
 * Periodic industrial steam or fire vent with deterministic telegraph -> active jet -> cooldown cycle.
 */
class SteamVentHazard(
    val id: Int,
    val x: Float,
    val nozzleY: Float,
    val width: Float = 12f,
    val jetHeight: Float = 40f,
    val idleSec: Float = 1.65f,
    val warningSec: Float = 0.65f,
    val activeSec: Float = 1.05f,
    val phaseOffset: Float = 0f,
    val isFireVent: Boolean = false
) {
    var phase: SteamVentPhase = SteamVentPhase.IDLE
        private set
    var jetRatio: Float = 0f
        private set
    private var timer: Float = idleSec

    fun reset() {
        val total = max(0.2f, idleSec + warningSec + activeSec)
        val t = ((phaseOffset % total) + total) % total
        when {
            t < idleSec -> {
                phase = SteamVentPhase.IDLE
                timer = idleSec - t
                jetRatio = 0f
            }
            t < idleSec + warningSec -> {
                phase = SteamVentPhase.WARNING
                timer = idleSec + warningSec - t
                jetRatio = 0f
            }
            else -> {
                phase = SteamVentPhase.ACTIVE
                timer = total - t
                jetRatio = 1f
            }
        }
    }

    fun step(dt: Float, nearPlayer: Boolean): Boolean {
        var burstStarted = false
        when (phase) {
            SteamVentPhase.IDLE -> {
                jetRatio = max(0f, jetRatio - dt * 8f)
                timer -= dt
                if (timer <= 0f) {
                    phase = SteamVentPhase.WARNING
                    timer = warningSec
                }
            }
            SteamVentPhase.WARNING -> {
                jetRatio = 0f
                timer -= dt
                if (timer <= 0f) {
                    phase = SteamVentPhase.ACTIVE
                    timer = activeSec
                    jetRatio = 1f
                    if (nearPlayer) burstStarted = true
                }
            }
            SteamVentPhase.ACTIVE -> {
                jetRatio = min(1f, jetRatio + dt * 12f)
                timer -= dt
                if (timer <= 0f) {
                    phase = SteamVentPhase.IDLE
                    timer = idleSec
                }
            }
        }
        return burstStarted
    }
}

/**
 * Redirectable molten lava trough controlled by [SluiceSwitch] & [SluiceGate].
 * When active, [fillLevel] fills smoothly; damage only triggers above 0.35 fill.
 */
class LavaChannel(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val initiallyActive: Boolean = true
) {
    var active: Boolean = initiallyActive
    var fillLevel: Float = if (initiallyActive) 1f else 0f
        private set

    fun reset() {
        active = initiallyActive
        fillLevel = if (initiallyActive) 1f else 0f
    }

    fun step(dt: Float) {
        fillLevel = if (active) {
            min(1f, fillLevel + dt * 2.4f)
        } else {
            max(0f, fillLevel - dt * 2.2f)
        }
    }

    val isLethal: Boolean get() = fillLevel > 0.35f
}

/**
 * Mechanical sluice gate blocking or diverting molten magma overhead.
 */
class SluiceGate(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float = 16f,
    val height: Float = 24f,
    val initiallyOpen: Boolean = true
) {
    var isOpen: Boolean = initiallyOpen
    var openProgress: Float = if (initiallyOpen) 1f else 0f
        private set

    fun reset() {
        isOpen = initiallyOpen
        openProgress = if (initiallyOpen) 1f else 0f
    }

    fun step(dt: Float) {
        openProgress = if (isOpen) {
            min(1f, openProgress + dt * 3.5f)
        } else {
            max(0f, openProgress - dt * 3.5f)
        }
    }
}

/**
 * Toggleable magma sluice switch with cooldown to prevent per-frame flickering.
 * Responds to Dragon touch or Fire Breath / Fire Blast particles.
 */
class SluiceSwitch(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetGateIds: List<Int>,
    val targetChannelIds: List<Int>,
    val retriggerCooldownSec: Float = 0.55f
) {
    var toggled: Boolean = false
    private var cooldownTimer: Float = 0f

    fun reset() {
        toggled = false
        cooldownTimer = 0f
    }

    fun stepCooldown(dt: Float) {
        if (cooldownTimer > 0f) {
            cooldownTimer = max(0f, cooldownTimer - dt)
        }
    }

    fun tryToggle(): Boolean {
        if (cooldownTimer > 0f) return false
        toggled = !toggled
        cooldownTimer = retriggerCooldownSec
        return true
    }
}

/**
 * Rising thermal heat column in Furnace Spine.
 * Applies smooth, frame-rate-independent lift while preserving horizontal air control.
 */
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

/**
 * Giant industrial forge hammer with deterministic rotation, visual+audio sweep warning,
 * and strict hammer-head-only hitbox (pivot and arm shaft never damage player).
 */
class RotatingForgeHammer(
    val id: Int,
    val pivotX: Float,
    val pivotY: Float,
    val armLengthPx: Float = 54f,
    val headWidth: Float = 18f,
    val headHeight: Float = 13f,
    val speedRadPerSec: Float = 1.85f,
    val phaseOffset: Float = 0f
) {
    var angleRad: Float = phaseOffset
        private set
    var headCenterX: Float = pivotX
        private set
    var headCenterY: Float = pivotY + armLengthPx
        private set
    var renderPrevHeadX: Float = headCenterX
        private set
    var renderPrevHeadY: Float = headCenterY
        private set
    var isWarningSweep: Boolean = false
        private set
    private var prevInSweepWarning: Boolean = false

    fun reset() {
        angleRad = phaseOffset
        syncHeadPosition()
        renderPrevHeadX = headCenterX
        renderPrevHeadY = headCenterY
        isWarningSweep = cos(angleRad) > 0.35f
        prevInSweepWarning = isWarningSweep
    }

    fun snapshotRenderPositions() {
        renderPrevHeadX = headCenterX
        renderPrevHeadY = headCenterY
    }

    private fun syncHeadPosition() {
        headCenterX = pivotX + sin(angleRad) * armLengthPx
        headCenterY = pivotY + cos(angleRad) * armLengthPx
    }

    fun step(dt: Float, nearPlayer: Boolean): Boolean {
        angleRad = (angleRad + speedRadPerSec * dt) % (2f * PI.toFloat())
        syncHeadPosition()
        isWarningSweep = cos(angleRad) > 0.35f
        val enteredDanger = isWarningSweep && !prevInSweepWarning
        prevInSweepWarning = isWarningSweep
        return enteredDanger && nearPlayer
    }

    fun hitTestDragon(dLeft: Float, dTop: Float, dRight: Float, dBottom: Float): Boolean {
        val hw = headWidth * 0.5f - 1.5f
        val hh = headHeight * 0.5f - 1.5f
        val hLeft = headCenterX - hw
        val hRight = headCenterX + hw
        val hTop = headCenterY - hh
        val hBottom = headCenterY + hh
        return dRight > hLeft && dLeft < hRight && dBottom > hTop && dTop < hBottom
    }
}

/**
 * Comedic malfunctioning forge exhaust that periodically pops out a harmless spinning slag nugget.
 * Deals zero damage and never blocks player movement or interferes with combat.
 */
class QuirkSlagLauncher(
    val id: Int,
    val x: Float,
    val y: Float,
    val intervalSec: Float = 3.2f
) {
    private var timer: Float = 1.2f

    fun reset() {
        timer = 1.2f
    }

    fun step(dt: Float): Boolean {
        timer -= dt
        if (timer <= 0f) {
            timer = intervalSec
            return true
        }
        return false
    }
}

/**
 * Coordinates Level 5 Cinderheart Crucible mechanics with zero per-frame allocations.
 */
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
        for (i in forgeCarts.indices) forgeCarts[i].reset()

        steamVents.clear()
        steamVents.addAll(vents)
        for (i in steamVents.indices) steamVents[i].reset()

        lavaChannels.clear()
        lavaChannels.addAll(channels)
        for (i in lavaChannels.indices) lavaChannels[i].reset()

        sluiceGates.clear()
        sluiceGates.addAll(gates)
        for (i in sluiceGates.indices) sluiceGates[i].reset()

        sluiceSwitches.clear()
        sluiceSwitches.addAll(switches)
        for (i in sluiceSwitches.indices) sluiceSwitches[i].reset()

        thermalUpdrafts.clear()
        thermalUpdrafts.addAll(updrafts)

        rotatingHammers.clear()
        rotatingHammers.addAll(hammers)
        for (i in rotatingHammers.indices) rotatingHammers[i].reset()

        quirkLaunchers.clear()
        quirkLaunchers.addAll(launchers)
        for (i in quirkLaunchers.indices) quirkLaunchers[i].reset()
    }

    fun resetTransientOnRespawn() {
        for (i in forgeCarts.indices) forgeCarts[i].reset()
        for (i in steamVents.indices) steamVents[i].reset()
        for (i in rotatingHammers.indices) rotatingHammers[i].reset()
        for (i in quirkLaunchers.indices) quirkLaunchers[i].reset()
    }

    fun snapshotRenderPositions() {
        for (i in forgeCarts.indices) forgeCarts[i].snapshotRenderPositions()
        for (i in rotatingHammers.indices) rotatingHammers[i].snapshotRenderPositions()
    }

    fun stepPrePlayer(dt: Float, dragonX: Float, session: LevelSessionManager) {
        for (i in forgeCarts.indices) {
            val cart = forgeCarts[i]
            val near = abs((cart.x + cart.width * 0.5f) - dragonX) < 260f
            if (cart.step(dt, near)) {
                session.emit(GameplayEvent.TrapTriggered(900 + cart.id))
            }
        }
    }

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
        if (forgeCarts.isEmpty() && steamVents.isEmpty() && lavaChannels.isEmpty() &&
            sluiceSwitches.isEmpty() && rotatingHammers.isEmpty() && quirkLaunchers.isEmpty()
        ) {
            return
        }

        val ts = GameConstants.TILE_SIZE.toFloat()
        val dLeft = dragonX + 1.2f
        val dRight = dragonX + GameConstants.DRAGON_WIDTH - 1.2f
        val dTop = dragonY + 1.2f
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT - 1f
        var hitThisStep = false

        // 1. Forge cart side collision (only when player is beside cart body, not standing on top)
        for (i in forgeCarts.indices) {
            val cart = forgeCarts[i]
            if (cart.phase == ForgeCartPhase.MOVING &&
                dRight > cart.x + 1f && dLeft < cart.x + cart.width - 1f &&
                dBottom > cart.y + 4.5f && dTop < cart.y + cart.height - 1f
            ) {
                hitThisStep = true
            }
        }

        // 2. Steam & Fire Vents
        for (i in steamVents.indices) {
            val vent = steamVents[i]
            val near = abs(vent.x - dragonX) < 240f
            if (vent.step(dt, near)) {
                session.emit(GameplayEvent.WindGustStarted(400 + vent.id, vent.isFireVent))
            }
            if (vent.phase == SteamVentPhase.ACTIVE && vent.jetRatio > 0.3f) {
                val activeH = vent.jetHeight * vent.jetRatio
                val jetTop = vent.nozzleY - activeH
                if (dRight > vent.x + 1f && dLeft < vent.x + vent.width - 1f &&
                    dBottom > jetTop + 2f && dTop < vent.nozzleY - 1f
                ) {
                    hitThisStep = true
                }
            }
        }

        // 3. Sluice switches & gates -> Redirectable Lava Channels
        for (i in sluiceSwitches.indices) {
            val sw = sluiceSwitches[i]
            sw.stepCooldown(dt)
            val sx = sw.col * ts
            val sy = sw.row * ts
            var triggered = dRight > sx - 2f && dLeft < sx + ts + 2f &&
                dBottom > sy - 2f && dTop < sy + ts + 2f
            if (!triggered) {
                for (p in particles) {
                    if (!p.active || p.kind != ParticleKind.FLAME) continue
                    if (p.x >= sx - 3f && p.x <= sx + ts + 3f && p.y >= sy - 3f && p.y <= sy + ts + 3f) {
                        triggered = true
                        break
                    }
                }
            }
            if (triggered && sw.tryToggle()) {
                for (gId in sw.targetGateIds) {
                    for (j in sluiceGates.indices) {
                        if (sluiceGates[j].id == gId) {
                            sluiceGates[j].isOpen = !sluiceGates[j].isOpen
                        }
                    }
                }
                for (cId in sw.targetChannelIds) {
                    for (j in lavaChannels.indices) {
                        if (lavaChannels[j].id == cId) {
                            lavaChannels[j].active = !lavaChannels[j].active
                        }
                    }
                }
                onBurst(sx + ts * 0.5f, sy + ts * 0.5f, ParticleKind.SPARK, 10)
                session.emit(GameplayEvent.SwitchActivated(sw.id, sw.targetGateIds.firstOrNull() ?: sw.id))
            }
        }

        for (i in sluiceGates.indices) {
            sluiceGates[i].step(dt)
        }

        var lavaHit = false
        for (i in lavaChannels.indices) {
            val ch = lavaChannels[i]
            ch.step(dt)
            if (ch.isLethal) {
                if (!lavaHit &&
                    dRight > ch.x + 1.5f && dLeft < ch.x + ch.width - 1.5f &&
                    dBottom > ch.y + 3f && dTop < ch.y + ch.height
                ) {
                    lavaHit = true
                    hitThisStep = true
                }
                // Active lava also scorches basic enemies knocked/standing inside it
                for (e in enemies) {
                    if (e.isPermanentlyDead) continue
                    val eRight = e.x + e.width
                    val eBottom = e.y + e.height
                    if (eRight > ch.x + 2f && e.x < ch.x + ch.width - 2f &&
                        eBottom > ch.y + 4f && e.y < ch.y + ch.height
                    ) {
                        BasicEnemyAi.applyDamage(
                            enemy = e,
                            amount = 1,
                            knockbackDir = if (e.x < ch.x + ch.width * 0.5f) -1f else 1f,
                            knockbackMultiplier = 0.6f,
                            bypassInvuln = false,
                            breakGuard = true
                        )
                    }
                }
            }
        }

        // 4. Giant Rotating Forge Hammer (strict hammer-head hitbox only)
        for (i in rotatingHammers.indices) {
            val hammer = rotatingHammers[i]
            val near = abs(hammer.pivotX - dragonX) < 260f
            if (hammer.step(dt, near)) {
                session.emit(GameplayEvent.TrapTriggered(950 + hammer.id))
                onRumble(0.05f)
            }
            if (hammer.hitTestDragon(dLeft, dTop, dRight, dBottom)) {
                hitThisStep = true
            }
        }

        // 5. Harmless malfunctioning forge comedy launchers
        for (i in quirkLaunchers.indices) {
            val launcher = quirkLaunchers[i]
            if (launcher.step(dt) && abs(launcher.x - dragonX) < 250f) {
                debrisPool.spawn(
                    x = launcher.x + 6f,
                    y = launcher.y - 2f,
                    vx = -38f,
                    vy = -125f,
                    size = 3.5f,
                    angularVel = 8.5f,
                    material = DestructibleMaterial.METAL,
                    maxLife = 1.6f,
                    suspended = false,
                    canHurtPlayer = false
                )
                onBurst(launcher.x + 6f, launcher.y, ParticleKind.SPARK, 5)
            }
        }

        if (hitThisStep) {
            onHazardHit()
        }
    }
}
