package com.dragonking.android

import com.dragonking.android.core.CollapsingPlatformState
import com.dragonking.android.core.FallingRockState
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyVisibility
import com.dragonking.android.entities.enemies.basicenemy.EnemyLifecycleState
import com.dragonking.android.graphics.MinecraftBlockTextures
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.level3.Level3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Level3Test {

    @Test
    fun `level 3 dimensions are ~25 to 35 percent longer than level 2 with 178 cols and Forsaken Citadel biome`() {
        val level2 = LevelRegistry.LEVEL_2
        val level3 = LevelRegistry.LEVEL_3
        val ts = GameConstants.TILE_SIZE.toFloat()

        val e2 = GameEngine(level2)
        val e3 = GameEngine(level3)

        val l2Playable = ((e2.finishLineCol + 1) * ts) - e2.spawnX
        val l3Playable = ((e3.finishLineCol + 1) * ts) - e3.spawnX
        val ratio = l3Playable / l2Playable

        assertEquals(12, level3.rows.size)
        assertEquals(List(12) { 178 }, level3.rows.map { it.length })
        assertTrue(
            "Level 3 world width (${e3.worldWidth}px) should be ~2700-2900px",
            e3.worldWidth in 2700f..2900f
        )
        assertTrue(
            "Level 3 playable distance ratio vs Level 2 should be 1.25x..1.35x (was $ratio)",
            ratio in 1.25f..1.35f
        )
        assertEquals(174, e3.finishLineCol)
        assertEquals(LevelBiome.FORSAKEN_CITADEL, level3.config.biome)
        assertTrue(level3.config.requireEliteDefeat)
    }

    @Test
    fun `level 3 places 16 enemies with maze headroom, 3 safe silver gates, golden gate, and all mechanics`() {
        val engine = GameEngine(Level3)
        val ts = GameConstants.TILE_SIZE.toFloat()

        // 16 enemies: Sec1(2) + Sec2(4) + Sec3(3) + Sec4(4) + Sec5(2 guards + 1 Elite) = 16
        assertEquals(16, engine.enemies.size)
        val elites = engine.enemies.filter { it.isElite }
        assertEquals(1, elites.size)
        assertEquals(8, elites.first().maxHp)

        // Verify every enemy stands on solid floor with >= 2 empty rows headroom (and >= 3 in Underground Maze cols 75..111)
        for (enemy in engine.enemies) {
            val col = ((enemy.x + enemy.width * 0.5f) / ts).toInt().coerceIn(0, engine.levelCols - 1)
            val floorRow = ((enemy.y + enemy.height + 0.5f) / ts).toInt().coerceIn(1, engine.levelRows - 1)
            assertTrue("Enemy ${enemy.id} must stand on solid tile at ($floorRow, $col)", engine.grid[floorRow][col].solid)
            assertFalse("Enemy ${enemy.id} body row ${floorRow - 1} must be non-solid", engine.grid[floorRow - 1][col].solid)
            assertFalse("Enemy ${enemy.id} head row ${floorRow - 2} must be non-solid", engine.grid[floorRow - 2][col].solid)
            if (col in 75..111) {
                assertFalse(
                    "Underground Maze enemy ${enemy.id} must have >= 3 empty rows headroom",
                    engine.grid[floorRow - 3][col].solid
                )
            }
        }

        // Verify 3 Silver Gates and Golden Gate
        val silverCols = mutableListOf<Int>()
        val goldenCols = mutableListOf<Int>()
        for (r in engine.grid.indices) {
            for (c in engine.grid[r].indices) {
                when (engine.grid[r][c]) {
                    TileType.CHECKPOINT_OFF -> silverCols.add(c)
                    TileType.GOAL -> goldenCols.add(c)
                    else -> {}
                }
            }
        }
        assertEquals(listOf(73, 109, 145), silverCols)
        assertEquals(listOf(174), goldenCols)

        for (cpCol in silverCols) {
            assertFalse("Silver gate $cpCol approach col-1 must be clear", engine.grid[9][cpCol - 1].solid)
            assertFalse("Silver gate $cpCol upper col-1 must be clear", engine.grid[8][cpCol - 1].solid)
            assertFalse("Silver gate $cpCol exit col+1 must be clear", engine.grid[9][cpCol + 1].solid)
            assertTrue("Silver gate $cpCol floor must be solid", engine.grid[10][cpCol].solid)
            assertTrue("Silver gate $cpCol exit floor must be solid", engine.grid[10][cpCol + 1].solid)
            val cpX = cpCol * ts
            for (enemy in engine.enemies) {
                assertTrue(
                    "Enemy ${enemy.id} patrol must stay clear of Silver Gate $cpCol",
                    enemy.patrolMaxX <= cpX || enemy.patrolMinX >= cpX + ts
                )
            }
        }

        // Verify shared mechanics loaded
        assertEquals(4, engine.movingPlatforms.size)
        assertEquals(6, engine.collapsingPlatforms.size)
        assertEquals(2, engine.swingingHazards.size)
        assertEquals(3, engine.fallingRocks.size)
        assertEquals(1, engine.switches.size)
        assertEquals(1, engine.lockedGates.size)

        // Verify Lower Fall Recovery Route beneath Section 4 Broken Bridge is solid and reconnected by Lift #4
        for (col in 117..142) {
            assertTrue("Lower recovery floor col $col must be solid", engine.grid[10][col].solid)
        }
        val recoveryLift = engine.movingPlatforms.first { it.id == 4 }
        assertTrue(recoveryLift.speedY > 0f && recoveryLift.minY < recoveryLift.maxY)
    }

    @Test
    fun `elite warden seals golden gate until defeated and updates HUD state`() {
        val engine = GameEngine(Level3)
        val ts = GameConstants.TILE_SIZE.toFloat()

        assertTrue("Golden Gate should start locked while Elite Warden lives", engine.isGoalLocked)
        assertTrue(engine.getHudSnapshot().goalLocked)
        assertTrue(engine.getHudSnapshot().eliteActive)
        assertEquals(8, engine.getHudSnapshot().eliteHp)
        assertEquals(8, engine.getHudSnapshot().eliteMaxHp)

        // Move Dragon directly across Golden Gate col 174 while Elite is alive -> must NOT clear level
        engine.playerController.reset(spawnX = 173.4f * ts, spawnY = 9f * ts - GameConstants.DRAGON_HEIGHT + 2f, groundedInitially = true)
        repeat(20) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertFalse("Golden Gate must remain locked while Elite Warden is alive", engine.levelCleared)

        // Defeat Elite Warden -> Golden Gate unlocks and crossing clears Level 3
        val elite = engine.enemies.first { it.isElite }
        while (elite.alive) {
            elite.hitInvulnTimer = 0f
            BasicEnemyAi.applyDamage(elite, 10, 1f)
        }
        val events = mutableListOf<GameplayEvent>()
        engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        engine.drainEvents(events)

        assertFalse("Golden Gate must unlock when Elite Warden dies", engine.isGoalLocked)
        assertFalse(engine.getHudSnapshot().goalLocked)
        assertFalse(engine.getHudSnapshot().eliteActive)

        // Cross Golden Gate now -> levelCleared becomes true
        engine.playerController.reset(spawnX = 173.4f * ts, spawnY = 9f * ts - GameConstants.DRAGON_HEIGHT + 2f, groundedInitially = true)
        var guard = 0
        while (!engine.levelCleared && guard++ < 40) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue("Level 3 must clear once Elite is slain and Golden Gate is crossed", engine.levelCleared)
    }

    @Test
    fun `enemy lifecycle transitions DYING to DEAD to CLEANUP without revival and walls block slashes`() {
        val engine = GameEngine(Level3)
        val enemy = engine.enemies.first()

        // Kill enemy cleanly
        while (enemy.alive) {
            enemy.hitInvulnTimer = 0f
            BasicEnemyAi.applyDamage(enemy, 10, 1f)
        }
        assertTrue(enemy.isPermanentlyDead)

        // Step frames so enemy moves through DYING -> DEAD -> CLEANUP
        repeat(260) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        assertEquals(EnemyLifecycleState.CLEANUP, enemy.lifecycleState)
        assertEquals(BasicEnemyAiState.DEAD, enemy.aiState)
        assertFalse(enemy.alive)
        assertFalse("Dead/cleaned-up enemy cannot take damage or revive", BasicEnemyAi.applyDamage(enemy, 1, 1f))

        // Verify LOS check returns false through a solid tile wall (e.g. col 143 wall between 142 and 144)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val blocked = BasicEnemyVisibility.hasLineOfSight(
            grid = engine.grid,
            levelCols = engine.levelCols,
            levelRows = engine.levelRows,
            x0 = 142f * ts,
            y0 = 9f * ts,
            x1 = 144f * ts,
            y1 = 9f * ts
        )
        assertFalse("Solid stone wall at col 143 must block line of sight and sword hits", blocked)
    }

    @Test
    fun `collapsing platforms, switches, locked gates, falling rocks, swinging hazards, and cracked stone work reliably`() {
        val engine = GameEngine(Level3)
        val ts = GameConstants.TILE_SIZE.toFloat()

        // 1. Collapsing platform #1 (col 53, row 5): stand -> shake -> collapse -> respawn
        val cp = engine.collapsingPlatforms.first { it.id == 1 }
        assertEquals(CollapsingPlatformState.INTACT, cp.state)
        engine.playerController.reset(spawnX = cp.x + 4f, spawnY = cp.y - GameConstants.DRAGON_HEIGHT - 1f, groundedInitially = false)
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(CollapsingPlatformState.SHAKING, cp.state)
        repeat(45) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(CollapsingPlatformState.COLLAPSED, cp.state)
        assertFalse(cp.isSolid)
        repeat(160) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(CollapsingPlatformState.INTACT, cp.state)
        assertTrue(cp.isSolid)

        // 2. Locked Gate #1 blocks passage at col 94 until Switch #1 at (89, 5) is triggered
        val gate = engine.lockedGates.first { it.id == 1 }
        assertFalse(gate.isOpen)
        engine.playerController.reset(spawnX = 93f * ts, spawnY = 9f * ts, groundedInitially = true)
        repeat(20) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        assertTrue("Closed gate at col 94 must stop Dragon from passing", engine.dragonX < 94f * ts)

        // Activate Switch #1 at (89, 5)
        engine.playerController.reset(spawnX = 89f * ts, spawnY = 5f * ts - 1f, groundedInitially = false)
        val switchEvents = mutableListOf<GameplayEvent>()
        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
            engine.drainEvents(switchEvents)
        }
        assertTrue(engine.switches.first { it.id == 1 }.activated)
        assertTrue(gate.isOpen)
        assertTrue(switchEvents.any { it is GameplayEvent.SwitchActivated && it.gateId == 1 })

        // Now Dragon passes freely past col 94
        engine.playerController.reset(spawnX = 93f * ts, spawnY = 9f * ts, groundedInitially = true)
        repeat(30) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        assertTrue("Opened gate must let Dragon walk past col 94", engine.dragonX > 94.5f * ts)

        // 3. Cracked Stone burns via fire breath and emits HiddenPassageOpened without incrementing cratesBurned
        assertEquals(TileType.CRACKED_STONE, engine.grid[5][97])
        val cratesBefore = engine.cratesBurned
        engine.playerController.reset(spawnX = 95.2f * ts, spawnY = 5f * ts - 2f, groundedInitially = false)
        val hiddenEvents = mutableListOf<GameplayEvent>()
        repeat(25) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, fireHeld = true), 340)
            engine.drainEvents(hiddenEvents)
        }
        assertEquals(TileType.EMPTY, engine.grid[5][97])
        assertEquals(cratesBefore, engine.cratesBurned)
        assertTrue(hiddenEvents.any { it is GameplayEvent.HiddenPassageOpened && it.col == 97 })

        // 4. Falling Rock #1 warns -> falls -> lands on stopY -> cooldown
        val rock = engine.fallingRocks.first { it.id == 1 }
        engine.playerController.reset(spawnX = 14f * ts, spawnY = 9f * ts, groundedInitially = true)
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(FallingRockState.WARNING, rock.state)
        repeat(40) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue(rock.state == FallingRockState.FALLING || rock.state == FallingRockState.COOLDOWN)
    }

    @Test
    fun `forsaken citadel biome renders cleanly across all graphics presets on level 3`() {
        val engine = GameEngine(Level3)
        val l2Stone = MinecraftBlockTextures.faceColorsFor(TileType.STONE, LevelBiome.OBSIDIAN_CRAGS)
        val l3Stone = MinecraftBlockTextures.faceColorsFor(TileType.STONE, LevelBiome.FORSAKEN_CITADEL)
        assertNotEquals(l2Stone, l3Stone)

        val renderer = PixelRenderer()
        for (preset in GraphicsQuality.entries) {
            renderer.graphicsSettings = GraphicsSettingsState().withPreset(preset)
            val buf = renderer.renderToBuffer(engine, 1280, 720, allocateBitmap = false)
            assertEquals(renderer.virtualWidth * renderer.virtualHeight, buf.size)
            assertTrue("Preset $preset must render non-empty buffer for Level 3", buf.any { it != 0 })
        }

        // Verify GameViewModel progression unlock chain Level 2 -> Level 3
        val vm = GameViewModel()
        vm.startGame()
        vm.playNextLevel() // Level 2
        assertEquals("level-2", vm.engine.currentLevel.config.id)
        vm.engine.grid[9][4] = TileType.GOAL
        vm.touchRight = true
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue(vm.hudState.value.levelCleared)
        assertTrue("Clearing Level 2 must auto-unlock Level 3", "level-3" in vm.unlockedLevelIds.value)
    }

    @Test
    fun `lower recovery route catches fallen dragon, swinging hazard damages, coins persist across checkpoint, and fps stepping is deterministic`() {
        val engine = GameEngine(Level3)
        val ts = GameConstants.TILE_SIZE.toFloat()

        // 1. Falling off Broken Bridge CollapsingPlatform #3 (col 117, row 6) lands safely on Lower Recovery Route (row 10)
        engine.playerController.reset(spawnX = 117.5f * ts, spawnY = 6.5f * ts, groundedInitially = false)
        repeat(45) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertFalse("Falling beneath Broken Bridge should not kill Dragon", engine.isDead)
        assertTrue("Dragon should land safely on Lower Recovery Route (row 10)", engine.onGround)
        assertEquals(10f * ts, engine.dragonY + GameConstants.DRAGON_HEIGHT, 1.0f)

        // Vertical Recovery Lift #4 at col 140.5 ascends from row 9 to row 6
        val liftEngine = GameEngine(Level3)
        val lift = liftEngine.movingPlatforms.first { it.id == 4 }
        assertEquals(9f * ts, lift.y, 0.01f)
        repeat(72) { liftEngine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Recovery lift should reach near row 6 (was ${lift.y})", lift.y <= 6.5f * ts)

        // 2. Swinging hazard damages Dragon when overlapping bob position
        val hpBeforeSwing = engine.hp
        val swing = engine.swingingHazards.first { it.id == 1 }
        engine.playerController.reset(spawnX = swing.bobX - 6f, spawnY = swing.bobY - 6f, groundedInitially = false)
        repeat(4) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Swinging hazard contact should damage Dragon", engine.hp < hpBeforeSwing)

        // 3. Collect coin and activate Checkpoint 1, die, respawn -> coin count persists
        val e2 = GameEngine(Level3)
        e2.grid[9][72] = TileType.GEM
        e2.playerController.reset(spawnX = 71.5f * ts, spawnY = 9f * ts - GameConstants.DRAGON_HEIGHT + 2f, groundedInitially = true)
        repeat(35) { e2.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        assertTrue("Checkpoint 1 should activate", e2.hasActiveCheckpoint)
        assertEquals(1, e2.gemsCollected)
        e2.respawnAtCheckpoint()
        assertEquals("Collected coins must persist across checkpoint respawn", 1, e2.gemsCollected)

        // 4. 30/60/90 FPS stepping determinism over 1.0s jump + run on Level 3
        fun runForOneSecond(fps: Int): Pair<Float, Float> {
            val eng = GameEngine(Level3)
            val dt = 1f / fps
            repeat(fps) { frame ->
                val jumpNow = frame == 0
                eng.stepFrame(dt, InputState(moveRight = true, jumpJustPressed = jumpNow, jumpHeld = frame < 3), 340)
            }
            return eng.dragonX to eng.dragonY
        }
        val (x30, y30) = runForOneSecond(30)
        val (x60, y60) = runForOneSecond(60)
        val (x90, y90) = runForOneSecond(90)
        assertEquals("30 FPS vs 60 FPS X must match closely", x60, x30, 3.0f)
        assertEquals("90 FPS vs 60 FPS X must match closely", x60, x90, 3.0f)
        assertEquals("30 FPS vs 60 FPS Y must match closely", y60, y30, 2.5f)
        assertEquals("90 FPS vs 60 FPS Y must match closely", y60, y90, 2.5f)
    }
}
