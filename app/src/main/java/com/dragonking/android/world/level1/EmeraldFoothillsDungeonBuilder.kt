package com.dragonking.android.world.level1

import com.dragonking.android.core.world3d.AncientSwitch3D
import com.dragonking.android.core.world3d.BlockMaterial3D
import com.dragonking.android.core.world3d.BreakableProp3D
import com.dragonking.android.core.world3d.Checkpoint3D
import com.dragonking.android.core.world3d.Enemy3DSpawn
import com.dragonking.android.core.world3d.Gate3D
import com.dragonking.android.core.world3d.GateKind3D
import com.dragonking.android.core.world3d.Hazard3D
import com.dragonking.android.core.world3d.HazardKind3D
import com.dragonking.android.core.world3d.MovingPlatform3D
import com.dragonking.android.core.world3d.PressurePlate3D
import com.dragonking.android.core.world3d.PuzzleBrazier3D
import com.dragonking.android.core.world3d.SecretZone3D
import com.dragonking.android.core.world3d.SectionZone3D
import com.dragonking.android.core.world3d.TimedDoor3D
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import kotlin.math.PI

internal object EmeraldFoothillsDungeonBuilder {
    fun appendSections(acc: EmeraldWorldAccumulator) {
        buildSection4AncientRuins(acc)
        buildSection5UndergroundTemple(acc)
    }

