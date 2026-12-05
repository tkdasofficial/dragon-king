package com.dragonking.android.world.level1

import com.dragonking.android.core.world3d.BlockMaterial3D
import com.dragonking.android.core.world3d.RenderLodTier
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic procedural 3D scenery, open valley slopes, vegetation, rock formations,
 * canyon gorge floors, and distant snow-capped mountain vistas for Level 1 (Emerald Foothills).
 *
 * All non-playable hillside/vista/detail props use [decorativeOnly = true] so physics collision
 * stays fast and edges remain naturally unprotected for 3D gravity falling & respawn.
 */
internal object EmeraldFoothillsSceneryBuilder {

    fun appendOpenValleyScenery(acc: EmeraldWorldAccumulator) {
        buildDistantValleyAndMountainVista(acc)
        buildSection1CampValley(acc)
        buildSection2ForestValley(acc)
        buildSection3CanyonGorge(acc)
        buildSection4RuinsOvergrowth(acc)
        buildSection6MountainPeaks(acc)
    }

    private fun hash01(seed: Int): Float {
        var h = seed * 747796405 + 2891336453.toInt()
        h = ((h ushr ((h ushr 28) + 4)) xor h) * 277803737
        h = (h ushr 22) xor h
        return ((h ushr 1) and 0x7FFF) / 32767f
    }

    /**
     * Coarse 250m Vista LOD geometry (`RenderLodTier.DISTANT_VISTA`) rendered outdoors only:
     * deep valley floor, winding river, forested foothill ridges, and snow-capped distant mountains.
     */
    private fun buildDistantValleyAndMountainVista(acc: EmeraldWorldAccumulator) {
        // 1. Deep Emerald Valley Basin Floor & Winding River Strips (outdoors z=-180..1490 and 2055..2780)
        for (zStart in -180..2740 step 120) {
            val zEnd = (zStart + 120).toFloat()
            val zs = zStart.toFloat()
            val zMid = (zs + zEnd) * 0.5f

            // Preserve pure enclosed Section 5 Underground Temple (1500..2050m)
            if (zMid in 1505f..2045f) continue

            // Deep valley bed far below pitY=-18f so players falling off cliffs plunge visibly into the valley
            acc.vistaBox(-360f, -34f, zs, -26f, -24.5f, zEnd, BlockMaterial3D.VALLEY_FLOOR)
            acc.vistaBox(26f, -34f, zs, 360f, -24.5f, zEnd, BlockMaterial3D.VALLEY_FLOOR)

            // Under Broken Bridge & Mountain slopes, span valley floor across the center too
            if (zMid in 680f..1050f || zMid in 2060f..2780f) {
                acc.vistaBox(-28f, -34f, zs, 28f, -25.0f, zEnd, BlockMaterial3D.VALLEY_FLOOR)
            }

            // Winding river in left & right valleys (shifts beneath Broken Mountain Bridge gorge)
            val riverShiftL = -82f + sin(zMid * 0.0085f) * 18f
            val riverShiftR = 82f + cos(zMid * 0.0075f) * 18f
            acc.vistaBox(riverShiftL - 10f, -24.6f, zs, riverShiftL + 10f, -23.7f, zEnd, BlockMaterial3D.WATER_STREAM)
            acc.vistaBox(riverShiftR - 10f, -24.6f, zs, riverShiftR + 10f, -23.7f, zEnd, BlockMaterial3D.WATER_STREAM)

            if (zMid in 715f..1015f) {
                val gorgeRiverX = sin(zMid * 0.025f) * 8f
                acc.vistaBox(gorgeRiverX - 9f, -25.1f, zs, gorgeRiverX + 9f, -24.0f, zEnd, BlockMaterial3D.WATER_STREAM)
            }
        }

        // 2. Mid-Distance Forested Foothill Ridges (both left and right sides)
        for (i in 0 until 28) {
            val zMid = -120f + i * 105f
            if (zMid in 1495f..2055f) continue

            val leftSeed = i * 31 + 17
            val rightSeed = i * 37 + 53
            val lSpread = 98f + hash01(leftSeed) * 28f
            val rSpread = 98f + hash01(rightSeed) * 28f
            val lHeight = 6f + hash01(leftSeed + 1) * 22f + (if (zMid > 1950f) 14f else 0f)
            val rHeight = 6f + hash01(rightSeed + 1) * 22f + (if (zMid > 1950f) 14f else 0f)

            acc.vistaBox(-lSpread - 48f, -25f, zMid - 64f, -lSpread + 24f, lHeight, zMid + 64f, BlockMaterial3D.DISTANT_FOREST_HILLS)
            acc.vistaBox(-lSpread - 32f, lHeight, zMid - 40f, -lSpread + 10f, lHeight + 7.5f, zMid + 40f, BlockMaterial3D.PINE_DARK)

            acc.vistaBox(rSpread - 24f, -25f, zMid - 64f, rSpread + 48f, rHeight, zMid + 64f, BlockMaterial3D.DISTANT_FOREST_HILLS)
            acc.vistaBox(rSpread - 10f, rHeight, zMid - 40f, rSpread + 32f, rHeight + 7.5f, zMid + 40f, BlockMaterial3D.PINE_DARK)
        }

        // 3. Towering Distant Snow-Capped Mountain Ranges (both sides + rear & summit horizon)
        for (i in 0 until 20) {
            val zMid = -160f + i * 150f
            val lSeed = i * 59 + 11
            val rSeed = i * 67 + 29

            val lx = -195f - hash01(lSeed) * 75f
            val lPeakH = 54f + hash01(lSeed + 2) * 58f + (if (zMid > 1800f) 24f else 0f)
            addVistaPeak(acc, lx, zMid, 62f, lPeakH)

            val rx = 195f + hash01(rSeed) * 75f
            val rPeakH = 54f + hash01(rSeed + 2) * 58f + (if (zMid > 1800f) 24f else 0f)
            addVistaPeak(acc, rx, zMid, 62f, rPeakH)
        }

        // Horizon peaks behind Starting Camp (z < -70) & behind Final Summit (z > 2565)
        addVistaPeak(acc, -110f, -135f, 58f, 64f)
        addVistaPeak(acc, 0f, -155f, 68f, 76f)
        addVistaPeak(acc, 115f, -130f, 58f, 62f)

        addVistaPeak(acc, -125f, 2665f, 66f, 112f)
        addVistaPeak(acc, 0f, 2710f, 78f, 134f)
        addVistaPeak(acc, 130f, 2660f, 66f, 116f)
    }

