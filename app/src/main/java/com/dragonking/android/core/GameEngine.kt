package com.dragonking.android.core

import com.dragonking.android.entities.bosses.BossAssetPathResolver
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.entities.bosses.WorkspaceFileBossPathResolver
import com.dragonking.android.entities.bosses.vorak.VorakAssetLoader
import com.dragonking.android.entities.bosses.vorak.VorakBossAi
import com.dragonking.android.entities.bosses.vorak.VorakBossEntity
import com.dragonking.android.entities.bosses.vorak.VorakBossState
import com.dragonking.android.entities.bosses.vorak.VorakConfigLoader
import com.dragonking.android.entities.bosses.vorak.VorakImpactEvent
import com.dragonking.android.entities.dragons.CharacterAbilityProfile
import com.dragonking.android.entities.dragons.DragonAbilityRegistry
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.entities.dragons.MAX_SPECIAL_ABILITY_SLOTS
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Modular 2D platformer simulation engine with fixed-timestep physics (FPS-independent across
 * 30/60/90 FPS), delegating locomotion/collision to [PlayerMovementController], map triggers/coins/gates
 * to [MapGameplayManager], combat to [CombatDamageManager], enemies to [EnemyController],
 * boss/destruction/atmosphere to [VorakBossAi] & [EnvironmentalReactionManager], and
 * run telemetry/events to [LevelSessionManager].
 */
