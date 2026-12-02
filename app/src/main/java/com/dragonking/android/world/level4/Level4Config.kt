package com.dragonking.android.world.level4

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.world.LevelConfig

object Level4Config {
    val config = LevelConfig(
        id = "level-4",
        name = "Shattered Abyss",
        folderPath = "levels/level-4",
        tileSize = GameConstants.TILE_SIZE,
        rows = 62,
        cols = 170,
        spawnX = 28f,
        spawnRow = 59,
        floatingPlatformMinRow = 18,
        floatingPlatformMaxRow = 54,
        defaultDragonId = "red-dragon",
        parTimeSeconds = 180,
        biome = LevelBiome.SHATTERED_ABYSS,
        requireBossDefeat = true,
        bossId = "VORAK",
        bossSpawnCol = 146f,
        bossSpawnRow = 29f,
        bossTriggerCol = 128f,
        bossArenaMinCol = 118f,
        bossArenaMaxCol = 160f,
        bossPursuitMinCol = 112f
    )
}
