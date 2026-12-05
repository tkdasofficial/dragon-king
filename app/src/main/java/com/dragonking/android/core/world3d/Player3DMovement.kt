package com.dragonking.android.core.world3d

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.LevelSessionManager
import com.dragonking.android.core.PlayerMovementState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Full 3D character movement & collision controller (+Y up, +Z camera forward at yaw = 0).
 * Handles:
 * - Camera-relative 360-degree analog directional movement
 * - Smooth shortest-angle dragon body yaw orientation
 * - Walk vs continuous Run toggle/hold speed
 * - Calibrated single jump (~8.4u) and capped double jump (~15.0u) deterministic across 30/60/90 FPS
 * - Walkable 3D ramps, AABB step-ups, walls, closed gates/doors, breakable blockers, & moving platform carry
 */
class Player3DMovement {
    var x: Float = 0f
        private set
    var y: Float = 0f
        private set
    var z: Float = 0f
        private set

    var prevX: Float = 0f
        private set
    var prevY: Float = 0f
        private set
    var prevZ: Float = 0f
        private set

    var vx: Float = 0f
        private set
    var vy: Float = 0f
        private set
    var vz: Float = 0f
        private set

    var yawRad: Float = 0f
        private set
    var isRunning: Boolean = false
        private set
    var onGround: Boolean = true
        private set
    var movementState: PlayerMovementState = PlayerMovementState.GROUNDED
        private set
    var coyoteTimer: Float = 0f
        private set
    var jumpBufferTimer: Float = 0f
        private set
    var jumpsRemaining: Int = GameConstants.MAX_JUMPS
        private set
    var doubleJumpWingBoostTimer: Float = 0f
        private set
    var ridingPlatformId: Int = -1
        private set

    fun reset(spawnX: Float, spawnY: Float, spawnZ: Float, spawnYawRad: Float = 0f) {
        x = spawnX
        y = spawnY
        z = spawnZ
        prevX = spawnX
        prevY = spawnY
        prevZ = spawnZ
        vx = 0f
        vy = 0f
        vz = 0f
        yawRad = spawnYawRad
        isRunning = false
        onGround = true
        movementState = PlayerMovementState.GROUNDED
        coyoteTimer = GameConstants.COYOTE_TIME
        jumpBufferTimer = 0f
        jumpsRemaining = GameConstants.MAX_JUMPS
        doubleJumpWingBoostTimer = 0f
        ridingPlatformId = -1
    }

    fun respawnAt(spawnX: Float, spawnY: Float, spawnZ: Float, spawnYawRad: Float = 0f) {
        reset(spawnX, spawnY, spawnZ, spawnYawRad)
    }

    fun applyHitKnockback(fromX: Float, fromZ: Float) {
        val dx = x - fromX
        val dz = z - fromZ
        val len = hypot(dx, dz)
        val nx = if (len > 0.01f) dx / len else -sin(yawRad)
        val nz = if (len > 0.01f) dz / len else -cos(yawRad)
        vx = nx * 16f
        vz = nz * 16f
        vy = 18f
        onGround = false
        movementState = PlayerMovementState.AIRBORNE
    }

    fun freezeOnVictory() {
        vx = 0f
        vy = 0f
        vz = 0f
        isRunning = false
        movementState = PlayerMovementState.GROUNDED
    }

    fun markDead() {
        vx = 0f
        vy = 0f
        vz = 0f
        isRunning = false
    }

