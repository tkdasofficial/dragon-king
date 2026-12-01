package com.dragonking.android.entities.bosses.vorak

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Exact PBR material palette, 64x64 procedural forged-metal bump map, box geometry,
 * and Abyssal Warhammer anchors extracted verbatim from:
 * - `Bosses/Vorak/materials.ts`
 * - `Bosses/Vorak/buildVorakRig.ts`
 * - `Bosses/Vorak/buildWeaponAndHead.ts`
 */
object VorakColors {
    const val OBSIDIAN = 0xFF1B1B21.toInt()
    const val CHARCOAL = 0xFF26262D.toInt()
    const val GUNMETAL = 0xFF363842.toInt()
    const val METALLIC_GREY = 0xFF52535C.toInt()
    const val MUTED_IRON = 0xFF67656D.toInt()
    const val AGED_SILVER = 0xFF989496.toInt()
    const val FACEPLATE = 0xFF050507.toInt()
    const val CRIMSON_CORE = 0xFFFF2838.toInt()
    const val CRIMSON_EYES = 0xFFFF3B4A.toInt()
    const val CRIMSON_VEIN = 0xFFC91624.toInt()
}

data class VorakRigSpec(
    val materials: Map<VorakMaterialId, VorakMaterialSpec>,
    val pelvisBoxes: List<VorakBoxSpec>,
    val torsoBoxes: List<VorakBoxSpec>,
    val floatingFragments: List<VorakFloatingFragmentSpec>,
    val headBoxes: List<VorakBoxSpec>,
    val leftHornBoxes: List<VorakBoxSpec>,
    val rightHornBoxes: List<VorakBoxSpec>,
    val leftShoulderBoxes: List<VorakBoxSpec>,
    val rightShoulderBoxes: List<VorakBoxSpec>,
    val leftUpperArmBoxes: List<VorakBoxSpec>,
    val rightUpperArmBoxes: List<VorakBoxSpec>,
    val leftForearmBoxes: List<VorakBoxSpec>,
    val rightForearmBoxes: List<VorakBoxSpec>,
    val leftHandBoxes: List<VorakBoxSpec>,
    val rightHandBoxes: List<VorakBoxSpec>,
    val leftThighBoxes: List<VorakBoxSpec>,
    val rightThighBoxes: List<VorakBoxSpec>,
    val shinBoxes: List<VorakBoxSpec>,
    val footBoxes: List<VorakBoxSpec>,
    val warhammerShaftBoxes: List<VorakBoxSpec>,
    val warhammerHeadBoxes: List<VorakBoxSpec>
)

object VorakModelData {
    const val FORGED_BUMP_SIZE = 64

    val materials: Map<VorakMaterialId, VorakMaterialSpec> = mapOf(
        VorakMaterialId.OBSIDIAN to VorakMaterialSpec(
            id = VorakMaterialId.OBSIDIAN,
            argb = VorakColors.OBSIDIAN,
            roughness = 0.48f,
            metalness = 0.42f,
            usesForgedBump = true,
            bumpScale = 0.03f
        ),
        VorakMaterialId.CHARCOAL to VorakMaterialSpec(
            id = VorakMaterialId.CHARCOAL,
            argb = VorakColors.CHARCOAL,
            roughness = 0.64f,
            metalness = 0.28f,
            usesForgedBump = true,
            bumpScale = 0.02f
        ),
        VorakMaterialId.GUNMETAL to VorakMaterialSpec(
            id = VorakMaterialId.GUNMETAL,
            argb = VorakColors.GUNMETAL,
            roughness = 0.42f,
            metalness = 0.62f,
            usesForgedBump = true,
            bumpScale = 0.018f
        ),
        VorakMaterialId.METALLIC_GREY to VorakMaterialSpec(
            id = VorakMaterialId.METALLIC_GREY,
            argb = VorakColors.METALLIC_GREY,
            roughness = 0.38f,
            metalness = 0.68f
        ),
        VorakMaterialId.MUTED_IRON to VorakMaterialSpec(
            id = VorakMaterialId.MUTED_IRON,
            argb = VorakColors.MUTED_IRON,
            roughness = 0.44f,
            metalness = 0.64f
        ),
        VorakMaterialId.AGED_SILVER to VorakMaterialSpec(
            id = VorakMaterialId.AGED_SILVER,
            argb = VorakColors.AGED_SILVER,
            roughness = 0.34f,
            metalness = 0.74f
        ),
        VorakMaterialId.FACEPLATE to VorakMaterialSpec(
            id = VorakMaterialId.FACEPLATE,
            argb = VorakColors.FACEPLATE,
            roughness = 0.75f,
            metalness = 0.2f
        ),
        VorakMaterialId.CRIMSON_CORE to VorakMaterialSpec(
            id = VorakMaterialId.CRIMSON_CORE,
            argb = VorakColors.CRIMSON_CORE,
            emissiveRgb = 0xFF1828,
            baseEmissiveIntensity = 2.8f,
            roughness = 0.18f,
            metalness = 0.05f
        ),
        VorakMaterialId.CRIMSON_EYES to VorakMaterialSpec(
            id = VorakMaterialId.CRIMSON_EYES,
            argb = VorakColors.CRIMSON_EYES,
            emissiveRgb = 0xFF1E2D,
            baseEmissiveIntensity = 3.6f,
            roughness = 0.12f,
            metalness = 0.02f
        ),
        VorakMaterialId.CRIMSON_VEIN to VorakMaterialSpec(
            id = VorakMaterialId.CRIMSON_VEIN,
            argb = VorakColors.CRIMSON_VEIN,
            emissiveRgb = 0xE61928,
            baseEmissiveIntensity = 1.8f,
            roughness = 0.24f,
            metalness = 0.12f
        )
    )

