package com.dragonking.android.graphics

import android.graphics.Bitmap
import android.graphics.Color
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.TileType
import kotlin.math.abs

/**
 * Deterministic high-detail 32x32 Minecraft-style procedural block textures and 2.5D face palettes.
 * Cached lazily with zero per-frame allocations.
 */
object MinecraftBlockTextures {
    const val TEX_SIZE = 32
    const val TEX_SIZE_LOW = 16
    const val TEX_SIZE_ULTRA = 64

    data class BlockFaceColors(
        val topLit: Int,
        val topDetail: Int,
        val sideShade: Int,
        val sideDeep: Int
    )

    private val paletteMap: Map<TileType, BlockFaceColors> = mapOf(
        TileType.GRASS_TOP to BlockFaceColors(
            topLit = 0xFF6DD444.toInt(),
            topDetail = 0xFF52B532.toInt(),
            sideShade = 0xFF5B3318.toInt(),
            sideDeep = 0xFF3E200E.toInt()
        ),
        TileType.DIRT to BlockFaceColors(
            topLit = 0xFF9C5D34.toInt(),
            topDetail = 0xFF7E4623.toInt(),
            sideShade = 0xFF593017.toInt(),
            sideDeep = 0xFF3B1E0D.toInt()
        ),
        TileType.STONE to BlockFaceColors(
            topLit = 0xFFB8C4DA.toInt(),
            topDetail = 0xFF94A1BA.toInt(),
            sideShade = 0xFF475169.toInt(),
            sideDeep = 0xFF2D3447.toInt()
        ),
        TileType.MOSS_STONE to BlockFaceColors(
            topLit = 0xFF6BC746.toInt(),
            topDetail = 0xFF8396AE.toInt(),
            sideShade = 0xFF3E4B59.toInt(),
            sideDeep = 0xFF29323D.toInt()
        ),
        TileType.CRATE to BlockFaceColors(
            topLit = 0xFFDBA05A.toInt(),
            topDetail = 0xFFB57836.toInt(),
            sideShade = 0xFF704218.toInt(),
            sideDeep = 0xFF4A2A0E.toInt()
        ),
        TileType.CRACKED_STONE to BlockFaceColors(
            topLit = 0xFF8C97AD.toInt(),
            topDetail = 0xFF3D2A29.toInt(),
            sideShade = 0xFF353B4A.toInt(),
            sideDeep = 0xFF1A151B.toInt()
        ),
        TileType.GOAL to BlockFaceColors(
            topLit = 0xFFFFE564.toInt(),
            topDetail = 0xFFE6A712.toInt(),
            sideShade = 0xFF9C6005.toInt(),
            sideDeep = 0xFF5E3702.toInt()
        )
    )

    private val obsidianPaletteMap: Map<TileType, BlockFaceColors> = mapOf(
        TileType.GRASS_TOP to BlockFaceColors(
            topLit = 0xFFD96432.toInt(),
            topDetail = 0xFFA33E22.toInt(),
            sideShade = 0xFF3B2B33.toInt(),
            sideDeep = 0xFF241920.toInt()
        ),
        TileType.DIRT to BlockFaceColors(
            topLit = 0xFF5A444D.toInt(),
            topDetail = 0xFF423139.toInt(),
            sideShade = 0xFF302329.toInt(),
            sideDeep = 0xFF1E151A.toInt()
        ),
        TileType.STONE to BlockFaceColors(
            topLit = 0xFF757299.toInt(),
            topDetail = 0xFF535073.toInt(),
            sideShade = 0xFF2B2940.toInt(),
            sideDeep = 0xFF1A1829.toInt()
        ),
        TileType.MOSS_STONE to BlockFaceColors(
            topLit = 0xFFFF8C38.toInt(),
            topDetail = 0xFF635B82.toInt(),
            sideShade = 0xFF332D45.toInt(),
            sideDeep = 0xFF1E1A2B.toInt()
        ),
        TileType.CRACKED_STONE to paletteMap.getValue(TileType.CRACKED_STONE),
        TileType.CRATE to paletteMap.getValue(TileType.CRATE),
        TileType.GOAL to paletteMap.getValue(TileType.GOAL)
    )

    private val citadelPaletteMap: Map<TileType, BlockFaceColors> = mapOf(
        TileType.GRASS_TOP to BlockFaceColors(
            topLit = 0xFF5F9E8D.toInt(),
            topDetail = 0xFF3A695E.toInt(),
            sideShade = 0xFF2A303D.toInt(),
            sideDeep = 0xFF191D26.toInt()
        ),
        TileType.DIRT to BlockFaceColors(
            topLit = 0xFF4E5669.toInt(),
            topDetail = 0xFF383F4F.toInt(),
            sideShade = 0xFF252A36.toInt(),
            sideDeep = 0xFF161A21.toInt()
        ),
        TileType.STONE to BlockFaceColors(
            topLit = 0xFF8C97AD.toInt(),
            topDetail = 0xFF616B82.toInt(),
            sideShade = 0xFF363E52.toInt(),
            sideDeep = 0xFF202633.toInt()
        ),
        TileType.MOSS_STONE to BlockFaceColors(
            topLit = 0xFF5FA18C.toInt(),
            topDetail = 0xFF59637A.toInt(),
            sideShade = 0xFF30394A.toInt(),
            sideDeep = 0xFF1D222E.toInt()
        ),
        TileType.CRACKED_STONE to BlockFaceColors(
            topLit = 0xFF8A91A6.toInt(),
            topDetail = 0xFFD96432.toInt(),
            sideShade = 0xFF2D3342.toInt(),
            sideDeep = 0xFF19151C.toInt()
        ),
        TileType.CRATE to paletteMap.getValue(TileType.CRATE),
        TileType.GOAL to paletteMap.getValue(TileType.GOAL)
    )

