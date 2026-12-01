package com.dragonking.android.world.level4

import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.world.AirPocketConfig
import com.dragonking.android.world.CollapsingPlatformConfig
import com.dragonking.android.world.CrusherConfig
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.FallingRockConfig
import com.dragonking.android.world.GlideZoneConfig
import com.dragonking.android.world.HiddenBladeConfig
import com.dragonking.android.world.LockedGateConfig
import com.dragonking.android.world.MovingPlatformConfig
import com.dragonking.android.world.PressurePlateConfig
import com.dragonking.android.world.RotatingBladeConfig
import com.dragonking.android.world.SwingingHazardConfig
import com.dragonking.android.world.SwitchConfig
import com.dragonking.android.world.TimedDoorConfig
import com.dragonking.android.world.WaterZoneConfig
import com.dragonking.android.world.WindZoneConfig

/**
 * Enemy spawns (27 regular enemies across Sections 1-6) and all 12 Torture Mechanisms,
 * Destructibles, Water/Tide Zones, Glide Zones, and Cyclic Wind/Storm Zones for Level 4.
 */
object Level4EntitiesAndHazards {
    private fun guard(id: Int, col: Int, row: Int, minCol: Int, maxCol: Int, right: Boolean = false) =
        EnemySpawnConfig(
            id = id, col = col, row = row, patrolMinCol = minCol, patrolMaxCol = maxCol, facingRight = right,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        )

    private fun skirmisher(id: Int, col: Int, row: Int, minCol: Int, maxCol: Int, right: Boolean = false) =
        EnemySpawnConfig(
            id = id, col = col, row = row, patrolMinCol = minCol, patrolMaxCol = maxCol, facingRight = right,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        )

    private fun brute(id: Int, col: Int, row: Int, minCol: Int, maxCol: Int, right: Boolean = false) =
        EnemySpawnConfig(
            id = id, col = col, row = row, patrolMinCol = minCol, patrolMaxCol = maxCol, facingRight = right,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        )

    private fun sentinel(id: Int, col: Int, row: Int, minCol: Int, maxCol: Int, right: Boolean = false) =
        EnemySpawnConfig(
            id = id, col = col, row = row, patrolMinCol = minCol, patrolMaxCol = maxCol, facingRight = right,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        )

    val enemySpawns: List<EnemySpawnConfig> = listOf(
        // Section 1: Forsaken Entrance (3)
        guard(1, col = 19, row = 62, minCol = 16, maxCol = 23),
        skirmisher(2, col = 33, row = 75, minCol = 29, maxCol = 39),
        guard(3, col = 51, row = 93, minCol = 46, maxCol = 56),

        // Section 2: The Vertical Ruins (5)
        guard(4, col = 72, row = 109, minCol = 67, maxCol = 77),
        brute(5, col = 86, row = 109, minCol = 80, maxCol = 90),
        skirmisher(6, col = 75, row = 75, minCol = 70, maxCol = 82),
        sentinel(7, col = 106, row = 63, minCol = 99, maxCol = 113),
        guard(8, col = 102, row = 21, minCol = 95, maxCol = 110),

        // Section 3: The Voidfall (4)
        skirmisher(9, col = 136, row = 45, minCol = 132, maxCol = 140),
        sentinel(10, col = 158, row = 67, minCol = 154, maxCol = 162),
        guard(11, col = 139, row = 85, minCol = 134, maxCol = 144),
        brute(12, col = 166, row = 103, minCol = 158, maxCol = 171),

        // Section 4: The Drowned Depths (4)
        guard(13, col = 180, row = 103, minCol = 178, maxCol = 183),
        skirmisher(14, col = 209, row = 95, minCol = 207, maxCol = 211),
        sentinel(15, col = 229, row = 107, minCol = 228, maxCol = 230),
        brute(16, col = 234, row = 93, minCol = 233, maxCol = 235),

        // Section 5: The Torture Mechanism (6)
        guard(17, col = 242, row = 93, minCol = 240, maxCol = 244),
        sentinel(18, col = 256, row = 81, minCol = 250, maxCol = 261),
        skirmisher(19, col = 259, row = 93, minCol = 257, maxCol = 264),
        brute(20, col = 276, row = 93, minCol = 274, maxCol = 281),
        skirmisher(21, col = 289, row = 93, minCol = 287, maxCol = 294),
        guard(22, col = 300, row = 93, minCol = 298, maxCol = 302),

        // Section 6: Ascension of the Abyss (5)
        skirmisher(23, col = 315, row = 93, minCol = 310, maxCol = 319),
        guard(24, col = 329, row = 75, minCol = 325, maxCol = 334),
        sentinel(25, col = 345, row = 65, minCol = 340, maxCol = 349),
        brute(26, col = 355, row = 55, minCol = 351, maxCol = 359),
        skirmisher(27, col = 362, row = 49, minCol = 358, maxCol = 365)
    )

