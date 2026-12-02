package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.entities.bosses.vorak.VorakBossState
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAi
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAiState
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyClips
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyColors
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyLifecycleState
import com.dragonking.android.entities.enemies.eliteenemy.EliteSwordSocket
import com.dragonking.android.entities.enemies.eliteenemy.VoxelEliteEnemyRasterizer
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.level1.Level1
import com.dragonking.android.world.level2.Level2
import com.dragonking.android.world.level3.Level3
import com.dragonking.android.world.level4.Level4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Comprehensive verification of the dedicated EliteEnemy runtime system,
 * 3D red-black blocky voxel visual appearance, 3× HP & 2× damage combat multipliers,
 * Level 1–4 encounter counts, Level 4 4-Elite group combat separation,
 * and VORAK disconnection from Level 4 without deleting VORAK.
 */
class EliteEnemyTest {

    private fun makeEliteArenaLevel(
        rows: List<String>,
        elites: List<EliteEnemy>,
        spawnCol: Int = 2
    ): GameLevel {
        val baseConfig = LevelRegistry.defaultLevel.config
        return object : GameLevel {
            override val config = baseConfig.copy(
                id = "elite-test-arena",
                cols = rows.first().length,
                rows = rows.size,
                spawnX = spawnCol * GameConstants.TILE_SIZE.toFloat(),
                spawnRow = 10,
                requireEliteDefeat = true
            )
            override val rows = rows
            override fun createGrid(): Array<Array<TileType>> = Array(rows.size) { r ->
                Array(rows[r].length) { c ->
                    when (rows[r][c]) {
                        'G' -> TileType.GRASS_TOP
                        'D' -> TileType.DIRT
                        'S' -> TileType.STONE
                        'F' -> TileType.GOAL
                        else -> TileType.EMPTY
                    }
                }
            }

            override fun createEnemies(): MutableList<BasicEnemy> = mutableListOf()
            override fun createEliteEnemies(): MutableList<EliteEnemy> = elites.toMutableList()
        }
    }

    @Test
    fun `elite enemy combat stats are exactly 3x Basic Enemy HP and 2x Basic Enemy Attack Damage`() {
        assertEquals(3, BasicEnemy.MAX_HP)
        assertEquals(BasicEnemy.MAX_HP * 3, EliteEnemy.MAX_HP)
        assertEquals(9, EliteEnemy.MAX_HP)
        assertEquals(2, EliteEnemy.ATTACK_DAMAGE)

        val defaultConfig = EliteEnemyConfig.defaultElite()
        assertEquals(9, defaultConfig.maxHp)
        assertEquals(2, defaultConfig.attackDamage)

        // Verify direct AI damage takes exactly 9 non-guarded 1-damage hits to kill permanently
        val elite = EliteEnemy(
            id = 999,
            x = 80f,
            y = 136f,
            startX = 80f,
            patrolMinX = 48f,
            patrolMaxX = 128f
        )
        assertEquals(9, elite.hp)
        for (hit in 1..8) {
            elite.hitInvulnTimer = 0f
            elite.aiState = EliteEnemyAiState.CHASE
            assertFalse("Hit $hit of 9 must not kill Elite", EliteEnemyAi.applyDamage(elite, 1, 1f))
            assertEquals(9 - hit, elite.hp)
            assertTrue(elite.alive)
        }
        elite.hitInvulnTimer = 0f
        elite.aiState = EliteEnemyAiState.CHASE
        assertTrue("9th hit must kill Elite Enemy", EliteEnemyAi.applyDamage(elite, 1, 1f))
        assertEquals(0, elite.hp)
        assertTrue(elite.isPermanentlyDead)
        assertEquals(EliteEnemyLifecycleState.DYING, elite.lifecycleState)
    }

    @Test
    fun `elite enemy deals 2 damage per melee slash in live GameEngine combat`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val elite = EliteEnemy(
            id = 50,
            x = 5f * ts,
            y = 10f * ts - EliteEnemy.HEIGHT,
            startX = 5f * ts,
            patrolMinX = 2f * ts,
            patrolMaxX = 8f * ts,
            facingRight = false
        )
        val engine = GameEngine(makeEliteArenaLevel(rows, listOf(elite), spawnCol = 4))
        assertEquals(3, engine.hp)

