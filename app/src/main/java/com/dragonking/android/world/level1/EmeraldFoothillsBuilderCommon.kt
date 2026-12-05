package com.dragonking.android.world.level1

import com.dragonking.android.core.world3d.AncientSwitch3D
import com.dragonking.android.core.world3d.BlockMaterial3D
import com.dragonking.android.core.world3d.BreakableProp3D
import com.dragonking.android.core.world3d.Checkpoint3D
import com.dragonking.android.core.world3d.Coin3D
import com.dragonking.android.core.world3d.Enemy3DSpawn
import com.dragonking.android.core.world3d.Gate3D
import com.dragonking.android.core.world3d.Hazard3D
import com.dragonking.android.core.world3d.MovingPlatform3D
import com.dragonking.android.core.world3d.PressurePlate3D
import com.dragonking.android.core.world3d.PuzzleBrazier3D
import com.dragonking.android.core.world3d.Ramp3D
import com.dragonking.android.core.world3d.RenderLodTier
import com.dragonking.android.core.world3d.SecretZone3D
import com.dragonking.android.core.world3d.SectionZone3D
import com.dragonking.android.core.world3d.SolidBox3D
import com.dragonking.android.core.world3d.TimedDoor3D

internal class EmeraldWorldAccumulator {
    val solids = mutableListOf<SolidBox3D>()
    val distantVistaSolids = mutableListOf<SolidBox3D>()
    val ramps = mutableListOf<Ramp3D>()
    val movingPlatforms = mutableListOf<MovingPlatform3D>()
    val gates = mutableListOf<Gate3D>()
    val timedDoors = mutableListOf<TimedDoor3D>()
    val pressurePlates = mutableListOf<PressurePlate3D>()
    val braziers = mutableListOf<PuzzleBrazier3D>()
    val switches = mutableListOf<AncientSwitch3D>()
    val breakables = mutableListOf<BreakableProp3D>()
    val hazards = mutableListOf<Hazard3D>()
    val coins = mutableListOf<Coin3D>()
    val checkpoints = mutableListOf<Checkpoint3D>()
    val secrets = mutableListOf<SecretZone3D>()
    val enemySpawns = mutableListOf<Enemy3DSpawn>()
    val sections = mutableListOf<SectionZone3D>()

    private var nextId = 1

    fun box(
        minX: Float,
        minY: Float,
        minZ: Float,
        maxX: Float,
        maxY: Float,
        maxZ: Float,
        material: BlockMaterial3D,
        occludesCamera: Boolean = material.occludesCamera,
        decorativeOnly: Boolean = false,
        lodTier: RenderLodTier = RenderLodTier.STRUCTURAL
    ) {
        solids.add(
            SolidBox3D(
                id = nextId++,
                minX = minX,
                minY = minY,
                minZ = minZ,
                maxX = maxX,
                maxY = maxY,
                maxZ = maxZ,
                material = material,
                occludesCamera = occludesCamera,
                decorativeOnly = decorativeOnly,
                lodTier = lodTier
            )
        )
    }

    fun vistaBox(
        minX: Float,
        minY: Float,
        minZ: Float,
        maxX: Float,
        maxY: Float,
        maxZ: Float,
        material: BlockMaterial3D
    ) {
        distantVistaSolids.add(
            SolidBox3D(
                id = nextId++,
                minX = minX,
                minY = minY,
                minZ = minZ,
                maxX = maxX,
                maxY = maxY,
                maxZ = maxZ,
                material = material,
                occludesCamera = false,
                decorativeOnly = true,
                lodTier = RenderLodTier.DISTANT_VISTA
            )
        )
    }

    fun ramp(
        minX: Float,
        maxX: Float,
        minZ: Float,
        maxZ: Float,
        yAtMinZ: Float,
        yAtMaxZ: Float,
        yBottom: Float,
        material: BlockMaterial3D,
        decorativeOnly: Boolean = false
    ) {
        ramps.add(
            Ramp3D(
                id = nextId++,
                minX = minX,
                maxX = maxX,
                minZ = minZ,
                maxZ = maxZ,
                yAtMinZ = yAtMinZ,
                yAtMaxZ = yAtMaxZ,
                yBottom = yBottom,
                material = material,
                occludesCamera = !decorativeOnly,
                decorativeOnly = decorativeOnly
            )
        )
    }

