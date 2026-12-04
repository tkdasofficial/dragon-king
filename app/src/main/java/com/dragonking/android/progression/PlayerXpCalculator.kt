package com.dragonking.android.progression

data class XpCurveBreakdown(
    val totalXp: Int,
    val level: Int,
    val xpIntoLevel: Int,
    val xpForNextLevel: Int
) {
    val xpRemainingToNext: Int
        get() = (xpForNextLevel - xpIntoLevel).coerceAtLeast(0)

    val progressFraction: Float
        get() = if (xpForNextLevel > 0) {
            (xpIntoLevel.toFloat() / xpForNextLevel.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

object PlayerXpCalculator {
    fun xpRequiredForLevel(level: Int): Int {
        val safeLevel = level.coerceAtLeast(1)
        return 100 + ((safeLevel - 1) * 45)
    }

    fun breakdownForTotalXp(rawTotalXp: Int): XpCurveBreakdown {
        var remaining = rawTotalXp.coerceAtLeast(0)
        var level = 1
        while (true) {
            val need = xpRequiredForLevel(level)
            if (remaining < need) {
                return XpCurveBreakdown(
                    totalXp = rawTotalXp.coerceAtLeast(0),
                    level = level,
                    xpIntoLevel = remaining,
                    xpForNextLevel = need
                )
            }
            remaining -= need
            level += 1
        }
    }

    fun computeStageClearXp(
        stars: Int,
        enemiesDefeated: Int,
        isFirstClear: Boolean,
        flawlessFullHearts: Boolean
    ): Int {
        val base = 35
        val starBonus = stars.coerceIn(0, 3) * 18
        val enemyBonus = enemiesDefeated.coerceIn(0, 40) * 3
        val firstClearBonus = if (isFirstClear) 55 else 0
        val flawlessBonus = if (flawlessFullHearts) 30 else 0
        return (base + starBonus + enemyBonus + firstClearBonus + flawlessBonus).coerceAtLeast(0)
    }
}
