package com.dragonking.android.core

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class CrusherPhase {
    IDLE,
    TELEGRAPH_SHAKE,
    EXTENDING,
    HOLD_EXTENDED,
    RETRACTING
}

class TrapCrusher(
    val id: Int,
    val baseX: Float,
    val baseY: Float,
    val width: Float = 32f,
    val height: Float = 32f,
    val travelDistance: Float = 48f,
    val horizontal: Boolean = false,
    val directionSign: Float = 1f,
    val idleSec: Float = 1.6f,
    val telegraphSec: Float = 0.55f,
    val extendSpeed: Float = 185f,
    val holdExtendedSec: Float = 0.55f,
    val retractSpeed: Float = 68f,
    val phaseOffset: Float = 0f,
    val plateTriggeredOnly: Boolean = false
) {
    var x: Float = baseX
    var y: Float = baseY
    var prevX: Float = baseX
    var prevY: Float = baseY
    var phase: CrusherPhase = CrusherPhase.IDLE
    private var timer: Float = idleSec
    private var offsetPx: Float = 0f
    private var manualTriggerQueued: Boolean = false

    fun trigger() {
        if (phase == CrusherPhase.IDLE) {
            manualTriggerQueued = true
        }
    }

    fun reset() {
        offsetPx = 0f
        syncPosition()
        prevX = x
        prevY = y
        phase = CrusherPhase.IDLE
        timer = max(0.05f, idleSec - (phaseOffset % max(0.1f, idleSec)))
        manualTriggerQueued = false
    }

    fun snapshotRenderPositions() {
        prevX = x
        prevY = y
    }

    private fun syncPosition() {
        if (horizontal) {
            x = baseX + offsetPx * directionSign
            y = baseY
        } else {
            x = baseX
            y = baseY + offsetPx * directionSign
        }
    }

    fun step(dt: Float): Boolean {
        var impacted = false
        when (phase) {
            CrusherPhase.IDLE -> {
                if (plateTriggeredOnly) {
                    if (manualTriggerQueued) {
                        manualTriggerQueued = false
                        phase = CrusherPhase.TELEGRAPH_SHAKE
                        timer = telegraphSec
                    }
                } else {
                    timer -= dt
                    if (timer <= 0f) {
                        phase = CrusherPhase.TELEGRAPH_SHAKE
                        timer = telegraphSec
                    }
                }
            }
            CrusherPhase.TELEGRAPH_SHAKE -> {
                timer -= dt
                if (timer <= 0f) {
                    phase = CrusherPhase.EXTENDING
                }
            }
            CrusherPhase.EXTENDING -> {
                offsetPx += extendSpeed * dt
                if (offsetPx >= travelDistance) {
                    offsetPx = travelDistance
                    phase = CrusherPhase.HOLD_EXTENDED
                    timer = holdExtendedSec
                    impacted = true
                }
                syncPosition()
            }
            CrusherPhase.HOLD_EXTENDED -> {
                timer -= dt
                if (timer <= 0f) {
                    phase = CrusherPhase.RETRACTING
                }
            }
            CrusherPhase.RETRACTING -> {
                offsetPx -= retractSpeed * dt
                if (offsetPx <= 0f) {
                    offsetPx = 0f
                    phase = CrusherPhase.IDLE
                    timer = idleSec
                }
                syncPosition()
            }
        }
        return impacted
    }
}

enum class HiddenBladePhase {
    RETRACTED,
    WARNING_GLINT,
    EXTENDED
}

class HiddenBlade(
    val id: Int,
    val x: Float,
    val y: Float,
    val width: Float = 14f,
    val maxHeight: Float = 14f,
    val retractedSec: Float = 1.7f,
    val warningSec: Float = 0.52f,
    val extendedSec: Float = 0.85f,
    val phaseOffset: Float = 0f,
    val plateTriggeredOnly: Boolean = false
) {
    var phase: HiddenBladePhase = HiddenBladePhase.RETRACTED
        private set
    var extensionRatio: Float = 0f
        private set
    private var timer: Float = retractedSec
    private var manualTriggerQueued: Boolean = false

    fun trigger() {
        if (phase == HiddenBladePhase.RETRACTED) {
            manualTriggerQueued = true
        }
    }

    fun reset() {
        phase = HiddenBladePhase.RETRACTED
        extensionRatio = 0f
        timer = max(0.05f, retractedSec - (phaseOffset % max(0.1f, retractedSec)))
        manualTriggerQueued = false
    }

    fun step(dt: Float): Boolean {
        var justExtended = false
        when (phase) {
            HiddenBladePhase.RETRACTED -> {
                extensionRatio = max(0f, extensionRatio - dt * 6f)
                if (plateTriggeredOnly) {
                    if (manualTriggerQueued) {
                        manualTriggerQueued = false
                        phase = HiddenBladePhase.WARNING_GLINT
                        timer = warningSec
                    }
                } else {
                    timer -= dt
                    if (timer <= 0f) {
                        phase = HiddenBladePhase.WARNING_GLINT
                        timer = warningSec
                    }
                }
            }
            HiddenBladePhase.WARNING_GLINT -> {
                extensionRatio = 0f
                timer -= dt
                if (timer <= 0f) {
                    phase = HiddenBladePhase.EXTENDED
                    timer = extendedSec
                    extensionRatio = 1f
                    justExtended = true
                }
            }
            HiddenBladePhase.EXTENDED -> {
                extensionRatio = min(1f, extensionRatio + dt * 10f)
                timer -= dt
                if (timer <= 0f) {
                    phase = HiddenBladePhase.RETRACTED
                    timer = retractedSec
                }
            }
        }
        return justExtended
    }
}

