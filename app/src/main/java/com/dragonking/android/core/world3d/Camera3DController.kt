package com.dragonking.android.core.world3d

import com.dragonking.android.core.GameConstants
import com.dragonking.android.settings.ViewDistance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Full 3D third-person chase camera controller.
 * - Tracks dragon position smoothly behind along [yawRad] and [pitchRad] with zero jitter.
 * - Never auto-rotates yaw or pitch unless user input supplies [deltaYawRad] / [deltaPitchRad].
 * - Prevents clipping through walls, terrain, cliffs, pillars, gates, and dungeon ceilings
 *   via 3D segment raycast pull-in against [World3DLevel].
 */
class Camera3DController {
    var yawRad: Float = GameConstants.CAMERA_DEFAULT_YAW
        private set
    var pitchRad: Float = GameConstants.CAMERA_DEFAULT_PITCH
        private set
    var baseDistance: Float = GameConstants.CAMERA_DIST_NORMAL
        private set
    var effectiveDistance: Float = GameConstants.CAMERA_DIST_NORMAL
        private set

    var targetX: Float = 0f
        private set
    var targetY: Float = 2.6f
        private set
    var targetZ: Float = 0f
        private set

    var posX: Float = 0f
        private set
    var posY: Float = 10f
        private set
    var posZ: Float = -GameConstants.CAMERA_DIST_NORMAL
        private set

    fun setViewDistance(distance: ViewDistance) {
        baseDistance = when (distance) {
            ViewDistance.CLOSE -> GameConstants.CAMERA_DIST_CLOSE
            ViewDistance.NORMAL -> GameConstants.CAMERA_DIST_NORMAL
            ViewDistance.FAR -> GameConstants.CAMERA_DIST_FAR
        }
        effectiveDistance = baseDistance
    }

    fun snapTo(
        dragonX: Float,
        dragonY: Float,
        dragonZ: Float,
        world: World3DLevel?,
        resetAngles: Boolean = true
    ) {
        if (resetAngles) {
            yawRad = GameConstants.CAMERA_DEFAULT_YAW
            pitchRad = GameConstants.CAMERA_DEFAULT_PITCH
        }
        targetX = dragonX
        targetY = dragonY + 2.8f
        targetZ = dragonZ
        updateCameraPosition(dt = 1f, world = world, immediate = true)
    }

    fun step(
        dt: Float,
        dragonX: Float,
        dragonY: Float,
        dragonZ: Float,
        deltaYawRad: Float,
        deltaPitchRad: Float,
        world: World3DLevel?
    ) {
        if (deltaYawRad != 0f) {
            yawRad = wrapAngle(yawRad + deltaYawRad)
        }
        if (deltaPitchRad != 0f) {
            pitchRad = (pitchRad + deltaPitchRad).coerceIn(
                GameConstants.CAMERA_PITCH_MIN,
                GameConstants.CAMERA_PITCH_MAX
            )
        }

        // Smooth exponential target follow (zero jitter across 30/60/90 FPS)
        val alphaXZ = 1f - exp(-14f * dt)
        val alphaY = 1f - exp(-10f * dt)
        val desiredTargetX = dragonX
        val desiredTargetY = dragonY + 2.8f
        val desiredTargetZ = dragonZ

        targetX += (desiredTargetX - targetX) * alphaXZ
        targetY += (desiredTargetY - targetY) * alphaY
        targetZ += (desiredTargetZ - targetZ) * alphaXZ

        updateCameraPosition(dt = dt, world = world, immediate = false)
    }

    private fun updateCameraPosition(
        dt: Float,
        world: World3DLevel?,
        immediate: Boolean
    ) {
        // Camera forward on XZ = (sin(yaw), cos(yaw)), so behind target is -forward
        val cosP = cos(pitchRad)
        val sinP = sin(pitchRad)
        val sinY = sin(yawRad)
        val cosY = cos(yawRad)

        val dirX = -sinY * cosP
        val dirY = sinP
        val dirZ = -cosY * cosP

        val desiredX = targetX + dirX * baseDistance
        val desiredY = targetY + dirY * baseDistance
        val desiredZ = targetZ + dirZ * baseDistance

        var allowedDist = baseDistance
        if (world != null) {
            val hitT = world.raycastCameraOcclusion(
                targetX, targetY, targetZ,
                desiredX, desiredY, desiredZ
            )
            if (hitT < 0.999f) {
                allowedDist = (baseDistance * hitT - 0.65f).coerceIn(1.2f, baseDistance)
            }
        }

        if (immediate || allowedDist < effectiveDistance) {
            // Pull in rapidly when blocked by wall/ceiling to prevent frame clipping
            effectiveDistance = allowedDist
        } else {
            val recoverAlpha = 1f - exp(-7.5f * dt)
            effectiveDistance += (allowedDist - effectiveDistance) * recoverAlpha
        }

        posX = targetX + dirX * effectiveDistance
        posY = targetY + dirY * effectiveDistance
        posZ = targetZ + dirZ * effectiveDistance

        // Prevent camera clipping below sandbox plane or local floor when world is null
        val minCamY = if (world == null) 0.85f else (world.pitY + 1.2f)
        if (posY < minCamY) {
            posY = minCamY
        }
        val dx = posX - targetX
        val dy = posY - targetY
        val dz = posZ - targetZ
        val actualDist = sqrt(dx * dx + dy * dy + dz * dz)
        if (actualDist < 3.5f && world == null) {
            posY = targetY + 1.5f
        }
    }

    private fun wrapAngle(rad: Float): Float {
        val twoPi = (PI * 2.0).toFloat()
        var w = (rad + PI.toFloat()) % twoPi
        if (w < 0f) w += twoPi
        return w - PI.toFloat()
    }
}
