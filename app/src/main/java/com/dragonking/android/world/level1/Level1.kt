package com.dragonking.android.world.level1

import com.dragonking.android.core.SlimeEnemy
import com.dragonking.android.core.TileType
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelConfig

/**
 * Initializer module mirroring `levels/level-1/index.ts`.
 */
object Level1 : GameLevel {
    override val config: LevelConfig = Level1Config.config
    override val rows: List<String> = Level1Layout.rows

    override fun createGrid(): Array<Array<TileType>> = Level1Layout.createGrid()

    override fun createSlimes(): MutableList<SlimeEnemy> = Level1Layout.createSlimes()
}
