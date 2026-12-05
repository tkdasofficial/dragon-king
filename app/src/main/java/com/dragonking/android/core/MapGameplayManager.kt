package com.dragonking.android.core

import com.dragonking.android.entities.enemies.basicenemy.EnemyController
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyController
import com.dragonking.android.world.GameLevel
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Centralized map gameplay runtime coordinating:
 * - Level grid construction, moving platforms, and Level 3+ shared mechanics
 * - Coin collection ([CoinManager])
 * - Silver & Golden Gate triggers ([GateCheckpointManager])
 * - Hazard triggers (spikes, swinging hazards, falling rocks, pits) and entity lifecycle ([EnemyController], [CombatDamageManager])
 */
class MapGameplayManager {
    val coinManager = CoinManager()
    val gateManager = GateCheckpointManager()
    val combatManager = CombatDamageManager()
    val enemyController = EnemyController()
    val eliteEnemyController = EliteEnemyController()
    val movingPlatforms = mutableListOf<MovingPlatform>()
    val collapsingPlatforms = mutableListOf<CollapsingPlatform>()
    val swingingHazards = mutableListOf<SwingingHazard>()
    val fallingRocks = mutableListOf<FallingRockHazard>()
    val switches = mutableListOf<InteractiveSwitch>()
    val lockedGates = mutableListOf<LockedGate>()
    val destructibles = mutableListOf<DestructibleObject>()
    val waterZones = mutableListOf<WaterZone>()
    val windZones = mutableListOf<WindZone>()
    val glideZones = mutableListOf<GlideZone>()
    val trapCoordinator = TrapMechanismCoordinator()
    val crucibleCoordinator = CrucibleMechanismCoordinator()

    var grid: Array<Array<TileType>> = Array(15) { Array(24) { TileType.EMPTY } }
        private set

    val levelRows: Int get() = grid.size
    val levelCols: Int get() = grid[0].size
    val worldWidth: Float get() = levelCols * GameConstants.TILE_SIZE.toFloat()
    val worldHeight: Float get() = levelRows * GameConstants.TILE_SIZE.toFloat()

    fun loadLevel(level: GameLevel) {
        grid = level.createGrid()
        enemyController.load(level.createEnemies())
        eliteEnemyController.load(level.createEliteEnemies())

        movingPlatforms.clear()
        movingPlatforms.addAll(level.createMovingPlatforms())
        for (mp in movingPlatforms) mp.reset()

        collapsingPlatforms.clear()
        collapsingPlatforms.addAll(level.createCollapsingPlatforms())
        for (cp in collapsingPlatforms) cp.reset()

        swingingHazards.clear()
        swingingHazards.addAll(level.createSwingingHazards())
        for (sh in swingingHazards) sh.reset()

        fallingRocks.clear()
        fallingRocks.addAll(level.createFallingRocks())
        val ts = GameConstants.TILE_SIZE.toFloat()
        for (rock in fallingRocks) {
            rock.reset()
            val rockCol = ((rock.x + rock.width * 0.5f) / ts).toInt().coerceIn(0, levelCols - 1)
            val startCheckRow = ((rock.startY / ts).toInt() + 1).coerceIn(0, levelRows - 1)
            var foundStopY = worldHeight + 16f
            for (r in startCheckRow until levelRows) {
                if (grid[r][rockCol].solid) {
                    foundStopY = r * ts - rock.height
                    break
                }
            }
            rock.stopY = foundStopY
        }

        switches.clear()
        switches.addAll(level.createSwitches())
        for (sw in switches) sw.reset()

        lockedGates.clear()
        lockedGates.addAll(level.createLockedGates())
        for (gate in lockedGates) gate.reset()

        destructibles.clear()
        destructibles.addAll(level.createDestructibles())
        for (obj in destructibles) obj.reset()

        waterZones.clear()
        waterZones.addAll(level.createWaterZones())
        for (wz in waterZones) wz.reset()

        windZones.clear()
        windZones.addAll(level.createWindZones())
        for (wz in windZones) wz.reset()

        glideZones.clear()
        glideZones.addAll(level.createGlideZones())

        trapCoordinator.clearAndLoad(
            crusherList = level.createCrushers(),
            bladeList = level.createHiddenBlades(),
            sawList = level.createRotatingBlades(),
            plateList = level.createPressurePlates(),
            doorList = level.createTimedDoors()
        )
        crucibleCoordinator.clearAndLoad(
            carts = level.createForgeCarts(),
            vents = level.createSteamVents(),
            channels = level.createLavaChannels(),
            gates = level.createSluiceGates(),
            switches = level.createSluiceSwitches(),
            updrafts = level.createThermalUpdrafts(),
            hammers = level.createRotatingHammers(),
            launchers = level.createQuirkLaunchers()
        )

        coinManager.initializeFromGrid(grid)
        gateManager.initialize(grid, level.config, levelCols)
        combatManager.resetStats()
    }

