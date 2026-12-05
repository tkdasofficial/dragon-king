package com.dragonking.android.core

import com.dragonking.android.core.world3d.Camera3DController
import com.dragonking.android.core.world3d.Enemy3DController
import com.dragonking.android.core.world3d.Enemy3DInstance
import com.dragonking.android.core.world3d.GateKind3D
import com.dragonking.android.core.world3d.HazardKind3D
import com.dragonking.android.core.world3d.Player3DMovement
import com.dragonking.android.core.world3d.SectionZone3D
import com.dragonking.android.core.world3d.World3DLevel
import com.dragonking.android.entities.bosses.BossAssetPathResolver
import com.dragonking.android.entities.bosses.WorkspaceFileBossPathResolver
import com.dragonking.android.entities.bosses.vorak.VorakBossEntity
import com.dragonking.android.entities.dragons.CharacterAbilityProfile
import com.dragonking.android.entities.dragons.DragonAbilityRegistry
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.entities.dragons.MAX_SPECIAL_ABILITY_SLOTS
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAi
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.world.GameLevel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full 3D third-person adventure simulation engine with fixed-timestep physics (60Hz fixed dt,
 * deterministic across 30/60/90 FPS), 3D third-person camera with raycast occlusion pull-in,
 * 3D player locomotion, modular 3D encounters, puzzles/gates, checkpoints, and Sandbox combat mode.
 */
