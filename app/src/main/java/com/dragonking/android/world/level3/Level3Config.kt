package com.dragonking.android.world.level3

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.world.LevelConfig

/**
 * Configuration for Level 3 ("The Forsaken Citadel").
 * 12 rows x 178 cols (2848 px total, 2772 px playable = ~129% of Level 2).
 */
object Level3Config {
    val config = LevelConfig(
        id = "level-3",
        name = "The Forsaken Citadel",
        folderPath = "levels/level-3",
        tileSize = GameConstants.TILE_SIZE,
        rows = 12,
        cols = 178,
        spawnX = 28f,
        spawnRow = 10,
        floatingPlatformMinRow = 2,
        floatingPlatformMaxRow = 9,
        defaultDragonId = "red-dragon",
        parTimeSeconds = 115,
        biome = LevelBiome.FORSAKEN_CITADEL,
        requireEliteDefeat = true
    )
}
