package com.dragonking.android.core

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
    var phase: CrusherPhase = CrusherPhase.IDLE
    private var timer: Float = 0f
    private var progress: Float = 0f

    fun reset() {
        x = baseX
        y = baseY
        prevX = baseX
        prevY = baseY
        phase = CrusherPhase.IDLE
        timer = if (plateTriggeredOnly) 0f else (phaseOffset % max(0.1f, idleSec))
        progress = 0f
    }

    fun triggerFromPlate() {
        if (phase == CrusherPhase.IDLE) {
            phase = CrusherPhase.TELEGRAPH_SHAKE
            timer = telegraphSec
        }
    }

    fun snapshotRenderPositions() {
        prevX = x
        prevY = y
    }

    fun step(dt: Float) {
        when (phase) {
            CrusherPhase.IDLE -> {
                if (!plateTriggeredOnly) {
                    timer += dt
                    if (timer >= idleSec) {
                        timer = telegraphSec
                        phase = CrusherPhase.TELEGRAPH_SHAKE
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
                val stepFrac = if (travelDistance > 0.1f) (extendSpeed * dt) / travelDistance else 1f
                progress = min(1f, progress + stepFrac)
                if (progress >= 1f) {
                    phase = CrusherPhase.HOLD_EXTENDED
                    timer = holdExtendedSec
                }
            }
            CrusherPhase.HOLD_EXTENDED -> {
                timer -= dt
                if (timer <= 0f) {
                    phase = CrusherPhase.RETRACTING
                }
            }
            CrusherPhase.RETRACTING -> {
                val stepFrac = if (travelDistance > 0.1f) (retractSpeed * dt) / travelDistance else 1f
                progress = max(0f, progress - stepFrac)
                if (progress <= 0f) {
                    phase = CrusherPhase.IDLE
                    timer = 0f
                }
            }
        }
        val offset = progress * travelDistance * directionSign
        x = if (horizontal) baseX + offset else baseX
        y = if (horizontal) baseY else baseY + offset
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
    var extensionRatio: Float = 0f
    private var timer: Float = 0f

    fun reset() {
        phase = HiddenBladePhase.RETRACTED
        extensionRatio = 0f
        timer = if (plateTriggeredOnly) 0f else (phaseOffset % max(0.1f, retractedSec))
    }

    fun triggerFromPlate() {
        if (phase == HiddenBladePhase.RETRACTED) {
            phase = HiddenBladePhase.WARNING_GLINT
            timer = warningSec
        }
    }

    fun step(dt: Float) {
        when (phase) {
            HiddenBladePhase.RETRACTED -> {
                extensionRatio = max(0f, extensionRatio - dt * 6f)
                if (!plateTriggeredOnly) {
                    timer += dt
                    if (timer >= retractedSec) {
                        phase = HiddenBladePhase.WARNING_GLINT
                        timer = warningSec
                    }
                }
            }
            HiddenBladePhase.WARNING_GLINT -> {
                timer -= dt
                if (timer <= 0f) {
                    phase = HiddenBladePhase.EXTENDED
                    timer = extendedSec
                }
            }
            HiddenBladePhase.EXTENDED -> {
                extensionRatio = min(1f, extensionRatio + dt * 10f)
                timer -= dt
                if (timer <= 0f) {
                    phase = HiddenBladePhase.RETRACTED
                    timer = 0f
                }
            }
        }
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
        progress = (phaseOffset % 1f).coerceIn(0f, 1f)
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
        val dist = kotlin.math.hypot(maxX - minX, maxY - minY)
        if (dist > 0.5f && travelSpeed > 0f) {
            progress += dir * (travelSpeed * dt / dist)
            if (progress >= 1f) {
                progress = 1f
                dir = -1f
            } else if (progress <= 0f) {
                progress = 0f
                dir = 1f
            }
            x = minX + (maxX - minX) * progress
            y = minY + (maxY - minY) * progress
        }
        angleRad += spinSpeedRad * dt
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
    var cooldownTimer: Float = 0f

    fun reset() {
        pressed = false
        cooldownTimer = 0f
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
    var openProgress: Float = 0f
    private var openTimer: Float = 0f

    val remainingRatio: Float
        get() = if (!isOpen || openDurationSec <= 0f) 0f else (openTimer / openDurationSec).coerceIn(0f, 1f)

    fun reset() {
        isOpen = false
        openProgress = 0f
        openTimer = 0f
    }

    fun open() {
        isOpen = true
        openTimer = openDurationSec
    }

    fun step(dt: Float) {
        if (isOpen) {
            openProgress = min(1f, openProgress + dt * 4f)
            openTimer -= dt
            if (openTimer <= 0f) {
                isOpen = false
                openTimer = 0f
            }
        } else {
            openProgress = max(0f, openProgress - dt * 3f)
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
        for (c in crushers) c.reset()

        hiddenBlades.clear()
        hiddenBlades.addAll(bladeList)
        for (b in hiddenBlades) b.reset()

        rotatingBlades.clear()
        rotatingBlades.addAll(sawList)
        for (s in rotatingBlades) s.reset()

        pressurePlates.clear()
        pressurePlates.addAll(plateList)
        for (p in pressurePlates) p.reset()

        timedDoors.clear()
        timedDoors.addAll(doorList)
        for (d in timedDoors) d.reset()
    }

    fun resetTransientOnRespawn() {
        for (c in crushers) c.reset()
        for (b in hiddenBlades) b.reset()
        for (s in rotatingBlades) s.reset()
        for (p in pressurePlates) p.reset()
    }

    fun snapshotRenderPositions() {
        for (c in crushers) c.snapshotRenderPositions()
        for (s in rotatingBlades) s.snapshotRenderPositions()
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
        enemies: List<BasicEnemy>
    ) {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val dLeft = dragonX + 1f
        val dRight = dragonX + GameConstants.DRAGON_WIDTH - 1f
        val dTop = dragonY + 1f
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT - 1f

        for (plate in pressurePlates) {
            if (plate.cooldownTimer > 0f) plate.cooldownTimer = max(0f, plate.cooldownTimer - dt)
            val px = plate.col * ts
            val py = plate.row * ts + ts - 6f
            var steppedOn = dRight > px && dLeft < px + ts && dBottom > py && dTop < plate.row * ts + ts
            if (!steppedOn && plate.detectsEnemies) {
                for (e in enemies) {
                    if (e.isPermanentlyDead) continue
                    if (e.x + e.width > px && e.x < px + ts && e.y + e.height > py && e.y < plate.row * ts + ts) {
                        steppedOn = true
                        break
                    }
                }
            }
            plate.pressed = steppedOn
            if (steppedOn && plate.cooldownTimer <= 0f) {
                plate.cooldownTimer = plate.retriggerCooldownSec
                for (doorId in plate.targetDoorIds) {
                    timedDoors.firstOrNull { it.id == doorId }?.open()
                }
                for (crId in plate.targetCrusherIds) {
                    crushers.firstOrNull { it.id == crId }?.triggerFromPlate()
                }
                for (bId in plate.targetBladeIds) {
                    hiddenBlades.firstOrNull { it.id == bId }?.triggerFromPlate()
                }
                onBurst(px + ts * 0.5f, py, ParticleKind.SPARK, 6)
                onTrapTriggered(plate.id)
                session.emit(GameplayEvent.TrapTriggered(plate.id))
            }
        }

        for (door in timedDoors) {
            door.step(dt)
        }

        for (cr in crushers) {
            val prevPhase = cr.phase
            cr.step(dt)
            if (prevPhase == CrusherPhase.EXTENDING && cr.phase == CrusherPhase.HOLD_EXTENDED) {
                onShake(0.10f)
            }
            if (cr.phase == CrusherPhase.EXTENDING || cr.phase == CrusherPhase.HOLD_EXTENDED) {
                if (dRight > cr.x + 1f && dLeft < cr.x + cr.width - 1f &&
                    dBottom > cr.y + 1f && dTop < cr.y + cr.height - 1f
                ) {
                    onHazardHit()
                }
            }
        }

        for (blade in hiddenBlades) {
            blade.step(dt)
            if (blade.extensionRatio > 0.35f) {
                val h = blade.maxHeight * blade.extensionRatio
                if (dRight > blade.x + 1f && dLeft < blade.x + blade.width - 1f &&
                    dBottom > blade.y - h && dTop < blade.y
                ) {
                    onHazardHit()
                }
            }
        }

        for (saw in rotatingBlades) {
            saw.step(dt)
            val cx = saw.x.coerceIn(dLeft, dRight)
            val cy = saw.y.coerceIn(dTop, dBottom)
            val dx = saw.x - cx
            val dy = saw.y - cy
            val r = max(2f, saw.radius - 1.5f)
            if (dx * dx + dy * dy <= r * r) {
                onHazardHit()
            }
        }
    }
}