    fun tree(x: Float, groundY: Float, z: Float, heightScale: Float = 1.0f, decorativeOnly: Boolean = false) {
        if ((nextId % 3) == 0) {
            oakTree(x, groundY, z, heightScale, decorativeOnly)
        } else {
            pineTree(x, groundY, z, heightScale, decorativeOnly)
        }
    }

    fun pineTree(x: Float, groundY: Float, z: Float, heightScale: Float = 1.0f, decorativeOnly: Boolean = false) {
        val trunkH = 5.5f * heightScale
        val trunkW = 0.85f * heightScale.coerceIn(0.75f, 1.35f)
        box(
            x - trunkW, groundY, z - trunkW,
            x + trunkW, groundY + trunkH, z + trunkW,
            BlockMaterial3D.WOOD_TRUNK,
            occludesCamera = false,
            decorativeOnly = decorativeOnly
        )
        val tier1R = 4.4f * heightScale
        val tier2R = 3.3f * heightScale
        val tier3R = 2.1f * heightScale
        val tier4R = 1.0f * heightScale
        box(
            x - tier1R, groundY + trunkH * 0.62f, z - tier1R,
            x + tier1R, groundY + trunkH * 0.62f + 2.8f * heightScale, z + tier1R,
            BlockMaterial3D.PINE_DARK,
            occludesCamera = false,
            decorativeOnly = true
        )
        box(
            x - tier2R, groundY + trunkH * 0.62f + 2.5f * heightScale, z - tier2R,
            x + tier2R, groundY + trunkH * 0.62f + 5.1f * heightScale, z + tier2R,
            BlockMaterial3D.PINE_NEEDLE,
            occludesCamera = false,
            decorativeOnly = true
        )
        box(
            x - tier3R, groundY + trunkH * 0.62f + 4.8f * heightScale, z - tier3R,
            x + tier3R, groundY + trunkH * 0.62f + 7.2f * heightScale, z + tier3R,
            BlockMaterial3D.FOLIAGE,
            occludesCamera = false,
            decorativeOnly = true
        )
        box(
            x - tier4R, groundY + trunkH * 0.62f + 7.0f * heightScale, z - tier4R,
            x + tier4R, groundY + trunkH * 0.62f + 9.0f * heightScale, z + tier4R,
            BlockMaterial3D.FOLIAGE_LIGHT,
            occludesCamera = false,
            decorativeOnly = true
        )
    }

    fun oakTree(x: Float, groundY: Float, z: Float, heightScale: Float = 1.0f, decorativeOnly: Boolean = false) {
        val trunkH = 6.8f * heightScale
        val canopySize = 4.5f * heightScale
        val tw = 1.0f * heightScale.coerceIn(0.8f, 1.3f)
        box(
            x - tw, groundY, z - tw,
            x + tw, groundY + trunkH, z + tw,
            BlockMaterial3D.WOOD_TRUNK,
            occludesCamera = false,
            decorativeOnly = decorativeOnly
        )
        box(
            x - canopySize, groundY + trunkH * 0.68f, z - canopySize,
            x + canopySize, groundY + trunkH + canopySize * 0.68f, z + canopySize,
            BlockMaterial3D.FOLIAGE,
            occludesCamera = false,
            decorativeOnly = true
        )
        box(
            x - canopySize * 0.72f, groundY + trunkH + canopySize * 0.56f, z - canopySize * 0.72f,
            x + canopySize * 0.72f, groundY + trunkH + canopySize * 1.18f, z + canopySize * 0.72f,
            BlockMaterial3D.FOLIAGE_LIGHT,
            occludesCamera = false,
            decorativeOnly = true
        )
    }

    fun bush(x: Float, groundY: Float, z: Float, scale: Float = 1.0f) {
        val r = 1.65f * scale
        val h = 1.55f * scale
        box(
            x - r, groundY, z - r,
            x + r, groundY + h, z + r,
            BlockMaterial3D.BUSH_LEAF,
            occludesCamera = false,
            decorativeOnly = true,
            lodTier = RenderLodTier.DETAIL
        )
        box(
            x - r * 0.62f, groundY + h * 0.72f, z - r * 0.62f,
            x + r * 0.62f, groundY + h * 1.25f, z + r * 0.62f,
            BlockMaterial3D.FOLIAGE_LIGHT,
            occludesCamera = false,
            decorativeOnly = true,
            lodTier = RenderLodTier.DETAIL
        )
    }

