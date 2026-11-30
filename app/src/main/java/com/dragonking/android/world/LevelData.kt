package com.dragonking.android.world

import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy

/**
 * Compatibility facade delegating to [LevelRegistry.defaultLevel] (`levels/level-1/`).
 */
object LevelData {
    val TEST_LEVEL_ROWS: List<String>
        get() = LevelRegistry.defaultLevel.rows

    fun createGrid(): Array<Array<TileType>> = LevelRegistry.defaultLevel.createGrid()

    fun createEnemies(): MutableList<BasicEnemy> = LevelRegistry.defaultLevel.createEnemies()
}
