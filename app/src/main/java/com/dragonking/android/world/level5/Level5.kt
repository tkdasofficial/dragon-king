package com.dragonking.android.world.level5

import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.ForgeCartConfig
import com.dragonking.android.world.LavaChannelConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.QuirkLauncherConfig
import com.dragonking.android.world.RotatingHammerConfig
import com.dragonking.android.world.SluiceGateConfig
import com.dragonking.android.world.SluiceSwitchConfig
import com.dragonking.android.world.SteamVentConfig
import com.dragonking.android.world.ThermalUpdraftConfig

object Level5 : BlueprintGameLevel(
    LevelBlueprint(
        config = LevelConfig(
            id = "level-5",
            name = "Cinderheart Crucible",
            folderPath = "world/level5",
            tileSize = GameConstants.TILE_SIZE,
            rows = 12,
            cols = 96,
            spawnX = 32f,
            spawnRow = 9,
            floatingPlatformMinRow = 4,
            floatingPlatformMaxRow = 7,
            defaultDragonId = "red-dragon",
            parTimeSeconds = 135,
            biome = LevelBiome.CINDERHEART_CRUCIBLE,
            requireEliteDefeat = true
        ),
        rows = listOf(
            //        1         2         3         4         5         6         7         8         9
            //2345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345
            "................................................................................................", // 0
            "................................................................................................", // 1
            "................................................................................................", // 2
            "................................................................................................", // 3
            "..........................................*.*...................................................", // 4
            ".........................................SSSSS..................................................", // 5
            ".........*.*.............................................*.*....................*.*.............", // 6
            "........SSSSS............*.*............................SSSSS..................SSSSS............", // 7
            "........................SSSSS...................................................................", // 8
            "....B.........C...................*.*..........P....B..........*......B...................F.....", // 9
            "SSSSSSSSSSSS..SSSSSS..SSSSSSSSSSSSSSSS..SSSSSSSSSSSSSSSSSSSSSSSS..SSSSSSSSSSSSSSSSSSSSSSSSSSSSSS", // 10
            "SSSSSSSSSSSS..SSSSSS..SSSSSSSSSSSSSSSS..SSSSSSSSSSSSSSSSSSSSSSSS..SSSSSSSSSSSSSSSSSSSSSSSSSSSSSS"  // 11
        ),
        enemySpawns = listOf(
            EnemySpawnConfig(
                id = 1,
                col = 10,
                row = 9,
                patrolMinCol = 7,
                patrolMaxCol = 11,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
            ),
            EnemySpawnConfig(
                id = 2,
                col = 31,
                row = 9,
                patrolMinCol = 28,
                patrolMaxCol = 36,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
            ),
            EnemySpawnConfig(
                id = 3,
                col = 57,
                row = 9,
                patrolMinCol = 53,
                patrolMaxCol = 62,
                facingRight = false,
                config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
            )
        ),
        eliteEnemySpawns = listOf(
            EliteEnemySpawnConfig(
                id = 1,
                col = 72,
                row = 9,
                patrolMinCol = 67,
                patrolMaxCol = 77,
                facingRight = false,
                config = EliteEnemyConfig.defaultElite()
            ),
            EliteEnemySpawnConfig(
                id = 2,
                col = 84,
                row = 9,
                patrolMinCol = 79,
                patrolMaxCol = 89,
                facingRight = false,
                config = EliteEnemyConfig.defaultElite()
            )
        ),
        forgeCarts = listOf(
            ForgeCartConfig(
                id = 1,
                minCol = 14f,
                maxCol = 22f,
                railRow = 10f
            )
        ),
        steamVents = listOf(
            SteamVentConfig(
                id = 1,
                col = 25f,
                row = 10f,
                isFireVent = false
            ),
            SteamVentConfig(
                id = 2,
                col = 61f,
                row = 10f,
                isFireVent = true
            )
        ),
        lavaChannels = listOf(
            LavaChannelConfig(
                id = 1,
                col = 38f,
                row = 10.5f,
                widthTiles = 2f,
                heightTiles = 1.5f,
                initiallyActive = true
            )
        ),
        sluiceGates = listOf(
            SluiceGateConfig(
                id = 1,
                col = 37f,
                row = 8f,
                initiallyOpen = false
            )
        ),
        sluiceSwitches = listOf(
            SluiceSwitchConfig(
                id = 1,
                col = 36,
                row = 9,
                targetGateIds = listOf(1),
                targetChannelIds = listOf(1)
            )
        ),
        thermalUpdrafts = listOf(
            ThermalUpdraftConfig(
                id = 1,
                col = 64f,
                row = 4f,
                widthTiles = 2.5f,
                heightTiles = 6f
            )
        ),
        rotatingHammers = listOf(
            RotatingHammerConfig(
                id = 1,
                pivotCol = 51f,
                pivotRow = 4f
            )
        ),
        quirkLaunchers = listOf(
            QuirkLauncherConfig(
                id = 1,
                col = 76f,
                row = 8f
            )
        ),
        destructibles = listOf(
            DestructibleConfig(
                id = 1,
                col = 43f,
                row = 9f,
                widthTiles = 1f,
                heightTiles = 1f,
                material = DestructibleMaterial.METAL,
                maxIntegrity = 7f
            )
        )
    )
)
