package com.dragonking.android.world

import com.dragonking.android.core.AirPocket
import com.dragonking.android.core.CollapsingPlatform
import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.DestructibleObject
import com.dragonking.android.core.FallingRockHazard
import com.dragonking.android.core.ForgeCart
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GlideZone
import com.dragonking.android.core.HiddenBlade
import com.dragonking.android.core.InteractiveSwitch
import com.dragonking.android.core.LavaChannel
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.LockedGate
import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.PressurePlate
import com.dragonking.android.core.QuirkSlagLauncher
import com.dragonking.android.core.RotatingBlade
import com.dragonking.android.core.RotatingForgeHammer
import com.dragonking.android.core.SluiceGate
import com.dragonking.android.core.SluiceSwitch
import com.dragonking.android.core.SteamVentHazard
import com.dragonking.android.core.SwingingHazard
import com.dragonking.android.core.ThermalUpdraftZone
import com.dragonking.android.core.TileType
import com.dragonking.android.core.TimedDoor
import com.dragonking.android.core.TrapCrusher
import com.dragonking.android.core.WaterZone
import com.dragonking.android.core.WindZone
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig

/**
 * Shared configuration & contract for data-driven levels organized under `world/level-<n>/`.
 * Future levels only declare a [LevelBlueprint] (ASCII rows, enemy spawn configs, moving
 * platform configs, and gate/biome metadata) without duplicating gameplay logic.
 */
data class LevelConfig(
    val id: String,
    val name: String,
    val folderPath: String,
    val tileSize: Int,
    val rows: Int,
    val cols: Int,
    val spawnX: Float,
    val spawnRow: Int,
    val floatingPlatformMinRow: Int,
    val floatingPlatformMaxRow: Int,
    val defaultDragonId: String = "red-dragon",
    val parTimeSeconds: Int = 60,
    val biome: LevelBiome = LevelBiome.EMERALD_FOOTHILLS,
    val requireEliteDefeat: Boolean = false,
    val requireBossDefeat: Boolean = false,
    val bossId: String? = null,
    val bossSpawnCol: Float = 0f,
    val bossSpawnRow: Float = 0f,
    val bossTriggerCol: Float = 0f,
    val bossArenaMinCol: Float = 0f,
    val bossArenaMaxCol: Float = 0f,
    val bossPursuitMinCol: Float = 0f
)

data class MovingPlatformConfig(
    val id: Int,
    val startCol: Float,
    val startRow: Float,
    val widthTiles: Float,
    val heightPx: Float = 10f,
    val minCol: Float,
    val maxCol: Float,
    val minRow: Float,
    val maxRow: Float,
    val speedX: Float = 0f,
    val speedY: Float = 0f,
    val pauseSeconds: Float = 0.28f,
    val startReversed: Boolean = false
)

data class CollapsingPlatformConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float = 2f,
    val heightPx: Float = 10f,
    val shakeDelay: Float = 0.48f,
    val respawnDelay: Float = 2.6f,
    val isFalseFloor: Boolean = false
)

data class SwingingHazardConfig(
    val id: Int,
    val pivotCol: Float,
    val pivotRow: Float,
    val lengthTiles: Float = 4.0f,
    val maxAngleRad: Float = 0.78f,
    val speedRadPerSec: Float = 2.5f,
    val phaseOffset: Float = 0f,
    val bobRadiusPx: Float = 6f
)

data class FallingRockConfig(
    val id: Int,
    val col: Float,
    val startRow: Float,
    val triggerRangePx: Float = 42f,
    val warningDelay: Float = 0.55f,
    val fallSpeed: Float = 148f,
    val cooldownDelay: Float = 2.6f
)

data class SwitchConfig(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetGateId: Int
)

data class LockedGateConfig(
    val id: Int,
    val col: Int,
    val topRow: Int,
    val bottomRow: Int
)