    val movingPlatforms: List<MovingPlatformConfig> = listOf(
        // Section 2 lift inside Vertical Ruins shaft
        MovingPlatformConfig(id = 1, startCol = 85f, startRow = 89f, widthTiles = 3f, minCol = 84f, maxCol = 86f, minRow = 77f, maxRow = 91f, speedX = 0f, speedY = 36f),
        // Section 2 upper bridge lift
        MovingPlatformConfig(id = 2, startCol = 78f, startRow = 52f, widthTiles = 3f, minCol = 72f, maxCol = 88f, minRow = 52f, maxRow = 52f, speedX = 42f, speedY = 0f),
        // Section 5 Trap #11: Torture hall moving overhead catwalk lift
        MovingPlatformConfig(id = 3, startCol = 249f, startRow = 83f, widthTiles = 3f, minCol = 248f, maxCol = 260f, minRow = 83f, maxRow = 83f, speedX = 38f, speedY = 0f),
        // Section 6 ascension elevator assist
        MovingPlatformConfig(id = 4, startCol = 335f, startRow = 76f, widthTiles = 3f, minCol = 335f, maxCol = 335f, minRow = 62f, maxRow = 78f, speedX = 0f, speedY = 38f)
    )

    val collapsingPlatforms: List<CollapsingPlatformConfig> = listOf(
        // Section 5 Trap #1: False Floors (rapid drop once stepped on)
        CollapsingPlatformConfig(id = 1, col = 244f, row = 94f, widthTiles = 2f, shakeDelay = 0.20f, respawnDelay = 2.4f, isFalseFloor = true),
        CollapsingPlatformConfig(id = 2, col = 247f, row = 94f, widthTiles = 2f, shakeDelay = 0.22f, respawnDelay = 2.4f, isFalseFloor = true),
        // Section 5 Trap #5: Collapsing Bridges
        CollapsingPlatformConfig(id = 3, col = 268f, row = 94f, widthTiles = 3f, shakeDelay = 0.52f, respawnDelay = 2.5f, isFalseFloor = false),
        CollapsingPlatformConfig(id = 4, col = 285f, row = 94f, widthTiles = 3f, shakeDelay = 0.48f, respawnDelay = 2.5f, isFalseFloor = false),
        // Section 3 Voidfall crumbling drop ledge
        CollapsingPlatformConfig(id = 5, col = 148f, row = 58f, widthTiles = 2f, shakeDelay = 0.45f, respawnDelay = 2.2f, isFalseFloor = false)
    )

    val swingingHazards: List<SwingingHazardConfig> = listOf(
        // Section 3 Voidfall chain pendulum
        SwingingHazardConfig(id = 1, pivotCol = 146f, pivotRow = 34f, lengthTiles = 4.2f, maxAngleRad = 0.74f, speedRadPerSec = 2.4f),
        // Section 5 Trap #6: Chain Traps
        SwingingHazardConfig(id = 2, pivotCol = 260f, pivotRow = 82f, lengthTiles = 5.0f, maxAngleRad = 0.72f, speedRadPerSec = 2.5f, phaseOffset = 0.3f),
        SwingingHazardConfig(id = 3, pivotCol = 278f, pivotRow = 82f, lengthTiles = 5.0f, maxAngleRad = 0.76f, speedRadPerSec = 2.7f, phaseOffset = 1.6f),
        SwingingHazardConfig(id = 4, pivotCol = 294f, pivotRow = 82f, lengthTiles = 4.8f, maxAngleRad = 0.70f, speedRadPerSec = 2.5f, phaseOffset = 0.9f)
    )