    /**
     * Exact port of `createForgedDataTexture()` in `Bosses/Vorak/materials.ts`.
     * Produces a 64x64 ARGB pixel array matching the procedural forged-metal bump map.
     */
    fun createForgedBumpPixels(): IntArray {
        val size = FORGED_BUMP_SIZE
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val cellY = y and 3.inv()
            val isBorderY = y < 2 || y >= size - 2
            for (x in 0 until size) {
                val cellX = x and 3.inv()
                val isBorder = isBorderY || x < 2 || x >= size - 2
                val hash = sin(cellX * 12.9898 + cellY * 78.233) * 43758.5453
                val n = hash - floor(hash)
                val base = floor(110.0 + n * 38.0).toInt()
                val shade = (if (isBorder) floor(base * 0.55).toInt() else base).coerceIn(0, 255)
                pixels[y * size + x] = (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade
            }
        }
        return pixels
    }

    val pelvisBoxes: List<VorakBoxSpec> = listOf(
        VorakBoxSpec(1.72f, 0.48f, 1.06f, VorakMaterialId.CHARCOAL, 0f, 0.12f, 0f),
        VorakBoxSpec(1.84f, 0.22f, 1.14f, VorakMaterialId.GUNMETAL, 0f, 0.26f, 0f),
        VorakBoxSpec(0.68f, 0.56f, 0.18f, VorakMaterialId.OBSIDIAN, 0f, -0.08f, 0.56f),
        VorakBoxSpec(0.32f, 0.18f, 0.22f, VorakMaterialId.AGED_SILVER, 0f, 0.24f, 0.56f),
        VorakBoxSpec(0.12f, 0.34f, 0.2f, VorakMaterialId.CRIMSON_VEIN, 0f, -0.1f, 0.58f)
    )