    private fun addVistaPeak(
        acc: EmeraldWorldAccumulator,
        cx: Float,
        cz: Float,
        baseRadius: Float,
        peakTopY: Float
    ) {
        val baseBot = -26f
        val midY = peakTopY * 0.54f
        val upperY = peakTopY * 0.82f
        acc.vistaBox(
            cx - baseRadius, baseBot, cz - baseRadius,
            cx + baseRadius, midY, cz + baseRadius,
            BlockMaterial3D.DISTANT_MOUNTAIN
        )
        acc.vistaBox(
            cx - baseRadius * 0.62f, midY, cz - baseRadius * 0.62f,
            cx + baseRadius * 0.62f, upperY, cz + baseRadius * 0.62f,
            BlockMaterial3D.CLIFF_ROCK
        )
        if (peakTopY >= 60f) {
            acc.vistaBox(
                cx - baseRadius * 0.32f, upperY, cz - baseRadius * 0.32f,
                cx + baseRadius * 0.32f, peakTopY, cz + baseRadius * 0.32f,
                BlockMaterial3D.SNOW_CAP
            )
        }
    }

    /**
     * Section 1 (Starting Camp -30..200m): gentle sloped meadows behind camp, forest slopes,
     * rocky bluffs, varied trees, bushes, grass tufts & wildflowers on both sides.
     * Upper trail right side opens into a scenic cliff edge overlooking the pine valley.
     */
    private fun buildSection1CampValley(acc: EmeraldWorldAccumulator) {
        // Gentle rising hillside behind camp instead of a flat stone wall (z=-54..-22m)
        acc.ramp(-34f, 34f, -46f, -22f, 8.5f, 0f, -10f, BlockMaterial3D.GRASS_MEADOW, decorativeOnly = true)
        acc.box(-50f, -10f, -72f, 50f, 8.5f, -46f, BlockMaterial3D.GRASS_DARK, occludesCamera = false, decorativeOnly = true)
        acc.pineTree(-20f, 5.5f, -38f, 1.3f, decorativeOnly = true)
        acc.oakTree(0f, 8.5f, -52f, 1.4f, decorativeOnly = true)
        acc.pineTree(22f, 5.5f, -38f, 1.25f, decorativeOnly = true)
        acc.rockFormation(-12f, 1.2f, -26f, 1.2f, mossy = true, decorativeOnly = true)
        acc.rockFormation(14f, 1.2f, -26f, 1.1f, mossy = true, decorativeOnly = true)

        // Safe Camp clearing outer grassy banks & terraced valley slopes (z=-22..95m)
        acc.box(-48f, -10f, -22f, -24f, -1.2f, 95f, BlockMaterial3D.GRASS_MEADOW, occludesCamera = false, decorativeOnly = true)
        acc.box(24f, -10f, -22f, 48f, -1.2f, 95f, BlockMaterial3D.GRASS_MEADOW, occludesCamera = false, decorativeOnly = true)
        acc.box(-68f, -18f, -22f, -48f, -6.5f, 95f, BlockMaterial3D.GRASS_DARK, occludesCamera = false, decorativeOnly = true)
        acc.box(48f, -18f, -22f, 68f, -6.5f, 95f, BlockMaterial3D.GRASS_DARK, occludesCamera = false, decorativeOnly = true)

        // Camp perimeter trees, bushes, boulders & flowers (both sides of -22..95m)
        for (i in 0 until 7) {
            val z = -12f + i * 15f
            val hL = 1.0f + hash01(i * 13 + 3) * 0.4f
            val hR = 1.0f + hash01(i * 19 + 7) * 0.4f
            acc.tree(-28f - (i % 2) * 8f, -1.2f, z, hL, decorativeOnly = true)
            acc.tree(28f + (i % 2) * 8f, -1.2f, z + 4f, hR, decorativeOnly = true)
            acc.bush(-22.2f, 0f, z + 3f, 0.9f)
            acc.bush(22.2f, 0f, z + 6f, 0.95f)
            acc.grassAndFlowers(-19.5f, 0f, z, i * 3 + 1)
            acc.grassAndFlowers(19.5f, 0f, z + 5f, i * 5 + 2)
            if (i % 2 == 0) {
                acc.rockFormation(-36f, -1.2f, z + 7f, 1.35f, mossy = true, decorativeOnly = true)
                acc.rockFormation(36f, -1.2f, z + 2f, 1.25f, mossy = false, decorativeOnly = true)
            }
        }

        // Upper trail (115..200m, y=2.5): left stepped mossy hillside + open right valley cliff drop
        acc.box(-46f, -10f, 115f, -18f, 3.6f, 200f, BlockMaterial3D.GRASS_MEADOW, occludesCamera = false, decorativeOnly = true)
        acc.box(-68f, -14f, 115f, -46f, 6.2f, 200f, BlockMaterial3D.MOSS_STONE, occludesCamera = false, decorativeOnly = true)
        // Lower ledges well below y=2.5 on right so dragon can fall off unprotected right edge cleanly
        acc.box(32f, -20f, 115f, 64f, -8.5f, 200f, BlockMaterial3D.CLIFF_ROCK, occludesCamera = false, decorativeOnly = true)

        for (i in 0 until 5) {
            val z = 122f + i * 16f
            acc.tree(-25f - (i % 2) * 7f, 3.6f, z, 1.15f + (i % 2) * 0.25f, decorativeOnly = true)
            acc.tree(-52f, 6.2f, z + 6f, 1.35f, decorativeOnly = true)
            acc.pineTree(42f + (i % 2) * 9f, -8.5f, z + 4f, 1.35f, decorativeOnly = true)
            acc.bush(-19.5f, 3.6f, z + 5f, 1.0f)
            acc.grassAndFlowers(-16.2f, 2.5f, z, 100 + i)
            acc.grassAndFlowers(16.2f, 2.5f, z + 4f, 120 + i)
        }
    }

