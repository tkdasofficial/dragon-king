package com.dragonking.android.world.level5

import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig
import com.dragonking.android.world.CollapsingPlatformConfig
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.FallingRockConfig
import com.dragonking.android.world.ForgeCartConfig
import com.dragonking.android.world.LavaChannelConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelLayoutParser
import com.dragonking.android.world.MovingPlatformConfig
import com.dragonking.android.world.PressurePlateConfig
import com.dragonking.android.world.QuirkLauncherConfig
import com.dragonking.android.world.RotatingHammerConfig
import com.dragonking.android.world.SluiceGateConfig
import com.dragonking.android.world.SluiceSwitchConfig
import com.dragonking.android.world.SteamVentConfig
import com.dragonking.android.world.ThermalUpdraftConfig
import com.dragonking.android.world.TimedDoorConfig

/**
 * Level 5: THE CINDERHEART CRUCIBLE (70 rows x 200 cols).
 *
 * Continuous 6-section dark-fantasy volcanic forge adventure:
 * 1. Ashen Entrance (cols 0–29): tutorial jumps, fire vent, collapsing bridge, Forge Cart, CP1 (col 29)
 * 2. Pressure Forge (cols 30–61): steam vents, Hidden Forge Room secret, moving bridge,
 *    enemy-triggered pressure plate + timed door, Elite #1, CP2 (col 61)
 * 3. Crumbling Basalt (cols 62–94): collapsing basalt chain, falling rocks, Elevated Rafters secret,
 *    moving basalt shuttle, CP3 (col 93)
 * 4. Magma Sluice (cols 95–128): redirectable lava channels + sluice switches/gates, Upper Catwalk secret,
 *    Elite #2, CP4 (col 128)
 * 5. Furnace Spine (cols 129–164): vertical tower ascent via thermal updrafts & lifts, Outer Chimney secret,
 *    harmless malfunctioning forge launcher, Giant Rotating Forge Hammer, CP5 (col 162)
 * 6. Cinderheart Core (cols 165–199): 3-stage climax (Stage A wave, Stage B Elite #3, Stage C final run -> Goal col 195).
 */
object Level5Layout {
    const val ROWS = 70
    const val COLS = 200

    val rows: List<String> = buildRows()

