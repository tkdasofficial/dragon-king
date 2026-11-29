package com.dragonking.android.world.level1

import com.dragonking.android.core.GameConstants
import com.dragonking.android.world.LevelConfig

/**
 * Kotlin counterpart of `levels/level-1/config.ts`.
 */
object Level1Config {
    val config = LevelConfig(
        id = "level-1",
        name = "Emerald Foothills",
        folderPath = "levels/level-1",
        tileSize = GameConstants.TILE_SIZE,
        rows = 12,
        cols = 110,
        spawnX = 28f,
        spawnRow = 10,
        floatingPlatformMinRow = 4,
        floatingPlatformMaxRow = 6,
        defaultDragonId = "red-dragon",
        parTimeSeconds = 60
    )
}
