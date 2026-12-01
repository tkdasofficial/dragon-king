package com.dragonking.android.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class CrusherPhase {
    OPEN_IDLE,
    TELEGRAPH_SHAKE,
    EXTENDING,
    HOLD_EXTENDED,
    RETRACTING
}

/**
 * Timed Crusher OR Moving Crushing Wall (when [horizontal] is true).
 * Includes clear pre-crush telegraph vibration before slamming closed.
 */
data class TrapCrusher(
    val id: Int,
    val baseX: Float,
    val baseY: Float,
    val width: Float,
    val height: Float,
    val travelDistance: Float,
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
    var progress: Float = 0f
    var phase: CrusherPhase = CrusherPhase.OPEN_IDLE
    var timer: Float = idleSec
    var triggerArmed: Boolean = false

    fun reset() {
        x = baseX
        y = baseY
        prevX = baseX
        prevY = baseY
        progress = 0f
        phase = CrusherPhase.OPEN_IDLE
        timer = max(0.05f, idleSec - (phaseOffset % max(0.2f, idleSec)))
        triggerArmed = false
    }

    fun triggerMultiStage() {
        if (phase == CrusherPhase.OPEN_IDLE) {
            triggerArmed = true
            phase = CrusherPhase.TELEGRAPH_SHAKE
            timer = telegraphSec
        }
    }

    fun snapshotRenderPosition() {
        prevX = x
        prevY = y
    }

    fun step(dt: Float): Boolean {
        var slammedThisStep = false
        when (phase) {
            CrusherPhase.OPEN_IDLE -> {
                if (!plateTriggeredOnly) {
                    timer = max(0f, timer - dt)
                    if (timer <= 0f) {
                        phase = CrusherPhase.TELEGRAPH_SHAKE
                        timer = telegraphSec
                    }
                }
            }
            CrusherPhase.TELEGRAPH_SHAKE -> {
                timer = max(0f, timer - dt)
                if (timer <= 0f) {
                    phase = CrusherPhase.EXTENDING
                }
            }
            CrusherPhase.EXTENDING -> {
                val delta = (extendSpeed * dt) / max(1f, travelDistance)
                progress = min(1f, progress + delta)
                if (progress >= 1f) {
                    phase = CrusherPhase.HOLD_EXTENDED
                    timer = holdExtendedSec
                    slammedThisStep = true
                }
            }
            CrusherPhase.HOLD_EXTENDED -> {
                timer = max(0f, timer - dt)
                if (timer <= 0f) {
                    phase = CrusherPhase.RETRACTING
                }
            }
            CrusherPhase.RETRACTING -> {
                val delta = (retractSpeed * dt) / max(1f, travelDistance)
                progress = max(0f, progress - delta)
                if (progress <= 0f) {
                    phase = CrusherPhase.OPEN_IDLE
                    timer = idleSec
                    triggerArmed = false
                }
            }
        }
        val offset = progress * travelDistance * directionSign
        if (horizontal) {
            x = baseX + offset
            y = baseY
        } else {
            x = baseX
            y = baseY + offset
        }
        return slammedThisStep
    }
}

enum class HiddenBladePhase {
    RETRACTED,
    WARNING_GLINT,
    EXTENDED
}

/**
 * Floor/wall concealed blade slit that telegraphs via crimson/steel glint before snapping out.
 */