    private fun buildRows(): List<String> {
        val grid = Array(ROWS) { CharArray(COLS) { '.' } }

        fun fill(r: Int, c1: Int, c2: Int, ch: Char) {
            for (c in c1..c2) grid[r][c] = ch
        }

        fun fillRect(r1: Int, r2: Int, c1: Int, c2: Int, ch: Char) {
            for (r in r1..r2) fill(r, c1, c2, ch)
        }

        // =========================================================================
        // SECTION 1: ASHEN ENTRANCE (cols 0..29)
        // =========================================================================
        fill(62, 0, 9, 'G')
        fillRect(63, 69, 0, 9, 'S')
        grid[61][5] = '*'
        grid[61][6] = '*'
        grid[61][8] = 'B'

        // Step-up terrace with fire vent & first skirmisher (cols 11..18)
        fill(60, 11, 18, 'G')
        fillRect(61, 69, 11, 18, 'S')
        grid[59][14] = '*'

        // Gap cols 19..20 bridged by CollapsingPlatform #1 -> Forge Cart & combat terrace (cols 21..33)
        fill(60, 21, 33, 'G')
        fillRect(61, 69, 21, 33, 'S')
        // Optional overhead reward perch above Forge Cart #1
        fill(56, 22, 24, 'M')
        grid[55][22] = '*'
        grid[55][23] = '*'
        grid[55][24] = '*'
        grid[59][29] = 'P' // Checkpoint 1 (safe spawn col 30..33)

        // =========================================================================
        // SECTION 2: PRESSURE FORGE (cols 30..61)
        // =========================================================================
        fill(60, 34, 40, 'S')
        fillRect(61, 69, 34, 40, 'D')
        grid[59][33] = 'B'

        // Secret #1: Hidden Forge Room (cols 36..45, floor row 50, ceiling row 44)
        fill(57, 32, 33, 'M')
        fill(54, 34, 35, 'M')
        grid[50][35] = 'M' // Solid lip in front of cracked basalt wall for clean fire-breath aiming
        fill(50, 36, 45, 'S')
        fill(44, 36, 46, 'S')
        // Burnable cracked basalt wall at col 36 blocking Secret #1
        grid[47][36] = 'K'
        grid[48][36] = 'K'
        grid[49][36] = 'K'
        // Treasure inside Hidden Forge Room
        grid[49][37] = 'B'
        grid[49][38] = '*'
        grid[49][39] = '*'
        grid[49][40] = '*'
        grid[49][41] = '*'
        grid[49][42] = '*'
        grid[49][44] = 'B'

        // Industrial forge ceiling over main walkway (drop chute open at cols 46..47)
        fill(52, 37, 45, 'S')

        // Pit cols 41..45 bridged by MovingPlatform #1 -> Pressure Plate Chamber & Elite #1 (cols 46..66)
        fill(60, 46, 66, 'S')
        fillRect(61, 69, 46, 66, 'D')
        // Sealed chamber ceiling above PressurePlate #1 and TimedDoor #1 (col 54)
        fill(53, 48, 56, 'S')
        grid[59][56] = '*'
        grid[59][61] = 'P' // Checkpoint 2 (safe spawn col 62..65)
        grid[59][64] = 'B'

        // =========================================================================
        // SECTION 3: CRUMBLING BASALT (cols 62..94)
        // =========================================================================
        // CollapsingPlatform #2 bridges cols 67..69 onto Basalt Island 1 (cols 70..75, row 58)
        fill(58, 70, 75, 'M')
        fillRect(59, 69, 70, 75, 'S')
        grid[57][72] = '*'
        // Overhead basalt arch for FallingRock #1 (col 72.5)
        fill(46, 71, 74, 'S')

        // CollapsingPlatform #3 & #4 bridge cols 76..81 onto Basalt Island 2 (cols 82..86, row 56)
        fill(56, 82, 86, 'M')
        fillRect(57, 69, 82, 86, 'S')
        grid[55][84] = '*'
        // Overhead basalt arch for FallingRock #2 (col 83.5)
        fill(45, 83, 85, 'S')

        // Secret #2: Elevated Basalt Rafters (cols 78..89, rows 48..49)
        fill(49, 78, 80, 'M')
        fill(48, 84, 89, 'M')
        grid[47][84] = 'C'
        grid[47][85] = '*'
        grid[47][86] = '*'
        grid[47][87] = '*'
        grid[47][88] = '*'
        grid[47][89] = 'B'

        // MovingPlatform #2 bridges cols 87..90 onto Checkpoint 3 & Sluice entry (cols 91..99, row 56)
        fill(56, 91, 99, 'S')
        fillRect(57, 69, 91, 99, 'D')
        grid[55][93] = 'P' // Checkpoint 3 (safe spawn col 94..97)
        grid[55][96] = 'B'

        // =========================================================================
        // SECTION 4: MAGMA SLUICE (cols 95..128)
        // =========================================================================
        // Lava Channel #1 basin floor (cols 100..105, row 58) + alternate upper basalt stone
        fill(58, 100, 105, 'S')
        fillRect(59, 69, 100, 105, 'D')
        fill(53, 102, 103, 'M') // Optional hop pillar over Channel #1
        grid[52][102] = '*'
        grid[57][101] = '*' // Extra gem reward inside drained Channel #1!
        grid[57][104] = '*'

        // Central Sluice Pier (cols 106..113, row 56)
        fill(56, 106, 113, 'S')
        fillRect(57, 69, 106, 113, 'D')
        grid[55][108] = 'B'

        // Lava Channel #2 basin floor (cols 114..119, row 58)
        fill(58, 114, 119, 'S')
        fillRect(59, 69, 114, 119, 'D')
        grid[57][116] = '*'
        grid[57][117] = '*'

        // Secret #3: Upper Magma Sluice Catwalk (cols 97..119, rows 48..51)
        fill(51, 97, 99, 'M')
        fill(49, 102, 106, 'M')
        fill(48, 109, 114, 'M')
        grid[47][110] = '*'
        grid[47][111] = '*'
        grid[47][112] = '*'
        grid[47][113] = '*'
        fill(50, 116, 119, 'M')
        grid[49][118] = 'B'

        // Sluice Exit Arena & Elite #2 (cols 120..133, row 56)
        fill(56, 120, 133, 'S')
        fillRect(57, 69, 120, 133, 'D')
        grid[55][128] = 'P' // Checkpoint 4 (safe spawn col 129..132)
        grid[55][130] = 'B'

        // =========================================================================
        // SECTION 5: FURNACE SPINE (cols 129..164, climb row 56 -> row 24)
        // =========================================================================
        // Solid tower base catch floor across entire Furnace Spine
        fill(56, 134, 164, 'S')
        fillRect(57, 69, 134, 164, 'D')
        // Exterior right boundary wall below core
        fillRect(25, 55, 164, 164, 'S')

        // Lower & Mid Tower Ascent Platforms
        fill(52, 131, 133, 'M')
        fill(48, 139, 146, 'S')
        grid[47][140] = '*'
        grid[47][145] = '*'

        // Left tower route + Secret #4 entry (cols 131..136, row 40 -> row 35 -> cracked col 132)
        fill(40, 131, 136, 'M')
        fill(35, 130, 135, 'M')
        // Inner burnable barrier dividing Main Tower from Outer Chimney ThermalUpdraft #4 (cols 129.5..131.8)
        fillRect(29, 34, 132, 132, 'K') // Burnable barrier to ThermalUpdraft #4!
        fill(21, 132, 137, 'S') // Outer Chimney Secret Balcony (cols 129..131 open vertically for updraft)
        grid[20][132] = '*'
        grid[20][133] = '*'
        grid[20][134] = '*'
        grid[20][135] = '*'
        grid[20][136] = 'B'

        // Mid-Right Landing (cols 153..161, row 34)
        fill(34, 153, 161, 'S')
        grid[33][154] = '*'
        grid[33][160] = '*'

        // Bridge back up from row 34 -> row 24
        fill(30, 145, 149, 'M')
        fill(26, 139, 142, 'M')

        // Upper Spine Bridge & Giant Rotating Forge Hammer Pit (row 24, cols 143..164)
        fill(24, 143, 146, 'S')
        fill(28, 147, 152, 'S') // Hammer pit safety floor
        fill(24, 153, 164, 'S')
        grid[23][159] = '*'
        grid[23][160] = '*'
        grid[23][162] = 'P' // Checkpoint 5 (safe spawn col 163..167)

        // =========================================================================
        // SECTION 6: CINDERHEART CORE (cols 165..199, NO BOSS)
        // =========================================================================
        // Grand vaulted volcanic ceiling across Stage A, B, C
        fillRect(14, 15, 166, 199, 'S')

        // Stage A (cols 165..175) & Stage B (cols 176..184) floor at row 24
        fill(24, 165, 184, 'G')
        fillRect(25, 29, 165, 184, 'S')
        // Raised tactical perches in Stage A & Stage B
        fill(20, 169, 172, 'M')
        grid[19][170] = '*'
        grid[19][171] = '*'
        fill(20, 177, 179, 'M')
        grid[19][178] = '*'
        fill(20, 182, 184, 'M')
        grid[19][183] = '*'
        grid[23][166] = 'B'

        // Stage C: Magma Gap (cols 185..187, bed row 27) + CollapsingPlatform #7 + Final Run & Goal
        fill(27, 185, 187, 'S')
        fillRect(28, 29, 185, 187, 'S')

        fill(24, 188, 199, 'G')
        fillRect(25, 29, 188, 199, 'S')
        grid[23][189] = '*'
        grid[23][194] = 'B'
        grid[23][195] = 'F' // Golden Finish Gate
        grid[23][197] = 'B'

        // Solid back wall behind Golden Finish Gate
        fillRect(16, 23, 198, 199, 'S')

        return grid.map { String(it) }
    }

