package com.dragonking.android.entities.enemies.eliteenemy

import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyRigConstants.U

/**
 * Full 3D blocky / voxel-inspired armor geometry and dominant deep-red + black palette
 * for [EliteEnemy].
 * Built entirely out of articulated 3D boxes with high-contrast red/black distribution,
 * horned dread helm, spiked pauldrons, layered warplate, dual-tone cloak, and crimson-edged greatsword.
 */
object EliteEnemyColors {
    const val OBSIDIAN_BLACK = 0xFF15161C.toInt()
    const val CHARCOAL_ARMOR = 0xFF252833.toInt()
    const val DARK_IRON = 0xFF393E4D.toInt()
    const val DEEP_CRIMSON = 0xFF8C0D18.toInt()
    const val BLOOD_RED = 0xFFB81422.toInt()
    const val CRIMSON_TRIM = 0xFFD92638.toInt()
    const val CRIMSON_GLOW = 0xFFFF2B3E.toInt()
    const val VISOR_SLIT = 0xFF0A090D.toInt()
    const val BLADE_CORE = 0xFF1F222C.toInt()
    const val BLADE_EDGE = 0xFFBF1F2F.toInt()
    const val BLADE_HOT_EDGE = 0xFFE83A4A.toInt()
    const val GRIP_LEATHER = 0xFF2B1214.toInt()
}

data class EliteEnemyBox(
    val px: Float,
    val py: Float,
    val pz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val color: Int,
    val emissive: Float = 0f
)

object EliteEnemyRigData {
    private fun box(
        pxU: Float,
        pyU: Float,
        pzU: Float,
        sxU: Float,
        syU: Float,
        szU: Float,
        color: Int,
        emissive: Float = 0f
    ) = EliteEnemyBox(pxU * U, pyU * U, pzU * U, sxU * U, syU * U, szU * U, color, emissive)

    val thighBoxes: List<EliteEnemyBox> = listOf(
        // Heavy black cuisse + deep-red thigh plate + dark iron band
        box(0f, -3f, 0f, 4.3f, 6f, 4.3f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, -3.2f, 2.05f, 3.2f, 4.4f, 0.45f, EliteEnemyColors.DEEP_CRIMSON),
        box(0f, -1f, 0f, 4.6f, 1.1f, 4.6f, EliteEnemyColors.DARK_IRON)
    )