data class DestructibleConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float = 2f,
    val heightTiles: Float = 1f,
    val material: DestructibleMaterial = DestructibleMaterial.STONE,
    val maxIntegrity: Float = 6f,
    val isFloatingPlatform: Boolean = false,
    val blocksBossRoute: Boolean = false,
    val canHurtOnFall: Boolean = false,
    val breakableByFlame: Boolean = true,
    val minImpactForce: Float = 0f
)

data class AirPocketConfig(
    val col: Float,
    val row: Float,
    val radiusPx: Float = 18f
)

data class WaterZoneConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float,
    val heightTiles: Float,
    val currentVx: Float = 0f,
    val currentVy: Float = 0f,
    val tideAmplitudeTiles: Float = 0f,
    val tidePeriodSec: Float = 6f,
    val phaseOffset: Float = 0f,
    val airPockets: List<AirPocketConfig> = emptyList()
)

data class WindZoneConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float,
    val heightTiles: Float,
    val dirX: Float,
    val dirY: Float,
    val strength: Float,
    val cycleSec: Float = 6.5f,
    val activeSec: Float = 3.2f,
    val warningLeadSec: Float = 1.1f,
    val isStorm: Boolean = false,
    val phaseOffset: Float = 0f
)

data class GlideZoneConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float,
    val heightTiles: Float,
    val liftMultiplier: Float = 1f
)

data class CrusherConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float = 2f,
    val heightTiles: Float = 2f,
    val travelTiles: Float = 3f,
    val horizontal: Boolean = false,
    val directionSign: Float = 1f,
    val idleSec: Float = 1.6f,
    val telegraphSec: Float = 0.55f,
    val extendSpeed: Float = 185f,
    val holdExtendedSec: Float = 0.55f,
    val retractSpeed: Float = 68f,
    val phaseOffset: Float = 0f,
    val plateTriggeredOnly: Boolean = false
)

data class HiddenBladeConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthPx: Float = 14f,
    val maxHeightPx: Float = 14f,
    val retractedSec: Float = 1.7f,
    val warningSec: Float = 0.52f,
    val extendedSec: Float = 0.85f,
    val phaseOffset: Float = 0f,
    val plateTriggeredOnly: Boolean = false
)

data class RotatingBladeConfig(
    val id: Int,
    val minCol: Float,
    val minRow: Float,
    val maxCol: Float,
    val maxRow: Float,
    val radiusPx: Float = 10f,
    val travelSpeed: Float = 38f,
    val spinSpeedRad: Float = 9.5f,
    val phaseOffset: Float = 0f
)

data class PressurePlateConfig(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetDoorIds: List<Int> = emptyList(),
    val targetCrusherIds: List<Int> = emptyList(),
    val targetBladeIds: List<Int> = emptyList(),
    val retriggerCooldownSec: Float = 2.0f,
    val detectsEnemies: Boolean = false
)

data class TimedDoorConfig(
    val id: Int,
    val col: Int,
    val topRow: Int,
    val bottomRow: Int,
    val openDurationSec: Float = 4.5f
)

data class ForgeCartConfig(
    val id: Int,
    val minCol: Float,
    val maxCol: Float,
    val railRow: Float,
    val widthTiles: Float = 1.6f,
    val heightPx: Float = 14f,
    val speed: Float = 54f,
    val warningSec: Float = 0.65f,
    val pauseSec: Float = 0.55f,
    val startReversed: Boolean = false
)

data class SteamVentConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val heightTiles: Float = 2.5f,
    val idleSec: Float = 1.65f,
    val warningSec: Float = 0.65f,
    val activeSec: Float = 1.0f,
    val phaseOffset: Float = 0f,
    val isFireVent: Boolean = false
)

data class LavaChannelConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float,
    val heightTiles: Float,
    val initiallyActive: Boolean = true
)

data class SluiceGateConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float = 1.2f,
    val heightTiles: Float = 2.0f,
    val initiallyOpen: Boolean = true
)