class RotatingBlade(
    val id: Int,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val radius: Float = 10f,
    val travelSpeed: Float = 38f,
    val spinSpeedRad: Float = 9.5f,
    val phaseOffset: Float = 0f
) {
    var x: Float = minX
    var y: Float = minY
    var prevX: Float = minX
    var prevY: Float = minY
    var angleRad: Float = 0f
    private var progress: Float = 0f
    private var dir: Float = 1f

    fun reset() {
        val initialT = ((sin(phaseOffset) + 1f) * 0.5f).coerceIn(0f, 1f)
        progress = initialT
        dir = 1f
        x = minX + (maxX - minX) * progress
        y = minY + (maxY - minY) * progress
        prevX = x
        prevY = y
        angleRad = phaseOffset
    }

    fun snapshotRenderPositions() {
        prevX = x
        prevY = y
    }

    fun step(dt: Float) {
        angleRad = (angleRad + spinSpeedRad * dt) % (2f * PI.toFloat())
        val dx = maxX - minX
        val dy = maxY - minY
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        if (dist > 0.5f && travelSpeed > 0f) {
            progress += dir * (travelSpeed / dist) * dt
            if (progress >= 1f) {
                progress = 1f
                dir = -1f
            } else if (progress <= 0f) {
                progress = 0f
                dir = 1f
            }
            x = minX + dx * progress
            y = minY + dy * progress
        }
    }
}

class PressurePlate(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetDoorIds: List<Int> = emptyList(),
    val targetCrusherIds: List<Int> = emptyList(),
    val targetBladeIds: List<Int> = emptyList(),
    val retriggerCooldownSec: Float = 2.0f,
    val detectsEnemies: Boolean = false
) {
    var pressed: Boolean = false
        private set
    private var cooldownTimer: Float = 0f

    fun reset() {
        pressed = false
        cooldownTimer = 0f
    }

    fun stepCooldown(dt: Float) {
        if (cooldownTimer > 0f) {
            cooldownTimer = max(0f, cooldownTimer - dt)
            if (cooldownTimer <= 0f) {
                pressed = false
            }
        }
    }

    fun tryActivate(): Boolean {
        if (cooldownTimer > 0f) return false
        pressed = true
        cooldownTimer = retriggerCooldownSec
        return true
    }
}

class TimedDoor(
    val id: Int,
    val col: Int,
    val topRow: Int,
    val bottomRow: Int,
    val openDurationSec: Float = 4.5f
) {
    var isOpen: Boolean = false
        private set
    var openProgress: Float = 0f
        private set
    private var openTimer: Float = 0f

    val remainingRatio: Float
        get() = if (isOpen && openDurationSec > 0.01f) {
            (openTimer / openDurationSec).coerceIn(0f, 1f)
        } else {
            0f
        }

    fun open() {
        isOpen = true
        openTimer = openDurationSec
    }

    fun reset() {
        isOpen = false
        openProgress = 0f
        openTimer = 0f
    }

    fun step(dt: Float) {
        if (isOpen) {
            openProgress = min(1f, openProgress + dt * 4.2f)
            openTimer = max(0f, openTimer - dt)
            if (openTimer <= 0f) {
                isOpen = false
            }
        } else if (openProgress > 0f) {
            openProgress = max(0f, openProgress - dt * 3.5f)
        }
    }
}

class TrapMechanismCoordinator {
    val crushers = mutableListOf<TrapCrusher>()
    val hiddenBlades = mutableListOf<HiddenBlade>()
    val rotatingBlades = mutableListOf<RotatingBlade>()
    val pressurePlates = mutableListOf<PressurePlate>()
    val timedDoors = mutableListOf<TimedDoor>()

    fun clearAndLoad(
        crusherList: List<TrapCrusher>,
        bladeList: List<HiddenBlade>,
        sawList: List<RotatingBlade>,
        plateList: List<PressurePlate>,
        doorList: List<TimedDoor>
    ) {
        crushers.clear()
        crushers.addAll(crusherList)
        for (i in crushers.indices) crushers[i].reset()

        hiddenBlades.clear()
        hiddenBlades.addAll(bladeList)
        for (i in hiddenBlades.indices) hiddenBlades[i].reset()

        rotatingBlades.clear()
        rotatingBlades.addAll(sawList)
        for (i in rotatingBlades.indices) rotatingBlades[i].reset()

        pressurePlates.clear()
        pressurePlates.addAll(plateList)
        for (i in pressurePlates.indices) pressurePlates[i].reset()

        timedDoors.clear()
        timedDoors.addAll(doorList)
        for (i in timedDoors.indices) timedDoors[i].reset()
    }

