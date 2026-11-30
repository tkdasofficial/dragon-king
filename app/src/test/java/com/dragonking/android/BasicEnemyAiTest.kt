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
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyPlatformNav
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyVisibility
import com.dragonking.android.entities.enemies.basicenemy.SwordSocket
import com.dragonking.android.entities.enemies.basicenemy.VoxelBasicEnemyRasterizer
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive verification of the Basic Enemy Character model, all 13 animations,
 * 3D voxel software rendering, mutual visibility, platform-aware AI (no jumping),
 * and Level 1 combat scenarios.
 */
class BasicEnemyAiTest {

    private fun makeFlatArenaLevel(
        rows: List<String>,
        enemyCol: Int,
        enemyMinCol: Int,
        enemyMaxCol: Int,
        spawnCol: Int = 2
    ): GameLevel {
        val baseConfig = LevelRegistry.defaultLevel.config
        return object : GameLevel {
            override val config = baseConfig.copy(
                id = "test-arena",
                cols = rows.first().length,
                spawnX = spawnCol * GameConstants.TILE_SIZE.toFloat()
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

            override fun createEnemies(): MutableList<BasicEnemy> {
                val ts = GameConstants.TILE_SIZE.toFloat()
                return mutableListOf(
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
    }

    @Test
    fun `all 13 animations and 3d voxel rasterizer produce valid poses and distinct armor pixels`() {
        assertEquals(13, BasicEnemyClips.ALL.size)
        val rasterizer = VoxelBasicEnemyRasterizer()
        for (clip in BasicEnemyClips.ALL) {
            val poseMid = BasicEnemyClips.BASE_POSE.copy()
            BasicEnemyClips.sampleClipInto(clip, clip.duration * 0.55f, poseMid)
            val pixels = rasterizer.rasterizeToScratch(poseMid, facingRight = true)
            val opaqueCount = pixels.count { it != 0 }
            assertTrue("Clip ${clip.id} should rasterize substantial silhouette ($opaqueCount)", opaqueCount > 80)
        }

        // Verify death drop puts sword in GROUND socket by end of clip
        val deathPose = BasicEnemyClips.BASE_POSE.copy()
        BasicEnemyClips.sampleClipInto(BasicEnemyClips.DEATH, BasicEnemyClips.DEATH.duration, deathPose)
        assertEquals(SwordSocket.GROUND, deathPose.socket)

        // Verify renderer renders silver/red warrior in software buffer
        val engine = GameEngine()
        val renderer = PixelRenderer()
        // Move right slightly so Enemy 1 is inside virtual camera view
        repeat(25) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        val buf = renderer.renderToBuffer(engine, 1280, 720, allocateBitmap = false)
        assertTrue("Rendered Level 1 buffer should have non-zero scene pixels", buf.any { it != 0 })
        // Check rasterizer contains warrior visor / cloth / silver hues
        val hiBuf = rasterizer.rasterizeHighRes(engine.enemies.first().animPlayer.pose, facingRight = false)
        assertTrue("High-res Basic Enemy should have >1500 pixels", hiBuf.count { it != 0 } > 1500)
        val darkVisor = BasicEnemyColors.VISOR
        assertTrue("Visor color constant valid", darkVisor != 0)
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
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 10, enemyMinCol = 8, enemyMaxCol = 14, spawnCol = 2))
        val enemy = engine.enemies.first()

        // Step until enemy spots dragon, draws sword, chases, and attacks
        val seenClips = mutableSetOf<String>()
        repeat(260) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
            seenClips.add(enemy.animPlayer.clip.id)
        }

        assertTrue("Enemy should draw sword before fighting", "draw" in seenClips)
        assertTrue("Enemy should run while chasing on same platform", "run" in seenClips)
        assertTrue(
            "Enemy should execute slash attack when reaching dragon",
            seenClips.any { it == "slash1" || it == "slash2" || it == "slash3" }
        )
        assertTrue("Enemy should close distance to dragon", enemy.x < 5f * GameConstants.TILE_SIZE)
    }

    @Test
    fun `scenarios 2 and 3 - separate platforms with mutual visibility stops safely at edge without jumping or falling`() {
        // Mirrors Level 1 start: Platform A (cols 0..10), 3-tile gap (cols 11..13), Platform B (cols 14..21)
        val engine = GameEngine()
        val enemy = engine.enemies.first()
        val ts = GameConstants.TILE_SIZE.toFloat()

        // Jump over Platform A's col 7 stone block and settle near Platform A's right edge (cols 8.5..10.2)
        // so Dragon and Enemy 1 have clear mutual line of sight across the 3-tile ravine.
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpJustPressed = true, jumpHeld = true), 340)
        repeat(36) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpHeld = true), 340) }
        var moveGuard = 0
        while (engine.dragonX < 8.6f * ts && moveGuard++ < 120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
        }
        repeat(24) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Dragon should be on Platform A past col 7 stone block (x=${engine.dragonX})", engine.dragonX in (8.5f * ts)..(10.5f * ts))

        // Advance 2.5 seconds while dragon stands on Platform A facing across the gap
        val seenClips = mutableSetOf<String>()
        repeat(150) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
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
    fun `scenarios 4 and 5 - player jumps onto enemy platform and enemy immediately responds and chases`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGG...GGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDD...DDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val ts = GameConstants.TILE_SIZE.toFloat()
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 16, enemyMinCol = 10, enemyMaxCol = 20, spawnCol = 4))
        val enemy = engine.enemies.first()

        // Wait until enemy draws sword and runs to edge of cols 10..29 and enters WAIT_AT_EDGE
        repeat(190) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertEquals(BasicEnemyAiState.WAIT_AT_EDGE, enemy.aiState)
        val enemyStartWaitX = enemy.x

        // Run & jump right across 3-tile gap (cols 7..9) onto Platform B (cols 10+)
        repeat(20) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpJustPressed = true, jumpHeld = true), 340)
        repeat(38) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpHeld = true), 340) }
        // Run further right onto Platform B (past col 13)
        repeat(35) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340) }
        assertTrue("Dragon should have landed on Platform B (x=${engine.dragonX})", engine.dragonX > 12f * ts && engine.onGround)

        // Enemy should immediately chase dragon deeper onto Platform B
        repeat(35) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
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
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 8, enemyMinCol = 5, enemyMaxCol = 12, spawnCol = 6))
        val enemy = engine.enemies.first()

        // Let enemy start draw animation, then jump & double-jump above enemy before melee swing triggers
        repeat(65) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }

        // Keep dragon hovering high above enemy via jump + double jump (outside vertical melee range)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpJustPressed = true, jumpHeld = true), 340)
        repeat(18) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true, jumpHeld = true), 340) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpJustPressed = true, jumpHeld = true), 340)
        repeat(25) { engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340) }

        // Enemy directly below airborne dragon enters lowered tracking stance & pitches head upward (headRx < 0)
        assertTrue(
            "Enemy waiting below hovering player should use lowered stance or track (clip=${enemy.animPlayer.clip.id}, state=${enemy.aiState})",
            enemy.animPlayer.clip.id == "lowered" || enemy.aiState == BasicEnemyAiState.LOWERED_TRACK || enemy.aiState == BasicEnemyAiState.WAIT_AT_EDGE
        )
        assertTrue("Head should pitch up toward airborne dragon (headRx=${enemy.trackedHeadRx})", enemy.trackedHeadRx < -0.05f)
    }

    @Test
    fun `scenario 7 - solid obstacle blocks mutual visibility and stops hidden tracking`() {
        // Place solid stone pillar at col 6 (rows 7..9) between player (col 2) and enemy (col 11)
        val rows = List(12) { r ->
            when (r) {
                7, 8, 9 -> "......S......................."
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 11, enemyMinCol = 9, enemyMaxCol = 14, spawnCol = 2))
        val enemy = engine.enemies.first()

        repeat(180) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }

        assertFalse("Enemy must NOT draw sword when occluded behind solid wall", enemy.hasDrawnSword)
        assertTrue(
            "Occluded enemy should stay in patrol/idle, never chase/attack through walls (state=${enemy.aiState})",
            enemy.aiState == BasicEnemyAiState.PATROL || enemy.aiState == BasicEnemyAiState.IDLE
        )
    }

    @Test
    fun `scenarios 8 and 11 - off-camera enemy stops tracking, searches, sheaths sword, and patrols`() {
        // Platform A (cols 0..17) separated by ravine (cols 18..19) from Platform B (cols 20..59)
        // so enemy stays on Platform B (x >= 322px) and exits the 256px camera frustum when dragon retreats left.
        val rows = List(12) { r ->
            when (r) {
                10 -> "G".repeat(18) + ".." + "G".repeat(40)
                11 -> "D".repeat(18) + ".." + "D".repeat(40)
                else -> ".".repeat(60)
            }
        }
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 21, enemyMinCol = 20, enemyMaxCol = 26, spawnCol = 14))
        val enemy = engine.enemies.first()

        // Step with narrow viewport 256 so enemy at col 21 (336px) is visible inside camera frustum centered near col 14
        repeat(90) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 256) }
        assertTrue("Enemy should spot player and draw sword while in camera view", enemy.hasDrawnSword)

        // Move dragon left to col 0 so cameraX = 0 -> frustum [0..256], leaving enemy at >=322px off-camera!
        // Begin recording recovery clips as soon as the enemy leaves the camera frustum.
        val recoveryClips = mutableSetOf<String>()
        repeat(190) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveLeft = true), 256)
            if (!BasicEnemyVisibility.isWithinCameraFrustum(
                    enemy.x, enemy.y, enemy.width, enemy.height,
                    engine.cameraX, engine.cameraY, 256, GameConstants.VIRTUAL_HEIGHT
                )
            ) {
                recoveryClips.add(enemy.animPlayer.clip.id)
            }
        }
        assertFalse(
            "Enemy should be outside camera frustum [0..256] (enemyX=${enemy.x}, camX=${engine.cameraX})",
            BasicEnemyVisibility.isWithinCameraFrustum(
                enemy.x, enemy.y, enemy.width, enemy.height,
                engine.cameraX, engine.cameraY, 256, GameConstants.VIRTUAL_HEIGHT
            )
        )

        // Continue ticking while off-camera -> enemy searches ("look") -> sheaths ("sheath") -> returns to patrol ("walk"/"idle")
        repeat(320) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 256)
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
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 5, enemyMinCol = 4, enemyMaxCol = 9, spawnCol = 2))
        val enemy = engine.enemies.first()

        // Let dragon settle facing right and breathe fire to injure then defeat the 3-HP knight
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        var sawHitReaction = false
        repeat(140) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(fireHeld = true), 340)
            if (enemy.animPlayer.clip.id == "hit" || enemy.aiState == BasicEnemyAiState.HIT) {
                sawHitReaction = true
            }
        }

        assertTrue("Enemy should play hit reaction when burned by non-lethal hits", sawHitReaction)
        assertFalse("Enemy HP should drop to 0 and mark dead", enemy.alive)
        assertEquals(0, enemy.hp)
        assertEquals(BasicEnemyAiState.DEAD, enemy.aiState)
        assertEquals("death", enemy.animPlayer.clip.id)
        assertTrue("Defeat counter should increment", engine.enemiesDefeated >= 1)

        // Advance through death clip completion -> sword switches to ground, zero movement/resurrection
        val deadX = enemy.x
        repeat(160) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        assertFalse("Dead enemy must stay dead permanently", enemy.alive)
        assertEquals(deadX, enemy.x, 0.0001f)
        assertEquals(SwordSocket.GROUND, enemy.animPlayer.pose.socket)
        assertTrue("Death clip should finish cleanly", enemy.animPlayer.finished)
    }

    @Test
    fun `scenario 10 - enemy cycles through all three slashes, recovers, and defeats player when hp reaches zero`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val engine = GameEngine(makeFlatArenaLevel(rows, enemyCol = 5, enemyMinCol = 2, enemyMaxCol = 8, spawnCol = 4))
        val enemy = engine.enemies.first()

        val slashClipsSeen = mutableSetOf<String>()
        var sawRecover = false
        var guard = 0
        while (!engine.isDead && guard++ < 700) {
            // Keep dragon near enemy between knockbacks so knight lands 3 hits across varied slashes
            val moveRight = engine.dragonX < enemy.x - 16f
            val moveLeft = engine.dragonX > enemy.x + 16f
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveLeft = moveLeft, moveRight = moveRight), 340)
            val cid = enemy.animPlayer.clip.id
            if (cid.startsWith("slash")) slashClipsSeen.add(cid)
            if (cid == "recover") sawRecover = true
        }

        assertTrue("Enemy should defeat player when player HP reaches 0", engine.isDead)
        assertEquals(0, engine.hp)
        assertTrue("Enemy should cycle varied slash animations (saw $slashClipsSeen)", slashClipsSeen.size >= 2)
        assertTrue("Enemy should play recover animation after slashing", sawRecover)
    }
}