data class SluiceSwitchConfig(
    val id: Int,
    val col: Int,
    val row: Int,
    val targetGateIds: List<Int>,
    val targetChannelIds: List<Int>,
    val retriggerCooldownSec: Float = 0.55f
)

data class ThermalUpdraftConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val widthTiles: Float,
    val heightTiles: Float,
    val liftAccel: Float = 980f,
    val maxRiseSpeed: Float = 128f
)

data class RotatingHammerConfig(
    val id: Int,
    val pivotCol: Float,
    val pivotRow: Float,
    val armLengthTiles: Float = 3.4f,
    val headWidthPx: Float = 18f,
    val headHeightPx: Float = 13f,
    val speedRadPerSec: Float = 1.75f,
    val phaseOffset: Float = 0f
)

data class QuirkLauncherConfig(
    val id: Int,
    val col: Float,
    val row: Float,
    val intervalSec: Float = 3.2f
)

data class LevelBlueprint(
    val config: LevelConfig,
    val rows: List<String>,
    val enemySpawns: List<EnemySpawnConfig>,
    val eliteEnemySpawns: List<EliteEnemySpawnConfig> = emptyList(),
    val movingPlatforms: List<MovingPlatformConfig> = emptyList(),
    val collapsingPlatforms: List<CollapsingPlatformConfig> = emptyList(),
    val swingingHazards: List<SwingingHazardConfig> = emptyList(),
    val fallingRocks: List<FallingRockConfig> = emptyList(),
    val switches: List<SwitchConfig> = emptyList(),
    val lockedGates: List<LockedGateConfig> = emptyList(),
    val destructibles: List<DestructibleConfig> = emptyList(),
    val waterZones: List<WaterZoneConfig> = emptyList(),
    val windZones: List<WindZoneConfig> = emptyList(),
    val glideZones: List<GlideZoneConfig> = emptyList(),
    val crushers: List<CrusherConfig> = emptyList(),
    val hiddenBlades: List<HiddenBladeConfig> = emptyList(),
    val rotatingBlades: List<RotatingBladeConfig> = emptyList(),
    val pressurePlates: List<PressurePlateConfig> = emptyList(),
    val timedDoors: List<TimedDoorConfig> = emptyList(),
    val forgeCarts: List<ForgeCartConfig> = emptyList(),
    val steamVents: List<SteamVentConfig> = emptyList(),
    val lavaChannels: List<LavaChannelConfig> = emptyList(),
    val sluiceGates: List<SluiceGateConfig> = emptyList(),
    val sluiceSwitches: List<SluiceSwitchConfig> = emptyList(),
    val thermalUpdrafts: List<ThermalUpdraftConfig> = emptyList(),
    val rotatingHammers: List<RotatingHammerConfig> = emptyList(),
    val quirkLaunchers: List<QuirkLauncherConfig> = emptyList(),
    val defaultEnemyConfig: EnemyConfig = EnemyConfig()
)