    /**
     * Section 2 (Deep Forest 200..700m): lush terraced forest hills, boulders, varied conifers/oaks,
     * ferns, wildflowers, and natural cliff drop-offs along the winding forest ridge.
     * Avoids overlapping Secret #1 Glade (x=26..74, z=460..545).
     */
    private fun buildSection2ForestValley(acc: EmeraldWorldAccumulator) {
        // West Deep Forest terraced hillsides & deep valley rim (z=200..700m)
        for (seg in 0 until 10) {
            val zs = 200f + seg * 50f
            val ze = zs + 50f
            val jitter = (hash01(seg * 23 + 9) - 0.5f) * 3.5f

            if (zs < 470f) {
                // Flanking main clearing (-26..26) with rolling grassy banks stepping up & then down into valley
                val moundTopY = 5.6f + hash01(seg * 17) * 2.6f
                acc.box(-46f, -10f, zs, -26f, moundTopY, ze, BlockMaterial3D.GRASS_MEADOW, occludesCamera = false, decorativeOnly = true)
                acc.box(-76f, -18f, zs, -46f, -4.5f + jitter, ze, BlockMaterial3D.GRASS_DARK, occludesCamera = false, decorativeOnly = true)

                acc.box(26f, -10f, zs, 46f, moundTopY + 0.5f, ze, BlockMaterial3D.GRASS_MEADOW, occludesCamera = false, decorativeOnly = true)
                acc.box(46f, -18f, zs, 76f, -4.5f - jitter, ze, BlockMaterial3D.GRASS_DARK, occludesCamera = false, decorativeOnly = true)

                acc.tree(-32f - (seg % 2) * 6f, moundTopY, zs + 12f, 1.15f + hash01(seg + 1) * 0.35f, decorativeOnly = true)
                acc.tree(-36f, moundTopY, zs + 36f, 1.30f, decorativeOnly = true)
                acc.pineTree(-56f, -4.5f + jitter, zs + 24f, 1.45f, decorativeOnly = true)

                acc.tree(32f + (seg % 2) * 6f, moundTopY + 0.5f, zs + 16f, 1.2f + hash01(seg + 2) * 0.35f, decorativeOnly = true)
                acc.pineTree(56f, -4.5f - jitter, zs + 30f, 1.45f, decorativeOnly = true)

                acc.rockFormation(-28.5f, moundTopY, zs + 26f, 1.15f, mossy = true, decorativeOnly = true)
                acc.rockFormation(28.5f, moundTopY + 0.5f, zs + 38f, 1.1f, mossy = true, decorativeOnly = true)
                acc.bush(-24.2f, 5.0f, zs + 10f, 1.0f)
                acc.bush(24.2f, 5.0f, zs + 22f, 1.0f)
                acc.grassAndFlowers(-22f, 5.0f, zs + 18f, 200 + seg)
                acc.grassAndFlowers(22f, 5.0f, zs + 34f, 230 + seg)
            } else {
                // Narrow ridge (470..700m): leave unprotected cliff drop-offs immediately beside (-14..14)
                // Terraced lower forest shelves far below (y = -8..-12m) so both sides show deep woods & valley!
                acc.box(-78f, -20f, zs, -26f, -7.5f + jitter, ze, BlockMaterial3D.GRASS_DARK, occludesCamera = false, decorativeOnly = true)
                acc.pineTree(-36f, -7.5f + jitter, zs + 14f, 1.35f, decorativeOnly = true)
                acc.oakTree(-54f, -7.5f + jitter, zs + 32f, 1.45f, decorativeOnly = true)
                acc.rockFormation(-42f, -7.5f + jitter, zs + 25f, 1.4f, mossy = true, decorativeOnly = true)

                // Keep Secret Glade region (z in 460..550, x in 20..76) completely clear
                if (zs >= 550f) {
                    acc.box(26f, -20f, zs, 78f, -7.5f - jitter, ze, BlockMaterial3D.GRASS_DARK, occludesCamera = false, decorativeOnly = true)
                    acc.pineTree(36f, -7.5f - jitter, zs + 18f, 1.35f, decorativeOnly = true)
                    acc.oakTree(54f, -7.5f - jitter, zs + 36f, 1.45f, decorativeOnly = true)
                    acc.rockFormation(44f, -7.5f - jitter, zs + 28f, 1.35f, mossy = true, decorativeOnly = true)
                }

                // Grass tufts & flowers along edges of the ridge trail itself
                if (zs < 650f) {
                    acc.grassAndFlowers(-12.2f, 5.0f, zs + 12f, 260 + seg)
                    acc.grassAndFlowers(12.2f, 5.0f, zs + 28f, 280 + seg)
                }
            }
        }

        // Natural boulders & thick tree backdrop framing Secret Area #1 Glade (460..545m) without flat walls
        acc.rockFormation(71f, 5.0f, 472f, 2.2f, mossy = true, decorativeOnly = false)
        acc.rockFormation(72f, 5.0f, 502f, 2.4f, mossy = true, decorativeOnly = false)
        acc.rockFormation(71f, 5.0f, 532f, 2.1f, mossy = true, decorativeOnly = false)
        acc.pineTree(78f, -2.0f, 468f, 1.55f, decorativeOnly = true)
        acc.oakTree(80f, -2.0f, 502f, 1.6f, decorativeOnly = true)
        acc.pineTree(78f, -2.0f, 536f, 1.5f, decorativeOnly = true)
        acc.bush(65f, 5.0f, 475f, 1.2f)
        acc.bush(65f, 5.0f, 528f, 1.2f)
        acc.grassAndFlowers(48f, 5.0f, 478f, 301)
        acc.grassAndFlowers(56f, 5.0f, 520f, 302)
    }

