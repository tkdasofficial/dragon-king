package com.dragonking.android.world.level4

import com.dragonking.android.core.LevelBiome
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelConfig

/**
 * Programmatic ASCII map builder for Level 4: "THE SHATTERED ABYSS" (128 rows x 440 cols = 2048 x 7040 px).
 * Features 7 interconnected multi-elevation sections, 5 Silver Gate checkpoints, secret reconnecting paths,
 * vertical shafts, freefall chasm, drowned chambers, torture corridor, wind/storm ascent, and VORAK's Throne Arena.
 */
object Level4Layout {
    const val ROWS = 128
    const val COLS = 440

    private val gridChars: Array<CharArray> by lazy { buildCharGrid() }
    val rows: List<String> by lazy { gridChars.map { String(it) } }

    val blueprint = LevelBlueprint(
        config = LevelConfig(
            id = "level-4",
            name = "The Shattered Abyss",
            folderPath = "world/level4",
            tileSize = 16,
            rows = ROWS,
            cols = COLS,
            spawnX = 32f,
            spawnRow = 58,
            floatingPlatformMinRow = 18,
            floatingPlatformMaxRow = 118,
            defaultDragonId = "red-dragon",
            parTimeSeconds = 260,
            biome = LevelBiome.SHATTERED_ABYSS,
            requireEliteDefeat = false,
            requireBossDefeat = true,
            bossId = BossRegistry.VORAK.id,
            bossSpawnCol = 410f,
            bossSpawnRow = 53f,
            bossTriggerCol = 382f,
            bossArenaMinCol = 371f,
            bossArenaMaxCol = 432f,
            bossPursuitMinCol = 342f
        ),
        rows = rows,
        enemySpawns = Level4EntitiesAndHazards.enemySpawns,
        movingPlatforms = Level4EntitiesAndHazards.movingPlatforms,
        collapsingPlatforms = Level4EntitiesAndHazards.collapsingPlatforms,
        swingingHazards = Level4EntitiesAndHazards.swingingHazards,
        fallingRocks = Level4EntitiesAndHazards.fallingRocks,
        switches = Level4EntitiesAndHazards.switches,
        lockedGates = Level4EntitiesAndHazards.lockedGates,
        destructibles = Level4EntitiesAndHazards.destructibles,
        waterZones = Level4EntitiesAndHazards.waterZones,
        windZones = Level4EntitiesAndHazards.windZones,
        glideZones = Level4EntitiesAndHazards.glideZones,
        crushers = Level4EntitiesAndHazards.crushers,
        hiddenBlades = Level4EntitiesAndHazards.hiddenBlades,
        rotatingBlades = Level4EntitiesAndHazards.rotatingBlades,
        pressurePlates = Level4EntitiesAndHazards.pressurePlates,
        timedDoors = Level4EntitiesAndHazards.timedDoors
    )