    val torsoBoxes: List<VorakBoxSpec> = buildList {
        add(VorakBoxSpec(1.86f, 1.72f, 1.12f, VorakMaterialId.CHARCOAL, 0f, 0.86f, 0f))
        add(VorakBoxSpec(2.08f, 1.24f, 1.24f, VorakMaterialId.OBSIDIAN, 0f, 1.04f, 0.04f))
        add(VorakBoxSpec(0.96f, 0.64f, 0.38f, VorakMaterialId.GUNMETAL, -0.62f, 1.38f, 0.56f, 0.1f, 0.14f, 0.22f))
        add(VorakBoxSpec(0.96f, 0.64f, 0.38f, VorakMaterialId.GUNMETAL, 0.62f, 1.38f, 0.56f, 0.1f, -0.14f, -0.22f))
        add(VorakBoxSpec(1.46f, 0.34f, 0.22f, VorakMaterialId.OBSIDIAN, 0f, 0.36f, 0.56f))
        add(VorakBoxSpec(1.26f, 0.22f, 0.24f, VorakMaterialId.GUNMETAL, 0f, 0.12f, 0.54f))

        // Chest core & veins
        add(VorakBoxSpec(0.66f, 0.66f, 0.18f, VorakMaterialId.METALLIC_GREY, 0f, 1.04f, 0.64f))
        add(VorakBoxSpec(0.52f, 0.52f, 0.22f, VorakMaterialId.OBSIDIAN, 0f, 1.04f, 0.66f))
        add(VorakBoxSpec(0.38f, 0.38f, 0.25f, VorakMaterialId.CRIMSON_CORE, 0f, 1.04f, 0.68f))
        add(VorakBoxSpec(1.64f, 0.06f, 0.08f, VorakMaterialId.CRIMSON_VEIN, 0f, 1.04f, 0.68f))
        add(VorakBoxSpec(0.07f, 0.66f, 0.08f, VorakMaterialId.CRIMSON_VEIN, 0f, 0.62f, 0.66f))
        add(VorakBoxSpec(0.66f, 0.06f, 0.08f, VorakMaterialId.CRIMSON_VEIN, -0.58f, 1.34f, 0.72f, 0f, 0.14f, 0.26f))
        add(VorakBoxSpec(0.66f, 0.06f, 0.08f, VorakMaterialId.CRIMSON_VEIN, 0.58f, 1.34f, 0.72f, 0f, -0.14f, -0.26f))

        // Back plate & spines
        add(VorakBoxSpec(1.66f, 1.46f, 0.34f, VorakMaterialId.OBSIDIAN, 0f, 1.02f, -0.66f))
        add(VorakBoxSpec(1.18f, 0.86f, 0.24f, VorakMaterialId.GUNMETAL, 0f, 1.16f, -0.82f))
        for (side in intArrayOf(-1, 1)) {
            add(VorakBoxSpec(0.3f, 0.78f, 0.34f, VorakMaterialId.METALLIC_GREY, side * 0.56f, 1.44f, -0.88f, -0.35f, 0f, -side * 0.22f))
            add(VorakBoxSpec(0.22f, 0.54f, 0.26f, VorakMaterialId.OBSIDIAN, side * 0.36f, 0.72f, -0.86f, -0.25f, 0f, -side * 0.14f))
        }
        add(VorakBoxSpec(0.12f, 1.18f, 0.1f, VorakMaterialId.CRIMSON_VEIN, 0f, 1.06f, -0.92f))
    }

    val floatingFragments: List<VorakFloatingFragmentSpec> = listOf(
        fragmentSpec(0, -1.08f, 1.86f, -1.06f, 0.22f, 0.44f, 0.18f),
        fragmentSpec(1, 1.12f, 1.92f, -1.02f, 0.24f, 0.48f, 0.2f),
        fragmentSpec(2, -0.68f, 2.24f, -1.18f, 0.18f, 0.34f, 0.16f),
        fragmentSpec(3, 0.72f, 2.18f, -1.16f, 0.2f, 0.36f, 0.16f),
        fragmentSpec(4, -1.28f, 1.28f, -0.94f, 0.16f, 0.3f, 0.16f),
        fragmentSpec(5, 1.26f, 1.34f, -0.92f, 0.18f, 0.32f, 0.16f)
    )

    private fun fragmentSpec(
        idx: Int,
        x: Float,
        y: Float,
        z: Float,
        w: Float,
        h: Float,
        d: Float
    ): VorakFloatingFragmentSpec = VorakFloatingFragmentSpec(
        index = idx,
        baseX = x,
        baseY = y,
        baseZ = z,
        phaseOffset = idx * 1.05f,
        speed = 1.2f + (idx % 3) * 0.25f,
        boxes = listOf(
            VorakBoxSpec(w, h, d, VorakMaterialId.OBSIDIAN, 0f, 0f, 0f, 0.2f * (if (idx % 2 == 1) 1f else -1f), 0.3f, 0.18f),
            VorakBoxSpec(w * 0.42f, h * 0.55f, d * 0.42f, VorakMaterialId.CRIMSON_VEIN, 0f, -h * 0.28f, 0f)
        )
    )

