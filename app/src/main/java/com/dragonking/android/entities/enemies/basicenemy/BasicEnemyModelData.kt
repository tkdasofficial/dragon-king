package com.dragonking.android.entities.enemies.basicenemy

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyRigConstants.U

/**
 * Exact box geometry & material palette extracted from
 * `models/enemies/basic-enemy/character/{EnemyModel.tsx, Sword.tsx, materials.tsx}`.
 */
object BasicEnemyColors {
    const val SILVER = 0xFFC9CED6.toInt()
    const val DARK = 0xFF8D939E.toInt()
    const val VISOR = 0xFF1B1D22.toInt()
    const val BLADE = 0xFFE8F0F8.toInt()
    const val EDGE = 0xFF9FB3C8.toInt()
    const val GOLD = 0xFFC9A23A.toInt()
    const val GRIP = 0xFF5A3A22.toInt()
    const val CLOTH = 0xFF8E1F1F.toInt()
    const val GEM = 0xFF2F7FD8.toInt()
}

data class EnemyBox(
    val px: Float,
    val py: Float,
    val pz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val color: Int,
    val emissive: Float = 0f
)

object BasicEnemyRigData {
    private fun box(pxU: Float, pyU: Float, pzU: Float, sxU: Float, syU: Float, szU: Float, color: Int, emissive: Float = 0f) =
        EnemyBox(pxU * U, pyU * U, pzU * U, sxU * U, syU * U, szU * U, color, emissive)

    val thighBoxes: List<EnemyBox> = listOf(
        box(0f, -3f, 0f, 4f, 6f, 4f, BasicEnemyColors.SILVER),
        box(0f, -1f, 0f, 4.3f, 1f, 4.3f, BasicEnemyColors.DARK)
    )

    val shinBoxes: List<EnemyBox> = listOf(
        box(0f, -3f, 0f, 3.9f, 6f, 3.9f, BasicEnemyColors.SILVER),
        box(0f, 0f, 0f, 4.4f, 1.6f, 4.4f, BasicEnemyColors.DARK),
        box(0f, 0f, 2.25f, 2f, 2f, 0.4f, BasicEnemyColors.GOLD),
        box(0f, -5f, 0.4f, 4.4f, 2f, 5f, BasicEnemyColors.DARK)
    )

    val upperArmLeftBoxes: List<EnemyBox> = listOf(
        box(0f, -2.25f, 0f, 4f, 6.5f, 4f, BasicEnemyColors.SILVER),
        box(-0.3f, 0f, 0f, 5.2f, 3.4f, 5.2f, BasicEnemyColors.DARK),
        box(-0.5f, 1.5f, 0f, 4.6f, 1f, 4.6f, BasicEnemyColors.GOLD)
    )

    val upperArmRightBoxes: List<EnemyBox> = listOf(
        box(0f, -2.25f, 0f, 4f, 6.5f, 4f, BasicEnemyColors.SILVER),
        box(0.3f, 0f, 0f, 5.2f, 3.4f, 5.2f, BasicEnemyColors.DARK),
        box(0.5f, 1.5f, 0f, 4.6f, 1f, 4.6f, BasicEnemyColors.GOLD)
    )

    val forearmBoxes: List<EnemyBox> = listOf(
        box(0f, 0f, 0f, 4.3f, 1.8f, 4.3f, BasicEnemyColors.DARK),
        box(0f, 0f, -2.2f, 1.6f, 1.6f, 0.5f, BasicEnemyColors.GOLD),
        box(0f, -2.6f, 0f, 3.8f, 5.2f, 3.8f, BasicEnemyColors.SILVER),
        box(0f, -5f, 0f, 4.5f, 3f, 4.5f, BasicEnemyColors.DARK)
    )

    val torsoBoxes: List<EnemyBox> = listOf(
        box(0f, 6f, 0f, 8f, 12f, 4f, BasicEnemyColors.SILVER),
        box(0f, 7.5f, 2.15f, 6f, 7f, 0.5f, BasicEnemyColors.DARK),
        box(0f, 8f, 2.45f, 1f, 5f, 0.3f, BasicEnemyColors.GOLD),
        box(0f, 9f, 2.45f, 4f, 1f, 0.3f, BasicEnemyColors.GOLD),
        box(0f, 1.5f, 0f, 8.6f, 1.6f, 4.6f, BasicEnemyColors.GRIP),
        box(0f, 1.5f, 2.35f, 1.8f, 1.8f, 0.4f, BasicEnemyColors.GOLD),
        box(0f, -0.5f, 2.1f, 4f, 3f, 0.4f, BasicEnemyColors.CLOTH)
    )

    val capeBoxes: List<EnemyBox> = listOf(
        box(0f, -6.5f, 0f, 7.5f, 13f, 0.4f, BasicEnemyColors.CLOTH)
    )

    val backStrapBoxes: List<EnemyBox> = listOf(
        box(0f, 0f, 0f, 1.2f, 15f, 0.4f, BasicEnemyColors.GRIP)
    )

    val headBoxes: List<EnemyBox> = listOf(
        box(0f, 4f, 0f, 8f, 8f, 8f, BasicEnemyColors.SILVER),
        box(0f, 4.5f, 4.05f, 6f, 1.2f, 0.2f, BasicEnemyColors.VISOR),
        box(0f, 2.5f, 4.05f, 1f, 3f, 0.2f, BasicEnemyColors.VISOR),
        box(0f, 1f, 0f, 8.6f, 2f, 8.6f, BasicEnemyColors.DARK),
        box(0f, 6.5f, 4.2f, 8.2f, 0.8f, 0.3f, BasicEnemyColors.GOLD),
        box(0f, 8.5f, 0f, 1.5f, 1f, 8.4f, BasicEnemyColors.DARK),
        box(0f, 10f, -1f, 1.2f, 2.5f, 7f, BasicEnemyColors.CLOTH),
        box(0f, 9.5f, -4.5f, 1.2f, 4f, 1.5f, BasicEnemyColors.CLOTH)
    )

    val swordBoxes: List<EnemyBox> = listOf(
        box(0f, 0f, 0f, 1.2f, 8f, 1.2f, BasicEnemyColors.GRIP),
        box(0f, -4.6f, 0f, 1.8f, 1.4f, 1.8f, BasicEnemyColors.GOLD),
        box(0f, 4.6f, 0f, 7f, 1.2f, 1.4f, BasicEnemyColors.GOLD),
        box(0f, 4.6f, 0.75f, 1f, 1f, 0.2f, BasicEnemyColors.GEM, emissive = 0.55f),
        box(0f, 13.2f, 0f, 0.5f, 16f, 2.2f, BasicEnemyColors.BLADE),
        box(0f, 13.2f, 0f, 0.6f, 15f, 0.6f, BasicEnemyColors.EDGE),
        box(0f, 21.7f, 0f, 0.5f, 1.5f, 1.2f, BasicEnemyColors.BLADE)
    )
}
