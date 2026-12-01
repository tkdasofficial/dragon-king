package com.dragonking.android.world.level3

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.world.CollapsingPlatformConfig
import com.dragonking.android.world.FallingRockConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LockedGateConfig
import com.dragonking.android.world.MovingPlatformConfig
import com.dragonking.android.world.SwingingHazardConfig
import com.dragonking.android.world.SwitchConfig

/**
 * Data-driven layout blueprint for Level 3 ("The Forsaken Citadel", 12 rows x 178 cols,
 * Golden Gate at col 174):
 * - Section 1 (cols 0..35): Broken Entrance — ruined stairs, elevated coin path, falling rock, 2 enemies.
 * - Section 2 (cols 36..74): The Vertical Tower — upward tower climb, vertical lifts, collapsing ledges, 4 enemies, Checkpoint 1 (col 73).
 * - Section 3 (cols 75..111): The Underground Maze — dark stone corridors, spikes, swinging pendulum, switch + locked gate, cracked-stone hidden room, 3 enemies, Checkpoint 2 (col 109).
 * - Section 4 (cols 112..147): The Fallen Crossing — broken upper bridge, collapsing spans, moving glider, swinging pendulum, falling rocks, non-lethal Lower Fall Recovery Route with vertical recovery lift, 4 enemies, Checkpoint 3 (col 145).
 * - Section 5 (cols 148..177): The Final Stronghold — vaulted arena with lit braziers, final collapsing crossing, 2 stronghold guards + 1 Elite Citadel Warden sealing Golden Gate (col 174).
 */
object Level3Layout {
    val rows: List<String> = listOf(
        //0        1         2         3         4         5         6         7         8         9         10        11        12        13        14        15        16        17
        //0123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567
        ".............SSS............................................................SSSSSSSSSSSSSSSSSSSSSSSSSSSSSSS..............SSS.........SSS.....................SSSSSSSSSSSSSSSSSSSSS",
        "............................................................................MMMMMMMMMMMMMMMMMMMMMMMMMMMMMMM..................................................M.MM.MM.MM.MM.MM.MM.S",
        ".............................................................................SSSSSSSSSSS......SSSSSSSSSSSSS......................................................................S",
        "..............................................................................SSSSSSSSSS......SSS........SS......................................................................S",
        "......................****..................................SSSSSSS............SSSSSSSSS......SSSK......KSS......................................................................S",
        "........*.*...**......MMMM..........C**......SSSSSSSS...S........................................K.****CK.......................................................*.*.....***......S",
        "........MMM..MMMM...................SSSS................S...............................SSSS...SSSSSSSSSS...............SSSS............SSSSS...................MMM.....MMM......S",
        "...................................S....................S......................................................................................S........*........................S",
        ".......S..........................SS....................S......................................................................................S........SS.......................S",
        "...B..SS............SSSSSSSSS...B.SSS...................S..............B.P..B....^....^S.......B..........B..P....BSS...*..^....*...^...*......S.P.B....SS....B.....B.....B...FB.S",
        "GGGGGGGG..SSSSSSSS..DDDDDDDDD..SSSSSSSSSS...............S...SSSSSSSS...SSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSMMMMMMMMMMMMMMMMMMMMMMMMMMSSSSS....SS...SSSSSSSSSSSSSSSSSSSSS",
        "DDDDDDDD..SSSSSSSS..DDDDDDDDD..SSSSSSSSSS...............S...SSSSSSSS...SSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSS....SS...SSSSSSSSSSSSSSSSSSSSS"
    )