    private fun buildCharGrid(): Array<CharArray> {
        val g = Array(ROWS) { CharArray(COLS) { '.' } }

        fun set(r: Int, c: Int, ch: Char) {
            if (r in 0 until ROWS && c in 0 until COLS) g[r][c] = ch
        }

        fun fillRect(r1: Int, r2: Int, c1: Int, c2: Int, ch: Char) {
            for (r in r1.coerceIn(0, ROWS - 1)..r2.coerceIn(0, ROWS - 1)) {
                for (c in c1.coerceIn(0, COLS - 1)..c2.coerceIn(0, COLS - 1)) {
                    g[r][c] = ch
                }
            }
        }

        fun platform(row: Int, c1: Int, c2: Int, topChar: Char = 'G', underChar: Char = 'D', depth: Int = 2) {
            for (c in c1..c2) {
                set(row, c, topChar)
                for (d in 1..depth) set(row + d, c, underChar)
            }
        }

        // =========================================================================
        // SECTION 1: FORSAKEN ENTRANCE (Cols 0..64, descending rows 59 -> 110)
        // =========================================================================
        platform(59, 0, 14, 'G', 'D', depth = 6)
        fillRect(50, 52, 0, 12, 'S') // Ruined archway roof
        set(58, 6, 'B')
        set(57, 9, '*'); set(57, 11, '*')

        // Broken steps descending to row 63, then 76, then 94, then 110
        platform(63, 16, 25, 'S', 'D', depth = 4)
        set(62, 18, '*'); set(62, 21, 'B')
        fillRect(52, 53, 21, 27, 'S') // Ceiling beam for falling rock

        platform(69, 25, 29, 'M', 'D', depth = 2)
        platform(76, 28, 41, 'S', 'D', depth = 5)
        set(75, 31, '*'); set(75, 37, 'C')
        // Hidden cracked-stone treasure niche at col 39..41
        set(75, 39, 'K'); set(74, 39, 'K'); set(75, 40, '*'); set(75, 41, '*')

        platform(84, 41, 45, 'M', 'D', depth = 2)
        platform(94, 45, 58, 'G', 'D', depth = 5)
        set(93, 47, 'B'); set(93, 53, '*'); set(93, 55, '*')
        platform(100, 58, 61, 'S', 'D', depth = 2)
        platform(105, 61, 65, 'S', 'D', depth = 2)

        // =========================================================================
        // SECTION 2: THE VERTICAL RUINS (Cols 65..124, climbing rows 110 -> 22)
        // =========================================================================
        platform(110, 65, 92, 'S', 'D', depth = 6)
        fillRect(20, 115, 65, 65, 'S') // Outer West tower wall (above entrance opening rows 103..109)
        fillRect(103, 109, 65, 65, '.')
        set(109, 69, 'B'); set(109, 75, '*'); set(109, 82, '*')

        // Switchback tower ledges climbing up West Shaft (cols 66..90)
        platform(104, 70, 76, 'M', 'S', depth = 1)
        platform(99, 78, 84, 'S', 'S', depth = 1)
        platform(94, 70, 76, 'M', 'S', depth = 1)
        platform(89, 77, 83, 'S', 'S', depth = 1) // Connects to vertical MovingPlatform id=1 (cols 84..86, rows 77..91)
        set(88, 79, '*'); set(88, 81, '*')

        platform(76, 69, 83, 'S', 'S', depth = 1)
        set(75, 72, 'B'); set(75, 80, '*')
        platform(70, 66, 72, 'M', 'S', depth = 1)
        platform(64, 74, 81, 'S', 'S', depth = 1)
        platform(58, 67, 73, 'M', 'S', depth = 1)
        platform(52, 68, 71, 'S', 'S', depth = 1) // Horizontal MovingPlatform id=2 spans cols 72..88
        platform(46, 84, 90, 'S', 'S', depth = 1)
        platform(40, 74, 82, 'M', 'S', depth = 1)
        platform(34, 67, 74, 'S', 'S', depth = 1)
        platform(28, 76, 84, 'M', 'S', depth = 1)
        platform(22, 85, 125, 'G', 'S', depth = 2) // Top summit promenade!

        // Alternate Risk/Reward East Balcony (cols 92..120, reconnects at row 64, row 40, and top row 22)
        platform(94, 91, 98, 'M', 'S', depth = 1)
        platform(84, 94, 108, 'S', 'S', depth = 1)
        set(83, 99, '*'); set(83, 101, '*'); set(83, 104, 'B')
        platform(74, 106, 114, 'M', 'S', depth = 1)
        platform(64, 96, 115, 'S', 'S', depth = 1)
        set(63, 100, '*'); set(63, 109, 'C')
        platform(54, 108, 116, 'M', 'S', depth = 1)
        platform(44, 98, 110, 'S', 'S', depth = 1)
        platform(34, 106, 115, 'M', 'S', depth = 1)
        platform(28, 94, 102, 'S', 'S', depth = 1)

        // Checkpoint 1 (Silver Gate) at summit exit of Vertical Ruins
        set(21, 97, 'B'); set(21, 105, '*'); set(21, 113, '*')
        set(21, 121, 'P') // Safe solid floor below col 121..125 at row 22

        // =========================================================================
        // SECTION 3: THE VOIDFALL (Cols 125..178, deep freefall rows 22 -> 104)
        // =========================================================================
        // Shaft walls framing freefall chasm
        fillRect(10, 88, 171, 173, 'S')
        // Freefall intermediate platforms & secret gem alcove
        platform(36, 131, 137, 'M', 'S', depth = 1)
        set(35, 133, '*'); set(35, 135, '*')
        platform(46, 132, 141, 'S', 'D', depth = 2)
        set(45, 138, 'B')
        platform(68, 153, 163, 'S', 'D', depth = 2)
        set(67, 155, '*'); set(67, 160, '*')
        // Secret gem alcove tucked right under row 78
        platform(78, 162, 170, 'M', 'S', depth = 1)
        set(77, 164, '*'); set(77, 166, '*'); set(77, 168, '*')
        platform(86, 133, 145, 'S', 'D', depth = 2)
        set(85, 135, 'B')

        // Safe stone landing terrace at bottom of Voidfall + Checkpoint 2
        platform(104, 126, 179, 'G', 'D', depth = 8)
        set(103, 132, '^'); set(103, 133, '^') // Avoidable side spikes far left of main drop center
        set(103, 154, '*'); set(103, 158, '*')
        set(103, 175, 'P') // Checkpoint 2 with safe floor cols 175..179 at row 104

        // =========================================================================
        // SECTION 4: THE DROWNED DEPTHS (Cols 179..238, underwater caverns rows 88..118)
        // =========================================================================
        // Entry descent into WaterZone 1
        platform(104, 179, 183, 'S', 'D', depth = 6)
        fillRect(82, 87, 179, 238, 'S') // Cavern roof
        // Carve air pocket dome 1 in roof above col 193..196
        fillRect(85, 87, 192, 196, '.')
        // Flooded basin 1 floor (cols 181..206, floor row 118)
        platform(118, 181, 206, 'S', 'D', depth = 6)
        platform(110, 189, 195, 'M', 'S', depth = 1) // Submerged ruin ledge
        set(117, 186, '*'); set(109, 192, '*'); set(117, 200, '*')
        set(117, 197, '^') // Submerged floor spike obstacle

        // Dry mid-cavern island between pools (cols 207..211)
        platform(96, 207, 211, 'G', 'D', depth = 22)
        set(95, 208, 'B'); set(95, 210, '*')

        // Flooded basin 2 (cols 212..233, floor row 118) with mid-depth ceiling divider
        platform(118, 212, 234, 'S', 'D', depth = 6)
        fillRect(88, 101, 216, 220, 'S') // Dive divider wall forcing swim underneath (rows 102..117 open!)
        fillRect(85, 87, 221, 225, '.') // Air pocket dome 2 above col 223
        set(116, 218, '*'); set(116, 220, '*'); set(110, 226, '*')

        // Exit steps climbing out of pool 2 onto row 94 terrace
        platform(108, 228, 231, 'S', 'D', depth = 10)
        platform(101, 231, 234, 'S', 'D', depth = 17)
        platform(94, 233, 243, 'G', 'D', depth = 12)
        set(93, 236, 'P') // Checkpoint 3 at col 236, floor row 94

        // =========================================================================
        // SECTION 5: THE TORTURE MECHANISM (Cols 239..306, rows 74..98)
        // =========================================================================
        fillRect(73, 76, 239, 306, 'S') // Heavy fortress ceiling
        // Base corridor floor (interruptions where False Floors & Collapsing Bridges span shallow pits!)
        platform(94, 239, 243, 'S', 'D', depth = 8)
        // False floor gap cols 244..248 (safety floor below at row 99 with recoverable step/spikes so non-instakill)
        platform(99, 244, 249, 'M', 'D', depth = 4)
        set(98, 245, '^'); set(98, 247, '^')
        platform(94, 249, 267, 'S', 'D', depth = 8)
        // Overhead optional catwalk cols 250..261 at row 82 + Pressure Plate 1 at col 266 row 93
        platform(82, 252, 261, 'M', 'S', depth = 1)
        set(81, 254, '*'); set(81, 258, '*'); set(81, 260, 'B')

        // Collapsing bridge 1 gap cols 268..270 over pit floor row 100
        platform(100, 268, 270, 'M', 'D', depth = 4)
        set(99, 269, '^')
        platform(94, 271, 284, 'S', 'D', depth = 8) // Timed Door 1 at col 272 (rows 89..93)
        fillRect(77, 88, 272, 272, 'S') // Door frame header above Timed Door 1

        // Collapsing bridge 2 gap cols 285..287
        platform(100, 285, 287, 'M', 'D', depth = 4)
        set(99, 286, '^')
        platform(94, 288, 309, 'S', 'D', depth = 8) // Timed Door 2 at col 296, Locked Gate 1 at col 299
        fillRect(77, 88, 296, 296, 'S') // Door frame header above Timed Door 2
        fillRect(77, 88, 299, 299, 'S') // Door frame header above Locked Gate 1
        set(93, 277, '*'); set(93, 293, '*'); set(93, 301, 'B')
        set(93, 303, 'P') // Checkpoint 4 at col 303, floor row 94

        // =========================================================================
        // SECTION 6: ASCENSION OF THE ABYSS (Cols 307..369, soaring rows 94 -> 50)
        // =========================================================================
        platform(94, 309, 320, 'G', 'D', depth = 6)
        set(93, 312, 'B'); set(93, 316, '*')

        // Ascending stepping & gliding platforms through updraft + storm wind
        platform(86, 319, 326, 'M', 'S', depth = 1)
        set(85, 322, '*'); set(85, 324, '*')
        platform(76, 325, 334, 'S', 'D', depth = 2)
        set(75, 328, 'B'); set(75, 331, '*')
        platform(66, 339, 349, 'S', 'D', depth = 2)
        set(65, 343, '*'); set(65, 346, '*')
        platform(56, 350, 360, 'M', 'D', depth = 2)
        set(55, 354, 'B'); set(55, 358, '*')

        // Upper Threshold Promenade connecting cleanly into Boss Arena + VORAK pursuit path (cols 358..370)
        platform(50, 358, 370, 'G', 'D', depth = 6)
        set(49, 361, '*'); set(49, 367, 'P') // Checkpoint 5 immediately before The Abyssal Throne!

        // =========================================================================
        // SECTION 7: THE ABYSSAL THRONE — FINAL BOSS ARENA (Cols 370..439, base row 54)
        // =========================================================================
        // Threshold step down from row 50 -> 54
        platform(52, 370, 372, 'S', 'D', depth = 6)
        platform(54, 372, 439, 'G', 'D', depth = 10)

        // Towering Gothic Cavern Ceiling framing arena (plenty of 25+ row clearance for 60px VORAK!)
        fillRect(22, 26, 370, 439, 'S')
        fillRect(27, 30, 376, 378, 'S') // Carved hanging stone rib
        fillRect(27, 31, 404, 407, 'S') // Central abyssal spire chandelier
        fillRect(27, 30, 430, 432, 'S')
        set(53, 377, 'B'); set(53, 392, 'B'); set(53, 412, 'B'); set(53, 428, 'B')
        set(44, 390, '*'); set(42, 404, '*'); set(44, 427, '*')

        // Golden Gate Victory Exit at the far east throne alcove (strictly locked while VORAK lives!)
        set(53, 434, 'F')

        return g
    }
}