    val fallingRocks: List<FallingRockConfig> = listOf(
        // Section 1 entrance falling stone
        FallingRockConfig(id = 1, col = 24f, startRow = 53f, triggerRangePx = 38f, warningDelay = 0.6f),
        // Section 5 Trap #7: Falling Rocks
        FallingRockConfig(id = 2, col = 254f, startRow = 83f, triggerRangePx = 40f, warningDelay = 0.55f),
        FallingRockConfig(id = 3, col = 280f, startRow = 83f, triggerRangePx = 42f, warningDelay = 0.52f)
    )

    val switches: List<SwitchConfig> = listOf(
        SwitchConfig(id = 1, col = 297, row = 93, targetGateId = 1)
    )

    val lockedGates: List<LockedGateConfig> = listOf(
        LockedGateConfig(id = 1, col = 299, topRow = 89, bottomRow = 93)
    )

    // Section 5 Traps #2, #3, #4, #8, #9, #10, #12
    val crushers: List<CrusherConfig> = listOf(
        // Trap #2: Timed Crushers
        CrusherConfig(id = 1, col = 251f, row = 84f, widthTiles = 2f, heightTiles = 2f, travelTiles = 6.5f, horizontal = false, idleSec = 1.6f, telegraphSec = 0.58f, phaseOffset = 0f),
        CrusherConfig(id = 2, col = 256f, row = 84f, widthTiles = 2f, heightTiles = 2f, travelTiles = 6.5f, horizontal = false, idleSec = 1.6f, telegraphSec = 0.58f, phaseOffset = 0.9f),
        // Trap #8: Moving Crushing Walls (horizontal)
        CrusherConfig(id = 3, col = 273f, row = 89f, widthTiles = 1.5f, heightTiles = 3.5f, travelTiles = 3.2f, horizontal = true, directionSign = 1f, idleSec = 1.7f, telegraphSec = 0.6f, phaseOffset = 0.4f),
        CrusherConfig(id = 4, col = 290f, row = 89f, widthTiles = 1.5f, heightTiles = 3.5f, travelTiles = 3.2f, horizontal = true, directionSign = -1f, idleSec = 1.7f, telegraphSec = 0.6f, phaseOffset = 1.1f),
        // Trap #12: Multi-stage Crusher armed by Pressure Plate 1
        CrusherConfig(id = 5, col = 270f, row = 84f, widthTiles = 2f, heightTiles = 2f, travelTiles = 6.5f, horizontal = false, idleSec = 1.5f, telegraphSec = 0.65f, plateTriggeredOnly = true)
    )

    val hiddenBlades: List<HiddenBladeConfig> = listOf(
        // Trap #3: Hidden Blades
        HiddenBladeConfig(id = 1, col = 253f, row = 94f, retractedSec = 1.6f, warningSec = 0.55f, extendedSec = 0.85f, phaseOffset = 0.2f),
        HiddenBladeConfig(id = 2, col = 262f, row = 94f, retractedSec = 1.6f, warningSec = 0.55f, extendedSec = 0.85f, phaseOffset = 0.95f),
        HiddenBladeConfig(id = 3, col = 282f, row = 94f, retractedSec = 1.5f, warningSec = 0.52f, extendedSec = 0.85f, phaseOffset = 0.5f),
        // Trap #12: Multi-stage blade armed by Pressure Plate 1
        HiddenBladeConfig(id = 4, col = 271f, row = 94f, retractedSec = 1.6f, warningSec = 0.58f, extendedSec = 0.9f, plateTriggeredOnly = true)
    )

