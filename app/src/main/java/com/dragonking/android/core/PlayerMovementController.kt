package com.dragonking.android.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Explicit player locomotion & lifecycle states for deterministic physics and animation transitions.
 */
enum class PlayerMovementState {
    GROUNDED,
    JUMPING,
    AIRBORNE,
    FALLING,
    LANDING,
    DEAD,
    RESPAWNING
}

/**
 * Centralized player physics, deterministic jump controller, swept AABB tile collision resolver,
 * and moving-platform surface contact system.
 *
 * Guarantees:
 * - Deterministic single-jump height (~57.5px, 60% of 95.7px baseline) and double-jump peak (~115px,
 *   120% of baseline) independent of tap duration or render FPS (30/60/90).
 * - Reliable jump input buffering cleared immediately upon consumption.
 * - Valid landing & jump reset strictly require true top-surface contact (main ground, static
 *   floating platforms, or moving platforms) — wall-side grazing never teleports or resets jumps.
 * - Downward moving-platform support probe prevents lift flicker/drop.
 */
class PlayerMovementController {
    var x: Float = 32f
    var y: Float = 140f
    var prevX: Float = 32f
    var prevY: Float = 140f
    var vx: Float = 0f
    var vy: Float = 0f
    var facingRight: Boolean = true
    var onGround: Boolean = false
    var movementState: PlayerMovementState = PlayerMovementState.GROUNDED
    var coyoteTimer: Float = 0f
    var jumpBufferTimer: Float = 0f
    var jumpsRemaining: Int = GameConstants.MAX_JUMPS
    var doubleJumpWingBoostTimer: Float = 0f
    var ridingPlatformId: Int = -1
    private var firstJumpElapsed: Float = 99f
    private var firstJumpUncutVy: Float = 0f

    fun reset(spawnX: Float, spawnY: Float, groundedInitially: Boolean = false) {
        x = spawnX
        y = spawnY
        prevX = spawnX
        prevY = spawnY
        vx = 0f
        vy = 0f
        facingRight = true
        onGround = groundedInitially
        movementState = if (groundedInitially) PlayerMovementState.GROUNDED else PlayerMovementState.FALLING
        coyoteTimer = if (groundedInitially) GameConstants.COYOTE_TIME else 0f
        jumpBufferTimer = 0f
        jumpsRemaining = GameConstants.MAX_JUMPS
        doubleJumpWingBoostTimer = 0f
        ridingPlatformId = -1
        firstJumpElapsed = 99f
        firstJumpUncutVy = 0f
    }

    fun respawnAt(spawnX: Float, spawnY: Float) {
        x = spawnX
        y = spawnY
        prevX = spawnX
        prevY = spawnY
        vx = 0f
        vy = 0f
        facingRight = true
        onGround = false
        movementState = PlayerMovementState.RESPAWNING
        coyoteTimer = 0f
        jumpBufferTimer = 0f
        jumpsRemaining = GameConstants.MAX_JUMPS
        doubleJumpWingBoostTimer = 0f
        ridingPlatformId = -1
        firstJumpElapsed = 99f
        firstJumpUncutVy = 0f
    }

    fun freezeOnVictory() {
        vx = 0f
        vy = 0f
        jumpBufferTimer = 0f
        movementState = if (onGround) PlayerMovementState.GROUNDED else PlayerMovementState.AIRBORNE
    }

    fun markDead() {
        vx = 0f
        vy = 0f
        jumpBufferTimer = 0f
        coyoteTimer = 0f
        ridingPlatformId = -1
        onGround = false
        movementState = PlayerMovementState.DEAD
    }

    fun applyHitKnockback(facingRight: Boolean) {
        vy = -140f
        vx = if (facingRight) -80f else 80f
        onGround = false
        coyoteTimer = 0f
        movementState = PlayerMovementState.JUMPING
    }

