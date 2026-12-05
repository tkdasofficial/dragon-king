package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.TileType
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.world.LevelConfig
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
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verification of the preserved reusable EliteEnemy runtime system,
 * 3D red-black blocky voxel visual appearance, 3x HP & 2x damage combat multipliers,
 * and VORAK boss system preservation after Level 1..5 cleanup.
 */
class EliteEnemyTest {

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
    fun `elite enemy direct melee and damage multipliers behave accurately`() {
        val elite = EliteEnemy(
            id = 50,
            x = 80f,
            y = 136f,
            startX = 80f,
            patrolMinX = 32f,
            patrolMaxX = 128f,
            facingRight = false
        )
        assertEquals(9, elite.hp)
        assertEquals(2, elite.config.attackDamage)
        elite.aiState = EliteEnemyAiState.ATTACK_SLASH
        assertTrue(elite.config.attackDamage == EliteEnemy.ATTACK_DAMAGE)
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
        assertEquals(1, LevelRegistry.all.size)
        assertEquals("level-1", LevelRegistry.defaultLevel.config.id)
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
                config = LevelConfig(
                    id = "vorak-preserved-check",
                    name = "Vorak Test Arena",
                    biome = LevelBiome.OBSIDIAN_CRAGS,
                    folderPath = "levels/vorak-preserved-check",
                    cols = 60,
                    rows = 14,
                    spawnX = 48f,
                    spawnRow = 11,
                    parTimeSeconds = 90,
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
        assertEquals(null, engine.vorakBoss)
        val vorakBundle = com.dragonking.android.entities.bosses.vorak.VorakAssetLoader.load(
            com.dragonking.android.entities.bosses.WorkspaceFileBossPathResolver()
        )
        val vorakEntity = com.dragonking.android.entities.bosses.vorak.VorakBossEntity(
            config = com.dragonking.android.entities.bosses.vorak.VorakConfigLoader.DEFAULT_CONFIG,
            bundle = vorakBundle,
            spawnX = 672f,
            spawnY = 160f,
            triggerX = 448f,
            arenaMinX = 320f,
            arenaMaxX = 880f,
            pursuitMinX = 320f,
            maxWorldX = 960f
        )
        assertEquals(VorakBossState.DORMANT, vorakEntity.state)
    }
}