    val rotatingBlades: List<RotatingBladeConfig> = listOf(
        // Trap #9: Rotating Saw Blades
        RotatingBladeConfig(id = 1, minCol = 263f, minRow = 91f, maxCol = 267f, maxRow = 91f, radiusPx = 9.5f, travelSpeed = 36f),
        RotatingBladeConfig(id = 2, minCol = 283f, minRow = 84f, maxCol = 289f, maxRow = 84f, radiusPx = 10f, travelSpeed = 42f, phaseOffset = 1.2f),
        // Section 6 storm ascent saw hazard
        RotatingBladeConfig(id = 3, minCol = 342f, minRow = 56f, maxCol = 348f, maxRow = 56f, radiusPx = 9.5f, travelSpeed = 40f, phaseOffset = 0.6f)
    )

    val pressurePlates: List<PressurePlateConfig> = listOf(
        // Trap #4 + #12: Triggers Timed Door 1 AND Multi-Stage Crusher 5 + Blade 4
        PressurePlateConfig(id = 1, col = 266, row = 93, targetDoorIds = listOf(1), targetCrusherIds = listOf(5), targetBladeIds = listOf(4), retriggerCooldownSec = 2.4f),
        // Second pressure plate for Timed Door 2
        PressurePlateConfig(id = 2, col = 291, row = 93, targetDoorIds = listOf(2), targetCrusherIds = emptyList(), targetBladeIds = emptyList(), retriggerCooldownSec = 2.2f)
    )

    val timedDoors: List<TimedDoorConfig> = listOf(
        // Trap #10: Timed Doors
        TimedDoorConfig(id = 1, col = 272, topRow = 89, bottomRow = 93, openDurationSec = 5.2f),
        TimedDoorConfig(id = 2, col = 296, topRow = 89, bottomRow = 93, openDurationSec = 5.2f)
    )

    val waterZones: List<WaterZoneConfig> = listOf(
        // Section 4 WaterZone 1: Flooded Ruins Basin with Tide + Forward Current + Air Pocket Dome
        WaterZoneConfig(
            id = 1, col = 181f, row = 94f, widthTiles = 25f, heightTiles = 23f,
            currentVx = 16f, currentVy = 0f, tideAmplitudeTiles = 0.85f, tidePeriodSec = 6.2f,
            airPockets = listOf(AirPocketConfig(col = 194f, row = 95.5f, radiusPx = 22f))
        ),
        // Section 4 WaterZone 2: Deep Submerged Conduit with Reverse/Updraft Current + Air Pocket
        WaterZoneConfig(
            id = 2, col = 212f, row = 92f, widthTiles = 21f, heightTiles = 25f,
            currentVx = -10f, currentVy = -6f, tideAmplitudeTiles = 0.65f, tidePeriodSec = 5.5f, phaseOffset = 2.0f,
            airPockets = listOf(AirPocketConfig(col = 223f, row = 99f, radiusPx = 22f))
        )
    )

    val glideZones: List<GlideZoneConfig> = listOf(
        // Section 3 Voidfall glide control zone
        GlideZoneConfig(id = 1, col = 127f, row = 24f, widthTiles = 43f, heightTiles = 78f, liftMultiplier = 1.0f),
        // Section 6 Ascension thermal/wind glide zone
        GlideZoneConfig(id = 2, col = 310f, row = 38f, widthTiles = 56f, heightTiles = 58f, liftMultiplier = 1.25f)
    )