    val shinBoxes: List<EliteEnemyBox> = listOf(
        // Black greave + deep-red front shin guard + armored knee-cop + heavy black sabaton
        box(0f, -3f, 0f, 4.1f, 6f, 4.1f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(0f, -3f, 2.0f, 2.2f, 4.6f, 0.45f, EliteEnemyColors.DEEP_CRIMSON),
        box(0f, 0f, 0f, 4.7f, 1.8f, 4.7f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, 0.1f, 2.35f, 2.5f, 2.2f, 0.55f, EliteEnemyColors.BLOOD_RED),
        box(0f, -5f, 0.5f, 4.6f, 2.2f, 5.4f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, -4.6f, 3.1f, 3.2f, 1.1f, 0.45f, EliteEnemyColors.CRIMSON_TRIM)
    )

    val upperArmLeftBoxes: List<EliteEnemyBox> = listOf(
        // Dark iron arm + oversized blocky black & deep-red horned pauldron
        box(0f, -2.25f, 0f, 4.2f, 6.6f, 4.2f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(-0.4f, 0.2f, 0f, 5.8f, 3.8f, 5.8f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(-0.6f, 1.8f, 0f, 5.2f, 1.35f, 5.2f, EliteEnemyColors.DEEP_CRIMSON),
        box(-0.6f, 0.2f, 2.85f, 4.0f, 1.1f, 0.45f, EliteEnemyColors.BLOOD_RED),
        // Blocky outer shoulder horn
        box(-3.2f, 1.7f, 0f, 1.5f, 1.8f, 1.8f, EliteEnemyColors.DARK_IRON),
        box(-4.0f, 2.6f, 0f, 1.1f, 1.6f, 1.1f, EliteEnemyColors.CRIMSON_TRIM)
    )

    val upperArmRightBoxes: List<EliteEnemyBox> = listOf(
        box(0f, -2.25f, 0f, 4.2f, 6.6f, 4.2f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(0.4f, 0.2f, 0f, 5.8f, 3.8f, 5.8f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0.6f, 1.8f, 0f, 5.2f, 1.35f, 5.2f, EliteEnemyColors.DEEP_CRIMSON),
        box(0.6f, 0.2f, 2.85f, 4.0f, 1.1f, 0.45f, EliteEnemyColors.BLOOD_RED),
        // Blocky outer shoulder horn
        box(3.2f, 1.7f, 0f, 1.5f, 1.8f, 1.8f, EliteEnemyColors.DARK_IRON),
        box(4.0f, 2.6f, 0f, 1.1f, 1.6f, 1.1f, EliteEnemyColors.CRIMSON_TRIM)
    )

    val forearmBoxes: List<EliteEnemyBox> = listOf(
        // Heavy black gauntlet + deep-red elbow cop & wrist trim
        box(0f, 0f, 0f, 4.5f, 1.9f, 4.5f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, 0f, -2.35f, 1.9f, 1.9f, 0.6f, EliteEnemyColors.BLOOD_RED),
        box(0f, -2.6f, 0f, 4.0f, 5.2f, 4.0f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(0f, -4.9f, 0f, 4.8f, 3.2f, 4.8f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, -4.9f, 2.4f, 3.6f, 1.4f, 0.45f, EliteEnemyColors.CRIMSON_TRIM)
    )

    val torsoBoxes: List<EliteEnemyBox> = listOf(
        // Main obsidian cuirass
        box(0f, 6f, 0f, 8.6f, 12.2f, 4.6f, EliteEnemyColors.OBSIDIAN_BLACK),
        // Armored iron gorget collar
        box(0f, 11.4f, 0f, 9.0f, 1.6f, 5.0f, EliteEnemyColors.DARK_IRON),
        // Deep-red chest warplate + raised charcoal sternum + glowing crimson core sigil
        box(0f, 7.6f, 2.35f, 6.8f, 7.4f, 0.7f, EliteEnemyColors.DEEP_CRIMSON),
        box(0f, 7.8f, 2.65f, 3.8f, 5.2f, 0.45f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(0f, 8.0f, 2.88f, 1.2f, 4.4f, 0.3f, EliteEnemyColors.CRIMSON_GLOW, emissive = 0.42f),
        box(0f, 9.0f, 2.88f, 3.6f, 1.1f, 0.3f, EliteEnemyColors.CRIMSON_TRIM, emissive = 0.25f),
        // Back spine armor ridges
        box(0f, 7.5f, -2.45f, 3.6f, 7.2f, 0.55f, EliteEnemyColors.CHARCOAL_ARMOR),
        // Heavy black belt + crimson core clasp + front/side armored tassets
        box(0f, 1.5f, 0f, 9.1f, 1.8f, 5.1f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, 1.5f, 2.62f, 2.0f, 2.0f, 0.5f, EliteEnemyColors.BLOOD_RED, emissive = 0.3f),
        box(0f, -0.6f, 2.35f, 4.4f, 3.4f, 0.55f, EliteEnemyColors.DEEP_CRIMSON),
        box(-3.8f, -0.2f, 0f, 1.6f, 3.2f, 4.6f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(3.8f, -0.2f, 0f, 1.6f, 3.2f, 4.6f, EliteEnemyColors.CHARCOAL_ARMOR)
    )

    val capeBoxes: List<EliteEnemyBox> = listOf(
        // Heavy crimson war-cloak with black armored spine trim
        box(0f, -6.6f, 0f, 8.4f, 13.8f, 0.5f, EliteEnemyColors.DEEP_CRIMSON),
        box(0f, -6.2f, -0.28f, 3.8f, 12.6f, 0.35f, EliteEnemyColors.OBSIDIAN_BLACK)
    )

    val backStrapBoxes: List<EliteEnemyBox> = listOf(
        box(0f, 0f, 0f, 1.3f, 15.2f, 0.5f, EliteEnemyColors.GRIP_LEATHER)
    )

    val headBoxes: List<EliteEnemyBox> = listOf(
        // Blocky obsidian dread helm + iron jawplate + deep-red brow armor
        box(0f, 4.1f, 0f, 8.4f, 8.4f, 8.4f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, 1.1f, 0f, 9.0f, 2.2f, 9.0f, EliteEnemyColors.CHARCOAL_ARMOR),
        // Recessed black visor + glowing crimson eyes
        box(0f, 4.6f, 4.22f, 6.4f, 1.3f, 0.25f, EliteEnemyColors.VISOR_SLIT),
        box(-1.7f, 4.6f, 4.30f, 1.6f, 0.85f, 0.22f, EliteEnemyColors.CRIMSON_GLOW, emissive = 0.85f),
        box(1.7f, 4.6f, 4.30f, 1.6f, 0.85f, 0.22f, EliteEnemyColors.CRIMSON_GLOW, emissive = 0.85f),
        box(0f, 2.5f, 4.22f, 1.2f, 3.0f, 0.25f, EliteEnemyColors.VISOR_SLIT),
        // Deep-red brow & crown plate
        box(0f, 6.7f, 4.38f, 8.6f, 1.1f, 0.45f, EliteEnemyColors.BLOOD_RED),
        // Central armored crest ridge & flowing deep-red war-plume
        box(0f, 8.7f, 0f, 1.8f, 1.2f, 8.8f, EliteEnemyColors.DARK_IRON),
        box(0f, 10.2f, -1.0f, 1.4f, 2.6f, 7.2f, EliteEnemyColors.DEEP_CRIMSON),
        box(0f, 9.6f, -4.7f, 1.4f, 4.4f, 1.6f, EliteEnemyColors.BLOOD_RED),
        // Left & Right 3D blocky swept horns (black base + crimson tip)
        box(-4.8f, 6.4f, 0.4f, 1.6f, 1.8f, 1.8f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(-5.8f, 8.2f, 0.8f, 1.2f, 2.4f, 1.3f, EliteEnemyColors.BLOOD_RED),
        box(4.8f, 6.4f, 0.4f, 1.6f, 1.8f, 1.8f, EliteEnemyColors.CHARCOAL_ARMOR),
        box(5.8f, 8.2f, 0.8f, 1.2f, 2.4f, 1.3f, EliteEnemyColors.BLOOD_RED)
    )

    val swordBoxes: List<EliteEnemyBox> = listOf(
        // Leather grip + black/crimson pommel
        box(0f, 0f, 0f, 1.3f, 8.2f, 1.3f, EliteEnemyColors.GRIP_LEATHER),
        box(0f, -4.8f, 0f, 2.1f, 1.6f, 2.1f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, -5.7f, 0f, 1.2f, 0.7f, 1.2f, EliteEnemyColors.BLOOD_RED),
        // Wide horned crossguard + glowing crimson runic gem
        box(0f, 4.7f, 0f, 8.2f, 1.4f, 1.8f, EliteEnemyColors.OBSIDIAN_BLACK),
        box(0f, 4.9f, 0f, 6.4f, 0.8f, 2.0f, EliteEnemyColors.DEEP_CRIMSON),
        box(0f, 4.7f, 1.0f, 1.2f, 1.2f, 0.3f, EliteEnemyColors.CRIMSON_GLOW, emissive = 0.75f),
        // Broad obsidian greatsword blade + glowing crimson edge bevel
        box(0f, 13.8f, 0f, 0.65f, 17.4f, 2.7f, EliteEnemyColors.BLADE_CORE),
        box(0f, 13.8f, 0.9f, 0.78f, 16.4f, 0.95f, EliteEnemyColors.BLADE_EDGE, emissive = 0.25f),
        box(0f, 13.8f, -0.9f, 0.78f, 16.4f, 0.95f, EliteEnemyColors.BLADE_HOT_EDGE, emissive = 0.30f),
        box(0f, 23.0f, 0f, 0.65f, 1.8f, 1.5f, EliteEnemyColors.BLADE_EDGE, emissive = 0.30f)
    )
}