    fun step(
        dt: Float,
        input: InputState,
        cameraYawRad: Float,
        holdToJump: Boolean,
        world: World3DLevel?,
        session: LevelSessionManager,
        onDoubleJumpBurst: (Float, Float, Float) -> Unit
    ) {
        prevX = x
        prevY = y
        prevZ = z

        // Carry along moving platform from previous frame
        if (world != null && onGround && ridingPlatformId >= 0) {
            val plat = world.movingPlatforms.firstOrNull { it.id == ridingPlatformId }
            if (plat != null) {
                x += plat.dx
                y += plat.dy
                z += plat.dz
            }
        }

        // Camera-relative directional movement vector
        // At cameraYaw = 0: forward = (+0, +1) -> +Z; right = (-1, +0) -> -X
        var stickX = input.moveX
        var stickY = input.moveY
        if (abs(stickX) < 0.001f && (input.moveLeft || input.moveRight)) {
            stickX = (if (input.moveRight) 1f else 0f) - (if (input.moveLeft) 1f else 0f)
        }
        val mag = hypot(stickX, stickY)
        val hasInput = mag > 0.05f
        if (mag > 1f) {
            stickX /= mag
            stickY /= mag
        }

        val forwardX = sin(cameraYawRad)
        val forwardZ = cos(cameraYawRad)
        val rightX = -cos(cameraYawRad)
        val rightZ = sin(cameraYawRad)

        val worldDirX = if (hasInput) forwardX * stickY + rightX * stickX else 0f
        val worldDirZ = if (hasInput) forwardZ * stickY + rightZ * stickX else 0f
        val worldDirLen = hypot(worldDirX, worldDirZ)
        val normDirX = if (worldDirLen > 0.001f) worldDirX / worldDirLen else 0f
        val normDirZ = if (worldDirLen > 0.001f) worldDirZ / worldDirLen else 0f

        isRunning = input.runHeld && hasInput
        val maxSpeed = if (isRunning) GameConstants.RUN_SPEED_3D else GameConstants.WALK_SPEED_3D
        val speedScale = if (hasInput) mag.coerceIn(0f, 1f) else 0f
        val targetVx = normDirX * maxSpeed * speedScale
        val targetVz = normDirZ * maxSpeed * speedScale

        val accel = if (onGround) GameConstants.ACCEL_GROUND_3D else GameConstants.ACCEL_AIR_3D
        val decel = if (onGround) GameConstants.DECEL_GROUND_3D else GameConstants.DECEL_AIR_3D
        val rate = if (hasInput) accel else decel

        vx = approach(vx, targetVx, rate * dt)
        vz = approach(vz, targetVz, rate * dt)

        // Smooth dragon body orientation toward movement direction
        if (hasInput && worldDirLen > 0.05f) {
            val targetYaw = atan2(normDirX, normDirZ)
            yawRad = rotateTowardAngle(yawRad, targetYaw, GameConstants.DRAGON_TURN_RATE_RAD * dt)
        }

        // Coyote time & jump buffer
        if (onGround) {
            coyoteTimer = GameConstants.COYOTE_TIME
            jumpsRemaining = GameConstants.MAX_JUMPS
        } else {
            coyoteTimer = max(0f, coyoteTimer - dt)
        }

        val wantsHoldJump = holdToJump && input.jumpHeld
        val wantsHoldDoubleJump = wantsHoldJump && !onGround && coyoteTimer <= 0f && jumpsRemaining > 0 && vy < 0f
        if (input.jumpJustPressed) {
            jumpBufferTimer = GameConstants.JUMP_BUFFER_TIME
        } else if (wantsHoldJump && (onGround || coyoteTimer > 0f || wantsHoldDoubleJump)) {
            jumpBufferTimer = GameConstants.JUMP_BUFFER_TIME
        } else {
            jumpBufferTimer = max(0f, jumpBufferTimer - dt)
        }

        if (jumpBufferTimer > 0f) {
            if (onGround || coyoteTimer > 0f) {
                vy = GameConstants.JUMP_3D_VELOCITY
                onGround = false
                coyoteTimer = 0f
                jumpBufferTimer = 0f
                jumpsRemaining = GameConstants.MAX_JUMPS - 1
                ridingPlatformId = -1
                movementState = PlayerMovementState.AIRBORNE
                session.emit(GameplayEvent.PlayerJumped(1))
            } else if (jumpsRemaining > 0 && (input.jumpJustPressed || wantsHoldDoubleJump)) {
                vy = GameConstants.DOUBLE_JUMP_3D_VELOCITY
                jumpsRemaining = (jumpsRemaining - 1).coerceAtLeast(0)
                jumpBufferTimer = 0f
                doubleJumpWingBoostTimer = GameConstants.DOUBLE_JUMP_WING_BOOST_TIME
                ridingPlatformId = -1
                movementState = PlayerMovementState.AIRBORNE
                session.emit(GameplayEvent.PlayerJumped(2))
                onDoubleJumpBurst(x, y + 1.0f, z)
            }
        }

        if (doubleJumpWingBoostTimer > 0f) {
            doubleJumpWingBoostTimer = max(0f, doubleJumpWingBoostTimer - dt)
        }

        // Apply horizontal movement & 3D solid push-out
        x += vx * dt
        z += vz * dt
        if (world != null) {
            resolveHorizontalCollisions(world)
        }

        // Apply vertical midpoint integration for exact 30/60/90 FPS consistency
        val oldVy = vy
        val nextVy = max(GameConstants.MAX_FALL_SPEED_3D, oldVy + GameConstants.GRAVITY_3D * dt)
        y += 0.5f * (oldVy + nextVy) * dt
        vy = nextVy

        val wasOnGround = onGround
        resolveVerticalCollisions(world)

        if (!wasOnGround && onGround) {
            session.emit(GameplayEvent.PlayerLanded)
        }
        movementState = if (onGround) PlayerMovementState.GROUNDED else PlayerMovementState.AIRBORNE
    }

