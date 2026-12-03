package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.ParticleKind
import com.dragonking.android.core.TileType
import com.dragonking.android.core.calculateVictoryStars
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.dragons.reddragon.RedDragonColors
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.graphics.SpriteAtlas
import com.dragonking.android.ui.GamePlayMode
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.RoomDraftConfig
import com.dragonking.android.ui.RoomType
import com.dragonking.android.ui.formatProfileDuration
import com.dragonking.android.ui.formatRunTimer
import com.dragonking.android.ui.waveSlotForIndex
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelData
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

    @Test
    fun `dragon settles on grass ground and runs right`() {
        val engine = GameEngine()
        val startX = engine.dragonX

        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        assertTrue("Dragon should land on ground", engine.onGround)

        repeat(30) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue("Dragon should move right", engine.dragonX > startX + 20f)
        assertTrue("Dragon should face right", engine.facingRight)
    }

    @Test
    fun `dragon jump and variable jump cut behave tightly`() {
        val engine = GameEngine()
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        val groundY = engine.dragonY

        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertFalse("Dragon should leave ground on jump", engine.onGround)
        assertTrue("Dragon should move upward", engine.dragonVy < 0f)

        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
        }
        assertTrue("Dragon should rise above ground", engine.dragonY < groundY - 15f)
    }

    @Test
    fun `fire breath spawns particles and burns crate`() {
        val engine = GameEngine()
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }

        val crateCol = ((engine.dragonX + GameConstants.DRAGON_WIDTH + 16f) / GameConstants.TILE_SIZE).toInt()
        val crateRow = ((engine.dragonY + 6f) / GameConstants.TILE_SIZE).toInt()
        engine.grid[crateRow][crateCol] = TileType.CRATE

        repeat(25) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(fireHeld = true), 340)
        }

        assertTrue("Fire timer should be active", engine.fireTimer > 0f)
        assertEquals("Crate should be burned to empty", TileType.EMPTY, engine.grid[crateRow][crateCol])
        assertTrue("Crates burned counter should increment", engine.cratesBurned >= 1)
    }

    @Test
    fun `ambient mouth cycle opens periodically with non-lethal sparks and closes again`() {
        val engine = GameEngine()
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertFalse("Mouth starts closed", engine.ambientMouthOpen)

        // Advance to ~1.7s where ambient mouth opens
        repeat(100) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Mouth should open during cycle", engine.ambientMouthOpen)
        assertTrue(
            "Ambient sparks should emit while mouth is open",
            engine.particles.any { it.active && it.kind == ParticleKind.AMBIENT_SPARK && !it.deadlyToEnemies }
        )

        // Advance past 2.1s where mouth closes again
        repeat(35) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertFalse("Mouth should close again after cycle", engine.ambientMouthOpen)
    }

    @Test
    fun `pixel sprites compile to expected grid dimensions`() {
        assertEquals(28 * 24, SpriteAtlas.dragonIdle1.pixels.size)
        assertEquals(28 * 24, SpriteAtlas.dragonWalk1.pixels.size)
        assertEquals(28 * 24, SpriteAtlas.dragonWalk4.pixels.size)
        assertEquals(9 * 4, SpriteAtlas.dragonMouthFirePatch.pixels.size)
        assertEquals(16 * 16, SpriteAtlas.tileGrassTop.pixels.size)
        assertEquals(16 * 16, SpriteAtlas.tileSpike.pixels.size)
    }

    @Test
    fun `pixel renderer and viewmodel execute safely across edge screen dimensions`() {
        val vm = GameViewModel()
        vm.touchRight = true
        vm.touchFire = true
        repeat(45) {
            vm.tick(GameConstants.FIXED_DT)
        }
        val sizes = listOf(
            1 to 1,
            1080 to 1920,
            1280 to 800,
            1920 to 1080,
            2400 to 1080
        )
        for ((w, h) in sizes) {
            val buf = vm.renderer.renderToBuffer(vm.engine, w, h, allocateBitmap = false)
            assertEquals(vm.renderer.virtualWidth * vm.renderer.virtualHeight, buf.size)
            assertTrue("Buffer should contain non-zero sky/scene pixels", buf.any { it != 0 })
        }
        vm.resetLevel()
        assertEquals(0, vm.hudState.value.gems)
    }

    @Test
    fun `red dragon model is registered and animates walk, jaw, wings, tail and fire`() {
        val registry = DragonRegistry
        assertEquals("red-dragon", registry.defaultDragon.id)
        assertEquals("models/dragons/red-dragon", registry.defaultDragon.modelPath)

        val model = RedDragonModel()
        // Walk cycle alternates legs smoothly
        repeat(20) {
            model.step(GameConstants.FIXED_DT, walking = true, mouthOpen = false, attacking = false, walkSpeed = 1f)
        }
        assertTrue("walkAmt should blend toward 1 while walking", model.walkAmt > 0.7f)
        assertTrue("Legs should swing in opposite directions", model.legLRotX * model.legRRotX < 0f)

        // Attacking triggers wider jaw, head tilt, and fire cubes
        model.fire()
        repeat(15) {
            model.step(GameConstants.FIXED_DT, walking = false, mouthOpen = false, attacking = false, walkSpeed = 1f)
        }
        assertTrue("Attack should open jaw wide", model.jawRotX > 0.5f)
        assertTrue("Attack should pitch head back", model.headRotX < -0.05f)
        assertTrue("Fire cubes should spawn while attacking", model.fireCubes.any { it.active && it.big })
    }

    @Test
    fun `voxel dragon rasterizer produces crisp directional pixel art for both facings`() {
        val rasterizer = VoxelDragonRasterizer()
        val model = RedDragonModel()
        repeat(10) {
            model.step(GameConstants.FIXED_DT, walking = true, mouthOpen = true, attacking = false)
        }

        val rightPixels = rasterizer.rasterizeToScratch(model, facingRight = true).copyOf()
        val leftPixels = rasterizer.rasterizeToScratch(model, facingRight = false).copyOf()

        val rightOpaque = rightPixels.count { it != 0 }
        val leftOpaque = leftPixels.count { it != 0 }
        assertTrue("Right-facing dragon should render substantial pixels ($rightOpaque)", rightOpaque > 120)
        assertTrue("Left-facing dragon should render substantial pixels ($leftOpaque)", leftOpaque > 120)
        assertTrue("Facing left and right should produce distinct silhouettes", !rightPixels.contentEquals(leftPixels))
        assertTrue(
            "Rendered Red Dragon should contain bright emissive eye pixels",
            rightPixels.contains(RedDragonColors.EYE)
        )
    }

    @Test
    fun `higher jump and capped double jump allow max 2 jumps before landing`() {
        val engine = GameEngine()
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Dragon starts on ground", engine.onGround)
        assertEquals(GameConstants.MAX_JUMPS, engine.jumpsRemaining)
        val groundY = engine.dragonY

        // Jump 1 (from ground)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertEquals(1, engine.jumpsRemaining)
        var minYAfterFirstJump = engine.dragonY
        repeat(24) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
            minYAfterFirstJump = minOf(minYAfterFirstJump, engine.dragonY)
        }
        val singleJumpHeight = groundY - minYAfterFirstJump
        assertTrue("Single jump should reach ~57.5px (60% calibrated height, was $singleJumpHeight)", singleJumpHeight in 54f..61f)

        // Jump 2 (mid-air double jump)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertEquals(0, engine.jumpsRemaining)
        assertTrue("Double jump should trigger upward impulse", engine.dragonVy < -200f)
        assertTrue("Double jump should trigger wing boost", engine.doubleJumpWingBoostTimer > 0f)

        // Advance until falling downward
        repeat(35) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
        }
        assertTrue("Dragon should now be descending", engine.dragonVy > 0f)
        val vyBeforeThirdTry = engine.dragonVy

        // Attempt 3rd mid-air jump -> MUST be prevented
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertEquals(0, engine.jumpsRemaining)
        assertTrue("Third mid-air jump must not apply upward velocity", engine.dragonVy > vyBeforeThirdTry)

        // Let dragon land back on ground -> remaining jumps resets to MAX_JUMPS (2)
        repeat(80) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        assertTrue("Dragon should land back on ground", engine.onGround)
        assertEquals(GameConstants.MAX_JUMPS, engine.jumpsRemaining)
    }

    @Test
    fun `wing flapping accelerates during jump and peaks during double jump`() {
        val engine = GameEngine()
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        val idleAmp = engine.dragonModel.lastFlapAmplitude

        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        val singleJumpAmp = engine.dragonModel.lastFlapAmplitude
        assertTrue("Wing flap amplitude should increase during jump", singleJumpAmp > idleAmp)

        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        val doubleJumpAmp = engine.dragonModel.lastFlapAmplitude
        assertTrue("Wing flap amplitude should peak on double jump", doubleJumpAmp > singleJumpAmp)
    }

    @Test
    fun `floating blocks sit high with head clearance and ravines remain open hazards`() {
        val rows = LevelData.TEST_LEVEL_ROWS
        assertEquals(12, rows.size)
        assertTrue("All level rows should be 110 cols", rows.all { it.length == 110 })

        val grid = LevelData.createGrid()
        // Verify no low floating MOSS_STONE platforms at row 7 or 8 that bump dragon heads
        for (r in 7..8) {
            for (c in grid[r].indices) {
                assertFalse(
                    "Floating MOSS_STONE should not sit low at row $r col $c",
                    grid[r][c] == TileType.MOSS_STONE
                )
            }
        }
        // Verify high floating blocks exist in rows 3..6 with gems placed nearby
        val hasHighPlatforms = (3..6).any { r -> grid[r].any { it == TileType.MOSS_STONE } }
        assertTrue("High floating platforms should exist in rows 3..6", hasHighPlatforms)

        // Verify ravines (empty columns in bottom rows 10..11) exist
        val ravineCols = grid[10].indices.count { c ->
            grid[10][c] == TileType.EMPTY && grid[11][c] == TileType.EMPTY
        }
        assertTrue("Level must retain open ravines ($ravineCols cols)", ravineCols >= 15)
    }

    @Test
    fun `level registry wires level-1 layout and config into game engine`() {
        val level = LevelRegistry.defaultLevel
        assertEquals("level-1", level.config.id)
        assertEquals("levels/level-1", level.config.folderPath)
        assertEquals(12, level.config.rows)
        assertEquals(110, level.config.cols)

        val engine = GameEngine()
        assertEquals("level-1", engine.currentLevel.config.id)
        assertEquals(level.config.spawnX, engine.dragonX)
        assertTrue("Basic enemies from level-1 should load into engine", engine.enemies.size >= 2)
    }

    @Test
    fun `optimized 1x and 2x jump lengths cross distinct obstacle heights and chasms`() {
        val ts = GameConstants.TILE_SIZE.toFloat()

        // 1) Verify 1x running jump crosses a 2-tile obstacle (height 32px) cleanly
        val engine1x = GameEngine()
        // Clear ground path up to a 2-tile tall test obstacle at col 6
        for (r in 0..9) {
            for (c in 0..10) {
                engine1x.grid[r][c] = TileType.EMPTY
            }
        }
        engine1x.grid[9][6] = TileType.STONE
        engine1x.grid[8][6] = TileType.STONE
        repeat(5) { engine1x.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        repeat(28) { engine1x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        engine1x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpJustPressed = true, jumpHeld = true), 340)
        repeat(45) { engine1x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpHeld = true), 340) }
        assertTrue("1x jump should cross 2-tile obstacle cleanly (x=${engine1x.dragonX})", engine1x.dragonX > 7f * ts)

        // 2) Verify 4-tile tall obstacle (64px) needs 2x jump and is crossed cleanly by 2x jump
        val engine2x = GameEngine()
        for (r in 0..9) {
            for (c in 0..12) {
                engine2x.grid[r][c] = TileType.EMPTY
            }
        }
        for (r in 6..9) engine2x.grid[r][6] = TileType.STONE // 4-tile wall (64px)
        repeat(5) { engine2x.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        repeat(22) { engine2x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        // First jump
        engine2x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpJustPressed = true, jumpHeld = true), 340)
        repeat(20) { engine2x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpHeld = true), 340) }
        // Second jump (2x jump)
        engine2x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpJustPressed = true, jumpHeld = true), 340)
        repeat(55) { engine2x.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpHeld = true), 340) }
        assertTrue("2x jump should cross 4-tile obstacle cleanly (x=${engine2x.dragonX})", engine2x.dragonX > 7f * ts)
    }

    @Test
    fun `run timer advances while active, stops on defeat or victory, and resets on restart`() {
        val engine = GameEngine()
        assertEquals(0, engine.getHudSnapshot().elapsedSeconds)

        // Advance 90 frames (1.5 seconds) -> elapsedSeconds == 1
        repeat(90) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        assertEquals(1, engine.getHudSnapshot().elapsedSeconds)

        // Advance 35 more frames (past 2.0 seconds) -> elapsedSeconds == 2
        repeat(35) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        assertEquals(2, engine.getHudSnapshot().elapsedSeconds)

        // Trigger levelCleared via GOAL tile -> timer stops advancing
        val goalCol = ((engine.dragonX + GameConstants.DRAGON_WIDTH) / GameConstants.TILE_SIZE).toInt() + 1
        val goalRow = (engine.dragonY / GameConstants.TILE_SIZE).toInt()
        engine.grid[goalRow][goalCol] = TileType.GOAL
        var safety = 0
        while (!engine.levelCleared && safety++ < 60) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue("Dragon should reach placed GOAL tile", engine.levelCleared)
        val timeAtClear = engine.runTimeSeconds
        repeat(60) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        assertEquals(timeAtClear, engine.runTimeSeconds, 0.0001f)

        // Reset restores timer to 0
        engine.resetLevel()
        assertEquals(0f, engine.runTimeSeconds, 0.0001f)
        assertEquals(0, engine.getHudSnapshot().elapsedSeconds)
    }

    @Test
    fun `pause freezes gameplay and clears held inputs until resumed or restarted`() {
        val vm = GameViewModel()
        assertFalse(vm.isPaused.value)

        vm.touchRight = true
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        val xBeforePause = vm.engine.dragonX
        val timeBeforePause = vm.engine.runTimeSeconds
        assertTrue("Run time should advance before pause", timeBeforePause > 0f)

        vm.togglePause()
        assertTrue("ViewModel should be paused", vm.isPaused.value)
        assertFalse("Pausing should clear held inputs", vm.touchRight)

        // Attempt to tick with held input while paused -> world remains frozen
        vm.touchRight = true
        repeat(30) { vm.tick(GameConstants.FIXED_DT) }
        assertEquals(xBeforePause, vm.engine.dragonX, 0.0001f)
        assertEquals(timeBeforePause, vm.engine.runTimeSeconds, 0.0001f)

        // Resume restores gameplay progression
        vm.resumeGame()
        assertFalse("Resuming should unpause", vm.isPaused.value)
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Dragon should move again after resume", vm.engine.dragonX > xBeforePause)
        assertTrue("Timer should advance again after resume", vm.engine.runTimeSeconds > timeBeforePause)

        // Pause then restart unpauses, clears inputs, and resets timer
        vm.togglePause()
        assertTrue(vm.isPaused.value)
        vm.resetLevel()
        assertFalse("Restarting should unpause", vm.isPaused.value)
        assertEquals(0, vm.hudState.value.elapsedSeconds)
    }

    @Test
    fun `sound toggle flips state safely and timer formatter formats mm_ss`() {
        val vm = GameViewModel()
        assertTrue("Sound defaults to enabled", vm.soundEnabled.value)

        vm.toggleSound()
        assertFalse("Sound should toggle off", vm.soundEnabled.value)

        vm.toggleSound()
        assertTrue("Sound should toggle back on safely on JVM", vm.soundEnabled.value)

        assertEquals("00:00", formatRunTimer(0))
        assertEquals("00:09", formatRunTimer(9))
        assertEquals("01:05", formatRunTimer(65))
        assertEquals("99:59", formatRunTimer(99 * 60 + 59))
    }

    @Test
    fun `calibrated single jump reaches 60 percent height and double jump preserves consistent 120 percent height across timings`() {
        // 1) Measure full single jump peak height (~57.5px = ~60% of legacy 95.7px)
        val singleEngine = GameEngine()
        for (r in 0..9) {
            for (c in 0..10) singleEngine.grid[r][c] = TileType.EMPTY
        }
        repeat(5) { singleEngine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        val groundY = singleEngine.dragonY

        singleEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        var minSingleY = singleEngine.dragonY
        repeat(45) {
            singleEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
            minSingleY = minOf(minSingleY, singleEngine.dragonY)
        }
        val singleHeight = groundY - minSingleY
        assertTrue("Single jump should be ~57.5px (was $singleHeight)", singleHeight in 54f..61f)

        // 2) Measure apex double jump total height (~115px = ~120% of legacy 95.7px)
        val apexEngine = GameEngine()
        for (r in 0..9) {
            for (c in 0..10) apexEngine.grid[r][c] = TileType.EMPTY
        }
        repeat(5) { apexEngine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        apexEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        var minApexDoubleY = apexEngine.dragonY
        repeat(26) {
            apexEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
            minApexDoubleY = minOf(minApexDoubleY, apexEngine.dragonY)
        }
        apexEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertEquals(0, apexEngine.jumpsRemaining)
        assertTrue("Double jump must trigger extra wing-flap boost", apexEngine.doubleJumpWingBoostTimer > 0f)
        repeat(40) {
            apexEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
            minApexDoubleY = minOf(minApexDoubleY, apexEngine.dragonY)
        }
        val apexDoubleHeight = groundY - minApexDoubleY
        assertTrue(
            "Apex double jump should reach ~108-122px (was $apexDoubleHeight)",
            apexDoubleHeight in 108f..122f
        )

        // 3) Measure quick back-to-back tap-release-tap double jump (tap 2 frames, release 2 frames, tap+hold)
        val quickEngine = GameEngine()
        for (r in 0..9) {
            for (c in 0..10) quickEngine.grid[r][c] = TileType.EMPTY
        }
        repeat(5) { quickEngine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        quickEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        quickEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
        quickEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = false, jumpJustReleased = true), 340)
        quickEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = false), 340)
        quickEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertEquals(0, quickEngine.jumpsRemaining)
        assertTrue("Quick double tap must trigger wing-flap boost", quickEngine.doubleJumpWingBoostTimer > 0f)
        var minQuickDoubleY = quickEngine.dragonY
        repeat(55) {
            quickEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
            minQuickDoubleY = minOf(minQuickDoubleY, quickEngine.dragonY)
        }
        val quickDoubleHeight = groundY - minQuickDoubleY
        assertTrue(
            "Quick back-to-back double tap should reach >=100px (was $quickDoubleHeight)",
            quickDoubleHeight >= 100f
        )
    }

    @Test
    fun `crossing end finish line triggers victory immediately and freezes dragon and enemies`() {
        val defaultEngine = GameEngine()
        assertTrue("Finish line col should sit near end of level", defaultEngine.finishLineCol >= 100)
        assertEquals(104 * GameConstants.TILE_SIZE + 4f, defaultEngine.finishLineX, 0.01f)

        // Create a short test level with GOAL high up at col 5 row 2 so the dragon crosses finishLineX on ground
        val shortRows = List(12) { r ->
            when (r) {
                2 -> ".....F.............."
                8, 9 -> ".........S.....E...."
                10 -> "GGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDD"
                else -> "...................."
            }
        }
        val testLevel = object : GameLevel {
            override val config = defaultEngine.currentLevel.config.copy(id = "test-finish", cols = 20)
            override val rows = shortRows
            override fun createGrid(): Array<Array<TileType>> = Array(12) { r ->
                Array(20) { c ->
                    when (shortRows[r][c]) {
                        'G' -> TileType.GRASS_TOP
                        'D' -> TileType.DIRT
                        'S' -> TileType.STONE
                        'F' -> TileType.GOAL
                        else -> TileType.EMPTY
                    }
                }
            }
            override fun createEnemies(): MutableList<BasicEnemy> {
                val ts = GameConstants.TILE_SIZE.toFloat()
                return mutableListOf(
                    BasicEnemy(
                        id = 1,
                        x = 15 * ts,
                        y = 10 * ts - BasicEnemy.HEIGHT,
                        startX = 15 * ts,
                        patrolMinX = 12 * ts,
                        patrolMaxX = 18 * ts,
                        facingRight = false
                    )
                )
            }
        }

        val engine = GameEngine(testLevel)
        assertEquals(5, engine.finishLineCol)
        assertEquals(5 * GameConstants.TILE_SIZE + 4f, engine.finishLineX, 0.01f)

        val enemyBefore = engine.enemies.first().x
        var guard = 0
        while (!engine.levelCleared && guard++ < 120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue("Crossing finishLineX on ground should trigger victory", engine.levelCleared)
        assertEquals(0f, engine.dragonVx, 0.0001f)
        assertEquals(0f, engine.dragonVy, 0.0001f)
        val clearedX = engine.dragonX
        val clearedEnemyX = engine.enemies.first().x
        assertTrue("Enemies moved while level was active", clearedEnemyX != enemyBefore)

        // Subsequent frames keep player and enemies completely frozen
        repeat(45) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpHeld = true, fireHeld = true), 340)
        }
        assertEquals(clearedX, engine.dragonX, 0.0001f)
        assertEquals(clearedEnemyX, engine.enemies.first().x, 0.0001f)
        assertTrue("Cleared run should award 1..3 stars", engine.getHudSnapshot().victoryStars in 1..3)
    }

    @Test
    fun `victory 3-star rating reflects coins, remaining hearts, and completion time`() {
        // Minimum completion -> 1 star
        assertEquals(
            1,
            calculateVictoryStars(
                gems = 0, totalGems = 32, hp = 1, maxHp = 3, elapsedSeconds = 120, parTimeSeconds = 60
            )
        )
        // Moderate run (45% coins, lost a heart, over par) -> 2 stars
        assertEquals(
            2,
            calculateVictoryStars(
                gems = 15, totalGems = 32, hp = 2, maxHp = 3, elapsedSeconds = 75, parTimeSeconds = 60
            )
        )
        // Fast + undamaged run with moderate coins (40% coins, 3/3 hearts, 45s) -> 3 stars
        assertEquals(
            3,
            calculateVictoryStars(
                gems = 13, totalGems = 32, hp = 3, maxHp = 3, elapsedSeconds = 45, parTimeSeconds = 60
            )
        )
        // High coin collection (75% coins, 3/3 hearts, over par) -> 3 stars
        assertEquals(
            3,
            calculateVictoryStars(
                gems = 24, totalGems = 32, hp = 3, maxHp = 3, elapsedSeconds = 95, parTimeSeconds = 60
            )
        )
    }

    @Test
    fun `home lobby, pause home, victory restart, next level fallback, and best stars work cleanly`() {
        val vm = GameViewModel()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        // Lobby idle preview animates without starting run timer
        repeat(20) { vm.tickLobbyPreview(GameConstants.FIXED_DT) }
        assertTrue(vm.engine.animTime > 0f)
        assertEquals(0, vm.hudState.value.elapsedSeconds)

        // Start game transitions to PLAYING
        vm.startGame()
        assertEquals(GameScreenMode.PLAYING, vm.screenMode.value)
        assertFalse(vm.isPaused.value)

        // Pause -> Home navigates directly to HOME and clears inputs/pause
        vm.touchRight = true
        vm.togglePause()
        assertTrue(vm.isPaused.value)
        assertFalse(vm.touchRight)

        vm.goHome()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertFalse(vm.isPaused.value)

        // Start again and reach victory to test bestStarsByLevel + Next fallback + Restart
        vm.startGame()
        vm.engine.grid[9][4] = TileType.GOAL
        vm.touchRight = true
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue("Should clear level", vm.hudState.value.levelCleared)
        assertTrue("Victory should record best stars", (vm.bestStarsByLevel.value["level-1"] ?: 0) >= 1)

        // Next level advances cleanly to Level 2, and Level 2 Next button triggers fallback notice
        assertFalse(vm.nextLevelNotice.value)
        vm.playNextLevel()
        assertEquals("level-2", vm.engine.currentLevel.config.id)
        assertEquals("level-2", vm.selectedLevelId.value)
        assertFalse(vm.nextLevelNotice.value)

        // Clearing Level 2 advances to Level 3, and clearing Level 3 shows the fallback notice when no Level 4 exists
        vm.engine.grid[9][4] = TileType.GOAL
        vm.touchRight = true
        guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue("Should clear Level 2", vm.hudState.value.levelCleared)
        vm.playNextLevel()
        assertEquals("level-3", vm.engine.currentLevel.config.id)
        assertEquals("level-3", vm.selectedLevelId.value)
        assertFalse(vm.nextLevelNotice.value)

        // Defeat both Elite Enemies so Level 3 Golden Gate unlocks, then clear Level 3 -> advances to Level 4
        vm.engine.eliteEnemies.forEach { elite ->
            while (elite.alive) {
                elite.hitInvulnTimer = 0f
                com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAi.applyDamage(elite, 20, 1f)
            }
        }
        vm.engine.grid[9][4] = TileType.GOAL
        vm.touchRight = true
        guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue("Should clear Level 3", vm.hudState.value.levelCleared)
        vm.playNextLevel()
        assertEquals("level-4", vm.engine.currentLevel.config.id)
        assertEquals("level-4", vm.selectedLevelId.value)
        assertFalse(vm.nextLevelNotice.value)
        assertEquals(null, vm.engine.vorakBoss)
        assertEquals(4, vm.engine.eliteEnemies.size)

        // Defeat all 4 Elite Enemies so Level 4 Golden Gate unlocks, clear Level 4, and advance to Level 5
        vm.engine.eliteEnemies.forEach { elite ->
            while (elite.alive) {
                elite.hitInvulnTimer = 0f
                com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAi.applyDamage(elite, 20, 1f)
            }
        }
        vm.engine.grid[58][4] = TileType.GOAL
        vm.touchRight = true
        guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue("Should clear Level 4", vm.hudState.value.levelCleared)
        vm.playNextLevel()
        assertEquals("level-5", vm.engine.currentLevel.config.id)
        assertEquals("level-5", vm.selectedLevelId.value)
        assertFalse(vm.nextLevelNotice.value)
        assertEquals(null, vm.engine.vorakBoss)
        assertEquals(3, vm.engine.eliteEnemies.size)

        // Defeat all 3 Elite Enemies so Level 5 Golden Gate unlocks, clear Level 5, and verify fallback notice after final level
        vm.engine.eliteEnemies.forEach { elite ->
            while (elite.alive) {
                elite.hitInvulnTimer = 0f
                com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAi.applyDamage(elite, 20, 1f)
            }
        }
        vm.engine.grid[61][4] = TileType.GOAL
        vm.touchRight = true
        guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue("Should clear Level 5", vm.hudState.value.levelCleared)
        vm.playNextLevel()
        assertTrue("Next button should show fallback notice when no next level exists", vm.nextLevelNotice.value)

        // Restart clears victory, resets timer/coins/hearts, and clears notice
        vm.resetLevel()
        assertFalse(vm.hudState.value.levelCleared)
        assertFalse(vm.nextLevelNotice.value)
        assertEquals(0, vm.hudState.value.gems)
        assertEquals(0, vm.hudState.value.elapsedSeconds)
        assertEquals(GameConstants.MAX_HP, vm.hudState.value.hp)
    }

    @Test
    fun `main lobby renders centered idle red dragon across 16_9 to 20_9 landscape resolutions without advancing run timer`() {
        val vm = GameViewModel()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        // Advance lobby idle animation across a full breathing cycle
        repeat(160) { vm.tickLobbyPreview(GameConstants.FIXED_DT) }
        assertEquals(0f, vm.engine.runTimeSeconds, 0.0001f)
        assertEquals(0, vm.hudState.value.elapsedSeconds)

        // Measure exact dragon sprite height (crown/horns to claws) at 4x lobby scale
        val lobbyScratch = VoxelDragonRasterizer().rasterizeToScratch(vm.engine.dragonModel, facingRight = true)
        var scratchMinY = Int.MAX_VALUE
        var scratchMaxY = Int.MIN_VALUE
        for (sy in 0 until VoxelDragonRasterizer.SCRATCH_H) {
            for (sx in 0 until VoxelDragonRasterizer.SCRATCH_W) {
                if (lobbyScratch[sy * VoxelDragonRasterizer.SCRATCH_W + sx] != 0) {
                    scratchMinY = minOf(scratchMinY, sy)
                    scratchMaxY = maxOf(scratchMaxY, sy)
                }
            }
        }
        val lobbyDragonHeightRatio = ((scratchMaxY - scratchMinY + 1) * 4f) / GameConstants.VIRTUAL_HEIGHT.toFloat()
        assertTrue(
            "Lobby dragon height should be ~44-55% of viewport including silhouette outline (was $lobbyDragonHeightRatio)",
            lobbyDragonHeightRatio in 0.40f..0.56f
        )

        val landscapeResolutions = listOf(
            1280 to 720,   // 16:9
            1440 to 720,   // 18:9
            2532 to 1170,  // 19.5:9
            2400 to 1080   // 20:9
        )
        for ((w, h) in landscapeResolutions) {
            val buf = vm.renderer.renderLobbyToBuffer(vm.engine, w, h, allocateBitmap = false)
            assertEquals(vm.renderer.virtualWidth * vm.renderer.virtualHeight, buf.size)

            val centerX = vm.renderer.virtualWidth / 2
            var eyePixels = 0
            var shadedDragonPixels = 0
            for (y in 40..146) {
                for (x in (centerX - 48)..(centerX + 48)) {
                    val col = buf[y * vm.renderer.virtualWidth + x]
                    if (col == RedDragonColors.EYE) {
                        eyePixels++
                    }
                    val r = (col ushr 16) and 0xFF
                    val g = (col ushr 8) and 0xFF
                    val b = col and 0xFF
                    if (r > 130 && r > g * 2 && r > b * 2) {
                        shadedDragonPixels++
                    }
                }
            }
            assertTrue("Lobby $w x $h should render 4x emissive eyes (found $eyePixels)", eyePixels >= 16)
            assertTrue("Lobby $w x $h should render centered dragon body (found $shadedDragonPixels)", shadedDragonPixels > 350)
        }
    }

    @Test
    fun `high resolution 192x152 dragon voxel rasterizer produces crisp directional pixels and emissive eyes`() {
        val model = RedDragonModel()
        model.step(
            dt = GameConstants.FIXED_DT,
            walking = false,
            mouthOpen = false,
            attacking = false,
            walkSpeed = 0f,
            airborne = false,
            doubleJumpBoost = 0f
        )
        val rasterizer = VoxelDragonRasterizer()

        val hiRight = rasterizer.rasterizeHighRes(model, facingRight = true)
        assertEquals(VoxelDragonRasterizer.HI_W * VoxelDragonRasterizer.HI_H, hiRight.size)

        var eyePixels = 0
        var shadedBodyPixels = 0
        var nonZeroPixels = 0
        for (col in hiRight) {
            if (col != 0) nonZeroPixels++
            if (col == RedDragonColors.EYE) {
                eyePixels++
            }
            val r = (col ushr 16) and 0xFF
            val g = (col ushr 8) and 0xFF
            val b = col and 0xFF
            if (r > 130 && r > g * 2 && r > b * 2) {
                shadedBodyPixels++
            }
        }
        assertTrue("High-res 192x152 dragon should have ~16x pixel density over 48x38 (found $nonZeroPixels)", nonZeroPixels > 2500)
        assertTrue("High-res 192x152 dragon should render crisp emissive eyes (found $eyePixels)", eyePixels >= 8)
        assertTrue("High-res 192x152 dragon should render smooth shaded body pixels (found $shadedBodyPixels)", shadedBodyPixels > 300)
        assertTrue(com.dragonking.android.graphics.MinecraftBlockTextures.faceColorsFor(TileType.GRASS_TOP) != null)
        assertTrue(com.dragonking.android.graphics.MinecraftBlockTextures.faceColorsFor(TileType.STONE) != null)
    }

    @Test
    fun `three quarter hero lobby dragon rasterizes rich red pixels, gold accents, and both emissive eyes`() {
        val model = RedDragonModel()
        repeat(15) {
            model.step(
                dt = GameConstants.FIXED_DT,
                walking = false,
                mouthOpen = false,
                attacking = false,
                walkSpeed = 0f,
                airborne = false,
                doubleJumpBoost = 0f
            )
        }
        val rasterizer = VoxelDragonRasterizer()
        val heroPixels = rasterizer.rasterizeHighRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true
        )
        assertEquals(VoxelDragonRasterizer.HI_W * VoxelDragonRasterizer.HI_H, heroPixels.size)

        var nonZeroPixels = 0
        var eyePixels = 0
        var richRedPixels = 0
        var goldAccentPixels = 0
        for (col in heroPixels) {
            if (col != 0) nonZeroPixels++
            if (col == RedDragonColors.EYE) {
                eyePixels++
            }
            val r = (col ushr 16) and 0xFF
            val g = (col ushr 8) and 0xFF
            val b = col and 0xFF
            if (r > 130 && r > g * 2 && r > b * 2) {
                richRedPixels++
            }
            if (r > 180 && g in 110..235 && b < 110) {
                goldAccentPixels++
            }
        }
        assertTrue("3/4 hero dragon should have dense high-res pixels (found $nonZeroPixels)", nonZeroPixels > 2500)
        assertTrue("3/4 hero dragon should show both emissive eyes (found $eyePixels)", eyePixels >= 10)
        assertTrue("3/4 hero dragon should preserve rich red saturation (found $richRedPixels)", richRedPixels > 300)
        assertTrue("3/4 hero dragon should show vivid gold horn/crown accents (found $goldAccentPixels)", goldAccentPixels > 80)
    }

    @Test
    fun `ultra high resolution 768x608 perspective dragon rasterizer delivers sharp 16x density without wing z-fighting`() {
        val model = RedDragonModel()
        repeat(15) {
            model.step(
                dt = GameConstants.FIXED_DT,
                walking = false,
                mouthOpen = false,
                attacking = false,
                walkSpeed = 0f
            )
        }
        val rasterizer = VoxelDragonRasterizer()
        val firstPass = rasterizer.rasterizeUltraRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = VoxelDragonRasterizer.HERO_YAW
        ).copyOf()
        assertEquals(VoxelDragonRasterizer.ULTRA_W * VoxelDragonRasterizer.ULTRA_H, firstPass.size)
        assertEquals(768, VoxelDragonRasterizer.ULTRA_W)
        assertEquals(608, VoxelDragonRasterizer.ULTRA_H)

        // Repeating at exact pose must produce 100% deterministic pixels (no z-buffer tie-flip)
        val secondPass = rasterizer.rasterizeUltraRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = VoxelDragonRasterizer.HERO_YAW
        )
        assertTrue("Ultra-res rasterization must be deterministic with zero z-fighting", firstPass.contentEquals(secondPass))

        val nonZeroPixels = firstPass.count { it != 0 }
        val eyePixels = firstPass.count { it == RedDragonColors.EYE }
        var richRedPixels = 0
        var goldAccentPixels = 0
        for (col in firstPass) {
            if ((col ushr 24) < 0xFF) continue
            val r = (col ushr 16) and 0xFF
            val g = (col ushr 8) and 0xFF
            val b = col and 0xFF
            if (r > 130 && r > g * 2 && r > b * 2) richRedPixels++
            if (r > 180 && g in 110..240 && b < 120) goldAccentPixels++
        }
        assertTrue("Ultra-res 768x608 dragon should have ~16x pixel density over 192x152 (found $nonZeroPixels)", nonZeroPixels > 45000)
        assertTrue("Ultra-res 768x608 dragon should render crisp emissive eyes (found $eyePixels)", eyePixels >= 160)
        assertTrue("Ultra-res 768x608 dragon should preserve rich red scales (found $richRedPixels)", richRedPixels > 5000)
        assertTrue("Ultra-res 768x608 dragon should show vivid gold horns/belly accents (found $goldAccentPixels)", goldAccentPixels > 1200)

        // Check rotated yaw angles (side & back views) remain deterministic and richly populated
        val backPass = rasterizer.rasterizeUltraRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = kotlin.math.PI.toFloat() * 0.78f
        ).copyOf()
        val backNonZero = backPass.count { it != 0 }
        assertTrue("Back/side 3/4 view should remain crisp and dense (found $backNonZero)", backNonZero > 40000)
    }

    @Test
    fun `mode selection defaults to rank and level 1, updates modes dynamically, and returns to lobby preserving progress`() {
        val vm = GameViewModel()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertEquals(GamePlayMode.RANK, vm.selectedMode.value)
        assertEquals("level-1", vm.selectedLevelId.value)
        assertEquals(5, LevelRegistry.all.size)
        assertEquals("level-1", LevelRegistry.all.first().config.id)
        assertEquals("level-2", LevelRegistry.all[1].config.id)
        assertEquals("level-3", LevelRegistry.all[2].config.id)
        assertEquals("level-4", LevelRegistry.all[3].config.id)
        assertEquals("level-5", LevelRegistry.all[4].config.id)

        // Earn stars on Level 1 first to verify Mode Selection never wipes player progress
        vm.startGame()
        vm.engine.grid[9][4] = TileType.GOAL
        vm.touchRight = true
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue(vm.hudState.value.levelCleared)
        val recordedStars = vm.bestStarsByLevel.value["level-1"] ?: 0
        assertTrue("Stars should be recorded before returning home", recordedStars >= 1)

        vm.goHome()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        // Open Mode Selection Page
        vm.openModeSelection()
        assertEquals(GameScreenMode.MODE_SELECT, vm.screenMode.value)
        assertEquals(GamePlayMode.RANK, vm.selectedMode.value)
        assertEquals("level-1", vm.selectedLevelId.value)

        // Switch modes dynamically
        vm.selectMode(GamePlayMode.PVP)
        assertEquals(GamePlayMode.PVP, vm.selectedMode.value)
        vm.selectMode(GamePlayMode.CHALLENGE)
        assertEquals(GamePlayMode.CHALLENGE, vm.selectedMode.value)

        // Locked / nonexistent levels cannot be selected
        vm.selectLevel("level-99")
        assertEquals("level-1", vm.selectedLevelId.value)

        // Close Mode Selection returns directly to Lobby while preserving mode, level, and stars
        vm.closeModeSelection()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertEquals(GamePlayMode.CHALLENGE, vm.selectedMode.value)
        assertEquals("level-1", vm.selectedLevelId.value)
        assertEquals(recordedStars, vm.bestStarsByLevel.value["level-1"])

        // Re-opening Mode Selection preserves existing selection
        vm.openModeSelection()
        assertEquals(GamePlayMode.CHALLENGE, vm.selectedMode.value)
        vm.selectMode(GamePlayMode.RANK)
        assertEquals(GamePlayMode.RANK, vm.selectedMode.value)
        vm.closeModeSelection()

        // Existing Level 1 remains playable from Lobby START
        vm.startGame()
        assertEquals(GameScreenMode.PLAYING, vm.screenMode.value)
        assertEquals("level-1", vm.engine.currentLevel.config.id)
    }

    @Test
    fun `level row pattern aligns horizontally at center and room config switches cleanly`() {
        for (i in 0..7) {
            assertEquals("Horizontal slot mismatch at level ${i + 1}", 0f, waveSlotForIndex(i), 0.0001f)
        }

        val vm = GameViewModel()
        vm.openModeSelection()
        assertEquals(GameScreenMode.MODE_SELECT, vm.screenMode.value)
        vm.openCampaignLevelSelection()
        assertEquals(GameScreenMode.CAMPAIGN_LEVEL_SELECT, vm.screenMode.value)
        vm.closeCampaignLevelSelection()
        assertEquals(GameScreenMode.MODE_SELECT, vm.screenMode.value)
        vm.openRandomPlayEntry()
        assertEquals(GameScreenMode.RANDOM_PLAY_ENTRY, vm.screenMode.value)
        vm.closeRandomPlayEntry()
        assertEquals(GameScreenMode.MODE_SELECT, vm.screenMode.value)
        vm.closeModeSelection()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        val challengeConfig = RoomDraftConfig()
        assertEquals(RoomType.CHALLENGE, challengeConfig.roomType)
        val pvpConfig = challengeConfig.copy(roomType = RoomType.PVP, pvpFormat = "2V2 CLASH")
        assertEquals(RoomType.PVP, pvpConfig.roomType)
        assertEquals("2V2 CLASH", pvpConfig.pvpFormat)
    }

    @Test
    fun `player profile navigation and live gameplay stats track accurately across runs`() {
        val vm = GameViewModel()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertEquals(1, vm.profileStats.value.accountLevel)
        assertEquals(0, vm.profileStats.value.currentXp)
        assertEquals(100, vm.profileStats.value.nextLevelXp)
        assertEquals(0f, vm.profileStats.value.xpProgress, 0.0001f)
        assertEquals(100, vm.profileStats.value.xpRemainingToNextLevel)
        assertEquals("00:00", formatProfileDuration(vm.profileStats.value.totalPlayTimeSeconds))
        assertEquals("01:05", formatProfileDuration(65f))
        assertEquals("1:01:02", formatProfileDuration(3662f))

        // Open and close Profile cleanly without starting gameplay or advancing run time
        vm.openProfile()
        assertEquals(GameScreenMode.PROFILE, vm.screenMode.value)
        vm.tickLobbyPreview(GameConstants.FIXED_DT)
        assertEquals(0f, vm.profileStats.value.totalPlayTimeSeconds, 0.0001f)
        vm.closeProfile()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        // Play briefly, collect a coin, defeat a slime, and clear the level
        vm.startGame()
        val coinCol = ((vm.engine.dragonX + GameConstants.DRAGON_WIDTH + 10f) / GameConstants.TILE_SIZE).toInt()
        val coinRow = ((vm.engine.dragonY + 6f) / GameConstants.TILE_SIZE).toInt()
        vm.engine.grid[coinRow][coinCol] = TileType.GEM
        vm.engine.grid[coinRow][coinCol + 2] = TileType.GOAL
        vm.touchRight = true
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue(vm.hudState.value.levelCleared)

        // Return home (which resets GameEngine) and verify Profile retains real earned gameplay stats
        vm.goHome()
        vm.openProfile()
        assertEquals(GameScreenMode.PROFILE, vm.screenMode.value)
        assertTrue("Total play time should persist after goHome", vm.profileStats.value.totalPlayTimeSeconds > 0f)
        assertTrue("Total coins collected should persist after goHome", vm.profileStats.value.totalCoinsCollected >= 1)
        assertEquals(1, vm.profileStats.value.totalLevelClears)
        assertEquals(1, vm.bestStarsByLevel.value.size)
    }
}