object LevelLayoutParser {
    fun parseGrid(rows: List<String>): Array<Array<TileType>> {
        val height = rows.size
        val width = rows.maxOfOrNull { it.length } ?: 0
        return Array(height) { row ->
            val line = rows[row]
            Array(width) { col ->
                val ch = if (col < line.length) line[col] else '.'
                when (ch) {
                    'G' -> TileType.GRASS_TOP
                    'D' -> TileType.DIRT
                    'S' -> TileType.STONE
                    'M' -> TileType.MOSS_STONE
                    'K' -> TileType.CRACKED_STONE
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

    fun createEnemies(
        spawns: List<EnemySpawnConfig>,
        defaultConfig: EnemyConfig = EnemyConfig()
    ): MutableList<BasicEnemy> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return spawns.map { spawn ->
            val cfg = spawn.config
            val sx = spawn.col * ts
            val sy = (spawn.row + 1) * ts - BasicEnemy.HEIGHT
            BasicEnemy(
                id = spawn.id,
                x = sx,
                y = sy,
                startX = sx,
                patrolMinX = spawn.patrolMinCol * ts + 2f,
                patrolMaxX = (spawn.patrolMaxCol + 1) * ts - BasicEnemy.WIDTH - 2f,
                facingRight = spawn.facingRight,
                hp = cfg.maxHp,
                maxHp = cfg.maxHp,
                config = if (cfg == EnemyConfig() && defaultConfig != EnemyConfig()) defaultConfig else cfg,
                isElite = spawn.isElite
            )
        }.toMutableList()
    }

    fun createEliteEnemies(
        spawns: List<EliteEnemySpawnConfig>
    ): MutableList<EliteEnemy> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return spawns.map { spawn ->
            val cfg = spawn.config
            val sx = spawn.col * ts
            val sy = (spawn.row + 1) * ts - EliteEnemy.HEIGHT
            EliteEnemy(
                id = spawn.id,
                x = sx,
                y = sy,
                startX = sx,
                patrolMinX = spawn.patrolMinCol * ts + 2f,
                patrolMaxX = (spawn.patrolMaxCol + 1) * ts - EliteEnemy.WIDTH - 2f,
                facingRight = spawn.facingRight,
                hp = cfg.maxHp,
                maxHp = cfg.maxHp,
                config = cfg
            )
        }.toMutableList()
    }

    fun createMovingPlatforms(configs: List<MovingPlatformConfig>): MutableList<MovingPlatform> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            MovingPlatform(
                id = cfg.id,
                x = cfg.startCol * ts,
                y = cfg.startRow * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightPx,
                minX = cfg.minCol * ts,
                maxX = cfg.maxCol * ts,
                minY = cfg.minRow * ts,
                maxY = cfg.maxRow * ts,
                speedX = cfg.speedX,
                speedY = cfg.speedY,
                pauseSeconds = cfg.pauseSeconds,
                startReversed = cfg.startReversed
            )
        }.toMutableList()
    }