    // 23 Basic Enemies across 6 thematic groups (every span verified solid & clear)
    val enemySpawns: List<EnemySpawnConfig> = listOf(
        // Group 1 — Section 1: Ashen Entrance (3)
        EnemySpawnConfig(
            id = 1, col = 16, row = 59, patrolMinCol = 14, patrolMaxCol = 18, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 2, col = 25, row = 59, patrolMinCol = 25, patrolMaxCol = 27, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 3, col = 27, row = 59, patrolMinCol = 25, patrolMaxCol = 27, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),

        // Group 2 — Section 2: Pressure Forge Plate Chamber (3)
        EnemySpawnConfig(
            id = 4, col = 48, row = 59, patrolMinCol = 46, patrolMaxCol = 53, facingRight = true,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 5, col = 50, row = 59, patrolMinCol = 47, patrolMaxCol = 53, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 6, col = 52, row = 59, patrolMinCol = 48, patrolMaxCol = 53, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),

        // Group 3 — Section 3: Crumbling Basalt (3)
        EnemySpawnConfig(
            id = 7, col = 71, row = 57, patrolMinCol = 70, patrolMaxCol = 75, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 8, col = 74, row = 57, patrolMinCol = 70, patrolMaxCol = 75, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 9, col = 84, row = 55, patrolMinCol = 82, patrolMaxCol = 86, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),

        // Group 4 — Section 4: Magma Sluice (3)
        EnemySpawnConfig(
            id = 10, col = 107, row = 55, patrolMinCol = 106, patrolMaxCol = 111, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 11, col = 110, row = 55, patrolMinCol = 106, patrolMaxCol = 111, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        ),
        EnemySpawnConfig(
            id = 12, col = 121, row = 55, patrolMinCol = 120, patrolMaxCol = 123, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),

        // Group 5 — Section 5: Furnace Spine Tower (5)
        EnemySpawnConfig(
            id = 13, col = 141, row = 47, patrolMinCol = 139, patrolMaxCol = 146, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 14, col = 144, row = 47, patrolMinCol = 139, patrolMaxCol = 146, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 15, col = 155, row = 33, patrolMinCol = 153, patrolMaxCol = 160, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),
        EnemySpawnConfig(
            id = 16, col = 158, row = 33, patrolMinCol = 153, patrolMaxCol = 160, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        ),
        EnemySpawnConfig(
            id = 17, col = 155, row = 23, patrolMinCol = 153, patrolMaxCol = 158, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),

        // Group 6 — Section 6: Cinderheart Core Stage A & Stage C (6)
        EnemySpawnConfig(
            id = 18, col = 168, row = 23, patrolMinCol = 165, patrolMaxCol = 175, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 19, col = 170, row = 23, patrolMinCol = 166, patrolMaxCol = 175, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 20, col = 172, row = 23, patrolMinCol = 167, patrolMaxCol = 175, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),
        EnemySpawnConfig(
            id = 21, col = 174, row = 23, patrolMinCol = 168, patrolMaxCol = 175, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        ),
        EnemySpawnConfig(
            id = 22, col = 190, row = 23, patrolMinCol = 189, patrolMaxCol = 192, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 23, col = 192, row = 23, patrolMinCol = 189, patrolMaxCol = 192, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        )
    )

