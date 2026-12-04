package com.dragonking.android.world.level4

import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig
import com.dragonking.android.world.AirPocketConfig
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.CrusherConfig
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.GlideZoneConfig
import com.dragonking.android.world.HiddenBladeConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.MovingPlatformConfig
import com.dragonking.android.world.WaterZoneConfig
import com.dragonking.android.world.WindZoneConfig

object Level4 : BlueprintGameLevel(
    LevelBlueprint(
        config = LevelConfig(
            id = "level-4",
            name = "Shattered Abyss",
            folderPath = "world/level4",
            tileSize = GameConstants.TILE_SIZE,
            rows = 12,
            cols = 92,
            spawnX = 32f,
            spawnRow = 9,
            floatingPlatformMinRow = 4,
            floatingPlatformMaxRow = 7,
            defaultDragonId = "red-dragon",
            parTimeSeconds = 120,
            biome = LevelBiome.SHATTERED_ABYSS,
            requireEliteDefeat = false,
            requireBossDefeat = true,
            bossId = BossRegistry.VORAK.id,
            bossSpawnCol = 78f,
            bossSpawnRow = 9f,
            bossTriggerCol = 66f,
            bossArenaMinCol = 62f,
            bossArenaMaxCol = 87f,
            bossPursuitMinCol = 56f
        ),
        rows = listOf(
            //        1         2         3         4         5         6         7         8         9
            //234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901
            "............................................................................................", // 0
            "............................................................................................", // 1
            "............................................................................................", // 2
            "............................................................................................", // 3
            "......................................*.*...................................................", // 4
            ".....................................SSSSS..................................................", // 5
            ".......*.*.......................................*.*........................................", // 6
            "......SSSSS.......*.*...........................SSSSS.......................................", // 7
            ".................SSSSS......................................................................", // 8
            "....B......K.............*...*..........P.....B........*...........B............B......F....", // 9
            "SSSSSSSSSSSSSS...........SSSSSSSS..SSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSS", // 10
            "SSSSSSSSSSSSSS..SSSSSSS..SSSSSSSS..SSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSS"  // 11
        ),
        enemySpawns = listOf(
            EnemySpawnConfig(
                id = 1,
                col = 10,
                row = 9,
                patrolMinCol = 7,
                patrolMaxCol = 13,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
            ),
            EnemySpawnConfig(
                id = 2,
                col = 28,
                row = 9,
                patrolMinCol = 25,
                patrolMaxCol = 32,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
            )
        ),
        eliteEnemySpawns = listOf(
            EliteEnemySpawnConfig(
                id = 1,
                col = 52,
                row = 9,
                patrolMinCol = 48,
                patrolMaxCol = 56,
                facingRight = false,
                config = EliteEnemyConfig.defaultElite()
            )
        ),
        movingPlatforms = listOf(
            MovingPlatformConfig(
                id = 1,
                startCol = 33f,
                startRow = 9.0f,
                widthTiles = 2f,
                minCol = 33f,
                maxCol = 35f,
                minRow = 8.0f,
                maxRow = 9.5f,
                speedX = 22f,
                speedY = 16f
            )
        ),
        waterZones = listOf(
            WaterZoneConfig(
                id = 1,
                col = 14f,
                row = 8.5f,
                widthTiles = 11f,
                heightTiles = 2.5f,
                currentVx = -10f,
                airPockets = listOf(
                    AirPocketConfig(col = 19.5f, row = 9.5f, radiusPx = 18f)
                )
            )
        ),
        windZones = listOf(
            WindZoneConfig(
                id = 1,
                col = 36f,
                row = 3f,
                widthTiles = 7f,
                heightTiles = 7f,
                dirX = 0.2f,
                dirY = -1.0f,
                strength = 195f,
                isStorm = true
            )
        ),
        glideZones = listOf(
            GlideZoneConfig(
                id = 1,
                col = 43f,
                row = 4f,
                widthTiles = 4f,
                heightTiles = 6f,
                liftMultiplier = 1.15f
            )
        ),
        crushers = listOf(
            CrusherConfig(
                id = 1,
                col = 45f,
                row = 4f,
                widthTiles = 2f,
                heightTiles = 2f,
                travelTiles = 4f
            )
        ),
        hiddenBlades = listOf(
            HiddenBladeConfig(
                id = 1,
                col = 59f,
                row = 9f
            )
        ),
        destructibles = listOf(
            DestructibleConfig(
                id = 1,
                col = 64f,
                row = 8f,
                widthTiles = 1.5f,
                heightTiles = 2f,
                material = DestructibleMaterial.ABYSSAL_CRYSTAL,
                maxIntegrity = 6f
            ),
            DestructibleConfig(
                id = 2,
                col = 72f,
                row = 8f,
                widthTiles = 1.5f,
                heightTiles = 2f,
                material = DestructibleMaterial.ABYSSAL_CRYSTAL,
                maxIntegrity = 6f
            ),
            DestructibleConfig(
                id = 3,
                col = 83f,
                row = 8f,
                widthTiles = 1.5f,
                heightTiles = 2f,
                material = DestructibleMaterial.STONE,
                maxIntegrity = 7f
            )
        )
    )
)
