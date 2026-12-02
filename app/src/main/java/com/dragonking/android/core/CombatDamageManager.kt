package com.dragonking.android.core

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyAi
import kotlin.math.min

/**
 * Centralized combat & environmental damage resolver:
 * - Fire breath particle collisions against burnable crates, unlit braziers, solid walls, and living enemies
 * - Player HP, invulnerability window, knockback, pit-fall recovery, and defeat transitions
 */
class CombatDamageManager {
    var cratesBurned: Int = 0
        private set
    var braziersLit: Int = 0
        private set
    var enemiesDefeated: Int = 0
        private set
    var gridRevision: Int = 0
        private set

    fun resetStats() {
        cratesBurned = 0
        braziersLit = 0
        enemiesDefeated = 0
        gridRevision = 0
    }

    fun resolveFlameTileInteraction(
        particle: FireParticle,
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        session: LevelSessionManager,
        onShake: (Float) -> Unit,
        onSpawnBurst: (Float, Float, ParticleKind, Int) -> Unit
    ) {
        if (particle.kind != ParticleKind.FLAME || !particle.deadlyToEnemies) return

        val ts = GameConstants.TILE_SIZE
        val col = ((particle.x + particle.size * 0.5f) / ts).toInt()
        val row = ((particle.y + particle.size * 0.5f) / ts).toInt()
        if (row !in 0 until levelRows || col !in 0 until levelCols) return

        val tile = grid[row][col]
        when {
            tile == TileType.CRATE -> {
                grid[row][col] = TileType.EMPTY
                cratesBurned++
                gridRevision++
                onShake(0.08f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 10)
                particle.active = false
                session.emit(GameplayEvent.CrateBurned(row, col))
            }
            tile == TileType.CRACKED_STONE -> {
                grid[row][col] = TileType.EMPTY
                gridRevision++
                onShake(0.10f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 12)
                particle.active = false
                session.emit(GameplayEvent.HiddenPassageOpened(row, col))
            }
            tile.burnable -> {
                grid[row][col] = TileType.EMPTY
                cratesBurned++
                gridRevision++
                onShake(0.08f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 10)
                particle.active = false
                session.emit(GameplayEvent.CrateBurned(row, col))
            }
            tile == TileType.BRAZIER_OFF -> {
                grid[row][col] = TileType.BRAZIER_ON
                braziersLit++
                onSpawnBurst(col * ts + 8f, row * ts + 4f, ParticleKind.SPARK, 8)
                session.emit(GameplayEvent.BrazierLit(row, col))
            }
            tile.solid -> {
                particle.kind = ParticleKind.SMOKE
                particle.deadlyToEnemies = false
                particle.vx *= 0.15f
                particle.vy = -22f
                particle.maxLife = min(particle.maxLife, particle.life + 0.14f)
            }
        }
    }

    fun resolveFlameHitsOnEnemy(
        enemy: BasicEnemy,
        particles: Array<FireParticle>,
        session: LevelSessionManager,
        onShake: (Float) -> Unit,
        onSpawnBurst: (Float, Float, ParticleKind, Int) -> Unit
    ) {
        if (enemy.isPermanentlyDead) return

        for (p in particles) {
            if (!p.active || !p.deadlyToEnemies) continue
            if (p.x + p.size >= enemy.x && p.x <= enemy.x + enemy.width &&
                p.y + p.size >= enemy.y && p.y <= enemy.y + enemy.height
            ) {
                val knockDir = if (p.vx >= 0f) 1f else -1f
                val wasInvuln = enemy.hitInvulnTimer > 0f
                val killed = BasicEnemyAi.applyDamage(enemy, amount = 1, knockbackDir = knockDir)

                p.kind = ParticleKind.SMOKE
                p.deadlyToEnemies = false
                p.vx *= 0.15f
                p.vy = -22f
                p.maxLife = min(p.maxLife, p.life + 0.14f)

                if (!wasInvuln) {
                    onShake(if (killed) 0.12f else 0.06f)
                    onSpawnBurst(
                        enemy.x + enemy.width * 0.5f,
                        enemy.y + enemy.height * 0.45f,
                        ParticleKind.SPARK,
                        if (killed) 14 else 6
                    )
                    if (killed) {
                        enemiesDefeated++
                        session.emit(GameplayEvent.EnemyDefeated(enemy.id))
                        if (enemy.isElite) {
                            session.emit(GameplayEvent.EliteDefeated(enemy.id))
                        }
                    }
                    break
                }
            }
        }
    }

    fun resolveFlameHitsOnEliteEnemy(
        enemy: EliteEnemy,
        particles: Array<FireParticle>,
        session: LevelSessionManager,
        onShake: (Float) -> Unit,
        onSpawnBurst: (Float, Float, ParticleKind, Int) -> Unit
    ) {
        if (enemy.isPermanentlyDead) return

        for (p in particles) {
            if (!p.active || !p.deadlyToEnemies) continue
            if (p.x + p.size >= enemy.x && p.x <= enemy.x + enemy.width &&
                p.y + p.size >= enemy.y && p.y <= enemy.y + enemy.height
            ) {
                val knockDir = if (p.vx >= 0f) 1f else -1f
                val wasInvuln = enemy.hitInvulnTimer > 0f
                val killed = EliteEnemyAi.applyDamage(enemy, amount = 1, knockbackDir = knockDir)

                p.kind = ParticleKind.SMOKE
                p.deadlyToEnemies = false
                p.vx *= 0.15f
                p.vy = -22f
                p.maxLife = min(p.maxLife, p.life + 0.14f)

                if (!wasInvuln) {
                    onShake(if (killed) 0.13f else 0.06f)
                    onSpawnBurst(
                        enemy.x + enemy.width * 0.5f,
                        enemy.y + enemy.height * 0.45f,
                        ParticleKind.SPARK,
                        if (killed) 16 else 7
                    )
                    if (killed) {
                        enemiesDefeated++
                        session.emit(GameplayEvent.EnemyDefeated(enemy.id))
                        session.emit(GameplayEvent.EliteDefeated(enemy.id))
                    }
                    break
                }
            }
        }
    }
}