    // 3 Elite Enemies (Pressure Forge, Magma Sluice, Cinderheart Core Stage B)
    val eliteEnemySpawns: List<EliteEnemySpawnConfig> = listOf(
        EliteEnemySpawnConfig(
            id = 201, col = 57, row = 59, patrolMinCol = 55, patrolMaxCol = 60, facingRight = false
        ),
        EliteEnemySpawnConfig(
            id = 202, col = 124, row = 55, patrolMinCol = 121, patrolMaxCol = 127, facingRight = false
        ),
        EliteEnemySpawnConfig(
            id = 203, col = 180, row = 23, patrolMinCol = 176, patrolMaxCol = 184, facingRight = false
        )
    )

    val movingPlatforms: List<MovingPlatformConfig> = listOf(
        MovingPlatformConfig(
            id = 1, startCol = 41.2f, startRow = 60f, widthTiles = 2f,
            minCol = 41.0f, maxCol = 44.0f, minRow = 60f, maxRow = 60f, speedX = 36f
        ),
        MovingPlatformConfig(
            id = 2, startCol = 87.2f, startRow = 56f, widthTiles = 2f,
            minCol = 87.0f, maxCol = 89.2f, minRow = 56f, maxRow = 56f, speedX = 34f
        ),
        MovingPlatformConfig(
            id = 3, startCol = 114.5f, startRow = 53.5f, widthTiles = 2f,
            minCol = 114.2f, maxCol = 117.8f, minRow = 53.5f, maxRow = 53.5f, speedX = 32f
        ),
        MovingPlatformConfig(
            id = 4, startCol = 147f, startRow = 48f, widthTiles = 2f,
            minCol = 147f, maxCol = 147f, minRow = 35f, maxRow = 48f, speedY = 34f
        ),
        MovingPlatformConfig(
            id = 5, startCol = 139.2f, startRow = 24f, widthTiles = 2f,
            minCol = 139.0f, maxCol = 141.2f, minRow = 24f, maxRow = 24f, speedX = 32f
        )
    )

