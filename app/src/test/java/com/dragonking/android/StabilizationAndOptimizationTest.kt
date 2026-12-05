package com.dragonking.android

import android.content.ComponentCallbacks2
import com.dragonking.android.core.CombatDamageManager
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputController
import com.dragonking.android.core.InputState
import com.dragonking.android.core.LevelSessionManager
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.VoxelBasicEnemyRasterizer
import com.dragonking.android.graphics.FramePerformanceMonitor
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.graphics.RenderResolutionPlanner
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.toUiVisualQualityProfile
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class StabilizationAndOptimizationTest {

    @Test
    fun `phase 2 - immediate multi-touch handling, simultaneous buttons, and reset across pause and arena reset`() {
        val ic = InputController()
        // Multi-touch simultaneous press: diagonal joystick + run + jump + fire
        ic.setTouchMoveVector(-0.7f, 0.7f)
        ic.setTouchRunHeld(true)
        ic.setTouchJump(true)
        ic.setTouchFire(true)
        val firstTick = ic.consumeFrameInput()
        assertTrue(firstTick.moveLeft)
        assertTrue(firstTick.runHeld)
        assertTrue(firstTick.jumpHeld)
        assertTrue(firstTick.jumpJustPressed)
        assertTrue(firstTick.fireHeld)
        assertTrue(firstTick.fireJustPressed)

        // Simultaneous press & release inside single frame (90 FPS quick tap) still latches justPressed without dropping
        val quickIc = InputController()
        quickIc.setTouchRight(true)
        quickIc.setTouchJump(true)
        quickIc.setTouchJump(false)
        val latchedTick = quickIc.consumeFrameInput()
        assertTrue(latchedTick.moveRight)
        assertTrue("Sub-frame quick tap must still fire jumpJustPressed", latchedTick.jumpJustPressed)
        val afterTick = quickIc.consumeFrameInput()
        assertFalse(afterTick.jumpHeld)
        assertFalse(afterTick.jumpJustPressed)

        // Transitions clear held state across pause, resume, and resetLevel
        val vm = GameViewModel()
        vm.startGame()
        vm.setTouchMoveVector(0.8f, 0.2f)
        vm.onTouchRunHeldChanged(true)
        vm.inputController.setTouchFire(true)
        vm.togglePause()
        assertFalse(vm.inputController.touchRight)
        assertFalse(vm.inputController.touchFire)
        assertFalse(vm.runInputActive.value)

        vm.resumeGame()
        vm.setTouchMoveVector(-0.9f, 0f)
        vm.onToggleTouchRun()
        assertTrue(vm.runInputActive.value)
        vm.resetLevel()
        assertFalse("Arena reset must clear stuck directional input", vm.inputController.touchLeft)
        assertFalse("Arena reset must clear run toggle", vm.runInputActive.value)
        assertEquals(LevelRegistry.DEFAULT_SANDBOX_LEVEL_ID, vm.selectedLevelId.value)
    }

    @Test
    fun `phase 3 - calibrated 3D single jump and double jump heights match cleanly across 30 60 90 FPS`() {
        fun measureHeights(fps: Int): Pair<Float, Float> {
            val dt = 1f / fps.toFloat()
            val singleEng = GameEngine()
            repeat((fps / 3).coerceAtLeast(5)) { singleEng.stepFrame(dt, InputState()) }
            val groundY = singleEng.dragonY
            singleEng.stepFrame(dt, InputState(jumpHeld = true, jumpJustPressed = true))
            var maxSingleY = singleEng.dragonY
            repeat((0.8f * fps).toInt()) {
                singleEng.stepFrame(dt, InputState(jumpHeld = true))
                maxSingleY = maxOf(maxSingleY, singleEng.dragonY)
            }

            val dblEng = GameEngine()
            repeat((fps / 3).coerceAtLeast(5)) { dblEng.stepFrame(dt, InputState()) }
            dblEng.stepFrame(dt, InputState(jumpHeld = true, jumpJustPressed = true))
            var maxDblY = dblEng.dragonY
            val apexSteps = (0.40f * fps).toInt()
            repeat(apexSteps) {
                dblEng.stepFrame(dt, InputState(jumpHeld = true))
                maxDblY = maxOf(maxDblY, dblEng.dragonY)
            }
            dblEng.stepFrame(dt, InputState(jumpHeld = true, jumpJustPressed = true))
            repeat((0.8f * fps).toInt()) {
                dblEng.stepFrame(dt, InputState(jumpHeld = true))
                maxDblY = maxOf(maxDblY, dblEng.dragonY)
            }
            return (maxSingleY - groundY) to (maxDblY - groundY)
        }

        val (s30, d30) = measureHeights(30)
        val (s60, d60) = measureHeights(60)
        val (s90, d90) = measureHeights(90)

        assertTrue("60 FPS single jump should be ~8.4u (was $s60)", s60 in 7.8f..9.2f)
        assertTrue("60 FPS double jump should be ~15.0u (was $d60)", d60 in 13.5f..17.5f)
        assertEquals("30 FPS single jump matches 60 FPS", s60, s30, 0.6f)
        assertEquals("90 FPS single jump matches 60 FPS", s60, s90, 0.6f)
        assertEquals("30 FPS double jump matches 60 FPS", d60, d30, 0.9f)
        assertEquals("90 FPS double jump matches 60 FPS", d60, d90, 0.9f)
        assertEquals(1, LevelRegistry.all.size)
        assertEquals("level-1", LevelRegistry.defaultLevel.config.id)
    }

    @Test
    fun `phase 4 - all 7 graphics presets apply across renderer and UI visual quality profiles with HDR truth`() {
        val engine = GameEngine()
        val renderer = PixelRenderer()

        val widths = mutableListOf<Int>()
        val profiles = GraphicsQuality.entries.map { quality ->
            val gfx = GraphicsSettingsState().withPreset(quality)
            val uiProfile = gfx.toUiVisualQualityProfile()
            val planSdr = RenderResolutionPlanner.plan(
                requestedQuality = quality,
                screenWidth = 1920,
                screenHeight = 1080,
                wantsHdrSurface = gfx.effectiveUseHdrPipeline,
                supportsHdrSurface = false
            )
            val planHdr = RenderResolutionPlanner.plan(
                requestedQuality = quality,
                screenWidth = 1920,
                screenHeight = 1080,
                wantsHdrSurface = gfx.effectiveUseHdrPipeline,
                supportsHdrSurface = true
            )
            renderer.graphicsSettings = gfx
            val buf = renderer.renderToBuffer(engine, 1280, 720, allocateBitmap = false)
            assertTrue("Preset $quality rendered empty buffer", buf.any { it != 0 })
            widths.add(planSdr.internalWidth)

            if (quality >= GraphicsQuality.HDR) {
                assertFalse("SDR display must never claim hardware HDR surface for $quality", planSdr.isHdrSurface)
                assertTrue("HDR-capable display must activate HDR surface for $quality", planHdr.isHdrSurface)
                assertTrue("UI profile for $quality marks isHdrVisual", uiProfile.isHdrVisual)
            }
            uiProfile
        }

        for (i in 0 until widths.lastIndex) {
            assertTrue(
                "Preset width should stay >= previous (${widths[i]} <= ${widths[i + 1]})",
                widths[i] <= widths[i + 1]
            )
        }
        assertTrue("EXTREME exceeds SMOOTH width cleanly", widths.last() > widths.first() * 2)

        assertFalse(profiles[0].enableUiBloom)
        assertEquals(0f, profiles[0].ambientGlowScale, 0.001f)
        assertTrue(profiles.last().enableUiBloom)
        assertTrue(profiles.last().bloomIntensity > profiles[2].bloomIntensity)
        assertTrue(profiles.last().ambientGlowScale > profiles[1].ambientGlowScale)
    }

    @Test
    fun `phase 6 - telemetry caps reported FPS to physical panel refresh rate even on jitter`() {
        val monitor = FramePerformanceMonitor()
        monitor.reset(1920, 1080)
        val spec = RenderResolutionPlanner.plan(GraphicsQuality.STANDARD, 1920, 1080)

        repeat(45) {
            monitor.recordFrame(
                frameDurationNs = 4_000_000L,
                targetFps = TargetFps.FPS_90,
                dynamicResolutionEnabled = false,
                autoFpsFallbackEnabled = false,
                renderSpec = spec,
                displayRefreshHz = 60f
            )
        }
        val telemetry = monitor.latestTelemetry
        assertTrue("Reported currentFps (${telemetry.currentFps}) must NEVER exceed 60 on 60Hz display", telemetry.currentFps <= 60)
        assertTrue("Reported averageFps (${telemetry.averageFps}) must NEVER exceed 60 on 60Hz display", telemetry.averageFps <= 60)
    }

    @Test
    fun `phase 8 - aggressive enemy AI executes fast draw lunge combos defend guard break and stun`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val grid = Array(12) { r ->
            Array(30) { c ->
                when (rows[r][c]) {
                    'G' -> TileType.GRASS_TOP
                    'D' -> TileType.DIRT
                    else -> TileType.EMPTY
                }
            }
        }
        val ts = GameConstants.TILE_SIZE.toFloat()

        // 1) Fast reaction + lunge + multi-hit combo
        val skirmisherCfg = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER).copy(
            chaseSpeed = 72f,
            lungeSpeed = 148f,
            slashSpeedScale = 1.0f
        )
        val skirmisher = BasicEnemy(
            id = 1,
            x = 6 * ts,
            y = 10 * ts - BasicEnemy.HEIGHT,
            startX = 6 * ts,
            patrolMinX = 2 * ts,
            patrolMaxX = 14 * ts,
            facingRight = false,
            hp = skirmisherCfg.maxHp,
            maxHp = skirmisherCfg.maxHp,
            config = skirmisherCfg
        )
        var drewBefore1s = false
        var sawLungeVx = false
        val slashTypes = mutableSetOf<String>()
        repeat(140) { frame ->
            BasicEnemyAi.update(
                enemy = skirmisher,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = 30,
                levelRows = 12,
                dragonX = 2 * ts,
                dragonY = 10 * ts - GameConstants.DRAGON_HEIGHT,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 0f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = {}
            )
            if (frame < 50 && skirmisher.hasDrawnSword) drewBefore1s = true
            if (skirmisher.aiState == BasicEnemyAiState.ATTACK_SLASH) {
                slashTypes.add(skirmisher.activeSlashId)
                if (abs(skirmisher.vx) > skirmisher.config.chaseSpeed) sawLungeVx = true
            }
        }
        assertTrue("Aggressive AI should draw sword well inside 0.8s", drewBefore1s)
        assertTrue("Slash should apply forward combat lunge speed above chaseSpeed", sawLungeVx)
        assertTrue("Skirmisher should chain varied slashes (saw $slashTypes)", slashTypes.size >= 2)

        // 2) Frontal DEFEND stance -> Guard Break STUNNED under sustained flame
        val bruteCfg = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        val brute = BasicEnemy(
            id = 2,
            x = 5 * ts,
            y = 10 * ts - BasicEnemy.HEIGHT,
            startX = 5 * ts,
            patrolMinX = 2 * ts,
            patrolMaxX = 14 * ts,
            facingRight = false,
            hp = bruteCfg.maxHp,
            maxHp = bruteCfg.maxHp,
            config = bruteCfg
        )
        brute.hasDrawnSword = true
        brute.aiState = BasicEnemyAiState.DEFEND
        brute.stateTimer = 1.5f
        val startHp = brute.hp

        assertFalse(BasicEnemyAi.applyDamage(brute, amount = 1, knockbackDir = 1f))
        assertEquals("Blocked frontal hit must preserve HP", startHp, brute.hp)
        assertEquals(1, brute.guardHitsBlocked)
        assertEquals(BasicEnemyAiState.DEFEND, brute.aiState)

        brute.hitInvulnTimer = 0f
        assertFalse(BasicEnemyAi.applyDamage(brute, amount = 1, knockbackDir = 1f))
        brute.hitInvulnTimer = 0f
        assertFalse(BasicEnemyAi.applyDamage(brute, amount = 1, knockbackDir = 1f))
        assertEquals("Sustained hits exceeding maxGuardHits must trigger guard-break STUNNED", BasicEnemyAiState.STUNNED, brute.aiState)
        assertTrue("Guard break must activate bonus vulnerability", brute.stunnedVulnerableBonus)

        brute.hitInvulnTimer = 0f
        BasicEnemyAi.applyDamage(brute, amount = 1, knockbackDir = 1f)
        assertEquals("Stunned punish should deal 2 damage (4 -> 2)", 2, brute.hp)
    }

    @Test
    fun `phase 5 and 7 - lazy voxel buffers, trimMemory cache cleanup, and single coin crate burn accounting`() {
        val dragonRasterizer = VoxelDragonRasterizer()
        val enemyRasterizer = VoxelBasicEnemyRasterizer()
        val model = RedDragonModel().apply {
            step(GameConstants.FIXED_DT, walking = false, mouthOpen = false, attacking = false)
        }
        val scratch1 = dragonRasterizer.rasterizeToScratch(model, facingRight = true)
        assertTrue(scratch1.any { it != 0 })
        val key1 = dragonRasterizer.cacheVersion(0)
        val scratch2 = dragonRasterizer.rasterizeToScratch(model, facingRight = true)
        assertEquals(key1, dragonRasterizer.cacheVersion(0))
        assertTrue(scratch1.contentEquals(scratch2))

        dragonRasterizer.clearCaches()
        enemyRasterizer.clearCaches()
        val vm = GameViewModel()
        vm.startGame()
        vm.renderer.renderLobbyToBuffer(vm.engine, 1280, 720, allocateBitmap = false)
        vm.trimGraphicsMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        vm.trimGraphicsMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        val postTrimBuf = vm.renderer.renderLobbyToBuffer(vm.engine, 1280, 720, allocateBitmap = false)
        assertTrue(postTrimBuf.any { it != 0 })

        // Verify CombatDamageManager crate burn increments gridRevision once and emits single event
        val combat = CombatDamageManager()
        val session = LevelSessionManager().apply { beginSession("crate-test") }
        val smallGrid = arrayOf(arrayOf(TileType.EMPTY, TileType.CRATE, TileType.EMPTY))
        combat.burnTileFromAbility(
            grid = smallGrid,
            row = 0,
            col = 1,
            levelRows = 1,
            levelCols = 3,
            session = session,
            onShake = {},
            onSpawnBurst = { _, _, _, _ -> }
        )
        combat.burnTileFromAbility(
            grid = smallGrid,
            row = 0,
            col = 1,
            levelRows = 1,
            levelCols = 3,
            session = session,
            onShake = {},
            onSpawnBurst = { _, _, _, _ -> }
        )
        val events = mutableListOf<GameplayEvent>()
        session.drainEvents(events)
        assertEquals(1, events.filterIsInstance<GameplayEvent.CrateBurned>().size)
        assertEquals(1, combat.gridRevision)
    }
}