    fun createCollapsingPlatforms(configs: List<CollapsingPlatformConfig>): MutableList<CollapsingPlatform> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            CollapsingPlatform(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightPx,
                shakeDelay = cfg.shakeDelay,
                respawnDelay = cfg.respawnDelay,
                isFalseFloor = cfg.isFalseFloor
            )
        }.toMutableList()
    }

    fun createSwingingHazards(configs: List<SwingingHazardConfig>): MutableList<SwingingHazard> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            SwingingHazard(
                id = cfg.id,
                pivotX = cfg.pivotCol * ts + ts * 0.5f,
                pivotY = cfg.pivotRow * ts,
                lengthPx = cfg.lengthTiles * ts,
                maxAngleRad = cfg.maxAngleRad,
                speedRadPerSec = cfg.speedRadPerSec,
                phaseOffset = cfg.phaseOffset,
                bobRadiusPx = cfg.bobRadiusPx
            ).apply { reset() }
        }.toMutableList()
    }

    fun createFallingRocks(configs: List<FallingRockConfig>): MutableList<FallingRockHazard> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            FallingRockHazard(
                id = cfg.id,
                x = cfg.col * ts + 1f,
                startY = cfg.startRow * ts,
                triggerRangeX = cfg.triggerRangePx,
                warningDelay = cfg.warningDelay,
                fallSpeed = cfg.fallSpeed,
                cooldownDelay = cfg.cooldownDelay
            )
        }.toMutableList()
    }

    fun createSwitches(configs: List<SwitchConfig>): MutableList<InteractiveSwitch> {
        return configs.map { cfg ->
            InteractiveSwitch(
                id = cfg.id,
                col = cfg.col,
                row = cfg.row,
                targetGateId = cfg.targetGateId
            )
        }.toMutableList()
    }

    fun createLockedGates(configs: List<LockedGateConfig>): MutableList<LockedGate> {
        return configs.map { cfg ->
            LockedGate(
                id = cfg.id,
                col = cfg.col,
                topRow = cfg.topRow,
                bottomRow = cfg.bottomRow
            )
        }.toMutableList()
    }

    fun createDestructibles(configs: List<DestructibleConfig>): MutableList<DestructibleObject> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            DestructibleObject(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                material = cfg.material,
                maxIntegrity = cfg.maxIntegrity,
                isFloatingPlatform = cfg.isFloatingPlatform,
                blocksBossRoute = cfg.blocksBossRoute,
                canHurtOnFall = cfg.canHurtOnFall,
                breakableByFlame = cfg.breakableByFlame,
                minImpactForce = cfg.minImpactForce
            )
        }.toMutableList()
    }

    fun createWaterZones(configs: List<WaterZoneConfig>): MutableList<WaterZone> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            WaterZone(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                currentVx = cfg.currentVx,
                currentVy = cfg.currentVy,
                tideAmplitude = cfg.tideAmplitudeTiles * ts,
                tidePeriodSec = cfg.tidePeriodSec,
                phaseOffset = cfg.phaseOffset,
                airPockets = cfg.airPockets.map { ap -> AirPocket(ap.col * ts, ap.row * ts, ap.radiusPx) }
            )
        }.toMutableList()
    }

    fun createWindZones(configs: List<WindZoneConfig>): MutableList<WindZone> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            WindZone(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                baseDirX = cfg.dirX,
                baseDirY = cfg.dirY,
                strength = cfg.strength,
                cycleSec = cfg.cycleSec,
                activeSec = cfg.activeSec,
                warningLeadSec = cfg.warningLeadSec,
                isStorm = cfg.isStorm,
                phaseOffset = cfg.phaseOffset
            )
        }.toMutableList()
    }

    fun createGlideZones(configs: List<GlideZoneConfig>): MutableList<GlideZone> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            GlideZone(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                liftMultiplier = cfg.liftMultiplier
            )
        }.toMutableList()
    }

    fun createCrushers(configs: List<CrusherConfig>): MutableList<TrapCrusher> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            TrapCrusher(
                id = cfg.id,
                baseX = cfg.col * ts,
                baseY = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                travelDistance = cfg.travelTiles * ts,
                horizontal = cfg.horizontal,
                directionSign = cfg.directionSign,
                idleSec = cfg.idleSec,
                telegraphSec = cfg.telegraphSec,
                extendSpeed = cfg.extendSpeed,
                holdExtendedSec = cfg.holdExtendedSec,
                retractSpeed = cfg.retractSpeed,
                phaseOffset = cfg.phaseOffset,
                plateTriggeredOnly = cfg.plateTriggeredOnly
            )
        }.toMutableList()
    }

    fun createHiddenBlades(configs: List<HiddenBladeConfig>): MutableList<HiddenBlade> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            HiddenBlade(
                id = cfg.id,
                x = cfg.col * ts + 1f,
                y = cfg.row * ts,
                width = cfg.widthPx,
                maxHeight = cfg.maxHeightPx,
                retractedSec = cfg.retractedSec,
                warningSec = cfg.warningSec,
                extendedSec = cfg.extendedSec,
                phaseOffset = cfg.phaseOffset,
                plateTriggeredOnly = cfg.plateTriggeredOnly
            )
        }.toMutableList()
    }

    fun createRotatingBlades(configs: List<RotatingBladeConfig>): MutableList<RotatingBlade> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            RotatingBlade(
                id = cfg.id,
                minX = cfg.minCol * ts + ts * 0.5f,
                minY = cfg.minRow * ts + ts * 0.5f,
                maxX = cfg.maxCol * ts + ts * 0.5f,
                maxY = cfg.maxRow * ts + ts * 0.5f,
                radius = cfg.radiusPx,
                travelSpeed = cfg.travelSpeed,
                spinSpeedRad = cfg.spinSpeedRad,
                phaseOffset = cfg.phaseOffset
            )
        }.toMutableList()
    }

    fun createPressurePlates(configs: List<PressurePlateConfig>): MutableList<PressurePlate> =
        configs.map { cfg ->
            PressurePlate(
                id = cfg.id,
                col = cfg.col,
                row = cfg.row,
                targetDoorIds = cfg.targetDoorIds,
                targetCrusherIds = cfg.targetCrusherIds,
                targetBladeIds = cfg.targetBladeIds,
                retriggerCooldownSec = cfg.retriggerCooldownSec,
                detectsEnemies = cfg.detectsEnemies
            )
        }.toMutableList()

    fun createTimedDoors(configs: List<TimedDoorConfig>): MutableList<TimedDoor> =
        configs.map { cfg ->
            TimedDoor(
                id = cfg.id,
                col = cfg.col,
                topRow = cfg.topRow,
                bottomRow = cfg.bottomRow,
                openDurationSec = cfg.openDurationSec
            )
        }.toMutableList()

    fun createForgeCarts(configs: List<ForgeCartConfig>): MutableList<ForgeCart> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            ForgeCart(
                id = cfg.id,
                minX = cfg.minCol * ts,
                maxX = cfg.maxCol * ts,
                y = cfg.railRow * ts - cfg.heightPx,
                width = cfg.widthTiles * ts,
                height = cfg.heightPx,
                speed = cfg.speed,
                warningSec = cfg.warningSec,
                pauseSec = cfg.pauseSec,
                startReversed = cfg.startReversed
            )
        }.toMutableList()
    }

    fun createSteamVents(configs: List<SteamVentConfig>): MutableList<SteamVentHazard> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            SteamVentHazard(
                id = cfg.id,
                x = cfg.col * ts + 2f,
                nozzleY = cfg.row * ts,
                width = ts - 4f,
                jetHeight = cfg.heightTiles * ts,
                idleSec = cfg.idleSec,
                warningSec = cfg.warningSec,
                activeSec = cfg.activeSec,
                phaseOffset = cfg.phaseOffset,
                isFireVent = cfg.isFireVent
            )
        }.toMutableList()
    }

    fun createLavaChannels(configs: List<LavaChannelConfig>): MutableList<LavaChannel> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            LavaChannel(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                initiallyActive = cfg.initiallyActive
            )
        }.toMutableList()
    }

    fun createSluiceGates(configs: List<SluiceGateConfig>): MutableList<SluiceGate> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            SluiceGate(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                initiallyOpen = cfg.initiallyOpen
            )
        }.toMutableList()
    }

    fun createSluiceSwitches(configs: List<SluiceSwitchConfig>): MutableList<SluiceSwitch> =
        configs.map { cfg ->
            SluiceSwitch(
                id = cfg.id,
                col = cfg.col,
                row = cfg.row,
                targetGateIds = cfg.targetGateIds,
                targetChannelIds = cfg.targetChannelIds,
                retriggerCooldownSec = cfg.retriggerCooldownSec
            )
        }.toMutableList()

    fun createThermalUpdrafts(configs: List<ThermalUpdraftConfig>): MutableList<ThermalUpdraftZone> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            ThermalUpdraftZone(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightTiles * ts,
                liftAccel = cfg.liftAccel,
                maxRiseSpeed = cfg.maxRiseSpeed
            )
        }.toMutableList()
    }

    fun createRotatingHammers(configs: List<RotatingHammerConfig>): MutableList<RotatingForgeHammer> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            RotatingForgeHammer(
                id = cfg.id,
                pivotX = cfg.pivotCol * ts,
                pivotY = cfg.pivotRow * ts,
                armLengthPx = cfg.armLengthTiles * ts,
                headWidth = cfg.headWidthPx,
                headHeight = cfg.headHeightPx,
                speedRadPerSec = cfg.speedRadPerSec,
                phaseOffset = cfg.phaseOffset
            )
        }.toMutableList()
    }

    fun createQuirkLaunchers(configs: List<QuirkLauncherConfig>): MutableList<QuirkSlagLauncher> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            QuirkSlagLauncher(
                id = cfg.id,
                x = cfg.col * ts,
                y = cfg.row * ts,
                intervalSec = cfg.intervalSec
            )
        }.toMutableList()
    }
}