    val collapsingPlatforms: List<CollapsingPlatformConfig> = listOf(
        CollapsingPlatformConfig(id = 1, col = 19.0f, row = 60f, widthTiles = 2.0f, shakeDelay = 0.55f, respawnDelay = 2.3f),
        CollapsingPlatformConfig(id = 2, col = 67.0f, row = 59f, widthTiles = 2.0f, shakeDelay = 0.55f, respawnDelay = 2.2f),
        CollapsingPlatformConfig(id = 3, col = 76.2f, row = 57.5f, widthTiles = 2.0f, shakeDelay = 0.55f, respawnDelay = 2.2f),
        CollapsingPlatformConfig(id = 4, col = 79.2f, row = 56.5f, widthTiles = 2.0f, shakeDelay = 0.55f, respawnDelay = 2.2f),
        CollapsingPlatformConfig(id = 5, col = 75.2f, row = 53.5f, widthTiles = 2.0f, shakeDelay = 0.58f, respawnDelay = 2.2f),
        CollapsingPlatformConfig(id = 6, col = 81.2f, row = 48.5f, widthTiles = 2.0f, shakeDelay = 0.58f, respawnDelay = 2.2f),
        CollapsingPlatformConfig(id = 7, col = 185.5f, row = 24f, widthTiles = 2.0f, shakeDelay = 0.55f, respawnDelay = 2.0f)
    )

    val fallingRocks: List<FallingRockConfig> = listOf(
        FallingRockConfig(id = 1, col = 72.5f, startRow = 47f, triggerRangePx = 38f, warningDelay = 0.65f, fallSpeed = 144f),
        FallingRockConfig(id = 2, col = 83.5f, startRow = 46f, triggerRangePx = 38f, warningDelay = 0.65f, fallSpeed = 144f)
    )

    val destructibles: List<DestructibleConfig> = listOf(
        // Stage C flame-breakable volcanic barricade (can also be jumped over using ThermalUpdraft #5)
        DestructibleConfig(
            id = 1, col = 193f, row = 22f, widthTiles = 1.0f, heightTiles = 2.0f,
            material = DestructibleMaterial.WOOD, maxIntegrity = 3.5f, breakableByFlame = true
        )
    )

    // Enemy-Triggered Pressure Plate in Section 2 (with guaranteed Dragon fallback)
    val pressurePlates: List<PressurePlateConfig> = listOf(
        PressurePlateConfig(
            id = 1, col = 51, row = 59,
            targetDoorIds = listOf(1),
            retriggerCooldownSec = 1.0f,
            detectsEnemies = true
        )
    )

    val timedDoors: List<TimedDoorConfig> = listOf(
        TimedDoorConfig(id = 1, col = 54, topRow = 54, bottomRow = 59, openDurationSec = 10.5f)
    )

    // Moving Forge Cart in Section 1
    val forgeCarts: List<ForgeCartConfig> = listOf(
        ForgeCartConfig(
            id = 1,
            minCol = 21.0f,
            maxCol = 22.8f,
            railRow = 60f,
            widthTiles = 1.6f,
            heightPx = 14f,
            speed = 52f,
            warningSec = 0.70f,
            pauseSec = 0.60f
        )
    )

    // Timed Steam & Fire Vents in Sections 1, 2, and 6
    val steamVents: List<SteamVentConfig> = listOf(
        SteamVentConfig(id = 1, col = 12f, row = 60f, heightTiles = 2.2f, idleSec = 1.7f, warningSec = 0.65f, activeSec = 0.95f, isFireVent = true),
        SteamVentConfig(id = 2, col = 35f, row = 60f, heightTiles = 2.6f, idleSec = 1.6f, warningSec = 0.65f, activeSec = 1.0f, phaseOffset = 0.0f),
        SteamVentConfig(id = 3, col = 38f, row = 60f, heightTiles = 2.6f, idleSec = 1.6f, warningSec = 0.65f, activeSec = 1.0f, phaseOffset = 1.4f),
        SteamVentConfig(id = 4, col = 188.2f, row = 24f, heightTiles = 2.3f, idleSec = 1.55f, warningSec = 0.65f, activeSec = 0.95f, phaseOffset = 0.5f, isFireVent = true)
    )