    private val abyssPaletteMap: Map<TileType, BlockFaceColors> = mapOf(
        TileType.GRASS_TOP to BlockFaceColors(
            topLit = 0xFF9C546B.toInt(),
            topDetail = 0xFF6E3548.toInt(),
            sideShade = 0xFF261A26.toInt(),
            sideDeep = 0xFF170F17.toInt()
        ),
        TileType.DIRT to BlockFaceColors(
            topLit = 0xFF4A3647.toInt(),
            topDetail = 0xFF382736.toInt(),
            sideShade = 0xFF261A26.toInt(),
            sideDeep = 0xFF170F17.toInt()
        ),
        TileType.STONE to BlockFaceColors(
            topLit = 0xFF7C768F.toInt(),
            topDetail = 0xFF5A546B.toInt(),
            sideShade = 0xFF3C374A.toInt(),
            sideDeep = 0xFF24202E.toInt()
        ),
        TileType.MOSS_STONE to BlockFaceColors(
            topLit = 0xFF913E56.toInt(),
            topDetail = 0xFFD9233E.toInt(),
            sideShade = 0xFF332D42.toInt(),
            sideDeep = 0xFF1B1724.toInt()
        ),
        TileType.CRACKED_STONE to citadelPaletteMap.getValue(TileType.CRACKED_STONE),
        TileType.CRATE to paletteMap.getValue(TileType.CRATE),
        TileType.GOAL to paletteMap.getValue(TileType.GOAL)
    )

    private val cruciblePaletteMap: Map<TileType, BlockFaceColors> = mapOf(
        TileType.GRASS_TOP to BlockFaceColors(
            topLit = 0xFFD94C2B.toInt(),
            topDetail = 0xFF992C1F.toInt(),
            sideShade = 0xFF211A1D.toInt(),
            sideDeep = 0xFF140F12.toInt()
        ),
        TileType.DIRT to BlockFaceColors(
            topLit = 0xFF423638.toInt(),
            topDetail = 0xFF302629.toInt(),
            sideShade = 0xFF211A1D.toInt(),
            sideDeep = 0xFF140F12.toInt()
        ),
        TileType.STONE to BlockFaceColors(
            topLit = 0xFF6B6266.toInt(),
            topDetail = 0xFF4F484D.toInt(),
            sideShade = 0xFF342F33.toInt(),
            sideDeep = 0xFF1F1B1E.toInt()
        ),
        TileType.MOSS_STONE to BlockFaceColors(
            topLit = 0xFFFF5722.toInt(),
            topDetail = 0xFFB8321E.toInt(),
            sideShade = 0xFF2E2629.toInt(),
            sideDeep = 0xFF191417.toInt()
        ),
        TileType.CRACKED_STONE to citadelPaletteMap.getValue(TileType.CRACKED_STONE),
        TileType.CRATE to paletteMap.getValue(TileType.CRATE),
        TileType.GOAL to paletteMap.getValue(TileType.GOAL)
    )