interface GameLevel {
    val config: LevelConfig
    val rows: List<String>

    fun createGrid(): Array<Array<TileType>>
    fun createEnemies(): MutableList<BasicEnemy>
    fun createEliteEnemies(): MutableList<EliteEnemy> = mutableListOf()
    fun createMovingPlatforms(): MutableList<MovingPlatform> = mutableListOf()
    fun createCollapsingPlatforms(): MutableList<CollapsingPlatform> = mutableListOf()
    fun createSwingingHazards(): MutableList<SwingingHazard> = mutableListOf()
    fun createFallingRocks(): MutableList<FallingRockHazard> = mutableListOf()
    fun createSwitches(): MutableList<InteractiveSwitch> = mutableListOf()
    fun createLockedGates(): MutableList<LockedGate> = mutableListOf()
    fun createDestructibles(): MutableList<DestructibleObject> = mutableListOf()
    fun createWaterZones(): MutableList<WaterZone> = mutableListOf()
    fun createWindZones(): MutableList<WindZone> = mutableListOf()
    fun createGlideZones(): MutableList<GlideZone> = mutableListOf()
    fun createCrushers(): MutableList<TrapCrusher> = mutableListOf()
    fun createHiddenBlades(): MutableList<HiddenBlade> = mutableListOf()
    fun createRotatingBlades(): MutableList<RotatingBlade> = mutableListOf()
    fun createPressurePlates(): MutableList<PressurePlate> = mutableListOf()
    fun createTimedDoors(): MutableList<TimedDoor> = mutableListOf()
    fun createForgeCarts(): MutableList<ForgeCart> = mutableListOf()
    fun createSteamVents(): MutableList<SteamVentHazard> = mutableListOf()
    fun createLavaChannels(): MutableList<LavaChannel> = mutableListOf()
    fun createSluiceGates(): MutableList<SluiceGate> = mutableListOf()
    fun createSluiceSwitches(): MutableList<SluiceSwitch> = mutableListOf()
    fun createThermalUpdrafts(): MutableList<ThermalUpdraftZone> = mutableListOf()
    fun createRotatingHammers(): MutableList<RotatingForgeHammer> = mutableListOf()
    fun createQuirkLaunchers(): MutableList<QuirkSlagLauncher> = mutableListOf()
}

