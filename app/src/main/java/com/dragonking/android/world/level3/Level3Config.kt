package com.dragonking.android.world.level3

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.world.LevelConfig

object Level3Config {
    val config = LevelConfig(
        id = "level-3",
        name = "Forsaken Citadel",
        folderPath = "levels/level-3",
        tileSize = GameConstants.TILE_SIZE,
        rows = 12,
        cols = 160,
        spawnX = 28f,
        spawnRow = 10,
        floatingPlatformMinRow = 4,
        floatingPlatformMaxRow = 7,
        defaultDragonId = "red-dragon",
        parTimeSeconds = 110,
        biome = LevelBiome.FORSAKEN_CITADEL,
        requireEliteDefeat = true
    )
}
