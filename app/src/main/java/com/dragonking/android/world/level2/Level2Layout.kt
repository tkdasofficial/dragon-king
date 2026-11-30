package com.dragonking.android.world.level2

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy

/**
 * Kotlin counterpart of `levels/level-2/layout.ts`.
 * Level 2 ("Obsidian Crags", 12 rows x 143 cols, Golden Gate at col 135):
 * - ~130% playable distance of Level 1 (2148 px vs 1652 px).
 * - Introduces rail-guided Moving Platforms (horizontal ravine gliders and a vertical lift).
 * - Features 7 Basic Enemy warriors (including an elevated stone-bridge sentinel),
 *   3 Silver Checkpoint Gates (cols 49, 80, 105), and risk-reward high moss ledges.
 */
object Level2Layout {
    val rows: List<String> = listOf(
        "...............................................................................................................................................",
        "...............................................................................................................................................",
        "...............................................................................................................................................",
        ".....................................................................................***.......................................................",
        "......***....***...............***...................................................MMM....***................................................",
        ".....MMMM....MMM...............MMM..........................*.B.***..E...*..................MMM................................................",
        ".........................**.................**.............SSSSSSSSSSSSSSSS........................*..*.....**.................................",
        ".............*.*...............*.*.....................*...............................................................***.............F.......",
        ".......S.....................................C...............................................................C........................SSS......",
        "...B...S............C...E..............E....CC.B.P.............E.......^^^..C.B.P.............E..........P..CC...E.........B...E.....SDDD..B...",
        "GGGGGGGGGGGG......GGGGGGGGGGGG.....GGGGGGGGGGGGGGGGGG.....GGGGGGGGGGGGGGGGGGGGGGGGG.......GGGGGGGGG.....GGGGGGGGGGGGGGG...GGGGGGGGGGGGGGGGGGGGG",
        "DDDDDDDDDDDD......DDDDDDDDDDDD.....DDDDDDDDDDDDDDDDDD.....DDDDDDDDDDDDDDDDDDDDDDDDD.......DDDDDDDDD.....DDDDDDDDDDDDDDD...DDDDDDDDDDDDDDDDDDDDD"
    )

    fun createGrid(): Array<Array<TileType>> {
        val height = rows.size
        val width = rows.maxOf { it.length }
        return Array(height) { row ->
            val line = rows[row]
            Array(width) { col ->
                val ch = if (col < line.length) line[col] else '.'
                when (ch) {
                    'G' -> TileType.GRASS_TOP
                    'D' -> TileType.DIRT
                    'S' -> TileType.STONE
                    'M' -> TileType.MOSS_STONE
                    'C' -> TileType.CRATE
                    '^' -> TileType.SPIKE
                    'B' -> TileType.BRAZIER_OFF
                    '*' -> TileType.GEM
                    'P' -> TileType.CHECKPOINT_OFF
                    'F' -> TileType.GOAL
                    else -> TileType.EMPTY
                }
            }
        }
    }

    fun createEnemies(): MutableList<BasicEnemy> {
        val enemies = mutableListOf<BasicEnemy>()
        var nextId = 1
        val ts = GameConstants.TILE_SIZE.toFloat()
        for ((rowIdx, line) in rows.withIndex()) {
            for (colIdx in line.indices) {
                if (line[colIdx] == 'E') {
                    val sx = colIdx * ts
                    val sy = (rowIdx + 1) * ts - BasicEnemy.HEIGHT
                    val patrolCols = when (colIdx) {
                        in 18..29 -> 21 to 28
                        in 35..45 -> 36 to 42
                        in 58..75 -> if (rowIdx <= 6) 61 to 73 else 59 to 68
                        in 90..98 -> 91 to 97
                        in 108..118 -> 110 to 117
                        else -> 124 to 131
                    }
                    enemies.add(
                        BasicEnemy(
                            id = nextId++,
                            x = sx,
                            y = sy,
                            startX = sx,
                            patrolMinX = patrolCols.first * ts + 2f,
                            patrolMaxX = (patrolCols.second + 1) * ts - BasicEnemy.WIDTH - 2f,
                            facingRight = false
                        )
                    )
                }
            }
        }
        return enemies
    }

    fun createMovingPlatforms(): MutableList<MovingPlatform> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return mutableListOf(
            // 1. Ravine 1 horizontal glider (cols 12..17)
            MovingPlatform(
                id = 1,
                x = 12f * ts,
                y = 9f * ts,
                width = 2f * ts,
                height = 10f,
                minX = 12f * ts,
                maxX = 16f * ts,
                minY = 9f * ts,
                maxY = 9f * ts,
                speedX = 40f
            ),
            // 2. Ravine 3 vertical lift (cols 54..55) bridging lower crags to elevated Citadel Bridge
            MovingPlatform(
                id = 2,
                x = 54f * ts,
                y = 9.5f * ts,
                width = 2f * ts,
                height = 10f,
                minX = 54f * ts,
                maxX = 54f * ts,
                minY = 5.5f * ts,
                maxY = 9.5f * ts,
                speedY = 38f,
                startReversed = true
            ),
            // 3. Ravine 4 wide Obsidian Gorge shuttle (cols 83..89)
            MovingPlatform(
                id = 3,
                x = 83f * ts,
                y = 9f * ts,
                width = 2f * ts,
                height = 10f,
                minX = 83f * ts,
                maxX = 88f * ts,
                minY = 9f * ts,
                maxY = 9f * ts,
                speedX = 46f
            ),
            // 4. Ravine 5 elevated shuttle (cols 99..103) leading to Silver Gate 3
            MovingPlatform(
                id = 4,
                x = 102f * ts,
                y = 7f * ts,
                width = 2f * ts,
                height = 10f,
                minX = 99f * ts,
                maxX = 102f * ts,
                minY = 7f * ts,
                maxY = 7f * ts,
                speedX = 42f,
                startReversed = true
            )
        )
    }
}
