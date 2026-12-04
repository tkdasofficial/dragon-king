package com.dragonking.android.world.level2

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
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.FallingRockConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.MovingPlatformConfig
import com.dragonking.android.world.SwingingHazardConfig

object Level2 : BlueprintGameLevel(
    LevelBlueprint(
        config = LevelConfig(
            id = "level-2",
            name = "Obsidian Crags",
            folderPath = "world/level2",
            tileSize = GameConstants.TILE_SIZE,
            rows = 12,
            cols = 72,
            spawnX = 32f,
            spawnRow = 9,
            floatingPlatformMinRow = 4,
            floatingPlatformMaxRow = 7,
            defaultDragonId = "red-dragon",
            parTimeSeconds = 80,
            biome = LevelBiome.OBSIDIAN_CRAGS,
            requireEliteDefeat = true
        ),
        rows = listOf(
            //        1         2         3         4         5         6         7
            //2345678901234567890123456789012345678901234567890123456789012345678901
            "........................................................................", // 0
            "........................................................................", // 1
            "........................................................................", // 2
            "........................................................................", // 3
            ".................*.*...........................*.*......................", // 4
            "................SSSSS.........................SSSSS.....................", // 5
            "..........*.................................................*.*.........", // 6
            ".........SSS............*.*.......*.*......................SSSSS........", // 7
            ".......................SSSSS.....SSSSS....C.............................", // 8
            "....B.........K.....C........B........P...C..B.........*..........F.....", // 9
            "SSSSSSSSSSSS..SSSSSS...SSSS..SSSS.....SSSSSSSSSSSS..SSSSSSSSSSSSSSSSSSSS", // 10
            "DDDDDDDDDDDD..DDDDDD...DDDD..DDDD.....DDDDDDDDDDDD..DDDDDDDDDDDDDDDDDDDD"  // 11
        ),
        enemySpawns = listOf(
            EnemySpawnConfig(
                id = 1,
                col = 16,
                row = 9,
                patrolMinCol = 14,
                patrolMaxCol = 19,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
            ),
            EnemySpawnConfig(
                id = 2,
                col = 41,
                row = 9,
                patrolMinCol = 39,
                patrolMaxCol = 47,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
            ),
            EnemySpawnConfig(
                id = 3,
                col = 54,
                row = 9,
                patrolMinCol = 52,
                patrolMaxCol = 58,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
            )
        ),
        eliteEnemySpawns = listOf(
            EliteEnemySpawnConfig(
                id = 1,
                col = 62,
                row = 9,
                patrolMinCol = 58,
                patrolMaxCol = 65,
                facingRight = false,
                config = EliteEnemyConfig.defaultElite()
            )
        ),
        movingPlatforms = listOf(
            MovingPlatformConfig(
                id = 1,
                startCol = 20.5f,
                startRow = 9.0f,
                widthTiles = 2.0f,
                minCol = 20.0f,
                maxCol = 22.5f,
                minRow = 8.0f,
                maxRow = 9.5f,
                speedX = 24f,
                speedY = 18f
            )
        ),
        collapsingPlatforms = listOf(
            CollapsingPlatformConfig(
                id = 1,
                col = 27f,
                row = 10f,
                widthTiles = 2f
            ),
            CollapsingPlatformConfig(
                id = 2,
                col = 33.5f,
                row = 10f,
                widthTiles = 2f
            )
        ),
        swingingHazards = listOf(
            SwingingHazardConfig(
                id = 1,
                pivotCol = 49.5f,
                pivotRow = 3.5f,
                lengthTiles = 4.2f
            )
        ),
        fallingRocks = listOf(
            FallingRockConfig(
                id = 1,
                col = 25f,
                startRow = 2f
            ),
            FallingRockConfig(
                id = 2,
                col = 56f,
                startRow = 2f
            )
        ),
        destructibles = listOf(
            DestructibleConfig(
                id = 1,
                col = 45f,
                row = 9f,
                widthTiles = 1f,
                heightTiles = 1f,
                material = DestructibleMaterial.STONE,
                maxIntegrity = 4f
            )
        )
    )
)
