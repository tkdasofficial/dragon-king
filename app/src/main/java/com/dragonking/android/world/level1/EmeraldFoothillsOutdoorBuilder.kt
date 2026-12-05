package com.dragonking.android.world.level1

import com.dragonking.android.core.world3d.BlockMaterial3D
import com.dragonking.android.core.world3d.BreakableProp3D
import com.dragonking.android.core.world3d.Checkpoint3D
import com.dragonking.android.core.world3d.Enemy3DSpawn
import com.dragonking.android.core.world3d.Hazard3D
import com.dragonking.android.core.world3d.HazardKind3D
import com.dragonking.android.core.world3d.MovingPlatform3D
import com.dragonking.android.core.world3d.SecretZone3D
import com.dragonking.android.core.world3d.SectionZone3D
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import kotlin.math.PI

internal object EmeraldFoothillsOutdoorBuilder {
    fun appendSections(acc: EmeraldWorldAccumulator) {
        buildSection1StartingCamp(acc)
        buildSection2DeepForest(acc)
        buildSection3BrokenBridge(acc)
        buildSection6FinalMountain(acc)
    }

    /**
     * Section 1 – Starting Camp (0..200m).
     * Flat clearing at (0, 0, 0) introduces camera, movement, jump, run, and Encounter #1.
     */
    private fun buildSection1StartingCamp(acc: EmeraldWorldAccumulator) {
        acc.sections.add(
            SectionZone3D(
                index = 1,
                title = "Starting Camp",
                subtitle = "Forest Entrance & Basic Trials",
                minZ = -30f,
                maxZ = 200f,
                isIndoor = false
            )
        )

        // Camp clearing floor opening naturally to surrounding valley slopes
        acc.box(-24f, -8f, -22f, 24f, 0f, 95f, BlockMaterial3D.GRASS)

        // Camp props: campfire brazier ring, supply crates, wooden entrance arch
        acc.box(-9f, 0f, 18f, -5.5f, 2.2f, 21.5f, BlockMaterial3D.WOOD_TRUNK)
        acc.box(7f, 0f, 22f, 11f, 2.5f, 26f, BlockMaterial3D.WOOD_BRIDGE)
        acc.wallTorch(-8f, 1.5f, 28f)
        acc.wallTorch(8f, 1.5f, 28f)

        // Practice stepping blocks in camp
        acc.box(-14f, 0f, 44f, -8f, 3.0f, 52f, BlockMaterial3D.MOSS_STONE)
        acc.coin(-11f, 4.4f, 48f)
        acc.coinRow(0f, 1.4f, 32f, 8f, 5)

        // Timber arch into trail
        acc.box(-7f, 0f, 86f, -5.2f, 11f, 88f, BlockMaterial3D.WOOD_TRUNK)
        acc.box(5.2f, 0f, 86f, 7f, 11f, 88f, BlockMaterial3D.WOOD_TRUNK)
        acc.box(-7f, 10.5f, 85.5f, 7f, 12.2f, 88.5f, BlockMaterial3D.WOOD_BRIDGE)

        // Gentle ramp up (95..115m) from y=0 to y=2.5
        acc.ramp(-16f, 16f, 95f, 115f, 0f, 2.5f, -8f, BlockMaterial3D.DIRT)

        // Upper trail terrace (115..200m) y=2.5 (open cliff drop on right, forested hillside on left)
        acc.box(-18f, -8f, 115f, 18f, 2.5f, 200f, BlockMaterial3D.GRASS)

        acc.tree(-14f, 2.5f, 130f, 1.0f)
        acc.tree(14f, 2.5f, 165f, 1.15f)
        acc.rockFormation(8f, 2.5f, 132f, 1.35f, mossy = true)
        acc.coin(8f, 6.2f, 132f, coinValue = 2, xpValue = 15, isCrystal = true)
        acc.coinRow(0f, 3.9f, 136f, 9f, 4)

        // Encounter 1: Single introductory Soldier
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 101,
                isElite = false,
                archetype = BasicEnemyArchetype.GUARD,
                x = 0f,
                y = 2.5f,
                z = 160f,
                patrolRadius = 7.5f,
                encounterSection = 1,
                facingYawRad = PI.toFloat(),
                hpOverride = 3
            )
        )
    }

    /**
     * Section 2 – Deep Forest (200..700m).
     * Trees, rocks, narrow elevated ridge paths, traps, collectibles, Encounter #2 (2 enemies), and Secret Area #1.
     */
    private fun buildSection2DeepForest(acc: EmeraldWorldAccumulator) {
        acc.sections.add(
            SectionZone3D(
                index = 2,
                title = "Deep Forest",
                subtitle = "Overgrown Trails & Hidden Glade",
                minZ = 200f,
                maxZ = 700f,
                isIndoor = false
            )
        )

        // Ramp into Deep Forest (200..222m: y=2.5 -> 5.0)
        acc.ramp(-16f, 16f, 200f, 222f, 2.5f, 5.0f, -8f, BlockMaterial3D.GRASS)

        // Main Forest Floor (222..470m) at y=5.0 opening to dense woodland & terraced valley slopes
        acc.box(-26f, -8f, 222f, 26f, 5.0f, 470f, BlockMaterial3D.GRASS)

        // Dense trees & boulders
        val forestTrees = listOf(
            -18f to 245f, 18f to 250f, -15f to 290f, 17f to 315f,
            -20f to 345f, -16f to 405f, 18f to 430f, -12f to 450f,
            -9f to 520f, 9f to 565f, -9f to 610f, 10f to 645f
        )
        for ((idx, pos) in forestTrees.withIndex()) {
            acc.tree(pos.first, 5.0f, pos.second, 0.95f + (idx % 3) * 0.18f)
        }

        // Rock cover & elevated ridge shortcut on east side (z=280..395, y=9.5)
        acc.box(12f, 5.0f, 270f, 18f, 7.6f, 282f, BlockMaterial3D.MOSS_STONE)
        acc.box(13f, 5.0f, 286f, 23f, 9.8f, 392f, BlockMaterial3D.MOSS_STONE)
        acc.coinRow(18f, 11.2f, 300f, 16f, 5)

        // Environmental spike & blade hazards along main path (easy to jump over or flank)
        acc.hazards.add(
            Hazard3D(
                id = 201,
                kind = HazardKind3D.FLOOR_SPIKE,
                baseX = -3.5f,
                baseY = 5.0f,
                baseZ = 295f,
                halfW = 3.2f,
                height = 1.6f,
                halfD = 1.6f
            )
        )
        acc.hazards.add(
            Hazard3D(
                id = 202,
                kind = HazardKind3D.MOVING_BLADE,
                baseX = 0f,
                baseY = 5.2f,
                baseZ = 420f,
                halfW = 2.0f,
                height = 2.2f,
                halfD = 1.5f,
                cycleSec = 3.6f,
                moveSpanX = 9.0f
            )
        )

        // Encounter 2: Two normal enemies patrolling together
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 201,
                isElite = false,
                archetype = BasicEnemyArchetype.GUARD,
                x = -5.5f,
                y = 5.0f,
                z = 355f,
                patrolRadius = 7f,
                encounterSection = 2,
                facingYawRad = PI.toFloat(),
                hpOverride = 3
            )
        )
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 202,
                isElite = false,
                archetype = BasicEnemyArchetype.SKIRMISHER,
                x = 5.5f,
                y = 5.0f,
                z = 372f,
                patrolRadius = 7f,
                encounterSection = 2,
                facingYawRad = PI.toFloat(),
                hpOverride = 3
            )
        )

        // Optional East Forest Path + Secret Area #1 ("Overgrown Forest Glade") behind burnable brambles
        acc.box(26f, -8f, 465f, 68f, 5.0f, 540f, BlockMaterial3D.GRASS)
        acc.tree(44f, 5.0f, 476f, 1.2f)
        acc.tree(58f, 5.0f, 524f, 1.3f)

        // Burnable brambles/crates blocking secret glade opening (x=27f, z=485..515)
        acc.breakables.add(
            BreakableProp3D(
                id = 201,
                x = 27.5f,
                y = 5.0f,
                z = 492f,
                halfW = 2.0f,
                height = 5.5f,
                halfD = 12f,
                material = BlockMaterial3D.BRAMBLE_VINE,
                maxHp = 2f
            )
        )
        acc.breakables.add(
            BreakableProp3D(
                id = 202,
                x = 27.5f,
                y = 5.0f,
                z = 516f,
                halfW = 2.0f,
                height = 5.5f,
                halfD = 11f,
                material = BlockMaterial3D.CRATE_WOOD,
                maxHp = 2f
            )
        )
        acc.secrets.add(
            SecretZone3D(
                id = 1,
                number = 1,
                title = "Overgrown Forest Glade",
                x = 50f,
                y = 5.0f,
                z = 502f,
                radius = 12f,
                bonusCoins = 12,
                bonusXp = 75
            )
        )
        acc.coinRow(44f, 6.4f, 488f, 8f, 4)
        acc.coin(56f, 6.8f, 502f, coinValue = 5, xpValue = 40, isCrystal = true)

        // Narrow winding ridge trail (470..650m, y=5.0)
        acc.box(-14f, -8f, 470f, 14f, 5.0f, 650f, BlockMaterial3D.GRASS)
        acc.box(-6f, 5.0f, 535f, 8f, 8.2f, 550f, BlockMaterial3D.MOSS_STONE)
        acc.coin(1f, 9.6f, 542f, coinValue = 2, xpValue = 15, isCrystal = true)
        acc.coinRow(0f, 6.4f, 575f, 12f, 5)

        // Ascent ramp to Broken Mountain Bridge overlook (650..700m: y=5.0 -> 8.0)
        acc.ramp(-14f, 14f, 650f, 682f, 5.0f, 8.0f, -8f, BlockMaterial3D.MOSS_STONE)
        acc.box(-16f, -8f, 682f, 16f, 8.0f, 722f, BlockMaterial3D.STONE)
    }

    /**
     * Section 3 – Broken Mountain Bridge (700..1050m).
     * Deep chasm (pitY = -18f), Checkpoint #1, broken spans, moving canyon ferries, Encounter #3 (3 enemies).
     */
    private fun buildSection3BrokenBridge(acc: EmeraldWorldAccumulator) {
        acc.sections.add(
            SectionZone3D(
                index = 3,
                title = "Broken Mountain Bridge",
                subtitle = "Chasm Crossings & Elevated Spans",
                minZ = 700f,
                maxZ = 1050f,
                isIndoor = false
            )
        )

        // Checkpoint #1 right at Canyon Bridgehead (canyon spans open to wide valley gorge below)
        acc.checkpoints.add(
            Checkpoint3D(
                id = 1,
                number = 1,
                x = 0f,
                y = 8.0f,
                z = 710f,
                spawnYawRad = 0f
            )
        )
        acc.wallTorch(-10f, 9.5f, 710f)
        acc.wallTorch(10f, 9.5f, 710f)

        // Bridge Span 1 (722..760m, y=8.0)
        acc.box(-6.5f, 4.5f, 722f, 6.5f, 8.0f, 760f, BlockMaterial3D.WOOD_BRIDGE)
        acc.coinRow(0f, 9.4f, 730f, 9f, 3)

        // Gap 1 (760..768m = 8m jump), Landing Span 2 (768..812m, y=9.0) + Enemy 3a
        acc.box(-8.5f, 5.0f, 768f, 8.5f, 9.0f, 812f, BlockMaterial3D.STONE)
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 301,
                isElite = false,
                archetype = BasicEnemyArchetype.GUARD,
                x = 0f,
                y = 9.0f,
                z = 792f,
                patrolRadius = 6f,
                encounterSection = 3,
                facingYawRad = PI.toFloat(),
                hpOverride = 3
            )
        )

        // Moving Canyon Ferry 1 across wide chasm (818..846m)
        acc.movingPlatforms.add(
            MovingPlatform3D(
                id = 301,
                halfW = 6.0f,
                height = 2.0f,
                halfD = 7.0f,
                startX = 0f,
                startY = 7.8f,
                startZ = 824f,
                endX = 0f,
                endY = 9.5f,
                endZ = 842f,
                speed = 7.5f,
                material = BlockMaterial3D.WOOD_BRIDGE
            )
        )

        // Elevated Broken Stone Pillar Platforms (852..906m) + Enemy 3b
        acc.box(-7.5f, 6.0f, 852f, 7.5f, 11.2f, 870f, BlockMaterial3D.RUINS_STONE)
        acc.coin(0f, 12.6f, 861f, coinValue = 2, xpValue = 15)
        acc.box(-10f, 6.0f, 877f, 10f, 12.0f, 906f, BlockMaterial3D.RUINS_STONE)
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 302,
                isElite = false,
                archetype = BasicEnemyArchetype.SKIRMISHER,
                x = -2f,
                y = 12.0f,
                z = 892f,
                patrolRadius = 6.5f,
                encounterSection = 3,
                facingYawRad = PI.toFloat(),
                hpOverride = 4
            )
        )

        // Stepped Bridge Ruins + Optional High Overlook Ledge (912..962m)
        acc.box(-7f, 6.5f, 913f, 7f, 11.4f, 932f, BlockMaterial3D.WOOD_BRIDGE)
        acc.box(10f, 9.0f, 922f, 20f, 14.5f, 945f, BlockMaterial3D.RUINS_STONE)
        acc.coin(15f, 16.0f, 934f, coinValue = 5, xpValue = 35, isCrystal = true)
        acc.box(-8f, 6.0f, 939f, 8f, 10.6f, 962f, BlockMaterial3D.WOOD_BRIDGE)

        // Moving Canyon Ferry 2 (968..998m)
        acc.movingPlatforms.add(
            MovingPlatform3D(
                id = 302,
                halfW = 6.5f,
                height = 2.0f,
                halfD = 7.0f,
                startX = -5f,
                startY = 8.4f,
                startZ = 974f,
                endX = 5f,
                endY = 8.4f,
                endZ = 994f,
                speed = 8.0f,
                material = BlockMaterial3D.WOOD_BRIDGE
            )
        )

        // South Ruins Bridgehead Deck (1002..1050m, y=10.0) + Enemy 3c
        acc.box(-15f, -8f, 1002f, 15f, 10.0f, 1050f, BlockMaterial3D.RUINS_STONE)
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 303,
                isElite = false,
                archetype = BasicEnemyArchetype.SENTINEL,
                x = 0f,
                y = 10.0f,
                z = 1026f,
                patrolRadius = 8f,
                encounterSection = 3,
                facingYawRad = PI.toFloat(),
                hpOverride = 4
            )
        )
        acc.coinRow(0f, 11.4f, 1008f, 10f, 3)
    }

    /**
     * Section 6 – Final Mountain Area (2050..2500m).
     * Outdoor mountain climb ramps, lookout overlook, Summit Arena, Final Elite Enemy, Victory Portal.
     */
    private fun buildSection6FinalMountain(acc: EmeraldWorldAccumulator) {
        acc.sections.add(
            SectionZone3D(
                index = 6,
                title = "Final Mountain Area",
                subtitle = "Summit Ascent & Elite Guardian",
                minZ = 2050f,
                maxZ = 2540f,
                isIndoor = false
            )
        )

        // Mountain climb ramps (2050..2265m: y=8 -> 14 -> 20)
        acc.ramp(-13f, 13f, 2050f, 2110f, 8.0f, 14.0f, -8f, BlockMaterial3D.STONE)
        acc.box(-16f, -8f, 2110f, 16f, 14.0f, 2175f, BlockMaterial3D.MOSS_STONE)
        acc.coinRow(0f, 15.4f, 2125f, 12f, 4)

        // Optional Mountain Cliff Overlook (+90m exploration west of mid-plateau)
        acc.box(-38f, 10.0f, 2120f, -16f, 15.5f, 2165f, BlockMaterial3D.GRASS)
        acc.tree(-30f, 15.5f, 2138f, 1.1f)
        acc.coin(-32f, 17.0f, 2145f, coinValue = 4, xpValue = 30, isCrystal = true)

        acc.ramp(-14f, 14f, 2175f, 2245f, 14.0f, 20.0f, -8f, BlockMaterial3D.STONE)
        acc.box(-16f, -8f, 2245f, 16f, 20.0f, 2310f, BlockMaterial3D.GRASS)

        // Final Summit Arena (2310..2515m, y=20.0, wide open alpine cliff plateau)
        acc.box(-28f, -8f, 2310f, 28f, 20.0f, 2515f, BlockMaterial3D.RUINS_STONE)

        // Summit pillars & warm torches framing the Elite Arena
        acc.ruinPillar(-18f, 20f, 2345f, 11f)
        acc.ruinPillar(18f, 20f, 2345f, 11f)
        acc.ruinPillar(-18f, 20f, 2435f, 11f)
        acc.ruinPillar(18f, 20f, 2435f, 11f)
        acc.wallTorch(-16f, 22f, 2345f)
        acc.wallTorch(16f, 22f, 2345f)
        acc.wallTorch(-16f, 22f, 2435f)
        acc.wallTorch(16f, 22f, 2435f)

        // Final Encounter (#6): Challenging Elite Enemy (NO full boss fight in Level 1)
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 601,
                isElite = true,
                archetype = BasicEnemyArchetype.SENTINEL,
                x = 0f,
                y = 20.0f,
                z = 2395f,
                patrolRadius = 11f,
                encounterSection = 6,
                facingYawRad = PI.toFloat(),
                hpOverride = 18
            )
        )

        // Victory Exit Archway & Portal Pedestal at ~2492m
        acc.box(-7f, 20f, 2490f, -5f, 31f, 2494f, BlockMaterial3D.GOLD_TRIM)
        acc.box(5f, 20f, 2490f, 7f, 31f, 2494f, BlockMaterial3D.GOLD_TRIM)
        acc.box(-7f, 31f, 2489.5f, 7f, 33f, 2494.5f, BlockMaterial3D.GOLD_TRIM)
        acc.box(-4.2f, 20f, 2491f, 4.2f, 29f, 2493f, BlockMaterial3D.GOAL_PORTAL, occludesCamera = false, decorativeOnly = true)
    }
}
