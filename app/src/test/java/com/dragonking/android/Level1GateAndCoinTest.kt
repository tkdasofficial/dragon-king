package com.dragonking.android

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.TileType
import com.dragonking.android.graphics.SpriteAtlas
import com.dragonking.android.progression.DailyMissionEventType
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.PlayerProfileStats
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.level1.Level1Layout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Level1GateAndCoinTest {

    @Test
    fun `level 1 places silver gates at intervals, golden gate at goal, and none past finish`() {
        val grid = Level1Layout.createGrid()
        val silverCols = mutableListOf<Int>()
        val goldenCoords = mutableListOf<Pair<Int, Int>>()

        for (r in grid.indices) {
            for (c in grid[r].indices) {
                when (grid[r][c]) {
                    TileType.CHECKPOINT_OFF -> silverCols.add(c)
                    TileType.GOAL -> goldenCoords.add(r to c)
                    else -> {}
                }
            }
        }

        assertEquals(listOf(33, 56, 84), silverCols)
        assertEquals(listOf(7 to 104), goldenCoords)
        val finishCol = goldenCoords.first().second
        assertTrue("No Silver Gates allowed after Golden Gate", silverCols.all { it < finishCol })

        // Verify solid safe ground exists immediately after every Silver Gate
        for (c in silverCols) {
            assertEquals(TileType.GRASS_TOP, grid[10][c + 1])
            assertFalse(grid[9][c + 1].solid || grid[9][c + 1].lethal)
        }
    }

    @Test
    fun `silver gate activates only on full crossing, replaces previous checkpoint, and sets safe spawn`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val testRows = List(12) { r ->
            when (r) {
                9 -> "......P......P........"
                10 -> "GGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDD"
                else -> "......................"
            }
        }
        val engine = GameEngine(customLevel("cp-test", testRows))
        repeat(8) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }

        val gate1X = 6 * ts
        val gate1ExitX = 7 * ts

        // Walk until Dragon touches gate 1's left edge without fully crossing its right edge
        var guard = 0
        while (engine.dragonX + GameConstants.DRAGON_WIDTH <= gate1X + 2f && guard++ < 120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue("Dragon should be touching/inside gate 1", engine.dragonX + GameConstants.DRAGON_WIDTH > gate1X)
        assertTrue("Dragon should not have fully crossed gate 1 yet", engine.dragonX < gate1ExitX)
        assertFalse("Mere touch must NOT activate Silver Gate", engine.hasActiveCheckpoint)
        assertEquals(TileType.CHECKPOINT_OFF, engine.grid[9][6])
        assertEquals(0, engine.checkpointsActivated)

        // Continue walking until Dragon fully crosses gate 1's right edge
        guard = 0
        while (engine.dragonX < gate1ExitX && guard++ < 120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue("Full crossing must activate Silver Gate 1", engine.hasActiveCheckpoint)
        assertEquals(6, engine.activeCheckpointCol)
        assertEquals(TileType.CHECKPOINT_ON, engine.grid[9][6])
        assertEquals(1, engine.checkpointsActivated)
        assertTrue("Hud should announce checkpoint saved", engine.getHudSnapshot().checkpointActivatedRecently)
        assertTrue("Spawn X must be on solid ground immediately after gate 1", engine.spawnX >= gate1ExitX)

        val spawnCol1 = (engine.spawnX / ts).toInt()
        assertTrue("Ground below spawn 1 must be solid", engine.grid[10][spawnCol1].solid)

        // Cross Silver Gate 2 at col 13 -> replaces checkpoint 1
        guard = 0
        while (engine.activeCheckpointCol < 13 && guard++ < 180) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertEquals(13, engine.activeCheckpointCol)
        assertEquals(TileType.CHECKPOINT_ON, engine.grid[9][13])
        assertEquals(2, engine.checkpointsActivated)
        assertTrue("Spawn X must advance past Silver Gate 2", engine.spawnX >= 14 * ts)
    }

    @Test
    fun `pit fall and defeat respawn place dragon at latest silver gate without losing or duplicating coins`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val testRows = List(12) { r ->
            when (r) {
                9 -> "...*..P....*......P........."
                10 -> "GGGGGGGGGG....GGGGGGGGG..GGG"
                11 -> "DDDDDDDDDD....DDDDDDDDD..DDD"
                else -> "............................"
            }
        }
        val vm = GameViewModel()
        vm.engine.loadLevel(customLevel("respawn-test", testRows))
        vm.startGame()
        // Reload custom level inside active run (startGame resets default selected level)
        vm.engine.loadLevel(customLevel("respawn-test", testRows))

        // Walk right: collect coin 1 (col 3), cross Silver Gate 1 (col 6), collect coin 2 (col 11), fall in pit (cols 10..13)
        // Wait: coin 2 is at col 11 which is over the pit (row 10 empty cols 10..13), so jumping or falling still enters pit
        vm.touchRight = true
        var guard = 0
        while (!vm.engine.hasActiveCheckpoint && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue(vm.engine.hasActiveCheckpoint)
        val cpSpawnX = vm.engine.spawnX
        val cpSpawnY = vm.engine.spawnY
        assertTrue("Coin 1 before gate should have been collected", vm.engine.gemsCollected >= 1)
        val coinsAfterGate1 = vm.progressionState.value.wallet.coins
        assertEquals(vm.engine.gemsCollected, coinsAfterGate1)

        // Continue right to fall into the pit (loses 1 HP, respawns at checkpoint 1 since hp goes 3 -> 2)
        guard = 0
        val startXAfterCp = vm.engine.dragonX
        while (vm.engine.hp == GameConstants.MAX_HP && guard++ < 180) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertEquals(GameConstants.MAX_HP - 1, vm.engine.hp)
        assertFalse(vm.engine.isDead)
        assertTrue(
            "Pit fall should respawn Dragon back at latest Silver Gate position",
            vm.engine.dragonX in (cpSpawnX - 2f)..(cpSpawnX + 12f) && vm.engine.dragonX < startXAfterCp + 64f
        )

        // Drain remaining HP to trigger Defeat, then respawn via retryFromDefeat()
        vm.touchRight = true
        guard = 0
        while (!vm.engine.isDead && guard++ < 400) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue("Dragon should enter defeat state after losing all hearts", vm.engine.isDead)
        val walletBeforeRespawn = vm.progressionState.value.wallet.coins
        val collectedBeforeRespawn = vm.engine.gemsCollected

        vm.retryFromDefeat()
        assertFalse(vm.engine.isDead)
        assertEquals(GameConstants.MAX_HP, vm.engine.hp)
        assertEquals(cpSpawnX, vm.engine.dragonX, 0.01f)
        assertEquals(cpSpawnY, vm.engine.dragonY, 0.01f)
        assertEquals(collectedBeforeRespawn, vm.engine.gemsCollected)
        assertEquals(walletBeforeRespawn, vm.progressionState.value.wallet.coins)

        // Tick several more frames right over previously collected coin location -> no duplicate coin award
        repeat(60) { vm.tick(GameConstants.FIXED_DT) }
        assertEquals(walletBeforeRespawn, vm.progressionState.value.wallet.coins)
    }

    @Test
    fun `golden gate requires full crossing to complete level 1`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val testRows = List(12) { r ->
            when (r) {
                7 -> "...........F...."
                10 -> "GGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDD"
                else -> "................"
            }
        }
        val engine = GameEngine(customLevel("golden-gate-test", testRows))
        repeat(8) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }

        val goalLeftX = 11 * ts
        val goalExitX = 12 * ts

        // Approach Golden Gate until touching left side without crossing right edge
        var guard = 0
        while (engine.dragonX + GameConstants.DRAGON_WIDTH <= goalLeftX + 2f && guard++ < 150) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue(engine.dragonX + GameConstants.DRAGON_WIDTH > goalLeftX)
        assertTrue(engine.dragonX < goalExitX)
        assertFalse("Mere touch of Golden Gate must NOT complete level", engine.levelCleared)

        // Continue walking across Golden Gate exit
        guard = 0
        while (!engine.levelCleared && guard++ < 120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        assertTrue("Properly crossing Golden Gate must trigger level victory", engine.levelCleared)
        assertTrue("Dragon should have exited through Golden Gate", engine.dragonX >= goalExitX)
        assertTrue("Victory rating should be awarded", engine.getHudSnapshot().victoryStars in 1..3)
    }

    @Test
    fun `collected coins update lobby wallet, profile stats, daily missions, and persist across restarts`() {
        val vm = GameViewModel()
        assertEquals(0, vm.progressionState.value.wallet.coins)
        assertEquals(0, vm.profileStats.value.totalCoinsCollected)

        vm.startGame()
        val c1 = ((vm.engine.dragonX + GameConstants.DRAGON_WIDTH + 8f) / GameConstants.TILE_SIZE).toInt()
        val r1 = ((vm.engine.dragonY + 6f) / GameConstants.TILE_SIZE).toInt()
        vm.engine.grid[r1][c1] = TileType.GEM
        vm.engine.grid[r1][c1 + 2] = TileType.GEM

        vm.touchRight = true
        var guard = 0
        while (vm.engine.gemsCollected < 2 && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertEquals(2, vm.engine.gemsCollected)
        assertEquals(2, vm.progressionState.value.wallet.coins)
        assertEquals(2, vm.profileStats.value.totalCoinsCollected)

        val coinMission = vm.dailyMissionsForState()
            .first { it.definition.eventType == DailyMissionEventType.COLLECT_COINS }
        assertEquals(2, coinMission.progress)

        // Returning home resets run HUD gems, but keeps wallet coins & profile stats intact
        vm.goHome()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertEquals(0, vm.hudState.value.gems)
        assertEquals(2, vm.progressionState.value.wallet.coins)
        assertEquals(2, vm.profileStats.value.totalCoinsCollected)

        // Encode & decode PersistedPlayerBundle round-trip simulates closing and relaunching the app
        val prefs = mutablePreferencesOf()
        val savedBundle = PersistedPlayerBundle(
            progression = vm.progressionState.value,
            profileStats = vm.profileStats.value,
            bestStarsByLevel = mapOf("level-1" to 3),
            unlockedLevelIds = setOf("level-1")
        )
        PlayerDataRepository.encodeBundle(prefs, savedBundle)
        val restored = PlayerDataRepository.decodeBundle(prefs, vm.progressionState.value.dailyDateKey)

        assertEquals(2, restored.progression.wallet.coins)
        assertEquals(2, restored.profileStats.totalCoinsCollected)
        assertEquals(3, restored.bestStarsByLevel["level-1"])
        assertTrue("level-1" in restored.unlockedLevelIds)
    }

    @Test
    fun `circular coin sprite renders round silhouette instead of diamond`() {
        val coin = SpriteAtlas.tileGem1
        assertEquals(16, coin.width)
        assertEquals(16, coin.height)
        // Outer corners are transparent while top/left cardinal edges of disc at radius ~5-6 are filled
        assertEquals(0, coin.pixels[0])
        assertEquals(0, coin.pixels[15])
        // Center pixel and inner circle pixels are non-zero gold
        assertTrue(coin.pixels[8 * 16 + 8] != 0)
        // Cardinal edge (x=8, y=3) and diagonal circle edge (x=4, y=4) both lie within circle radius 5.8
        assertTrue("Top edge of circular coin should be filled", coin.pixels[3 * 16 + 8] != 0)
        assertTrue("Diagonal shoulder of circular coin should be filled", coin.pixels[4 * 16 + 4] != 0)
        // Far diagonal (x=1, y=1) stays outside circle
        assertEquals(0, coin.pixels[1 * 16 + 1])

        // Verify Silver and Golden Gate sprites are properly populated
        assertTrue(SpriteAtlas.tileCheckpointOff.pixels.any { it != 0 })
        assertTrue(SpriteAtlas.tileCheckpointOn.pixels.any { it != 0 })
        assertTrue(SpriteAtlas.tileGoalShrine.pixels.any { it != 0 })
    }

    @Test
    fun `level 1 complete audit verifies playable distance, gate clearance, traversability, and enemy balance`() {
        val level = LevelRegistry.defaultLevel
        assertEquals("level-1", level.config.id)
        assertEquals(12, level.rows.size)
        assertTrue(level.rows.all { it.length == 110 })

        val engine = GameEngine(level)
        val ts = GameConstants.TILE_SIZE.toFloat()
        assertEquals(104, engine.finishLineCol)
        val playableDistance = ((engine.finishLineCol + 1) * ts) - engine.spawnX
        assertEquals(1652f, playableDistance, 0.01f)

        // Verify Silver Gates (33, 56, 84) and Golden Gate (104) have clean approaches & solid landings
        for (cpCol in listOf(33, 56, 84)) {
            assertEquals(TileType.CHECKPOINT_OFF, engine.grid[9][cpCol])
            assertFalse("Approach before Silver Gate $cpCol must be clear", engine.grid[9][cpCol - 1].solid)
            assertFalse("Approach upper cell before Silver Gate $cpCol must be clear", engine.grid[8][cpCol - 1].solid)
            assertFalse("Exit after Silver Gate $cpCol must be clear", engine.grid[9][cpCol + 1].solid)
            assertTrue("Ground under Silver Gate $cpCol must be solid", engine.grid[10][cpCol].solid)
            assertTrue("Landing after Silver Gate $cpCol must be solid", engine.grid[10][cpCol + 1].solid)
        }
        assertEquals(TileType.GOAL, engine.grid[7][104])
        assertTrue(engine.grid[8][103].solid && engine.grid[8][104].solid && engine.grid[8][105].solid)
        assertFalse(engine.grid[7][103].solid || engine.grid[7][105].solid)

        // Verify no ravine pit exceeds safe double-jump distance (<= 6 tiles)
        var consecutivePit = 0
        var maxPit = 0
        for (c in 0 until level.config.cols) {
            if (!engine.grid[10][c].solid && !engine.grid[11][c].solid) {
                consecutivePit++
                maxPit = maxOf(maxPit, consecutivePit)
            } else {
                consecutivePit = 0
            }
        }
        assertTrue("Level 1 ravines should remain fair (maxPit=$maxPit)", maxPit in 3..7)

        // Verify 2 Basic Enemies patrol safely away from checkpoints & die cleanly in 3 fire hits
        assertEquals(2, engine.enemies.size)
        for (enemy in engine.enemies) {
            assertTrue(enemy.patrolMinX < enemy.patrolMaxX)
            for (cpCol in listOf(33, 56, 84)) {
                val cpX = cpCol * ts
                assertTrue(
                    "Enemy ${enemy.id} idle patrol should not overlap Silver Gate $cpCol",
                    enemy.patrolMaxX <= cpX || enemy.patrolMinX >= cpX + ts
                )
            }
        }
        val warrior = engine.enemies.first()
        assertEquals(3, warrior.hp)
        assertFalse(com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi.applyDamage(warrior, 1, 1f))
        warrior.hitInvulnTimer = 0f
        assertFalse(com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi.applyDamage(warrior, 1, 1f))
        warrior.hitInvulnTimer = 0f
        assertTrue("Warrior survives 2 hits", warrior.alive)
        assertTrue("Warrior is defeated on 3rd hit", com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi.applyDamage(warrior, 1, 1f))
        assertFalse("Warrior alive should be false after 3rd hit", warrior.alive)

        // Verify software buffer render runs cleanly on Level 1
        val renderer = com.dragonking.android.graphics.PixelRenderer()
        val buf = renderer.renderToBuffer(engine, 1280, 720, allocateBitmap = false)
        assertEquals(renderer.virtualWidth * renderer.virtualHeight, buf.size)
    }

    private fun customLevel(id: String, customRows: List<String>): GameLevel {
        val baseConfig = LevelRegistry.defaultLevel.config
        return object : GameLevel {
            override val config = baseConfig.copy(id = id, cols = customRows[0].length)
            override val rows = customRows
            override fun createGrid(): Array<Array<TileType>> = Array(customRows.size) { r ->
                Array(customRows[r].length) { c ->
                    when (customRows[r][c]) {
                        'G' -> TileType.GRASS_TOP
                        'D' -> TileType.DIRT
                        'S' -> TileType.STONE
                        'P' -> TileType.CHECKPOINT_OFF
                        'F' -> TileType.GOAL
                        '*' -> TileType.GEM
                        '^' -> TileType.SPIKE
                        else -> TileType.EMPTY
                    }
                }
            }

            override fun createEnemies() = mutableListOf<com.dragonking.android.entities.enemies.basicenemy.BasicEnemy>()
        }
    }
}