    fun resetTransientOnRespawn() {
        for (i in crushers.indices) crushers[i].reset()
        for (i in hiddenBlades.indices) hiddenBlades[i].reset()
        for (i in rotatingBlades.indices) rotatingBlades[i].reset()
        for (i in pressurePlates.indices) pressurePlates[i].reset()
        for (i in timedDoors.indices) timedDoors[i].reset()
    }

    fun snapshotRenderPositions() {
        for (i in crushers.indices) crushers[i].snapshotRenderPositions()
        for (i in rotatingBlades.indices) rotatingBlades[i].snapshotRenderPositions()
    }

    fun step(
        dt: Float,
        dragonX: Float,
        dragonY: Float,
        session: LevelSessionManager,
        onHazardHit: () -> Unit,
        onShake: (Float) -> Unit,
        onBurst: (Float, Float, ParticleKind, Int) -> Unit,
        onTrapTriggered: (Int) -> Unit,
        enemies: List<BasicEnemy> = emptyList()
    ) {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val dLeft = dragonX + 1.2f
        val dRight = dragonX + GameConstants.DRAGON_WIDTH - 1.2f
        val dTop = dragonY + 1.2f
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT - 1.0f

        // 1. Pressure plates -> open timed doors / trigger traps
        for (i in pressurePlates.indices) {
            val plate = pressurePlates[i]
            plate.stepCooldown(dt)
            val px = plate.col * ts
            val py = plate.row * ts
            var overlaps = dRight > px && dLeft < px + ts &&
                dBottom >= py + ts - 6f && dTop < py + ts + 2f
            if (!overlaps && plate.detectsEnemies) {
                for (j in enemies.indices) {
                    val e = enemies[j]
                    if (e.isPermanentlyDead) continue
                    val eRight = e.x + e.width
                    val eBottom = e.y + e.height
                    if (eRight > px && e.x < px + ts &&
                        eBottom >= py + ts - 6f && e.y < py + ts + 2f
                    ) {
                        overlaps = true
                        break
                    }
                }
            }
            if (overlaps && plate.tryActivate()) {
                for (doorId in plate.targetDoorIds) {
                    for (j in timedDoors.indices) {
                        if (timedDoors[j].id == doorId) timedDoors[j].open()
                    }
                }
                for (crusherId in plate.targetCrusherIds) {
                    for (j in crushers.indices) {
                        if (crushers[j].id == crusherId) crushers[j].trigger()
                    }
                }
                for (bladeId in plate.targetBladeIds) {
                    for (j in hiddenBlades.indices) {
                        if (hiddenBlades[j].id == bladeId) hiddenBlades[j].trigger()
                    }
                }
                onBurst(px + ts * 0.5f, py + ts - 2f, ParticleKind.SPARK, 6)
                session.emit(GameplayEvent.TrapTriggered(plate.id))
                onTrapTriggered(plate.id)
            }
        }

        // 2. Timed doors
        for (i in timedDoors.indices) {
            timedDoors[i].step(dt)
        }

        // 3. Crushers
        for (i in crushers.indices) {
            val cr = crushers[i]
            if (cr.step(dt)) {
                onShake(0.10f)
                onBurst(cr.x + cr.width * 0.5f, cr.y + cr.height, ParticleKind.WOOD_ASH, 6)
                session.emit(GameplayEvent.TrapTriggered(cr.id))
                onTrapTriggered(cr.id)
            }
            if (dRight > cr.x + 1f && dLeft < cr.x + cr.width - 1f &&
                dBottom > cr.y + 1f && dTop < cr.y + cr.height - 1f
            ) {
                onHazardHit()
            }
        }

        // 4. Hidden blades
        for (i in hiddenBlades.indices) {
            val blade = hiddenBlades[i]
            if (blade.step(dt)) {
                session.emit(GameplayEvent.TrapTriggered(blade.id))
                onTrapTriggered(blade.id)
            }
            if (blade.extensionRatio > 0.25f) {
                val activeH = blade.maxHeight * blade.extensionRatio
                val topY = blade.y - activeH
                if (dRight > blade.x + 1f && dLeft < blade.x + blade.width - 1f &&
                    dBottom > topY + 1f && dTop < blade.y
                ) {
                    onHazardHit()
                }
            }
        }

        // 5. Rotating saw blades
        for (i in rotatingBlades.indices) {
            val saw = rotatingBlades[i]
            saw.step(dt)
            val closestX = saw.x.coerceIn(dLeft, dRight)
            val closestY = saw.y.coerceIn(dTop, dBottom)
            val dx = saw.x - closestX
            val dy = saw.y - closestY
            val effR = max(2f, saw.radius - 1.8f)
            if (dx * dx + dy * dy <= effR * effR) {
                onHazardHit()
            }
        }
    }
}