    val enemySpawns: List<EnemySpawnConfig> = listOf(
        // Section 1: Broken Entrance (Target: 2)
        EnemySpawnConfig(
            id = 1, col = 14, row = 9, patrolMinCol = 11, patrolMaxCol = 16, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 2, col = 24, row = 8, patrolMinCol = 21, patrolMaxCol = 27, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        // Section 2: The Vertical Tower (Target: 4)
        EnemySpawnConfig(
            id = 3, col = 38, row = 9, patrolMinCol = 36, patrolMaxCol = 40, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 4, col = 49, row = 4, patrolMinCol = 46, patrolMaxCol = 51, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),
        EnemySpawnConfig(
            id = 5, col = 63, row = 3, patrolMinCol = 60, patrolMaxCol = 65, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 6, col = 63, row = 9, patrolMinCol = 60, patrolMaxCol = 66, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        ),
        // Section 3: The Underground Maze (Target: 3)
        EnemySpawnConfig(
            id = 7, col = 91, row = 9, patrolMinCol = 88, patrolMaxCol = 93, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 8, col = 99, row = 9, patrolMinCol = 96, patrolMaxCol = 101, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        ),
        EnemySpawnConfig(
            id = 9, col = 104, row = 9, patrolMinCol = 102, patrolMaxCol = 106, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        // Section 4: The Fallen Crossing (Target: 4 — 2 upper bridge, 2 lower recovery route)
        EnemySpawnConfig(
            id = 10, col = 121, row = 5, patrolMinCol = 120, patrolMaxCol = 123, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),
        EnemySpawnConfig(
            id = 11, col = 138, row = 5, patrolMinCol = 136, patrolMaxCol = 140, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 12, col = 120, row = 9, patrolMinCol = 118, patrolMaxCol = 122, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 13, col = 129, row = 9, patrolMinCol = 126, patrolMaxCol = 131, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        ),
        // Section 5: The Final Stronghold (2 guards + 1 Elite Citadel Warden)
        EnemySpawnConfig(
            id = 14, col = 159, row = 9, patrolMinCol = 157, patrolMaxCol = 162, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 15, col = 165, row = 9, patrolMinCol = 162, patrolMaxCol = 167, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 16, col = 170, row = 9, patrolMinCol = 166, patrolMaxCol = 172, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE).copy(
                maxHp = 8,
                chaseSpeed = 88f,
                lungeSpeed = 124f,
                attackCooldown = 0.36f,
                maxComboHits = 3,
                maxGuardHits = 3
            ),
            isElite = true
        )
    )

    val movingPlatformConfigs: List<MovingPlatformConfig> = listOf(
        // Section 2: Vertical Tower Ascent Lift #1
        MovingPlatformConfig(
            id = 1,
            startCol = 41.5f,
            startRow = 9f,
            widthTiles = 2f,
            minCol = 41.5f,
            maxCol = 41.5f,
            minRow = 4.5f,
            maxRow = 9f,
            speedY = 36f,
            startReversed = true
        ),
        // Section 2: Vertical Tower Descent / Ascent Lift #2
        MovingPlatformConfig(
            id = 2,
            startCol = 68.5f,
            startRow = 4f,
            widthTiles = 2f,
            minCol = 68.5f,
            maxCol = 68.5f,
            minRow = 4f,
            maxRow = 9.5f,
            speedY = 36f
        ),
        // Section 4: Fallen Crossing Horizontal Glider
        MovingPlatformConfig(
            id = 3,
            startCol = 128f,
            startRow = 6f,
            widthTiles = 2f,
            minCol = 128f,
            maxCol = 133f,
            minRow = 6f,
            maxRow = 6f,
            speedX = 44f
        ),
        // Section 4: Lower Fall Recovery Vertical Lift (reconnects bottom pathway back to col 143)
        MovingPlatformConfig(
            id = 4,
            startCol = 140.5f,
            startRow = 9f,
            widthTiles = 2f,
            minCol = 140.5f,
            maxCol = 140.5f,
            minRow = 6f,
            maxRow = 9f,
            speedY = 40f,
            startReversed = true
        )
    )

    val collapsingPlatformConfigs: List<CollapsingPlatformConfig> = listOf(
        // Section 2: Tower high gap bridges
        CollapsingPlatformConfig(id = 1, col = 53f, row = 5f, widthTiles = 2f, shakeDelay = 0.50f, respawnDelay = 2.4f),
        CollapsingPlatformConfig(id = 2, col = 57.5f, row = 4.5f, widthTiles = 2f, shakeDelay = 0.50f, respawnDelay = 2.4f),
        // Section 4: Broken Bridge collapsing spans
        CollapsingPlatformConfig(id = 3, col = 117f, row = 6f, widthTiles = 2f, shakeDelay = 0.45f, respawnDelay = 2.4f),
        CollapsingPlatformConfig(id = 4, col = 125f, row = 6f, widthTiles = 2f, shakeDelay = 0.45f, respawnDelay = 2.4f),
        // Section 5: Stronghold approach collapsing spans
        CollapsingPlatformConfig(id = 5, col = 149f, row = 9f, widthTiles = 2f, shakeDelay = 0.46f, respawnDelay = 2.4f),
        CollapsingPlatformConfig(id = 6, col = 154.5f, row = 8f, widthTiles = 2f, shakeDelay = 0.46f, respawnDelay = 2.4f)
    )

    val swingingHazardConfigs: List<SwingingHazardConfig> = listOf(
        // Section 3: Underground Maze spike-corridor pendulum
        SwingingHazardConfig(
            id = 1,
            pivotCol = 83.5f,
            pivotRow = 5f,
            lengthTiles = 4.0f,
            maxAngleRad = 0.78f,
            speedRadPerSec = 2.5f
        ),
        // Section 4: Fallen Crossing chasm pendulum
        SwingingHazardConfig(
            id = 2,
            pivotCol = 131.5f,
            pivotRow = 1f,
            lengthTiles = 4.2f,
            maxAngleRad = 0.74f,
            speedRadPerSec = 2.65f,
            phaseOffset = 1.1f
        )
    )

    val fallingRockConfigs: List<FallingRockConfig> = listOf(
        // Section 1: Ruined gate archway falling stone
        FallingRockConfig(id = 1, col = 14f, startRow = 1f, triggerRangePx = 38f, warningDelay = 0.55f, fallSpeed = 145f),
        // Section 4: Broken Bridge Pier #1 falling stone
        FallingRockConfig(id = 2, col = 122f, startRow = 1f, triggerRangePx = 36f, warningDelay = 0.55f, fallSpeed = 148f),
        // Section 4: Lower Recovery Route / Chasm falling stone
        FallingRockConfig(id = 3, col = 134f, startRow = 1f, triggerRangePx = 38f, warningDelay = 0.55f, fallSpeed = 148f)
    )

    val switchConfigs: List<SwitchConfig> = listOf(
        // Section 3: Switch perched on upper maze alcove opening LockedGate #1
        SwitchConfig(id = 1, col = 89, row = 5, targetGateId = 1)
    )

    val lockedGateConfigs: List<LockedGateConfig> = listOf(
        // Section 3: Sealed iron gate blocking main dungeon passage at col 94
        LockedGateConfig(id = 1, col = 94, topRow = 6, bottomRow = 9)
    )

    val blueprint = LevelBlueprint(
        config = Level3Config.config,
        rows = rows,
        enemySpawns = enemySpawns,
        movingPlatforms = movingPlatformConfigs,
        collapsingPlatforms = collapsingPlatformConfigs,
        swingingHazards = swingingHazardConfigs,
        fallingRocks = fallingRockConfigs,
        switches = switchConfigs,
        lockedGates = lockedGateConfigs
    )
}
