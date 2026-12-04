package com.dragonking.android.world.level1

import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.GlideZoneConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.MovingPlatformConfig

object Level1 : BlueprintGameLevel(
    LevelBlueprint(
        config = LevelConfig(
            id = "level-1",
            name = "Sunlit Citadel",
            folderPath = "world/level1",
            tileSize = GameConstants.TILE_SIZE,
            rows = 12,
            cols = 64,
            spawnX = 32f,
            spawnRow = 9,
            floatingPlatformMinRow = 5,
            floatingPlatformMaxRow = 7,
            defaultDragonId = "red-dragon",
            parTimeSeconds = 65,
            biome = LevelBiome.EMERALD_FOOTHILLS
        ),
        rows = listOf(
            //        1         2         3         4         5         6
            //234567890123456789012345678901234567890123456789012345678901234
            "................................................................", // 0
            "................................................................", // 1
            "................................................................", // 2
            "................................................................", // 3
            "................................................................", // 4
            ".............*.*.................*.*..............*.*...........", // 5
            "............GGGG................GGGGG............GGGG...........", // 6
            ".......*...........*.*.................................*........", // 7
            "......GGG.........GGGGG....C..........*...*...........GGG.......", // 8
            "....B.....C....*...........C.....P....B...B....*..........F.....", // 9
            "GGGGGGGGGGGGGGGGGG.....GGGGGGGGGGGGGGGGGGGGG..GGGGGGGGGGGGGGGGGG", // 10
            "DDDDDDDDDDDDDDDDDD.....DDDDDDDDDDDDDDDDDDDDD..DDDDDDDDDDDDDDDDDD"  // 11
        ),
        enemySpawns = listOf(
            EnemySpawnConfig(
                id = 1,
                col = 14,
                row = 9,
                patrolMinCol = 11,
                patrolMaxCol = 16,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
            ),
            EnemySpawnConfig(
                id = 2,
                col = 30,
                row = 9,
                patrolMinCol = 28,
                patrolMaxCol = 32,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
            ),
            EnemySpawnConfig(
                id = 3,
                col = 51,
                row = 9,
                patrolMinCol = 48,
                patrolMaxCol = 55,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
            )
        ),
        movingPlatforms = listOf(
            MovingPlatformConfig(
                id = 1,
                startCol = 19f,
                startRow = 9.5f,
                widthTiles = 2.5f,
                minCol = 18.5f,
                maxCol = 21.5f,
                minRow = 9.5f,
                maxRow = 9.5f,
                speedX = 32f
            )
        ),
        destructibles = listOf(
            DestructibleConfig(
                id = 1,
                col = 25f,
                row = 9f,
                widthTiles = 1f,
                heightTiles = 1f,
                material = DestructibleMaterial.WOOD,
                maxIntegrity = 2.5f
            )
        ),
        glideZones = listOf(
            GlideZoneConfig(
                id = 1,
                col = 44f,
                row = 6f,
                widthTiles = 3f,
                heightTiles = 4f,
                liftMultiplier = 1.0f
            )
        )
    )
)
