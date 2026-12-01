package com.dragonking.android.core

import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelRegistry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Modular 2D platformer simulation engine with fixed-timestep physics (FPS-independent across
 * 30/60/90 FPS), delegating locomotion/collision to [PlayerMovementController], map triggers/coins/gates
 * to [MapGameplayManager], combat to [CombatDamageManager], enemies to [EnemyController], and
 * run telemetry/events to [LevelSessionManager].
 */
class GameEngine(
    initialLevel: GameLevel = LevelRegistry.defaultLevel
) {
    var currentLevel: GameLevel = initialLevel
        private set

    val playerController = PlayerMovementController()
    val mapManager = MapGameplayManager()
    val sessionManager = LevelSessionManager()

    val grid: Array<Array<TileType>> get() = mapManager.grid
    val levelCols: Int get() = mapManager.levelCols
    val levelRows: Int get() = mapManager.levelRows
    val worldWidth: Float get() = mapManager.worldWidth
    val worldHeight: Float get() = mapManager.worldHeight

    // Player state delegates (single source of truth inside PlayerMovementController)
    val dragonX: Float get() = playerController.x
    val dragonY: Float get() = playerController.y
    val dragonVx: Float get() = playerController.vx
    val dragonVy: Float get() = playerController.vy
    val facingRight: Boolean get() = playerController.facingRight
    val onGround: Boolean get() = playerController.onGround
    val movementState: PlayerMovementState get() = playerController.movementState
    val coyoteTimer: Float get() = playerController.coyoteTimer
    val jumpBufferTimer: Float get() = playerController.jumpBufferTimer
    val jumpsRemaining: Int get() = playerController.jumpsRemaining
    val doubleJumpWingBoostTimer: Float get() = playerController.doubleJumpWingBoostTimer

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

    // Checkpoint & goal delegates
    val finishLineCol: Int get() = mapManager.gateManager.finishLineCol
    val finishLineX: Float get() = mapManager.gateManager.finishLineX
    val spawnX: Float get() = mapManager.gateManager.spawnX
    val spawnY: Float get() = mapManager.gateManager.spawnY
    val hasActiveCheckpoint: Boolean get() = mapManager.gateManager.hasActiveCheckpoint
    val activeCheckpointCol: Int get() = mapManager.gateManager.activeCheckpointCol
    val checkpointBannerTimer: Float get() = mapManager.gateManager.checkpointBannerTimer
    val checkpointsActivated: Int get() = mapManager.gateManager.checkpointsActivated

    // Gameplay counter delegates
    val gemsCollected: Int get() = mapManager.coinManager.coinsCollected
    val totalGems: Int get() = mapManager.coinManager.totalCoins
    val cratesBurned: Int get() = mapManager.combatManager.cratesBurned
    val braziersLit: Int get() = mapManager.combatManager.braziersLit
    val slimesDefeated: Int get() = mapManager.combatManager.enemiesDefeated
    val enemiesDefeated: Int get() = slimesDefeated

    // Camera (logical pixels)
    var cameraX = 0f
        private set
    var cameraY = 0f
        private set
    var screenShakeTimer = 0f
        private set
    private var smoothedCamLead = 24f

    // Active Dragon Model
    val activeDragonDescriptor = DragonRegistry.RED_DRAGON
    val dragonModel = RedDragonModel()
    private val mouthOffsetScratch = FloatArray(2)

    // Pooled entities (zero per-frame allocations)
    val particles = Array(GameConstants.MAX_PARTICLES) { FireParticle() }
    val enemies: MutableList<BasicEnemy> get() = mapManager.enemyController.enemies
    val movingPlatforms: MutableList<MovingPlatform> get() = mapManager.movingPlatforms

    private var accumulator: Double = 0.0
    private var renderPrevDragonX = 32f
    private var renderPrevDragonY = 140f
    private var renderPrevCameraX = 0f
    private var renderPrevCameraY = 0f
    private var pendingJumpPress = false
    private var pendingJumpRelease = false
    private var pendingFirePress = false
    private var prevFireHeldInStep = false
    private val rng = Random(42)

    val renderAlpha: Float
        get() = if (isDead || levelCleared) {
            1f
        } else {
            (accumulator.toFloat() / GameConstants.FIXED_DT).coerceIn(0f, 1f)
        }

    val renderDragonX: Float
        get() = renderPrevDragonX + (dragonX - renderPrevDragonX) * renderAlpha

    val renderDragonY: Float
        get() = renderPrevDragonY + (dragonY - renderPrevDragonY) * renderAlpha

    val renderCameraX: Float
        get() = renderPrevCameraX + (cameraX - renderPrevCameraX) * renderAlpha

    val renderCameraY: Float
        get() = renderPrevCameraY + (cameraY - renderPrevCameraY) * renderAlpha

    init {
        resetLevel()
    }

    fun loadLevel(level: GameLevel) {
        currentLevel = level
        resetLevel()
    }

    fun resetLevel() {
        mapManager.loadLevel(currentLevel)
        sessionManager.beginSession(currentLevel.config.id)
        for (p in particles) p.active = false

        playerController.reset(
            spawnX = mapManager.gateManager.spawnX,
            spawnY = mapManager.gateManager.spawnY,
            groundedInitially = false
        )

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
        cameraX = 0f
        cameraY = 0f
        renderPrevDragonX = dragonX
        renderPrevDragonY = dragonY
        renderPrevCameraX = 0f
        renderPrevCameraY = 0f
        smoothedCamLead = 24f
        screenShakeTimer = 0f
        accumulator = 0.0
        pendingJumpPress = false
        pendingJumpRelease = false
        pendingFirePress = false
        prevFireHeldInStep = false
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
        val sx = mapManager.gateManager.spawnX
        val sy = mapManager.gateManager.spawnY
        playerController.respawnAt(sx, sy)
        renderPrevDragonX = sx
        renderPrevDragonY = sy
        fireTimer = 0f
        ambientMouthOpen = false
        invulnTimer = GameConstants.INVULN_TIME
        accumulator = 0.0
        pendingJumpPress = false
        pendingJumpRelease = false
        pendingFirePress = false
        prevFireHeldInStep = false
        for (p in particles) p.active = false
        mapManager.enemyController.relocateAwayFromSpawn(sx, GameConstants.DRAGON_WIDTH)
        sessionManager.emit(GameplayEvent.PlayerRespawned(sx, sy))
    }

    fun drainEvents(into: MutableList<GameplayEvent>) {
        sessionManager.drainEvents(into)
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
        val clampedDt = min(rawDeltaSeconds, GameConstants.MAX_FRAME_DELTA).toDouble()
        accumulator += clampedDt
        if (input.jumpJustPressed) pendingJumpPress = true
        if (input.jumpJustReleased) pendingJumpRelease = true
        if (input.fireJustPressed || (input.fireHeld && !prevFireHeldInStep)) {
            pendingFirePress = true
        }
        prevFireHeldInStep = input.fireHeld

        while (accumulator + FIXED_DT_EPSILON >= FIXED_DT_D) {
            renderPrevDragonX = dragonX
            renderPrevDragonY = dragonY
            renderPrevCameraX = cameraX
            renderPrevCameraY = cameraY
            mapManager.enemyController.snapshotRenderPositions()
            mapManager.snapshotMovingPlatforms()

            val stepInput = input.copy(
                jumpJustPressed = pendingJumpPress,
                jumpJustReleased = pendingJumpRelease,
                fireJustPressed = pendingFirePress
            )
            pendingJumpPress = false
            pendingJumpRelease = false
            pendingFirePress = false
            fixedUpdate(GameConstants.FIXED_DT, stepInput, virtualWidth, virtualHeight, holdToJump)
            accumulator = max(0.0, accumulator - FIXED_DT_D)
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
        mapManager.gateManager.stepTimer(dt)

        // 0. Step rail-guided Moving Platforms
        mapManager.updateMovingPlatforms(dt)

        // 1–5. Player movement, deterministic jump & double-jump, swept tile & moving-platform collisions
        playerController.step(
            dt = dt,
            input = input,
            holdToJump = holdToJump,
            grid = grid,
            levelRows = levelRows,
            levelCols = levelCols,
            worldWidth = worldWidth,
            movingPlatforms = movingPlatforms,
            session = sessionManager,
            onDoubleJumpBurst = { cx, cy -> spawnBurst(cx, cy, ParticleKind.SPARK, 7) }
        )

        // 6. Pit Fall Check
        if (dragonY > worldHeight + 8f) {
            damageOrRespawn(fellInPit = true)
            return
        }

        // 7. Fire Breath Handling vs Periodic Ambient Mouth Sparks
        if (input.fireJustPressed) {
            sessionManager.emit(GameplayEvent.PlayerFired)
        }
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
            fireSpawnAccum = GameConstants.FIRE_SPAWN_INTERVAL
            if (fireTimer > 0f) {
                fireTimer = max(0f, fireTimer - dt)
            }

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

        // 7b. Step RedDragon 3D voxel rig & animations (decoupled from physics permissions)
        val isWalking = abs(dragonVx) > 8f && onGround
        val walkSpeed = (abs(dragonVx) / GameConstants.MAX_RUN_SPEED).coerceIn(0.45f, 1.35f)
        val doubleJumpBoost =
            (doubleJumpWingBoostTimer / GameConstants.DOUBLE_JUMP_WING_BOOST_TIME).coerceIn(0f, 1f)
        dragonModel.step(
            dt = dt,
            walking = isWalking,
            mouthOpen = ambientMouthOpen,
            attacking = fireTimer > 0f,
            walkSpeed = walkSpeed,
            airborne = !onGround,
            doubleJumpBoost = doubleJumpBoost
        )

        // 8. Map triggers (Coins, Silver Gate Checkpoints, Spikes, Golden Gate Goal)
        val clearedByTrigger = mapManager.evaluatePlayerTriggers(
            prevDragonX = playerController.prevX,
            dragonX = dragonX,
            dragonY = dragonY,
            session = sessionManager,
            onSparkBurst = { bx, by, count -> spawnBurst(bx, by, ParticleKind.SPARK, count) },
            onSpikeHit = { damageOrRespawn(fellInPit = false) },
            onVictory = { gx, gy -> triggerVictory(gx, gy) }
        )
        if (clearedByTrigger || levelCleared || isDead) {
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
            (worldHeight - virtualHeight) * 0.72f
        }

        // 10. Centralized Combat & Enemy AI Update
        for (enemy in enemies) {
            mapManager.combatManager.resolveFlameHitsOnEnemy(
                enemy = enemy,
                particles = particles,
                session = sessionManager,
                onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
                onSpawnBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) }
            )
        }
        mapManager.enemyController.updateAll(
            dt = dt,
            grid = grid,
            levelCols = levelCols,
            levelRows = levelRows,
            dragonX = dragonX,
            dragonY = dragonY,
            dragonOnGround = onGround,
            dragonDead = isDead,
            cameraX = cameraX,
            cameraY = cameraY,
            virtualWidth = virtualWidth,
            virtualHeight = virtualHeight,
            onHitPlayer = { damageOrRespawn(fellInPit = false) },
            gridRevision = mapManager.combatManager.gridRevision,
            dragonAttacking = fireTimer > 0f
        )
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
                p.size = 2
                p.kind = kind
                p.deadlyToEnemies = false
                spawned++
                if (spawned >= count) break
            }
        }
    }

    private fun updateParticles(dt: Float) {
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
                    p.vy -= 28f * dt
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

            mapManager.combatManager.resolveFlameTileInteraction(
                particle = p,
                grid = grid,
                levelRows = levelRows,
                levelCols = levelCols,
                session = sessionManager,
                onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
                onSpawnBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) }
            )
        }
    }

    private fun damageOrRespawn(fellInPit: Boolean) {
        if (!fellInPit && invulnTimer > 0f) return

        hp = max(0, hp - 1)
        screenShakeTimer = 0.16f

        if (hp <= 0) {
            isDead = true
            playerController.markDead()
            spawnBurst(dragonX + 6f, dragonY + 9f, ParticleKind.FLAME, 18)
            sessionManager.emit(GameplayEvent.PlayerDefeated)
            return
        }

        sessionManager.emit(GameplayEvent.PlayerDamaged(remainingHp = hp, fellInPit = fellInPit))
        if (fellInPit) {
            val sx = mapManager.gateManager.spawnX
            val sy = mapManager.gateManager.spawnY
            playerController.respawnAt(sx, sy)
            renderPrevDragonX = sx
            renderPrevDragonY = sy
            invulnTimer = GameConstants.INVULN_TIME
        } else {
            invulnTimer = GameConstants.INVULN_TIME
            playerController.applyHitKnockback(facingRight)
        }
    }

    private fun triggerVictory(
        burstX: Float = finishLineX,
        burstY: Float = dragonY + GameConstants.DRAGON_HEIGHT * 0.5f
    ) {
        if (levelCleared || isDead) return
        levelCleared = true
        playerController.freezeOnVictory()
        fireTimer = 0f
        ambientMouthOpen = false
        spawnBurst(burstX, burstY, ParticleKind.SPARK, 24)

        val elapsed = runTimeSeconds.toInt()
        val stars = calculateVictoryStars(
            gems = gemsCollected,
            totalGems = totalGems,
            hp = hp,
            maxHp = GameConstants.MAX_HP,
            elapsedSeconds = elapsed,
            parTimeSeconds = currentLevel.config.parTimeSeconds
        )
        sessionManager.emit(
            GameplayEvent.LevelCleared(
                levelId = currentLevel.config.id,
                stars = stars,
                coins = gemsCollected,
                totalCoins = totalGems,
                elapsedSeconds = elapsed
            )
        )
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

    private companion object {
        const val FIXED_DT_D = 1.0 / 60.0
        const val FIXED_DT_EPSILON = 1e-6
    }
}