class GameEngine(
    initialLevel: GameLevel = LevelRegistry.defaultLevel,
    private val bossAssetResolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()
) {
    var currentLevel: GameLevel = initialLevel
        private set

    var graphicsQuality: GraphicsQuality = GraphicsQuality.HD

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
    var tailSwipeTimer = 0f
        private set
    var fireBlastTimer = 0f
        private set
    private var fireBlastStreamTimer = 0f
    private var fireBlastStreamAccum = 0f
    private var activeFireBlastId = 0
    private var blastIdCounter = 0
    var ambientMouthOpen = false
        private set
    private var ambientMouthTimer = 0f
    private var ambientSparkAccum = 0f
    var maxHp = GameConstants.MAX_HP
        private set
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
    val activeCheckpointId: String?
        get() = if (hasActiveCheckpoint && activeCheckpointCol >= 0) "cp_col_$activeCheckpointCol" else null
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

    // Active Dragon Model & Dynamic Abilities
    val activeDragonDescriptor = DragonRegistry.RED_DRAGON
    val dragonModel = RedDragonModel()
    var abilityProfile: CharacterAbilityProfile = DragonAbilityRegistry.forDragon(activeDragonDescriptor.id)
        private set
    val abilityCooldowns = FloatArray(MAX_SPECIAL_ABILITY_SLOTS)
    private val mouthOffsetScratch = FloatArray(2)

    // Pooled entities (zero per-frame allocations)
    val particles = Array(GameConstants.MAX_PARTICLES) { FireParticle() }
    val enemies: MutableList<BasicEnemy> get() = mapManager.enemyController.enemies
    val eliteEnemies: MutableList<EliteEnemy> get() = mapManager.eliteEnemyController.enemies
    val movingPlatforms: MutableList<MovingPlatform> get() = mapManager.movingPlatforms
    val collapsingPlatforms: MutableList<CollapsingPlatform> get() = mapManager.collapsingPlatforms
    val swingingHazards: MutableList<SwingingHazard> get() = mapManager.swingingHazards
    val fallingRocks: MutableList<FallingRockHazard> get() = mapManager.fallingRocks
    val switches: MutableList<InteractiveSwitch> get() = mapManager.switches
    val lockedGates: MutableList<LockedGate> get() = mapManager.lockedGates
    val destructibles: MutableList<DestructibleObject> get() = mapManager.destructibles
    val waterZones: MutableList<WaterZone> get() = mapManager.waterZones
    val windZones: MutableList<WindZone> get() = mapManager.windZones
    val glideZones: MutableList<GlideZone> get() = mapManager.glideZones
    val trapCrushers: MutableList<TrapCrusher> get() = mapManager.trapCoordinator.crushers
    val hiddenBlades: MutableList<HiddenBlade> get() = mapManager.trapCoordinator.hiddenBlades
    val rotatingBlades: MutableList<RotatingBlade> get() = mapManager.trapCoordinator.rotatingBlades
    val pressurePlates: MutableList<PressurePlate> get() = mapManager.trapCoordinator.pressurePlates
    val timedDoors: MutableList<TimedDoor> get() = mapManager.trapCoordinator.timedDoors
    val forgeCarts: MutableList<ForgeCart> get() = mapManager.crucibleCoordinator.forgeCarts
    val steamVents: MutableList<SteamVentHazard> get() = mapManager.crucibleCoordinator.steamVents
    val lavaChannels: MutableList<LavaChannel> get() = mapManager.crucibleCoordinator.lavaChannels
    val sluiceGates: MutableList<SluiceGate> get() = mapManager.crucibleCoordinator.sluiceGates
    val sluiceSwitches: MutableList<SluiceSwitch> get() = mapManager.crucibleCoordinator.sluiceSwitches
    val thermalUpdrafts: MutableList<ThermalUpdraftZone> get() = mapManager.crucibleCoordinator.thermalUpdrafts
    val rotatingHammers: MutableList<RotatingForgeHammer> get() = mapManager.crucibleCoordinator.rotatingHammers

    val debrisPool = DebrisFragmentPool()
    val groundCrackPool = GroundCrackPool()
    val atmospherePool = AtmosphericParticlePool()

    var vorakBoss: VorakBossEntity? = null
        private set

    val isGoalLocked: Boolean
        get() {
            if (currentLevel.config.requireEliteDefeat) {
                for (i in eliteEnemies.indices) {
                    if (!eliteEnemies[i].isPermanentlyDead) return true
                }
                for (i in enemies.indices) {
                    val e = enemies[i]
                    if (e.isElite && !e.isPermanentlyDead) return true
                }
            }
            return currentLevel.config.requireBossDefeat && vorakBoss?.isPermanentlyDefeated != true
        }

    private var accumulator: Double = 0.0
    private var renderPrevDragonX = 32f
    private var renderPrevDragonY = 140f
    private var renderPrevCameraX = 0f
    private var renderPrevCameraY = 0f
    private var lastVirtualWidth: Int = 340
    private var lastVirtualHeight: Int = GameConstants.VIRTUAL_HEIGHT
    private var pendingJumpPress = false
    private var pendingJumpRelease = false
    private var pendingFirePress = false
    private var prevFireHeldInStep = false
    private var pendingAbilityPressMask = 0
    private var prevAbilityHeldMaskInStep = 0
    private var cachedStepInput: InputState = InputState()
    private var lastHudSnapshot: HudSnapshot? = null
    private var lastHudLevelId: String = ""
    private var lastHudAbilityProfile: CharacterAbilityProfile? = null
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

    val renderVorakX: Float
        get() {
            val b = vorakBoss ?: return 0f
            return b.prevX + (b.x - b.prevX) * renderAlpha
        }

    val renderVorakY: Float
        get() {
            val b = vorakBoss ?: return 0f
            return b.prevY + (b.y - b.prevY) * renderAlpha
        }

    init {
        resetLevel()
    }

    fun loadLevel(level: GameLevel) {
        currentLevel = level
        resetLevel()
    }

    fun setCharacterAbilityProfile(profile: CharacterAbilityProfile) {
        abilityProfile = profile
        abilityCooldowns.fill(0f)
    }

    fun configureMaxHearts(validatedMaxHearts: Int) {
        val clamped = validatedMaxHearts.coerceIn(GameConstants.MAX_HP, 5)
        maxHp = clamped
        if (!isDead) {
            hp = clamped
        } else {
            hp = hp.coerceIn(0, clamped)
        }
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

        debrisPool.clear()
        groundCrackPool.clear()
        atmospherePool.reset()
        initializeVorakIfConfigured()
        seedAmbientSuspendedFragments()

        fireTimer = 0f
        fireSpawnAccum = 0f
        tailSwipeTimer = 0f
        fireBlastTimer = 0f
        fireBlastStreamTimer = 0f
        fireBlastStreamAccum = 0f
        activeFireBlastId = 0
        blastIdCounter = 0
        abilityCooldowns.fill(0f)
        ambientMouthOpen = false
        ambientMouthTimer = 0f
        ambientSparkAccum = 0f
        maxHp = GameConstants.MAX_HP
        hp = maxHp
        invulnTimer = 0f
        animTime = 0f
        runTimeSeconds = 0f
        isDead = false
        levelCleared = false
        smoothedCamLead = 24f
        snapCameraToPlayer(lastVirtualWidth, lastVirtualHeight)
        renderPrevDragonX = dragonX
        renderPrevDragonY = dragonY
        screenShakeTimer = 0f
        accumulator = 0.0
        pendingJumpPress = false
        pendingJumpRelease = false
        pendingFirePress = false
        prevFireHeldInStep = false
        pendingAbilityPressMask = 0
        prevAbilityHeldMaskInStep = 0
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
        hp = maxHp
        val sx = mapManager.gateManager.spawnX
        val sy = mapManager.gateManager.spawnY
        playerController.respawnAt(sx, sy)
        renderPrevDragonX = sx
        renderPrevDragonY = sy
        snapCameraToPlayer(lastVirtualWidth, lastVirtualHeight)
        fireTimer = 0f
        tailSwipeTimer = 0f
        fireBlastTimer = 0f
        fireBlastStreamTimer = 0f
        fireBlastStreamAccum = 0f
        abilityCooldowns.fill(0f)
        ambientMouthOpen = false
        invulnTimer = GameConstants.INVULN_TIME
        accumulator = 0.0
        pendingJumpPress = false
        pendingJumpRelease = false
        pendingFirePress = false
        prevFireHeldInStep = false
        pendingAbilityPressMask = 0
        prevAbilityHeldMaskInStep = 0
        for (p in particles) p.active = false
        mapManager.resetTransientMechanicsOnRespawn()
        vorakBoss?.resetEncounterPreservingPermanentDefeat()
        mapManager.enemyController.relocateAwayFromSpawn(sx, GameConstants.DRAGON_WIDTH)
        mapManager.eliteEnemyController.relocateAwayFromSpawn(sx, GameConstants.DRAGON_WIDTH)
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
        lastVirtualWidth = virtualWidth
        lastVirtualHeight = virtualHeight
        val clampedDt = min(rawDeltaSeconds, GameConstants.MAX_FRAME_DELTA).toDouble()
        accumulator += clampedDt
        if (input.jumpJustPressed) pendingJumpPress = true
        if (input.jumpJustReleased) pendingJumpRelease = true
        if (input.fireJustPressed || (input.fireHeld && !prevFireHeldInStep)) {
            pendingFirePress = true
        }
        prevFireHeldInStep = input.fireHeld

        val heldAbilityMask = input.abilityHeldMask or (if (input.fireHeld) 1 else 0)
        val risingAbilityMask =
            input.abilityJustPressedMask or
                (heldAbilityMask and prevAbilityHeldMaskInStep.inv()) or
                (if (input.fireJustPressed) 1 else 0)
        pendingAbilityPressMask = pendingAbilityPressMask or risingAbilityMask
        prevAbilityHeldMaskInStep = heldAbilityMask

        while (accumulator + FIXED_DT_EPSILON >= FIXED_DT_D) {
            renderPrevDragonX = dragonX
            renderPrevDragonY = dragonY
            renderPrevCameraX = cameraX
            renderPrevCameraY = cameraY
            mapManager.enemyController.snapshotRenderPositions()
            mapManager.eliteEnemyController.snapshotRenderPositions()
            mapManager.snapshotMovingPlatforms()
            mapManager.snapshotMechanicsRenderPositions()
            debrisPool.snapshotRenderPositions()
            vorakBoss?.snapshotRenderPositions()

            val stepInput = if (
                input.jumpJustPressed == pendingJumpPress &&
                input.jumpJustReleased == pendingJumpRelease &&
                input.fireJustPressed == pendingFirePress &&
                input.abilityHeldMask == heldAbilityMask &&
                input.abilityJustPressedMask == pendingAbilityPressMask
            ) {
                input
            } else {
                val prevInput = cachedStepInput
                if (prevInput.moveLeft == input.moveLeft &&
                    prevInput.moveRight == input.moveRight &&
                    prevInput.jumpHeld == input.jumpHeld &&
                    prevInput.jumpJustPressed == pendingJumpPress &&
                    prevInput.jumpJustReleased == pendingJumpRelease &&
                    prevInput.fireHeld == input.fireHeld &&
                    prevInput.fireJustPressed == pendingFirePress &&
                    prevInput.abilityHeldMask == heldAbilityMask &&
                    prevInput.abilityJustPressedMask == pendingAbilityPressMask
                ) {
                    prevInput
                } else {
                    InputState(
                        moveLeft = input.moveLeft,
                        moveRight = input.moveRight,
                        jumpHeld = input.jumpHeld,
                        jumpJustPressed = pendingJumpPress,
                        jumpJustReleased = pendingJumpRelease,
                        fireHeld = input.fireHeld,
                        fireJustPressed = pendingFirePress,
                        abilityHeldMask = heldAbilityMask,
                        abilityJustPressedMask = pendingAbilityPressMask
                    ).also { cachedStepInput = it }
                }
            }
            pendingJumpPress = false
            pendingJumpRelease = false
            pendingFirePress = false
            pendingAbilityPressMask = 0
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
        for (i in destructibles.indices) {
            if (destructibles[i].step(dt)) {
                sessionManager.emit(GameplayEvent.ObjectDestroyed(destructibles[i].id, destructibles[i].material))
            }
        }
        groundCrackPool.step(dt)
        debrisPool.step(
            dt = dt,
            animTime = animTime,
            grid = grid,
            levelRows = levelRows,
            levelCols = levelCols,
            windForceX = playerController.currentWindForceX,
            windForceY = playerController.currentWindForceY,
            dragonX = dragonX,
            dragonY = dragonY,
            onFallingFragmentHitPlayer = { damageOrRespawn(fellInPit = false) }
        )
        atmospherePool.step(
            dt = dt,
            cameraX = cameraX,
            cameraY = cameraY,
            virtualWidth = virtualWidth,
            virtualHeight = virtualHeight,
            windZones = windZones,
            waterZones = waterZones,
            quality = graphicsQuality,
            isAbyssBiome = currentLevel.config.biome == LevelBiome.SHATTERED_ABYSS
        )

        if (isDead || levelCleared) {
            return
        }

        runTimeSeconds += dt

        if (invulnTimer > 0f) {
            invulnTimer = max(0f, invulnTimer - dt)
        }
        mapManager.gateManager.stepTimer(dt)

        // 0. Step rail-guided Moving Platforms & Forge Carts
        mapManager.updateMovingPlatforms(dt)
        mapManager.crucibleCoordinator.stepPrePlayer(dt, dragonX, sessionManager)

        // 1–5. Player movement, deterministic jump & double-jump, swim/glide/wind/updraft & swept collisions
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
            onDoubleJumpBurst = { cx, cy -> spawnBurst(cx, cy, ParticleKind.SPARK, 7) },
            collapsingPlatforms = collapsingPlatforms,
            lockedGates = lockedGates,
            destructibles = destructibles,
            timedDoors = timedDoors,
            waterZones = waterZones,
            windZones = windZones,
            glideZones = glideZones,
            onOxygenDepletedTick = { damageOrRespawn(fellInPit = false) },
            onSplashEntered = { zoneId ->
                spawnBurst(dragonX + GameConstants.DRAGON_WIDTH * 0.5f, dragonY + GameConstants.DRAGON_HEIGHT, ParticleKind.SMOKE, 6)
            },
            thermalUpdrafts = thermalUpdrafts,
            forgeCarts = forgeCarts
        )

        // 5b. Step collapsing platforms, swinging pendulums, falling rocks, switches, locked gates, L4 traps & L5 crucible mechanics
        mapManager.updateMechanics(
            dt = dt,
            animTime = animTime,
            standingCollapsingPlatformId = playerController.standingCollapsingPlatformId,
            dragonX = dragonX,
            dragonY = dragonY,
            particles = particles,
            session = sessionManager,
            onHazardHit = { damageOrRespawn(fellInPit = false) },
            onBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) },
            onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
            debrisPool = debrisPool
        )

        if (isDead || levelCleared) {
            return
        }

        // 6. Pit Fall Check
        if (dragonY > worldHeight + 8f) {
            damageOrRespawn(fellInPit = true)
            return
        }

        // 7. Dynamic Dragon Ability System (Normal Fire Breath, 360 Tail Swipe, Dragon Fire Blast, + dynamic slots)
        for (i in abilityCooldowns.indices) {
            if (abilityCooldowns[i] > 0f) {
                abilityCooldowns[i] = max(0f, abilityCooldowns[i] - dt)
            }
        }
        if (tailSwipeTimer > 0f) {
            tailSwipeTimer = max(0f, tailSwipeTimer - dt)
        }
        if (fireBlastTimer > 0f) {
            fireBlastTimer = max(0f, fireBlastTimer - dt)
        }

        val unlocked = abilityProfile.unlockedAbilities
        var normalFireUnlocked = false
        var tailSwipeCooldownCfg = GameConstants.TAIL_SWIPE_COOLDOWN
        var tailSwipeUnlocked = false
        var fireBlastCooldownCfg = GameConstants.FIRE_BLAST_COOLDOWN
        var fireBlastUnlocked = false

        for (i in unlocked.indices) {
            val ability = unlocked[i]
            when (ability.id) {
                DragonAbilityRegistry.NORMAL_FIRE_BREATH.id -> normalFireUnlocked = true
                DragonAbilityRegistry.TAIL_SWIPE.id -> {
                    tailSwipeUnlocked = true
                    tailSwipeCooldownCfg = ability.cooldownSeconds
                }
                DragonAbilityRegistry.DRAGON_FIRE_BLAST.id -> {
                    fireBlastUnlocked = true
                    fireBlastCooldownCfg = ability.cooldownSeconds
                }
                else -> {
                    val slot = ability.slotIndex
                    if (input.isAbilityJustPressed(slot) && abilityCooldowns[slot] <= 0f) {
                        abilityCooldowns[slot] = ability.cooldownSeconds
                        spawnBurst(
                            dragonX + GameConstants.DRAGON_WIDTH * 0.5f,
                            dragonY + GameConstants.DRAGON_HEIGHT * 0.5f,
                            ParticleKind.SPARK,
                            10
                        )
                    }
                }
            }
        }

        // Ability 2: 360-degree Tail Swipe (1.0s cooldown)
        if (tailSwipeUnlocked && input.isAbilityJustPressed(DragonAbilityRegistry.TAIL_SWIPE.slotIndex) &&
            abilityCooldowns[DragonAbilityRegistry.TAIL_SWIPE.slotIndex] <= 0f
        ) {
            executeTailSwipe(tailSwipeCooldownCfg)
        }

        // Ability 3: Dragon Fire Blast (5.0s cooldown, 2x range, 3x power)
        if (fireBlastUnlocked && input.isAbilityJustPressed(DragonAbilityRegistry.DRAGON_FIRE_BLAST.slotIndex) &&
            abilityCooldowns[DragonAbilityRegistry.DRAGON_FIRE_BLAST.slotIndex] <= 0f
        ) {
            executeFireBlast(fireBlastCooldownCfg)
        }

        if (fireBlastStreamTimer > 0f) {
            fireBlastStreamTimer = max(0f, fireBlastStreamTimer - dt)
            fireBlastStreamAccum += dt
            while (fireBlastStreamAccum >= 0.02f) {
                fireBlastStreamAccum -= 0.02f
                spawnFireBlastParticle(activeFireBlastId)
            }
        }

        // Ability 1: Normal Fire Breath (0s cooldown, continuous while held)
        val firingNormal = normalFireUnlocked && input.isAbilityHeld(0)
        if (normalFireUnlocked && input.isAbilityJustPressed(0)) {
            sessionManager.emit(GameplayEvent.PlayerFired)
        }
        if (firingNormal) {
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

            if (fireBlastTimer <= 0f && tailSwipeTimer <= 0f) {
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
            } else {
                ambientMouthOpen = fireBlastTimer > 0f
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
            attacking = fireTimer > 0f || fireBlastTimer > 0f,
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
            onVictory = { gx, gy -> triggerVictory(gx, gy) },
            goalLocked = isGoalLocked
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
            val camDeltaY = targetCamY - cameraY
            val stableOnFlatGround = onGround &&
                playerController.ridingPlatformId < 0 &&
                !playerController.isUnderwater &&
                abs(dragonY - playerController.prevY) < 1.5f
            if (stableOnFlatGround && abs(camDeltaY) <= 3.5f) {
                cameraY
            } else {
                cameraY + camDeltaY * min(1f, dt * 7.5f)
            }
        } else {
            (worldHeight - virtualHeight) * 0.72f
        }

        // 10. Centralized Combat & Enemy AI Update
        for (i in enemies.indices) {
            mapManager.combatManager.resolveFlameHitsOnEnemy(
                enemy = enemies[i],
                particles = particles,
                session = sessionManager,
                onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
                onSpawnBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) }
            )
        }
        val anyDragonAttack = fireTimer > 0f || fireBlastTimer > 0f || tailSwipeTimer > 0f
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
            dragonAttacking = anyDragonAttack
        )

        for (i in eliteEnemies.indices) {
            mapManager.combatManager.resolveFlameHitsOnEliteEnemy(
                enemy = eliteEnemies[i],
                particles = particles,
                session = sessionManager,
                onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
                onSpawnBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) }
            )
        }
        mapManager.eliteEnemyController.updateAll(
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
            onHitPlayer = { dmg -> damageOrRespawn(fellInPit = false, damageAmount = dmg) },
            gridRevision = mapManager.combatManager.gridRevision,
            dragonAttacking = anyDragonAttack,
            destructibles = destructibles
        )

        // 11. VORAK Boss AI, Flame Hits & Environmental Impact Reactions
        vorakBoss?.let { boss ->
            resolveFlameHitsOnVorak(boss)
            VorakBossAi.step(
                boss = boss,
                dt = dt,
                grid = grid,
                levelRows = levelRows,
                levelCols = levelCols,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonW = GameConstants.DRAGON_WIDTH,
                dragonH = GameConstants.DRAGON_HEIGHT,
                dragonDead = isDead,
                destructibles = destructibles,
                onAwakened = {
                    sessionManager.emit(GameplayEvent.BossAwakened(boss.config.id, boss.phaseTitle))
                },
                onAttackHitPlayer = { damage ->
                    damageOrRespawn(fellInPit = false, damageAmount = damage)
                },
                onImpactWave = { impact ->
                    dispatchVorakImpact(boss, impact)
                },
                onDefeatCompleted = {
                    spawnBurst(boss.x + boss.width * 0.5f, boss.y + boss.height * 0.5f, ParticleKind.SPARK, 24)
                    val reward = boss.config.reward
                    sessionManager.emit(
                        GameplayEvent.BossDefeated(
                            bossId = boss.config.id,
                            coins = reward.coins,
                            gems = reward.gems,
                            xp = reward.xp
                        )
                    )
                }
            )
            VorakBossAi.checkBodyContactWithPlayer(
                boss = boss,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonW = GameConstants.DRAGON_WIDTH,
                dragonH = GameConstants.DRAGON_HEIGHT,
                dragonDead = isDead,
                onHitPlayer = { damageOrRespawn(fellInPit = false) }
            )
        }
    }

    private fun executeTailSwipe(cooldownSeconds: Float) {
        abilityCooldowns[DragonAbilityRegistry.TAIL_SWIPE.slotIndex] = cooldownSeconds
        tailSwipeTimer = GameConstants.TAIL_SWIPE_DURATION
        dragonModel.tailSwipe(GameConstants.TAIL_SWIPE_DURATION)
        screenShakeTimer = max(screenShakeTimer, 0.11f)
        sessionManager.emit(GameplayEvent.PlayerTailSwiped)

        val dragonCenterX = dragonX + GameConstants.DRAGON_WIDTH * 0.5f
        val dragonCenterY = dragonY + GameConstants.DRAGON_HEIGHT * 0.5f
        spawnTailShockRing(dragonCenterX, dragonCenterY)

        val radius = GameConstants.TAIL_SWIPE_RADIUS
        val radiusSq = radius * radius

        for (i in enemies.indices) {
            val enemy = enemies[i]
            if (enemy.isPermanentlyDead) continue
            if (circleIntersectsRect(dragonCenterX, dragonCenterY, radiusSq, enemy.x, enemy.y, enemy.width, enemy.height)) {
                val enemyCenterX = enemy.x + enemy.width * 0.5f
                val knockDir = if (enemyCenterX >= dragonCenterX) 1f else -1f
                mapManager.combatManager.applyDirectAbilityHitOnEnemy(
                    enemy = enemy,
                    damage = GameConstants.TAIL_SWIPE_DAMAGE,
                    knockbackDir = knockDir,
                    knockbackMultiplier = GameConstants.TAIL_SWIPE_KNOCKBACK_MULT,
                    session = sessionManager,
                    onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
                    onSpawnBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) }
                )
            }
        }

        for (i in eliteEnemies.indices) {
            val elite = eliteEnemies[i]
            if (elite.isPermanentlyDead) continue
            if (circleIntersectsRect(dragonCenterX, dragonCenterY, radiusSq, elite.x, elite.y, elite.width, elite.height)) {
                val enemyCenterX = elite.x + elite.width * 0.5f
                val knockDir = if (enemyCenterX >= dragonCenterX) 1f else -1f
                mapManager.combatManager.applyDirectAbilityHitOnEliteEnemy(
                    enemy = elite,
                    damage = GameConstants.TAIL_SWIPE_DAMAGE,
                    knockbackDir = knockDir,
                    knockbackMultiplier = GameConstants.TAIL_SWIPE_KNOCKBACK_MULT,
                    session = sessionManager,
                    onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
                    onSpawnBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) }
                )
            }
        }

        vorakBoss?.let { boss ->
            if (circleIntersectsRect(dragonCenterX, dragonCenterY, radiusSq, boss.x, boss.y, boss.width, boss.height)) {
                val took = VorakBossAi.applyFlameDamage(
                    boss = boss,
                    damage = GameConstants.TAIL_SWIPE_DAMAGE,
                    playerCenterX = dragonCenterX,
                    onPhaseChanged = { phase, title ->
                        sessionManager.emit(GameplayEvent.BossPhaseChanged(boss.config.id, phase, title))
                    },
                    onImpactWave = { impact ->
                        dispatchVorakImpact(boss, impact)
                    },
                    bypassInvuln = true
                )
                if (took) {
                    spawnBurst(boss.x + boss.width * 0.5f, boss.y + boss.height * 0.5f, ParticleKind.SPARK, 9)
                    screenShakeTimer = max(screenShakeTimer, 0.12f)
                }
            }
        }

        // Break adjacent burnable tiles & destructibles around the 360-degree tail sweep
        val ts = GameConstants.TILE_SIZE.toFloat()
        val minCol = ((dragonCenterX - radius) / ts).toInt().coerceIn(0, levelCols - 1)
        val maxCol = ((dragonCenterX + radius) / ts).toInt().coerceIn(0, levelCols - 1)
        val minRow = ((dragonCenterY - radius) / ts).toInt().coerceIn(0, levelRows - 1)
        val maxRow = ((dragonCenterY + radius) / ts).toInt().coerceIn(0, levelRows - 1)
        for (r in minRow..maxRow) {
            for (c in minCol..maxCol) {
                if (circleIntersectsRect(dragonCenterX, dragonCenterY, radiusSq, c * ts, r * ts, ts, ts)) {
                    mapManager.combatManager.burnTileFromAbility(
                        grid = grid,
                        row = r,
                        col = c,
                        levelRows = levelRows,
                        levelCols = levelCols,
                        session = sessionManager,
                        onShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
                        onSpawnBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) }
                    )
                }
            }
        }

        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isSolid || !obj.breakableByFlame) continue
            if (circleIntersectsRect(dragonCenterX, dragonCenterY, radiusSq, obj.x, obj.y, obj.width, obj.height)) {
                val prevStage = obj.stage
                val broke = obj.applyDamage(2.2f, force = 2.0f, shakeStrength = 0.12f)
                spawnBurst(obj.x + obj.width * 0.5f, obj.y + obj.height * 0.5f, ParticleKind.WOOD_ASH, 5)
                if (obj.stage != prevStage) {
                    sessionManager.emit(GameplayEvent.ObjectDamaged(obj.id, obj.stage))
                    EnvironmentalReactionManager.spawnFragmentsForObject(
                        obj, count = 3, fragmentPool = debrisPool, quality = graphicsQuality
                    )
                }
                if (broke) {
                    sessionManager.emit(GameplayEvent.ObjectDestroyed(obj.id, obj.material))
                }
            }
        }
    }

    private fun executeFireBlast(cooldownSeconds: Float) {
        abilityCooldowns[DragonAbilityRegistry.DRAGON_FIRE_BLAST.slotIndex] = cooldownSeconds
        fireBlastTimer = GameConstants.FIRE_BLAST_DURATION
        fireBlastStreamTimer = 0.16f
        fireBlastStreamAccum = 0f
        activeFireBlastId = ++blastIdCounter
        dragonModel.fireBlast(GameConstants.FIRE_BLAST_DURATION)
        screenShakeTimer = max(screenShakeTimer, 0.13f)
        sessionManager.emit(GameplayEvent.PlayerFireBlasted)

        for (i in 0 until 6) {
            spawnFireBlastParticle(activeFireBlastId, i)
        }
    }

    private fun circleIntersectsRect(
        cx: Float,
        cy: Float,
        radiusSq: Float,
        rx: Float,
        ry: Float,
        rw: Float,
        rh: Float
    ): Boolean {
        val nearX = cx.coerceIn(rx, rx + rw)
        val nearY = cy.coerceIn(ry, ry + rh)
        val dx = cx - nearX
        val dy = cy - nearY
        return (dx * dx + dy * dy) <= radiusSq
    }

    private fun spawnTailShockRing(cx: Float, cy: Float) {
        var spawned = 0
        val count = 10
        for (p in particles) {
            if (!p.active) {
                val angle = (spawned.toFloat() / count.toFloat()) * (2f * PI.toFloat())
                val ca = cos(angle)
                val sa = sin(angle)
                p.active = true
                p.x = cx + ca * 10f
                p.y = cy + sa * 6f
                p.vx = ca * 115f
                p.vy = sa * 68f
                p.life = 0f
                p.maxLife = 0.24f
                p.size = 3
                p.kind = ParticleKind.TAIL_SHOCK
                p.deadlyToEnemies = false
                p.damage = 0
                p.isFireBlast = false
                p.blastId = 0
                p.spawnOriginX = cx
                p.maxTravelRange = GameConstants.TAIL_SWIPE_RADIUS
                spawned++
                if (spawned >= count) break
            }
        }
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
        slot.vx = dir * (168f + rng.nextFloat() * 48f) + dragonVx * 0.20f
        slot.vy = (rng.nextFloat() - 0.52f) * 32f
        slot.life = 0f
        slot.maxLife = 0.36f + rng.nextFloat() * 0.10f
        slot.size = if (rng.nextFloat() < 0.5f) 3 else 2
        slot.kind = ParticleKind.FLAME
        slot.deadlyToEnemies = true
        slot.damage = GameConstants.NORMAL_FIRE_DAMAGE
        slot.isFireBlast = false
        slot.blastId = 0
        slot.spawnOriginX = mouthX
        slot.maxTravelRange = GameConstants.FIRE_RANGE_X
    }

    private fun spawnFireBlastParticle(blastId: Int, laneIdx: Int = 0) {
        val slot = particles.firstOrNull { !it.active } ?: return
        val dir = if (facingRight) 1f else -1f
        dragonModel.mouthOffsetPx(facingRight, mouthOffsetScratch)
        val mouthX = dragonX + mouthOffsetScratch[0]
        val laneOffsetY = ((laneIdx % 3) - 1) * 2.2f
        val mouthY = dragonY + mouthOffsetScratch[1] + laneOffsetY + (rng.nextFloat() - 0.5f) * 2.5f

        slot.active = true
        slot.x = mouthX
        slot.y = mouthY
        slot.vx = dir * (312f + rng.nextFloat() * 32f)
        slot.vy = (rng.nextFloat() - 0.5f) * 14f
        slot.life = 0f
        slot.maxLife = 0.54f
        slot.size = if (rng.nextFloat() < 0.6f) 4 else 3
        slot.kind = ParticleKind.FLAME
        slot.deadlyToEnemies = true
        slot.damage = GameConstants.FIRE_BLAST_DAMAGE
        slot.isFireBlast = true
        slot.blastId = blastId
        slot.spawnOriginX = mouthX
        slot.maxTravelRange = GameConstants.FIRE_BLAST_RANGE_X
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
        slot.damage = 0
        slot.isFireBlast = false
        slot.blastId = 0
        slot.spawnOriginX = mouthX
        slot.maxTravelRange = GameConstants.FIRE_RANGE_X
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
                p.damage = 0
                p.isFireBlast = false
                p.blastId = 0
                p.spawnOriginX = cx
                p.maxTravelRange = GameConstants.FIRE_RANGE_X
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
                    if (p.isFireBlast) {
                        p.vy -= 6f * dt
                        p.vx *= 0.996f
                    } else {
                        p.vy -= 26f * dt
                        p.vx *= 0.985f
                    }
                    if (p.deadlyToEnemies && abs(p.x - p.spawnOriginX) >= p.maxTravelRange) {
                        p.kind = ParticleKind.SMOKE
                        p.deadlyToEnemies = false
                        p.vx *= 0.18f
                        p.vy = -18f
                        p.maxLife = min(p.maxLife, p.life + 0.12f)
                    }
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
                ParticleKind.TAIL_SHOCK -> {
                    p.vx *= 0.90f
                    p.vy *= 0.90f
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

            if (p.active && p.kind == ParticleKind.FLAME && p.deadlyToEnemies) {
                for (i in destructibles.indices) {
                    val obj = destructibles[i]
                    if (!obj.isSolid || !obj.breakableByFlame) continue
                    if (p.x >= obj.x - 1f && p.x <= obj.x + obj.width + 1f &&
                        p.y >= obj.y - 1f && p.y <= obj.y + obj.height + 1f
                    ) {
                        val prevStage = obj.stage
                        val dmg = if (p.isFireBlast) 2.8f else 1.35f
                        val broke = obj.applyDamage(dmg, force = if (p.isFireBlast) 2.4f else 1.5f, shakeStrength = 0.1f)
                        if (!p.isFireBlast) {
                            p.active = false
                        }
                        spawnBurst(p.x, p.y, ParticleKind.WOOD_ASH, 4)
                        if (obj.stage != prevStage) {
                            sessionManager.emit(GameplayEvent.ObjectDamaged(obj.id, obj.stage))
                            EnvironmentalReactionManager.spawnFragmentsForObject(
                                obj, count = 3, fragmentPool = debrisPool, quality = graphicsQuality
                            )
                        }
                        if (broke) {
                            sessionManager.emit(GameplayEvent.ObjectDestroyed(obj.id, obj.material))
                        }
                        break
                    }
                }
            }
        }
    }

    private fun resolveFlameHitsOnVorak(boss: VorakBossEntity) {
        if (boss.state == VorakBossState.DYING || boss.state == VorakBossState.DEFEATED || boss.isPermanentlyDefeated) {
            return
        }
        val playerCenterX = dragonX + GameConstants.DRAGON_WIDTH * 0.5f
        for (p in particles) {
            if (!p.active || !p.deadlyToEnemies || p.kind != ParticleKind.FLAME) continue
            if (p.x >= boss.x - 2f && p.x <= boss.x + boss.width + 2f &&
                p.y >= boss.y && p.y <= boss.y + boss.height
            ) {
                if (p.isFireBlast && mapManager.combatManager.hasVorakBeenHitByBlast(p.blastId)) {
                    continue
                }
                val took = VorakBossAi.applyFlameDamage(
                    boss = boss,
                    damage = p.damage,
                    playerCenterX = playerCenterX,
                    onPhaseChanged = { phase, title ->
                        sessionManager.emit(GameplayEvent.BossPhaseChanged(boss.config.id, phase, title))
                    },
                    onImpactWave = { impact ->
                        dispatchVorakImpact(boss, impact)
                    },
                    bypassInvuln = p.isFireBlast,
                    invulnOverrideSec = GameConstants.NORMAL_FIRE_HIT_INTERVAL
                )
                if (p.isFireBlast) {
                    mapManager.combatManager.markVorakHitByBlast(p.blastId)
                } else {
                    p.active = false
                }
                if (took) {
                    spawnBurst(p.x, p.y, ParticleKind.SPARK, if (p.isFireBlast) 10 else 5)
                    screenShakeTimer = max(screenShakeTimer, if (p.isFireBlast) 0.12f else 0.08f)
                }
                break
            }
        }
    }

    private fun dispatchVorakImpact(boss: VorakBossEntity, impact: VorakImpactEvent) {
        EnvironmentalReactionManager.triggerImpactWave(
            impactX = impact.x,
            impactY = impact.y,
            radius = impact.radius,
            destructionForce = impact.destructionForce,
            phaseMultiplier = impact.phaseMultiplier,
            bossPhase = boss.currentPhase,
            allowCracks = impact.allowGroundCracks,
            quality = graphicsQuality,
            grid = grid,
            levelRows = levelRows,
            levelCols = levelCols,
            destructibles = destructibles,
            fragmentPool = debrisPool,
            crackPool = groundCrackPool,
            shakeStrength = impact.shakeStrength,
            onCameraShake = { shake -> screenShakeTimer = max(screenShakeTimer, shake) },
            onBurst = { bx, by, kind, count -> spawnBurst(bx, by, kind, count) },
            onObjectDamaged = { obj -> sessionManager.emit(GameplayEvent.ObjectDamaged(obj.id, obj.stage)) },
            onObjectDestroyed = { obj -> sessionManager.emit(GameplayEvent.ObjectDestroyed(obj.id, obj.material)) },
            onRumble = { strength -> sessionManager.emit(GameplayEvent.EnvironmentalRumble(strength)) }
        )
    }

    private fun initializeVorakIfConfigured() {
        val cfg = currentLevel.config
        if (cfg.bossId != BossRegistry.VORAK.id) {
            vorakBoss = null
            return
        }
        val bundle = VorakAssetLoader.load(bossAssetResolver)
        val vorakConfig = VorakConfigLoader.load(bossAssetResolver)
        val ts = GameConstants.TILE_SIZE.toFloat()
        vorakBoss = VorakBossEntity(
            config = vorakConfig,
            bundle = bundle,
            spawnX = cfg.bossSpawnCol * ts,
            spawnY = (cfg.bossSpawnRow + 1) * ts - vorakConfig.hitboxHeight,
            triggerX = cfg.bossTriggerCol * ts,
            arenaMinX = cfg.bossArenaMinCol * ts,
            arenaMaxX = cfg.bossArenaMaxCol * ts,
            pursuitMinX = cfg.bossPursuitMinCol * ts,
            maxWorldX = worldWidth - ts
        ).apply { resetAll() }
    }

    private fun seedAmbientSuspendedFragments() {
        if (currentLevel.config.biome != LevelBiome.SHATTERED_ABYSS) return
        var seeded = 0
        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (obj.material == DestructibleMaterial.ABYSSAL_CRYSTAL && seeded < 10) {
                debrisPool.spawn(
                    x = obj.x + obj.width * 0.5f + ((seeded % 3) - 1) * 9f,
                    y = obj.y - 10f - (seeded % 2) * 8f,
                    vx = 0f,
                    vy = 0f,
                    size = 3.2f,
                    angularVel = if (seeded % 2 == 0) 0.9f else -0.9f,
                    material = DestructibleMaterial.ABYSSAL_CRYSTAL,
                    maxLife = 999f,
                    suspended = true,
                    canHurtPlayer = false,
                    quality = graphicsQuality
                )
                seeded++
            }
        }
    }

    private fun snapCameraToPlayer(virtualWidth: Int, virtualHeight: Int) {
        snapCameraToTarget(dragonX, dragonY, virtualWidth, virtualHeight)
    }

    private fun snapCameraToTarget(
        targetX: Float,
        targetY: Float,
        virtualWidth: Int,
        virtualHeight: Int
    ) {
        val maxCamX = max(0f, worldWidth - virtualWidth)
        val maxCamY = max(0f, worldHeight - virtualHeight)
        val targetCamX = (targetX + GameConstants.DRAGON_WIDTH * 0.5f + smoothedCamLead - virtualWidth * 0.42f)
            .coerceIn(0f, maxCamX)
        cameraX = targetCamX
        renderPrevCameraX = targetCamX
        cameraY = if (virtualHeight == worldHeight.toInt()) {
            0f
        } else if (virtualHeight < worldHeight) {
            (targetY + GameConstants.DRAGON_HEIGHT * 0.5f - virtualHeight * 0.58f)
                .coerceIn(0f, maxCamY)
        } else {
            (worldHeight - virtualHeight) * 0.72f
        }
        renderPrevCameraY = cameraY
    }

    private fun damageOrRespawn(fellInPit: Boolean, damageAmount: Int = 1) {
        if (!fellInPit && invulnTimer > 0f) return

        hp = max(0, hp - max(1, damageAmount))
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
            snapCameraToPlayer(lastVirtualWidth, lastVirtualHeight)
            mapManager.resetTransientMechanicsOnRespawn()
            vorakBoss?.resetEncounterPreservingPermanentDefeat()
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
        if (levelCleared || isDead || isGoalLocked) return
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
            maxHp = maxHp,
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
                maxHp = maxHp,
                elapsedSeconds = elapsed,
                parTimeSeconds = currentLevel.config.parTimeSeconds
            )
        } else {
            0
        }

        val eliteTotal = eliteEnemies.size
        var aliveEliteCount = 0
        var aliveEliteHpSum = 0
        var totalEliteMaxHpSum = 0
        for (i in 0 until eliteTotal) {
            val e = eliteEnemies[i]
            totalEliteMaxHpSum += e.maxHp
            if (!e.isPermanentlyDead) {
                aliveEliteCount++
                aliveEliteHpSum += e.hp
            }
        }
        var legacyEliteEnemy: BasicEnemy? = null
        if (aliveEliteCount == 0) {
            for (i in enemies.indices) {
                val e = enemies[i]
                if (e.isElite && !e.isPermanentlyDead) {
                    legacyEliteEnemy = e
                    break
                }
            }
        }
        val eliteActive = aliveEliteCount > 0 || legacyEliteEnemy != null
        val eliteHpSum = if (aliveEliteCount > 0) aliveEliteHpSum else (legacyEliteEnemy?.hp ?: 0)
        val eliteMaxHpSum = if (aliveEliteCount > 0) totalEliteMaxHpSum else (legacyEliteEnemy?.maxHp ?: 0)

        val boss = vorakBoss
        val levelId = currentLevel.config.id
        val bossActive = boss != null && boss.hasAwakened && !boss.isPermanentlyDefeated
        val bossName = boss?.config?.displayName ?: ""
        val bossTitle = boss?.phaseTitle ?: ""
        val bossHp = boss?.hp ?: 0
        val bossMaxHp = boss?.maxHp ?: 0
        val bossPhase = boss?.currentPhase ?: 1
        val goalLocked = isGoalLocked
        val checkpointRecent = checkpointBannerTimer > 0f
        val underwater = playerController.isUnderwater
        val oxygenRatio = playerController.oxygenRatio
        val gliding = playerController.isGliding
        val freefalling = playerController.isFreefalling
        val windForceX = playerController.currentWindForceX
        val windWarning = playerController.currentWindWarning

        val profile = abilityProfile
        val unlocked = profile.unlockedAbilities
        val prev = lastHudSnapshot
        var slotsChanged = prev == null ||
            lastHudAbilityProfile !== profile ||
            prev.abilitySlots.size != unlocked.size
        if (!slotsChanged && prev != null) {
            val prevSlots = prev.abilitySlots
            for (i in unlocked.indices) {
                val def = unlocked[i]
                val rem = abilityCooldowns[def.slotIndex]
                val active = when (def.id) {
                    DragonAbilityRegistry.NORMAL_FIRE_BREATH.id -> fireTimer > 0f
                    DragonAbilityRegistry.TAIL_SWIPE.id -> tailSwipeTimer > 0f
                    DragonAbilityRegistry.DRAGON_FIRE_BLAST.id -> fireBlastTimer > 0f
                    else -> false
                }
                val pSlot = prevSlots[i]
                if (pSlot.abilityId != def.id ||
                    pSlot.cooldownRemaining.toRawBits() != rem.toRawBits() ||
                    pSlot.isActive != active
                ) {
                    slotsChanged = true
                    break
                }
            }
        }

        if (!slotsChanged && prev != null &&
            lastHudLevelId == levelId &&
            prev.hp == hp &&
            prev.maxHp == maxHp &&
            prev.gems == gemsCollected &&
            prev.totalGems == totalGems &&
            prev.cratesBurned == cratesBurned &&
            prev.braziersLit == braziersLit &&
            prev.slimesDefeated == slimesDefeated &&
            prev.isDead == isDead &&
            prev.levelCleared == levelCleared &&
            prev.distancePercent == progress &&
            prev.elapsedSeconds == elapsed &&
            prev.victoryStars == stars &&
            prev.hasCheckpoint == hasActiveCheckpoint &&
            prev.checkpointActivatedRecently == checkpointRecent &&
            prev.goalLocked == goalLocked &&
            prev.eliteActive == eliteActive &&
            prev.eliteRemainingCount == aliveEliteCount &&
            prev.eliteTotalCount == eliteTotal &&
            prev.eliteHp == eliteHpSum &&
            prev.eliteMaxHp == eliteMaxHpSum &&
            prev.bossActive == bossActive &&
            prev.bossName == bossName &&
            prev.bossTitle == bossTitle &&
            prev.bossHp == bossHp &&
            prev.bossMaxHp == bossMaxHp &&
            prev.bossPhase == bossPhase &&
            prev.isUnderwater == underwater &&
            prev.oxygenRatio.toRawBits() == oxygenRatio.toRawBits() &&
            prev.isGliding == gliding &&
            prev.isFreefalling == freefalling &&
            prev.windForceX.toRawBits() == windForceX.toRawBits() &&
            prev.windWarning.toRawBits() == windWarning.toRawBits() &&
            prev.tailSwipeTimer.toRawBits() == tailSwipeTimer.toRawBits()
        ) {
            return prev
        }

        val abilitySlotSnapshots = if (!slotsChanged && prev != null) {
            prev.abilitySlots
        } else {
            List(unlocked.size) { i ->
                val def = unlocked[i]
                val rem = abilityCooldowns[def.slotIndex]
                val active = when (def.id) {
                    DragonAbilityRegistry.NORMAL_FIRE_BREATH.id -> fireTimer > 0f
                    DragonAbilityRegistry.TAIL_SWIPE.id -> tailSwipeTimer > 0f
                    DragonAbilityRegistry.DRAGON_FIRE_BLAST.id -> fireBlastTimer > 0f
                    else -> false
                }
                HudAbilitySlotSnapshot(
                    abilityId = def.id,
                    slotIndex = def.slotIndex,
                    name = def.name,
                    iconKind = def.iconKind,
                    cooldownTotal = def.cooldownSeconds,
                    cooldownRemaining = rem,
                    isActive = active
                )
            }
        }

        val eliteHudTitle = if (!eliteActive) {
            ""
        } else if (prev != null &&
            lastHudLevelId == levelId &&
            prev.eliteActive &&
            prev.eliteRemainingCount == aliveEliteCount &&
            prev.eliteTotalCount == eliteTotal
        ) {
            prev.eliteTitle
        } else {
            when {
                levelId == "level-2" -> "OBSIDIAN CHAMPION"
                levelId == "level-3" -> if (eliteTotal > 1) "CITADEL WARDENS ($aliveEliteCount/$eliteTotal)" else "CITADEL WARDEN"
                levelId == "level-4" -> "ABYSSAL VANGUARD ($aliveEliteCount/$eliteTotal)"
                levelId == "level-5" -> "CRUCIBLE ENFORCERS ($aliveEliteCount/$eliteTotal)"
                eliteTotal > 1 -> "ELITE GUARD ($aliveEliteCount/$eliteTotal)"
                else -> "CITADEL WARDEN"
            }
        }

        val snapshot = HudSnapshot(
            hp = hp,
            maxHp = maxHp,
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
            checkpointActivatedRecently = checkpointRecent,
            goalLocked = goalLocked,
            eliteActive = eliteActive,
            eliteTitle = eliteHudTitle,
            eliteRemainingCount = aliveEliteCount,
            eliteTotalCount = eliteTotal,
            eliteHp = eliteHpSum,
            eliteMaxHp = eliteMaxHpSum,
            bossActive = bossActive,
            bossName = bossName,
            bossTitle = bossTitle,
            bossHp = bossHp,
            bossMaxHp = bossMaxHp,
            bossPhase = bossPhase,
            isUnderwater = underwater,
            oxygenRatio = oxygenRatio,
            isGliding = gliding,
            isFreefalling = freefalling,
            windForceX = windForceX,
            windWarning = windWarning,
            tailSwipeTimer = tailSwipeTimer,
            tailSwipeDuration = GameConstants.TAIL_SWIPE_DURATION,
            abilitySlots = abilitySlotSnapshots
        )
        lastHudLevelId = levelId
        lastHudAbilityProfile = profile
        lastHudSnapshot = snapshot
        return snapshot
    }

    private companion object {
        const val FIXED_DT_D = 1.0 / 60.0
        const val FIXED_DT_EPSILON = 1e-6
    }
}