    fun step(
        dt: Float,
        input: InputState,
        holdToJump: Boolean,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        worldWidth: Float,
        movingPlatforms: List<MovingPlatform>,
        session: LevelSessionManager,
        onDoubleJumpBurst: (Float, Float) -> Unit
    ) {
        val wasOnGround = onGround

        if (doubleJumpWingBoostTimer > 0f) {
            doubleJumpWingBoostTimer = max(0f, doubleJumpWingBoostTimer - dt)
        }

        // 0. Carry Dragon cleanly if riding a Moving Platform
        if (ridingPlatformId >= 0) {
            val carrier = movingPlatforms.firstOrNull { it.id == ridingPlatformId }
            if (carrier != null) {
                x = (x + carrier.dx).coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
                y += carrier.dy
            } else {
                ridingPlatformId = -1
            }
        }

        // 1. Horizontal Movement (snappy ground traction, responsive air control)
        val moveDir = (if (input.moveRight) 1f else 0f) - (if (input.moveLeft) 1f else 0f)
        if (moveDir != 0f) {
            facingRight = moveDir > 0f
            val accel = if (onGround) GameConstants.MOVE_ACCEL_GROUND else GameConstants.MOVE_ACCEL_AIR
            vx += moveDir * accel * dt
            vx = vx.coerceIn(-GameConstants.MAX_RUN_SPEED, GameConstants.MAX_RUN_SPEED)
        } else {
            val decel = if (onGround) GameConstants.MOVE_DECEL_GROUND else GameConstants.MOVE_DECEL_AIR
            if (abs(vx) <= decel * dt) {
                vx = 0f
            } else {
                vx -= sign(vx) * decel * dt
            }
        }

        // 2. Coyote Time, Controlled Jump Buffer & Deterministic Double Jump
        if (onGround) {
            coyoteTimer = GameConstants.COYOTE_TIME
            jumpsRemaining = GameConstants.MAX_JUMPS
            firstJumpElapsed = 99f
            firstJumpUncutVy = 0f
        } else {
            if (coyoteTimer > 0f) {
                coyoteTimer = max(0f, coyoteTimer - dt)
            }
            if (firstJumpElapsed < 99f) {
                firstJumpElapsed += dt
            }
            if (firstJumpUncutVy < 0f) {
                firstJumpUncutVy = min(0f, firstJumpUncutVy + GameConstants.GRAVITY_UP * dt)
            }
            if (coyoteTimer <= 0f && jumpsRemaining >= GameConstants.MAX_JUMPS) {
                jumpsRemaining = GameConstants.MAX_JUMPS - 1
            }
        }

        if (input.jumpJustPressed || (holdToJump && input.jumpHeld && onGround)) {
            jumpBufferTimer = GameConstants.JUMP_BUFFER_TIME
        } else if (jumpBufferTimer > 0f) {
            jumpBufferTimer = max(0f, jumpBufferTimer - dt)
        }

        val holdMidAirDoubleJump =
            holdToJump && input.jumpHeld && !onGround && jumpsRemaining > 0 && vy >= -12f

        var jumpedThisStep = false
        if (jumpBufferTimer > 0f && coyoteTimer > 0f) {
            // Deterministic primary jump velocity — invariant across tap durations & FPS
            vy = GameConstants.JUMP_VELOCITY
            onGround = false
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            ridingPlatformId = -1
            jumpsRemaining = GameConstants.MAX_JUMPS - 1
            firstJumpElapsed = 0f
            firstJumpUncutVy = GameConstants.JUMP_VELOCITY
            movementState = PlayerMovementState.JUMPING
            jumpedThisStep = true
            session.emit(GameplayEvent.PlayerJumped(jumpNumber = 1))
        } else if ((input.jumpJustPressed || holdMidAirDoubleJump) && !onGround && jumpsRemaining > 0) {
            val remainingUpVy = if (firstJumpElapsed <= 0.22f) {
                min(vy, firstJumpUncutVy)
            } else {
                min(vy, 0f)
            }
            val dj = GameConstants.DOUBLE_JUMP_VELOCITY
            vy = -sqrt(remainingUpVy * remainingUpVy + dj * dj)
            jumpsRemaining = (jumpsRemaining - 1).coerceAtLeast(0)
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            firstJumpElapsed = 99f
            firstJumpUncutVy = 0f
            doubleJumpWingBoostTimer = GameConstants.DOUBLE_JUMP_WING_BOOST_TIME
            movementState = PlayerMovementState.JUMPING
            jumpedThisStep = true
            onDoubleJumpBurst(x + GameConstants.DRAGON_WIDTH * 0.5f, y + GameConstants.DRAGON_HEIGHT - 2f)
            session.emit(GameplayEvent.PlayerJumped(jumpNumber = 2))
        }

        // 3. Asymmetric Gravity (crisp apex + fast fall)
        val gravity = if (vy < 0f) GameConstants.GRAVITY_UP else GameConstants.GRAVITY_DOWN
        vy = min(GameConstants.MAX_FALL_SPEED, vy + gravity * dt)

        // 4. Move & Resolve X Collisions (swept against solid tiles and strictly side-blocking platforms)
        prevX = x
        x += vx * dt
        x = x.coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
        resolveHorizontalCollisions(grid, levelRows, levelCols, movingPlatforms)

        // 5. Move & Resolve Y Collisions + Downward Support Probe (only top surfaces restore ground!)
        prevY = y
        y += vy * dt
        var landedOnSurface = resolveVerticalCollisions(grid, levelRows, levelCols, movingPlatforms)
        if (!landedOnSurface && !jumpedThisStep && vy >= 0f) {
            landedOnSurface = probeSurfaceSupport(grid, levelRows, levelCols, movingPlatforms)
        }

        if (landedOnSurface) {
            onGround = true
            jumpsRemaining = GameConstants.MAX_JUMPS
            coyoteTimer = GameConstants.COYOTE_TIME
            movementState = if (!wasOnGround) {
                session.emit(GameplayEvent.PlayerLanded)
                PlayerMovementState.LANDING
            } else {
                PlayerMovementState.GROUNDED
            }
        } else {
            onGround = false
            ridingPlatformId = -1
            movementState = when {
                vy < -40f -> PlayerMovementState.JUMPING
                vy <= 35f -> PlayerMovementState.AIRBORNE
                else -> PlayerMovementState.FALLING
            }
        }
    }

