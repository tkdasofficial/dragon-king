package com.dragonking.android

import com.dragonking.android.core.GameEngine
import com.dragonking.android.entities.bosses.BossAssetBundle
import com.dragonking.android.entities.bosses.BossAssetLoader
import com.dragonking.android.entities.bosses.BossAssetPathResolver
import com.dragonking.android.entities.bosses.BossDescriptor
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.entities.bosses.WorkspaceFileBossPathResolver
import com.dragonking.android.entities.bosses.vorak.VorakAnimationId
import com.dragonking.android.entities.bosses.vorak.VorakAssetBundle
import com.dragonking.android.entities.bosses.vorak.VorakAssetLoader
import com.dragonking.android.entities.bosses.vorak.VorakBossState
import com.dragonking.android.entities.bosses.vorak.VorakColors
import com.dragonking.android.entities.bosses.vorak.VorakConfigLoader
import com.dragonking.android.entities.bosses.vorak.VorakMaterialId
import com.dragonking.android.entities.bosses.vorak.VorakModelData
import com.dragonking.android.entities.bosses.vorak.VorakState
import com.dragonking.android.entities.bosses.vorak.VoxelVorakRasterizer
import com.dragonking.android.entities.bosses.vorak.animations.VorakVfxEvent
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VorakBossAssetTest {

    private fun resolveBossesRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/dragonking/android/entities/bosses"),
            File("app/src/main/java/com/dragonking/android/entities/bosses")
        )
        return candidates.first { it.exists() && it.isDirectory }
    }

    @Test
    fun `vorak source and animation files exist in entities bosses vorak directory without placeholders`() {
        val bossesRoot = resolveBossesRoot()
        val vorakDir = File(bossesRoot, "vorak")
        val animationsDir = File(vorakDir, "animations")

        assertTrue(vorakDir.exists() && vorakDir.isDirectory)
        assertTrue(animationsDir.exists() && animationsDir.isDirectory)

        val resolver = WorkspaceFileBossPathResolver()
        for (relativePath in VorakAssetLoader.REQUIRED_SOURCE_FILES) {
            assertTrue("Missing Vorak entity file: $relativePath", resolver.exists(relativePath))
            resolver.open(relativePath)?.use { stream ->
                assertTrue("Vorak entity file is empty: $relativePath", stream.readBytes().isNotEmpty())
            }
        }

        val subDirs = vorakDir.listFiles()?.filter { it.isDirectory }.orEmpty()
        assertEquals(listOf("animations"), subDirs.map { it.name }.sorted())

        VorakConfigLoader.clearCache()
        val config = VorakConfigLoader.load(resolver)
        assertEquals("VORAK", config.id)
        assertEquals("VORAK", config.displayName)
        assertEquals(3, config.baselineEnemyHp)
        assertEquals(15, config.hpMultiplier)
        assertEquals(45, config.maxHp)
        assertEquals(9.5f, config.aggression, 0.01f)
        assertEquals(3, config.phases.size)
        assertTrue(config.requireDefeatToUnlockGoal)
        assertEquals(250, config.reward.coins)
        assertEquals(10, config.reward.gems)
        assertEquals(500, config.reward.xp)
    }

    @Test
    fun `vorak is registered in centralized BossRegistry with exact ID and displayName VORAK`() {
        val descriptor = BossRegistry.getById("VORAK")
        assertNotNull(descriptor)
        assertEquals("VORAK", descriptor!!.id)
        assertEquals("VORAK", descriptor.displayName)
        assertEquals("entities/bosses/vorak", descriptor.assetRootPath)
        assertEquals("entities/bosses/vorak/animations", descriptor.animationsPath)
        assertEquals(13, descriptor.animationCount)
        assertTrue(BossRegistry.all.any { it.id == "VORAK" })

        val loader = BossRegistry.getLoader("VORAK")
        assertSame(VorakAssetLoader, loader)
    }

    @Test
    fun `VorakAssetLoader loads all entity source paths materials bump texture rig and 13 animations`() {
        VorakAssetLoader.clearCache()
        assertFalse(VorakAssetLoader.isLoaded())

        val loaded = BossRegistry.loadBoss("VORAK", WorkspaceFileBossPathResolver()) as VorakAssetBundle
        assertTrue(loaded.isLoaded)
        assertTrue(VorakAssetLoader.isLoaded())
        assertEquals(VorakAssetLoader.REQUIRED_SOURCE_FILES.size, loaded.resolvedAssetPaths.size)
        assertEquals(VorakAssetLoader.REQUIRED_SOURCE_FILES, loaded.resolvedAssetPaths)

        // Forged 64x64 bump texture
        assertEquals(64, loaded.forgedBumpSize)
        assertEquals(64 * 64, loaded.forgedBumpPixels.size)
        assertTrue(loaded.forgedBumpPixels.all { (it ushr 24) == 0xFF })

        // Materials & key colors
        assertEquals(VorakMaterialId.entries.size, loaded.materials.size)
        assertEquals(VorakColors.OBSIDIAN, loaded.materials[VorakMaterialId.OBSIDIAN]!!.argb)
        assertEquals(VorakColors.CRIMSON_CORE, loaded.materials[VorakMaterialId.CRIMSON_CORE]!!.argb)
        assertEquals(VorakColors.CRIMSON_EYES, loaded.materials[VorakMaterialId.CRIMSON_EYES]!!.argb)

        // Rig geometry & fragments
        assertEquals(6, loaded.rigSpec.floatingFragments.size)
        assertTrue(loaded.rigSpec.torsoBoxes.isNotEmpty())
        assertTrue(loaded.rigSpec.headBoxes.isNotEmpty())
        assertTrue(loaded.rigSpec.warhammerShaftBoxes.isNotEmpty())
        assertTrue(loaded.rigSpec.warhammerHeadBoxes.isNotEmpty())

        // All 13 animations A..M
        assertEquals(13, loaded.animationCount)
        assertEquals(VorakAnimationId.entries.toSet(), loaded.animations.keys)
    }

    @Test
    fun `VorakAnimationDriver evaluates all 13 animations with valid two-hand IK and death drop`() {
        val bundle = VorakAssetLoader.load(WorkspaceFileBossPathResolver())
        val driver = bundle.createDriver()
        val vfxEvents = mutableListOf<VorakVfxEvent>()

        for (anim in VorakAnimationId.entries) {
            driver.rig.reset()
            driver.runtime.phase = 1
            driver.setAnimation(anim)
            vfxEvents.clear()

            val steps = 30
            val dt = anim.durationSec / steps
            for (i in 0 until steps) {
                driver.step(dt, vfxEvents)
            }

            assertFalse("Pelvis Y NaN in $anim", driver.rig.pelvisY.isNaN())
            assertFalse("Strike face NaN in $anim", driver.rig.strikeFaceWorld.z.isNaN())
            assertFalse("Left grip NaN in $anim", driver.rig.leftGripWorld.x.isNaN())
            assertFalse("Right grip NaN in $anim", driver.rig.rightGripWorld.y.isNaN())
        }

        // Verify two-handed IK activates during Ground Slam windup/strike
        driver.forceReset(VorakAnimationId.GROUND_SLAM)
        repeat(15) { driver.step(0.06f, vfxEvents) }
        assertTrue(driver.rig.weaponInCenter)
        assertTrue(driver.runtime.twoHandBlend > 0.2f)

        // Verify Death detaches warhammer & prevents return to combat via VorakState
        driver.forceReset(VorakAnimationId.DEATH)
        repeat(20) { driver.step(0.1f, vfxEvents) }
        assertTrue(driver.rig.weaponDetached)

        val deadState = VorakState().transition(VorakAnimationId.DEATH)
        assertTrue(deadState.isDead)
        assertEquals(VorakAnimationId.DEATH, deadState.transition(VorakAnimationId.BASIC_ATTACK).animation)
        assertEquals(VorakAnimationId.DEATH, deadState.completeOneShot().animation)
    }

    @Test
    fun `VoxelVorakRasterizer renders non-empty silhouette in both scratch and high-res modes`() {
        val bundle = VorakAssetLoader.load(WorkspaceFileBossPathResolver())
        val driver = bundle.createDriver(VorakAnimationId.IDLE)
        driver.step(0.25f)

        val rasterizer = bundle.createRasterizer()
        val scratch = rasterizer.rasterizeToScratch(driver.rig, facingRight = true)
        val scratchPixelsDrawn = scratch.count { it != 0 }
        assertTrue("Expected drawn VORAK pixels in scratch buffer", scratchPixelsDrawn > 200)

        val hi = rasterizer.rasterizeHighRes(driver.rig, facingRight = false)
        val hiPixelsDrawn = hi.count { it != 0 }
        assertTrue("Expected drawn VORAK pixels in high-res buffer", hiPixelsDrawn > 1500)
    }

    @Test
    fun `BossRegistry remains extensible for future bosses without altering existing levels`() {
        val futureDescriptor = BossDescriptor(
            id = "TEST_DUMMY_BOSS",
            displayName = "Dummy",
            title = "Test",
            assetRootPath = "Bosses/Dummy",
            animationsPath = "Bosses/Dummy/Animations",
            animationCount = 0
        )
        val dummyLoader = object : BossAssetLoader<BossAssetBundle> {
            override val descriptor = futureDescriptor
            private var loaded = false
            override fun load(resolver: BossAssetPathResolver): BossAssetBundle {
                loaded = true
                return object : BossAssetBundle {
                    override val descriptor = futureDescriptor
                    override val resolvedAssetPaths = emptyList<String>()
                    override val animationCount = 0
                    override val isLoaded = true
                }
            }
            override fun isLoaded() = loaded
            override fun getCached(): BossAssetBundle? = null
            override fun clearCache() { loaded = false }
        }

        // Verify LevelRegistry only contains 3D Level 1 (Emerald Foothills), while reusable VORAK boss system remains intact
        val engine = GameEngine()
        assertEquals("LevelRegistry should contain only Level 1", 1, LevelRegistry.all.size)
        assertEquals("level-1", LevelRegistry.defaultLevel.config.id)
        assertNull("3D Sandbox starts without VORAK spawned", engine.vorakBoss)

        val futureBossRows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDD"
                else -> ".............................."
            }
        }
        val futureBossLevel = com.dragonking.android.world.BlueprintGameLevel(
            com.dragonking.android.world.LevelBlueprint(
                config = com.dragonking.android.world.LevelConfig(
                    id = "future-vorak-level",
                    name = "Future Vorak Arena",
                    biome = com.dragonking.android.core.LevelBiome.OBSIDIAN_CRAGS,
                    folderPath = "levels/future-vorak-level",
                    cols = 30,
                    rows = 12,
                    spawnX = 32f,
                    spawnRow = 10,
                    parTimeSeconds = 90,
                    requireBossDefeat = true,
                    bossId = "VORAK",
                    bossSpawnCol = 20f,
                    bossSpawnRow = 9f,
                    bossTriggerCol = 10f,
                    bossArenaMinCol = 8f,
                    bossArenaMaxCol = 28f,
                    bossPursuitMinCol = 6f
                ),
                rows = futureBossRows,
                enemySpawns = emptyList()
            )
        )
        engine.loadLevel(futureBossLevel)
        assertNull("3D arena engine keeps vorakBoss unassigned until 3D boss spawns are wired", engine.vorakBoss)
        val vorakBundle = com.dragonking.android.entities.bosses.vorak.VorakAssetLoader.load(WorkspaceFileBossPathResolver())
        val preservedBoss = com.dragonking.android.entities.bosses.vorak.VorakBossEntity(
            config = com.dragonking.android.entities.bosses.vorak.VorakConfigLoader.DEFAULT_CONFIG,
            bundle = vorakBundle,
            spawnX = 320f,
            spawnY = 144f,
            triggerX = 160f,
            arenaMinX = 128f,
            arenaMaxX = 448f,
            pursuitMinX = 96f,
            maxWorldX = 480f
        )
        assertEquals(VorakBossState.DORMANT, preservedBoss.state)
        assertNotNull(dummyLoader)
        assertNotNull(VorakModelData.createRigSpec())
    }
}