    private fun resolveHorizontalCollisions(world: World3DLevel) {
        val r = GameConstants.DRAGON_3D_RADIUS
        val footStepMinY = y + GameConstants.STEP_UP_MAX_3D
        val topY = y + GameConstants.DRAGON_3D_HEIGHT

        world.forEachChunkNearZ(z - 12f, z + 12f) { chunk ->
            val solids = chunk.solids
            for (i in solids.indices) {
                val b = solids[i]
                if (b.decorativeOnly) continue
                if (b.maxY <= footStepMinY || b.minY >= topY) continue
                pushOutSphereVsBoxXZ(b.minX, b.minZ, b.maxX, b.maxZ, r)
            }
        }

        for (i in world.gates.indices) {
            val g = world.gates[i]
            if (!g.isSolid) continue
            if (g.maxY <= footStepMinY || g.minY >= topY) continue
            pushOutSphereVsBoxXZ(g.minX, g.minZ, g.maxX, g.maxZ, r)
        }

        for (i in world.timedDoors.indices) {
            val d = world.timedDoors[i]
            if (!d.isSolid) continue
            if (d.maxY <= footStepMinY || d.minY >= topY) continue
            pushOutSphereVsBoxXZ(d.minX, d.minZ, d.maxX, d.maxZ, r)
        }

        for (i in world.breakables.indices) {
            val prop = world.breakables[i]
            if (prop.broken) continue
            if (prop.y + prop.height <= footStepMinY || prop.y >= topY) continue
            pushOutSphereVsBoxXZ(
                prop.x - prop.halfW, prop.z - prop.halfD,
                prop.x + prop.halfW, prop.z + prop.halfD,
                r
            )
        }
    }

    private fun pushOutSphereVsBoxXZ(minX: Float, minZ: Float, maxX: Float, maxZ: Float, r: Float) {
        val closestX = x.coerceIn(minX, maxX)
        val closestZ = z.coerceIn(minZ, maxZ)
        val dx = x - closestX
        val dz = z - closestZ
        val distSq = dx * dx + dz * dz
        if (distSq >= r * r) return

        if (distSq > 1e-6f) {
            val dist = kotlin.math.sqrt(distSq)
            val push = r - dist
            val nx = dx / dist
            val nz = dz / dist
            x += nx * push
            z += nz * push
            val vn = vx * nx + vz * nz
            if (vn < 0f) {
                vx -= nx * vn
                vz -= nz * vn
            }
        } else {
            val penLeft = abs(x - minX)
            val penRight = abs(maxX - x)
            val penFront = abs(z - minZ)
            val penBack = abs(maxZ - z)
            val minPen = minOf(penLeft, penRight, penFront, penBack)
            when (minPen) {
                penLeft -> { x = minX - r; if (vx > 0f) vx = 0f }
                penRight -> { x = maxX + r; if (vx < 0f) vx = 0f }
                penFront -> { z = minZ - r; if (vz > 0f) vz = 0f }
                else -> { z = maxZ + r; if (vz < 0f) vz = 0f }
            }
        }
    }

