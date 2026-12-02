package com.dragonking.android.world.level5

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.world.LevelConfig

object Level5Config {
    val config = LevelConfig(
        id = "level-5",
        name = "The Cinderheart Crucible",
        folderPath = "levels/level-5",
        tileSize = GameConstants.TILE_SIZE,
        rows = 70,
        cols = 200,
        spawnX = 28f,
        spawnRow = 62,
        floatingPlatformMinRow = 14,
        floatingPlatformMaxRow = 60,
        defaultDragonId = "red-dragon",
        parTimeSeconds = 240,
        biome = LevelBiome.CINDERHEART_CRUCIBLE,
        requireEliteDefeat = true,
        requireBossDefeat = false,
        bossId = null
    )
}