    val headBoxes: List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.94f, 0.96f, 0.96f, VorakMaterialId.OBSIDIAN, 0f, 0.48f, 0f),
        VorakBoxSpec(1.04f, 0.24f, 1.04f, VorakMaterialId.GUNMETAL, 0f, 0.8f, 0.03f),
        VorakBoxSpec(0.24f, 0.54f, 0.88f, VorakMaterialId.CHARCOAL, -0.44f, 0.42f, 0.04f),
        VorakBoxSpec(0.24f, 0.54f, 0.88f, VorakMaterialId.CHARCOAL, 0.44f, 0.42f, 0.04f),
        VorakBoxSpec(0.78f, 0.2f, 0.92f, VorakMaterialId.GUNMETAL, 0f, 0.1f, 0.06f),

        VorakBoxSpec(0.66f, 0.6f, 0.14f, VorakMaterialId.FACEPLATE, 0f, 0.45f, 0.45f),
        VorakBoxSpec(0.2f, 0.09f, 0.06f, VorakMaterialId.CRIMSON_EYES, -0.18f, 0.54f, 0.52f),
        VorakBoxSpec(0.2f, 0.09f, 0.06f, VorakMaterialId.CRIMSON_EYES, 0.18f, 0.54f, 0.52f),
        VorakBoxSpec(0.26f, 0.08f, 0.14f, VorakMaterialId.OBSIDIAN, -0.18f, 0.63f, 0.51f, 0f, 0f, -0.18f),
        VorakBoxSpec(0.26f, 0.08f, 0.14f, VorakMaterialId.OBSIDIAN, 0.18f, 0.63f, 0.51f, 0f, 0f, 0.18f),
        VorakBoxSpec(0.42f, 0.045f, 0.05f, VorakMaterialId.CRIMSON_EYES, 0f, 0.26f, 0.52f),

        VorakBoxSpec(0.98f, 0.035f, 0.04f, VorakMaterialId.CRIMSON_VEIN, 0f, 0.69f, 0.49f),
        VorakBoxSpec(0.04f, 0.4f, 0.04f, VorakMaterialId.CRIMSON_VEIN, -0.5f, 0.48f, 0.26f),
        VorakBoxSpec(0.04f, 0.4f, 0.04f, VorakMaterialId.CRIMSON_VEIN, 0.5f, 0.48f, 0.26f),
        VorakBoxSpec(0.6f, 0.04f, 0.04f, VorakMaterialId.CRIMSON_VEIN, 0f, 0.32f, -0.49f),

        // Crown
        VorakBoxSpec(0.98f, 0.14f, 0.98f, VorakMaterialId.METALLIC_GREY, 0f, 0.98f, 0f),
        VorakBoxSpec(0.16f, 0.44f, 0.16f, VorakMaterialId.AGED_SILVER, 0f, 1.24f, 0.36f),
        VorakBoxSpec(0.14f, 0.32f, 0.14f, VorakMaterialId.GUNMETAL, -0.28f, 1.16f, 0.32f, 0f, 0f, 0.16f),
        VorakBoxSpec(0.14f, 0.32f, 0.14f, VorakMaterialId.GUNMETAL, 0.28f, 1.16f, 0.32f, 0f, 0f, -0.16f),
        VorakBoxSpec(0.16f, 0.28f, 0.16f, VorakMaterialId.OBSIDIAN, -0.34f, 1.12f, -0.22f, -0.12f, 0f, 0.15f),
        VorakBoxSpec(0.16f, 0.28f, 0.16f, VorakMaterialId.OBSIDIAN, 0.34f, 1.12f, -0.22f, -0.12f, 0f, -0.15f)
    )

    fun hornBoxes(side: Int): List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.32f, 0.24f, 0.24f, VorakMaterialId.GUNMETAL, side * 0.14f, 0.04f, 0f, 0f, 0f, -side * 0.22f),
        VorakBoxSpec(0.34f, 0.2f, 0.2f, VorakMaterialId.OBSIDIAN, side * 0.4f, 0.18f, 0.04f, 0f, 0f, -side * 0.58f),
        VorakBoxSpec(0.2f, 0.4f, 0.18f, VorakMaterialId.OBSIDIAN, side * 0.62f, 0.44f, 0.08f, 0.06f, 0f, -side * 0.24f),
        VorakBoxSpec(0.13f, 0.34f, 0.13f, VorakMaterialId.AGED_SILVER, side * 0.66f, 0.78f, 0.12f, 0.1f, 0f, side * 0.12f),
        VorakBoxSpec(0.06f, 0.18f, 0.18f, VorakMaterialId.CRIMSON_VEIN, side * 0.02f, 0.02f, 0f)
    )

    val leftHornBoxes: List<VorakBoxSpec> = hornBoxes(-1)
    val rightHornBoxes: List<VorakBoxSpec> = hornBoxes(1)

    fun shoulderBoxes(side: Int): List<VorakBoxSpec> = buildList {
        val isRight = side == 1
        val sScale = if (isRight) 1.18f else 0.96f
        add(VorakBoxSpec(0.88f * sScale, 0.56f * sScale, 1.06f * sScale, VorakMaterialId.OBSIDIAN, side * 0.16f, 0.2f, 0f))
        add(VorakBoxSpec(0.96f * sScale, 0.26f * sScale, 1.14f * sScale, VorakMaterialId.GUNMETAL, side * 0.24f, 0.42f * sScale, 0f, 0f, 0f, -side * 0.16f))
        add(VorakBoxSpec(0.62f * sScale, 0.34f * sScale, 0.86f * sScale, VorakMaterialId.METALLIC_GREY, side * 0.34f, 0.64f * sScale, 0f, 0f, 0f, -side * 0.28f))
        if (isRight) {
            add(VorakBoxSpec(0.26f, 0.62f, 0.72f, VorakMaterialId.AGED_SILVER, 0.64f, 0.82f, 0f, 0f, 0f, -0.34f))
            add(VorakBoxSpec(0.22f, 0.42f, 0.54f, VorakMaterialId.OBSIDIAN, 0.56f, 0.44f, 0.38f, 0.25f, 0f, -0.2f))
        }
        add(VorakBoxSpec(0.78f * sScale, 0.06f, 1.16f * sScale, VorakMaterialId.CRIMSON_VEIN, side * 0.22f, 0.28f * sScale, 0f))
    }

    val leftShoulderBoxes: List<VorakBoxSpec> = shoulderBoxes(-1)
    val rightShoulderBoxes: List<VorakBoxSpec> = shoulderBoxes(1)

    fun upperArmBoxes(side: Int): List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.54f, 0.88f, 0.56f, VorakMaterialId.CHARCOAL, 0f, -0.44f, 0f),
        VorakBoxSpec(0.6f, 0.52f, 0.62f, VorakMaterialId.OBSIDIAN, side * 0.04f, -0.42f, 0f),
        VorakBoxSpec(0.58f, 0.08f, 0.58f, VorakMaterialId.CRIMSON_VEIN, 0f, -0.86f, 0f)
    )

    val leftUpperArmBoxes: List<VorakBoxSpec> = upperArmBoxes(-1)
    val rightUpperArmBoxes: List<VorakBoxSpec> = upperArmBoxes(1)

    fun forearmBoxes(side: Int): List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.62f, 0.96f, 0.64f, VorakMaterialId.OBSIDIAN, 0f, -0.48f, 0f),
        VorakBoxSpec(0.68f, 0.62f, 0.7f, VorakMaterialId.GUNMETAL, side * 0.04f, -0.52f, 0.02f),
        VorakBoxSpec(0.16f, 0.72f, 0.42f, VorakMaterialId.METALLIC_GREY, side * 0.36f, -0.46f, 0f),
        VorakBoxSpec(0.66f, 0.06f, 0.68f, VorakMaterialId.CRIMSON_VEIN, 0f, -0.88f, 0f)
    )

    val leftForearmBoxes: List<VorakBoxSpec> = forearmBoxes(-1)
    val rightForearmBoxes: List<VorakBoxSpec> = forearmBoxes(1)

    fun handBoxes(side: Int): List<VorakBoxSpec> = buildList {
        add(VorakBoxSpec(0.52f, 0.36f, 0.5f, VorakMaterialId.GUNMETAL, 0f, -0.16f, 0f))
        for (i in 0 until 4) {
            val zOff = -0.18f + i * 0.12f
            add(VorakBoxSpec(0.12f, 0.24f, 0.1f, VorakMaterialId.OBSIDIAN, side * 0.14f, -0.42f, zOff, 0f, 0f, side * 0.25f))
            add(VorakBoxSpec(0.08f, 0.16f, 0.07f, VorakMaterialId.AGED_SILVER, side * 0.06f, -0.56f, zOff, 0f, 0f, side * 0.55f))
        }
        add(VorakBoxSpec(0.14f, 0.22f, 0.12f, VorakMaterialId.OBSIDIAN, -side * 0.22f, -0.34f, 0.16f, 0f, 0f, -side * 0.4f))
        add(VorakBoxSpec(0.09f, 0.14f, 0.08f, VorakMaterialId.AGED_SILVER, -side * 0.16f, -0.48f, 0.2f, 0f, 0f, -side * 0.15f))
    }

    val leftHandBoxes: List<VorakBoxSpec> = handBoxes(-1)
    val rightHandBoxes: List<VorakBoxSpec> = handBoxes(1)

    fun thighBoxes(side: Int): List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.72f, 1.0f, 0.78f, VorakMaterialId.OBSIDIAN, 0f, -0.5f, 0f),
        VorakBoxSpec(0.78f, 0.58f, 0.84f, VorakMaterialId.GUNMETAL, side * 0.04f, -0.38f, 0f),
        VorakBoxSpec(0.06f, 0.56f, 0.86f, VorakMaterialId.CRIMSON_VEIN, side * 0.38f, -0.46f, 0f)
    )

    val leftThighBoxes: List<VorakBoxSpec> = thighBoxes(-1)
    val rightThighBoxes: List<VorakBoxSpec> = thighBoxes(1)

    val shinBoxes: List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.68f, 0.96f, 0.72f, VorakMaterialId.CHARCOAL, 0f, -0.48f, 0f),
        VorakBoxSpec(0.76f, 0.68f, 0.78f, VorakMaterialId.OBSIDIAN, 0f, -0.52f, 0.03f),
        VorakBoxSpec(0.56f, 0.38f, 0.28f, VorakMaterialId.METALLIC_GREY, 0f, -0.06f, 0.44f, -0.15f, 0f, 0f),
        VorakBoxSpec(0.38f, 0.06f, 0.1f, VorakMaterialId.CRIMSON_VEIN, 0f, -0.06f, 0.58f)
    )

    val footBoxes: List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.86f, 0.38f, 1.18f, VorakMaterialId.OBSIDIAN, 0f, -0.19f, 0.14f),
        VorakBoxSpec(0.92f, 0.18f, 1.24f, VorakMaterialId.GUNMETAL, 0f, -0.29f, 0.14f),
        VorakBoxSpec(0.62f, 0.24f, 0.36f, VorakMaterialId.MUTED_IRON, 0f, -0.14f, 0.62f),
        VorakBoxSpec(0.88f, 0.05f, 0.3f, VorakMaterialId.CRIMSON_VEIN, 0f, -0.2f, 0.44f)
    )

    val warhammerShaftBoxes: List<VorakBoxSpec> = listOf(
        VorakBoxSpec(0.16f, 3.65f, 0.16f, VorakMaterialId.CHARCOAL, 0f, 0.82f, 0f),
        VorakBoxSpec(0.22f, 0.55f, 0.22f, VorakMaterialId.GUNMETAL, 0f, -0.12f, 0f),
        VorakBoxSpec(0.22f, 0.45f, 0.22f, VorakMaterialId.GUNMETAL, 0f, 0.85f, 0f),
        VorakBoxSpec(0.26f, 0.26f, 0.26f, VorakMaterialId.METALLIC_GREY, 0f, 1.95f, 0f),
        VorakBoxSpec(0.28f, 0.2f, 0.28f, VorakMaterialId.METALLIC_GREY, 0f, -1.02f, 0f),
        VorakBoxSpec(0.14f, 0.2f, 0.14f, VorakMaterialId.AGED_SILVER, 0f, -1.16f, 0f),
        VorakBoxSpec(0.04f, 2.4f, 0.18f, VorakMaterialId.CRIMSON_VEIN, 0f, 0.82f, 0f),
        VorakBoxSpec(0.18f, 2.4f, 0.04f, VorakMaterialId.CRIMSON_VEIN, 0f, 0.82f, 0f)
    )

    val warhammerHeadBoxes: List<VorakBoxSpec> = buildList {
        add(VorakBoxSpec(1.56f, 0.92f, 0.94f, VorakMaterialId.OBSIDIAN, 0f, 0f, 0f))
        add(VorakBoxSpec(1.38f, 0.18f, 1.04f, VorakMaterialId.GUNMETAL, 0f, 0.48f, 0f))
        add(VorakBoxSpec(1.38f, 0.16f, 1.04f, VorakMaterialId.GUNMETAL, 0f, -0.46f, 0f))
        add(VorakBoxSpec(0.44f, 1.08f, 1.08f, VorakMaterialId.METALLIC_GREY, 0f, 0f, 0f))
        for (side in intArrayOf(-1, 1)) {
            add(VorakBoxSpec(0.22f, 1.02f, 1.02f, VorakMaterialId.MUTED_IRON, side * 0.82f, 0f, 0f))
            add(VorakBoxSpec(0.1f, 0.82f, 0.82f, VorakMaterialId.AGED_SILVER, side * 0.93f, 0f, 0f))
            add(VorakBoxSpec(0.05f, 0.86f, 0.98f, VorakMaterialId.CRIMSON_VEIN, side * 0.68f, 0f, 0f))
        }
        add(VorakBoxSpec(0.34f, 0.34f, 1.12f, VorakMaterialId.CRIMSON_CORE, 0f, 0f, 0f))
        add(VorakBoxSpec(0.5f, 0.08f, 1.14f, VorakMaterialId.OBSIDIAN, 0f, 0.21f, 0f))
        add(VorakBoxSpec(0.5f, 0.08f, 1.14f, VorakMaterialId.OBSIDIAN, 0f, -0.21f, 0f))
        add(VorakBoxSpec(1.32f, 0.06f, 0.98f, VorakMaterialId.CRIMSON_VEIN, 0f, 0f, 0f))
        add(VorakBoxSpec(0.28f, 0.34f, 0.28f, VorakMaterialId.AGED_SILVER, 0f, 0.7f, 0f))
    }

    // Rig pivot constants matching buildVorakRig.ts & buildWeaponAndHead.ts
    const val PELVIS_DEFAULT_Y = 2.42f
    const val TORSO_PIVOT_Y = 0.36f
    const val HEAD_PIVOT_Y = 1.76f
    const val HEAD_PIVOT_Z = 0.04f
    const val HORN_PIVOT_X = 0.5f
    const val HORN_PIVOT_Y = 0.78f
    const val HORN_PIVOT_Z = 0.02f
    const val SHOULDER_PIVOT_X = 1.24f
    const val SHOULDER_PIVOT_Y = 1.5f
    const val UPPER_ARM_PIVOT_X = 0.14f
    const val UPPER_ARM_PIVOT_Y = -0.1f
    const val FOREARM_PIVOT_Y = -0.9f
    const val HAND_PIVOT_Y = -1.0f
    const val WEAPON_MOUNT_Y = -0.34f
    const val WEAPON_MOUNT_Z = 0.06f
    const val WEAPON_MOUNT_RX = (PI * 0.48).toFloat()
    const val THIGH_PIVOT_X = 0.58f
    const val THIGH_PIVOT_Y = -0.1f
    const val SHIN_PIVOT_Y = -0.98f
    const val FOOT_PIVOT_Y = -0.96f
    const val FOOT_PIVOT_Z = 0.06f
    const val HAMMER_HEAD_Y = 2.55f
    const val HAMMER_HEAD_RY = (PI * 0.5).toFloat()

    // Two-hand IK constants (twoHandIk.ts)
    const val IK_UPPER_ARM_LEN = 0.9f
    const val IK_FOREARM_LEN = 1.34f

    // Weapon anchor coordinates in warhammer local space (before HAMMER_HEAD_RY for strike face)
    val RIGHT_GRIP_LOCAL = VorakVec3(0f, 0.08f, 0f)
    val LEFT_GRIP_LOCAL = VorakVec3(0f, -0.74f, 0f)
    val POMMEL_LOCAL = VorakVec3(0f, -1.16f, 0f)
    val STRIKE_FACE_HEAD_LOCAL = VorakVec3(-0.98f, 0f, 0f)

    fun createRigSpec(): VorakRigSpec = VorakRigSpec(
        materials = materials,
        pelvisBoxes = pelvisBoxes,
        torsoBoxes = torsoBoxes,
        floatingFragments = floatingFragments,
        headBoxes = headBoxes,
        leftHornBoxes = leftHornBoxes,
        rightHornBoxes = rightHornBoxes,
        leftShoulderBoxes = leftShoulderBoxes,
        rightShoulderBoxes = rightShoulderBoxes,
        leftUpperArmBoxes = leftUpperArmBoxes,
        rightUpperArmBoxes = rightUpperArmBoxes,
        leftForearmBoxes = leftForearmBoxes,
        rightForearmBoxes = rightForearmBoxes,
        leftHandBoxes = leftHandBoxes,
        rightHandBoxes = rightHandBoxes,
        leftThighBoxes = leftThighBoxes,
        rightThighBoxes = rightThighBoxes,
        shinBoxes = shinBoxes,
        footBoxes = footBoxes,
        warhammerShaftBoxes = warhammerShaftBoxes,
        warhammerHeadBoxes = warhammerHeadBoxes
    )
}