    fun resetTransientMechanicsOnRespawn() {
        for (i in collapsingPlatforms.indices) {
            collapsingPlatforms[i].reset()
        }
        for (i in fallingRocks.indices) {
            fallingRocks[i].reset()
        }
        trapCoordinator.resetTransientOnRespawn()
        crucibleCoordinator.resetTransientOnRespawn()
    }

    fun snapshotMovingPlatforms() {
        for (i in movingPlatforms.indices) {
            val mp = movingPlatforms[i]
            mp.renderPrevX = mp.x
            mp.renderPrevY = mp.y
        }
    }

    fun snapshotMechanicsRenderPositions() {
        for (i in swingingHazards.indices) {
            val sh = swingingHazards[i]
            sh.renderPrevBobX = sh.bobX
            sh.renderPrevBobY = sh.bobY
        }
        for (i in fallingRocks.indices) {
            val rock = fallingRocks[i]
            rock.renderPrevY = rock.y
        }
        trapCoordinator.snapshotRenderPositions()
        crucibleCoordinator.snapshotRenderPositions()
    }

    fun updateMovingPlatforms(dt: Float) {
        for (mp in movingPlatforms) {
            val oldX = mp.x
            val oldY = mp.y
            if (mp.pauseTimer > 0f) {
                mp.pauseTimer = max(0f, mp.pauseTimer - dt)
                mp.dx = 0f
                mp.dy = 0f
                continue
            }

            var hitBound = false
            if (mp.speedX > 0f && mp.maxX > mp.minX) {
                var nx = mp.x + mp.dir * mp.speedX * dt
                if (nx >= mp.maxX) {
                    nx = mp.maxX
                    hitBound = true
                } else if (nx <= mp.minX) {
                    nx = mp.minX
                    hitBound = true
                }
                mp.x = nx
            }
            if (mp.speedY > 0f && mp.maxY > mp.minY) {
                var ny = mp.y + mp.dir * mp.speedY * dt
                if (ny >= mp.maxY) {
                    ny = mp.maxY
                    hitBound = true
                } else if (ny <= mp.minY) {
                    ny = mp.minY
                    hitBound = true
                }
                mp.y = ny
            }

            if (hitBound) {
                mp.dir = -mp.dir
                mp.pauseTimer = mp.pauseSeconds
            }
            mp.dx = mp.x - oldX
            mp.dy = mp.y - oldY
        }
    }