    /**
     * Section 3 (Broken Mountain Bridge 700..1050m): wide open alpine canyon & deep gorge floor.
     * Unprotected bridge edges let player fall below pitY=-18f; canyon walls sit far out with cliff ledges & pines.
     */
    private fun buildSection3CanyonGorge(acc: EmeraldWorldAccumulator) {
        for (i in 0 until 7) {
            val zs = 700f + i * 50f
            val ze = zs + 50f
            val hVar = (hash01(i * 41 + 5) - 0.5f) * 6f

            // Stepped canyon cliffs set far back (|x| = 44..115m) so gorge feels vast and open
            acc.box(-82f, -24f, zs, -44f, 10f + hVar, ze, BlockMaterial3D.CLIFF_ROCK, occludesCamera = false, decorativeOnly = true)
            acc.box(-118f, -24f, zs, -82f, 24f + hVar, ze, BlockMaterial3D.CLIFF_DARK, occludesCamera = false, decorativeOnly = true)

            acc.box(44f, -24f, zs, 82f, 11f - hVar, ze, BlockMaterial3D.CLIFF_ROCK, occludesCamera = false, decorativeOnly = true)
            acc.box(82f, -24f, zs, 118f, 25f - hVar, ze, BlockMaterial3D.CLIFF_DARK, occludesCamera = false, decorativeOnly = true)

            // Hardy mountain pines, bushes & rock outcrops perched along canyon cliff ledges
            acc.pineTree(-54f, 10f + hVar, zs + 18f, 1.3f, decorativeOnly = true)
            acc.pineTree(-94f, 24f + hVar, zs + 30f, 1.45f, decorativeOnly = true)
            acc.pineTree(54f, 11f - hVar, zs + 22f, 1.3f, decorativeOnly = true)
            acc.pineTree(94f, 25f - hVar, zs + 12f, 1.45f, decorativeOnly = true)
            acc.rockFormation(-48f, 10f + hVar, zs + 36f, 1.5f, mossy = false, decorativeOnly = true)
            acc.rockFormation(48f, 11f - hVar, zs + 38f, 1.5f, mossy = false, decorativeOnly = true)

            // Deep canyon gorge rocks & valley pines well below pitY=-18f (decorative only)
            val rx = if (i % 2 == 0) -18f else 18f
            acc.rockFormation(rx, -23.5f, zs + 25f, 1.9f, mossy = true, decorativeOnly = true)
            acc.pineTree(-rx * 1.4f, -24f, zs + 15f, 1.25f, decorativeOnly = true)
        }
    }

