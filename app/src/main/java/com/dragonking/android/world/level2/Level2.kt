package com.dragonking.android.world.level2

import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelConfig

/**
 * Initializer module mirroring `levels/level-2/index.ts`.
 */
object Level2 : GameLevel {
    override val config: LevelConfig = Level2Config.config
    override val rows: List<String> = Level2Layout.rows

    override fun createGrid(): Array<Array<TileType>> = Level2Layout.createGrid()

    override fun createEnemies(): MutableList<BasicEnemy> = Level2Layout.createEnemies()

    override fun createMovingPlatforms(): MutableList<MovingPlatform> = Level2Layout.createMovingPlatforms()
}
