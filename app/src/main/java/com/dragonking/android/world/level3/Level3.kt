package com.dragonking.android.world.level3

import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.CollapsingPlatformConfig
import com.dragonking.android.world.CrusherConfig
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.HiddenBladeConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.LockedGateConfig
import com.dragonking.android.world.PressurePlateConfig
import com.dragonking.android.world.RotatingBladeConfig
import com.dragonking.android.world.SwitchConfig
import com.dragonking.android.world.TimedDoorConfig

object Level3 : BlueprintGameLevel(
    LevelBlueprint(
        config = LevelConfig(
            id = "level-3",
            name = "Forsaken Citadel",
            folderPath = "world/level3",
            tileSize = GameConstants.TILE_SIZE,
            rows = 12,
            cols = 80,
            spawnX = 32f,
            spawnRow = 9,
            floatingPlatformMinRow = 4,
            floatingPlatformMaxRow = 7,
            defaultDragonId = "red-dragon",
            parTimeSeconds = 95,
            biome = LevelBiome.FORSAKEN_CITADEL,
            requireEliteDefeat = true
        ),
        rows = listOf(
            //        1         2         3         4         5         6         7         8
            //234567890123456789012345678901234567890123456789012345678901234567890123456789
            "................................................................................", // 0
            "................................................................................", // 1
            "................................................................................", // 2
            "................................................................................", // 3
            "................*.*.....................................*.*.....................", // 4
            "...............MMMMM...................................MMMMM....................", // 5
            ".......*..........................*.*...........................................", // 6
            "......MMM.............S..........MMMMM............S....................*.*......", // 7
            "......................S........C..................S...................MMMMM.....", // 8
            "....B.........K....B..S..^^....C.....P...B.....K..S......B......*..........F....", // 9
            "MMMMMMMMMMMMMMMMM..MMMMMMMMMM..MMMMMMMMMMMMMMMMM..MMMMMMMMMMMMMMMMMMMMMMMMMMMMMM", // 10
            "SSSSSSSSSSSSSSSSS..SSSSSSSSSS..SSSSSSSSSSSSSSSSS..SSSSSSSSSSSSSSSSSSSSSSSSSSSSSS"  // 11
        ),
        enemySpawns = listOf(
            EnemySpawnConfig(
                id = 1,
                col = 12,
                row = 9,
                patrolMinCol = 9,
                patrolMaxCol = 15,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
            ),
            EnemySpawnConfig(
                id = 2,
                col = 34,
                row = 9,
                patrolMinCol = 31,
                patrolMaxCol = 37,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
            ),
            EnemySpawnConfig(
                id = 3,
                col = 43,
                row = 9,
                patrolMinCol = 41,
                patrolMaxCol = 46,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
            )
        ),
        eliteEnemySpawns = listOf(
            EliteEnemySpawnConfig(
                id = 1,
                col = 62,
                row = 9,
                patrolMinCol = 58,
                patrolMaxCol = 66,
                facingRight = false,
                config = EliteEnemyConfig.defaultElite()
            ),
            EliteEnemySpawnConfig(
                id = 2,
                col = 70,
                row = 9,
                patrolMinCol = 67,
                patrolMaxCol = 74,
                facingRight = false,
                config = EliteEnemyConfig.defaultElite()
            )
        ),
        collapsingPlatforms = listOf(
            CollapsingPlatformConfig(
                id = 1,
                col = 17f,
                row = 10f,
                widthTiles = 2f
            )
        ),
        switches = listOf(
            SwitchConfig(
                id = 1,
                col = 18,
                row = 4,
                targetGateId = 1
            )
        ),
        lockedGates = listOf(
            LockedGateConfig(
                id = 1,
                col = 22,
                topRow = 8,
                bottomRow = 9
            )
        ),
        pressurePlates = listOf(
            PressurePlateConfig(
                id = 1,
                col = 46,
                row = 9,
                targetDoorIds = listOf(1)
            )
        ),
        timedDoors = listOf(
            TimedDoorConfig(
                id = 1,
                col = 50,
                topRow = 8,
                bottomRow = 9,
                openDurationSec = 6.0f
            )
        ),
        crushers = listOf(
            CrusherConfig(
                id = 1,
                col = 28f,
                row = 4f,
                widthTiles = 2f,
                heightTiles = 2f,
                travelTiles = 4f
            )
        ),
        hiddenBlades = listOf(
            HiddenBladeConfig(
                id = 1,
                col = 39f,
                row = 9f
            )
        ),
        rotatingBlades = listOf(
            RotatingBladeConfig(
                id = 1,
                minCol = 52f,
                minRow = 8f,
                maxCol = 56f,
                maxRow = 8f
            )
        ),
        destructibles = listOf(
            DestructibleConfig(
                id = 1,
                col = 59f,
                row = 9f,
                widthTiles = 1f,
                heightTiles = 1f,
                material = DestructibleMaterial.STONE,
                maxIntegrity = 5f
            )
        )
    )
)
