package com.dragonking.android.world.level2

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.world.LevelConfig

/**
 * Kotlin counterpart of `levels/level-2/config.ts`.
 */
object Level2Config {
    val config = LevelConfig(
        id = "level-2",
        name = "Obsidian Crags",
        folderPath = "levels/level-2",
        tileSize = GameConstants.TILE_SIZE,
        rows = 12,
        cols = 143,
        spawnX = 28f,
        spawnRow = 10,
        floatingPlatformMinRow = 4,
        floatingPlatformMaxRow = 6,
        defaultDragonId = "red-dragon",
        parTimeSeconds = 85,
        biome = LevelBiome.OBSIDIAN_CRAGS
    )
}