data class HiddenBlade(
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
    var timer: Float = retractedSec
    var extensionRatio: Float = 0f

    val isLethal: Boolean
        get() = phase == HiddenBladePhase.EXTENDED && extensionRatio > 0.45f

    fun reset() {
        phase = HiddenBladePhase.RETRACTED
        timer = max(0.05f, retractedSec - (phaseOffset % max(0.2f, retractedSec)))
        extensionRatio = 0f
    }

    fun triggerMultiStage() {
        if (phase == HiddenBladePhase.RETRACTED) {
            phase = HiddenBladePhase.WARNING_GLINT
            timer = warningSec
        }
    }

    fun step(dt: Float) {
        when (phase) {
            HiddenBladePhase.RETRACTED -> {
                extensionRatio = max(0f, extensionRatio - dt * 8f)
                if (!plateTriggeredOnly) {
                    timer = max(0f, timer - dt)
                    if (timer <= 0f) {
                        phase = HiddenBladePhase.WARNING_GLINT
                        timer = warningSec
                    }
                }
            }
            HiddenBladePhase.WARNING_GLINT -> {
                timer = max(0f, timer - dt)
                if (timer <= 0f) {
                    phase = HiddenBladePhase.EXTENDED
                    timer = extendedSec
                }
            }
            HiddenBladePhase.EXTENDED -> {
                extensionRatio = min(1f, extensionRatio + dt * 11f)
                timer = max(0f, timer - dt)
                if (timer <= 0f) {
                    phase = HiddenBladePhase.RETRACTED
                    timer = retractedSec
                }
            }
        }
    }
}

/**
 * Spinning saw blade (fixed pivot or oscillating along rail track).
 */
data class RotatingBlade(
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
    private var t: Float = phaseOffset

    fun reset() {
        t = phaseOffset
        updateCoords()
        prevX = x
        prevY = y
        angleRad = 0f
    }

    fun snapshotRenderPosition() {
        prevX = x
        prevY = y
    }

    fun step(dt: Float) {
        val distX = maxX - minX
        val distY = maxY - minY
        val dist = kotlin.math.sqrt(distX * distX + distY * distY)
        if (dist > 1f && travelSpeed > 0f) {
            t += (dt * travelSpeed / dist) * PI.toFloat()
        }
        updateCoords()
        angleRad = (angleRad + spinSpeedRad * dt) % (2f * PI.toFloat())
    }

    private fun updateCoords() {
        val k = 0.5f - 0.5f * cos(t)
        x = minX + (maxX - minX) * k
        y = minY + (maxY - minY) * k
    }
}

/**
 * Timed mechanical door that holds open for [openDurationSec] when unlocked by a pressure plate.
 */
data class TimedDoor(
    val id: Int,
    val col: Int,
    val topRow: Int,
    val bottomRow: Int,
    val openDurationSec: Float = 4.5f
) {
    var isOpen: Boolean = false
    var openTimer: Float = 0f
    var openProgress: Float = 0f

    val remainingRatio: Float
        get() = if (!isOpen || openDurationSec <= 0f) 0f else (openTimer / openDurationSec).coerceIn(0f, 1f)

    fun reset() {
        isOpen = false
        openTimer = 0f
        openProgress = 0f
    }

    fun activate() {
        isOpen = true
        openTimer = openDurationSec
    }

    fun step(dt: Float) {
        if (isOpen) {
            openTimer = max(0f, openTimer - dt)
            openProgress = min(1f, openProgress + dt * 5f)
            if (openTimer <= 0f) {
                isOpen = false
            }
        } else {
            openProgress = max(0f, openProgress - dt * 4f)
        }
    }
}

/**
 * Floor pressure plate linking player weight -> multi-stage trap chains and/or timed doors.
 */
data class PressurePlate(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetDoorIds: List<Int> = emptyList(),
    val targetCrusherIds: List<Int> = emptyList(),
    val targetBladeIds: List<Int> = emptyList(),
    val retriggerCooldownSec: Float = 2.0f
) {
    var pressed: Boolean = false
    var cooldownTimer: Float = 0f

    fun reset() {
        pressed = false
        cooldownTimer = 0f
    }

    fun step(dt: Float) {
        if (cooldownTimer > 0f) {
            cooldownTimer = max(0f, cooldownTimer - dt)
            if (cooldownTimer <= 0f) {
                pressed = false
            }
        }
    }
}