    fun faceColorsFor(type: TileType, biome: LevelBiome = LevelBiome.EMERALD_FOOTHILLS): BlockFaceColors? {
        return when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> obsidianPaletteMap[type]
            LevelBiome.FORSAKEN_CITADEL -> citadelPaletteMap[type]
            LevelBiome.SHATTERED_ABYSS -> abyssPaletteMap[type]
            LevelBiome.CINDERHEART_CRUCIBLE -> cruciblePaletteMap[type]
            LevelBiome.EMERALD_FOOTHILLS -> paletteMap[type]
        }
    }

    val grassTop: Bitmap by lazy { bakeGrassFront() }
    val dirt: Bitmap by lazy { bakeDirt() }
    val stone: Bitmap by lazy { bakeStone(mossy = false) }
    val mossStone: Bitmap by lazy { bakeStone(mossy = true) }
    val obsidianGrassTop: Bitmap by lazy { bakeObsidianGrassFront() }
    val obsidianDirt: Bitmap by lazy { bakeObsidianDirt() }
    val obsidianStone: Bitmap by lazy { bakeObsidianStone(emberVeined = false) }
    val obsidianEmberStone: Bitmap by lazy { bakeObsidianStone(emberVeined = true) }
    val citadelGrassTop: Bitmap by lazy { bakeCitadelGrassFront() }
    val citadelDirt: Bitmap by lazy { bakeCitadelDirt() }
    val citadelStone: Bitmap by lazy { bakeCitadelStone(mossy = false) }
    val citadelMossStone: Bitmap by lazy { bakeCitadelStone(mossy = true) }
    val abyssGrassTop: Bitmap by lazy { bakeAbyssTurfFront() }
    val abyssDirt: Bitmap by lazy { bakeAbyssDirt() }
    val abyssStone: Bitmap by lazy { bakeAbyssStone(crimsonVeined = false) }
    val abyssVeinStone: Bitmap by lazy { bakeAbyssStone(crimsonVeined = true) }
    val crucibleGrassTop: Bitmap by lazy { bakeCrucibleTurfFront() }
    val crucibleDirt: Bitmap by lazy { bakeCrucibleDirt() }
    val crucibleStone: Bitmap by lazy { bakeCrucibleStone(emberVeined = false) }
    val crucibleEmberStone: Bitmap by lazy { bakeCrucibleStone(emberVeined = true) }
    val crackedStone: Bitmap by lazy { bakeCrackedStone() }
    val crate: Bitmap by lazy { bakeCrate() }
    val spike: Bitmap by lazy { bakeSpike() }
    val brazierOff: Bitmap by lazy { bakeBrazier(lit = false, frame = 0) }
    val brazierOn1: Bitmap by lazy { bakeBrazier(lit = true, frame = 0) }
    val brazierOn2: Bitmap by lazy { bakeBrazier(lit = true, frame = 1) }
    val gem1: Bitmap by lazy { bakeGem(sparkle = false) }
    val gem2: Bitmap by lazy { bakeGem(sparkle = true) }
    val checkpointOff: Bitmap by lazy { bakeCheckpoint(active = false) }
    val checkpointOn: Bitmap by lazy { bakeCheckpoint(active = true) }
    val goalShrine: Bitmap by lazy { bakeGoalShrine() }

    private val lowQualityCache = HashMap<Bitmap, Bitmap>(16)
    private val ultraQualityCache = HashMap<Bitmap, Bitmap>(16)

    @Synchronized
    fun lowQualityOf(highRes: Bitmap): Bitmap {
        val existing = lowQualityCache[highRes]
        if (existing != null && !existing.isRecycled) return existing
        val scaled = runCatching {
            Bitmap.createScaledBitmap(highRes, TEX_SIZE_LOW, TEX_SIZE_LOW, false)
        }.getOrDefault(highRes)
        lowQualityCache[highRes] = scaled
        return scaled
    }

    @Synchronized
    fun ultraQualityOf(base: Bitmap): Bitmap {
        val existing = ultraQualityCache[base]
        if (existing != null && !existing.isRecycled) return existing
        val enhanced = runCatching {
            val w = TEX_SIZE_ULTRA
            val h = TEX_SIZE_ULTRA
            val srcPixels = IntArray(base.width * base.height)
            base.getPixels(srcPixels, 0, base.width, 0, 0, base.width, base.height)
            val dstPixels = IntArray(w * h)
            val seed = base.width * 31 + srcPixels[0]
            for (y in 0 until h) {
                val sy = (y * base.height) / h
                for (x in 0 until w) {
                    val sx = (x * base.width) / w
                    val argb = srcPixels[sy * base.width + sx]
                    val a = (argb ushr 24) and 0xFF
                    if (a > 0) {
                        val micro = (hash2d(x, y, seed) % 13) - 6
                        val edgeLight = if ((x and 1) == 0 && (y and 1) == 0) 2 else -2
                        dstPixels[y * w + x] = tint(argb, micro + edgeLight)
                    } else {
                        dstPixels[y * w + x] = 0
                    }
                }
            }
            Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
        }.getOrDefault(base)
        ultraQualityCache[base] = enhanced
        return enhanced
    }

    @Synchronized
    fun releaseLowQualityCache() {
        val iter = lowQualityCache.entries.iterator()
        while (iter.hasNext()) {
            val (src, low) = iter.next()
            if (low !== src && !low.isRecycled) {
                low.recycle()
            }
            iter.remove()
        }
    }

    @Synchronized
    fun releaseUltraQualityCache() {
        val iter = ultraQualityCache.entries.iterator()
        while (iter.hasNext()) {
            val (src, hi) = iter.next()
            if (hi !== src && !hi.isRecycled) {
                hi.recycle()
            }
            iter.remove()
        }
    }

    private fun hash2d(x: Int, y: Int, seed: Int): Int {
        var n = x * 374761393 + y * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        return (n xor (n ushr 16)) and 0xFF
    }

    private fun createBitmap(pixels: IntArray): Bitmap {
        return Bitmap.createBitmap(pixels, TEX_SIZE, TEX_SIZE, Bitmap.Config.ARGB_8888)
    }

    private fun tint(argb: Int, delta: Int): Int {
        val a = (argb ushr 24) and 0xFF
        val r = ((argb ushr 16) and 0xFF) + delta
        val g = ((argb ushr 8) and 0xFF) + delta
        val b = (argb and 0xFF) + delta
        return Color.argb(
            a,
            r.coerceIn(0, 255),
            g.coerceIn(0, 255),
            b.coerceIn(0, 255)
        )
    }

    private fun bakeDirt(seed: Int = 11): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val cellX = x / 2
                val cellY = y / 2
                val h = hash2d(cellX, cellY, seed)
                val base = when {
                    h < 34 -> PixelPalette.DIRT_DARK
                    h < 135 -> PixelPalette.DIRT_MID
                    h < 224 -> PixelPalette.DIRT_LIGHT
                    else -> PixelPalette.DIRT_HIGHLIGHT
                }
                val micro = (hash2d(x, y, seed + 7) % 15) - 7
                var c = tint(base, micro)
                // Crisp subtle Minecraft block inner bevel on edges
                if (y == 0) c = tint(c, 16)
                if (x == TEX_SIZE - 1 || y == TEX_SIZE - 1) c = tint(c, -22)
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeGrassFront(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val colGroup = x / 2
                val overhang = 6 + (hash2d(colGroup, 3, 91) % 6)
                val h = hash2d(x / 2, y / 2, 42)
                val micro = (hash2d(x, y, 55) % 13) - 6
                val color = when {
                    y < 2 -> {
                        if (h > 155) PixelPalette.GRASS_RIM else PixelPalette.GRASS_BRIGHT
                    }
                    y < overhang - 2 -> {
                        when {
                            h < 50 -> PixelPalette.GRASS_MID
                            h < 200 -> PixelPalette.GRASS_BRIGHT
                            else -> PixelPalette.GRASS_RIM
                        }
                    }
                    y < overhang -> {
                        if (h < 95) PixelPalette.GRASS_DARK else PixelPalette.GRASS_MID
                    }
                    y == overhang -> PixelPalette.DIRT_DARK // Contact shadow under grass overhang
                    else -> {
                        val dirtBase = when {
                            h < 36 -> PixelPalette.DIRT_DARK
                            h < 140 -> PixelPalette.DIRT_MID
                            h < 225 -> PixelPalette.DIRT_LIGHT
                            else -> PixelPalette.DIRT_HIGHLIGHT
                        }
                        dirtBase
                    }
                }
                var c = tint(color, micro)
                if (x == 0) c = tint(c, 12)
                if (x == TEX_SIZE - 1 || y == TEX_SIZE - 1) c = tint(c, -20)
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeStone(mossy: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                // Authentic Minecraft-inspired staggered stone brick / cobble joints
                val rowIdx = y / 8
                val rowY = y % 8
                val stagger = if ((rowIdx and 1) == 1) 8 else 0
                val bx = (x + stagger) % 16
                val blockIdX = (x + stagger) / 16

                val isMortar = (rowY == 0) || (bx == 0)
                val isTopBevel = rowY == 1 && bx > 0
                val isLeftBevel = bx == 1 && rowY > 0
                val isBottomShade = rowY == 7
                val isRightShade = bx == 15

                val stoneVar = (hash2d(x / 2, y / 2, 108 + rowIdx) % 18) - 9
                val blockVar = (hash2d(blockIdX, rowIdx, 211) % 12) - 6

                var c = when {
                    isMortar -> PixelPalette.STONE_MORTAR
                    isTopBevel || isLeftBevel -> PixelPalette.STONE_HIGHLIGHT
                    isBottomShade || isRightShade -> PixelPalette.STONE_DARK
                    else -> {
                        val h = hash2d(x / 2, y / 2, 77)
                        if (h < 90) PixelPalette.STONE_MID else PixelPalette.STONE_LIGHT
                    }
                }
                c = tint(c, stoneVar + blockVar)

                if (mossy) {
                    val mossThreshold = when {
                        y < 4 -> 45
                        y < 10 -> 120
                        y < 22 -> 195
                        else -> 225
                    }
                    val mh = hash2d(x / 2, y / 2, 307)
                    if (mh > mossThreshold) {
                        c = when {
                            mh > 235 -> PixelPalette.GRASS_RIM
                            mh > 205 -> PixelPalette.GRASS_BRIGHT
                            mh > 140 -> PixelPalette.GRASS_MID
                            else -> PixelPalette.GRASS_DARK
                        }
                    }
                }
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeObsidianDirt(seed: Int = 29): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val h = hash2d(x / 2, y / 2, seed)
                val base = when {
                    h < 42 -> PixelPalette.BASALT_DIRT_DARK
                    h < 145 -> PixelPalette.BASALT_DIRT_MID
                    h < 228 -> PixelPalette.BASALT_DIRT_LIGHT
                    else -> PixelPalette.BASALT_DIRT_HIGHLIGHT
                }
                val micro = (hash2d(x, y, seed + 5) % 13) - 6
                var c = tint(base, micro)
                if (y == 0) c = tint(c, 12)
                if (x == TEX_SIZE - 1 || y == TEX_SIZE - 1) c = tint(c, -18)
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeObsidianGrassFront(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val overhang = 6 + (hash2d(x / 2, 7, 131) % 6)
                val h = hash2d(x / 2, y / 2, 73)
                val micro = (hash2d(x, y, 89) % 11) - 5
                val color = when {
                    y < 2 -> if (h > 150) PixelPalette.ASH_RIM else PixelPalette.ASH_BRIGHT
                    y < overhang - 2 -> when {
                        h < 55 -> PixelPalette.ASH_MID
                        h < 205 -> PixelPalette.ASH_BRIGHT
                        else -> PixelPalette.ASH_RIM
                    }
                    y < overhang -> if (h < 95) PixelPalette.ASH_DARK else PixelPalette.ASH_MID
                    y == overhang -> PixelPalette.BASALT_DIRT_DARK
                    else -> when {
                        h < 42 -> PixelPalette.BASALT_DIRT_DARK
                        h < 145 -> PixelPalette.BASALT_DIRT_MID
                        h < 228 -> PixelPalette.BASALT_DIRT_LIGHT
                        else -> PixelPalette.BASALT_DIRT_HIGHLIGHT
                    }
                }
                var c = tint(color, micro)
                if (x == 0) c = tint(c, 10)
                if (x == TEX_SIZE - 1 || y == TEX_SIZE - 1) c = tint(c, -18)
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeObsidianStone(emberVeined: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val rowIdx = y / 8
                val rowY = y % 8
                val stagger = if ((rowIdx and 1) == 1) 8 else 0
                val bx = (x + stagger) % 16
                val blockIdX = (x + stagger) / 16
                val isMortar = (rowY == 0) || (bx == 0)
                val isTopBevel = rowY == 1 && bx > 0
                val isLeftBevel = bx == 1 && rowY > 0
                val isBottomShade = rowY == 7
                val isRightShade = bx == 15

                val stoneVar = (hash2d(x / 2, y / 2, 214 + rowIdx) % 14) - 7
                val blockVar = (hash2d(blockIdX, rowIdx, 319) % 10) - 5

                var c = when {
                    isMortar -> PixelPalette.OBSIDIAN_MORTAR
                    isTopBevel || isLeftBevel -> PixelPalette.OBSIDIAN_STONE_HIGHLIGHT
                    isBottomShade || isRightShade -> PixelPalette.OBSIDIAN_STONE_DARK
                    else -> if (hash2d(x / 2, y / 2, 99) < 95) PixelPalette.OBSIDIAN_STONE_MID else PixelPalette.OBSIDIAN_STONE_LIGHT
                }
                c = tint(c, stoneVar + blockVar)

                if (emberVeined) {
                    val threshold = when {
                        y < 4 -> 60
                        y < 10 -> 130
                        y < 22 -> 195
                        else -> 225
                    }
                    val mh = hash2d(x / 2, y / 2, 419)
                    if (mh > threshold) {
                        c = when {
                            mh > 235 -> PixelPalette.ASH_RIM
                            mh > 205 -> PixelPalette.ASH_BRIGHT
                            mh > 145 -> PixelPalette.ASH_MID
                            else -> PixelPalette.ASH_DARK
                        }
                    }
                }
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeCitadelDirt(seed: Int = 53): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val h = hash2d(x / 2, y / 2, seed)
                val base = when {
                    h < 42 -> PixelPalette.CITADEL_DIRT_DARK
                    h < 145 -> PixelPalette.CITADEL_DIRT_MID
                    h < 228 -> PixelPalette.CITADEL_DIRT_LIGHT
                    else -> PixelPalette.CITADEL_DIRT_HIGHLIGHT
                }
                val micro = (hash2d(x, y, seed + 5) % 13) - 6
                var c = tint(base, micro)
                if (y == 0) c = tint(c, 12)
                if (x == TEX_SIZE - 1 || y == TEX_SIZE - 1) c = tint(c, -18)
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeCitadelGrassFront(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val overhang = 6 + (hash2d(x / 2, 7, 173) % 6)
                val h = hash2d(x / 2, y / 2, 83)
                val micro = (hash2d(x, y, 97) % 11) - 5
                val color = when {
                    y < 2 -> if (h > 150) PixelPalette.CITADEL_GRASS_RIM else PixelPalette.CITADEL_GRASS_BRIGHT
                    y < overhang - 2 -> when {
                        h < 55 -> PixelPalette.CITADEL_GRASS_MID
                        h < 205 -> PixelPalette.CITADEL_GRASS_BRIGHT
                        else -> PixelPalette.CITADEL_GRASS_RIM
                    }
                    y < overhang -> if (h < 95) PixelPalette.CITADEL_GRASS_DARK else PixelPalette.CITADEL_GRASS_MID
                    y == overhang -> PixelPalette.CITADEL_DIRT_DARK
                    else -> when {
                        h < 42 -> PixelPalette.CITADEL_DIRT_DARK
                        h < 145 -> PixelPalette.CITADEL_DIRT_MID
                        h < 228 -> PixelPalette.CITADEL_DIRT_LIGHT
                        else -> PixelPalette.CITADEL_DIRT_HIGHLIGHT
                    }
                }
                var c = tint(color, micro)
                if (x == 0) c = tint(c, 10)
                if (x == TEX_SIZE - 1 || y == TEX_SIZE - 1) c = tint(c, -18)
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeCitadelStone(mossy: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val rowIdx = y / 8
                val rowY = y % 8
                val stagger = if ((rowIdx and 1) == 1) 8 else 0
                val bx = (x + stagger) % 16
                val blockIdX = (x + stagger) / 16
                val isMortar = (rowY == 0) || (bx == 0)
                val isTopBevel = rowY == 1 && bx > 0
                val isLeftBevel = bx == 1 && rowY > 0
                val isBottomShade = rowY == 7
                val isRightShade = bx == 15

                val stoneVar = (hash2d(x / 2, y / 2, 271 + rowIdx) % 14) - 7
                val blockVar = (hash2d(blockIdX, rowIdx, 337) % 10) - 5

                var c = when {
                    isMortar -> PixelPalette.CITADEL_MORTAR
                    isTopBevel || isLeftBevel -> PixelPalette.CITADEL_STONE_HIGHLIGHT
                    isBottomShade || isRightShade -> PixelPalette.CITADEL_STONE_DARK
                    else -> if (hash2d(x / 2, y / 2, 113) < 95) PixelPalette.CITADEL_STONE_MID else PixelPalette.CITADEL_STONE_LIGHT
                }
                c = tint(c, stoneVar + blockVar)

                if (mossy) {
                    val threshold = when {
                        y < 4 -> 55
                        y < 10 -> 130
                        y < 22 -> 195
                        else -> 225
                    }
                    val mh = hash2d(x / 2, y / 2, 463)
                    if (mh > threshold) {
                        c = when {
                            mh > 235 -> PixelPalette.CITADEL_GRASS_RIM
                            mh > 205 -> PixelPalette.CITADEL_GRASS_BRIGHT
                            mh > 145 -> PixelPalette.CITADEL_GRASS_MID
                            else -> PixelPalette.CITADEL_GRASS_DARK
                        }
                    }
                }
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeCrackedStone(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val rowIdx = y / 8
                val rowY = y % 8
                val stagger = if ((rowIdx and 1) == 1) 8 else 0
                val bx = (x + stagger) % 16
                val isMortar = (rowY == 0) || (bx == 0)
                val isBevel = (rowY == 1 || bx == 1) && !isMortar

                // Branching diagonal fracture fissures + subtle ember-burnable core cue
                val mainCrack = abs((x - y) - ((y / 6) % 2) * 2) <= 1
                val branchCrack = (y in 8..24 && abs((x + y) - 31) <= 1) || (x in 14..18 && y in 3..28 && ((x + y) % 5 == 0))
                val isEmberVein = (mainCrack || branchCrack) && ((x + y) % 4 == 0)

                var c = when {
                    isEmberVein -> PixelPalette.CRACKED_FISSURE
                    mainCrack || branchCrack -> PixelPalette.CRACKED_DEEP
                    isMortar -> PixelPalette.CITADEL_MORTAR
                    isBevel -> PixelPalette.CITADEL_STONE_HIGHLIGHT
                    else -> PixelPalette.CITADEL_STONE_MID
                }
                if (!mainCrack && !branchCrack) {
                    val micro = (hash2d(x / 2, y / 2, 521) % 12) - 6
                    c = tint(c, micro)
                }
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeCrate(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val frame = 4
                val inOuterEdge = x == 0 || y == 0 || x == TEX_SIZE - 1 || y == TEX_SIZE - 1
                val inBorder = x < frame || y < frame || x >= TEX_SIZE - frame || y >= TEX_SIZE - frame
                val inInnerRim = x == frame || y == frame || x == TEX_SIZE - 1 - frame || y == TEX_SIZE - 1 - frame

                // Diagonal wooden cross brace inside the crate panel
                val d1 = abs(x - y)
                val d2 = abs(x - (TEX_SIZE - 1 - y))
                val isBrace = (d1 <= 2 || d2 <= 2) && !inBorder

                // Corner iron nails
                val isNail = ((x in 1..2 || x in 29..30) && (y in 1..2 || y in 29..30))

                val plankY = y % 6
                val grain = (hash2d(x / 3, y, 505) % 14) - 7

                var c = when {
                    inOuterEdge -> PixelPalette.OUTLINE
                    isNail -> PixelPalette.STEEL_LIGHT
                    inBorder -> {
                        if (x == 1 || y == 1) PixelPalette.WOOD_HIGHLIGHT
                        else if (x >= TEX_SIZE - 2 || y >= TEX_SIZE - 2) PixelPalette.WOOD_DARK
                        else PixelPalette.WOOD_LIGHT
                    }
                    inInnerRim -> PixelPalette.WOOD_DARK
                    isBrace -> {
                        if (d1 == 0 || d2 == 0) PixelPalette.WOOD_HIGHLIGHT else PixelPalette.WOOD_LIGHT
                    }
                    plankY == 0 -> PixelPalette.WOOD_DARK
                    else -> PixelPalette.WOOD_MID
                }
                if (!inOuterEdge && !isNail) {
                    c = tint(c, grain)
                }
                px[y * TEX_SIZE + x] = c
            }
        }
        return createBitmap(px)
    }

    private fun bakeSpike(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE) { PixelPalette.TRANSPARENT }
        // Dark iron base plate at bottom 4 rows
        for (y in 28 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                px[y * TEX_SIZE + x] = when (y) {
                    28 -> PixelPalette.STONE_HIGHLIGHT
                    29 -> PixelPalette.STONE_MID
                    30 -> PixelPalette.STONE_DARK
                    else -> PixelPalette.OUTLINE
                }
            }
        }
        // Three sharp 3D beveled iron spikes across 32px
        val centers = intArrayOf(5, 16, 27)
        for (cx in centers) {
            for (y in 8 until 28) {
                val progress = (y - 8) / 20f
                val halfW = (progress * 4.5f).toInt().coerceAtLeast(0)
                for (dx in -halfW - 1..halfW + 1) {
                    val x = cx + dx
                    if (x !in 0 until TEX_SIZE) continue
                    val isEdge = abs(dx) == halfW + 1 || y == 8
                    px[y * TEX_SIZE + x] = when {
                        isEdge -> PixelPalette.OUTLINE
                        dx < 0 -> PixelPalette.STEEL_BRIGHT
                        dx == 0 -> PixelPalette.STEEL_LIGHT
                        dx <= halfW - 1 -> PixelPalette.STEEL_MID
                        else -> PixelPalette.STEEL_DARK
                    }
                }
            }
        }
        return createBitmap(px)
    }

    private fun bakeBrazier(lit: Boolean, frame: Int): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE) { PixelPalette.TRANSPARENT }
        // Heavy carved stone/iron pedestal & bowl (y=15..31)
        for (y in 15 until TEX_SIZE) {
            val halfW = when {
                y == 15 -> 12
                y in 16..18 -> 11
                y in 19..21 -> 9
                y in 22..27 -> 5
                y in 28..29 -> 8
                else -> 10
            }
            val cx = 16
            for (dx in -halfW..halfW) {
                val x = cx + dx
                val edge = abs(dx) == halfW || y == 15 || y == TEX_SIZE - 1
                px[y * TEX_SIZE + x] = when {
                    edge -> PixelPalette.OUTLINE
                    y == 16 || dx < -halfW + 2 -> PixelPalette.STEEL_LIGHT
                    dx > halfW - 3 -> PixelPalette.STEEL_DARK
                    else -> PixelPalette.STONE_MID
                }
            }
        }
        // Coal bed
        for (x in 7..25) {
            px[15 * TEX_SIZE + x] = if (lit) PixelPalette.FIRE_RED else PixelPalette.STONE_DARK
            px[14 * TEX_SIZE + x] = if (lit) PixelPalette.FIRE_ORANGE else PixelPalette.OUTLINE
        }
        if (lit) {
            val shift = if (frame == 0) -1 else 1
            for (y in 2..14) {
                val t = (14 - y) / 12f
                val halfW = ((1f - t * 0.72f) * 8f).toInt().coerceAtLeast(1)
                val cx = 16 + (if (y < 9) shift else 0)
                for (dx in -halfW..halfW) {
                    val x = cx + dx
                    if (x !in 0 until TEX_SIZE) continue
                    val dist = abs(dx).toFloat() / halfW.coerceAtLeast(1)
                    px[y * TEX_SIZE + x] = when {
                        dist < 0.3f && y > 6 -> PixelPalette.FIRE_WHITE
                        dist < 0.58f && y > 4 -> PixelPalette.FIRE_YELLOW
                        dist < 0.85f -> PixelPalette.FIRE_ORANGE
                        else -> PixelPalette.FIRE_RED
                    }
                }
            }
        }
        return createBitmap(px)
    }

    private fun bakeGem(sparkle: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE) { PixelPalette.TRANSPARENT }
        val cx = 15.5f
        val cy = 15.5f
        val rimShadow = 0xFF8C5600.toInt()
        val coinGold = 0xFFFFD54F.toInt()
        val innerRing = 0xFFFFF3B0.toInt()
        val emblemBar = 0xFFB36B00.toInt()
        val deepGold = 0xFFE6A712.toInt()

        for (y in 2 until TEX_SIZE - 2) {
            for (x in 2 until TEX_SIZE - 2) {
                val dx = x - cx
                val dy = y - cy
                val r = kotlin.math.sqrt(dx * dx + dy * dy)
                val rShadow = kotlin.math.sqrt(dx * dx + (dy - 1.4f) * (dy - 1.4f))
                if (r <= 12.2f) {
                    val isEdge = r > 10.9f
                    val isInnerRing = r in 7.1f..8.7f
                    val isCenterBar = kotlin.math.abs(dx) <= 1.7f && kotlin.math.abs(dy) <= 5.2f
                    px[y * TEX_SIZE + x] = when {
                        isEdge -> PixelPalette.OUTLINE
                        isCenterBar -> emblemBar
                        isInnerRing -> if (dx < 0f || dy < 0f) innerRing else deepGold
                        dy > 7.5f && r > 8.7f -> rimShadow
                        else -> coinGold
                    }
                } else if (rShadow <= 12.2f) {
                    px[y * TEX_SIZE + x] = if (rShadow > 11.1f) PixelPalette.OUTLINE else rimShadow
                }
            }
        }
        if (sparkle) {
            for (d in -1..1) {
                px[7 * TEX_SIZE + (10 + d)] = PixelPalette.GEM_WHITE
                px[(7 + d) * TEX_SIZE + 10] = PixelPalette.GEM_WHITE
            }
        }
        return createBitmap(px)
    }

    private fun bakeCheckpoint(active: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE) { PixelPalette.TRANSPARENT }
        // Silver Gate archway sprite
        for (y in 2 until TEX_SIZE) {
            for (x in 2..29) {
                val isBase = y >= 28 && (x in 2..9 || x in 22..29)
                val isArch = y in 2..8 && x in 3..28
                val isPillar = y in 9..27 && (x in 4..8 || x in 23..27)
                val isPortal = active && y in 9..30 && x in 9..22
                when {
                    isBase -> {
                        val edge = y == 28 || y == 31 || x == 2 || x == 9 || x == 22 || x == 29
                        px[y * TEX_SIZE + x] = if (edge) PixelPalette.OUTLINE else PixelPalette.STEEL_MID
                    }
                    isArch -> {
                        val edge = y == 2 || y == 8 || x == 3 || x == 28
                        val isCrest = x in 13..18 && y in 3..6
                        px[y * TEX_SIZE + x] = when {
                            isCrest -> if (active) PixelPalette.SHRINE_GLOW else PixelPalette.STEEL_DARK
                            edge -> PixelPalette.OUTLINE
                            y <= 4 -> PixelPalette.STEEL_BRIGHT
                            else -> PixelPalette.STEEL_LIGHT
                        }
                    }
                    isPillar -> {
                        val edge = x == 4 || x == 8 || x == 23 || x == 27
                        px[y * TEX_SIZE + x] = if (edge) PixelPalette.OUTLINE
                        else if (x == 5 || x == 24) PixelPalette.STEEL_BRIGHT
                        else PixelPalette.STEEL_MID
                    }
                    isPortal -> {
                        px[y * TEX_SIZE + x] = if ((x + y) % 3 == 0) 0x8840E8FF.toInt() else 0x4440E8FF
                    }
                }
            }
        }
        return createBitmap(px)
    }

    private fun bakeGoalShrine(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE) { PixelPalette.TRANSPARENT }
        // Golden Gate grand archway
        for (y in 1 until TEX_SIZE) {
            for (x in 1..30) {
                val isBase = y >= 27 && (x in 1..10 || x in 21..30)
                val isTopCrown = y in 1..8 && x in 2..29
                val isPillar = y in 9..26 && (x in 3..9 || x in 22..28)
                val isPortal = y in 9..30 && x in 10..21
                when {
                    isBase -> {
                        val edge = y == 27 || y == 31 || x == 1 || x == 10 || x == 21 || x == 30
                        px[y * TEX_SIZE + x] = if (edge) PixelPalette.OUTLINE else PixelPalette.DRAGON_GOLD_DARK
                    }
                    isTopCrown -> {
                        val edge = y == 1 || y == 8 || x == 2 || x == 29
                        val isCrest = x in 13..18 && y in 2..6
                        px[y * TEX_SIZE + x] = when {
                            isCrest -> PixelPalette.SHRINE_GLOW
                            edge -> PixelPalette.OUTLINE
                            y <= 3 -> PixelPalette.DRAGON_GOLD_HIGHLIGHT
                            else -> PixelPalette.DRAGON_GOLD_LIGHT
                        }
                    }
                    isPillar -> {
                        val edge = x == 3 || x == 9 || x == 22 || x == 28
                        px[y * TEX_SIZE + x] = if (edge) PixelPalette.OUTLINE
                        else if (x in 4..5 || x in 23..24) PixelPalette.DRAGON_GOLD_HIGHLIGHT
                        else PixelPalette.DRAGON_GOLD_LIGHT
                    }
                    isPortal -> {
                        px[y * TEX_SIZE + x] = if (x in 14..17) 0xAAFFF8A6.toInt() else 0x6640E8FF
                    }
                }
            }
        }
        return createBitmap(px)
    }

    private fun bakeAbyssTurfFront(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val hangDepth = 7 + (hash2d(x / 2, 0, 811) % 4)
                val isOverhang = y <= hangDepth
                val noise = (hash2d(x / 2, y / 2, 823) % 14) - 7
                val base = when {
                    y == 0 -> PixelPalette.ABYSS_TURF_RIM
                    y in 1..2 -> PixelPalette.ABYSS_TURF_BRIGHT
                    isOverhang && y == hangDepth -> PixelPalette.ABYSS_TURF_DARK
                    isOverhang -> PixelPalette.ABYSS_TURF_MID
                    y < 14 -> PixelPalette.ABYSS_DIRT_HIGHLIGHT
                    y < 24 -> PixelPalette.ABYSS_DIRT_LIGHT
                    else -> PixelPalette.ABYSS_DIRT_MID
                }
                px[y * TEX_SIZE + x] = tint(base, noise)
            }
        }
        return createBitmap(px)
    }

    private fun bakeAbyssDirt(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = hash2d(x / 2, y / 2, 839)
                val base = when {
                    n % 11 == 0 -> PixelPalette.ABYSS_DIRT_HIGHLIGHT
                    n % 7 == 0 -> PixelPalette.ABYSS_DIRT_DARK
                    (x + y) % 5 == 0 -> PixelPalette.ABYSS_DIRT_MID
                    else -> PixelPalette.ABYSS_DIRT_LIGHT
                }
                px[y * TEX_SIZE + x] = tint(base, (n % 12) - 6)
            }
        }
        return createBitmap(px)
    }

    private fun bakeAbyssStone(crimsonVeined: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val rowIdx = y / 8
                val rowY = y % 8
                val stagger = if ((rowIdx and 1) == 1) 8 else 0
                val bx = (x + stagger) % 16
                val isMortar = rowY == 0 || bx == 0
                val isBevel = (rowY == 1 || bx == 1) && !isMortar
                val isDarkEdge = (rowY == 7 || bx == 15) && !isMortar
                val vein = crimsonVeined && (abs(x - y) <= 1 && (x + y) % 3 == 0)
                val base = when {
                    vein -> PixelPalette.ABYSS_VEIN_CRIMSON
                    isMortar -> PixelPalette.ABYSS_MORTAR
                    isBevel -> PixelPalette.ABYSS_STONE_HIGHLIGHT
                    isDarkEdge -> PixelPalette.ABYSS_STONE_DARK
                    else -> PixelPalette.ABYSS_STONE_MID
                }
                val micro = if (vein) 0 else (hash2d(x / 2, y / 2, 857) % 12) - 6
                px[y * TEX_SIZE + x] = tint(base, micro)
            }
        }
        return createBitmap(px)
    }

    private fun bakeCrucibleTurfFront(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val hangDepth = 7 + (hash2d(x / 2, 0, 911) % 4)
                val isOverhang = y <= hangDepth
                val noise = (hash2d(x / 2, y / 2, 929) % 14) - 7
                val base = when {
                    y == 0 -> PixelPalette.CRUCIBLE_TURF_RIM
                    y in 1..2 -> PixelPalette.CRUCIBLE_TURF_BRIGHT
                    isOverhang && y == hangDepth -> PixelPalette.CRUCIBLE_TURF_DARK
                    isOverhang -> PixelPalette.CRUCIBLE_TURF_MID
                    y < 14 -> PixelPalette.CRUCIBLE_DIRT_HIGHLIGHT
                    y < 24 -> PixelPalette.CRUCIBLE_DIRT_LIGHT
                    else -> PixelPalette.CRUCIBLE_DIRT_MID
                }
                px[y * TEX_SIZE + x] = tint(base, noise)
            }
        }
        return createBitmap(px)
    }

    private fun bakeCrucibleDirt(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = hash2d(x / 2, y / 2, 947)
                val base = when {
                    n % 11 == 0 -> PixelPalette.CRUCIBLE_DIRT_HIGHLIGHT
                    n % 7 == 0 -> PixelPalette.CRUCIBLE_DIRT_DARK
                    (x + y) % 5 == 0 -> PixelPalette.CRUCIBLE_DIRT_MID
                    else -> PixelPalette.CRUCIBLE_DIRT_LIGHT
                }
                px[y * TEX_SIZE + x] = tint(base, (n % 12) - 6)
            }
        }
        return createBitmap(px)
    }

    private fun bakeCrucibleStone(emberVeined: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val rowIdx = y / 8
                val rowY = y % 8
                val stagger = if ((rowIdx and 1) == 1) 8 else 0
                val bx = (x + stagger) % 16
                val isMortar = rowY == 0 || bx == 0
                val isBevel = (rowY == 1 || bx == 1) && !isMortar
                val isDarkEdge = (rowY == 7 || bx == 15) && !isMortar
                val vein = emberVeined && ((abs(x - y) <= 1 && (x + y) % 3 == 0) || (y in 12..14 && x in 4..10 && (x % 2 == 0)))
                val base = when {
                    vein -> PixelPalette.CRUCIBLE_EMBER_VEIN
                    isMortar -> PixelPalette.CRUCIBLE_MORTAR
                    isBevel -> PixelPalette.CRUCIBLE_STONE_HIGHLIGHT
                    isDarkEdge -> PixelPalette.CRUCIBLE_STONE_DARK
                    else -> PixelPalette.CRUCIBLE_STONE_MID
                }
                val micro = if (vein) 0 else (hash2d(x / 2, y / 2, 967) % 12) - 6
                px[y * TEX_SIZE + x] = tint(base, micro)
            }
        }
        return createBitmap(px)
    }

    const val WARMUP_STEP_COUNT = 10

    fun warmUpStep(stepIndex: Int) {
        runSafeTextureWarmup {
            when (stepIndex) {
                0 -> {
                    grassTop
                    dirt
                    stone
                }
                1 -> {
                    mossStone
                    crate
                    spike
                }
                2 -> {
                    obsidianGrassTop
                    obsidianDirt
                    obsidianStone
                }
                3 -> {
                    obsidianEmberStone
                    brazierOff
                    brazierOn1
                }
                4 -> {
                    citadelGrassTop
                    citadelDirt
                    citadelStone
                }
                5 -> {
                    citadelMossStone
                    crackedStone
                }
                6 -> {
                    abyssGrassTop
                    abyssDirt
                    abyssStone
                }
                7 -> {
                    abyssVeinStone
                    brazierOn2
                    gem1
                }
                8 -> {
                    gem2
                    checkpointOff
                    checkpointOn
                    goalShrine
                }
                9 -> {
                    crucibleGrassTop
                    crucibleDirt
                    crucibleStone
                    crucibleEmberStone
                }
            }
        }
    }

    fun warmUpBiome(biome: LevelBiome) {
        runSafeTextureWarmup {
            when (biome) {
                LevelBiome.EMERALD_FOOTHILLS -> {
                    grassTop; dirt; stone; mossStone
                }
                LevelBiome.OBSIDIAN_CRAGS -> {
                    obsidianGrassTop; obsidianDirt; obsidianStone; obsidianEmberStone
                }
                LevelBiome.FORSAKEN_CITADEL -> {
                    citadelGrassTop; citadelDirt; citadelStone; citadelMossStone
                }
                LevelBiome.SHATTERED_ABYSS -> {
                    abyssGrassTop; abyssDirt; abyssStone; abyssVeinStone
                }
                LevelBiome.CINDERHEART_CRUCIBLE -> {
                    crucibleGrassTop; crucibleDirt; crucibleStone; crucibleEmberStone
                }
            }
            crackedStone; crate; spike; brazierOff; brazierOn1; brazierOn2; gem1; gem2; checkpointOff; checkpointOn; goalShrine
        }
    }

    private inline fun runSafeTextureWarmup(block: () -> Unit) {
        try {
            block()
        } catch (err: RuntimeException) {
            // Allow bare JVM unit tests (without Robolectric) to execute loading flows cleanly
            // while still rethrowing genuine unexpected runtime errors on Android.
            if (err.message?.contains("not mocked") != true) {
                throw err
            }
        }
    }
}