    /**
     * Section 4 – Ancient Ruins (1050..1500m).
     * Courtyard arena, pillars, optional ruin wing, brazier/switch puzzle, Silver Gate, Encounter #4.
     */
    private fun buildSection4AncientRuins(acc: EmeraldWorldAccumulator) {
        acc.sections.add(
            SectionZone3D(
                index = 4,
                title = "Ancient Ruins",
                subtitle = "Temple Courtyard & Silver Gate",
                minZ = 1050f,
                maxZ = 1500f,
                isIndoor = false
            )
        )

        // Ramp down into Temple Courtyard (1050..1076m: y=10.0 -> 6.0)
        acc.ramp(-15f, 15f, 1050f, 1076f, 10.0f, 6.0f, -8f, BlockMaterial3D.RUINS_STONE)

        // Grand Ruins Courtyard (1076..1360m, y=6.0, open to overgrown ruins & valley hillsides)
        acc.box(-32f, -8f, 1076f, 32f, 6.0f, 1360f, BlockMaterial3D.RUINS_STONE)

        // Decorative fluted pillars & elevated side walkways
        val pillarCols = listOf(-14f, 14f)
        val pillarRows = listOf(1110f, 1170f, 1230f, 1290f)
        for (px in pillarCols) {
            for (pz in pillarRows) {
                acc.ruinPillar(px, 6.0f, pz, 12f)
            }
        }
        acc.box(21f, 6.0f, 1140f, 30f, 10.5f, 1280f, BlockMaterial3D.RUINS_STONE)
        acc.ramp(21f, 30f, 1118f, 1140f, 6.0f, 10.5f, 5.5f, BlockMaterial3D.RUINS_STONE)
        acc.coinRow(25.5f, 11.9f, 1155f, 20f, 5)

        // Optional West Ruins Wing (+130m exploration)
        acc.box(-62f, -8f, 1210f, -32f, 6.0f, 1295f, BlockMaterial3D.MOSS_STONE)
        acc.box(-68f, -8f, 1205f, -62f, 22f, 1300f, BlockMaterial3D.STONE)
        acc.box(-62f, -8f, 1205f, -32f, 22f, 1210f, BlockMaterial3D.STONE)
        acc.box(-62f, -8f, 1295f, -32f, 22f, 1300f, BlockMaterial3D.STONE)
        acc.ruinPillar(-48f, 6.0f, 1235f, 10f)
        acc.ruinPillar(-48f, 6.0f, 1270f, 10f)
        acc.coin(-54f, 7.6f, 1252f, coinValue = 4, xpValue = 30, isCrystal = true)
        acc.coinRow(-44f, 7.4f, 1225f, 12f, 4)

        // Encounter 4: Mixed enemy squad across Ruins Courtyard
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 401,
                isElite = false,
                archetype = BasicEnemyArchetype.SKIRMISHER,
                x = -10f,
                y = 6.0f,
                z = 1155f,
                patrolRadius = 9f,
                encounterSection = 4,
                facingYawRad = PI.toFloat(),
                hpOverride = 4
            )
        )
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 402,
                isElite = false,
                archetype = BasicEnemyArchetype.GUARD,
                x = 10f,
                y = 6.0f,
                z = 1175f,
                patrolRadius = 9f,
                encounterSection = 4,
                facingYawRad = PI.toFloat(),
                hpOverride = 4
            )
        )
        acc.enemySpawns.add(
            Enemy3DSpawn(
                id = 403,
                isElite = false,
                archetype = BasicEnemyArchetype.BRUTE,
                x = 0f,
                y = 6.0f,
                z = 1240f,
                patrolRadius = 11f,
                encounterSection = 4,
                facingYawRad = PI.toFloat(),
                hpOverride = 6
            )
        )

        // Puzzle Hall leading to Silver Gate (1360..1500m, y=6.0)
        acc.box(-26f, -8f, 1360f, 26f, 6.0f, 1500f, BlockMaterial3D.RUINS_STONE)
        acc.box(-32f, -8f, 1360f, -26f, 22f, 1500f, BlockMaterial3D.DARK_BRICK)
        acc.box(26f, -8f, 1360f, 32f, 22f, 1500f, BlockMaterial3D.DARK_BRICK)
        // North wall flanking the Silver Gate so Silver Gate truly blocks progress until unlocked!
        acc.box(-26f, 6.0f, 1480f, -7.2f, 22f, 1488f, BlockMaterial3D.DARK_BRICK)
        acc.box(7.2f, 6.0f, 1480f, 26f, 22f, 1488f, BlockMaterial3D.DARK_BRICK)
        acc.box(-7.2f, 18.0f, 1480f, 7.2f, 22f, 1488f, BlockMaterial3D.DARK_BRICK)

        // Puzzle: 2 Fire Braziers on side pedestals + 1 Rune Switch -> unlocks Silver Gate #1
        acc.box(-20f, 6.0f, 1392f, -15f, 7.2f, 1397f, BlockMaterial3D.STONE)
        acc.box(15f, 6.0f, 1392f, 20f, 7.2f, 1397f, BlockMaterial3D.STONE)
        acc.braziers.add(PuzzleBrazier3D(id = 1, x = -17.5f, y = 7.2f, z = 1394.5f))
        acc.braziers.add(PuzzleBrazier3D(id = 2, x = 17.5f, y = 7.2f, z = 1394.5f))

        acc.box(-2.2f, 6.0f, 1442f, 2.2f, 7.2f, 1446f, BlockMaterial3D.RUINS_STONE)
        acc.switches.add(AncientSwitch3D(id = 1, x = 0f, y = 7.2f, z = 1444f, targetGateId = 1))

        acc.gates.add(
            Gate3D(
                id = 1,
                kind = GateKind3D.SILVER,
                title = "Ancient Ruins Silver Gate",
                minX = -7.2f,
                minY = 6.0f,
                minZ = 1482f,
                maxX = 7.2f,
                maxY = 18.0f,
                maxZ = 1486f,
                requiredBrazierIds = listOf(1, 2),
                requiredSwitchIds = listOf(1)
            )
        )
    }

    /**
     * Section 5 – Underground Temple (1500..2050m).
     * Enclosed stone rooms & corridors with ceilings (testing camera ceiling pull-in!),
     * Checkpoint #2, moving platforms, timed traps, pressure plate + timed door, Secret #2,
     * optional Golden Gate + Secret Vault #3, Encounter #5 (4 difficult enemies).
     */
    private fun buildSection5UndergroundTemple(acc: EmeraldWorldAccumulator) {
        acc.sections.add(
            SectionZone3D(
                index = 5,
                title = "Underground Temple",
                subtitle = "Dungeon Vaults & Golden Gate",
                minZ = 1500f,
                maxZ = 2050f,
                isIndoor = true
            )
        )

        // Descent ramp from Ruins (1500..1528m: y=6.0 -> 2.0) + stone ceiling roof
        acc.ramp(-14f, 14f, 1500f, 1528f, 6.0f, 2.0f, -8f, BlockMaterial3D.DARK_SLATE)
        acc.box(-18f, 22f, 1500f, 18f, 26f, 1580f, BlockMaterial3D.DARK_SLATE)
        acc.box(-20f, -8f, 1500f, -14f, 26f, 1580f, BlockMaterial3D.DARK_BRICK)
        acc.box(14f, -8f, 1500f, 20f, 26f, 1580f, BlockMaterial3D.DARK_BRICK)

        // Checkpoint #2 inside Temple Vestibule (1528..1580m, y=2.0)
        acc.box(-14f, -8f, 1528f, 14f, 2.0f, 1580f, BlockMaterial3D.DARK_SLATE)
        acc.checkpoints.add(
            Checkpoint3D(
                id = 2,
                number = 2,
                x = 0f,
                y = 2.0f,
                z = 1545f,
                spawnYawRad = 0f
            )
        )
        acc.wallTorch(-13f, 6.5f, 1545f)
        acc.wallTorch(13f, 6.5f, 1545f)

        // Trap & Moving Platform Gauntlet Room (1580..1765m) over dungeon chasm
        acc.box(-20f, -18f, 1580f, -14f, 26f, 1765f, BlockMaterial3D.DARK_BRICK)
        acc.box(14f, -18f, 1580f, 20f, 26f, 1765f, BlockMaterial3D.DARK_BRICK)
        acc.box(-18f, 22f, 1580f, 18f, 26f, 1765f, BlockMaterial3D.DARK_SLATE)

        acc.movingPlatforms.add(
            MovingPlatform3D(
                id = 501,
                halfW = 5.5f,
                height = 1.6f,
                halfD = 6.5f,
                startX = -5f,
                startY = 0.4f,
                startZ = 1590f,
                endX = 5f,
                endY = 0.4f,
                endZ = 1618f,
                speed = 7.5f,
                material = BlockMaterial3D.DARK_BRICK
            )
        )
        acc.movingPlatforms.add(
            MovingPlatform3D(
                id = 502,
                halfW = 5.5f,
                height = 1.6f,
                halfD = 6.5f,
                startX = 5f,
                startY = 0.4f,
                startZ = 1628f,
                endX = -5f,
                endY = 0.4f,
                endZ = 1658f,
                speed = 8.0f,
                material = BlockMaterial3D.DARK_BRICK
            )
        )

        // Stone gauntlet floor (1668..1765m, y=2.0) with timed spikes & overhead crushers
        acc.box(-14f, -8f, 1668f, 14f, 2.0f, 1765f, BlockMaterial3D.DARK_SLATE)
        acc.hazards.add(
            Hazard3D(
                id = 501,
                kind = HazardKind3D.TIMED_SPIKE,
                baseX = 0f,
                baseY = 2.0f,
                baseZ = 1692f,
                halfW = 8.5f,
                height = 2.2f,
                halfD = 2.5f,
                cycleSec = 3.0f,
                activeStartFraction = 0.48f,
                activeEndFraction = 0.82f
            )
        )
        acc.hazards.add(
            Hazard3D(
                id = 502,
                kind = HazardKind3D.CRUSHER,
                baseX = 0f,
                baseY = 11.0f,
                baseZ = 1726f,
                halfW = 5.5f,
                height = 4.2f,
                halfD = 3.5f,
                cycleSec = 3.2f,
                activeStartFraction = 0.45f,
                activeEndFraction = 0.72f,
                dropHeightY = 9.0f
            )
        )
        acc.wallTorch(-13f, 6.5f, 1705f)
        acc.wallTorch(13f, 6.5f, 1705f)

        // Pressure Plate & Timed Door Chamber (1765..1860m, y=2.0)
        acc.box(-18f, -8f, 1765f, 18f, 2.0f, 1860f, BlockMaterial3D.DARK_SLATE)
        acc.box(-18f, 22f, 1765f, 18f, 26f, 1860f, BlockMaterial3D.DARK_SLATE)
        // Left wall has cracked secret entrance at z=1785..1805
        acc.box(-22f, -8f, 1765f, -18f, 22f, 1782f, BlockMaterial3D.DARK_BRICK)
        acc.box(-22f, -8f, 1808f, -18f, 22f, 1860f, BlockMaterial3D.DARK_BRICK)
        acc.box(-22f, 10f, 1782f, -18f, 22f, 1808f, BlockMaterial3D.DARK_BRICK)
        acc.box(18f, -8f, 1765f, 22f, 22f, 1860f, BlockMaterial3D.DARK_BRICK)

        // Secret Area #2 ("Sunken Reliquary") behind Cracked Stone Wall at x=-18..20
        acc.breakables.add(
            BreakableProp3D(
                id = 501,
                x = -19.5f,
                y = 2.0f,
                z = 1795f,
                halfW = 1.6f,
                height = 8.0f,
                halfD = 12.5f,
                material = BlockMaterial3D.CRACKED_STONE,
                maxHp = 2f
            )
        )
        acc.box(-46f, -8f, 1765f, -22f, 2.0f, 1825f, BlockMaterial3D.MOSS_STONE)
        acc.box(-46f, 18f, 1765f, -20f, 22f, 1825f, BlockMaterial3D.DARK_SLATE)
        acc.box(-50f, -8f, 1760f, -46f, 22f, 1830f, BlockMaterial3D.DARK_BRICK)
        acc.box(-46f, -8f, 1760f, -22f, 22f, 1765f, BlockMaterial3D.DARK_BRICK)
        acc.box(-46f, -8f, 1825f, -22f, 22f, 1830f, BlockMaterial3D.DARK_BRICK)
        acc.wallTorch(-35f, 6.5f, 1795f)
        acc.secrets.add(
            SecretZone3D(
                id = 2,
                number = 2,
                title = "Sunken Reliquary",
                x = -35f,
                y = 2.0f,
                z = 1795f,
                radius = 10f,
                bonusCoins = 14,
                bonusXp = 85
            )
        )
        acc.coinRow(-38f, 3.4f, 1780f, 9f, 4)

        // Pressure Plate & Timed Door blocking corridor at z=1844
        acc.pressurePlates.add(
            PressurePlate3D(
                id = 1,
                x = 7.5f,
                y = 2.0f,
                z = 1805f,
                radius = 3.0f,
                targetDoorIds = listOf(1)
            )
        )
        acc.box(-18f, 2.0f, 1842f, -6.5f, 22f, 1848f, BlockMaterial3D.DARK_BRICK)
        acc.box(6.5f, 2.0f, 1842f, 18f, 22f, 1848f, BlockMaterial3D.DARK_BRICK)
        acc.box(-6.5f, 13.5f, 1842f, 6.5f, 22f, 1848f, BlockMaterial3D.DARK_BRICK)
        acc.timedDoors.add(
            TimedDoor3D(
                id = 1,
                minX = -6.5f,
                minY = 2.0f,
                minZ = 1843f,
                maxX = 6.5f,
                maxY = 13.5f,
                maxZ = 1847f,
                openDurationSec = 9.0f
            )
        )

        // Underground Combat Hall (1860..2005m, y=2.0) + Encounter #5 + Optional Golden Gate
        acc.box(-24f, -8f, 1860f, 24f, 2.0f, 2005f, BlockMaterial3D.DARK_SLATE)
        acc.box(-24f, 22f, 1860f, 24f, 26f, 2050f, BlockMaterial3D.DARK_SLATE)
        acc.box(-28f, -8f, 1860f, -24f, 22f, 2005f, BlockMaterial3D.DARK_BRICK)
        acc.box(24f, -8f, 1860f, 28f, 22f, 1916f, BlockMaterial3D.DARK_BRICK)
        acc.box(24f, -8f, 1938f, 28f, 22f, 2005f, BlockMaterial3D.DARK_BRICK)
        acc.box(24f, 14f, 1916f, 28f, 22f, 1938f, BlockMaterial3D.DARK_BRICK)
        acc.box(-24f, -8f, 2005f, -13f, 22f, 2050f, BlockMaterial3D.DARK_BRICK)
        acc.box(13f, -8f, 2005f, 24f, 22f, 2050f, BlockMaterial3D.DARK_BRICK)

        acc.wallTorch(-22f, 7f, 1895f)
        acc.wallTorch(22f, 7f, 1895f)
        acc.wallTorch(-22f, 7f, 1965f)
        acc.wallTorch(22f, 7f, 1965f)

        // Encounter 5: Difficult 4-enemy dungeon squad
        acc.enemySpawns.addAll(
            listOf(
                Enemy3DSpawn(501, false, BasicEnemyArchetype.SKIRMISHER, -11f, 2f, 1905f, 7f, 5, PI.toFloat(), 4),
                Enemy3DSpawn(502, false, BasicEnemyArchetype.SKIRMISHER, 11f, 2f, 1912f, 7f, 5, PI.toFloat(), 4),
                Enemy3DSpawn(503, false, BasicEnemyArchetype.BRUTE, -5f, 2f, 1952f, 9f, 5, PI.toFloat(), 7),
                Enemy3DSpawn(504, false, BasicEnemyArchetype.SENTINEL, 7f, 2f, 1962f, 9f, 5, PI.toFloat(), 5)
            )
        )

        // Optional Golden Gate on east wall (x=24..27, z=1916..1938), Switch #2 tucked behind crates
        acc.breakables.add(
            BreakableProp3D(
                id = 502,
                x = 20.5f,
                y = 2.0f,
                z = 1888f,
                halfW = 2.2f,
                height = 3.8f,
                halfD = 3.2f,
                material = BlockMaterial3D.CRATE_WOOD,
                maxHp = 2f
            )
        )
        acc.switches.add(AncientSwitch3D(id = 2, x = 21.0f, y = 2.0f, z = 1888f, targetGateId = 2))
        acc.gates.add(
            Gate3D(
                id = 2,
                kind = GateKind3D.GOLDEN,
                title = "Golden Vault Gate",
                minX = 24.0f,
                minY = 2.0f,
                minZ = 1916f,
                maxX = 27.5f,
                maxY = 14.0f,
                maxZ = 1938f,
                requiredSwitchIds = listOf(2)
            )
        )

        // Optional Golden Vault Treasure Room & Secret Area #3 (~260m optional wing!)
        acc.box(27.5f, -8f, 1898f, 64f, 2.0f, 2032f, BlockMaterial3D.RUINS_STONE)
        acc.box(27.5f, 20f, 1898f, 64f, 24f, 2032f, BlockMaterial3D.DARK_SLATE)
        acc.box(64f, -8f, 1894f, 68f, 24f, 2036f, BlockMaterial3D.DARK_BRICK)
        acc.box(27.5f, -8f, 1894f, 64f, 24f, 1898f, BlockMaterial3D.DARK_BRICK)
        acc.box(27.5f, -8f, 2032f, 64f, 24f, 2036f, BlockMaterial3D.DARK_BRICK)
        acc.box(46f, 2.0f, 1955f, 56f, 5.2f, 1975f, BlockMaterial3D.GOLD_TRIM)
        acc.wallTorch(38f, 7f, 1912f)
        acc.wallTorch(58f, 7f, 1965f)
        acc.wallTorch(38f, 7f, 2018f)
        acc.secrets.add(
            SecretZone3D(
                id = 3,
                number = 3,
                title = "Vault of the Sun Wyrm",
                x = 51f,
                y = 5.2f,
                z = 1965f,
                radius = 12f,
                bonusCoins = 20,
                bonusXp = 120
            )
        )
        acc.coinRow(40f, 3.4f, 1922f, 16f, 5)
        acc.coin(51f, 6.8f, 1965f, coinValue = 8, xpValue = 60, isCrystal = true)

        // Exit ramp ascending from Underground Temple out to Section 6 (2005..2050m: y=2.0 -> 8.0)
        acc.ramp(-13f, 13f, 2005f, 2050f, 2.0f, 8.0f, -8f, BlockMaterial3D.STONE)
    }
}