open class BlueprintGameLevel(
    val blueprint: LevelBlueprint
) : GameLevel {
    override val config: LevelConfig get() = blueprint.config
    override val rows: List<String> get() = blueprint.rows

    override fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(blueprint.rows)

    override fun createEnemies(): MutableList<BasicEnemy> =
        LevelLayoutParser.createEnemies(blueprint.enemySpawns, blueprint.defaultEnemyConfig)

    override fun createEliteEnemies(): MutableList<EliteEnemy> =
        LevelLayoutParser.createEliteEnemies(blueprint.eliteEnemySpawns)

    override fun createMovingPlatforms(): MutableList<MovingPlatform> =
        LevelLayoutParser.createMovingPlatforms(blueprint.movingPlatforms)

    override fun createCollapsingPlatforms(): MutableList<CollapsingPlatform> =
        LevelLayoutParser.createCollapsingPlatforms(blueprint.collapsingPlatforms)

    override fun createSwingingHazards(): MutableList<SwingingHazard> =
        LevelLayoutParser.createSwingingHazards(blueprint.swingingHazards)

    override fun createFallingRocks(): MutableList<FallingRockHazard> =
        LevelLayoutParser.createFallingRocks(blueprint.fallingRocks)

    override fun createSwitches(): MutableList<InteractiveSwitch> =
        LevelLayoutParser.createSwitches(blueprint.switches)

    override fun createLockedGates(): MutableList<LockedGate> =
        LevelLayoutParser.createLockedGates(blueprint.lockedGates)

    override fun createDestructibles(): MutableList<DestructibleObject> =
        LevelLayoutParser.createDestructibles(blueprint.destructibles)

    override fun createWaterZones(): MutableList<WaterZone> =
        LevelLayoutParser.createWaterZones(blueprint.waterZones)

    override fun createWindZones(): MutableList<WindZone> =
        LevelLayoutParser.createWindZones(blueprint.windZones)

    override fun createGlideZones(): MutableList<GlideZone> =
        LevelLayoutParser.createGlideZones(blueprint.glideZones)

    override fun createCrushers(): MutableList<TrapCrusher> =
        LevelLayoutParser.createCrushers(blueprint.crushers)

    override fun createHiddenBlades(): MutableList<HiddenBlade> =
        LevelLayoutParser.createHiddenBlades(blueprint.hiddenBlades)

    override fun createRotatingBlades(): MutableList<RotatingBlade> =
        LevelLayoutParser.createRotatingBlades(blueprint.rotatingBlades)

    override fun createPressurePlates(): MutableList<PressurePlate> =
        LevelLayoutParser.createPressurePlates(blueprint.pressurePlates)

    override fun createTimedDoors(): MutableList<TimedDoor> =
        LevelLayoutParser.createTimedDoors(blueprint.timedDoors)

    override fun createForgeCarts(): MutableList<ForgeCart> =
        LevelLayoutParser.createForgeCarts(blueprint.forgeCarts)

    override fun createSteamVents(): MutableList<SteamVentHazard> =
        LevelLayoutParser.createSteamVents(blueprint.steamVents)

    override fun createLavaChannels(): MutableList<LavaChannel> =
        LevelLayoutParser.createLavaChannels(blueprint.lavaChannels)

    override fun createSluiceGates(): MutableList<SluiceGate> =
        LevelLayoutParser.createSluiceGates(blueprint.sluiceGates)

    override fun createSluiceSwitches(): MutableList<SluiceSwitch> =
        LevelLayoutParser.createSluiceSwitches(blueprint.sluiceSwitches)

    override fun createThermalUpdrafts(): MutableList<ThermalUpdraftZone> =
        LevelLayoutParser.createThermalUpdrafts(blueprint.thermalUpdrafts)

    override fun createRotatingHammers(): MutableList<RotatingForgeHammer> =
        LevelLayoutParser.createRotatingHammers(blueprint.rotatingHammers)

    override fun createQuirkLaunchers(): MutableList<QuirkSlagLauncher> =
        LevelLayoutParser.createQuirkLaunchers(blueprint.quirkLaunchers)
}

