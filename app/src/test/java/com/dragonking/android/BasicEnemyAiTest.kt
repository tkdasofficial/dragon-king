package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyClips
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyColors
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyVisibility
import com.dragonking.android.entities.enemies.basicenemy.SwordSocket
import com.dragonking.android.entities.enemies.basicenemy.VoxelBasicEnemyRasterizer
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verification of the preserved Basic Enemy character model, all 15 animations,
 * 3D voxel software rendering, mutual visibility, and platform-aware AI combat logic.
 */
class BasicEnemyAiTest {

    private fun makeFlatArenaLevel(
        rows: List<String>,
        enemyCol: Int,
        enemyMinCol: Int,
        enemyMaxCol: Int,
        spawnCol: Int = 2
    ): GameLevel {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return object : GameLevel {
            override val config = LevelConfig(
                id = "test-arena",
                name = "Test Arena",
                cols = rows.first().length,
                rows = rows.size,
                spawnX = spawnCol * ts,
                spawnRow = 10
            )
            override val rows = rows
            override fun createGrid(): Array<Array<TileType>> = Array(rows.size) { r ->
                Array(rows[r].length) { c ->
                    when (rows[r][c]) {
                        'G' -> TileType.GRASS_TOP
                        'D' -> TileType.DIRT
                        'S' -> TileType.STONE
                        '^' -> TileType.SPIKE
                        else -> TileType.EMPTY
                    }
                }
            }

            override fun createEnemies(): MutableList<BasicEnemy> = mutableListOf(
                BasicEnemy(
                    id = 1,
                    x = enemyCol * ts,
                    y = 10 * ts - BasicEnemy.HEIGHT,
                    startX = enemyCol * ts,
                    patrolMinX = enemyMinCol * ts,
                    patrolMaxX = enemyMaxCol * ts,
                    facingRight = false
                )
            )
        }
    }

    private fun parseGrid(rows: List<String>): Array<Array<TileType>> = Array(rows.size) { r ->
        Array(rows[r].length) { c ->
            when (rows[r][c]) {
                'G' -> TileType.GRASS_TOP
                'D' -> TileType.DIRT
                'S' -> TileType.STONE
                '^' -> TileType.SPIKE
                else -> TileType.EMPTY
            }
        }
    }

    private fun makeEnemy(
        col: Int,
        minCol: Int,
        maxCol: Int,
        floorRow: Int = 10,
        facingRight: Boolean = false
    ): BasicEnemy {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return BasicEnemy(
            id = 1,
            x = col * ts,
            y = floorRow * ts - BasicEnemy.HEIGHT,
            startX = col * ts,
            patrolMinX = minCol * ts,
            patrolMaxX = maxCol * ts,
            facingRight = facingRight
        )
    }

