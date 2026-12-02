package com.dragonking.android.entities.bosses.vorak

object VorakModelData {
    const val FORGED_BUMP_SIZE = 64

    val materials: Map<VorakMaterialId, VorakMaterialSpec> = mapOf(
        VorakMaterialId.OBSIDIAN to VorakMaterialSpec(
            id = VorakMaterialId.OBSIDIAN,
            argb = VorakColors.OBSIDIAN,
            emissive = 0f,
            roughness = 0.45f
        ),
        VorakMaterialId.DARK_STEEL to VorakMaterialSpec(
            id = VorakMaterialId.DARK_STEEL,
            argb = VorakColors.DARK_STEEL,
            emissive = 0f,
            roughness = 0.55f
        ),
        VorakMaterialId.FORGED_IRON to VorakMaterialSpec(
            id = VorakMaterialId.FORGED_IRON,
            argb = VorakColors.FORGED_IRON,
            emissive = 0f,
            roughness = 0.50f
        ),
        VorakMaterialId.CRIMSON_CORE to VorakMaterialSpec(
            id = VorakMaterialId.CRIMSON_CORE,
            argb = VorakColors.CRIMSON_CORE,
            emissive = 0.80f,
            roughness = 0.30f
        ),
        VorakMaterialId.CRIMSON_EYES to VorakMaterialSpec(
            id = VorakMaterialId.CRIMSON_EYES,
            argb = VorakColors.CRIMSON_EYES,
            emissive = 1.0f,
            roughness = 0.20f
        ),
        VorakMaterialId.ANCIENT_GOLD to VorakMaterialSpec(
            id = VorakMaterialId.ANCIENT_GOLD,
            argb = VorakColors.ANCIENT_GOLD,
            emissive = 0.15f,
            roughness = 0.35f
        ),
        VorakMaterialId.ASH_PLATE to VorakMaterialSpec(
            id = VorakMaterialId.ASH_PLATE,
            argb = VorakColors.ASH_PLATE,
            emissive = 0f,
            roughness = 0.72f
        )
    )