    val windZones: List<WindZoneConfig> = listOf(
        // Section 3 mild cross-gust during Voidfall descent
        WindZoneConfig(id = 1, col = 132f, row = 46f, widthTiles = 32f, heightTiles = 32f, dirX = 0.9f, dirY = -0.15f, strength = 68f, cycleSec = 7.0f, activeSec = 3.0f, warningLeadSec = 1.2f, isStorm = false),
        // Section 6 Ascension Updraft Wind (helps lift gliding Dragon)
        WindZoneConfig(id = 2, col = 312f, row = 52f, widthTiles = 22f, heightTiles = 42f, dirX = 0.25f, dirY = -1.0f, strength = 152f, cycleSec = 5.5f, activeSec = 3.8f, warningLeadSec = 1.0f, isStorm = false),
        // Section 6 High-Altitude Abyssal Storm Zone (cyclic headwind + lightning + rain)
        WindZoneConfig(id = 3, col = 334f, row = 36f, widthTiles = 31f, heightTiles = 34f, dirX = -0.88f, dirY = -0.25f, strength = 98f, cycleSec = 7.2f, activeSec = 3.2f, warningLeadSec = 1.25f, isStorm = true, phaseOffset = 1.4f)
    )

    val destructibles: List<DestructibleConfig> = listOf(
        // Section 1 & 2 wooden/stone destructibles
        DestructibleConfig(id = 1, col = 22f, row = 60f, widthTiles = 1.5f, heightTiles = 3f, material = DestructibleMaterial.WOOD, maxIntegrity = 2.5f),
        DestructibleConfig(id = 2, col = 82f, row = 88f, widthTiles = 3f, heightTiles = 1f, material = DestructibleMaterial.WOOD, maxIntegrity = 3.0f, isFloatingPlatform = true),
        DestructibleConfig(id = 3, col = 104f, row = 42f, widthTiles = 2f, heightTiles = 2f, material = DestructibleMaterial.ABYSSAL_CRYSTAL, maxIntegrity = 3.5f, canHurtOnFall = true),

        // Section 6 Promenade breakable barricades (VORAK smashes these when pursuing outside Boss Arena!)
        DestructibleConfig(id = 4, col = 353f, row = 51f, widthTiles = 1.5f, heightTiles = 3f, material = DestructibleMaterial.WOOD, maxIntegrity = 2.8f, blocksBossRoute = true),
        DestructibleConfig(id = 5, col = 364f, row = 47f, widthTiles = 1.5f, heightTiles = 3f, material = DestructibleMaterial.STONE, maxIntegrity = 6.0f, blocksBossRoute = true),

        // Section 7 Boss Arena: multi-material destructible platforms, pillars, barriers & crystals
        DestructibleConfig(id = 6, col = 381f, row = 49f, widthTiles = 3f, heightTiles = 1f, material = DestructibleMaterial.WOOD, maxIntegrity = 2.6f, isFloatingPlatform = true),
        DestructibleConfig(id = 7, col = 389f, row = 45f, widthTiles = 3f, heightTiles = 1f, material = DestructibleMaterial.STONE, maxIntegrity = 6.2f, isFloatingPlatform = true, canHurtOnFall = true),
        DestructibleConfig(id = 8, col = 397f, row = 50f, widthTiles = 1.5f, heightTiles = 4f, material = DestructibleMaterial.STONE, maxIntegrity = 7.5f, blocksBossRoute = true),
        DestructibleConfig(id = 9, col = 403f, row = 43f, widthTiles = 3f, heightTiles = 1f, material = DestructibleMaterial.ABYSSAL_CRYSTAL, maxIntegrity = 4.2f, isFloatingPlatform = true, canHurtOnFall = true),
        DestructibleConfig(id = 10, col = 414f, row = 48f, widthTiles = 3f, heightTiles = 1f, material = DestructibleMaterial.WOOD, maxIntegrity = 2.8f, isFloatingPlatform = true),
        DestructibleConfig(id = 11, col = 420f, row = 50f, widthTiles = 1.5f, heightTiles = 4f, material = DestructibleMaterial.METAL, maxIntegrity = 11.5f, blocksBossRoute = true, breakableByFlame = false, minImpactForce = 2.4f),
        DestructibleConfig(id = 12, col = 426f, row = 45f, widthTiles = 2f, heightTiles = 1f, material = DestructibleMaterial.ABYSSAL_CRYSTAL, maxIntegrity = 4.5f, isFloatingPlatform = true, canHurtOnFall = true)
    )
}