object LevelRegistry {
    const val SANDBOX_LEVEL_NAME = "Coming Soon"

    val all: List<GameLevel> = emptyList()

    val defaultLevel: GameLevel = BlueprintGameLevel(
        LevelBlueprint(
            config = LevelConfig(
                id = "sandbox",
                name = SANDBOX_LEVEL_NAME,
                folderPath = "world/sandbox",
                tileSize = GameConstants.TILE_SIZE,
                rows = 12,
                cols = 24,
                spawnX = 32f,
                spawnRow = 9,
                floatingPlatformMinRow = 5,
                floatingPlatformMaxRow = 7,
                defaultDragonId = "red-dragon",
                parTimeSeconds = 60,
                biome = LevelBiome.EMERALD_FOOTHILLS
            ),
            rows = listOf(
                "........................",
                "........................",
                "........................",
                "........................",
                "........................",
                "........................",
                "........................",
                "........................",
                "........................",
                "........................",
                "GGGGGGGGGGGGGGGGGGGGGGGG",
                "DDDDDDDDDDDDDDDDDDDDDDDD"
            ),
            enemySpawns = emptyList()
        )
    )

    fun getById(id: String): GameLevel = all.firstOrNull { it.config.id == id } ?: defaultLevel

    fun nextLevelAfter(currentId: String): GameLevel? {
        val idx = all.indexOfFirst { it.config.id == currentId }
        return if (idx in 0 until all.lastIndex) all[idx + 1] else null
    }
}