    /**
     * Section 4 (Ancient Ruins outdoor courtyard 1050..1360m): overgrown vegetation, trees,
     * mossy rocks, flowers, and sloping foothills surrounding the ancient stone courtyard.
     */
    private fun buildSection4RuinsOvergrowth(acc: EmeraldWorldAccumulator) {
        // Lush shrubs, trees & wildflowers around courtyard & ruins pillars (1076..1360m)
        for (i in 0 until 6) {
            val zs = 1078f + i * 46f
            // Inside outer courtyard rim: ancient moss, bushes & wildflowers
            acc.bush(-29.5f, 6.0f, zs + 8f, 1.1f)
            acc.bush(29.5f, 6.0f, zs + 22f, 1.1f)
            acc.grassAndFlowers(-26f, 6.0f, zs + 16f, 400 + i)
            acc.grassAndFlowers(18.5f, 6.0f, zs + 10f, 420 + i)

            // Outside courtyard: terraced mossy hill & woodland descending to valley
            val skipWestWing = zs in 1190f..1310f
            if (!skipWestWing) {
                acc.box(-64f, -12f, zs, -32f, 3.2f, zs + 46f, BlockMaterial3D.MOSS_STONE, occludesCamera = false, decorativeOnly = true)
                acc.tree(-42f, 3.2f, zs + 18f, 1.2f + (i % 2) * 0.25f, decorativeOnly = true)
                acc.rockFormation(-35f, 3.2f, zs + 34f, 1.25f, mossy = true, decorativeOnly = true)
            }
            acc.box(32f, -12f, zs, 64f, 3.2f, zs + 46f, BlockMaterial3D.MOSS_STONE, occludesCamera = false, decorativeOnly = true)
            acc.tree(42f, 3.2f, zs + 22f, 1.25f, decorativeOnly = true)
            acc.rockFormation(35f, 3.2f, zs + 10f, 1.25f, mossy = true, decorativeOnly = true)
        }

        // Low ruined stone wall fragments on courtyard perimeter (open view gaps between them)
        acc.box(-33f, 6.0f, 1085f, -31.5f, 11.5f, 1125f, BlockMaterial3D.RUINS_STONE)
        acc.box(-33f, 6.0f, 1155f, -31.5f, 9.5f, 1192f, BlockMaterial3D.MOSS_STONE)
        acc.box(31.5f, 6.0f, 1090f, 33f, 11.0f, 1130f, BlockMaterial3D.RUINS_STONE)
        acc.box(31.5f, 6.0f, 1292f, 33f, 10.5f, 1345f, BlockMaterial3D.RUINS_STONE)
    }