    fun grassAndFlowers(x: Float, groundY: Float, z: Float, seed: Int) {
        val tuftH = 0.75f + (seed and 3) * 0.16f
        box(
            x - 0.55f, groundY, z - 0.55f,
            x + 0.55f, groundY + tuftH, z + 0.55f,
            if ((seed and 1) == 0) BlockMaterial3D.FERN_GREEN else BlockMaterial3D.GRASS_MEADOW,
            occludesCamera = false,
            decorativeOnly = true,
            lodTier = RenderLodTier.DETAIL
        )
        val flowerMat = when (seed % 4) {
            0 -> BlockMaterial3D.FLOWER_GOLD
            1 -> BlockMaterial3D.FLOWER_CRIMSON
            2 -> BlockMaterial3D.FLOWER_SKY
            else -> BlockMaterial3D.FLOWER_LAVENDER
        }
        val ox = ((seed % 5) - 2) * 0.35f
        val oz = (((seed / 5) % 5) - 2) * 0.35f
        box(
            x + ox - 0.28f, groundY + tuftH * 0.65f, z + oz - 0.28f,
            x + ox + 0.28f, groundY + tuftH + 0.42f, z + oz + 0.28f,
            flowerMat,
            occludesCamera = false,
            decorativeOnly = true,
            lodTier = RenderLodTier.DETAIL
        )
    }

    fun rockFormation(
        x: Float,
        groundY: Float,
        z: Float,
        scale: Float = 1.0f,
        mossy: Boolean = false,
        decorativeOnly: Boolean = false
    ) {
        val w = 2.4f * scale
        val h = 2.1f * scale
        val d = 2.2f * scale
        val baseMat = if (mossy) BlockMaterial3D.BOULDER_MOSS else BlockMaterial3D.ROCK_SLATE
        val topMat = if (mossy) BlockMaterial3D.MOSS_STONE else BlockMaterial3D.CLIFF_ROCK
        box(
            x - w, groundY - 0.8f, z - d,
            x + w, groundY + h, z + d,
            baseMat,
            occludesCamera = !decorativeOnly && scale >= 1.3f,
            decorativeOnly = decorativeOnly
        )
        box(
            x - w * 0.62f, groundY + h * 0.72f, z - d * 0.58f,
            x + w * 0.62f, groundY + h * 1.42f, z + d * 0.58f,
            topMat,
            occludesCamera = !decorativeOnly && scale >= 1.3f,
            decorativeOnly = decorativeOnly
        )
    }

    fun ruinPillar(x: Float, groundY: Float, z: Float, height: Float = 13f) {
        box(x - 1.8f, groundY, z - 1.8f, x + 1.8f, groundY + 1.4f, z + 1.8f, BlockMaterial3D.RUINS_STONE)
        box(x - 1.3f, groundY + 1.4f, z - 1.3f, x + 1.3f, groundY + height - 1.2f, z + 1.3f, BlockMaterial3D.RUINS_PILLAR)
        box(x - 1.9f, groundY + height - 1.2f, z - 1.9f, x + 1.9f, groundY + height, z + 1.9f, BlockMaterial3D.RUINS_STONE)
    }

    fun wallTorch(x: Float, y: Float, z: Float) {
        box(
            x - 0.35f, y - 0.8f, z - 0.35f,
            x + 0.35f, y + 0.5f, z + 0.35f,
            BlockMaterial3D.WOOD_TRUNK,
            occludesCamera = false,
            decorativeOnly = true
        )
        box(
            x - 0.48f, y + 0.5f, z - 0.48f,
            x + 0.48f, y + 1.4f, z + 0.48f,
            BlockMaterial3D.TORCH_EMISSIVE,
            occludesCamera = false,
            decorativeOnly = true
        )
    }

    fun coinRow(x: Float, y: Float, startZ: Float, stepZ: Float, count: Int) {
        for (i in 0 until count) {
            coin(x, y, startZ + i * stepZ)
        }
    }

    fun coin(x: Float, y: Float, z: Float, coinValue: Int = 1, xpValue: Int = 10, isCrystal: Boolean = false) {
        coins.add(
            Coin3D(
                id = "l1_coin_${coins.size + 1}",
                x = x,
                y = y,
                z = z,
                coinValue = coinValue,
                xpValue = xpValue,
                isCrystal = isCrystal
            )
        )
    }
}
