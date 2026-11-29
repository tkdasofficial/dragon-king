package com.dragonking.android.graphics

import android.graphics.Bitmap
import android.graphics.Color
import com.dragonking.android.core.TileType
import kotlin.math.abs

/**
 * Deterministic high-detail 32x32 Minecraft-style procedural block textures and 2.5D face palettes.
 * Cached lazily with zero per-frame allocations.
 */
object MinecraftBlockTextures {
    const val TEX_SIZE = 32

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
        TileType.GOAL to BlockFaceColors(
            topLit = 0xFFFFE564.toInt(),
            topDetail = 0xFFE6A712.toInt(),
            sideShade = 0xFF9C6005.toInt(),
            sideDeep = 0xFF5E3702.toInt()
        )
    )

    fun faceColorsFor(type: TileType): BlockFaceColors? = paletteMap[type]

    val grassTop: Bitmap by lazy { bakeGrassFront() }
    val dirt: Bitmap by lazy { bakeDirt() }
    val stone: Bitmap by lazy { bakeStone(mossy = false) }
    val mossStone: Bitmap by lazy { bakeStone(mossy = true) }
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
        val cy = 12.5f
        for (y in 2..23) {
            for (x in 5..26) {
                val dx = abs(x - cx)
                val dy = abs(y - cy)
                val dist = dx * 0.92f + dy * 1.02f
                if (dist <= 10.6f) {
                    val isBorder = dist > 9.3f
                    val isInnerFacet = dx < 4.5f && dy < 4.5f
                    val isHighlight = (x < cx && y < cy && dist < 8.5f)
                    px[y * TEX_SIZE + x] = when {
                        isBorder -> PixelPalette.OUTLINE
                        isInnerFacet && x < cx && y < cy -> PixelPalette.GEM_WHITE
                        isInnerFacet -> PixelPalette.GEM_LIGHT
                        isHighlight -> PixelPalette.GEM_LIGHT
                        x > cx && y > cy -> PixelPalette.GEM_DARK
                        else -> PixelPalette.GEM_MID
                    }
                }
            }
        }
        if (sparkle) {
            // Crisp specular cross glints above & right
            for (d in -2..2) {
                px[2 * TEX_SIZE + (16 + d)] = PixelPalette.GEM_WHITE
                px[(2 + d).coerceAtLeast(0) * TEX_SIZE + 16] = PixelPalette.GEM_WHITE
            }
        }
        return createBitmap(px)
    }

    private fun bakeCheckpoint(active: Boolean): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE) { PixelPalette.TRANSPARENT }
        // Plinth
        for (y in 27 until TEX_SIZE) {
            for (x in 7..19) {
                val edge = x == 7 || x == 19 || y == 27 || y == TEX_SIZE - 1
                px[y * TEX_SIZE + x] = if (edge) PixelPalette.OUTLINE
                else if (y == 28) PixelPalette.STONE_HIGHLIGHT
                else PixelPalette.STONE_MID
            }
        }
        // Iron pole
        for (y in 3..26) {
            px[y * TEX_SIZE + 12] = PixelPalette.OUTLINE
            px[y * TEX_SIZE + 13] = PixelPalette.STEEL_BRIGHT
            px[y * TEX_SIZE + 14] = PixelPalette.STEEL_MID
            px[y * TEX_SIZE + 15] = PixelPalette.OUTLINE
        }
        // Finial
        for (y in 1..3) {
            for (x in 12..15) {
                px[y * TEX_SIZE + x] = if (active) PixelPalette.DRAGON_GOLD_LIGHT else PixelPalette.STEEL_LIGHT
            }
        }
        // Banner
        for (y in 4..13) {
            val endX = 28 - (y - 4) / 3
            for (x in 15..endX) {
                val edge = y == 4 || y == 13 || x == endX
                px[y * TEX_SIZE + x] = when {
                    edge -> PixelPalette.OUTLINE
                    active -> if (y in 7..10) PixelPalette.DRAGON_GOLD_LIGHT else PixelPalette.DRAGON_SCALE_MID
                    else -> if (y in 7..10) PixelPalette.STONE_LIGHT else PixelPalette.STONE_MID
                }
            }
        }
        return createBitmap(px)
    }

    private fun bakeGoalShrine(): Bitmap {
        val px = IntArray(TEX_SIZE * TEX_SIZE) { PixelPalette.TRANSPARENT }
        // Golden carved altar roof & stone pillars with glowing cyan core
        for (y in 1 until TEX_SIZE) {
            for (x in 2..29) {
                val isBase = y >= 26
                val isTopCrown = y in 1..7 && x in 4..27
                val isPillar = y in 8..25 && (x in 5..9 || x in 22..26)
                val isCrystal = y in 9..20 && x in 10..21
                when {
                    isBase -> {
                        val edge = y == 26 || y == 31 || x == 2 || x == 29
                        px[y * TEX_SIZE + x] = if (edge) PixelPalette.OUTLINE
                        else if (y == 27) PixelPalette.STONE_HIGHLIGHT
                        else PixelPalette.STONE_MID
                    }
                    isTopCrown -> {
                        val edge = y == 1 || y == 7 || x == 4 || x == 27
                        px[y * TEX_SIZE + x] = when {
                            edge -> PixelPalette.OUTLINE
                            y <= 3 -> PixelPalette.DRAGON_GOLD_HIGHLIGHT
                            else -> PixelPalette.DRAGON_GOLD_LIGHT
                        }
                    }
                    isPillar -> {
                        val edge = x == 5 || x == 9 || x == 22 || x == 26
                        px[y * TEX_SIZE + x] = if (edge) PixelPalette.OUTLINE
                        else if (x == 6 || x == 23) PixelPalette.STONE_HIGHLIGHT
                        else PixelPalette.STONE_MID
                    }
                    isCrystal -> {
                        val edge = y == 9 || y == 20 || x == 10 || x == 21
                        px[y * TEX_SIZE + x] = when {
                            edge -> PixelPalette.OUTLINE
                            x in 13..17 && y in 12..16 -> PixelPalette.GEM_WHITE
                            else -> PixelPalette.SHRINE_GLOW
                        }
                    }
                }
            }
        }
        return createBitmap(px)
    }
}