/**
 * Coordinates all Level 3+ and Level 4 torture mechanisms cleanly.
 */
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
        crushers.clear(); crushers.addAll(crusherList); crushers.forEach { it.reset() }
        hiddenBlades.clear(); hiddenBlades.addAll(bladeList); hiddenBlades.forEach { it.reset() }
        rotatingBlades.clear(); rotatingBlades.addAll(sawList); rotatingBlades.forEach { it.reset() }
        pressurePlates.clear(); pressurePlates.addAll(plateList); pressurePlates.forEach { it.reset() }
        timedDoors.clear(); timedDoors.addAll(doorList); timedDoors.forEach { it.reset() }
    }

    fun resetTransientOnRespawn() {
        crushers.forEach { it.reset() }
        hiddenBlades.forEach { it.reset() }
        pressurePlates.forEach { it.reset() }
        timedDoors.forEach { it.reset() }
    }

    fun snapshotRenderPositions() {
        for (i in crushers.indices) crushers[i].snapshotRenderPosition()
        for (i in rotatingBlades.indices) rotatingBlades[i].snapshotRenderPosition()
    }

    fun step(
        dt: Float,
        dragonX: Float,
        dragonY: Float,
        session: LevelSessionManager,
        onHazardHit: () -> Unit,
        onShake: (Float) -> Unit,
        onBurst: (Float, Float, ParticleKind, Int) -> Unit,
        onTrapTriggered: (Int) -> Unit
    ) {
        val dLeft = dragonX + 1.5f
        val dRight = dragonX + GameConstants.DRAGON_WIDTH - 1.5f
        val dTop = dragonY + 1.5f
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT - 1f
        val ts = GameConstants.TILE_SIZE.toFloat()

        for (i in pressurePlates.indices) {
            val plate = pressurePlates[i]
            plate.step(dt)
            val px = plate.col * ts
            val py = plate.row * ts + ts - 4f
            val stepped = dRight > px + 1f && dLeft < px + ts - 1f &&
                dBottom >= py - 2f && dTop <= py + 6f
            if (stepped && plate.cooldownTimer <= 0f) {
                plate.pressed = true
                plate.cooldownTimer = plate.retriggerCooldownSec
                for (d in timedDoors.indices) {
                    if (timedDoors[d].id in plate.targetDoorIds) {
                        timedDoors[d].activate()
                    }
                }
                for (c in crushers.indices) {
                    if (crushers[c].id in plate.targetCrusherIds) {
                        crushers[c].triggerMultiStage()
                    }
                }
                for (b in hiddenBlades.indices) {
                    if (hiddenBlades[b].id in plate.targetBladeIds) {
                        hiddenBlades[b].triggerMultiStage()
                    }
                }
                onBurst(px + ts * 0.5f, py, ParticleKind.SPARK, 6)
                onTrapTriggered(plate.id)
                session.emit(GameplayEvent.TrapTriggered(plate.id))
            }
        }

        for (i in timedDoors.indices) {
            timedDoors[i].step(dt)
        }

        for (i in crushers.indices) {
            val cr = crushers[i]
            val slammed = cr.step(dt)
            if (slammed) {
                onShake(0.11f)
                onBurst(cr.x + cr.width * 0.5f, cr.y + cr.height, ParticleKind.WOOD_ASH, 7)
            }
            if (dRight > cr.x + 1f && dLeft < cr.x + cr.width - 1f &&
                dBottom > cr.y + 1f && dTop < cr.y + cr.height - 1f
            ) {
                onHazardHit()
            }
        }

        for (i in hiddenBlades.indices) {
            val blade = hiddenBlades[i]
            blade.step(dt)
            if (blade.isLethal) {
                val h = blade.maxHeight * blade.extensionRatio
                val top = blade.y - h
                if (dRight > blade.x + 1f && dLeft < blade.x + blade.width - 1f &&
                    dBottom > top && dTop < blade.y
                ) {
                    onHazardHit()
                }
            }
        }

        for (i in rotatingBlades.indices) {
            val saw = rotatingBlades[i]
            saw.step(dt)
            val cx = saw.x.coerceIn(dLeft, dRight)
            val cy = saw.y.coerceIn(dTop, dBottom)
            val dx = saw.x - cx
            val dy = saw.y - cy
            val effR = max(3f, saw.radius - 2f)
            if (dx * dx + dy * dy <= effR * effR) {
                onHazardHit()
            }
        }
    }
}
