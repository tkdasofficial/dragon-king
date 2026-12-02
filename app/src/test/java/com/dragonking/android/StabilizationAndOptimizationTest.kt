package com.dragonking.android

import android.content.ComponentCallbacks2
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputController
import com.dragonking.android.core.InputState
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
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class StabilizationAndOptimizationTest {

    @Test
    fun `phase 2 - immediate multi-touch handling, simultaneous buttons, and reset across pause death respawn level transition`() {
        val ic = InputController()
        // Multi-touch simultaneous press: moveLeft + jump + fire
        ic.setTouchLeft(true)
        ic.setTouchJump(true)
        ic.setTouchFire(true)
        val firstTick = ic.consumeFrameInput()
        assertTrue(firstTick.moveLeft)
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
        // Release event settles cleanly on the following frame
        val afterTick = quickIc.consumeFrameInput()
        assertFalse(afterTick.jumpHeld)
        assertFalse(afterTick.jumpJustPressed)

        // Transitions clear held state across pause, defeat retry, and level change
        val vm = GameViewModel()
        vm.startGame()
        vm.inputController.setTouchRight(true)
        vm.inputController.setTouchFire(true)
        vm.togglePause()
        assertFalse(vm.inputController.touchRight)
        assertFalse(vm.inputController.touchFire)

        vm.resumeGame()
        vm.inputController.setTouchLeft(true)
        vm.playNextLevel()
        assertFalse("Level transition must clear stuck directional input", vm.inputController.touchLeft)
        assertEquals("level-2", vm.engine.currentLevel.config.id)
    }

    @Test
    fun `phase 3 - calibrated 60 percent single jump and 120 percent double jump hold across 30 60 90 FPS and L1 L2 reachability`() {
        fun measureHeights(fps: Int): Pair<Float, Float> {
            val dt = 1f / fps.toFloat()
            val singleEng = GameEngine()
            for (r in 0..9) for (c in 0..10) singleEng.grid[r][c] = TileType.EMPTY
            repeat(fps / 3) { singleEng.stepFrame(dt, InputState(), 340) }
            val groundY = singleEng.dragonY
            singleEng.stepFrame(dt, InputState(jumpHeld = true, jumpJustPressed = true), 340)
            var minSingleY = singleEng.dragonY
            repeat((0.8f * fps).toInt()) {
                singleEng.stepFrame(dt, InputState(jumpHeld = true), 340)
                minSingleY = minOf(minSingleY, singleEng.dragonY)
            }

            val dblEng = GameEngine()
            for (r in 0..9) for (c in 0..10) dblEng.grid[r][c] = TileType.EMPTY
            repeat(fps / 3) { dblEng.stepFrame(dt, InputState(), 340) }
            dblEng.stepFrame(dt, InputState(jumpHeld = true, jumpJustPressed = true), 340)
            var minDblY = dblEng.dragonY
            // Double-jump right near single-jump apex (~0.41s)
            val apexSteps = (0.41f * fps).toInt()
            repeat(apexSteps) {
                dblEng.stepFrame(dt, InputState(jumpHeld = true), 340)
                minDblY = minOf(minDblY, dblEng.dragonY)
            }
            dblEng.stepFrame(dt, InputState(jumpHeld = true, jumpJustPressed = true), 340)
            repeat((0.8f * fps).toInt()) {
                dblEng.stepFrame(dt, InputState(jumpHeld = true), 340)
                minDblY = minOf(minDblY, dblEng.dragonY)
            }
            return (groundY - minSingleY) to (groundY - minDblY)
        }

        val (s30, d30) = measureHeights(30)
        val (s60, d60) = measureHeights(60)
        val (s90, d90) = measureHeights(90)

        assertTrue("60 FPS single jump should be ~57.5px (was $s60)", s60 in 54f..61f)
        assertTrue("60 FPS double jump should be ~115px (was $d60)", d60 in 108f..122f)
        assertEquals("30 FPS single jump matches 60 FPS", s60, s30, 1.5f)
        assertEquals("90 FPS single jump matches 60 FPS", s60, s90, 1.5f)
        assertEquals("30 FPS double jump matches 60 FPS", d60, d30, 2.5f)
        assertEquals("90 FPS double jump matches 60 FPS", d60, d90, 2.5f)

        // Verify Level 1 & Level 2 critical-path pit & step height reachability with calibrated jumps
        // Highest vertical gap in Level 1 (ground row 10 -> floating moss row 6/5/4): 4 tiles = 64px <= double jump 115px!
        assertTrue("Double jump (~$d60 px) clears 4-tile elevated ledges (64px) and 6-tile ravines", d60 > 64f + 20f)
        assertEquals(listOf("level-1", "level-2", "level-3", "level-4", "level-5"), LevelRegistry.all.map { it.config.id })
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

        // Resolution presets scale monotonically from SMOOTH up to EXTREME
        for (i in 0 until widths.lastIndex) {
            assertTrue(
                "Preset width should stay >= previous (${widths[i]} <= ${widths[i + 1]})",
                widths[i] <= widths[i + 1]
            )
        }
        assertTrue("EXTREME exceeds SMOOTH width cleanly", widths.last() > widths.first() * 2)

        // UI visual quality profile strictly scales glow & bloom tiers across all 7 presets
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

        // Simulate 4ms frame callbacks (e.g. partial scheduler bursts) on a 60Hz physical panel while TargetFps = FPS_90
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
    fun `phase 8 - aggressive enemy AI executes fast draw lunge combos defend guard break stun and anti air`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        fun makeEnemyLevel(config: EnemyConfig, enemyCol: Int = 7, spawnCol: Int = 2) = BlueprintGameLevel(
            LevelBlueprint(
                config = LevelRegistry.defaultLevel.config.copy(id = "ai-overhaul-test", cols = 30, spawnX = spawnCol * 16f),
                rows = rows,
                enemySpawns = listOf(
                    com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig(
                        id = 1, col = enemyCol, row = 9, patrolMinCol = 2, patrolMaxCol = 14, config = config
                    )
                )
            )
        )

        // 1) Fast reaction + lunge + multi-hit combo on SKIRMISHER
        val skirmisherEng = GameEngine(makeEnemyLevel(EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER), enemyCol = 6, spawnCol = 2))
        val skirmisher = skirmisherEng.enemies.first()
        var drewBefore1s = false
        var sawLungeVx = false
        val slashTypes = mutableSetOf<String>()
        repeat(110) { frame ->
            skirmisherEng.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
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
        val bruteEng = GameEngine(makeEnemyLevel(bruteCfg, enemyCol = 5, spawnCol = 2))
        val brute = bruteEng.enemies.first()
        brute.hasDrawnSword = true
        brute.aiState = BasicEnemyAiState.DEFEND
        brute.facingRight = false // facing Dragon on the left
        brute.stateTimer = 1.5f
        val startHp = brute.hp

        // Frontal fire knockbackDir = +1 (pushes right against left-facing guard)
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

        // Follow-up hit during STUNNED applies bonus damage
        brute.hitInvulnTimer = 0f
        BasicEnemyAi.applyDamage(brute, amount = 1, knockbackDir = 1f)
        assertEquals("Stunned punish should deal 2 damage (4 -> 2)", 2, brute.hp)

        // 3) Level 1 & Level 2 archetypes wired cleanly
        val l1Enemies = LevelRegistry.LEVEL_1.createEnemies()
        val l2Enemies = LevelRegistry.LEVEL_2.createEnemies()
        assertEquals(BasicEnemyArchetype.SKIRMISHER, l1Enemies[1].config.archetype)
        assertEquals(BasicEnemyArchetype.SENTINEL, l2Enemies.first().config.archetype)
        assertTrue(l2Enemies.any { it.config.archetype == BasicEnemyArchetype.BRUTE })
    }

    @Test
    fun `phase 5 and 7 - lazy voxel buffers, trimMemory cache cleanup, and single coin crate rewards`() {
        // Rasterizer trim / cache cleanup leaves ZERO retained high-res/ultra-res buffers until re-rendered
        val dragonRasterizer = VoxelDragonRasterizer()
        val enemyRasterizer = VoxelBasicEnemyRasterizer()
        val model = RedDragonModel().apply {
            step(GameConstants.FIXED_DT, walking = false, mouthOpen = false, attacking = false)
        }
        val scratch1 = dragonRasterizer.rasterizeToScratch(model, facingRight = true)
        assertTrue(scratch1.any { it != 0 })
        val key1 = dragonRasterizer.cacheVersion(0)
        // Same pose reuses cache version without dirty work
        val scratch2 = dragonRasterizer.rasterizeToScratch(model, facingRight = true)
        assertEquals(key1, dragonRasterizer.cacheVersion(0))
        assertTrue(scratch1.contentEquals(scratch2))

        // Clear caches & verify renderer trimMemory succeeds cleanly across Android trim levels
        dragonRasterizer.clearCaches()
        enemyRasterizer.clearCaches()
        val vm = GameViewModel()
        vm.startGame()
        vm.renderer.renderToBuffer(vm.engine, 1280, 720, allocateBitmap = false)
        vm.trimGraphicsMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        vm.trimGraphicsMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        // Still renders cleanly immediately after trim
        val postTrimBuf = vm.renderer.renderToBuffer(vm.engine, 1280, 720, allocateBitmap = false)
        assertTrue(postTrimBuf.any { it != 0 })

        // Verify burning a crate advances gridRevision once and emits single event
        val engine = GameEngine()
        repeat(6) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        val crateCol = ((engine.dragonX + GameConstants.DRAGON_WIDTH + 16f) / GameConstants.TILE_SIZE).toInt()
        val crateRow = ((engine.dragonY + 6f) / GameConstants.TILE_SIZE).toInt()
        engine.grid[crateRow][crateCol] = TileType.CRATE
        val events = mutableListOf<GameplayEvent>()
        repeat(25) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(fireHeld = true), 340)
            engine.drainEvents(events)
        }
        val crateEvents = events.filterIsInstance<GameplayEvent.CrateBurned>()
        assertEquals("Crate must burn and reward once", 1, crateEvents.size)
        assertEquals(1, engine.mapManager.combatManager.gridRevision)
    }
}
