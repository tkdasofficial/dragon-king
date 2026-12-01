package com.dragonking.android.world.level1

import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelLayoutParser

/**
 * Data-driven layout blueprint for Level 1 ("Emerald Foothills").
 * Defines platforms, high floating blocks (rows 3..6), coins, obstacles, Silver/Golden gates,
 * and enemy spawn patrols without duplicating grid or AI logic.
 */
object Level1Layout {
    val rows: List<String> = listOf(
        "..............................................................................................................",
        "..............................................................................................................",
        "..............................**.....................*........................................................",
        ".............................*..*...................*.*...............*.*.....................................",
        "......***........**..........MMMM...................MMM......**.......MMM........**.................***.......",
        "......MMM.......MMMM..................**..........*..........MM.................MMMM......**........MMM.......",
        ".......................**.............MM..........S.........*...*.........................MM*.................",
        "............*.....................................S.........................C.....................S.....F.....",
        "...............................S............C.....S..................S......C.....................S....SSS....",
        "...B...S.........E..........^^.S.P..........C.B...S.....P...........SS......C....E..P..B........B.S...SDDD....",
        "GGGGGGGGGGG...GGGGGGGG....GGGGGGGGGG......GGGGGGGGGGGGGGGGG.......GGGG^^^GGGGGGGGGGGGGGGG.....GGGGGGGGGGGGGGGG",
        "DDDDDDDDDDD...DDDDDDDD....DDDDDDDDDD......DDDDDDDDDDDDDDDDD.......DDDDDDDDDDDDDDDDDDDDDDD.....DDDDDDDDDDDDDDDD"
    )

    val enemySpawns: List<EnemySpawnConfig> = listOf(
        EnemySpawnConfig(
            id = 1,
            col = 17,
            row = 9,
            patrolMinCol = 14,
            patrolMaxCol = 21,
            facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 2,
            col = 81,
            row = 9,
            patrolMinCol = 73,
            patrolMaxCol = 83,
            facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        )
    )

    val blueprint = LevelBlueprint(
        config = Level1Config.config,
        rows = rows,
        enemySpawns = enemySpawns
    )

    fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(rows)

    fun createEnemies(): MutableList<BasicEnemy> = LevelLayoutParser.createEnemies(enemySpawns)
}