    // Redirectable Lava Channels + Permanent Stage C Magma Rift
    val lavaChannels: List<LavaChannelConfig> = listOf(
        LavaChannelConfig(id = 1, col = 100f, row = 56.3f, widthTiles = 6.0f, heightTiles = 1.7f, initiallyActive = true),
        LavaChannelConfig(id = 2, col = 114f, row = 56.3f, widthTiles = 6.0f, heightTiles = 1.7f, initiallyActive = true),
        LavaChannelConfig(id = 3, col = 185f, row = 25.4f, widthTiles = 3.0f, heightTiles = 1.6f, initiallyActive = true)
    )

    val sluiceGates: List<SluiceGateConfig> = listOf(
        SluiceGateConfig(id = 1, col = 102.4f, row = 54.0f, widthTiles = 1.2f, heightTiles = 2.3f, initiallyOpen = true),
        SluiceGateConfig(id = 2, col = 116.4f, row = 54.0f, widthTiles = 1.2f, heightTiles = 2.3f, initiallyOpen = true)
    )

    val sluiceSwitches: List<SluiceSwitchConfig> = listOf(
        SluiceSwitchConfig(id = 1, col = 98, row = 55, targetGateIds = listOf(1), targetChannelIds = listOf(1)),
        SluiceSwitchConfig(id = 2, col = 112, row = 55, targetGateIds = listOf(2), targetChannelIds = listOf(2))
    )

    // Thermal Updraft Columns in Furnace Spine & Cinderheart Core Stage C
    val thermalUpdrafts: List<ThermalUpdraftConfig> = listOf(
        ThermalUpdraftConfig(id = 1, col = 133f, row = 38f, widthTiles = 5.0f, heightTiles = 18.0f, liftAccel = 980f, maxRiseSpeed = 128f),
        ThermalUpdraftConfig(id = 2, col = 149f, row = 33f, widthTiles = 3.5f, heightTiles = 15.0f, liftAccel = 980f, maxRiseSpeed = 126f),
        ThermalUpdraftConfig(id = 3, col = 139f, row = 22f, widthTiles = 3.5f, heightTiles = 13.0f, liftAccel = 980f, maxRiseSpeed = 126f),
        ThermalUpdraftConfig(id = 4, col = 129.5f, row = 18.5f, widthTiles = 2.3f, heightTiles = 16.5f, liftAccel = 1020f, maxRiseSpeed = 132f),
        ThermalUpdraftConfig(id = 5, col = 191f, row = 17.5f, widthTiles = 2.2f, heightTiles = 6.5f, liftAccel = 960f, maxRiseSpeed = 124f)
    )

    // Giant Rotating Forge Hammer in Upper Furnace Spine
    val rotatingHammers: List<RotatingHammerConfig> = listOf(
        RotatingHammerConfig(
            id = 1,
            pivotCol = 149.5f,
            pivotRow = 20.5f,
            armLengthTiles = 3.4f,
            headWidthPx = 18f,
            headHeightPx = 13f,
            speedRadPerSec = 1.75f,
            phaseOffset = 0.0f
        )
    )

    // Harmless Comedy Malfunctioning Forge Launcher in Furnace Spine
    val quirkLaunchers: List<QuirkLauncherConfig> = listOf(
        QuirkLauncherConfig(id = 1, col = 137f, row = 55f, intervalSec = 3.1f)
    )

    val blueprint = LevelBlueprint(
        config = Level5Config.config,
        rows = rows,
        enemySpawns = enemySpawns,
        eliteEnemySpawns = eliteEnemySpawns,
        movingPlatforms = movingPlatforms,
        collapsingPlatforms = collapsingPlatforms,
        fallingRocks = fallingRocks,
        destructibles = destructibles,
        pressurePlates = pressurePlates,
        timedDoors = timedDoors,
        forgeCarts = forgeCarts,
        steamVents = steamVents,
        lavaChannels = lavaChannels,
        sluiceGates = sluiceGates,
        sluiceSwitches = sluiceSwitches,
        thermalUpdrafts = thermalUpdrafts,
        rotatingHammers = rotatingHammers,
        quirkLaunchers = quirkLaunchers
    )

    fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(rows)
    fun createEnemies(): MutableList<BasicEnemy> = LevelLayoutParser.createEnemies(enemySpawns)
    fun createEliteEnemies(): MutableList<EliteEnemy> = LevelLayoutParser.createEliteEnemies(eliteEnemySpawns)
}