    fun updateMechanics(
        dt: Float,
        animTime: Float,
        standingCollapsingPlatformId: Int,
        dragonX: Float,
        dragonY: Float,
        particles: Array<FireParticle>,
        session: LevelSessionManager,
        onHazardHit: () -> Unit,
        onBurst: (Float, Float, ParticleKind, Int) -> Unit,
        onShake: (Float) -> Unit,
        debrisPool: DebrisFragmentPool? = null
    ) {
        val dLeft = dragonX + 1f
        val dRight = dragonX + GameConstants.DRAGON_WIDTH - 1f
        val dTop = dragonY + 1f
        val dBottom = dragonY + GameConstants.DRAGON_HEIGHT - 1f

        // 1. Collapsing Platforms
        for (i in collapsingPlatforms.indices) {
            val cp = collapsingPlatforms[i]
            when (cp.state) {
                CollapsingPlatformState.INTACT -> {
                    if (cp.id == standingCollapsingPlatformId) {
                        cp.state = CollapsingPlatformState.SHAKING
                        cp.timer = cp.shakeDelay
                    }
                }
                CollapsingPlatformState.SHAKING -> {
                    cp.timer = max(0f, cp.timer - dt)
                    if (cp.timer <= 0f) {
                        cp.state = CollapsingPlatformState.COLLAPSED
                        cp.timer = cp.respawnDelay
                        session.emit(GameplayEvent.PlatformCollapsed(cp.id))
                        onBurst(cp.x + cp.width * 0.5f, cp.y + cp.height * 0.5f, ParticleKind.WOOD_ASH, 8)
                    }
                }
                CollapsingPlatformState.COLLAPSED -> {
                    cp.timer = max(0f, cp.timer - dt)
                    if (cp.timer <= 0f) {
                        cp.state = CollapsingPlatformState.INTACT
                        cp.timer = 0f
                    }
                }
            }
        }

        // 2. Swinging Pendulum Hazards
        for (i in swingingHazards.indices) {
            val sh = swingingHazards[i]
            sh.angleRad = sh.maxAngleRad * sin(animTime * sh.speedRadPerSec + sh.phaseOffset)
            sh.bobX = sh.pivotX + sin(sh.angleRad) * sh.lengthPx
            sh.bobY = sh.pivotY + cos(sh.angleRad) * sh.lengthPx

            val closestX = sh.bobX.coerceIn(dLeft, dRight)
            val closestY = sh.bobY.coerceIn(dTop, dBottom)
            val dx = sh.bobX - closestX
            val dy = sh.bobY - closestY
            val effectiveR = max(2f, sh.bobRadiusPx - 1.5f)
            if (dx * dx + dy * dy <= effectiveR * effectiveR) {
                onHazardHit()
            }
        }

        // 3. Falling Rock Hazards (with warning telegraph)
        for (i in fallingRocks.indices) {
            val rock = fallingRocks[i]
            when (rock.state) {
                FallingRockState.IDLE -> {
                    val inTriggerX = dragonX + GameConstants.DRAGON_WIDTH > rock.x - rock.triggerRangeX &&
                        dragonX < rock.x + rock.width + rock.triggerRangeX
                    if (inTriggerX && dragonY >= rock.startY - 16f) {
                        rock.state = FallingRockState.WARNING
                        rock.timer = rock.warningDelay
                        rock.y = rock.startY
                        rock.vy = 0f
                    }
                }
                FallingRockState.WARNING -> {
                    rock.timer = max(0f, rock.timer - dt)
                    if (rock.timer <= 0f) {
                        rock.state = FallingRockState.FALLING
                        rock.vy = rock.fallSpeed
                    }
                }
                FallingRockState.FALLING -> {
                    rock.y += rock.fallSpeed * dt
                    val hitsDragon = dRight > rock.x && dLeft < rock.x + rock.width &&
                        dBottom > rock.y && dTop < rock.y + rock.height
                    if (hitsDragon) {
                        onHazardHit()
                    }
                    if (rock.y >= rock.stopY) {
                        rock.y = rock.stopY
                        rock.vy = 0f
                        rock.state = FallingRockState.COOLDOWN
                        rock.timer = rock.cooldownDelay
                        onBurst(rock.x + rock.width * 0.5f, rock.y + rock.height, ParticleKind.WOOD_ASH, 8)
                        onShake(0.08f)
                    }
                }
                FallingRockState.COOLDOWN -> {
                    rock.timer = max(0f, rock.timer - dt)
                    if (rock.timer <= 0f) {
                        rock.reset()
                    }
                }
            }
        }

        // 4. Interactive Switches & Locked Gates
        val ts = GameConstants.TILE_SIZE.toFloat()
        for (i in switches.indices) {
            val sw = switches[i]
            if (sw.activated) continue
            val sx = sw.col * ts
            val sy = sw.row * ts
            var triggered = dragonX + GameConstants.DRAGON_WIDTH > sx - 2f &&
                dragonX < sx + ts + 2f &&
                dragonY + GameConstants.DRAGON_HEIGHT > sy - 2f &&
                dragonY < sy + ts + 2f
            if (!triggered) {
                for (p in particles) {
                    if (!p.active || p.kind != ParticleKind.FLAME) continue
                    if (p.x >= sx - 3f && p.x <= sx + ts + 3f && p.y >= sy - 3f && p.y <= sy + ts + 3f) {
                        triggered = true
                        break
                    }
                }
            }
            if (triggered) {
                sw.activated = true
                for (g in lockedGates.indices) {
                    if (lockedGates[g].id == sw.targetGateId) {
                        lockedGates[g].isOpen = true
                    }
                }
                onBurst(sx + ts * 0.5f, sy + ts * 0.5f, ParticleKind.SPARK, 12)
                session.emit(GameplayEvent.SwitchActivated(sw.id, sw.targetGateId))
            }
        }

        for (i in lockedGates.indices) {
            val gate = lockedGates[i]
            if (gate.isOpen && gate.openProgress < 1f) {
                gate.openProgress = min(1f, gate.openProgress + dt * 3f)
            }
        }

        // 5. Water tides, Wind gusts & Level 4 torture mechanisms
        for (i in waterZones.indices) {
            waterZones[i].step(animTime)
        }
        for (i in windZones.indices) {
            val wz = windZones[i]
            val gustStarted = wz.step(animTime)
            if (gustStarted) {
                session.emit(GameplayEvent.WindGustStarted(wz.id, wz.isStorm))
            }
        }
        trapCoordinator.step(
            dt = dt,
            dragonX = dragonX,
            dragonY = dragonY,
            session = session,
            onHazardHit = onHazardHit,
            onShake = onShake,
            onBurst = onBurst,
            onTrapTriggered = {},
            enemies = enemyController.enemies
        )
        if (debrisPool != null) {
            crucibleCoordinator.stepMechanics(
                dt = dt,
                dragonX = dragonX,
                dragonY = dragonY,
                particles = particles,
                enemies = enemyController.enemies,
                session = session,
                debrisPool = debrisPool,
                onHazardHit = onHazardHit,
                onBurst = onBurst,
                onRumble = onShake
            )
        }
    }

