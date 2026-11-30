package com.dragonking.android.core

import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelRegistry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure Kotlin 2D platformer engine with fixed-timestep physics, tight Nintendo-style jump feel,
 * AABB tile collisions, fire breath particle pool, burnable crates/braziers, and visibility-driven Basic Enemy AI.
 */
class GameEngine(
    initialLevel: GameLevel = LevelRegistry.defaultLevel
) {
    var currentLevel: GameLevel = initialLevel
        private set

    var grid: Array<Array<TileType>> = currentLevel.createGrid()
        private set

    val levelCols: Int get() = grid[0].size
    val levelRows: Int get() = grid.size
    val worldWidth: Float get() = levelCols * GameConstants.TILE_SIZE.toFloat()
    val worldHeight: Float get() = levelRows * GameConstants.TILE_SIZE.toFloat()

    // Dragon King state
    var dragonX = 32f
        private set
    var dragonY = 140f
        private set
    var dragonVx = 0f
        private set
    var dragonVy = 0f
        private set
    var facingRight = true
        private set
    var onGround = false
        private set
    var coyoteTimer = 0f
        private set
    var jumpBufferTimer = 0f
        private set
    var jumpsRemaining = GameConstants.MAX_JUMPS
        private set
    var doubleJumpWingBoostTimer = 0f
        private set
    private var firstJumpElapsed = 99f
    private var firstJumpUncutVy = 0f
    var fireTimer = 0f
        private set
    var fireSpawnAccum = 0f
        private set
    var ambientMouthOpen = false
        private set
    private var ambientMouthTimer = 0f
    private var ambientSparkAccum = 0f
    var hp = GameConstants.MAX_HP
        private set
    var invulnTimer = 0f
        private set
    var animTime = 0f
        private set
    var runTimeSeconds = 0f
        private set
    var isDead = false
        private set
    var levelCleared = false
        private set
    var finishLineCol = 0
        private set
    var finishLineX = 0f
        private set

    // Respawn checkpoint
    var spawnX = 32f
        private set
    var spawnY = 140f
        private set
    var hasActiveCheckpoint = false
        private set
    var activeCheckpointCol = -1
        private set
    var checkpointBannerTimer = 0f
        private set
    private var prevDragonX = 32f
    private var prevDragonY = 140f
    private var ridingPlatformId = -1
    private val collectedCoinKeys = mutableSetOf<Int>()

    // Counters
    var gemsCollected = 0
        private set
    var totalGems = 0
        private set
    var cratesBurned = 0
        private set
    var braziersLit = 0
        private set
    var checkpointsActivated = 0
        private set
    var slimesDefeated = 0
        private set
    val enemiesDefeated: Int get() = slimesDefeated

    // Camera (logical pixels)
    var cameraX = 0f
        private set
    var cameraY = 0f
        private set
    var screenShakeTimer = 0f
        private set
    private var smoothedCamLead = 24f

    // Active Dragon Model (extracted from models/dragons/red-dragon/)
    val activeDragonDescriptor = DragonRegistry.RED_DRAGON
    val dragonModel = RedDragonModel()
    private val mouthOffsetScratch = FloatArray(2)

    // Pooled entities (zero per-frame allocations)
    val particles = Array(GameConstants.MAX_PARTICLES) { FireParticle() }
    val enemies = mutableListOf<BasicEnemy>()
    val movingPlatforms = mutableListOf<MovingPlatform>()

    private var accumulator = 0f
    private var pendingJumpPress = false
    private var pendingJumpRelease = false
    private val rng = Random(42)

    init {
        resetLevel()
    }

    fun loadLevel(level: GameLevel) {
        currentLevel = level
        resetLevel()
    }

    fun resetLevel() {
        grid = currentLevel.createGrid()
        enemies.clear()
        enemies.addAll(currentLevel.createEnemies())
        movingPlatforms.clear()
        movingPlatforms.addAll(currentLevel.createMovingPlatforms())
        for (mp in movingPlatforms) mp.reset()
        for (p in particles) p.active = false

        totalGems = 0
        var detectedGoalCol = -1
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                val tile = grid[r][c]
                if (tile == TileType.GEM) totalGems++
                if (tile == TileType.GOAL && detectedGoalCol < 0) detectedGoalCol = c
            }
        }
        finishLineCol = if (detectedGoalCol >= 0) detectedGoalCol else (levelCols - 4).coerceAtLeast(1)
        finishLineX = finishLineCol * GameConstants.TILE_SIZE + 4f

        val cfg = currentLevel.config
        spawnX = cfg.spawnX
        spawnY = cfg.spawnRow * cfg.tileSize - GameConstants.DRAGON_HEIGHT
        dragonX = spawnX
        dragonY = spawnY
        prevDragonX = spawnX
        prevDragonY = spawnY
        ridingPlatformId = -1
        hasActiveCheckpoint = false
        activeCheckpointCol = -1
        checkpointBannerTimer = 0f
        collectedCoinKeys.clear()
        dragonVx = 0f
        dragonVy = 0f
        facingRight = true
        onGround = false
        coyoteTimer = 0f
        jumpBufferTimer = 0f
        jumpsRemaining = GameConstants.MAX_JUMPS
        doubleJumpWingBoostTimer = 0f
        firstJumpElapsed = 99f
        firstJumpUncutVy = 0f
        fireTimer = 0f
        fireSpawnAccum = 0f
        ambientMouthOpen = false
        ambientMouthTimer = 0f
        ambientSparkAccum = 0f
        hp = GameConstants.MAX_HP
        invulnTimer = 0f
        animTime = 0f
        runTimeSeconds = 0f
        isDead = false
        levelCleared = false
        gemsCollected = 0
        cratesBurned = 0
        braziersLit = 0
        checkpointsActivated = 0
        slimesDefeated = 0
        cameraX = 0f
        cameraY = 0f
        smoothedCamLead = 24f
        screenShakeTimer = 0f
        accumulator = 0f
        pendingJumpPress = false
        pendingJumpRelease = false
        dragonModel.reset()
    }

    /**
     * Respawns the Dragon on safe solid ground at the latest activated Silver Gate checkpoint
     * (or level start if no checkpoint has been activated yet) while preserving collected coins,
     * checkpoints, and world state to prevent duplicate coin rewards or lost progress.
     */
    fun respawnAtCheckpoint() {
        if (levelCleared) return
        isDead = false
        hp = GameConstants.MAX_HP
        dragonX = spawnX
        dragonY = spawnY
        prevDragonX = spawnX
        prevDragonY = spawnY
        ridingPlatformId = -1
        dragonVx = 0f
        dragonVy = 0f
        onGround = false
        coyoteTimer = 0f
        jumpBufferTimer = 0f
        jumpsRemaining = GameConstants.MAX_JUMPS
        doubleJumpWingBoostTimer = 0f
        firstJumpElapsed = 99f
        firstJumpUncutVy = 0f
        fireTimer = 0f
        ambientMouthOpen = false
        invulnTimer = GameConstants.INVULN_TIME
        pendingJumpPress = false
        pendingJumpRelease = false
        facingRight = true
        for (p in particles) p.active = false
        // Keep alive enemies from camping directly on top of the safe respawn tile
        for (enemy in enemies) {
            if (enemy.alive &&
                enemy.x + enemy.width > spawnX - 10f &&
                enemy.x < spawnX + GameConstants.DRAGON_WIDTH + 10f
            ) {
                if (enemy.startX + enemy.width < spawnX - 12f) {
                    enemy.x = enemy.startX
                }
            }
        }
    }

    fun stepLobbyPreview(rawDeltaSeconds: Float) {
        val dt = min(rawDeltaSeconds, GameConstants.MAX_FRAME_DELTA)
        animTime += dt
        val idleMouthOpen = (animTime % 3.4f) in 2.4f..2.85f
        dragonModel.step(
            dt = dt,
            walking = false,
            mouthOpen = idleMouthOpen,
            attacking = false
        )
    }

    fun stepFrame(
        rawDeltaSeconds: Float,
        input: InputState,
        virtualWidth: Int,
        virtualHeight: Int = GameConstants.VIRTUAL_HEIGHT,
        holdToJump: Boolean = false
    ) {
        val clampedDt = min(rawDeltaSeconds, GameConstants.MAX_FRAME_DELTA)
        accumulator += clampedDt
        if (input.jumpJustPressed) pendingJumpPress = true
        if (input.jumpJustReleased) pendingJumpRelease = true

        while (accumulator >= GameConstants.FIXED_DT) {
            val stepInput = input.copy(
                jumpJustPressed = pendingJumpPress,
                jumpJustReleased = pendingJumpRelease
            )
            pendingJumpPress = false
            pendingJumpRelease = false
            fixedUpdate(GameConstants.FIXED_DT, stepInput, virtualWidth, virtualHeight, holdToJump)
            accumulator -= GameConstants.FIXED_DT
        }
    }

    private fun fixedUpdate(
        dt: Float,
        input: InputState,
        virtualWidth: Int,
        virtualHeight: Int,
        holdToJump: Boolean
    ) {
        animTime += dt
        if (screenShakeTimer > 0f) {
            screenShakeTimer = max(0f, screenShakeTimer - dt)
        }

        updateParticles(dt)

        if (isDead || levelCleared) {
            return
        }

        runTimeSeconds += dt

        if (invulnTimer > 0f) {
            invulnTimer = max(0f, invulnTimer - dt)
        }
        if (checkpointBannerTimer > 0f) {
            checkpointBannerTimer = max(0f, checkpointBannerTimer - dt)
        }
        if (doubleJumpWingBoostTimer > 0f) {
            doubleJumpWingBoostTimer = max(0f, doubleJumpWingBoostTimer - dt)
        }

        // 0. Step rail-guided Moving Platforms & carry Dragon if standing on one
        updateMovingPlatforms(dt)
        if (ridingPlatformId >= 0) {
            val carrier = movingPlatforms.firstOrNull { it.id == ridingPlatformId }
            if (carrier != null) {
                dragonX = (dragonX + carrier.dx).coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
                dragonY += carrier.dy
            } else {
                ridingPlatformId = -1
            }
        }

        // 1. Horizontal Movement (snappy traction, zero slippery ice)
        val moveDir = (if (input.moveRight) 1f else 0f) - (if (input.moveLeft) 1f else 0f)
        if (moveDir != 0f) {
            facingRight = moveDir > 0f
            val accel = if (onGround) GameConstants.MOVE_ACCEL_GROUND else GameConstants.MOVE_ACCEL_AIR
            dragonVx += moveDir * accel * dt
            dragonVx = dragonVx.coerceIn(-GameConstants.MAX_RUN_SPEED, GameConstants.MAX_RUN_SPEED)
        } else {
            val decel = if (onGround) GameConstants.MOVE_DECEL_GROUND else GameConstants.MOVE_DECEL_AIR
            if (abs(dragonVx) <= decel * dt) {
                dragonVx = 0f
            } else {
                dragonVx -= kotlin.math.sign(dragonVx) * decel * dt
            }
        }

        // 2. Coyote Time, Jump Buffer & Capped Double Jump (max 2 jumps before landing)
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
            // Walking off a ledge leaves at most 1 mid-air jump once coyote time expires
            if (coyoteTimer <= 0f && jumpsRemaining >= GameConstants.MAX_JUMPS) {
                jumpsRemaining = GameConstants.MAX_JUMPS - 1
            }
        }

        if (input.jumpJustPressed || (holdToJump && input.jumpHeld && onGround)) {
            jumpBufferTimer = GameConstants.JUMP_BUFFER_TIME
        } else if (jumpBufferTimer > 0f) {
            jumpBufferTimer = max(0f, jumpBufferTimer - dt)
        }

        val holdMidAirDoubleJump = holdToJump && input.jumpHeld && !onGround && jumpsRemaining > 0 && dragonVy >= -12f

        if (jumpBufferTimer > 0f && coyoteTimer > 0f) {
            dragonVy = GameConstants.JUMP_VELOCITY
            onGround = false
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            jumpsRemaining = GameConstants.MAX_JUMPS - 1
            firstJumpElapsed = 0f
            firstJumpUncutVy = GameConstants.JUMP_VELOCITY
        } else if ((input.jumpJustPressed || holdMidAirDoubleJump) && !onGround && jumpsRemaining > 0) {
            // Preserve remaining upward momentum (including quick tap-release-tap double taps)
            // so total double-jump reach matches full first + second jump height.
            val remainingUpVy = if (firstJumpElapsed <= 0.22f) {
                min(dragonVy, firstJumpUncutVy)
            } else {
                min(dragonVy, 0f)
            }
            val dj = GameConstants.DOUBLE_JUMP_VELOCITY
            dragonVy = -sqrt(remainingUpVy * remainingUpVy + dj * dj)
            jumpsRemaining = (jumpsRemaining - 1).coerceAtLeast(0)
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            firstJumpElapsed = 99f
            firstJumpUncutVy = 0f
            doubleJumpWingBoostTimer = GameConstants.DOUBLE_JUMP_WING_BOOST_TIME
            spawnBurst(
                cx = dragonX + GameConstants.DRAGON_WIDTH * 0.5f,
                cy = dragonY + GameConstants.DRAGON_HEIGHT - 2f,
                kind = ParticleKind.SPARK,
                count = 7
            )
        }

        // Variable jump height cut when player releases jump early (disabled in HOLD mode)
        if (!holdToJump && input.jumpJustReleased && dragonVy < 0f) {
            dragonVy *= GameConstants.JUMP_CUT_MULTIPLIER
        }

        // 3. Gravity (crisp fast-fall)
        val gravity = if (dragonVy < 0f) GameConstants.GRAVITY_UP else GameConstants.GRAVITY_DOWN
        dragonVy = min(GameConstants.MAX_FALL_SPEED, dragonVy + gravity * dt)

        // 4. Move & Resolve X Collisions
        prevDragonX = dragonX
        dragonX += dragonVx * dt
        dragonX = dragonX.coerceIn(0f, worldWidth - GameConstants.DRAGON_WIDTH)
        resolveHorizontalCollisions()

        // 5. Move & Resolve Y Collisions
        prevDragonY = dragonY
        dragonY += dragonVy * dt
        onGround = false
        ridingPlatformId = -1
        resolveVerticalCollisions()

        // 6. Pit Fall Check
        if (dragonY > worldHeight + 8f) {
            damageOrRespawn(fellInPit = true)
            return
        }

        // 7. Fire Breath Handling (Big stream) vs Periodic Ambient Mouth Sparks
        if (input.fireHeld) {
            if (fireTimer <= 0f) {
                dragonModel.fire(GameConstants.FIRE_DURATION)
            }
            fireTimer = GameConstants.FIRE_DURATION
            ambientMouthOpen = true
            fireSpawnAccum += dt
            while (fireSpawnAccum >= GameConstants.FIRE_SPAWN_INTERVAL) {
                fireSpawnAccum -= GameConstants.FIRE_SPAWN_INTERVAL
                spawnFireBreathParticle()
            }
        } else {
            fireSpawnAccum = GameConstants.FIRE_SPAWN_INTERVAL // instant burst on next tap
            if (fireTimer > 0f) {
                fireTimer = max(0f, fireTimer - dt)
            }

            // Periodic breathing mouth open/close cycle (~2.2s period, open for ~0.48s)
            ambientMouthTimer = (ambientMouthTimer + dt) % 2.2f
            ambientMouthOpen = ambientMouthTimer in 1.55f..2.03f
            if (ambientMouthOpen && fireTimer <= 0f) {
                ambientSparkAccum += dt
                if (ambientSparkAccum >= 0.085f) {
                    ambientSparkAccum -= 0.085f
                    spawnAmbientMouthSpark()
                }
            } else {
                ambientSparkAccum = 0.085f
            }
        }

        // 7b. Step RedDragon 3D voxel rig & animations (walk/plant, jump wing-flaps, tail, jaw, fire cubes)
        val isWalking = abs(dragonVx) > 8f && onGround
        val walkSpeed = (abs(dragonVx) / GameConstants.MAX_RUN_SPEED).coerceIn(0.45f, 1.35f)
        val doubleJumpBoost = (doubleJumpWingBoostTimer / GameConstants.DOUBLE_JUMP_WING_BOOST_TIME).coerceIn(0f, 1f)
        dragonModel.step(
            dt = dt,
            walking = isWalking,
            mouthOpen = ambientMouthOpen,
            attacking = fireTimer > 0f,
            walkSpeed = walkSpeed,
            airborne = !onGround,
            doubleJumpBoost = doubleJumpBoost
        )

        // 8. Non-solid tile triggers (Coins, Silver Gate Checkpoints, Spikes, Golden Gate Goal)
        checkTileTriggers()
        if (!levelCleared && !isDead) {
            val finishExitX = (finishLineCol + 1) * GameConstants.TILE_SIZE.toFloat()
            if (prevDragonX < finishExitX && dragonX >= finishExitX) {
                triggerVictory()
            }
        }
        if (levelCleared || isDead) {
            return
        }

        // 9. Silky Camera Tracking with Eased Horizontal Look-Ahead
        val desiredLead = if (facingRight) 26f else -22f
        smoothedCamLead += (desiredLead - smoothedCamLead) * min(1f, dt * 4.5f)
        val targetCamX = (dragonX + GameConstants.DRAGON_WIDTH * 0.5f + smoothedCamLead - virtualWidth * 0.42f)
            .coerceIn(0f, max(0f, worldWidth - virtualWidth))
        cameraX += (targetCamX - cameraX) * min(1f, dt * 9.0f)
        cameraY = if (virtualHeight == worldHeight.toInt()) {
            0f
        } else if (virtualHeight < worldHeight) {
            val targetCamY = (dragonY + GameConstants.DRAGON_HEIGHT * 0.5f - virtualHeight * 0.58f)
                .coerceIn(0f, (worldHeight - virtualHeight).coerceAtLeast(0f))
            cameraY + (targetCamY - cameraY) * min(1f, dt * 7.5f)
        } else {
            // Far view distance: keep ground anchored cleanly toward bottom with open sky above
            (worldHeight - virtualHeight) * 0.72f
        }

        // 10. Update Basic Enemies (Visibility-based Detection, Platform-Aware AI & Combat)
        updateEnemies(dt, virtualWidth, virtualHeight)
    }

    private fun updateMovingPlatforms(dt: Float) {
        for (mp in movingPlatforms) {
            val oldX = mp.x
            val oldY = mp.y
            if (mp.pauseTimer > 0f) {
                mp.pauseTimer = max(0f, mp.pauseTimer - dt)
                mp.dx = 0f
                mp.dy = 0f
                continue
            }

            var hitBound = false
            if (mp.speedX > 0f && mp.maxX > mp.minX) {
                var nx = mp.x + mp.dir * mp.speedX * dt
                if (nx >= mp.maxX) {
                    nx = mp.maxX
                    hitBound = true
                } else if (nx <= mp.minX) {
                    nx = mp.minX
                    hitBound = true
                }
                mp.x = nx
            }
            if (mp.speedY > 0f && mp.maxY > mp.minY) {
                var ny = mp.y + mp.dir * mp.speedY * dt
                if (ny >= mp.maxY) {
                    ny = mp.maxY
                    hitBound = true
                } else if (ny <= mp.minY) {
                    ny = mp.minY
                    hitBound = true
                }
                mp.y = ny
            }

            if (hitBound) {
                mp.dir = -mp.dir
                mp.pauseTimer = mp.pauseSeconds
            }
            mp.dx = mp.x - oldX
            mp.dy = mp.y - oldY
        }
    }

    private fun resolveHorizontalCollisions() {
        val ts = GameConstants.TILE_SIZE
        val leftCol = (dragonX / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((dragonX + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (dragonY / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((dragonY + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                if (grid[r][c].solid) {
                    if (dragonVx > 0f) {
                        dragonX = c * ts - GameConstants.DRAGON_WIDTH
                        dragonVx = 0f
                    } else if (dragonVx < 0f) {
                        dragonX = (c + 1) * ts.toFloat()
                        dragonVx = 0f
                    }
                }
            }
        }

        for (mp in movingPlatforms) {
            val overlapX = dragonX + GameConstants.DRAGON_WIDTH > mp.x && dragonX < mp.x + mp.width
            val overlapY = dragonY + GameConstants.DRAGON_HEIGHT > mp.y + 2f && dragonY < mp.y + mp.height - 1f
            if (overlapX && overlapY) {
                if (dragonVx > 0f && prevDragonX + GameConstants.DRAGON_WIDTH <= mp.x + 4f) {
                    dragonX = mp.x - GameConstants.DRAGON_WIDTH
                    dragonVx = 0f
                } else if (dragonVx < 0f && prevDragonX >= mp.x + mp.width - 4f) {
                    dragonX = mp.x + mp.width
                    dragonVx = 0f
                }
            }
        }
    }

    private fun resolveVerticalCollisions() {
        val ts = GameConstants.TILE_SIZE
        val leftCol = (dragonX / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((dragonX + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (dragonY / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((dragonY + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                if (grid[r][c].solid) {
                    if (dragonVy > 0f) {
                        dragonY = r * ts - GameConstants.DRAGON_HEIGHT
                        dragonVy = 0f
                        onGround = true
                        jumpsRemaining = GameConstants.MAX_JUMPS
                    } else if (dragonVy < 0f) {
                        dragonY = (r + 1) * ts.toFloat()
                        dragonVy = 0f
                        firstJumpUncutVy = 0f
                    }
                }
            }
        }

        for (mp in movingPlatforms) {
            val overlapX = dragonX + GameConstants.DRAGON_WIDTH > mp.x + 1f && dragonX < mp.x + mp.width - 1f
            val overlapY = dragonY + GameConstants.DRAGON_HEIGHT > mp.y && dragonY < mp.y + mp.height
            if (overlapX && overlapY) {
                val prevFeet = prevDragonY + GameConstants.DRAGON_HEIGHT
                val landingTolerance = mp.y + 4.5f + abs(mp.dy)
                if (dragonVy >= 0f && prevFeet <= landingTolerance) {
                    dragonY = mp.y - GameConstants.DRAGON_HEIGHT
                    dragonVy = 0f
                    onGround = true
                    jumpsRemaining = GameConstants.MAX_JUMPS
                    ridingPlatformId = mp.id
                } else if (dragonVy < 0f && prevDragonY >= mp.y + mp.height - 4.5f - abs(mp.dy)) {
                    dragonY = mp.y + mp.height
                    dragonVy = 0f
                    firstJumpUncutVy = 0f
                }
            }
        }
    }

    private fun checkTileTriggers() {
        val ts = GameConstants.TILE_SIZE
        val leftCol = (dragonX / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((dragonX + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (dragonY / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((dragonY + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        // Check swept columns so a fast step crossing a gate's right edge (c + 1) * ts is never missed
        val sweepMinCol = (min(prevDragonX, dragonX) / ts).toInt().coerceIn(0, levelCols - 1)
        val sweepMaxCol = ((max(prevDragonX, dragonX) + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        for (r in grid.indices) {
            for (c in sweepMinCol..sweepMaxCol) {
                val tile = grid[r][c]
                if (tile == TileType.CHECKPOINT_OFF) {
                    val gateExitX = (c + 1) * ts.toFloat()
                    val gateArchTop = (r - 1) * ts - 10f
                    val gateArchBottom = (r + 1) * ts.toFloat()
                    val throughArch = (dragonY + GameConstants.DRAGON_HEIGHT > gateArchTop) && (dragonY < gateArchBottom)
                    val crossedRight = prevDragonX < gateExitX && dragonX >= gateExitX
                    val crossedLeft = prevDragonX + GameConstants.DRAGON_WIDTH > c * ts.toFloat() &&
                        dragonX + GameConstants.DRAGON_WIDTH <= c * ts.toFloat()
                    if (throughArch && (crossedRight || crossedLeft)) {
                        grid[r][c] = TileType.CHECKPOINT_ON
                        if (c > activeCheckpointCol) {
                            activeCheckpointCol = c
                            hasActiveCheckpoint = true
                            checkpointsActivated++
                            checkpointBannerTimer = 2.2f
                            val safePos = findSafeSpawnAfterGate(r, c)
                            spawnX = safePos.first
                            spawnY = safePos.second
                        }
                        spawnBurst(c * ts + 8f, r * ts + 4f, ParticleKind.SPARK, 12)
                    }
                } else if (tile == TileType.GOAL) {
                    val gateExitX = (c + 1) * ts.toFloat()
                    val gateArchTop = (r - 2) * ts - 10f
                    val gateArchBottom = (r + 1) * ts.toFloat()
                    val throughArch = (dragonY + GameConstants.DRAGON_HEIGHT > gateArchTop) && (dragonY < gateArchBottom)
                    val crossedRight = prevDragonX < gateExitX && dragonX >= gateExitX
                    if (throughArch && crossedRight) {
                        triggerVictory(c * ts + 8f, r * ts + 6f)
                        return
                    }
                }
            }
        }

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                when (grid[r][c]) {
                    TileType.GEM -> {
                        val key = r * levelCols + c
                        grid[r][c] = TileType.EMPTY
                        if (collectedCoinKeys.add(key)) {
                            gemsCollected++
                            spawnBurst(c * ts + 8f, r * ts + 8f, ParticleKind.SPARK, 8)
                        }
                    }
                    TileType.SPIKE -> {
                        // Slightly forgiving spike hitbox (bottom 10px of the 16px tile)
                        val spikeTop = r * ts + 6f
                        if (dragonY + GameConstants.DRAGON_HEIGHT > spikeTop) {
                            damageOrRespawn(fellInPit = false)
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    private fun findSafeSpawnAfterGate(gateRow: Int, gateCol: Int): Pair<Float, Float> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val searchEnd = min(levelCols - 1, gateCol + 5)
        for (c in (gateCol + 1)..searchEnd) {
            if (isSafeGroundColumn(gateRow, c)) {
                return Pair(c * ts + 2f, (gateRow + 1) * ts - GameConstants.DRAGON_HEIGHT)
            }
        }
        // Fallback: check immediately beneath or on the gate column itself if no ground ahead
        if (isSafeGroundColumn(gateRow, gateCol)) {
            return Pair(gateCol * ts + 2f, (gateRow + 1) * ts - GameConstants.DRAGON_HEIGHT)
        }
        return Pair(spawnX, spawnY)
    }

    private fun isSafeGroundColumn(row: Int, col: Int): Boolean {
        if (col !in 0 until levelCols || row + 1 !in 0 until levelRows) return false
        val floorTile = grid[row + 1][col]
        if (!floorTile.solid || floorTile.lethal) return false
        val bodyTile = grid[row][col]
        if (bodyTile.solid || bodyTile.lethal ||
            bodyTile == TileType.BRAZIER_OFF || bodyTile == TileType.BRAZIER_ON
        ) {
            return false
        }
        if (row - 1 >= 0 && grid[row - 1][col].solid) return false
        return true
    }

    private fun spawnFireBreathParticle() {
        val slot = particles.firstOrNull { !it.active } ?: return
        val dir = if (facingRight) 1f else -1f
        dragonModel.mouthOffsetPx(facingRight, mouthOffsetScratch)
        val mouthX = dragonX + mouthOffsetScratch[0]
        val mouthY = dragonY + mouthOffsetScratch[1] + rng.nextFloat() * 3.0f - 1.5f

        slot.active = true
        slot.x = mouthX
        slot.y = mouthY
        slot.vx = dir * (155f + rng.nextFloat() * 56f) + dragonVx * 0.25f
        slot.vy = (rng.nextFloat() - 0.52f) * 38f
        slot.life = 0f
        slot.maxLife = 0.28f + rng.nextFloat() * 0.14f
        slot.size = if (rng.nextFloat() < 0.5f) 3 else 2
        slot.kind = ParticleKind.FLAME
        slot.deadlyToEnemies = true
    }

    private fun spawnAmbientMouthSpark() {
        val slot = particles.firstOrNull { !it.active } ?: return
        val dir = if (facingRight) 1f else -1f
        dragonModel.mouthOffsetPx(facingRight, mouthOffsetScratch)
        val mouthX = dragonX + mouthOffsetScratch[0]
        val mouthY = dragonY + mouthOffsetScratch[1] + (rng.nextFloat() - 0.5f) * 2f

        slot.active = true
        slot.x = mouthX
        slot.y = mouthY
        slot.vx = dir * (22f + rng.nextFloat() * 18f) + dragonVx * 0.35f
        slot.vy = -14f - rng.nextFloat() * 18f
        slot.life = 0f
        slot.maxLife = 0.24f + rng.nextFloat() * 0.14f
        slot.size = if (rng.nextFloat() < 0.35f) 2 else 1
        slot.kind = ParticleKind.AMBIENT_SPARK
        slot.deadlyToEnemies = false
    }

    private fun spawnBurst(cx: Float, cy: Float, kind: ParticleKind, count: Int) {
        var spawned = 0
        for (p in particles) {
            if (!p.active) {
                p.active = true
                p.x = cx + (rng.nextFloat() - 0.5f) * 6f
                p.y = cy + (rng.nextFloat() - 0.5f) * 6f
                p.vx = (rng.nextFloat() - 0.5f) * 95f
                p.vy = -30f - rng.nextFloat() * 70f
                p.life = 0f
                p.maxLife = 0.3f + rng.nextFloat() * 0.25f
                p.size = if (kind == ParticleKind.WOOD_ASH) 2 else 2
                p.kind = kind
                p.deadlyToEnemies = false
                spawned++
                if (spawned >= count) break
            }
        }
    }

    private fun updateParticles(dt: Float) {
        val ts = GameConstants.TILE_SIZE
        for (p in particles) {
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
                continue
            }

            p.x += p.vx * dt
            p.y += p.vy * dt

            when (p.kind) {
                ParticleKind.FLAME -> {
                    p.vy -= 28f * dt // thermal lift
                    p.vx *= 0.985f
                }
                ParticleKind.AMBIENT_SPARK -> {
                    p.vy -= 18f * dt
                    p.vx *= 0.95f
                }
                ParticleKind.WOOD_ASH, ParticleKind.SPARK -> {
                    p.vy += 220f * dt
                }
                ParticleKind.SMOKE -> {
                    p.vy -= 35f * dt
                }
            }

            // Tile interaction for active flame particles
            if (p.kind == ParticleKind.FLAME && p.deadlyToEnemies) {
                val col = ((p.x + p.size * 0.5f) / ts).toInt()
                val row = ((p.y + p.size * 0.5f) / ts).toInt()
                if (row in 0 until levelRows && col in 0 until levelCols) {
                    val tile = grid[row][col]
                    when {
                        tile.burnable -> {
                            grid[row][col] = TileType.EMPTY
                            cratesBurned++
                            screenShakeTimer = 0.08f
                            spawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 10)
                            p.active = false
                        }
                        tile == TileType.BRAZIER_OFF -> {
                            grid[row][col] = TileType.BRAZIER_ON
                            braziersLit++
                            spawnBurst(col * ts + 8f, row * ts + 4f, ParticleKind.SPARK, 8)
                        }
                        tile.solid -> {
                            p.kind = ParticleKind.SMOKE
                            p.deadlyToEnemies = false
                            p.vx *= 0.15f
                            p.vy = -22f
                            p.maxLife = min(p.maxLife, p.life + 0.14f)
                        }
                    }
                }
            }
        }
    }

    private fun updateEnemies(dt: Float, virtualWidth: Int, virtualHeight: Int) {
        for (enemy in enemies) {
            if (enemy.alive) {
                for (p in particles) {
                    if (!p.active || !p.deadlyToEnemies) continue
                    if (p.x + p.size >= enemy.x && p.x <= enemy.x + enemy.width &&
                        p.y + p.size >= enemy.y && p.y <= enemy.y + enemy.height
                    ) {
                        val knockDir = if (p.vx >= 0f) 1f else -1f
                        val wasInvuln = enemy.hitInvulnTimer > 0f
                        val killed = BasicEnemyAi.applyDamage(enemy, amount = 1, knockbackDir = knockDir)
                        p.kind = ParticleKind.SMOKE
                        p.deadlyToEnemies = false
                        p.vx *= 0.15f
                        p.vy = -22f
                        p.maxLife = min(p.maxLife, p.life + 0.14f)
                        if (!wasInvuln) {
                            screenShakeTimer = if (killed) 0.12f else 0.06f
                            spawnBurst(
                                enemy.x + enemy.width * 0.5f,
                                enemy.y + enemy.height * 0.45f,
                                ParticleKind.SPARK,
                                if (killed) 14 else 6
                            )
                            if (killed) {
                                slimesDefeated++
                            }
                            break
                        }
                    }
                }
            }

            BasicEnemyAi.update(
                enemy = enemy,
                dt = dt,
                grid = grid,
                levelCols = levelCols,
                levelRows = levelRows,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = onGround,
                dragonDead = isDead,
                cameraX = cameraX,
                cameraY = cameraY,
                virtualWidth = virtualWidth,
                virtualHeight = virtualHeight,
                onHitPlayer = { damageOrRespawn(fellInPit = false) }
            )
        }
    }

    private fun damageOrRespawn(fellInPit: Boolean) {
        if (!fellInPit && invulnTimer > 0f) return

        hp = max(0, hp - 1)
        screenShakeTimer = 0.16f

        if (hp <= 0) {
            isDead = true
            spawnBurst(dragonX + 6f, dragonY + 9f, ParticleKind.FLAME, 18)
            return
        }

        if (fellInPit) {
            dragonX = spawnX
            dragonY = spawnY
            prevDragonX = spawnX
            prevDragonY = spawnY
            ridingPlatformId = -1
            dragonVx = 0f
            dragonVy = 0f
            jumpsRemaining = GameConstants.MAX_JUMPS
            doubleJumpWingBoostTimer = 0f
            firstJumpElapsed = 99f
            firstJumpUncutVy = 0f
            invulnTimer = GameConstants.INVULN_TIME
        } else {
            invulnTimer = GameConstants.INVULN_TIME
            dragonVy = -140f
            dragonVx = if (facingRight) -80f else 80f
        }
    }

    private fun triggerVictory(
        burstX: Float = finishLineX,
        burstY: Float = dragonY + GameConstants.DRAGON_HEIGHT * 0.5f
    ) {
        if (levelCleared || isDead) return
        levelCleared = true
        dragonVx = 0f
        dragonVy = 0f
        fireTimer = 0f
        ambientMouthOpen = false
        spawnBurst(burstX, burstY, ParticleKind.SPARK, 24)
    }

    fun getHudSnapshot(): HudSnapshot {
        val progress = ((dragonX / (worldWidth - 32f)) * 100f).toInt().coerceIn(0, 100)
        val elapsed = runTimeSeconds.toInt()
        val stars = if (levelCleared) {
            calculateVictoryStars(
                gems = gemsCollected,
                totalGems = totalGems,
                hp = hp,
                maxHp = GameConstants.MAX_HP,
                elapsedSeconds = elapsed,
                parTimeSeconds = currentLevel.config.parTimeSeconds
            )
        } else {
            0
        }
        return HudSnapshot(
            hp = hp,
            maxHp = GameConstants.MAX_HP,
            gems = gemsCollected,
            totalGems = totalGems,
            cratesBurned = cratesBurned,
            braziersLit = braziersLit,
            slimesDefeated = slimesDefeated,
            isDead = isDead,
            levelCleared = levelCleared,
            distancePercent = progress,
            elapsedSeconds = elapsed,
            victoryStars = stars,
            hasCheckpoint = hasActiveCheckpoint,
            checkpointActivatedRecently = checkpointBannerTimer > 0f
        )
    }
}