class GameEngine(
    initialLevel: GameLevel? = null,
    @Suppress("unused") private val bossAssetResolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()
) {
    var currentLevel: GameLevel? = initialLevel
        private set

    var activeWorld3D: World3DLevel? = null
        private set

    var graphicsQuality: GraphicsQuality = GraphicsQuality.HD

    val playerController = Player3DMovement()
    val camera3D = Camera3DController()
    val enemy3DController = Enemy3DController()
    val mapManager = MapGameplayManager()
    val sessionManager = LevelSessionManager()

    // Legacy accessors preserved for compatibility
    val grid: Array<Array<TileType>> get() = mapManager.grid
    val levelCols: Int get() = mapManager.levelCols
    val levelRows: Int get() = mapManager.levelRows
    val worldWidth: Float get() = activeWorld3D?.mainRouteLengthMeters ?: 240f
    val worldHeight: Float get() = GameConstants.VIRTUAL_HEIGHT.toFloat()

    // Player 3D state delegates
    val dragonX: Float get() = playerController.x
    val dragonY: Float get() = playerController.y
    val dragonZ: Float get() = playerController.z
    val dragonVx: Float get() = playerController.vx
    val dragonVy: Float get() = playerController.vy
    val dragonVz: Float get() = playerController.vz
    val dragonYawRad: Float get() = playerController.yawRad
    val facingRight: Boolean get() = sin(dragonYawRad) >= 0f
    val onGround: Boolean get() = playerController.onGround
    val isRunning: Boolean get() = playerController.isRunning
    val movementState: PlayerMovementState get() = playerController.movementState
    val coyoteTimer: Float get() = playerController.coyoteTimer
    val jumpBufferTimer: Float get() = playerController.jumpBufferTimer
    val jumpsRemaining: Int get() = playerController.jumpsRemaining
    val doubleJumpWingBoostTimer: Float get() = playerController.doubleJumpWingBoostTimer

    // 3D Camera state delegates
    val cameraYawRad: Float get() = camera3D.yawRad
    val cameraPitchRad: Float get() = camera3D.pitchRad
    val cameraDistance: Float get() = camera3D.effectiveDistance
    val camPosX: Float get() = camera3D.posX
    val camPosY: Float get() = camera3D.posY
    val camPosZ: Float get() = camera3D.posZ
    val camTargetX: Float get() = camera3D.targetX
    val camTargetY: Float get() = camera3D.targetY
    val camTargetZ: Float get() = camera3D.targetZ

    // Legacy 2D camera alias preserved for render helpers
    var cameraX = 0f
        private set
    var cameraY = 0f
        private set
    val renderCameraX: Float get() = cameraX
    val renderCameraY: Float get() = cameraY

    // Legacy mechanism delegates preserved for PixelRenderer & existing test compatibility
    val movingPlatforms: List<MovingPlatform> get() = mapManager.movingPlatforms
    val collapsingPlatforms: List<CollapsingPlatform> get() = mapManager.collapsingPlatforms
    val swingingHazards: List<SwingingHazard> get() = mapManager.swingingHazards
    val fallingRocks: List<FallingRockHazard> get() = mapManager.fallingRocks
    val switches: List<InteractiveSwitch> get() = mapManager.switches
    val lockedGates: List<LockedGate> get() = mapManager.lockedGates
    val destructibles: List<DestructibleObject> get() = mapManager.destructibles
    val waterZones: List<WaterZone> get() = mapManager.waterZones
    val windZones: List<WindZone> get() = mapManager.windZones
    val glideZones: List<GlideZone> get() = mapManager.glideZones
    val pressurePlates: List<PressurePlate> get() = mapManager.trapCoordinator.pressurePlates
    val timedDoors: List<TimedDoor> get() = mapManager.trapCoordinator.timedDoors
    val trapCrushers: List<TrapCrusher> get() = mapManager.trapCoordinator.crushers
    val hiddenBlades: List<HiddenBlade> get() = mapManager.trapCoordinator.hiddenBlades
    val rotatingBlades: List<RotatingBlade> get() = mapManager.trapCoordinator.rotatingBlades
    val thermalUpdrafts: List<ThermalUpdraftZone> get() = mapManager.crucibleCoordinator.thermalUpdrafts
    val lavaChannels: List<LavaChannel> get() = mapManager.crucibleCoordinator.lavaChannels
    val sluiceGates: List<SluiceGate> get() = mapManager.crucibleCoordinator.sluiceGates
    val sluiceSwitches: List<SluiceSwitch> get() = mapManager.crucibleCoordinator.sluiceSwitches
    val steamVents: List<SteamVentHazard> get() = mapManager.crucibleCoordinator.steamVents
    val forgeCarts: List<ForgeCart> get() = mapManager.crucibleCoordinator.forgeCarts
    val rotatingHammers: List<RotatingForgeHammer> get() = mapManager.crucibleCoordinator.rotatingHammers
    val renderVorakX: Float get() = vorakBoss?.x ?: 0f
    val renderVorakY: Float get() = vorakBoss?.y ?: 0f
    val finishLineCol: Int get() = (levelCols - 3).coerceAtLeast(1)
    val finishLineX: Float get() = finishLineCol * GameConstants.TILE_SIZE.toFloat()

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

    // Checkpoints, Coins, Secrets, Gates
    private var activeSpawnX = 0f
    private var activeSpawnY = 0f
    private var activeSpawnZ = 0f
    private var activeSpawnYaw = 0f
    var activeCheckpointId: String? = null
        private set
    var hasActiveCheckpoint: Boolean = false
        private set
    var checkpointsActivated: Int = 0
        private set
    var checkpointBannerTimer: Float = 0f
        private set

    var gemsCollected: Int = 0
        private set
    var xpEarned: Int = 0
        private set
    val totalGems: Int get() = activeWorld3D?.totalCoinsValue ?: 0
    var cratesBurned: Int = 0
        private set
    var braziersLit: Int = 0
        private set
    var slimesDefeated: Int = 0
        private set
    val enemiesDefeated: Int get() = slimesDefeated

    var recentSecretTitle: String = ""
        private set
    private var secretBannerTimer: Float = 0f

    var screenShakeTimer = 0f
        private set

    val activeDragonDescriptor = DragonRegistry.RED_DRAGON
    val dragonModel = RedDragonModel()
    var abilityProfile: CharacterAbilityProfile = DragonAbilityRegistry.forDragon(activeDragonDescriptor.id)
        private set
    val abilityCooldowns = FloatArray(MAX_SPECIAL_ABILITY_SLOTS)

    val particles = Array(GameConstants.MAX_PARTICLES) { FireParticle() }
    val enemies: MutableList<BasicEnemy> = mutableListOf()
    val eliteEnemies: MutableList<EliteEnemy> = mutableListOf()
    val atmospherePool = AtmosphericParticlePool()
    val debrisPool = DebrisFragmentPool()
    val groundCrackPool = GroundCrackPool()

    var vorakBoss: VorakBossEntity? = null
        private set

    val currentSection: SectionZone3D?
        get() = activeWorld3D?.sectionAt(dragonZ)

    val isGoalLocked: Boolean
        get() {
            val w = activeWorld3D ?: return false
            if (w.requireFinalEliteDefeat && enemy3DController.hasAliveElite()) return true
            return false
        }

    private var accumulator: Double = 0.0
    private var lastVirtualWidth: Int = 340
    private var lastVirtualHeight: Int = GameConstants.VIRTUAL_HEIGHT
    private var pendingJumpPress = false
    private var pendingJumpRelease = false
    private var pendingFirePress = false
    private var prevFireHeldInStep = false
    private var pendingAbilityPressMask = 0
    private var prevAbilityHeldMaskInStep = 0
    private var pendingCamDeltaYaw = 0f
    private var pendingCamDeltaPitch = 0f
    private var lastHudSnapshot: HudSnapshot? = null
    private var lastHudLevelId: String = ""
    private var lastHudAbilityProfile: CharacterAbilityProfile? = null
    private val rng = Random(42)

    val renderAlpha: Float
        get() = if (isDead || levelCleared) 1f else (accumulator.toFloat() / GameConstants.FIXED_DT).coerceIn(0f, 1f)

    val renderDragonX: Float get() = playerController.prevX + (dragonX - playerController.prevX) * renderAlpha
    val renderDragonY: Float get() = playerController.prevY + (dragonY - playerController.prevY) * renderAlpha
    val renderDragonZ: Float get() = playerController.prevZ + (dragonZ - playerController.prevZ) * renderAlpha

    init {
        resetLevel()
    }

    fun loadLevel(level: GameLevel?) {
        currentLevel = level
        resetLevel()
    }

    fun setViewDistance(distance: ViewDistance) {
        camera3D.setViewDistance(distance)
        camera3D.snapTo(dragonX, dragonY, dragonZ, activeWorld3D, resetAngles = false)
    }

    fun setCharacterAbilityProfile(profile: CharacterAbilityProfile) {
        abilityProfile = profile
        abilityCooldowns.fill(0f)
    }

    fun configureMaxHearts(validatedMaxHearts: Int) {
        val clamped = validatedMaxHearts.coerceIn(GameConstants.MAX_HP, 5)
        maxHp = clamped
        hp = if (!isDead) clamped else hp.coerceIn(0, clamped)
    }

    fun resetLevel() {
        val level = currentLevel
        if (level != null) {
            mapManager.loadLevel(level)
        }
        val world3D = level?.createWorld3D()
        activeWorld3D = world3D

        if (world3D != null) {
            world3D.resetDynamicObjects(preserveCheckpointsAndPermanentProgress = false)
            enemy3DController.loadSpawns(world3D.enemySpawns)
            activeSpawnX = world3D.spawnX
            activeSpawnY = world3D.spawnY
            activeSpawnZ = world3D.spawnZ
            activeSpawnYaw = 0f
        } else {
            enemy3DController.loadSpawns(emptyList())
            activeSpawnX = 0f
            activeSpawnY = 0f
            activeSpawnZ = 0f
            activeSpawnYaw = 0f
        }

        enemies.clear()
        eliteEnemies.clear()
        if (world3D == null && level != null) {
            enemies.addAll(mapManager.enemyController.enemies)
            eliteEnemies.addAll(mapManager.eliteEnemyController.enemies)
        }
        vorakBoss = null
        mapManager.combatManager.resetStats()
        sessionManager.beginSession(level?.config?.id ?: "sandbox-3d")
        for (p in particles) p.active = false

        playerController.reset(activeSpawnX, activeSpawnY, activeSpawnZ, activeSpawnYaw)
        camera3D.snapTo(dragonX, dragonY, dragonZ, activeWorld3D, resetAngles = true)
        debrisPool.clear()
        groundCrackPool.clear()
        atmospherePool.reset()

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
        activeCheckpointId = null
        hasActiveCheckpoint = false
        checkpointsActivated = 0
        checkpointBannerTimer = 0f
        gemsCollected = 0
        xpEarned = 0
        cratesBurned = 0
        braziersLit = 0
        slimesDefeated = 0
        recentSecretTitle = ""
        secretBannerTimer = 0f
        screenShakeTimer = 0f
        accumulator = 0.0
        pendingJumpPress = false
        pendingJumpRelease = false
        pendingFirePress = false
        prevFireHeldInStep = false
        pendingAbilityPressMask = 0
        prevAbilityHeldMaskInStep = 0
        pendingCamDeltaYaw = 0f
        pendingCamDeltaPitch = 0f
        lastHudSnapshot = null
        dragonModel.reset()
    }

    fun respawnAtCheckpoint() {
        if (levelCleared) return
        isDead = false
        hp = maxHp
        playerController.respawnAt(activeSpawnX, activeSpawnY, activeSpawnZ, activeSpawnYaw)
        activeWorld3D?.resetDynamicObjects(preserveCheckpointsAndPermanentProgress = true)
        enemy3DController.relocateAliveOnRespawn()
        camera3D.snapTo(dragonX, dragonY, dragonZ, activeWorld3D, resetAngles = false)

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
        pendingCamDeltaYaw = 0f
        pendingCamDeltaPitch = 0f
        for (p in particles) p.active = false
        sessionManager.emit(GameplayEvent.PlayerRespawned(activeSpawnX, activeSpawnY))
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
        virtualWidth: Int = 340,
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

        pendingCamDeltaYaw += input.cameraDeltaYawRad
        pendingCamDeltaPitch += input.cameraDeltaPitchRad

        var firstSubStep = true
        while (accumulator + FIXED_DT_EPSILON >= FIXED_DT_D) {
            val stepInput = InputState(
                moveLeft = input.moveLeft,
                moveRight = input.moveRight,
                moveX = input.moveX,
                moveY = input.moveY,
                runHeld = input.runHeld,
                jumpHeld = input.jumpHeld,
                jumpJustPressed = pendingJumpPress,
                jumpJustReleased = pendingJumpRelease,
                fireHeld = input.fireHeld,
                fireJustPressed = pendingFirePress,
                abilityHeldMask = heldAbilityMask,
                abilityJustPressedMask = pendingAbilityPressMask,
                cameraDeltaYawRad = if (firstSubStep) pendingCamDeltaYaw else 0f,
                cameraDeltaPitchRad = if (firstSubStep) pendingCamDeltaPitch else 0f
            )
            pendingJumpPress = false
            pendingJumpRelease = false
            pendingFirePress = false
            pendingAbilityPressMask = 0
            if (firstSubStep) {
                pendingCamDeltaYaw = 0f
                pendingCamDeltaPitch = 0f
                firstSubStep = false
            }
            fixedUpdate(GameConstants.FIXED_DT, stepInput, holdToJump)
            accumulator = max(0.0, accumulator - FIXED_DT_D)
        }
    }

    private fun fixedUpdate(dt: Float, input: InputState, holdToJump: Boolean) {
        animTime += dt
        if (screenShakeTimer > 0f) screenShakeTimer = max(0f, screenShakeTimer - dt)
        if (checkpointBannerTimer > 0f) checkpointBannerTimer = max(0f, checkpointBannerTimer - dt)
        if (secretBannerTimer > 0f) {
            secretBannerTimer = max(0f, secretBannerTimer - dt)
            if (secretBannerTimer <= 0f) recentSecretTitle = ""
        }

        updateParticles(dt)
        debrisPool.step(
            dt = dt,
            animTime = animTime,
            grid = grid,
            levelRows = levelRows,
            levelCols = levelCols,
            windForceX = 0f,
            windForceY = 0f,
            dragonX = dragonX,
            dragonY = dragonY,
            onFallingFragmentHitPlayer = {}
        )

        if (isDead || levelCleared) {
            camera3D.step(dt, dragonX, dragonY, dragonZ, input.cameraDeltaYawRad, input.cameraDeltaPitchRad, activeWorld3D)
            return
        }

        runTimeSeconds += dt
        if (invulnTimer > 0f) invulnTimer = max(0f, invulnTimer - dt)

        val world = activeWorld3D
        if (world != null) {
            stepWorldDynamics(world, dt)
        }

        // 1. 3D Dragon Movement & Collisions
        playerController.step(
            dt = dt,
            input = input,
            cameraYawRad = camera3D.yawRad,
            holdToJump = holdToJump,
            world = world,
            session = sessionManager,
            onDoubleJumpBurst = { bx, by, bz -> spawnBurst3D(bx, by, bz, ParticleKind.SPARK, 7) }
        )

        // 2. Pitfall check
        if (world != null && dragonY < world.pitY) {
            damageOrRespawn(fellInPit = true)
            return
        }

        // 3. World triggers (Checkpoints, Coins, Secrets, Hazards, Pressure Plates, Goal Portal)
        if (world != null) {
            evaluateWorldTriggers(world)
            if (isDead || levelCleared) return
        }

        // 4. Abilities (Normal Fire Breath, 360 Tail Swipe, Dragon Fire Blast)
        stepAbilities(dt, input)

        // 5. Dragon Model animation rig
        val horizSpeed = hypot(dragonVx, dragonVz)
        val isWalking = horizSpeed > 1.5f && onGround
        val walkSpeed = (horizSpeed / GameConstants.WALK_SPEED_3D).coerceIn(0.45f, 1.85f)
        val doubleJumpBoost = (doubleJumpWingBoostTimer / GameConstants.DOUBLE_JUMP_WING_BOOST_TIME).coerceIn(0f, 1f)
        dragonModel.step(
            dt = dt,
            walking = isWalking,
            mouthOpen = ambientMouthOpen,
            attacking = fireTimer > 0f || fireBlastTimer > 0f,
            walkSpeed = walkSpeed,
            airborne = !onGround,
            doubleJumpBoost = doubleJumpBoost
        )

        // 6. Third-person Camera Follow & Occlusion Pull-in
        camera3D.step(
            dt = dt,
            dragonX = dragonX,
            dragonY = dragonY,
            dragonZ = dragonZ,
            deltaYawRad = input.cameraDeltaYawRad,
            deltaPitchRad = input.cameraDeltaPitchRad,
            world = world
        )

        // 7. 3D Enemies & Sandbox Legacy Enemies
        if (world != null) {
            resolveFlameHitsOnWorldEnemies()
            enemy3DController.stepAll(
                dt = dt,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonZ = dragonZ,
                dragonDead = isDead,
                world = world,
                onHitPlayer = { fromX, fromZ, dmg ->
                    damageOrRespawn(fellInPit = false, damageAmount = dmg, hitFromX = fromX, hitFromZ = fromZ)
                }
            )
        }
        updateSandboxLegacyEnemies(dt)
    }

    private fun stepWorldDynamics(world: World3DLevel, dt: Float) {
        for (i in world.movingPlatforms.indices) {
            world.movingPlatforms[i].step(dt)
        }
        for (i in world.timedDoors.indices) {
            val d = world.timedDoors[i]
            if (d.timer > 0f) d.timer = max(0f, d.timer - dt)
            val targetOpen = if (d.isOpen) 1f else 0f
            d.openProgress += (targetOpen - d.openProgress) * min(1f, dt * 6f)
        }
        for (i in world.pressurePlates.indices) {
            val p = world.pressurePlates[i]
            if (p.activeTimer > 0f) p.activeTimer = max(0f, p.activeTimer - dt)
            if (hypot(dragonX - p.x, dragonZ - p.z) <= p.radius && abs(dragonY - p.y) <= 2.4f) {
                p.activeTimer = 0.25f
                for (doorId in p.targetDoorIds) {
                    world.timedDoors.firstOrNull { it.id == doorId }?.trigger()
                }
            }
        }
        for (i in world.hazards.indices) {
            val h = world.hazards[i]
            val t = (animTime + h.phaseOffsetSec) % h.cycleSec
            val frac = t / h.cycleSec
            when (h.kind) {
                HazardKind3D.FLOOR_SPIKE -> {
                    h.lethal = true
                    h.warning = false
                }
                HazardKind3D.TIMED_SPIKE -> {
                    h.warning = frac in (h.activeStartFraction - 0.14f)..h.activeStartFraction
                    h.lethal = frac in h.activeStartFraction..h.activeEndFraction
                }
                HazardKind3D.MOVING_BLADE -> {
                    h.x = h.baseX + sin(frac * 2f * PI.toFloat()) * h.moveSpanX
                    h.lethal = true
                    h.warning = false
                }
                HazardKind3D.CRUSHER -> {
                    h.warning = frac in (h.activeStartFraction - 0.14f)..h.activeStartFraction
                    val dropAlpha = when {
                        frac < h.activeStartFraction -> 0f
                        frac < (h.activeStartFraction + 0.08f) -> ((frac - h.activeStartFraction) / 0.08f).coerceIn(0f, 1f)
                        frac < h.activeEndFraction -> 1f
                        else -> (1f - (frac - h.activeEndFraction) / (1f - h.activeEndFraction)).coerceIn(0f, 1f)
                    }
                    h.y = h.baseY - h.dropHeightY * dropAlpha
                    h.lethal = dropAlpha > 0.35f
                }
            }
        }
        for (i in world.gates.indices) {
            val g = world.gates[i]
            if (!g.isOpen) {
                val braziersOk = g.requiredBrazierIds.all { reqId -> world.braziers.firstOrNull { it.id == reqId }?.lit == true }
                val switchesOk = g.requiredSwitchIds.all { reqId -> world.switches.firstOrNull { it.id == reqId }?.activated == true }
                if (braziersOk && switchesOk) {
                    g.isOpen = true
                    screenShakeTimer = max(screenShakeTimer, 0.2f)
                    if (g.kind == GateKind3D.SILVER) {
                        sessionManager.emit(GameplayEvent.SilverGateOpened(g.id, g.title))
                    } else {
                        sessionManager.emit(GameplayEvent.GoldenGateOpened(g.id, g.title))
                    }
                }
            }
            val target = if (g.isOpen) 1f else 0f
            g.openProgress += (target - g.openProgress) * min(1f, dt * 3.8f)
        }
    }

    private fun evaluateWorldTriggers(world: World3DLevel) {
        val dr = GameConstants.DRAGON_3D_RADIUS
        val dragonTop = dragonY + GameConstants.DRAGON_3D_HEIGHT

        // Checkpoints
        for (i in world.checkpoints.indices) {
            val cp = world.checkpoints[i]
            if (!cp.activated && hypot(dragonX - cp.x, dragonZ - cp.z) <= cp.radius && abs(dragonY - cp.y) <= 4.5f) {
                cp.activated = true
                activeSpawnX = cp.x
                activeSpawnY = cp.y
                activeSpawnZ = cp.z
                activeSpawnYaw = cp.spawnYawRad
                activeCheckpointId = "cp_${cp.number}"
                hasActiveCheckpoint = true
                checkpointsActivated++
                checkpointBannerTimer = 2.6f
                spawnBurst3D(cp.x, cp.y + 2.5f, cp.z, ParticleKind.SPARK, 12)
                sessionManager.emit(GameplayEvent.CheckpointActivated(cp.number, cp.x, cp.y, cp.number))
            }
        }

        // Coins & XP Crystals
        for (i in world.coins.indices) {
            val c = world.coins[i]
            if (c.collected) continue
            if (hypot(dragonX - c.x, dragonZ - c.z) <= dr + 1.8f && abs(dragonY + 1.5f - c.y) <= 3.6f) {
                c.collected = true
                gemsCollected += c.coinValue
                xpEarned += c.xpValue
                spawnBurst3D(c.x, c.y, c.z, ParticleKind.SPARK, 6)
                sessionManager.emit(GameplayEvent.CoinCollected(c.id, c.coinValue))
            }
        }

        // Secret Exploration Areas
        for (i in world.secrets.indices) {
            val s = world.secrets[i]
            if (s.discovered) continue
            if (hypot(dragonX - s.x, dragonZ - s.z) <= s.radius && abs(dragonY - s.y) <= 6.5f) {
                s.discovered = true
                gemsCollected += s.bonusCoins
                xpEarned += s.bonusXp
                recentSecretTitle = s.title
                secretBannerTimer = 3.2f
                spawnBurst3D(s.x, s.y + 2.5f, s.z, ParticleKind.SPARK, 16)
                sessionManager.emit(GameplayEvent.SecretFound(s.id, s.title, s.bonusCoins, s.bonusXp))
            }
        }

        // Direct proximity switch activation
        for (i in world.switches.indices) {
            val sw = world.switches[i]
            if (!sw.activated && hypot(dragonX - sw.x, dragonZ - sw.z) <= sw.radius + dr && abs(dragonY - sw.y) <= 4.0f) {
                sw.activated = true
                spawnBurst3D(sw.x, sw.y + 1.5f, sw.z, ParticleKind.SPARK, 10)
                sessionManager.emit(GameplayEvent.SwitchActivated(sw.id, sw.targetGateId))
            }
        }

        // Hazards
        for (i in world.hazards.indices) {
            val h = world.hazards[i]
            if (!h.lethal) continue
            if (abs(dragonX - h.x) <= h.halfW + dr * 0.7f &&
                abs(dragonZ - h.z) <= h.halfD + dr * 0.7f &&
                dragonTop > h.y && dragonY < h.y + h.height
            ) {
                damageOrRespawn(fellInPit = false, hitFromX = h.x, hitFromZ = h.z)
                if (isDead) return
            }
        }

        // Victory Portal
        if (!isGoalLocked &&
            hypot(dragonX - world.goalX, dragonZ - world.goalZ) <= world.goalRadius &&
            abs(dragonY - world.goalY) <= 5.5f
        ) {
            triggerVictory(world.goalX, world.goalY + 2f, world.goalZ)
        }
    }

    private fun stepAbilities(dt: Float, input: InputState) {
        for (i in abilityCooldowns.indices) {
            if (abilityCooldowns[i] > 0f) abilityCooldowns[i] = max(0f, abilityCooldowns[i] - dt)
        }
        if (tailSwipeTimer > 0f) tailSwipeTimer = max(0f, tailSwipeTimer - dt)
        if (fireBlastTimer > 0f) fireBlastTimer = max(0f, fireBlastTimer - dt)

        val unlocked = abilityProfile.unlockedAbilities
        var normalFireUnlocked = false
        var tailSwipeUnlocked = false
        var tailSwipeCd = GameConstants.TAIL_SWIPE_COOLDOWN
        var fireBlastUnlocked = false
        var fireBlastCd = GameConstants.FIRE_BLAST_COOLDOWN

        for (i in unlocked.indices) {
            val ab = unlocked[i]
            when (ab.id) {
                DragonAbilityRegistry.NORMAL_FIRE_BREATH.id -> normalFireUnlocked = true
                DragonAbilityRegistry.TAIL_SWIPE.id -> {
                    tailSwipeUnlocked = true
                    tailSwipeCd = ab.cooldownSeconds
                }
                DragonAbilityRegistry.DRAGON_FIRE_BLAST.id -> {
                    fireBlastUnlocked = true
                    fireBlastCd = ab.cooldownSeconds
                }
            }
        }

        if (tailSwipeUnlocked && input.isAbilityJustPressed(DragonAbilityRegistry.TAIL_SWIPE.slotIndex) &&
            abilityCooldowns[DragonAbilityRegistry.TAIL_SWIPE.slotIndex] <= 0f
        ) {
            executeTailSwipe(tailSwipeCd)
        }

        if (fireBlastUnlocked && input.isAbilityJustPressed(DragonAbilityRegistry.DRAGON_FIRE_BLAST.slotIndex) &&
            abilityCooldowns[DragonAbilityRegistry.DRAGON_FIRE_BLAST.slotIndex] <= 0f
        ) {
            executeFireBlast(fireBlastCd)
        }

        if (fireBlastStreamTimer > 0f) {
            fireBlastStreamTimer = max(0f, fireBlastStreamTimer - dt)
            fireBlastStreamAccum += dt
            while (fireBlastStreamAccum >= 0.02f) {
                fireBlastStreamAccum -= 0.02f
                spawnFireBlastParticle(activeFireBlastId)
            }
        }

        val firingNormal = normalFireUnlocked && input.isAbilityHeld(0)
        if (normalFireUnlocked && input.isAbilityJustPressed(0)) {
            sessionManager.emit(GameplayEvent.PlayerFired)
        }
        if (firingNormal) {
            if (fireTimer <= 0f) dragonModel.fire(GameConstants.FIRE_DURATION)
            fireTimer = GameConstants.FIRE_DURATION
            ambientMouthOpen = true
            fireSpawnAccum += dt
            while (fireSpawnAccum >= GameConstants.FIRE_SPAWN_INTERVAL) {
                fireSpawnAccum -= GameConstants.FIRE_SPAWN_INTERVAL
                spawnFireBreathParticle()
            }
        } else {
            fireSpawnAccum = GameConstants.FIRE_SPAWN_INTERVAL
            if (fireTimer > 0f) fireTimer = max(0f, fireTimer - dt)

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
    }

    private fun executeTailSwipe(cooldownSeconds: Float) {
        abilityCooldowns[DragonAbilityRegistry.TAIL_SWIPE.slotIndex] = cooldownSeconds
        tailSwipeTimer = GameConstants.TAIL_SWIPE_DURATION
        dragonModel.tailSwipe(GameConstants.TAIL_SWIPE_DURATION)
        screenShakeTimer = max(screenShakeTimer, 0.11f)
        sessionManager.emit(GameplayEvent.PlayerTailSwiped)

        val cx = dragonX
        val cy = dragonY + 2.0f
        val cz = dragonZ
        spawnTailShockRing(cx, cy, cz)

        val radius = GameConstants.TAIL_SWIPE_RADIUS
        val radiusSq = radius * radius

        // 1. Hit 3D Level Enemies
        for (i in enemy3DController.instances.indices) {
            val e = enemy3DController.instances[i]
            if (!e.isAlive) continue
            val dx = e.x - cx
            val dz = e.z - cz
            if (dx * dx + dz * dz <= radiusSq && abs(e.y - dragonY) <= 6.5f) {
                val killed = enemy3DController.applyDamage(
                    enemy = e,
                    damage = GameConstants.TAIL_SWIPE_DAMAGE,
                    knockFromX = cx,
                    knockFromZ = cz,
                    knockMult = GameConstants.TAIL_SWIPE_KNOCKBACK_MULT,
                    bypassInvuln = true,
                    session = sessionManager,
                    onDefeatedBurst = { bx, by, bz ->
                        spawnBurst3D(bx, by, bz, ParticleKind.SPARK, 14)
                        slimesDefeated++
                        xpEarned += if (e.isElite) 150 else 25
                    }
                )
                if (killed) {
                    spawnBurst3D(e.x, e.y + 2f, e.z, ParticleKind.SPARK, 8)
                }
            }
        }

        // 2. Hit Sandbox Legacy BasicEnemy / EliteEnemy
        for (i in enemies.indices) {
            val enemy = enemies[i]
            if (enemy.isPermanentlyDead) continue
            val dx = enemy.x - cx
            val dz = 0f - cz
            if (dx * dx + dz * dz <= radiusSq && abs(enemy.y - dragonY) <= 8f) {
                val knockDir = if (enemy.x >= cx) 1f else -1f
                mapManager.combatManager.applyDirectAbilityHitOnEnemy(
                    enemy = enemy,
                    damage = GameConstants.TAIL_SWIPE_DAMAGE,
                    knockbackDir = knockDir,
                    knockbackMultiplier = GameConstants.TAIL_SWIPE_KNOCKBACK_MULT,
                    session = sessionManager,
                    onShake = { s -> screenShakeTimer = max(screenShakeTimer, s) },
                    onSpawnBurst = { bx, by, kind, count -> spawnBurst3D(bx, by, 0f, kind, count) }
                )
            }
        }
        for (i in eliteEnemies.indices) {
            val elite = eliteEnemies[i]
            if (elite.isPermanentlyDead) continue
            val dx = elite.x - cx
            val dz = 0f - cz
            if (dx * dx + dz * dz <= radiusSq && abs(elite.y - dragonY) <= 8f) {
                val knockDir = if (elite.x >= cx) 1f else -1f
                mapManager.combatManager.applyDirectAbilityHitOnEliteEnemy(
                    enemy = elite,
                    damage = GameConstants.TAIL_SWIPE_DAMAGE,
                    knockbackDir = knockDir,
                    knockbackMultiplier = GameConstants.TAIL_SWIPE_KNOCKBACK_MULT,
                    session = sessionManager,
                    onShake = { s -> screenShakeTimer = max(screenShakeTimer, s) },
                    onSpawnBurst = { bx, by, kind, count -> spawnBurst3D(bx, by, 0f, kind, count) }
                )
            }
        }

        // 3. Smash Breakables & Activate Switches in 3D World
        activeWorld3D?.let { w ->
            for (i in w.breakables.indices) {
                val prop = w.breakables[i]
                if (prop.broken || prop.fireBlastOnly) continue
                val dx = prop.x - cx
                val dz = prop.z - cz
                if (dx * dx + dz * dz <= (radius + prop.halfW + prop.halfD) * (radius + prop.halfW + prop.halfD)) {
                    prop.hp -= 2.2f
                    spawnBurst3D(prop.x, prop.y + 1.8f, prop.z, ParticleKind.WOOD_ASH, 8)
                    if (prop.broken) cratesBurned++
                }
            }
            for (i in w.switches.indices) {
                val sw = w.switches[i]
                if (!sw.activated && hypot(sw.x - cx, sw.z - cz) <= radius) {
                    sw.activated = true
                    spawnBurst3D(sw.x, sw.y + 1.5f, sw.z, ParticleKind.SPARK, 10)
                    sessionManager.emit(GameplayEvent.SwitchActivated(sw.id, sw.targetGateId))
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

    private fun spawnTailShockRing(cx: Float, cy: Float, cz: Float) {
        var spawned = 0
        val count = 12
        for (p in particles) {
            if (!p.active) {
                val angle = (spawned.toFloat() / count.toFloat()) * (2f * PI.toFloat())
                val ca = cos(angle)
                val sa = sin(angle)
                p.active = true
                p.x = cx + ca * 2.5f
                p.y = cy
                p.z = cz + sa * 2.5f
                p.vx = ca * 65f
                p.vy = 0f
                p.vz = sa * 65f
                p.life = 0f
                p.maxLife = 0.24f
                p.size = 3
                p.kind = ParticleKind.TAIL_SHOCK
                p.deadlyToEnemies = false
                p.damage = 0
                p.isFireBlast = false
                p.blastId = 0
                p.spawnOriginX = cx
                p.spawnOriginZ = cz
                p.maxTravelRange = GameConstants.TAIL_SWIPE_RADIUS
                spawned++
                if (spawned >= count) break
            }
        }
    }

    private fun spawnFireBreathParticle() {
        val slot = particles.firstOrNull { !it.active } ?: return
        val dirX = sin(dragonYawRad)
        val dirZ = cos(dragonYawRad)
        val sideX = cos(dragonYawRad)
        val sideZ = -sin(dragonYawRad)
        val spread = (rng.nextFloat() - 0.5f) * 1.1f

        val mouthX = dragonX + dirX * 2.1f + sideX * spread * 0.35f
        val mouthY = dragonY + 5.35f + (rng.nextFloat() - 0.5f) * 0.45f
        val mouthZ = dragonZ + dirZ * 2.1f + sideZ * spread * 0.35f
        val speed = 105f + rng.nextFloat() * 18f

        slot.active = true
        slot.x = mouthX
        slot.y = mouthY
        slot.z = mouthZ
        slot.vx = dirX * speed + sideX * spread * 14f + dragonVx * 0.15f
        slot.vy = (rng.nextFloat() - 0.52f) * 4.5f
        slot.vz = dirZ * speed + sideZ * spread * 14f + dragonVz * 0.15f
        slot.life = 0f
        slot.maxLife = 0.38f + rng.nextFloat() * 0.08f
        slot.size = if (rng.nextFloat() < 0.5f) 3 else 2
        slot.kind = ParticleKind.FLAME
        slot.deadlyToEnemies = true
        slot.damage = GameConstants.NORMAL_FIRE_DAMAGE
        slot.isFireBlast = false
        slot.blastId = 0
        slot.spawnOriginX = mouthX
        slot.spawnOriginZ = mouthZ
        slot.maxTravelRange = GameConstants.FIRE_RANGE_X
    }

    private fun spawnFireBlastParticle(blastId: Int, laneIdx: Int = 0) {
        val slot = particles.firstOrNull { !it.active } ?: return
        val dirX = sin(dragonYawRad)
        val dirZ = cos(dragonYawRad)
        val sideX = cos(dragonYawRad)
        val sideZ = -sin(dragonYawRad)
        val laneOffset = ((laneIdx % 3) - 1) * 0.7f

        val mouthX = dragonX + dirX * 2.2f + sideX * laneOffset * 0.4f
        val mouthY = dragonY + 5.45f + ((laneIdx % 3) - 1) * 0.35f
        val mouthZ = dragonZ + dirZ * 2.2f + sideZ * laneOffset * 0.4f
        val speed = 175f + rng.nextFloat() * 20f

        slot.active = true
        slot.x = mouthX
        slot.y = mouthY
        slot.z = mouthZ
        slot.vx = dirX * speed
        slot.vy = (rng.nextFloat() - 0.5f) * 3f
        slot.vz = dirZ * speed
        slot.life = 0f
        slot.maxLife = 0.46f
        slot.size = if (rng.nextFloat() < 0.6f) 4 else 3
        slot.kind = ParticleKind.FLAME
        slot.deadlyToEnemies = true
        slot.damage = GameConstants.FIRE_BLAST_DAMAGE
        slot.isFireBlast = true
        slot.blastId = blastId
        slot.spawnOriginX = mouthX
        slot.spawnOriginZ = mouthZ
        slot.maxTravelRange = GameConstants.FIRE_BLAST_RANGE_X
    }

    private fun spawnAmbientMouthSpark() {
        val slot = particles.firstOrNull { !it.active } ?: return
        val dirX = sin(dragonYawRad)
        val dirZ = cos(dragonYawRad)
        val mouthX = dragonX + dirX * 1.9f
        val mouthY = dragonY + 5.3f + (rng.nextFloat() - 0.5f) * 0.3f
        val mouthZ = dragonZ + dirZ * 1.9f

        slot.active = true
        slot.x = mouthX
        slot.y = mouthY
        slot.z = mouthZ
        slot.vx = dirX * (6f + rng.nextFloat() * 6f) + dragonVx * 0.25f
        slot.vy = 2f + rng.nextFloat() * 3f
        slot.vz = dirZ * (6f + rng.nextFloat() * 6f) + dragonVz * 0.25f
        slot.life = 0f
        slot.maxLife = 0.24f + rng.nextFloat() * 0.14f
        slot.size = if (rng.nextFloat() < 0.35f) 2 else 1
        slot.kind = ParticleKind.AMBIENT_SPARK
        slot.deadlyToEnemies = false
        slot.damage = 0
        slot.isFireBlast = false
        slot.blastId = 0
        slot.spawnOriginX = mouthX
        slot.spawnOriginZ = mouthZ
        slot.maxTravelRange = GameConstants.FIRE_RANGE_X
    }

    private fun spawnBurst3D(cx: Float, cy: Float, cz: Float, kind: ParticleKind, count: Int) {
        var spawned = 0
        for (p in particles) {
            if (!p.active) {
                p.active = true
                p.x = cx + (rng.nextFloat() - 0.5f) * 1.6f
                p.y = cy + (rng.nextFloat() - 0.5f) * 1.4f
                p.z = cz + (rng.nextFloat() - 0.5f) * 1.6f
                p.vx = (rng.nextFloat() - 0.5f) * 22f
                p.vy = 4f + rng.nextFloat() * 14f
                p.vz = (rng.nextFloat() - 0.5f) * 22f
                p.life = 0f
                p.maxLife = 0.3f + rng.nextFloat() * 0.22f
                p.size = 2
                p.kind = kind
                p.deadlyToEnemies = false
                p.damage = 0
                p.isFireBlast = false
                p.blastId = 0
                p.spawnOriginX = cx
                p.spawnOriginZ = cz
                p.maxTravelRange = GameConstants.FIRE_RANGE_X
                spawned++
                if (spawned >= count) break
            }
        }
    }

    private fun updateParticles(dt: Float) {
        val world = activeWorld3D
        for (p in particles) {
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
                continue
            }

            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt

            when (p.kind) {
                ParticleKind.FLAME -> {
                    val traveled = hypot(p.x - p.spawnOriginX, p.z - p.spawnOriginZ)
                    if (p.deadlyToEnemies && traveled >= p.maxTravelRange) {
                        p.kind = ParticleKind.SMOKE
                        p.deadlyToEnemies = false
                        p.vx *= 0.18f
                        p.vz *= 0.18f
                        p.vy = 4f
                        p.maxLife = min(p.maxLife, p.life + 0.12f)
                    }
                }
                ParticleKind.AMBIENT_SPARK -> {
                    p.vy += 3f * dt
                    p.vx *= 0.94f
                    p.vz *= 0.94f
                }
                ParticleKind.WOOD_ASH, ParticleKind.SPARK -> {
                    p.vy -= 28f * dt
                }
                ParticleKind.SMOKE -> {
                    p.vy += 7f * dt
                }
                ParticleKind.TAIL_SHOCK -> {
                    p.vx *= 0.90f
                    p.vz *= 0.90f
                }
            }

            if (world != null && p.active && p.kind == ParticleKind.FLAME && p.deadlyToEnemies) {
                resolveWorldFlameInteractions(world, p)
            }
        }
    }

    private fun resolveWorldFlameInteractions(world: World3DLevel, p: FireParticle) {
        // Light Braziers
        for (i in world.braziers.indices) {
            val br = world.braziers[i]
            if (!br.lit && hypot(p.x - br.x, p.z - br.z) <= br.radius + 1.5f && abs(p.y - (br.y + 1.5f)) <= 5.5f) {
                br.lit = true
                braziersLit++
                spawnBurst3D(br.x, br.y + 2f, br.z, ParticleKind.SPARK, 10)
                sessionManager.emit(GameplayEvent.BrazierLit(br.id, br.id))
            }
        }
        // Activate Ancient Switches
        for (i in world.switches.indices) {
            val sw = world.switches[i]
            if (!sw.activated && hypot(p.x - sw.x, p.z - sw.z) <= sw.radius + 1.2f && abs(p.y - sw.y) <= 5.5f) {
                sw.activated = true
                spawnBurst3D(sw.x, sw.y + 1.5f, sw.z, ParticleKind.SPARK, 10)
                sessionManager.emit(GameplayEvent.SwitchActivated(sw.id, sw.targetGateId))
            }
        }
        // Burn Brambles / Crates / Breakable Cracked Walls
        for (i in world.breakables.indices) {
            val prop = world.breakables[i]
            if (prop.broken) continue
            if (prop.fireBlastOnly && !p.isFireBlast) continue
            if (abs(p.x - prop.x) <= prop.halfW + 1.5f &&
                abs(p.z - prop.z) <= prop.halfD + 1.5f &&
                p.y >= prop.y - 1.5f && p.y <= prop.y + prop.height + 2.0f
            ) {
                prop.hp -= if (p.isFireBlast) 2.5f else 1.0f
                if (!p.isFireBlast) p.active = false
                spawnBurst3D(prop.x, prop.y + 2f, prop.z, ParticleKind.WOOD_ASH, 6)
                if (prop.broken) {
                    cratesBurned++
                    screenShakeTimer = max(screenShakeTimer, 0.1f)
                }
                break
            }
        }
    }

    private fun resolveFlameHitsOnWorldEnemies() {
        val combat = mapManager.combatManager
        for (i in enemy3DController.instances.indices) {
            val e = enemy3DController.instances[i]
            if (!e.isAlive) continue
            for (p in particles) {
                if (!p.active || !p.deadlyToEnemies || p.kind != ParticleKind.FLAME) continue
                val dx = p.x - e.x
                val dz = p.z - e.z
                if (dx * dx + dz * dz <= (e.hitRadius + 1.6f) * (e.hitRadius + 1.6f) &&
                    p.y >= e.y - 2.5f && p.y <= e.y + e.height + 3.0f
                ) {
                    val blastKey = 500_000 + e.id
                    if (p.isFireBlast && combat.hasVorakBeenHitByBlast(p.blastId * 100 + e.id % 100)) {
                        continue
                    }
                    val took = enemy3DController.applyDamage(
                        enemy = e,
                        damage = p.damage,
                        knockFromX = p.x - p.vx * 0.05f,
                        knockFromZ = p.z - p.vz * 0.05f,
                        knockMult = if (p.isFireBlast) GameConstants.FIRE_BLAST_KNOCKBACK_MULT else 1f,
                        bypassInvuln = p.isFireBlast,
                        session = sessionManager,
                        onDefeatedBurst = { bx, by, bz ->
                            spawnBurst3D(bx, by, bz, ParticleKind.SPARK, 14)
                            slimesDefeated++
                            xpEarned += if (e.isElite) 150 else 25
                        }
                    )
                    if (p.isFireBlast) {
                        combat.markVorakHitByBlast(p.blastId * 100 + e.id % 100)
                    } else {
                        p.kind = ParticleKind.SMOKE
                        p.deadlyToEnemies = false
                        p.vx *= 0.15f
                        p.vz *= 0.15f
                        p.vy = 4f
                        p.maxLife = min(p.maxLife, p.life + 0.14f)
                    }
                    if (took) {
                        screenShakeTimer = max(screenShakeTimer, if (p.isFireBlast) 0.12f else 0.06f)
                        spawnBurst3D(e.x, e.y + 2f, e.z, ParticleKind.SPARK, if (p.isFireBlast) 9 else 5)
                        break
                    }
                }
            }
        }
    }

    private fun updateSandboxLegacyEnemies(dt: Float) {
        if (enemies.isEmpty() && eliteEnemies.isEmpty()) return
        val combat = mapManager.combatManager

        for (i in enemies.indices) {
            val e = enemies[i]
            if (e.isPermanentlyDead) continue
            if (e.hitInvulnTimer > 0f) e.hitInvulnTimer = max(0f, e.hitInvulnTimer - dt)
            if (e.hitFlashTimer > 0f) e.hitFlashTimer = max(0f, e.hitFlashTimer - dt)
            e.x += e.vx * dt
            e.vx *= 0.90f

            for (p in particles) {
                if (!p.active || !p.deadlyToEnemies || p.kind != ParticleKind.FLAME) continue
                val distXZ = hypot(p.x - e.x, p.z)
                if (distXZ <= 4.2f && p.y in (e.y - 2.5f)..(e.y + 7.5f)) {
                    val blastKey = 700_000 + p.blastId * 100 + (e.id % 100)
                    if (p.isFireBlast && (e.hitInvulnTimer > 0f || combat.hasVorakBeenHitByBlast(blastKey))) continue
                    val wasInvuln = !p.isFireBlast && e.hitInvulnTimer > 0f
                    val knockDir = if (p.vx >= 0f) 1f else -1f
                    val killed = BasicEnemyAi.applyDamage(
                        enemy = e,
                        amount = p.damage,
                        knockbackDir = knockDir,
                        knockbackMultiplier = if (p.isFireBlast) GameConstants.FIRE_BLAST_KNOCKBACK_MULT else 1f,
                        bypassInvuln = p.isFireBlast,
                        breakGuard = p.isFireBlast
                    )
                    if (!p.isFireBlast) {
                        p.kind = ParticleKind.SMOKE
                        p.deadlyToEnemies = false
                        p.vx *= 0.15f
                        p.vz *= 0.15f
                        p.maxLife = min(p.maxLife, p.life + 0.14f)
                    } else {
                        combat.markVorakHitByBlast(blastKey)
                        e.hitInvulnTimer = GameConstants.NORMAL_FIRE_HIT_INTERVAL
                    }
                    if (!wasInvuln && killed) {
                        slimesDefeated++
                        sessionManager.emit(GameplayEvent.EnemyDefeated(e.id))
                    }
                    if (!wasInvuln) break
                }
            }
        }
    }

    private fun damageOrRespawn(
        fellInPit: Boolean,
        damageAmount: Int = 1,
        hitFromX: Float = dragonX,
        hitFromZ: Float = dragonZ - 1f
    ) {
        if (!fellInPit && invulnTimer > 0f) return
        hp = max(0, hp - max(1, damageAmount))
        screenShakeTimer = 0.16f

        if (hp <= 0) {
            isDead = true
            playerController.markDead()
            spawnBurst3D(dragonX, dragonY + 2f, dragonZ, ParticleKind.FLAME, 18)
            sessionManager.emit(GameplayEvent.PlayerDefeated)
            return
        }

        sessionManager.emit(GameplayEvent.PlayerDamaged(remainingHp = hp, fellInPit = fellInPit))
        if (fellInPit) {
            playerController.respawnAt(activeSpawnX, activeSpawnY, activeSpawnZ, activeSpawnYaw)
            activeWorld3D?.resetDynamicObjects(preserveCheckpointsAndPermanentProgress = true)
            enemy3DController.relocateAliveOnRespawn()
            camera3D.snapTo(dragonX, dragonY, dragonZ, activeWorld3D, resetAngles = false)
            invulnTimer = GameConstants.INVULN_TIME
        } else {
            invulnTimer = GameConstants.INVULN_TIME
            playerController.applyHitKnockback(hitFromX, hitFromZ)
        }
    }

    private fun triggerVictory(bx: Float, by: Float, bz: Float) {
        if (levelCleared || isDead || isGoalLocked) return
        levelCleared = true
        playerController.freezeOnVictory()
        fireTimer = 0f
        ambientMouthOpen = false
        spawnBurst3D(bx, by, bz, ParticleKind.SPARK, 24)

        val elapsed = runTimeSeconds.toInt()
        val parSec = currentLevel?.config?.parTimeSeconds ?: 420
        val stars = calculateVictoryStars(
            gems = gemsCollected,
            totalGems = max(1, totalGems),
            hp = hp,
            maxHp = maxHp,
            elapsedSeconds = elapsed,
            parTimeSeconds = parSec
        )
        sessionManager.emit(
            GameplayEvent.LevelCleared(
                levelId = currentLevel?.config?.id ?: "level-1",
                stars = stars,
                coins = gemsCollected,
                totalCoins = totalGems,
                elapsedSeconds = elapsed
            )
        )
    }

    fun getHudSnapshot(): HudSnapshot {
        val world = activeWorld3D
        val progress = if (world != null) {
            ((dragonZ / world.mainRouteLengthMeters.coerceAtLeast(1f)) * 100f).toInt().coerceIn(0, 100)
        } else 0
        val elapsed = runTimeSeconds.toInt()
        val parSec = currentLevel?.config?.parTimeSeconds ?: 420
        val stars = if (levelCleared) {
            calculateVictoryStars(gemsCollected, max(1, totalGems), hp, maxHp, elapsed, parSec)
        } else 0

        val elite = enemy3DController.aliveElite()
        val eliteActive = elite != null && hypot(dragonX - elite.x, dragonZ - elite.z) <= 85f
        val eliteHp = elite?.hp ?: 0
        val eliteMaxHp = elite?.maxHp ?: 0

        val section = currentSection
        val secIdx = section?.index ?: 1
        val secTitle = section?.title ?: "Emerald Foothills"
        val silverOpen = world?.gates?.firstOrNull { it.kind == GateKind3D.SILVER }?.isOpen ?: false
        val goldenOpen = world?.gates?.firstOrNull { it.kind == GateKind3D.GOLDEN }?.isOpen ?: false
        val secretsFound = world?.secrets?.count { it.discovered } ?: 0
        val totalSecrets = world?.secrets?.size ?: 0
        val objectiveHint = buildObjectiveHint(world, secIdx, silverOpen, eliteActive)

        val levelId = currentLevel?.config?.id ?: "sandbox-3d"
        val profile = abilityProfile
        val unlocked = profile.unlockedAbilities
        val prev = lastHudSnapshot
        var slotsChanged = prev == null || lastHudAbilityProfile !== profile || prev.abilitySlots.size != unlocked.size
        if (!slotsChanged && prev != null) {
            for (i in unlocked.indices) {
                val def = unlocked[i]
                val rem = abilityCooldowns[def.slotIndex]
                val active = when (def.id) {
                    DragonAbilityRegistry.NORMAL_FIRE_BREATH.id -> fireTimer > 0f
                    DragonAbilityRegistry.TAIL_SWIPE.id -> tailSwipeTimer > 0f
                    DragonAbilityRegistry.DRAGON_FIRE_BLAST.id -> fireBlastTimer > 0f
                    else -> false
                }
                val pSlot = prev.abilitySlots[i]
                if (pSlot.abilityId != def.id || pSlot.cooldownRemaining.toRawBits() != rem.toRawBits() || pSlot.isActive != active) {
                    slotsChanged = true
                    break
                }
            }
        }

        val checkpointRecent = checkpointBannerTimer > 0f
        val goalLocked = isGoalLocked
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
            prev.eliteHp == eliteHp &&
            prev.eliteMaxHp == eliteMaxHp &&
            prev.sectionIndex == secIdx &&
            prev.sectionTitle == secTitle &&
            prev.silverGateOpen == silverOpen &&
            prev.goldenGateOpen == goldenOpen &&
            prev.secretsFound == secretsFound &&
            prev.recentSecretTitle == recentSecretTitle &&
            prev.xpEarned == xpEarned &&
            prev.objectiveHint == objectiveHint &&
            prev.dragonZ.toRawBits() == dragonZ.toRawBits() &&
            prev.cameraYawRad.toRawBits() == cameraYawRad.toRawBits()
        ) {
            return prev
        }

        val slotSnapshots = if (!slotsChanged && prev != null) prev.abilitySlots else List(unlocked.size) { i ->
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
            eliteTitle = if (eliteActive) "EMERALD SUMMIT GUARDIAN" else "",
            eliteRemainingCount = if (eliteActive) 1 else 0,
            eliteTotalCount = if (world?.requireFinalEliteDefeat == true) 1 else 0,
            eliteHp = eliteHp,
            eliteMaxHp = eliteMaxHp,
            tailSwipeTimer = tailSwipeTimer,
            tailSwipeDuration = GameConstants.TAIL_SWIPE_DURATION,
            abilitySlots = slotSnapshots,
            dragonZ = dragonZ,
            cameraYawRad = cameraYawRad,
            sectionIndex = secIdx,
            sectionTitle = secTitle,
            objectiveHint = objectiveHint,
            silverGateOpen = silverOpen,
            goldenGateOpen = goldenOpen,
            secretsFound = secretsFound,
            totalSecrets = totalSecrets,
            recentSecretTitle = recentSecretTitle,
            xpEarned = xpEarned
        )
        lastHudLevelId = levelId
        lastHudAbilityProfile = profile
        lastHudSnapshot = snapshot
        return snapshot
    }

    private fun buildObjectiveHint(
        world: World3DLevel?,
        sectionIdx: Int,
        silverOpen: Boolean,
        eliteActive: Boolean
    ): String {
        if (world == null) return ""
        return when (sectionIdx) {
            1 -> "Explore Starting Camp & head North"
            2 -> "Cross Deep Forest • Burn brambles for secrets"
            3 -> "Leap across Broken Mountain Bridge"
            4 -> if (!silverOpen) "Light 2 Braziers & trigger Rune Switch for Silver Gate" else "Enter the Underground Temple"
            5 -> "Survive traps • Optional Golden Gate hidden East"
            6 -> if (eliteActive || isGoalLocked) "Defeat the Elite Summit Guardian!" else "Enter the Victory Portal"
            else -> ""
        }
    }

    private companion object {
        const val FIXED_DT_D = 1.0 / 60.0
        const val FIXED_DT_EPSILON = 1e-6
    }
}
