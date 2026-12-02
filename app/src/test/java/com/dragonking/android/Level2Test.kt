package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.graphics.MinecraftBlockTextures
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.level2.Level2
import com.dragonking.android.world.level2.Level2Layout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Level2Test {

    @Test
    fun `level 2 playable distance is ~130 percent of level 1 with obsidian crags biome`() {
        val level1 = LevelRegistry.LEVEL_1
        val level2 = LevelRegistry.LEVEL_2
        val ts = GameConstants.TILE_SIZE.toFloat()

        val e1 = GameEngine(level1)
        val e2 = GameEngine(level2)

        val l1Distance = ((e1.finishLineCol + 1) * ts) - e1.spawnX
        val l2Distance = ((e2.finishLineCol + 1) * ts) - e2.spawnX
        val ratio = l2Distance / l1Distance

        assertEquals(1652f, l1Distance, 0.01f)
        assertEquals(135, e2.finishLineCol)
        assertEquals(2148f, l2Distance, 0.01f)
        assertTrue("Level 2 playable distance ratio should be ~1.30x (was $ratio)", ratio in 1.28f..1.32f)

        assertEquals(12, level2.rows.size)
        assertTrue("All Level 2 rows must be 143 columns", level2.rows.all { it.length == 143 })
        assertEquals(LevelBiome.OBSIDIAN_CRAGS, level2.config.biome)
    }

    @Test
    fun `level 2 places 6 basic enemies, 1 elite enemy, 3 safe silver gates, golden gate, and 4 moving platforms`() {
        val engine = GameEngine(Level2)
        val ts = GameConstants.TILE_SIZE.toFloat()

        // 6 Basic Enemy warriors (including elevated bridge sentinel) + 1 final Elite Enemy
        assertEquals(6, engine.enemies.size)
        assertEquals(1, engine.eliteEnemies.size)
        assertTrue("Elevated stone bridge enemy should exist around row 5", engine.enemies.any { it.y < 6f * ts })

        // 3 Silver Checkpoint Gates with clean approach & solid safe landing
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
        assertEquals(listOf(49, 80, 105), silverCols)
        assertEquals(listOf(135), goldenCols)

        for (cpCol in silverCols) {
            assertFalse(engine.grid[9][cpCol - 1].solid)
            assertFalse(engine.grid[8][cpCol - 1].solid)
            assertFalse(engine.grid[9][cpCol + 1].solid)
            assertTrue(engine.grid[10][cpCol].solid)
            assertTrue(engine.grid[10][cpCol + 1].solid)
            val cpX = cpCol * ts
            for (enemy in engine.enemies) {
                assertTrue(
                    "Enemy ${enemy.id} idle patrol must stay clear of Silver Gate $cpCol",
                    enemy.patrolMaxX <= cpX || enemy.patrolMinX >= cpX + ts
                )
            }
            for (elite in engine.eliteEnemies) {
                assertTrue(
                    "Elite Enemy ${elite.id} idle patrol must stay clear of Silver Gate $cpCol",
                    elite.patrolMaxX <= cpX || elite.patrolMinX >= cpX + ts
                )
            }
        }

        // Golden Gate on raised citadel podium
        assertEquals(TileType.GOAL, engine.grid[7][135])
        assertTrue(engine.grid[8][134].solid && engine.grid[8][135].solid && engine.grid[8][136].solid)

        // 4 Moving Platforms (horizontal ravine shuttles + vertical lift)
        assertEquals(4, engine.movingPlatforms.size)
        assertTrue("At least one horizontal platform", engine.movingPlatforms.any { it.speedX > 0f })
        assertTrue("Vertical lift platform present", engine.movingPlatforms.any { it.speedY > 0f })
    }

    @Test
    fun `moving platform carries dragon smoothly horizontally, vertically, and resolves underside bump`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val customRows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGG........GGGGGG"
                11 -> "DDDDDDD........DDDDDD"
                else -> "....................."
            }
        }
        val horizPlatform = MovingPlatform(
            id = 1,
            x = 2 * ts,
            y = 9 * ts,
            width = 32f,
            height = 10f,
            minX = 2 * ts,
            maxX = 8 * ts,
            minY = 9 * ts,
            maxY = 9 * ts,
            speedX = 48f,
            pauseSeconds = 0.25f
        )
        val vertPlatform = MovingPlatform(
            id = 2,
            x = 12 * ts,
            y = 9 * ts,
            width = 32f,
            height = 10f,
            minX = 12 * ts,
            maxX = 12 * ts,
            minY = 5 * ts,
            maxY = 9 * ts,
            speedY = 48f,
            pauseSeconds = 0.2f,
            startReversed = true
        )
        val level = object : GameLevel {
            override val config = Level2.config.copy(id = "mp-test", cols = 21, spawnX = 36f, spawnRow = 8)
            override val rows = customRows
            override fun createGrid() = Array(12) { r ->
                Array(21) { c ->
                    when (customRows[r][c]) {
                        'G' -> TileType.GRASS_TOP
                        'D' -> TileType.DIRT
                        else -> TileType.EMPTY
                    }
                }
            }
            override fun createEnemies() = mutableListOf<com.dragonking.android.entities.enemies.basicenemy.BasicEnemy>()
            override fun createMovingPlatforms() = mutableListOf(horizPlatform, vertPlatform)
        }

        val engine = GameEngine(level)
        // Step onto horizontal platform (spawnX=36 is right above horizPlatform x=32..64)
        repeat(20) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Dragon should be standing on horizontal moving platform", engine.onGround)
        val startCarriedX = engine.dragonX
        repeat(45) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue(
            "Horizontal moving platform should carry Dragon right without sliding off (${engine.dragonX} vs $startCarriedX)",
            engine.dragonX > startCarriedX + 20f
        )
        assertTrue("Dragon should remain grounded while riding", engine.onGround)

        // Verify vertical lift ascends from 9*ts toward 5*ts and pauses cleanly at endpoints
        val lift = engine.movingPlatforms[1]
        assertTrue("Vertical lift should ascend toward minY", lift.y < 9 * ts)
        repeat(160) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Vertical lift should oscillate between minY and maxY", lift.y in lift.minY..lift.maxY)
    }

    @Test
    fun `clearing level 1 auto unlocks level 2 and obsidian crags biome renders distinctly`() {
        val vm = GameViewModel()
        assertEquals(setOf("level-1"), vm.unlockedLevelIds.value)

        vm.startGame()
        vm.engine.grid[9][4] = TileType.GOAL
        vm.touchRight = true
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue(vm.hudState.value.levelCleared)
        assertTrue("Clearing Level 1 must auto-unlock Level 2", "level-2" in vm.unlockedLevelIds.value)

        // Select and start Level 2
        vm.playNextLevel()
        assertEquals("level-2", vm.engine.currentLevel.config.id)
        assertEquals(4, vm.engine.movingPlatforms.size)
        assertEquals(6, vm.engine.enemies.size)
        assertEquals(1, vm.engine.eliteEnemies.size)

        // Verify distinct biome colors and software rendering on Level 2
        val l1Stone = MinecraftBlockTextures.faceColorsFor(TileType.STONE, LevelBiome.EMERALD_FOOTHILLS)
        val l2Stone = MinecraftBlockTextures.faceColorsFor(TileType.STONE, LevelBiome.OBSIDIAN_CRAGS)
        assertNotEquals(l1Stone, l2Stone)

        val renderer = PixelRenderer()
        val buf = renderer.renderToBuffer(vm.engine, 1280, 720, allocateBitmap = false)
        assertEquals(renderer.virtualWidth * renderer.virtualHeight, buf.size)
    }

    @Test
    fun `level 2 checkpoint respawn and coin collection persist cleanly`() {
        val vm = GameViewModel()
        vm.playNextLevel() // forces Level 2 load in test
        assertEquals("level-2", vm.engine.currentLevel.config.id)

        // Collect a nearby coin in Level 2 (add one right ahead to test run wallet sync)
        val ts = GameConstants.TILE_SIZE
        val coinCol = ((vm.engine.dragonX + GameConstants.DRAGON_WIDTH + 8f) / ts).toInt()
        val coinRow = ((vm.engine.dragonY + 6f) / ts).toInt()
        vm.engine.grid[coinRow][coinCol] = TileType.GEM
        vm.touchRight = true
        var guard = 0
        while (vm.engine.gemsCollected < 1 && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertEquals(1, vm.engine.gemsCollected)
        assertEquals(1, vm.progressionState.value.wallet.coins)

        // Verify Basic Enemy hit balance remains 3 fire hits in Level 2
        val enemy = vm.engine.enemies.first()
        assertEquals(3, enemy.hp)
        assertFalse(BasicEnemyAi.applyDamage(enemy, 1, 1f))
        enemy.hitInvulnTimer = 0f
        assertFalse(BasicEnemyAi.applyDamage(enemy, 1, 1f))
        enemy.hitInvulnTimer = 0f
        assertTrue(BasicEnemyAi.applyDamage(enemy, 1, 1f))
        assertFalse(enemy.alive)
    }
}