    private fun resolveHorizontalCollisions(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        movingPlatforms: List<MovingPlatform>
    ) {
        val ts = GameConstants.TILE_SIZE
        val leftCol = (x / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((x + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (y / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((y + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                if (grid[r][c].solid) {
                    if (vx > 0f) {
                        x = c * ts - GameConstants.DRAGON_WIDTH
                        vx = 0f
                    } else if (vx < 0f) {
                        x = (c + 1) * ts.toFloat()
                        vx = 0f
                    }
                }
            }
        }

        // Only collide horizontally against moving platform sides when the player's feet are
        // genuinely below the platform's landing surface (prevents edge-landing rejection).
        val feetY = y + GameConstants.DRAGON_HEIGHT
        for (mp in movingPlatforms) {
            val overlapX = x + GameConstants.DRAGON_WIDTH > mp.x && x < mp.x + mp.width
            val overlapSideY = feetY > mp.y + 4.5f && y < mp.y + mp.height - 1f
            if (overlapX && overlapSideY) {
                if (vx > 0f && prevX + GameConstants.DRAGON_WIDTH <= mp.x + 4f) {
                    x = mp.x - GameConstants.DRAGON_WIDTH
                    vx = 0f
                } else if (vx < 0f && prevX >= mp.x + mp.width - 4f) {
                    x = mp.x + mp.width
                    vx = 0f
                }
            }
        }
    }

    private fun resolveVerticalCollisions(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        movingPlatforms: List<MovingPlatform>
    ): Boolean {
        val ts = GameConstants.TILE_SIZE
        val leftCol = (x / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((x + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (y / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((y + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        var landed = false
        var bestFloorY = Float.POSITIVE_INFINITY
        var bestCeilingY = Float.NEGATIVE_INFINITY
        val prevFeet = prevY + GameConstants.DRAGON_HEIGHT

        for (r in topRow..bottomRow) {
            val tileTop = r * ts.toFloat()
            val tileBottom = (r + 1) * ts.toFloat()
            for (c in leftCol..rightCol) {
                if (grid[r][c].solid) {
                    if (vy >= 0f && prevFeet <= tileTop + 4.5f) {
                        if (tileTop < bestFloorY) {
                            bestFloorY = tileTop
                        }
                        landed = true
                    } else if (vy < 0f && prevY >= tileBottom - 4.5f) {
                        if (tileBottom > bestCeilingY) {
                            bestCeilingY = tileBottom
                        }
                    }
                }
            }
        }

        if (landed) {
            y = bestFloorY - GameConstants.DRAGON_HEIGHT
            vy = 0f
            ridingPlatformId = -1
        } else if (bestCeilingY.isFinite()) {
            y = bestCeilingY
            vy = 0f
            firstJumpUncutVy = 0f
        }

        for (mp in movingPlatforms) {
            val overlapX = x + GameConstants.DRAGON_WIDTH > mp.x + 0.25f && x < mp.x + mp.width - 0.25f
            if (!overlapX) continue

            val landingTolerance = mp.y + 5.5f + abs(mp.dy)
            val currentFeet = y + GameConstants.DRAGON_HEIGHT
            val overlapsTop = currentFeet >= mp.y - 0.5f && y < mp.y + mp.height
            if (vy >= 0f && overlapsTop && prevFeet <= landingTolerance) {
                if (!landed || mp.y <= bestFloorY) {
                    y = mp.y - GameConstants.DRAGON_HEIGHT
                    vy = 0f
                    ridingPlatformId = mp.id
                    bestFloorY = mp.y
                    landed = true
                }
            } else {
                val overlapsBottom = currentFeet > mp.y && y < mp.y + mp.height
                if (vy < 0f && overlapsBottom && prevY >= mp.y + mp.height - 5.5f - abs(mp.dy)) {
                    y = mp.y + mp.height
                    vy = 0f
                    firstJumpUncutVy = 0f
                }
            }
        }

        return landed
    }

    /**
     * Probes ~1.5px below the player's feet so standing still on flat ground, floating platforms,
     * or descending moving platforms preserves grounded contact without waiting for gravity penetration.
     */
    private fun probeSurfaceSupport(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        movingPlatforms: List<MovingPlatform>
    ): Boolean {
        val ts = GameConstants.TILE_SIZE
        val feetY = y + GameConstants.DRAGON_HEIGHT
        val probeRow = ((feetY + 1.25f) / ts).toInt()
        if (probeRow in 0 until levelRows) {
            val tileTop = probeRow * ts.toFloat()
            if (abs(feetY - tileTop) <= 1.5f) {
                val leftCol = (x / ts).toInt().coerceIn(0, levelCols - 1)
                val rightCol = ((x + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
                for (c in leftCol..rightCol) {
                    if (grid[probeRow][c].solid) {
                        y = tileTop - GameConstants.DRAGON_HEIGHT
                        vy = 0f
                        ridingPlatformId = -1
                        return true
                    }
                }
            }
        }

        for (mp in movingPlatforms) {
            val overlapX = x + GameConstants.DRAGON_WIDTH > mp.x + 0.25f && x < mp.x + mp.width - 0.25f
            if (!overlapX) continue
            val stickMargin = 2.0f + max(0f, mp.dy)
            if (feetY >= mp.y - 1.0f && feetY <= mp.y + stickMargin) {
                y = mp.y - GameConstants.DRAGON_HEIGHT
                vy = 0f
                ridingPlatformId = mp.id
                return true
            }
        }

        return false
    }
}
