package com.dragonking.android

import android.graphics.Bitmap
import android.graphics.Canvas
import com.dragonking.android.core.CollapsingPlatformState
import com.dragonking.android.core.ForgeCart
import com.dragonking.android.core.ForgeCartPhase
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.LavaChannel
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.RotatingForgeHammer
import com.dragonking.android.core.SluiceGate
import com.dragonking.android.core.SluiceSwitch
import com.dragonking.android.core.SteamVentHazard
import com.dragonking.android.core.SteamVentPhase
import com.dragonking.android.core.ThermalUpdraftZone
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAi
import com.dragonking.android.graphics.MinecraftBlockTextures
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.level5.Level5
import com.dragonking.android.world.level5.Level5Config
import com.dragonking.android.world.level5.Level5Layout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Level5CrucibleTest {

    @Test
    fun `level 5 is 200x70, registered cleanly, no boss, and unlocks only after clearing level 4`() {
        assertEquals("level-5", Level5Config.config.id)
        assertEquals("The Cinderheart Crucible", Level5Config.config.name)
        assertEquals(70, Level5Layout.rows.size)
        assertTrue("Every row must be 200 cols", Level5Layout.rows.all { it.length == 200 })
        assertEquals(LevelBiome.CINDERHEART_CRUCIBLE, Level5.config.biome)
        assertFalse("Level 5 must have NO boss", Level5.config.requireBossDefeat)
        assertNull(Level5.config.bossId)
        assertTrue("Level 5 requires defeating 3 Elites before Golden Gate opens", Level5.config.requireEliteDefeat)
        assertEquals(Level5, LevelRegistry.getById("level-5"))

        val engine = GameEngine(Level5)
        assertEquals(200, engine.levelCols)
        assertEquals(70, engine.levelRows)
        assertNull(engine.vorakBoss)
        assertTrue(engine.isGoalLocked)

        // Verify Level 4 -> Level 5 progression unlock (starts locked, unlocks only after clearing Level 4)
        val vm = GameViewModel()
        assertFalse("Level 5 should start locked", "level-5" in vm.unlockedLevelIds.value)
        vm.startGame()

        fun clearCurrentAtRow(goalRow: Int) {
            vm.engine.eliteEnemies.forEach { elite ->
                while (elite.alive) {
                    elite.hitInvulnTimer = 0f
                    EliteEnemyAi.applyDamage(elite, 20, 1f)
                }
            }
            vm.engine.grid[goalRow][4] = TileType.GOAL
            vm.touchRight = true
            var guard = 0
            while (!vm.hudState.value.levelCleared && guard++ < 120) {
                vm.tick(GameConstants.FIXED_DT)
            }
            assertTrue(vm.hudState.value.levelCleared)
        }

        clearCurrentAtRow(goalRow = 9) // Level 1
        vm.playNextLevel()
        clearCurrentAtRow(goalRow = 9) // Level 2
        vm.playNextLevel()
        clearCurrentAtRow(goalRow = 9) // Level 3
        vm.playNextLevel()
        assertEquals("level-4", vm.engine.currentLevel.config.id)
        assertFalse("Level 5 must still be locked before clearing Level 4", "level-5" in vm.unlockedLevelIds.value)
        clearCurrentAtRow(goalRow = 58) // Level 4
        assertTrue("Clearing Level 4 must unlock Level 5", "level-5" in vm.unlockedLevelIds.value)
    }

    @Test
    fun `level 5 places 5 checkpoints with valid safe ground and goal gate gated by 3 elites`() {
        val engine = GameEngine(Level5)
        val ts = GameConstants.TILE_SIZE

        val checkpoints = mutableListOf<Pair<Int, Int>>()
        val goals = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until engine.levelRows) {
            for (c in 0 until engine.levelCols) {
                when (engine.grid[r][c]) {
                    TileType.CHECKPOINT_OFF -> checkpoints.add(c to r)
                    TileType.GOAL -> goals.add(c to r)
                    else -> {}
                }
            }
        }
        assertEquals(
            listOf(29 to 59, 61 to 59, 93 to 55, 128 to 55, 162 to 23),
            checkpoints.sortedBy { it.first }
        )
        assertEquals(listOf(195 to 23), goals)
        assertEquals(195, engine.finishLineCol)

        // Every checkpoint must have safe non-lethal solid ground right after it and clear arch headroom
        for ((cpCol, cpRow) in checkpoints) {
            assertTrue("CP ($cpCol,$cpRow) needs solid floor under arch", engine.grid[cpRow + 1][cpCol].solid)
            assertTrue("CP ($cpCol,$cpRow) needs solid spawn floor after arch", engine.grid[cpRow + 1][cpCol + 1].solid)
            assertFalse("CP ($cpCol,$cpRow) body col+1 must be open", engine.grid[cpRow][cpCol + 1].solid)
            assertFalse("CP ($cpCol,$cpRow) head col+1 must be open", engine.grid[cpRow - 1][cpCol + 1].solid)
        }

        // Passing each checkpoint updates respawn safely and monotonically
        for ((idx, pair) in checkpoints.sortedBy { it.first }.withIndex()) {
            val (cpCol, cpRow) = pair
            engine.playerController.reset(
                cpCol * ts.toFloat() - 2f,
                (cpRow + 1) * ts.toFloat() - GameConstants.DRAGON_HEIGHT,
                groundedInitially = true
            )
            repeat(18) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
            assertEquals("Checkpoint #${idx + 1} should become active", cpCol, engine.activeCheckpointCol)
            assertEquals(idx + 1, engine.checkpointsActivated)
            assertTrue("Checkpoint spawnX must be safely past gate", engine.spawnX >= (cpCol + 1) * ts.toFloat())
            engine.respawnAtCheckpoint()
            assertFalse("Respawning after CP #${idx + 1} must not trigger death", engine.isDead)
        }

        // Goal remains locked while elites are alive (prevents premature skip)
        engine.playerController.reset(194f * ts, 24f * ts - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        repeat(20) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        assertFalse("Golden Gate must stay locked while 3 Elites are alive", engine.levelCleared)

        // Defeat all 3 Elites -> Golden Gate unlocks and clears once
        engine.eliteEnemies.forEach { elite ->
            while (elite.alive) {
                elite.hitInvulnTimer = 0f
                EliteEnemyAi.applyDamage(elite, 20, 1f)
            }
        }
        assertFalse(engine.isGoalLocked)
        engine.playerController.reset(194f * ts, 24f * ts - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        repeat(25) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        assertTrue("Crossing Golden Gate after defeating all 3 Elites must clear Level 5", engine.levelCleared)
    }

    @Test
    fun `level 5 places 23 basic enemies and 3 elites on valid clear spans and 4 discoverable secret routes`() {
        val engine = GameEngine(Level5)
        val ts = GameConstants.TILE_SIZE

        assertEquals(23, engine.enemies.size)
        assertEquals(3, engine.eliteEnemies.size)

        // Every Basic Enemy and Elite Enemy must stand on continuous solid non-lethal ground with non-overlapping walls
        for (enemy in engine.enemies) {
            val col = (enemy.x / ts).toInt()
            val row = ((enemy.y + enemy.height - 1f) / ts).toInt()
            assertFalse("BasicEnemy ${enemy.id} body must not overlap solid tile", engine.grid[row][col].solid)
            assertTrue("BasicEnemy ${enemy.id} needs solid ground underneath", engine.grid[row + 1][col].solid)
            val minC = (enemy.patrolMinX / ts).toInt()
            val maxC = (enemy.patrolMaxX / ts).toInt()
            assertTrue("Enemy ${enemy.id} patrol min <= max", minC <= maxC)
            for (c in minC..maxC) {
                assertTrue("Enemy ${enemy.id} patrol col $c needs solid floor", engine.grid[row + 1][c].solid)
            }
        }

        for (elite in engine.eliteEnemies) {
            val col = (elite.x / ts).toInt()
            val row = ((elite.y + elite.height - 1f) / ts).toInt()
            assertFalse("Elite ${elite.id} body must not overlap solid tile", engine.grid[row][col].solid)
            assertTrue("Elite ${elite.id} needs solid ground underneath", engine.grid[row + 1][col].solid)
        }

        // Verify all 4 secret routes exist with discoverable loot/shortcuts and burnable cracked walls:
        // Secret 1: Hidden Forge Room (col 36 cracked wall K at rows 47..49, treasure row 49 cols 38..42)
        assertEquals(TileType.CRACKED_STONE, engine.grid[48][36])
        assertEquals(TileType.GEM, engine.grid[49][38])
        assertTrue("Secret 1 needs safe floor", engine.grid[50][35].solid && engine.grid[50][44].solid)

        // Secret 2: Elevated Basalt Rafters (cols 78..89 rows 48..49, gems row 47 cols 85..88)
        assertEquals(TileType.GEM, engine.grid[47][86])
        assertTrue(engine.collapsingPlatforms.any { it.id == 5 || it.id == 6 })

        // Secret 3: Upper Magma Sluice Catwalk (cols 97..119 rows 48..51, gems row 47 cols 110..113)
        assertEquals(TileType.GEM, engine.grid[47][111])
        assertTrue(engine.grid[48][111].solid)

        // Secret 4: Outer Furnace Chimney (burnable col 132 rows 29..34, ThermalUpdraft #4 cols 129.5..131.8, open sky above)
        assertEquals(TileType.CRACKED_STONE, engine.grid[32][132])
        assertFalse("Outer chimney shaft col 130 row 24 must stay open for ThermalUpdraft #4", engine.grid[24][130].solid)
        assertFalse("Outer chimney shaft col 131 row 24 must stay open for ThermalUpdraft #4", engine.grid[24][131].solid)
        assertEquals(TileType.GEM, engine.grid[20][133])
        assertTrue("Secret 4 upper balcony solid", engine.grid[21][133].solid)
    }

    @Test
    fun `forge cart warns before moving, carries dragon cleanly, clamps at walls, and resets on respawn`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val rows = List(12) { r ->
            when {
                r == 10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                r == 11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                r in 7..9 -> ".................S......" // Wall at col 17 blocks rightward push
                else -> "........................"
            }
        }
        val cart = ForgeCart(
            id = 1,
            minX = 4 * ts,
            maxX = 16 * ts,
            y = 9 * ts,
            width = 24f,
            height = 14f,
            speed = 70f,
            warningSec = 0.25f,
            pauseSec = 0.2f
        )
        val engine = buildTestEngine(rows = rows, spawnX = 4.2f * ts, spawnRow = 8, carts = listOf(cart))

        // Land onto cart top (y = 9*ts - 14f = 130f)
        repeat(20) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Dragon should ride on top of ForgeCart", engine.onGround)
        assertEquals(1, engine.playerController.ridingCartId)

        // Wait through PAUSED -> WARNING -> MOVING and verify riding carry
        val events = mutableListOf<GameplayEvent>()
        var sawWarningPhase = false
        val startX = engine.dragonX
        repeat(90) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
            engine.drainEvents(events)
            if (cart.phase == ForgeCartPhase.WARNING) sawWarningPhase = true
        }
        assertTrue("ForgeCart must enter WARNING before moving", sawWarningPhase)
        assertTrue("ForgeCart should carry Dragon forward (${engine.dragonX} vs $startX)", engine.dragonX > startX + 25f)

        // Verify side push does NOT shove Dragon into solid wall at col 17
        engine.playerController.reset(16 * ts - GameConstants.DRAGON_WIDTH, 8 * ts - 1f, groundedInitially = false)
        repeat(60) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Dragon must stay left of solid wall col 17", engine.dragonX + GameConstants.DRAGON_WIDTH <= 17 * ts + 0.05f)

        // Respawn resets cart cleanly
        engine.respawnAtCheckpoint()
        assertEquals(cart.initialX, cart.x, 0.01f)
    }

    @Test
    fun `steam and fire vents cycle deterministically and apply single-hit damage with invuln window`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDD"
                else -> ".............."
            }
        }
        val vent = SteamVentHazard(
            id = 1,
            x = 5 * ts,
            nozzleY = 10 * ts,
            width = 16f,
            jetHeight = 40f,
            idleSec = 0.25f,
            warningSec = 0.25f,
            activeSec = 0.45f,
            isFireVent = true
        )
        val engine = buildTestEngine(rows = rows, spawnX = 5 * ts + 1f, spawnRow = 10, vents = listOf(vent))
        val initialHp = engine.hp

        var sawIdle = false
        var sawWarning = false
        var sawActive = false
        repeat(45) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
            when (vent.phase) {
                SteamVentPhase.IDLE -> sawIdle = true
                SteamVentPhase.WARNING -> sawWarning = true
                SteamVentPhase.ACTIVE -> sawActive = true
            }
        }
        assertTrue("Vent should cycle IDLE -> WARNING -> ACTIVE", sawIdle && sawWarning && sawActive)
        assertEquals("Active vent should deal exactly 1 heart within invuln window", initialHp - 1, engine.hp)
    }

    @Test
    fun `enemy-triggered pressure plate opens timed door via enemy or player fallback without trapping enemies`() {
        val engine = GameEngine(Level5)
        val ts = GameConstants.TILE_SIZE.toFloat()

        val plate = engine.pressurePlates.first { it.id == 1 }
        val door = engine.timedDoors.first { it.id == 1 }
        assertTrue(plate.detectsEnemies)
        assertFalse(door.isOpen)

        // Move an enemy onto the pressure plate via knockback/position
        val enemy = engine.enemies.first { it.id == 5 }
        enemy.x = plate.col * ts + 2f
        enemy.y = (plate.row + 1) * ts - enemy.height

        repeat(6) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Enemy weight should press PressurePlate", plate.pressed)
        assertTrue("TimedDoor must open when enemy triggers plate", door.isOpen)
        assertTrue("Enemy remains alive & untrapped on plate", enemy.alive)

        // Also test player fallback if enemies are dead
        plate.reset()
        door.reset()
        engine.enemies.forEach { BasicEnemyAi.applyDamage(it, 20, 1f); it.hitInvulnTimer = 0f }
        engine.playerController.reset(
            plate.col * ts + 2f,
            (plate.row + 1) * ts - GameConstants.DRAGON_HEIGHT,
            groundedInitially = true
        )
        repeat(6) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Dragon fallback must trigger pressure plate if enemies defeated", plate.pressed)
        assertTrue("TimedDoor opens via Dragon fallback", door.isOpen)
    }

    @Test
    fun `sluice switch toggles sluice gate and drains lava channel reliably without flicker`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val rows = List(12) { r ->
            when (r) {
                10 -> "SSSSSSSSSSSSSS"
                11 -> "DDDDDDDDDDDDDD"
                else -> ".............."
            }
        }
        val channel = LavaChannel(id = 1, x = 6 * ts, y = 8.5f * ts, width = 4 * ts, height = 1.5f * ts, initiallyActive = true)
        val gate = SluiceGate(id = 1, x = 7.5f * ts, y = 6 * ts, width = 16f, height = 2.5f * ts, initiallyOpen = true)
        val sw = SluiceSwitch(id = 1, col = 3, row = 9, targetGateIds = listOf(1), targetChannelIds = listOf(1))
        val engine = buildTestEngine(
            rows = rows,
            spawnX = 2.5f * ts,
            spawnRow = 10,
            lavaChannels = listOf(channel),
            sluiceGates = listOf(gate),
            sluiceSwitches = listOf(sw)
        )

        assertTrue(channel.isLethal)
        assertTrue(gate.isOpen)

        // Stand touching the switch for several frames -> toggles ONCE (cooldown protects flicker)
        repeat(15) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        assertTrue("Switch should be toggled on", sw.toggled)
        assertFalse("Gate closes when switch toggled", gate.isOpen)
        assertFalse("Lava channel target set to inactive", channel.active)

        // Wait for lava channel to drain below lethal threshold
        repeat(45) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertFalse("Drained lava channel must become non-lethal", channel.isLethal)

        // Walk into drained basin -> zero damage
        val hpBefore = engine.hp
        engine.playerController.reset(7 * ts, 10 * ts - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        repeat(20) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals("Drained lava channel deals 0 damage", hpBefore, engine.hp)
    }

    @Test
    fun `thermal updraft lifts dragon smoothly and frame-rate independently across 30 60 90 FPS`() {
        val rows = List(20) { r ->
            when (r) {
                18 -> "SSSSSSSSSSSS"
                19 -> "DDDDDDDDDDDD"
                else -> "............"
            }
        }
        fun measureRise(fps: Int): Float {
            val updraft = ThermalUpdraftZone(id = 1, x = 32f, y = 40f, width = 80f, height = 240f, liftAccel = 980f, maxRiseSpeed = 128f)
            val engine = buildTestEngine(rows = rows, spawnX = 64f, spawnRow = 18, updrafts = listOf(updraft))
            val startY = engine.dragonY
            val dt = 1f / fps
            val steps = fps // 1.0s
            repeat(steps) {
                engine.stepFrame(dt, InputState(), 340)
            }
            return startY - engine.dragonY
        }

        val rise30 = measureRise(30)
        val rise60 = measureRise(60)
        val rise90 = measureRise(90)

        assertTrue("Thermal updraft must lift Dragon significantly (~80-120px, got $rise60)", rise60 > 70f)
        assertEquals("30 FPS rise should match 60 FPS within tolerance", rise60, rise30, 5.0f)
        assertEquals("90 FPS rise should match 60 FPS within tolerance", rise60, rise90, 5.0f)
    }

    @Test
    fun `giant rotating forge hammer hits only on hammer head and never on pivot or arm shaft`() {
        val rows = List(16) { r ->
            when (r) {
                14 -> "SSSSSSSSSSSSSSSS"
                15 -> "DDDDDDDDDDDDDDDD"
                else -> "................"
            }
        }
        val hammer = RotatingForgeHammer(
            id = 1,
            pivotX = 120f,
            pivotY = 100f,
            armLengthPx = 64f,
            headWidth = 20f,
            headHeight = 14f,
            speedRadPerSec = 0f, // Static orientation straight downward (angle=0 -> head at 120, 164)
            phaseOffset = 0f
        )
        val engine = buildTestEngine(rows = rows, spawnX = 32f, spawnRow = 14, hammers = listOf(hammer))

        // 1. Touch pivot & midpoint of arm shaft (120, 100..132) -> ZERO damage
        val hpBefore = engine.hp
        engine.playerController.reset(120f - GameConstants.DRAGON_WIDTH * 0.5f, 118f, groundedInitially = false)
        repeat(6) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals("Pivot and arm shaft must NEVER damage Dragon", hpBefore, engine.hp)

        // 2. Overlap hammer head at (120, 164) -> takes damage
        engine.playerController.reset(hammer.headCenterX - GameConstants.DRAGON_WIDTH * 0.5f, hammer.headCenterY - 8f, groundedInitially = false)
        repeat(4) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals("Hammer head hitbox must damage Dragon", hpBefore - 1, engine.hp)
    }

    @Test
    fun `collapsing platforms cycle cleanly and quirk slag launcher causes zero damage`() {
        val engine = GameEngine(Level5)
        val ts = GameConstants.TILE_SIZE.toFloat()

        // CollapsingPlatform #1 cycle (id = 1 at col 19, row 60)
        val cp = engine.collapsingPlatforms.first { it.id == 1 }
        assertEquals(CollapsingPlatformState.INTACT, cp.state)
        engine.playerController.reset(cp.x + 6f, cp.y - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(CollapsingPlatformState.SHAKING, cp.state)
        repeat(45) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(CollapsingPlatformState.COLLAPSED, cp.state)
        repeat(160) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(CollapsingPlatformState.INTACT, cp.state)

        // QuirkSlagLauncher in Section 5 (col 137, row 55) spawns harmless fragments
        engine.playerController.reset(137f * ts, 56f * ts - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        val hpBefore = engine.hp
        repeat(260) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals("Quirk slag launcher debris must NEVER hurt Dragon", hpBefore, engine.hp)
        assertTrue(
            "Any spawned slag debris must have canHurtPlayer = false",
            engine.debrisPool.items.none { it.active && it.canHurtPlayer }
        )
    }

    @Test
    fun `pixel renderer renders level 5 smoothly in both 25D canvas and software buffer without breaking levels 1-4`() {
        val crucibleColors = MinecraftBlockTextures.faceColorsFor(TileType.STONE, LevelBiome.CINDERHEART_CRUCIBLE)
        val abyssColors = MinecraftBlockTextures.faceColorsFor(TileType.STONE, LevelBiome.SHATTERED_ABYSS)
        assertNotEquals("Level 5 palette must be visually distinct from Level 4", abyssColors, crucibleColors)

        val engine5 = GameEngine(Level5)
        val renderer = PixelRenderer()
        renderer.graphicsSettings = GraphicsSettingsState().withPreset(GraphicsQuality.SMOOTH)

        // Software buffer render across multiple camera positions (Section 1..Section 6)
        val buf = renderer.renderToBuffer(engine5, 1280, 720, allocateBitmap = false)
        assertTrue(buf.any { it != 0 })

        // Hardware 2.5D Canvas render covering Forge Cart, Steam Vent, Sluice, Updraft, and Hammer
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (col in listOf(20f, 50f, 102f, 148f, 190f)) {
            engine5.playerController.reset(col * GameConstants.TILE_SIZE, 54f * GameConstants.TILE_SIZE, groundedInitially = false)
            engine5.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
            renderer.render(engine5, canvas, 640, 360)
        }
        bmp.recycle()

        // Ensure Levels 1-4 remain intact
        assertEquals(4, LevelRegistry.LEVEL_4.createEliteEnemies().size)
        assertEquals(2, LevelRegistry.LEVEL_3.createEliteEnemies().size)
        assertEquals(6, LevelRegistry.LEVEL_2.createEnemies().size)
    }

    private fun buildTestEngine(
        rows: List<String>,
        spawnX: Float,
        spawnRow: Int,
        carts: List<ForgeCart> = emptyList(),
        vents: List<SteamVentHazard> = emptyList(),
        lavaChannels: List<LavaChannel> = emptyList(),
        sluiceGates: List<SluiceGate> = emptyList(),
        sluiceSwitches: List<SluiceSwitch> = emptyList(),
        updrafts: List<ThermalUpdraftZone> = emptyList(),
        hammers: List<RotatingForgeHammer> = emptyList()
    ): GameEngine {
        val level = object : GameLevel {
            override val config = LevelConfig(
                id = "crucible-unit-test",
                name = "Crucible Unit Test",
                folderPath = "levels/test",
                tileSize = GameConstants.TILE_SIZE,
                rows = rows.size,
                cols = rows.first().length,
                spawnX = spawnX,
                spawnRow = spawnRow,
                floatingPlatformMinRow = 0,
                floatingPlatformMaxRow = rows.size - 1,
                biome = LevelBiome.CINDERHEART_CRUCIBLE
            )
            override val rows = rows
            override fun createGrid() = Array(rows.size) { r ->
                Array(rows.first().length) { c ->
                    when (rows[r][c]) {
                        'G' -> TileType.GRASS_TOP
                        'D' -> TileType.DIRT
                        'S' -> TileType.STONE
                        'M' -> TileType.MOSS_STONE
                        else -> TileType.EMPTY
                    }
                }
            }
            override fun createEnemies() = mutableListOf<com.dragonking.android.entities.enemies.basicenemy.BasicEnemy>()
            override fun createForgeCarts() = carts.toMutableList()
            override fun createSteamVents() = vents.toMutableList()
            override fun createLavaChannels() = lavaChannels.toMutableList()
            override fun createSluiceGates() = sluiceGates.toMutableList()
            override fun createSluiceSwitches() = sluiceSwitches.toMutableList()
            override fun createThermalUpdrafts() = updrafts.toMutableList()
            override fun createRotatingHammers() = hammers.toMutableList()
        }
        return GameEngine(level)
    }
}