    fun evaluatePlayerTriggers(
        prevDragonX: Float,
        dragonX: Float,
        dragonY: Float,
        session: LevelSessionManager,
        onSparkBurst: (Float, Float, Int) -> Unit,
        onSpikeHit: () -> Unit,
        onVictory: (Float, Float) -> Unit,
        goalLocked: Boolean = false
    ): Boolean {
        val cleared = gateManager.evaluateGateCrossings(
            grid = grid,
            levelRows = levelRows,
            levelCols = levelCols,
            prevDragonX = prevDragonX,
            dragonX = dragonX,
            dragonY = dragonY,
            session = session,
            onGateBurst = { bx, by -> onSparkBurst(bx, by, 12) },
            onVictory = onVictory,
            goalLocked = goalLocked
        )
        if (cleared) return true

        val ts = GameConstants.TILE_SIZE
        val leftCol = (dragonX / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((dragonX + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (dragonY / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((dragonY + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                when (grid[r][c]) {
                    TileType.GEM -> {
                        coinManager.collectAt(
                            row = r,
                            col = c,
                            grid = grid,
                            session = session,
                            onCollectBurst = { bx, by -> onSparkBurst(bx, by, 8) }
                        )
                    }
                    TileType.SPIKE -> {
                        val spikeTop = r * ts + 6f
                        if (dragonY + GameConstants.DRAGON_HEIGHT > spikeTop) {
                            onSpikeHit()
                        }
                    }
                    else -> {}
                }
            }
        }
        return false
    }
}