    @Test
    fun `all 15 animations and 3d voxel rasterizer produce valid poses and distinct armor pixels`() {
        assertEquals(15, BasicEnemyClips.ALL.size)
        val rasterizer = VoxelBasicEnemyRasterizer()
        for (clip in BasicEnemyClips.ALL) {
            val poseMid = BasicEnemyClips.BASE_POSE.copy()
            BasicEnemyClips.sampleClipInto(clip, clip.duration * 0.55f, poseMid)
            val pixels = rasterizer.rasterizeToScratch(poseMid, facingRight = true)
            val opaqueCount = pixels.count { it != 0 }
            assertTrue("Clip ${clip.id} should rasterize substantial silhouette ($opaqueCount)", opaqueCount > 80)
        }

        val deathPose = BasicEnemyClips.BASE_POSE.copy()
        BasicEnemyClips.sampleClipInto(BasicEnemyClips.DEATH, BasicEnemyClips.DEATH.duration, deathPose)
        assertEquals(SwordSocket.GROUND, deathPose.socket)

        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 5, enemyMinCol = 3, enemyMaxCol = 9))
        val renderer = PixelRenderer()
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        val buf = renderer.renderToBuffer(engine, 1280, 720, allocateBitmap = false)
        assertTrue("Rendered buffer should have non-zero scene pixels", buf.any { it != 0 })
        val hiBuf = rasterizer.rasterizeHighRes(engine.enemies.first().animPlayer.pose, facingRight = false)
        assertTrue("High-res Basic Enemy should have >1500 pixels", hiBuf.count { it != 0 } > 1500)
        assertTrue("Visor color constant valid", BasicEnemyColors.VISOR != 0)
    }

    @Test
    fun `scenario 1 - player and enemy on same platform draw sword, chase, and slash`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 10, minCol = 8, maxCol = 14)
        val dragonX = 2f * ts
        val dragonY = 10f * ts - GameConstants.DRAGON_HEIGHT

        val seenClips = mutableSetOf<String>()
        repeat(260) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = dragonX,
                dragonY = dragonY,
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
            seenClips.add(enemy.animPlayer.clip.id)
        }

        assertTrue("Enemy should draw sword before fighting", "draw" in seenClips)
        assertTrue("Enemy should run while chasing on same platform", "run" in seenClips)
        assertTrue(
            "Enemy should execute slash attack when reaching dragon",
            seenClips.any { it == "slash1" || it == "slash2" || it == "slash3" }
        )
        assertTrue("Enemy should close distance to dragon", enemy.x < 5f * ts)
    }

    @Test
    fun `scenarios 2 and 3 - separate platforms with mutual visibility stops safely at edge without jumping or falling`() {
        // Platform A (cols 0..10), 3-tile gap (cols 11..13), Platform B (cols 14..24)
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGG...GGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDD...DDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 18, minCol = 15, maxCol = 22)
        val dragonX = 9f * ts
        val dragonY = 10f * ts - GameConstants.DRAGON_HEIGHT

        val seenClips = mutableSetOf<String>()
        repeat(200) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 64f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = {}
            )
            seenClips.add(enemy.animPlayer.clip.id)
        }

        val expectedEdgeMinX = 14f * ts + 2f
        assertTrue("Enemy should draw sword when mutually visible across gap", enemy.hasDrawnSword)
        assertTrue("Enemy should reach safe left edge of Platform B ($expectedEdgeMinX, was ${enemy.x})", enemy.x in expectedEdgeMinX..(expectedEdgeMinX + 4f))
        assertTrue("Enemy must never fall off Platform B", enemy.y < 10f * ts)
        assertEquals(BasicEnemyAiState.WAIT_AT_EDGE, enemy.aiState)
        assertEquals("lowered", enemy.animPlayer.clip.id)
        assertFalse("Enemy must face left toward player across gap", enemy.facingRight)
    }

    @Test
    fun `scenarios 4 and 5 - player crosses onto enemy platform and enemy immediately responds and chases`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGG...GGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDD...DDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 16, minCol = 10, maxCol = 20)

        var dragonX = 4f * ts
        val dragonY = 10f * ts - GameConstants.DRAGON_HEIGHT
        repeat(190) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = dragonX,
                dragonY = dragonY,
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
        }
        assertEquals(BasicEnemyAiState.WAIT_AT_EDGE, enemy.aiState)
        val enemyStartWaitX = enemy.x

        // Dragon crosses gap onto Platform B (col 13)
        dragonX = 13f * ts
        repeat(35) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 64f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = {}
            )
        }
        assertTrue("Enemy should immediately chase right onto Platform B (was $enemyStartWaitX, now ${enemy.x})", enemy.x > enemyStartWaitX + 16f)
        assertTrue(
            "Enemy should be chasing or slashing after player landed",
            enemy.aiState == BasicEnemyAiState.CHASE ||
                enemy.aiState == BasicEnemyAiState.ATTACK_SLASH ||
                enemy.aiState == BasicEnemyAiState.ATTACK_RECOVER ||
                enemy.aiState == BasicEnemyAiState.LOWERED_TRACK
        )
    }

    @Test
    fun `scenario 6 - player out of melee reach uses lowered stance and tracks height`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 8, minCol = 5, maxCol = 12)
        val dragonX = 6f * ts
        val highDragonY = 5.5f * ts - GameConstants.DRAGON_HEIGHT

        repeat(110) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = dragonX,
                dragonY = highDragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = false,
                dragonDead = false,
                cameraX = 0f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = {}
            )
        }

        assertTrue(
            "Enemy waiting below hovering player should use lowered stance or track (clip=${enemy.animPlayer.clip.id}, state=${enemy.aiState})",
            enemy.animPlayer.clip.id == "lowered" || enemy.aiState == BasicEnemyAiState.LOWERED_TRACK || enemy.aiState == BasicEnemyAiState.WAIT_AT_EDGE
        )
        assertTrue("Head should pitch up toward airborne dragon (headRx=${enemy.trackedHeadRx})", enemy.trackedHeadRx < -0.05f)
    }

    @Test
    fun `scenario 7 - solid obstacle blocks mutual visibility and stops hidden tracking`() {
        val rows = List(12) { r ->
            when (r) {
                7, 8, 9 -> "......S......................."
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 11, minCol = 9, maxCol = 14)

        repeat(180) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = 2f * ts,
                dragonY = 10f * ts - GameConstants.DRAGON_HEIGHT,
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
        }

        assertFalse("Enemy must NOT draw sword when occluded behind solid wall", enemy.hasDrawnSword)
        assertTrue(
            "Occluded enemy should stay in patrol/idle, never chase/attack through walls (state=${enemy.aiState})",
            enemy.aiState == BasicEnemyAiState.PATROL || enemy.aiState == BasicEnemyAiState.IDLE
        )
    }

    @Test
    fun `scenarios 8 and 11 - off-camera enemy stops tracking, searches, sheaths sword, and patrols`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "G".repeat(18) + ".." + "G".repeat(40)
                11 -> "D".repeat(18) + ".." + "D".repeat(40)
                else -> ".".repeat(60)
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 21, minCol = 20, maxCol = 26)
        val dragonY = 10f * ts - GameConstants.DRAGON_HEIGHT

        // Visible in frustum [140..396]
        repeat(90) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = 14f * ts,
                dragonY = dragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 140f,
                cameraY = 0f,
                virtualWidth = 256,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = {}
            )
        }
        assertTrue("Enemy should spot player and draw sword while in camera view", enemy.hasDrawnSword)

        // Move camera to [0..256] so enemy at >=322px is off-camera
        assertFalse(
            BasicEnemyVisibility.isWithinCameraFrustum(
                enemy.x, enemy.y, enemy.width, enemy.height,
                0f, 0f, 256, GameConstants.VIRTUAL_HEIGHT
            )
        )
        val recoveryClips = mutableSetOf<String>()
        repeat(360) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = 1f * ts,
                dragonY = dragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 0f,
                cameraY = 0f,
                virtualWidth = 256,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = {}
            )
            recoveryClips.add(enemy.animPlayer.clip.id)
        }

        assertTrue("Enemy should play look animation while searching", "look" in recoveryClips)
        assertTrue("Enemy should play sheath animation when giving up", "sheath" in recoveryClips)
        assertFalse("Enemy sword must be sheathed back", enemy.hasDrawnSword)
        assertTrue(
            "Enemy should return to patrol/idle after sheathing (state=${enemy.aiState})",
            enemy.aiState == BasicEnemyAiState.PATROL || enemy.aiState == BasicEnemyAiState.IDLE
        )
    }

    @Test
    fun `scenario 9 - enemy takes fire damage with hit reaction and dies permanently with ground sword`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 5, minCol = 4, maxCol = 9)
        val dragonY = 10f * ts - GameConstants.DRAGON_HEIGHT

        // Non-lethal hits trigger hit reaction, lethal hit transitions permanently to DEAD
        BasicEnemyAi.applyDamage(enemy, amount = 1, knockbackDir = 1f)
        assertEquals("hit", enemy.animPlayer.clip.id)
        assertEquals(BasicEnemyAiState.HIT, enemy.aiState)
        assertTrue(enemy.alive)

        enemy.hitInvulnTimer = 0f
        BasicEnemyAi.applyDamage(enemy, amount = 2, knockbackDir = 1f)
        assertFalse("Enemy HP should drop to 0 and mark dead", enemy.alive)
        assertEquals(0, enemy.hp)
        assertEquals(BasicEnemyAiState.DEAD, enemy.aiState)
        assertEquals("death", enemy.animPlayer.clip.id)

        val deadX = enemy.x
        repeat(160) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = 4f * ts,
                dragonY = dragonY,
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
        }
        assertFalse("Dead enemy must stay dead permanently", enemy.alive)
        assertEquals(deadX, enemy.x, 0.0001f)
        assertEquals(SwordSocket.GROUND, enemy.animPlayer.pose.socket)
        assertTrue("Death clip should finish cleanly", enemy.animPlayer.finished)
    }

    @Test
    fun `scenario 10 - enemy cycles through all three slashes, recovers, and hits player`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val grid = parseGrid(rows)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = makeEnemy(col = 5, minCol = 2, maxCol = 8)
        val dragonX = 4f * ts
        val dragonY = 10f * ts - GameConstants.DRAGON_HEIGHT

        val slashClipsSeen = mutableSetOf<String>()
        var sawRecover = false
        var hitsLanded = 0
        var guard = 0
        while (hitsLanded < 3 && guard++ < 700) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = rows.first().length,
                levelRows = rows.size,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 0f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = { hitsLanded++ }
            )
            val cid = enemy.animPlayer.clip.id
            if (cid.startsWith("slash")) slashClipsSeen.add(cid)
            if (cid == "recover") sawRecover = true
        }

        assertTrue("Enemy should land at least 3 hits on dragon in range", hitsLanded >= 3)
        assertTrue("Enemy should cycle varied slash animations (saw $slashClipsSeen)", slashClipsSeen.size >= 2)
        assertTrue("Enemy should play recover animation after slashing", sawRecover)
    }
}
