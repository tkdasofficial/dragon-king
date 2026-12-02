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
    SWIMMING,
    GLIDING,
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
    var ridingCartId: Int = -1
    var standingCollapsingPlatformId: Int = -1
    var isUnderwater: Boolean = false
    var activeWaterZoneId: Int = -1
    var oxygenSeconds: Float = MAX_OXYGEN_SEC
    var isGliding: Boolean = false
    var isFreefalling: Boolean = false
    var inThermalUpdraft: Boolean = false
    var currentWindForceX: Float = 0f
    var currentWindForceY: Float = 0f
    var currentWindWarning: Float = 0f
    private var oxygenDrainDamageTimer: Float = 0f
    private var waterExitJumping: Boolean = false
    private var firstJumpElapsed: Float = 99f
    private var firstJumpUncutVy: Float = 0f

    val oxygenRatio: Float
        get() = (oxygenSeconds / MAX_OXYGEN_SEC).coerceIn(0f, 1f)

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
        ridingCartId = -1
        standingCollapsingPlatformId = -1
        isUnderwater = false
        activeWaterZoneId = -1
        oxygenSeconds = MAX_OXYGEN_SEC
        oxygenDrainDamageTimer = 0f
        waterExitJumping = false
        isGliding = false
        isFreefalling = false
        inThermalUpdraft = false
        currentWindForceX = 0f
        currentWindForceY = 0f
        currentWindWarning = 0f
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
        ridingCartId = -1
        standingCollapsingPlatformId = -1
        isUnderwater = false
        activeWaterZoneId = -1
        oxygenSeconds = MAX_OXYGEN_SEC
        oxygenDrainDamageTimer = 0f
        waterExitJumping = false
        isGliding = false
        isFreefalling = false
        inThermalUpdraft = false
        currentWindForceX = 0f
        currentWindForceY = 0f
        currentWindWarning = 0f
        firstJumpElapsed = 99f
        firstJumpUncutVy = 0f
    }

    fun freezeOnVictory() {
        vx = 0f
        vy = 0f
        jumpBufferTimer = 0f
        isGliding = false
        isFreefalling = false
        inThermalUpdraft = false
        movementState = if (onGround) PlayerMovementState.GROUNDED else PlayerMovementState.AIRBORNE
    }

    fun markDead() {
        vx = 0f
        vy = 0f
        jumpBufferTimer = 0f
        coyoteTimer = 0f
        ridingPlatformId = -1
        ridingCartId = -1
        standingCollapsingPlatformId = -1
        isUnderwater = false
        waterExitJumping = false
        isGliding = false
        isFreefalling = false
        inThermalUpdraft = false
        onGround = false
        movementState = PlayerMovementState.DEAD
    }

    fun applyHitKnockback(facingRight: Boolean) {
        vy = -140f
        vx = if (facingRight) -80f else 80f
        onGround = false
        coyoteTimer = 0f
        isGliding = false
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
        onDoubleJumpBurst: (Float, Float) -> Unit,
        collapsingPlatforms: List<CollapsingPlatform> = emptyList(),
        lockedGates: List<LockedGate> = emptyList(),
        destructibles: List<DestructibleObject> = emptyList(),
        timedDoors: List<TimedDoor> = emptyList(),
        waterZones: List<WaterZone> = emptyList(),
        windZones: List<WindZone> = emptyList(),
        glideZones: List<GlideZone> = emptyList(),
        onOxygenDepletedTick: () -> Unit = {},
        onSplashEntered: (Int) -> Unit = {},
        thermalUpdrafts: List<ThermalUpdraftZone> = emptyList(),
        forgeCarts: List<ForgeCart> = emptyList()
    ) {
        val wasOnGround = onGround
        val wasUnderwater = isUnderwater

        if (doubleJumpWingBoostTimer > 0f) {
            doubleJumpWingBoostTimer = max(0f, doubleJumpWingBoostTimer - dt)
        }

        // 0. Carry Dragon cleanly if riding a Moving Platform or Forge Cart (wall-clamped)
        var carrierDx = 0f
        if (ridingPlatformId >= 0) {
            val carrier = movingPlatforms.firstOrNull { it.id == ridingPlatformId }
            if (carrier != null) {
                carrierDx = carrier.dx
                x = (x + carrier.dx).coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
                y += carrier.dy
            } else {
                ridingPlatformId = -1
            }
        } else if (ridingCartId >= 0) {
            val cart = forgeCarts.firstOrNull { it.id == ridingCartId }
            if (cart != null) {
                carrierDx = cart.dx
                x = (x + cart.dx).coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
            } else {
                ridingCartId = -1
            }
        }
        if (carrierDx != 0f) {
            resolveCarrierHorizontalClamp(carrierDx, grid, levelRows, levelCols, lockedGates, destructibles, timedDoors)
        }

        // 0b. Evaluate active Water, Wind, Glide, and Thermal Updraft zones around Dragon center
        val centerX = x + GameConstants.DRAGON_WIDTH * 0.5f
        val centerY = y + GameConstants.DRAGON_HEIGHT * 0.5f
        val waterZone = waterZones.firstOrNull { it.containsCenter(centerX, centerY) }
        val windZone = windZones.firstOrNull { it.containsCenter(centerX, centerY) }
        val glideZone = glideZones.firstOrNull { it.containsCenter(centerX, centerY) }
        val thermalUpdraft = thermalUpdrafts.firstOrNull { it.containsCenter(centerX, centerY) }
        inThermalUpdraft = thermalUpdraft != null

        currentWindForceX = windZone?.forceX ?: 0f
        currentWindForceY = windZone?.forceY ?: 0f
        currentWindWarning = windZone?.warningIntensity ?: 0f

        if (waterZone != null) {
            isUnderwater = true
            activeWaterZoneId = waterZone.id
            isGliding = false
            isFreefalling = false
            if (!wasUnderwater && !waterExitJumping) {
                vy *= 0.42f
                onSplashEntered(waterZone.id)
                session.emit(GameplayEvent.SplashEntered(waterZone.id))
            }

            // Air recharge near surface or inside air pockets
            val nearSurface = (centerY - waterZone.surfaceY) <= 10f
            val inAirPocket = waterZone.airPockets.any { ap ->
                val adx = centerX - ap.x
                val ady = centerY - ap.y
                adx * adx + ady * ady <= ap.radius * ap.radius
            }
            if (nearSurface || inAirPocket) {
                oxygenSeconds = min(MAX_OXYGEN_SEC, oxygenSeconds + dt * 4.2f)
                oxygenDrainDamageTimer = 0f
            } else {
                oxygenSeconds = max(0f, oxygenSeconds - dt)
                if (oxygenSeconds <= 0f) {
                    oxygenDrainDamageTimer += dt
                    if (oxygenDrainDamageTimer >= 1.25f) {
                        oxygenDrainDamageTimer = 0f
                        onOxygenDepletedTick()
                    }
                }
            }

            if (input.jumpJustPressed || (holdToJump && input.jumpHeld && onGround)) {
                jumpBufferTimer = GameConstants.JUMP_BUFFER_TIME
            } else if (jumpBufferTimer > 0f) {
                jumpBufferTimer = max(0f, jumpBufferTimer - dt)
            }

            // 4-way swimming locomotion + water currents + crisp surface exit jump
            val moveDir = (if (input.moveRight) 1f else 0f) - (if (input.moveLeft) 1f else 0f)
            if (moveDir != 0f) {
                facingRight = moveDir > 0f
                vx += moveDir * 240f * dt
            } else {
                vx *= (1f - min(1f, dt * 6.5f))
            }
            vx = (vx + waterZone.currentVx * dt * 2.2f).coerceIn(-96f, 96f)

            val shallowSurfaceFloor = onGround && (centerY - waterZone.surfaceY) <= 18f
            if ((nearSurface || shallowSurfaceFloor) && jumpBufferTimer > 0f) {
                vy = GameConstants.JUMP_VELOCITY * 0.84f
                waterExitJumping = true
                onGround = false
                coyoteTimer = 0f
                jumpBufferTimer = 0f
                jumpsRemaining = GameConstants.MAX_JUMPS - 1
                firstJumpElapsed = 0f
                firstJumpUncutVy = vy
                session.emit(GameplayEvent.PlayerJumped(jumpNumber = 1))
            } else if (waterExitJumping && vy < 0f) {
                // Preserve surface launch velocity until exiting water instead of clamping to -86f
                vy = min(GameConstants.MAX_FALL_SPEED, vy + GameConstants.GRAVITY_UP * 0.85f * dt)
            } else if (input.jumpJustPressed || input.jumpHeld) {
                waterExitJumping = false
                vy = max(-86f, vy - 260f * dt)
            } else {
                waterExitJumping = false
                vy = min(56f, vy + (34f + waterZone.currentVy) * dt)
            }

            prevX = x
            x = (x + vx * dt).coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
            resolveHorizontalCollisions(grid, levelRows, levelCols, movingPlatforms, lockedGates, destructibles, timedDoors)

            prevY = y
            y += vy * dt
            standingCollapsingPlatformId = -1
            var landedWater = resolveVerticalCollisions(
                grid, levelRows, levelCols, movingPlatforms, collapsingPlatforms, lockedGates, destructibles, timedDoors
            )
            if (!landedWater && !waterExitJumping && vy >= 0f) {
                landedWater = probeSurfaceSupport(
                    grid, levelRows, levelCols, movingPlatforms, collapsingPlatforms, destructibles
                )
            }
            onGround = landedWater
            if (landedWater) {
                waterExitJumping = false
                jumpsRemaining = GameConstants.MAX_JUMPS
                coyoteTimer = GameConstants.COYOTE_TIME
            } else if (!waterExitJumping) {
                jumpsRemaining = GameConstants.MAX_JUMPS
                coyoteTimer = GameConstants.COYOTE_TIME
            }
            movementState = if (waterExitJumping) PlayerMovementState.JUMPING else PlayerMovementState.SWIMMING
            return
        } else {
            isUnderwater = false
            waterExitJumping = false
            activeWaterZoneId = -1
            oxygenSeconds = min(MAX_OXYGEN_SEC, oxygenSeconds + dt * 5.0f)
            oxygenDrainDamageTimer = 0f
        }

        // 1. Horizontal Movement (snappy ground traction, responsive air/glide control + fair wind push)
        val moveDir = (if (input.moveRight) 1f else 0f) - (if (input.moveLeft) 1f else 0f)
        if (moveDir != 0f) {
            facingRight = moveDir > 0f
            val accel = when {
                onGround -> GameConstants.MOVE_ACCEL_GROUND
                glideZone != null && input.jumpHeld -> GameConstants.MOVE_ACCEL_AIR * 1.35f
                else -> GameConstants.MOVE_ACCEL_AIR
            }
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
        if (currentWindForceX != 0f) {
            val windScale = if (onGround) 0.24f else if (glideZone != null && input.jumpHeld) 0.95f else 0.65f
            vx = (vx + currentWindForceX * windScale * dt).coerceIn(-GameConstants.MAX_RUN_SPEED * 1.32f, GameConstants.MAX_RUN_SPEED * 1.32f)
        }

        // 2. Coyote Time, Controlled Jump Buffer & Deterministic Double Jump
        if (onGround) {
            coyoteTimer = GameConstants.COYOTE_TIME
            jumpsRemaining = GameConstants.MAX_JUMPS
            firstJumpElapsed = 99f
            firstJumpUncutVy = 0f
            isGliding = false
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
            val headroom = computeAvailableHeadroomPx(
                grid = grid,
                levelRows = levelRows,
                levelCols = levelCols,
                movingPlatforms = movingPlatforms,
                collapsingPlatforms = collapsingPlatforms,
                lockedGates = lockedGates,
                destructibles = destructibles,
                timedDoors = timedDoors
            )
            // Require >= 4.5px (> 1-tick upward travel at JUMP_VELOCITY) so tight overhangs never micro-hop or shake camera
            if (headroom >= 4.5f) {
                vy = GameConstants.JUMP_VELOCITY
                onGround = false
                isGliding = false
                coyoteTimer = 0f
                jumpBufferTimer = 0f
                ridingPlatformId = -1
                ridingCartId = -1
                jumpsRemaining = GameConstants.MAX_JUMPS - 1
                firstJumpElapsed = 0f
                firstJumpUncutVy = GameConstants.JUMP_VELOCITY
                movementState = PlayerMovementState.JUMPING
                jumpedThisStep = true
                session.emit(GameplayEvent.PlayerJumped(jumpNumber = 1))
            } else {
                // Ceiling directly overhead: consume buffer cleanly without a 1px micro-hop or camera twitch
                jumpBufferTimer = 0f
            }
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
            isGliding = false
            movementState = PlayerMovementState.JUMPING
            jumpedThisStep = true
            onDoubleJumpBurst(x + GameConstants.DRAGON_WIDTH * 0.5f, y + GameConstants.DRAGON_HEIGHT - 2f)
            session.emit(GameplayEvent.PlayerJumped(jumpNumber = 2))
        }

        // 3. Asymmetric Gravity + Designated Glide Zone Wing Lift + Thermal Updraft + Updraft Wind
        isGliding = glideZone != null && !onGround && input.jumpHeld && !jumpedThisStep && vy >= -22f
        if (thermalUpdraft != null) {
            isGliding = false
            vy = max(-thermalUpdraft.maxRiseSpeed, vy - thermalUpdraft.liftAccel * dt)
            onGround = false
            ridingPlatformId = -1
            ridingCartId = -1
        } else if (isGliding && glideZone != null) {
            val glideGravity = GameConstants.GRAVITY_DOWN * 0.22f
            val windLift = currentWindForceY * glideZone.liftMultiplier * 1.35f
            vy = min(56f, vy + (glideGravity + windLift) * dt).coerceAtLeast(-118f)
        } else {
            val gravity = if (vy < 0f) GameConstants.GRAVITY_UP else GameConstants.GRAVITY_DOWN
            val windLift = if (!onGround) currentWindForceY * 0.55f else 0f
            vy = min(GameConstants.MAX_FALL_SPEED, vy + (gravity + windLift) * dt)
        }

        // 4. Move & Resolve X Collisions (swept against solid tiles, closed gates/doors, destructibles, side-blocking platforms, forge carts)
        prevX = x
        x += vx * dt
        x = x.coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
        resolveHorizontalCollisions(grid, levelRows, levelCols, movingPlatforms, lockedGates, destructibles, timedDoors, forgeCarts)

        // 5. Move & Resolve Y Collisions + Downward Support Probe (only top surfaces restore ground!)
        prevY = y
        y += vy * dt
        standingCollapsingPlatformId = -1
        var landedOnSurface = resolveVerticalCollisions(
            grid, levelRows, levelCols, movingPlatforms, collapsingPlatforms, lockedGates, destructibles, timedDoors, forgeCarts
        )
        if (!landedOnSurface && !jumpedThisStep && vy >= 0f) {
            landedOnSurface = probeSurfaceSupport(grid, levelRows, levelCols, movingPlatforms, collapsingPlatforms, destructibles, forgeCarts)
        }

        if (landedOnSurface) {
            onGround = true
            isGliding = false
            isFreefalling = false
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
            ridingCartId = -1
            standingCollapsingPlatformId = -1
            isFreefalling = !isGliding && !inThermalUpdraft && vy > 135f
            movementState = when {
                isGliding -> PlayerMovementState.GLIDING
                vy < -40f -> PlayerMovementState.JUMPING
                vy <= 35f -> PlayerMovementState.AIRBORNE
                else -> PlayerMovementState.FALLING
            }
        }
    }

    private fun resolveCarrierHorizontalClamp(
        carrierDx: Float,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        lockedGates: List<LockedGate>,
        destructibles: List<DestructibleObject>,
        timedDoors: List<TimedDoor>
    ) {
        val ts = GameConstants.TILE_SIZE
        val leftCol = (x / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((x + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (y / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((y + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                if (grid[r][c].solid) {
                    if (carrierDx > 0f) {
                        x = c * ts - GameConstants.DRAGON_WIDTH
                    } else {
                        x = (c + 1) * ts.toFloat()
                    }
                }
            }
        }
        for (gate in lockedGates) {
            if (gate.isOpen) continue
            val gxLeft = gate.col * ts.toFloat()
            val gxRight = (gate.col + 1) * ts.toFloat()
            val gyTop = gate.topRow * ts.toFloat()
            val gyBottom = (gate.bottomRow + 1) * ts.toFloat()
            if (x + GameConstants.DRAGON_WIDTH > gxLeft && x < gxRight &&
                y + GameConstants.DRAGON_HEIGHT > gyTop && y < gyBottom
            ) {
                x = if (carrierDx > 0f) gxLeft - GameConstants.DRAGON_WIDTH else gxRight
            }
        }
        for (door in timedDoors) {
            if (door.isOpen || door.openProgress > 0.65f) continue
            val dxLeft = door.col * ts.toFloat()
            val dxRight = (door.col + 1) * ts.toFloat()
            val dyTop = door.topRow * ts.toFloat()
            val dyBottom = (door.bottomRow + 1) * ts.toFloat()
            if (x + GameConstants.DRAGON_WIDTH > dxLeft && x < dxRight &&
                y + GameConstants.DRAGON_HEIGHT > dyTop && y < dyBottom
            ) {
                x = if (carrierDx > 0f) dxLeft - GameConstants.DRAGON_WIDTH else dxRight
            }
        }
        val feetY = y + GameConstants.DRAGON_HEIGHT
        for (obj in destructibles) {
            if (!obj.isSolid) continue
            if (x + GameConstants.DRAGON_WIDTH > obj.x && x < obj.x + obj.width &&
                feetY > obj.y + 2f && y < obj.y + obj.height - 1f
            ) {
                x = if (carrierDx > 0f) obj.x - GameConstants.DRAGON_WIDTH else obj.x + obj.width
            }
        }
    }

    private fun resolveHorizontalCollisions(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        movingPlatforms: List<MovingPlatform>,
        lockedGates: List<LockedGate>,
        destructibles: List<DestructibleObject>,
        timedDoors: List<TimedDoor>,
        forgeCarts: List<ForgeCart> = emptyList()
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

        for (gate in lockedGates) {
            if (gate.isOpen) continue
            val gxLeft = gate.col * ts.toFloat()
            val gxRight = (gate.col + 1) * ts.toFloat()
            val gyTop = gate.topRow * ts.toFloat()
            val gyBottom = (gate.bottomRow + 1) * ts.toFloat()
            val overlapsY = y + GameConstants.DRAGON_HEIGHT > gyTop && y < gyBottom
            val overlapsX = x + GameConstants.DRAGON_WIDTH > gxLeft && x < gxRight
            if (overlapsX && overlapsY) {
                if (vx > 0f) {
                    x = gxLeft - GameConstants.DRAGON_WIDTH
                    vx = 0f
                } else if (vx < 0f) {
                    x = gxRight
                    vx = 0f
                }
            }
        }

        for (door in timedDoors) {
            if (door.isOpen || door.openProgress > 0.65f) continue
            val dxLeft = door.col * ts.toFloat()
            val dxRight = (door.col + 1) * ts.toFloat()
            val dyTop = door.topRow * ts.toFloat()
            val dyBottom = (door.bottomRow + 1) * ts.toFloat()
            if (x + GameConstants.DRAGON_WIDTH > dxLeft && x < dxRight &&
                y + GameConstants.DRAGON_HEIGHT > dyTop && y < dyBottom
            ) {
                if (vx > 0f) {
                    x = dxLeft - GameConstants.DRAGON_WIDTH
                    vx = 0f
                } else if (vx < 0f) {
                    x = dxRight
                    vx = 0f
                }
            }
        }

        val feetY = y + GameConstants.DRAGON_HEIGHT
        for (obj in destructibles) {
            if (!obj.isSolid) continue
            val overlapX = x + GameConstants.DRAGON_WIDTH > obj.x && x < obj.x + obj.width
            val overlapSideY = if (obj.isFloatingPlatform) {
                feetY > obj.y + 4.5f && y < obj.y + obj.height - 1f
            } else {
                feetY > obj.y + 2f && y < obj.y + obj.height - 1f
            }
            if (overlapX && overlapSideY) {
                if (vx > 0f && prevX + GameConstants.DRAGON_WIDTH <= obj.x + 4.5f) {
                    x = obj.x - GameConstants.DRAGON_WIDTH
                    vx = 0f
                } else if (vx < 0f && prevX >= obj.x + obj.width - 4.5f) {
                    x = obj.x + obj.width
                    vx = 0f
                }
            }
        }

        // Only collide horizontally against moving platform sides when the player's feet are
        // genuinely below the platform's landing surface (prevents edge-landing rejection).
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

        for (cart in forgeCarts) {
            val overlapX = x + GameConstants.DRAGON_WIDTH > cart.x && x < cart.x + cart.width
            val overlapSideY = feetY > cart.y + 4.5f && y < cart.y + cart.height - 1f
            if (overlapX && overlapSideY) {
                if (vx > 0f && prevX + GameConstants.DRAGON_WIDTH <= cart.x + 4f) {
                    x = cart.x - GameConstants.DRAGON_WIDTH
                    vx = 0f
                } else if (vx < 0f && prevX >= cart.x + cart.width - 4f) {
                    x = cart.x + cart.width
                    vx = 0f
                }
            }
        }
    }

    private fun resolveVerticalCollisions(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        movingPlatforms: List<MovingPlatform>,
        collapsingPlatforms: List<CollapsingPlatform>,
        lockedGates: List<LockedGate>,
        destructibles: List<DestructibleObject>,
        timedDoors: List<TimedDoor>,
        forgeCarts: List<ForgeCart> = emptyList()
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

        for (gate in lockedGates) {
            if (gate.isOpen) continue
            val gxLeft = gate.col * ts.toFloat()
            val gxRight = (gate.col + 1) * ts.toFloat()
            val gyTop = gate.topRow * ts.toFloat()
            val gyBottom = (gate.bottomRow + 1) * ts.toFloat()
            if (x + GameConstants.DRAGON_WIDTH > gxLeft && x < gxRight &&
                y + GameConstants.DRAGON_HEIGHT > gyTop && y < gyBottom
            ) {
                if (vy >= 0f && prevFeet <= gyTop + 4.5f) {
                    if (gyTop < bestFloorY) bestFloorY = gyTop
                    landed = true
                } else if (vy < 0f && prevY >= gyBottom - 4.5f) {
                    if (gyBottom > bestCeilingY) bestCeilingY = gyBottom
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
                    ridingCartId = -1
                    standingCollapsingPlatformId = -1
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

        for (cart in forgeCarts) {
            val overlapX = x + GameConstants.DRAGON_WIDTH > cart.x + 0.5f && x < cart.x + cart.width - 0.5f
            if (!overlapX) continue
            val currentFeet = y + GameConstants.DRAGON_HEIGHT
            val overlapsTop = currentFeet >= cart.y - 0.5f && y < cart.y + cart.height
            if (vy >= 0f && overlapsTop && prevFeet <= cart.y + 5.5f) {
                if (!landed || cart.y <= bestFloorY) {
                    y = cart.y - GameConstants.DRAGON_HEIGHT
                    vy = 0f
                    ridingPlatformId = -1
                    ridingCartId = cart.id
                    standingCollapsingPlatformId = -1
                    bestFloorY = cart.y
                    landed = true
                }
            }
        }

        for (cp in collapsingPlatforms) {
            if (!cp.isSolid) continue
            val overlapX = x + GameConstants.DRAGON_WIDTH > cp.x + 0.25f && x < cp.x + cp.width - 0.25f
            if (!overlapX) continue
            val currentFeet = y + GameConstants.DRAGON_HEIGHT
            val overlapsTop = currentFeet >= cp.y - 0.5f && y < cp.y + cp.height
            if (vy >= 0f && overlapsTop && prevFeet <= cp.y + 5.5f) {
                if (!landed || cp.y <= bestFloorY) {
                    y = cp.y - GameConstants.DRAGON_HEIGHT
                    vy = 0f
                    ridingPlatformId = -1
                    standingCollapsingPlatformId = cp.id
                    bestFloorY = cp.y
                    landed = true
                }
            }
        }

        for (door in timedDoors) {
            if (door.isOpen || door.openProgress > 0.65f) continue
            val gxLeft = door.col * ts.toFloat()
            val gxRight = (door.col + 1) * ts.toFloat()
            val gyTop = door.topRow * ts.toFloat()
            val gyBottom = (door.bottomRow + 1) * ts.toFloat()
            if (x + GameConstants.DRAGON_WIDTH > gxLeft && x < gxRight &&
                y + GameConstants.DRAGON_HEIGHT > gyTop && y < gyBottom
            ) {
                if (vy >= 0f && prevFeet <= gyTop + 4.5f) {
                    if (!landed || gyTop < bestFloorY) {
                        y = gyTop - GameConstants.DRAGON_HEIGHT
                        vy = 0f
                        bestFloorY = gyTop
                        landed = true
                    }
                } else if (vy < 0f && prevY >= gyBottom - 4.5f) {
                    y = gyBottom
                    vy = 0f
                }
            }
        }

        for (obj in destructibles) {
            if (!obj.isSolid) continue
            val overlapX = x + GameConstants.DRAGON_WIDTH > obj.x + 0.25f && x < obj.x + obj.width - 0.25f
            if (!overlapX) continue
            val currentFeet = y + GameConstants.DRAGON_HEIGHT
            val overlapsTop = currentFeet >= obj.y - 0.5f && y < obj.y + obj.height
            if (vy >= 0f && overlapsTop && prevFeet <= obj.y + 5.5f) {
                if (!landed || obj.y <= bestFloorY) {
                    y = obj.y - GameConstants.DRAGON_HEIGHT
                    vy = 0f
                    ridingPlatformId = -1
                    bestFloorY = obj.y
                    landed = true
                }
            } else {
                val overlapsBottom = currentFeet > obj.y && y < obj.y + obj.height
                if (vy < 0f && overlapsBottom && prevY >= obj.y + obj.height - 5.5f) {
                    y = obj.y + obj.height
                    vy = 0f
                    firstJumpUncutVy = 0f
                }
            }
        }

        return landed
    }

    /**
     * Probes ~1.5px below the player's feet so standing still on flat ground, floating platforms,
     * destructible platforms, collapsing ledges, or descending moving platforms preserves grounded contact.
     */
    private fun probeSurfaceSupport(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        movingPlatforms: List<MovingPlatform>,
        collapsingPlatforms: List<CollapsingPlatform>,
        destructibles: List<DestructibleObject>,
        forgeCarts: List<ForgeCart> = emptyList()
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
                        ridingCartId = -1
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
                ridingCartId = -1
                return true
            }
        }

        for (cart in forgeCarts) {
            val overlapX = x + GameConstants.DRAGON_WIDTH > cart.x + 0.5f && x < cart.x + cart.width - 0.5f
            if (!overlapX) continue
            if (feetY >= cart.y - 1.0f && feetY <= cart.y + 2.0f) {
                y = cart.y - GameConstants.DRAGON_HEIGHT
                vy = 0f
                ridingPlatformId = -1
                ridingCartId = cart.id
                return true
            }
        }

        for (cp in collapsingPlatforms) {
            if (!cp.isSolid) continue
            val overlapX = x + GameConstants.DRAGON_WIDTH > cp.x + 0.25f && x < cp.x + cp.width - 0.25f
            if (!overlapX) continue
            if (feetY >= cp.y - 1.0f && feetY <= cp.y + 2.0f) {
                y = cp.y - GameConstants.DRAGON_HEIGHT
                vy = 0f
                ridingPlatformId = -1
                ridingCartId = -1
                standingCollapsingPlatformId = cp.id
                return true
            }
        }

        for (obj in destructibles) {
            if (!obj.isSolid) continue
            val overlapX = x + GameConstants.DRAGON_WIDTH > obj.x + 0.25f && x < obj.x + obj.width - 0.25f
            if (!overlapX) continue
            if (feetY >= obj.y - 1.0f && feetY <= obj.y + 2.0f) {
                y = obj.y - GameConstants.DRAGON_HEIGHT
                vy = 0f
                ridingPlatformId = -1
                ridingCartId = -1
                return true
            }
        }

        return false
    }

    /**
     * Measures vertical headroom in virtual pixels above the player's top edge against any solid
     * overhead tile, gate, closed timed door, moving platform, or destructible obstacle.
     */
    private fun computeAvailableHeadroomPx(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        movingPlatforms: List<MovingPlatform>,
        collapsingPlatforms: List<CollapsingPlatform>,
        lockedGates: List<LockedGate>,
        destructibles: List<DestructibleObject>,
        timedDoors: List<TimedDoor>
    ): Float {
        val ts = GameConstants.TILE_SIZE
        val spanLeft = x + 0.25f
        val spanRight = x + GameConstants.DRAGON_WIDTH - 0.25f
        val leftCol = (spanLeft / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = (spanRight / ts).toInt().coerceIn(0, levelCols - 1)
        val topCheckRow = (y / ts).toInt().coerceIn(0, levelRows - 1)
        val minRow = ((y - ts) / ts).toInt().coerceIn(0, topCheckRow)

        var minHeadroom = ts.toFloat()

        for (r in minRow..topCheckRow) {
            val tileBottom = (r + 1) * ts.toFloat()
            if (tileBottom <= y + 0.5f) {
                for (c in leftCol..rightCol) {
                    if (grid[r][c].solid) {
                        minHeadroom = min(minHeadroom, max(0f, y - tileBottom))
                    }
                }
            }
        }

        for (gate in lockedGates) {
            if (gate.isOpen) continue
            val gxLeft = gate.col * ts.toFloat()
            val gxRight = (gate.col + 1) * ts.toFloat()
            val gyBottom = (gate.bottomRow + 1) * ts.toFloat()
            if (spanRight > gxLeft && spanLeft < gxRight && gyBottom <= y + 0.5f) {
                minHeadroom = min(minHeadroom, max(0f, y - gyBottom))
            }
        }

        for (door in timedDoors) {
            if (door.isOpen || door.openProgress > 0.65f) continue
            val dxLeft = door.col * ts.toFloat()
            val dxRight = (door.col + 1) * ts.toFloat()
            val dyBottom = (door.bottomRow + 1) * ts.toFloat()
            if (spanRight > dxLeft && spanLeft < dxRight && dyBottom <= y + 0.5f) {
                minHeadroom = min(minHeadroom, max(0f, y - dyBottom))
            }
        }

        for (mp in movingPlatforms) {
            val mpBottom = mp.y + mp.height
            if (spanRight > mp.x + 0.25f && spanLeft < mp.x + mp.width - 0.25f && mpBottom <= y + 0.5f) {
                minHeadroom = min(minHeadroom, max(0f, y - mpBottom))
            }
        }

        for (cp in collapsingPlatforms) {
            if (!cp.isSolid) continue
            val cpBottom = cp.y + cp.height
            if (spanRight > cp.x + 0.25f && spanLeft < cp.x + cp.width - 0.25f && cpBottom <= y + 0.5f) {
                minHeadroom = min(minHeadroom, max(0f, y - cpBottom))
            }
        }

        for (obj in destructibles) {
            if (!obj.isSolid) continue
            val objBottom = obj.y + obj.height
            if (spanRight > obj.x + 0.25f && spanLeft < obj.x + obj.width - 0.25f && objBottom <= y + 0.5f) {
                minHeadroom = min(minHeadroom, max(0f, y - objBottom))
            }
        }

        return minHeadroom
    }

    companion object {
        const val MAX_OXYGEN_SEC = 11.0f
    }
}
