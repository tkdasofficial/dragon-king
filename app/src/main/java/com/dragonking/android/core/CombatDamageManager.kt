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

    private val blastHitEnemyIds = IntArray(32) { -1 }
    private val blastHitBlastIds = IntArray(32) { -1 }
    private var blastHitWriteIdx: Int = 0

    fun resetStats() {
        cratesBurned = 0
        braziersLit = 0
        enemiesDefeated = 0
        gridRevision = 0
        blastHitEnemyIds.fill(-1)
        blastHitBlastIds.fill(-1)
        blastHitWriteIdx = 0
    }

    private fun wasEnemyHitByBlast(targetKey: Int, blastId: Int): Boolean {
        if (blastId <= 0) return false
        for (i in blastHitEnemyIds.indices) {
            if (blastHitEnemyIds[i] == targetKey && blastHitBlastIds[i] == blastId) {
                return true
            }
        }
        return false
    }

    private fun markEnemyHitByBlast(targetKey: Int, blastId: Int) {
        if (blastId <= 0) return
        blastHitEnemyIds[blastHitWriteIdx] = targetKey
        blastHitBlastIds[blastHitWriteIdx] = blastId
        blastHitWriteIdx = (blastHitWriteIdx + 1) % blastHitEnemyIds.size
    }

    fun hasVorakBeenHitByBlast(blastId: Int): Boolean = wasEnemyHitByBlast(VORAK_TARGET_KEY, blastId)

    fun markVorakHitByBlast(blastId: Int) = markEnemyHitByBlast(VORAK_TARGET_KEY, blastId)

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
                if (!particle.isFireBlast) particle.active = false
                session.emit(GameplayEvent.CrateBurned(row, col))
            }
            tile == TileType.CRACKED_STONE -> {
                grid[row][col] = TileType.EMPTY
                gridRevision++
                onShake(0.10f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 12)
                if (!particle.isFireBlast) particle.active = false
                session.emit(GameplayEvent.HiddenPassageOpened(row, col))
            }
            tile.burnable -> {
                grid[row][col] = TileType.EMPTY
                cratesBurned++
                gridRevision++
                onShake(0.08f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 10)
                if (!particle.isFireBlast) particle.active = false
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
                val targetKey = enemy.id
                if (p.isFireBlast && wasEnemyHitByBlast(targetKey, p.blastId)) {
                    continue
                }
                val knockDir = if (p.vx >= 0f) 1f else -1f
                val wasInvuln = !p.isFireBlast && enemy.hitInvulnTimer > 0f
                val killed = BasicEnemyAi.applyDamage(
                    enemy = enemy,
                    amount = p.damage,
                    knockbackDir = knockDir,
                    knockbackMultiplier = if (p.isFireBlast) GameConstants.FIRE_BLAST_KNOCKBACK_MULT else 1f,
                    bypassInvuln = p.isFireBlast,
                    breakGuard = p.isFireBlast
                )
                if (p.isFireBlast) {
                    markEnemyHitByBlast(targetKey, p.blastId)
                }

                if (!p.isFireBlast) {
                    p.kind = ParticleKind.SMOKE
                    p.deadlyToEnemies = false
                    p.vx *= 0.15f
                    p.vy = -22f
                    p.maxLife = min(p.maxLife, p.life + 0.14f)
                }

                if (!wasInvuln) {
                    if (p.isFireBlast) {
                        enemy.hitInvulnTimer = GameConstants.NORMAL_FIRE_HIT_INTERVAL
                    }
                    onShake(if (killed || p.isFireBlast) 0.12f else 0.06f)
                    onSpawnBurst(
                        enemy.x + enemy.width * 0.5f,
                        enemy.y + enemy.height * 0.45f,
                        ParticleKind.SPARK,
                        if (killed) 14 else if (p.isFireBlast) 11 else 6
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
                val targetKey = ELITE_KEY_OFFSET + enemy.id
                if (p.isFireBlast && wasEnemyHitByBlast(targetKey, p.blastId)) {
                    continue
                }
                val knockDir = if (p.vx >= 0f) 1f else -1f
                val wasInvuln = !p.isFireBlast && enemy.hitInvulnTimer > 0f
                val killed = EliteEnemyAi.applyDamage(
                    enemy = enemy,
                    amount = p.damage,
                    knockbackDir = knockDir,
                    knockbackMultiplier = if (p.isFireBlast) GameConstants.FIRE_BLAST_KNOCKBACK_MULT else 1f,
                    bypassInvuln = p.isFireBlast,
                    breakGuard = p.isFireBlast
                )
                if (p.isFireBlast) {
                    markEnemyHitByBlast(targetKey, p.blastId)
                }

                if (!p.isFireBlast) {
                    p.kind = ParticleKind.SMOKE
                    p.deadlyToEnemies = false
                    p.vx *= 0.15f
                    p.vy = -22f
                    p.maxLife = min(p.maxLife, p.life + 0.14f)
                }

                if (!wasInvuln) {
                    if (p.isFireBlast) {
                        enemy.hitInvulnTimer = GameConstants.NORMAL_FIRE_HIT_INTERVAL
                    }
                    onShake(if (killed || p.isFireBlast) 0.13f else 0.06f)
                    onSpawnBurst(
                        enemy.x + enemy.width * 0.5f,
                        enemy.y + enemy.height * 0.45f,
                        ParticleKind.SPARK,
                        if (killed) 16 else if (p.isFireBlast) 12 else 7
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

    fun applyDirectAbilityHitOnEnemy(
        enemy: BasicEnemy,
        damage: Int,
        knockbackDir: Float,
        knockbackMultiplier: Float,
        session: LevelSessionManager,
        onShake: (Float) -> Unit,
        onSpawnBurst: (Float, Float, ParticleKind, Int) -> Unit
    ): Boolean {
        if (enemy.isPermanentlyDead) return false
        val killed = BasicEnemyAi.applyDamage(
            enemy = enemy,
            amount = damage,
            knockbackDir = knockbackDir,
            knockbackMultiplier = knockbackMultiplier,
            bypassInvuln = true,
            breakGuard = true
        )
        onShake(if (killed) 0.13f else 0.09f)
        onSpawnBurst(
            enemy.x + enemy.width * 0.5f,
            enemy.y + enemy.height * 0.45f,
            ParticleKind.SPARK,
            if (killed) 14 else 9
        )
        if (killed) {
            enemiesDefeated++
            session.emit(GameplayEvent.EnemyDefeated(enemy.id))
            if (enemy.isElite) {
                session.emit(GameplayEvent.EliteDefeated(enemy.id))
            }
        }
        return true
    }

    fun applyDirectAbilityHitOnEliteEnemy(
        enemy: EliteEnemy,
        damage: Int,
        knockbackDir: Float,
        knockbackMultiplier: Float,
        session: LevelSessionManager,
        onShake: (Float) -> Unit,
        onSpawnBurst: (Float, Float, ParticleKind, Int) -> Unit
    ): Boolean {
        if (enemy.isPermanentlyDead) return false
        val killed = EliteEnemyAi.applyDamage(
            enemy = enemy,
            amount = damage,
            knockbackDir = knockbackDir,
            knockbackMultiplier = knockbackMultiplier,
            bypassInvuln = true,
            breakGuard = true
        )
        onShake(if (killed) 0.14f else 0.10f)
        onSpawnBurst(
            enemy.x + enemy.width * 0.5f,
            enemy.y + enemy.height * 0.45f,
            ParticleKind.SPARK,
            if (killed) 16 else 10
        )
        if (killed) {
            enemiesDefeated++
            session.emit(GameplayEvent.EnemyDefeated(enemy.id))
            session.emit(GameplayEvent.EliteDefeated(enemy.id))
        }
        return true
    }

    fun burnTileFromAbility(
        grid: Array<Array<TileType>>,
        row: Int,
        col: Int,
        levelRows: Int,
        levelCols: Int,
        session: LevelSessionManager,
        onShake: (Float) -> Unit,
        onSpawnBurst: (Float, Float, ParticleKind, Int) -> Unit
    ) {
        if (row !in 0 until levelRows || col !in 0 until levelCols) return
        val ts = GameConstants.TILE_SIZE
        val tile = grid[row][col]
        when {
            tile == TileType.CRATE -> {
                grid[row][col] = TileType.EMPTY
                cratesBurned++
                gridRevision++
                onShake(0.08f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 10)
                session.emit(GameplayEvent.CrateBurned(row, col))
            }
            tile == TileType.CRACKED_STONE -> {
                grid[row][col] = TileType.EMPTY
                gridRevision++
                onShake(0.10f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 12)
                session.emit(GameplayEvent.HiddenPassageOpened(row, col))
            }
            tile.burnable -> {
                grid[row][col] = TileType.EMPTY
                cratesBurned++
                gridRevision++
                onShake(0.08f)
                onSpawnBurst(col * ts + 8f, row * ts + 8f, ParticleKind.WOOD_ASH, 10)
                session.emit(GameplayEvent.CrateBurned(row, col))
            }
        }
    }

    private companion object {
        const val ELITE_KEY_OFFSET = 100_000
        const val VORAK_TARGET_KEY = 999_999
    }
}