    /**
     * Section 6 (Final Mountain Area 2050..2540m): dramatic open alpine ascent, tiered rocky
     * mountain shoulders below unprotected edges, alpine pines, boulders, and mountain flora.
     */
    private fun buildSection6MountainPeaks(acc: EmeraldWorldAccumulator) {
        // Flanking lower mountain cliff shoulders along ascent ramps (2050..2310m)
        // Kept BELOW path surface (y=2..9m) so the mountain panorama is completely open & edges remain unprotected!
        for (i in 0 until 5) {
            val zs = 2055f + i * 50f
            val ze = zs + 50f
            val ledgeY = 2.0f + i * 2.4f

            // Skip west cliff shoulder around Mountain Cliff Overlook (x=-38..-16, z=2115..2170)
            if (zs !in 2100f..2180f) {
                acc.box(-66f, -16f, zs, -20f, ledgeY, ze, BlockMaterial3D.CLIFF_ROCK, occludesCamera = false, decorativeOnly = true)
                acc.pineTree(-32f - (i % 2) * 8f, ledgeY, zs + 20f, 1.25f, decorativeOnly = true)
                acc.rockFormation(-25f, ledgeY, zs + 36f, 1.4f, mossy = false, decorativeOnly = true)
            }
            acc.box(20f, -16f, zs, 66f, ledgeY + 1.0f, ze, BlockMaterial3D.CLIFF_ROCK, occludesCamera = false, decorativeOnly = true)
            acc.pineTree(32f + (i % 2) * 8f, ledgeY + 1.0f, zs + 24f, 1.25f, decorativeOnly = true)
            acc.rockFormation(25f, ledgeY + 1.0f, zs + 12f, 1.4f, mossy = false, decorativeOnly = true)
        }

        // Summit Arena surrounding alpine cliff tiers & scenic outcrops (2310..2545m, arena y=20.0)
        for (i in 0 until 4) {
            val zs = 2310f + i * 54f
            val ze = zs + 54f
            acc.box(-76f, -18f, zs, -30f, 11.5f + (i % 2) * 2.0f, ze, BlockMaterial3D.CLIFF_DARK, occludesCamera = false, decorativeOnly = true)
            acc.box(30f, -18f, zs, 76f, 11.5f + ((i + 1) % 2) * 2.0f, ze, BlockMaterial3D.CLIFF_DARK, occludesCamera = false, decorativeOnly = true)
            acc.pineTree(-44f, 11.5f + (i % 2) * 2.0f, zs + 26f, 1.4f, decorativeOnly = true)
            acc.pineTree(44f, 11.5f + ((i + 1) % 2) * 2.0f, zs + 26f, 1.4f, decorativeOnly = true)
            acc.grassAndFlowers(-25.5f, 20.0f, zs + 18f, 600 + i)
            acc.grassAndFlowers(25.5f, 20.0f, zs + 32f, 620 + i)
            acc.bush(-26.2f, 20.0f, zs + 38f, 1.0f)
            acc.bush(26.2f, 20.0f, zs + 16f, 1.0f)
        }

        // Corner ruined summit stone parapets framing arena corners without blocking open valley views
        acc.box(-29f, 20.0f, 2312f, -27.5f, 22.8f, 2342f, BlockMaterial3D.RUINS_STONE)
        acc.box(27.5f, 20.0f, 2312f, 29f, 22.8f, 2342f, BlockMaterial3D.RUINS_STONE)
        acc.box(-29f, 20.0f, 2480f, -27.5f, 22.8f, 2514f, BlockMaterial3D.RUINS_STONE)
        acc.box(27.5f, 20.0f, 2480f, 29f, 22.8f, 2514f, BlockMaterial3D.RUINS_STONE)
        acc.rockFormation(-24f, 20.0f, 2324f, 1.15f, mossy = true, decorativeOnly = false)
        acc.rockFormation(24f, 20.0f, 2324f, 1.15f, mossy = true, decorativeOnly = false)

        // Open cliff slope beyond Summit Exit Portal (2515..2560m) looking into mountain peaks
        acc.box(-52f, -18f, 2515f, 52f, 10.5f, 2560f, BlockMaterial3D.CLIFF_ROCK, occludesCamera = false, decorativeOnly = true)
        acc.pineTree(-28f, 10.5f, 2536f, 1.35f, decorativeOnly = true)
        acc.pineTree(28f, 10.5f, 2536f, 1.35f, decorativeOnly = true)
    }
}