    private fun resolveVerticalCollisions(world: World3DLevel?) {
        if (world == null) {
            // 3D Sandbox infinite ground plane at y = 0
            if (y <= 0f && vy <= 0f) {
                y = 0f
                vy = 0f
                onGround = true
            } else if (y > 0.05f) {
                onGround = false
            }
            ridingPlatformId = -1
            return
        }

        val r = GameConstants.DRAGON_3D_RADIUS * 0.78f
        val headY = y + GameConstants.DRAGON_3D_HEIGHT
        var bestFloorY = Float.NEGATIVE_INFINITY
        var landedPlatformId = -1
        var hitCeilingY = Float.POSITIVE_INFINITY

        val stepMaxY = y + GameConstants.STEP_UP_MAX_3D + max(0f, prevY - y)

        world.forEachChunkNearZ(z - 12f, z + 12f) { chunk ->
            val solids = chunk.solids
            for (i in solids.indices) {
                val b = solids[i]
                if (b.decorativeOnly) continue
                if (!b.containsXZ(x, z, r)) continue
                // Floor support
                if (b.maxY <= stepMaxY && vy <= 1.5f) {
                    if (b.maxY > bestFloorY) {
                        bestFloorY = b.maxY
                        landedPlatformId = -1
                    }
                }
                // Ceiling check
                if (b.minY >= prevY + GameConstants.DRAGON_3D_HEIGHT - 0.5f && headY > b.minY && vy > 0f) {
                    if (b.minY < hitCeilingY) {
                        hitCeilingY = b.minY
                    }
                }
            }

            val ramps = chunk.ramps
            for (i in ramps.indices) {
                val rp = ramps[i]
                if (!rp.containsXZ(x, z, r * 0.7f)) continue
                val surfY = rp.surfaceYAt(z)
                if (surfY <= stepMaxY + 0.6f && vy <= 4.0f) {
                    if (surfY > bestFloorY) {
                        bestFloorY = surfY
                        landedPlatformId = -1
                    }
                }
            }
        }

        for (i in world.movingPlatforms.indices) {
            val p = world.movingPlatforms[i]
            val pMinX = p.x - p.halfW - r
            val pMaxX = p.x + p.halfW + r
            val pMinZ = p.z - p.halfD - r
            val pMaxZ = p.z + p.halfD + r
            if (x in pMinX..pMaxX && z in pMinZ..pMaxZ) {
                val pTop = p.y + p.height
                if (pTop <= stepMaxY + 0.45f && vy <= 3.0f) {
                    if (pTop > bestFloorY) {
                        bestFloorY = pTop
                        landedPlatformId = p.id
                    }
                }
            }
        }

        if (hitCeilingY < Float.POSITIVE_INFINITY) {
            y = hitCeilingY - GameConstants.DRAGON_3D_HEIGHT
            if (vy > 0f) vy = 0f
        }

        if (bestFloorY > Float.NEGATIVE_INFINITY && y <= bestFloorY + 0.08f && vy <= 1.5f) {
            y = bestFloorY
            vy = 0f
            onGround = true
            ridingPlatformId = landedPlatformId
        } else {
            onGround = false
            ridingPlatformId = -1
        }
    }

    private fun approach(current: Float, target: Float, maxDelta: Float): Float {
        val diff = target - current
        return if (abs(diff) <= maxDelta) target else current + if (diff > 0f) maxDelta else -maxDelta
    }

    private fun rotateTowardAngle(current: Float, target: Float, maxStep: Float): Float {
        val twoPi = (PI * 2.0).toFloat()
        var diff = (target - current) % twoPi
        if (diff > PI.toFloat()) diff -= twoPi
        if (diff < -PI.toFloat()) diff += twoPi
        return if (abs(diff) <= maxStep) wrapAngle(target) else wrapAngle(current + if (diff > 0f) maxStep else -maxStep)
    }

    private fun wrapAngle(rad: Float): Float {
        val twoPi = (PI * 2.0).toFloat()
        var w = (rad + PI.toFloat()) % twoPi
        if (w < 0f) w += twoPi
        return w - PI.toFloat()
    }
}