    fun createForgedBumpPixels(): IntArray {
        val pixels = IntArray(FORGED_BUMP_SIZE * FORGED_BUMP_SIZE)
        for (y in 0 until FORGED_BUMP_SIZE) {
            for (x in 0 until FORGED_BUMP_SIZE) {
                val hash = ((x * 73856093) xor (y * 19349663) xor ((x + y) * 83492791)) and 0xFF
                val streak = if (((x + y * 2) % 13) == 0) 32 else 0
                val v = (110 + (hash % 48) - streak).coerceIn(55, 195)
                pixels[y * FORGED_BUMP_SIZE + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or (v + 6).coerceAtMost(255)
            }
        }
        return pixels
    }

    fun createRigSpec(): VorakRigSpec {
        val u = 0.14f
        fun b(px: Float, py: Float, pz: Float, sx: Float, sy: Float, sz: Float, mat: VorakMaterialId): VorakBox {
            val spec = materials.getValue(mat)
            return VorakBox(px * u, py * u, pz * u, sx * u, sy * u, sz * u, spec.argb, spec.emissive, mat)
        }

        val torsoBoxes = listOf(
            b(0f, 8f, 0f, 16f, 16f, 9f, VorakMaterialId.OBSIDIAN),
            b(0f, 10f, 4.2f, 8f, 8f, 1.5f, VorakMaterialId.CRIMSON_CORE),
            b(0f, 14f, 0.4f, 18f, 5f, 10f, VorakMaterialId.DARK_STEEL),
            b(-6f, 15f, 0f, 6f, 5f, 9f, VorakMaterialId.FORGED_IRON),
            b(6f, 15f, 0f, 6f, 5f, 9f, VorakMaterialId.FORGED_IRON),
            b(0f, 1.5f, 0f, 14f, 3.5f, 8.5f, VorakMaterialId.ANCIENT_GOLD)
        )

        val headBoxes = listOf(
            b(0f, 4.5f, 0f, 10f, 9f, 9f, VorakMaterialId.OBSIDIAN),
            b(0f, 5.2f, 4.4f, 8f, 2f, 0.8f, VorakMaterialId.DARK_STEEL),
            b(-2.2f, 5.2f, 4.8f, 2.2f, 1.2f, 0.4f, VorakMaterialId.CRIMSON_EYES),
            b(2.2f, 5.2f, 4.8f, 2.2f, 1.2f, 0.4f, VorakMaterialId.CRIMSON_EYES),
            b(-4.5f, 9.5f, -0.5f, 2.5f, 6f, 2.5f, VorakMaterialId.FORGED_IRON),
            b(4.5f, 9.5f, -0.5f, 2.5f, 6f, 2.5f, VorakMaterialId.FORGED_IRON),
            b(0f, 9.8f, 3.5f, 3f, 3f, 1.2f, VorakMaterialId.ANCIENT_GOLD)
        )

        val leftArmBoxes = listOf(
            b(0f, 0f, 0f, 7f, 6f, 7f, VorakMaterialId.OBSIDIAN),
            b(0f, -5.5f, 0f, 5.5f, 7f, 5.5f, VorakMaterialId.DARK_STEEL),
            b(0f, -11.5f, 0.5f, 6f, 6f, 6f, VorakMaterialId.FORGED_IRON)
        )

        val rightArmBoxes = listOf(
            b(0f, 0f, 0f, 7f, 6f, 7f, VorakMaterialId.OBSIDIAN),
            b(0f, -5.5f, 0f, 5.5f, 7f, 5.5f, VorakMaterialId.DARK_STEEL),
            b(0f, -11.5f, 0.5f, 6f, 6f, 6f, VorakMaterialId.FORGED_IRON)
        )

        val legBoxes = listOf(
            b(0f, -4f, 0f, 6.2f, 8f, 6.2f, VorakMaterialId.DARK_STEEL),
            b(0f, -11f, 0.5f, 6.8f, 7f, 7.2f, VorakMaterialId.OBSIDIAN),
            b(0f, -8f, 3.8f, 3.2f, 3.2f, 0.8f, VorakMaterialId.ANCIENT_GOLD)
        )

        val warhammerShaftBoxes = listOf(
            b(0f, 0f, 0f, 2.0f, 24f, 2.0f, VorakMaterialId.FORGED_IRON),
            b(0f, -11f, 0f, 3.0f, 2.6f, 3.0f, VorakMaterialId.ANCIENT_GOLD),
            b(0f, 11f, 0f, 3.2f, 2.8f, 3.2f, VorakMaterialId.ANCIENT_GOLD)
        )

        val warhammerHeadBoxes = listOf(
            b(0f, 16f, 0f, 14f, 8.5f, 8.5f, VorakMaterialId.OBSIDIAN),
            b(-6.5f, 16f, 0f, 2.2f, 9.4f, 9.2f, VorakMaterialId.DARK_STEEL),
            b(6.5f, 16f, 0f, 2.2f, 9.4f, 9.2f, VorakMaterialId.DARK_STEEL),
            b(0f, 16f, 4.4f, 5f, 4.5f, 0.8f, VorakMaterialId.CRIMSON_CORE),
            b(0f, 16f, -4.4f, 5f, 4.5f, 0.8f, VorakMaterialId.CRIMSON_CORE)
        )

        val floatingFragments = listOf(
            b(-12f, 20f, -3f, 2.6f, 3.4f, 2.6f, VorakMaterialId.OBSIDIAN),
            b(12f, 21f, -2f, 2.8f, 3.0f, 2.6f, VorakMaterialId.CRIMSON_CORE),
            b(-14f, 12f, 2f, 2.2f, 2.8f, 2.2f, VorakMaterialId.ASH_PLATE),
            b(14f, 13f, 2f, 2.2f, 2.8f, 2.2f, VorakMaterialId.ASH_PLATE),
            b(-9f, 27f, -4f, 2.0f, 2.6f, 2.0f, VorakMaterialId.ANCIENT_GOLD),
            b(9f, 26f, -4f, 2.0f, 2.6f, 2.0f, VorakMaterialId.CRIMSON_EYES)
        )

        return VorakRigSpec(
            torsoBoxes = torsoBoxes,
            headBoxes = headBoxes,
            leftArmBoxes = leftArmBoxes,
            rightArmBoxes = rightArmBoxes,
            legBoxes = legBoxes,
            warhammerShaftBoxes = warhammerShaftBoxes,
            warhammerHeadBoxes = warhammerHeadBoxes,
            floatingFragments = floatingFragments
        )
    }
}