        var firstHitObserved = false
        var guard = 0
        while (!firstHitObserved && guard++ < 400) {
            val moveRight = engine.dragonX < elite.x - 16f
            val moveLeft = engine.dragonX > elite.x + 16f
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(moveLeft = moveLeft, moveRight = moveRight),
                virtualWidth = 340
            )
            if (engine.hp < 3) {
                firstHitObserved = true
            }
        }
        assertTrue("Elite Enemy must strike Dragon in melee", firstHitObserved)
        assertEquals("Elite Enemy slash must deal 2 damage (3 HP -> 1 HP)", 1, engine.hp)
        assertFalse("Dragon should survive the first 2-damage hit from full 3 HP", engine.isDead)
    }

    @Test
    fun `elite enemy 3d voxel rasterizer renders all 15 clips in deep red and black blocky geometry`() {
        assertEquals(15, EliteEnemyClips.ALL.size)
        val rasterizer = VoxelEliteEnemyRasterizer()

        for (clip in EliteEnemyClips.ALL) {
            val pose = EliteEnemyClips.BASE_POSE.copy()
            EliteEnemyClips.sampleClipInto(clip, clip.duration * 0.55f, pose)
            val pixels = rasterizer.rasterizeToScratch(pose, facingRight = true)
            val opaqueCount = pixels.count { it != 0 }
            assertTrue("Clip ${clip.id} must rasterize full 3D blocky silhouette ($opaqueCount)", opaqueCount > 90)
        }

        // Death animation drops greatsword to GROUND socket
        val deathPose = EliteEnemyClips.BASE_POSE.copy()
        EliteEnemyClips.sampleClipInto(EliteEnemyClips.DEATH, EliteEnemyClips.DEATH.duration, deathPose)
        assertEquals(EliteSwordSocket.GROUND, deathPose.socket)

        // High-res pose inspection: verify dominant deep-red and black pixels are rendered
        val combatPose = EliteEnemyClips.COMBAT_POSE.copy()
        val hiPixels = rasterizer.rasterizeHighRes(combatPose, facingRight = false)
        val nonZero = hiPixels.filter { it != 0 }
        assertTrue("High-res Elite raster should contain >1800 pixels (was ${nonZero.size})", nonZero.size > 1800)

        var redDominantCount = 0
        var darkBlackArmorCount = 0
        for (argb in nonZero) {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (r > g + 35 && r > b + 30) redDominantCount++
            if (r < 60 && g < 60 && b < 70) darkBlackArmorCount++
        }
        assertTrue("Elite Enemy must feature prominent deep-red armor pixels ($redDominantCount)", redDominantCount > 200)
        assertTrue("Elite Enemy must feature prominent obsidian-black armor pixels ($darkBlackArmorCount)", darkBlackArmorCount > 400)
        assertTrue(EliteEnemyColors.DEEP_CRIMSON != 0 && EliteEnemyColors.OBSIDIAN_BLACK != 0)

        // Verify PixelRenderer renders Level 4 Elite Enemies in software buffer cleanly
        val l4Engine = GameEngine(Level4)
        val firstElite = l4Engine.eliteEnemies.first()
        l4Engine.playerController.respawnAt(firstElite.x - 40f, firstElite.y)
        l4Engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 340, virtualHeight = 192)
        val renderer = PixelRenderer()
        val buf = renderer.renderToBuffer(l4Engine, 1280, 720, allocateBitmap = false)
        assertTrue("Software renderer buffer must render Level 4 Elite encounter", buf.any { it != 0 })
    }

    @Test
    fun `levels 1 to 4 have exact BasicEnemy, EliteEnemy, and VORAK configurations`() {
        // Level 1: Unchanged (2 Basic Enemies, 0 Elite Enemies, no VORAK)
        val e1 = GameEngine(Level1)
        assertEquals(2, e1.enemies.size)
        assertEquals(0, e1.eliteEnemies.size)
        assertNull(e1.vorakBoss)

        // Level 2: 6 Basic Enemies, 1 Elite Enemy, no VORAK, dimensions 12 x 143 preserved
        val e2 = GameEngine(Level2)
        assertEquals(12, Level2.rows.size)
        assertEquals(143, Level2.rows.first().length)
        assertEquals(6, e2.enemies.size)
        assertEquals(1, e2.eliteEnemies.size)
        assertEquals(9, e2.eliteEnemies.first().maxHp)
        assertEquals(2, e2.eliteEnemies.first().config.attackDamage)
        assertNull(e2.vorakBoss)

        // Level 3: 6 Basic Enemies, 2 Elite Enemies, no VORAK, dimensions 12 x 160 preserved
        val e3 = GameEngine(Level3)
        assertEquals(12, Level3.rows.size)
        assertEquals(160, Level3.rows.first().length)
        assertEquals(6, e3.enemies.size)
        assertTrue("Level 3 BasicEnemies must have isElite = false", e3.enemies.none { it.isElite })
        assertEquals(2, e3.eliteEnemies.size)
        assertTrue(e3.eliteEnemies.all { it.maxHp == 9 && it.config.attackDamage == 2 })
        assertNull(e3.vorakBoss)
        assertTrue(e3.isGoalLocked)

        // Level 4: 4 Basic Enemies, 4 Elite Enemies, VORAK disconnected, dimensions 62 x 170 preserved
        val e4 = GameEngine(Level4)
        assertEquals(62, Level4.rows.size)
        assertEquals(170, Level4.rows.first().length)
        assertEquals(4, e4.enemies.size)
        assertEquals(4, e4.eliteEnemies.size)
        assertTrue(e4.eliteEnemies.all { it.maxHp == 9 && it.config.attackDamage == 2 })
        assertNull("Level 4 must NOT spawn VORAK", e4.vorakBoss)
        assertFalse("Level 4 config requireBossDefeat must be false", Level4.config.requireBossDefeat)
        assertNull("Level 4 config bossId must be null", Level4.config.bossId)
        assertTrue("Level 4 config requireEliteDefeat must be true", Level4.config.requireEliteDefeat)
        assertTrue(e4.isGoalLocked)

        // Verify HUD snapshots expose group Elite stats
        val hud2 = e2.getHudSnapshot()
        assertTrue(hud2.eliteActive)
        assertEquals(1, hud2.eliteRemainingCount)
        assertEquals(9, hud2.eliteMaxHp)

        val hud3 = e3.getHudSnapshot()
        assertTrue(hud3.eliteActive)
        assertEquals(2, hud3.eliteRemainingCount)
        assertEquals(18, hud3.eliteMaxHp)

        val hud4 = e4.getHudSnapshot()
        assertTrue(hud4.eliteActive)
        assertFalse(hud4.bossActive)
        assertEquals(4, hud4.eliteRemainingCount)
        assertEquals(4, hud4.eliteTotalCount)
        assertEquals(36, hud4.eliteHp)
        assertEquals(36, hud4.eliteMaxHp)
    }

    @Test
    fun `level 4 four elite enemies fight simultaneously with independent AI and non-overlapping spacing`() {
        val engine = GameEngine(Level4)
        val ts = GameConstants.TILE_SIZE.toFloat()
        assertEquals(4, engine.eliteEnemies.size)

        // Break the two Abyssal Crystal barriers in Zone 4 so all 4 Elites can converge into an open group brawl
        for (obj in engine.destructibles) {
            obj.applyDamage(100f, force = 10f, shakeStrength = 0f)
        }

        // Place Dragon in the center of Zone 4 arena (col 141, row 29)
        engine.playerController.respawnAt(141f * ts, 29f * ts - 2f)

        repeat(240) { step ->
            if (engine.isDead) {
                // Keep Dragon alive on arena floor to observe sustained 4-Elite group combat behavior
                engine.respawnAtCheckpoint()
                engine.playerController.respawnAt(141f * ts, 29f * ts - 2f)
            }
            val moveLeft = (step / 45) % 2 == 1
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(moveLeft = moveLeft, moveRight = !moveLeft),
                virtualWidth = 340,
                virtualHeight = 192
            )

            // Every pair of living Elites must stay separated (never stack on the same pixels)
            val alive = engine.eliteEnemies.filter { !it.isPermanentlyDead }
            for (i in alive.indices) {
                for (j in i + 1 until alive.size) {
                    val a = alive[i]
                    val b = alive[j]
                    val centerDist = abs((a.x + a.width * 0.5f) - (b.x + b.width * 0.5f))
                    assertTrue(
                        "Level 4 Elites ${a.id} & ${b.id} overlapped at step $step (dist=$centerDist)",
                        centerDist >= EliteEnemy.WIDTH - 0.5f
                    )
                }
            }
        }

        // Verify multiple Elites actively engaged (not frozen) and all 4 remain valid entities on row 30 floor
        assertEquals(4, engine.eliteEnemies.size)
        val engagedCount = engine.eliteEnemies.count { it.hasDrawnSword || it.x != it.startX }
        assertTrue("Elites in Zone 4 must actively engage Dragon ($engagedCount/4 moved or drew greatsword)", engagedCount >= 2)
    }

    @Test
    fun `vorak boss remains intact in registry and functional on custom boss level`() {
        assertNotNull(BossRegistry.getById("VORAK"))
        val customRows = List(14) { r ->
            when (r) {
                11 -> "S".repeat(60)
                12 -> "D".repeat(60)
                13 -> "D".repeat(60)
                else -> ".".repeat(60)
            }
        }
        val customBossLevel = BlueprintGameLevel(
            LevelBlueprint(
                config = LevelRegistry.defaultLevel.config.copy(
                    id = "vorak-preserved-check",
                    cols = 60,
                    rows = 14,
                    spawnX = 48f,
                    spawnRow = 11,
                    bossId = BossRegistry.VORAK.id,
                    bossSpawnCol = 42f,
                    bossSpawnRow = 10f,
                    bossTriggerCol = 28f,
                    bossArenaMinCol = 20f,
                    bossArenaMaxCol = 55f,
                    bossPursuitMinCol = 20f,
                    requireBossDefeat = true
                ),
                rows = customRows,
                enemySpawns = emptyList()
            )
        )
        val engine = GameEngine(customBossLevel)
        assertNotNull("VORAK must remain fully functional for future boss levels", engine.vorakBoss)
        assertEquals(VorakBossState.DORMANT, engine.vorakBoss?.state)
    }
}
