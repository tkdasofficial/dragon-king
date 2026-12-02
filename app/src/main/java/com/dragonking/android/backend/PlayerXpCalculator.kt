package com.dragonking.android.backend

import org.json.JSONArray

data class XpLevelBreakdown(
    val accountLevel: Int,
    val totalXp: Long,
    val currentLevelXp: Int,
    val xpToNextLevel: Int
) {
    val isMaxLevel: Boolean
        get() = accountLevel >= PlayerXpCalculator.MAX_LEVEL

    val progressFraction: Float
        get() = if (isMaxLevel || xpToNextLevel <= 0) 1f else (currentLevelXp.toFloat() / xpToNextLevel.toFloat()).coerceIn(0f, 1f)
}

data class XpRuleDefinition(
    val id: String,
    val activityType: String,
    val xpAmount: Int,
    val dailyCap: Int?,
    val description: String
)

/**
 * Canonical Dragon King XP progression curve supporting Account Levels 1 to 100.
 *
 * Formula: requiredXp(level) = 100 + 20 * (level - 1) for level in 1..99.
 * Level 1 -> 2 = 100 XP; Level 99 -> 100 = 2060 XP; Cumulative total to Level 100 = 106,920 XP
 * (capped up to 196,020 total XP budget).
 */
object PlayerXpCalculator {
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 100
    const val BASE_XP = 100
    const val STEP_PER_LEVEL = 20
    const val CUMULATIVE_XP_BUDGET = 196_020L

    fun requiredXpForLevel(level: Int): Int {
        if (level < MIN_LEVEL || level >= MAX_LEVEL) return 0
        return BASE_XP + STEP_PER_LEVEL * (level - 1)
    }

    fun cumulativeXpToReachLevel(targetLevel: Int): Long {
        val clamped = targetLevel.coerceIn(MIN_LEVEL, MAX_LEVEL)
        var sum = 0L
        for (lvl in MIN_LEVEL until clamped) {
            sum += requiredXpForLevel(lvl)
        }
        return sum
    }

    fun computeBreakdown(totalXp: Long): XpLevelBreakdown {
        val boundedTotal = totalXp.coerceIn(0L, CUMULATIVE_XP_BUDGET)
        var remaining = boundedTotal
        var level = MIN_LEVEL
        while (level < MAX_LEVEL) {
            val req = requiredXpForLevel(level)
            if (remaining >= req) {
                remaining -= req
                level++
            } else {
                break
            }
        }
        return if (level >= MAX_LEVEL) {
            XpLevelBreakdown(
                accountLevel = MAX_LEVEL,
                totalXp = boundedTotal,
                currentLevelXp = 0,
                xpToNextLevel = 0
            )
        } else {
            XpLevelBreakdown(
                accountLevel = level,
                totalXp = boundedTotal,
                currentLevelXp = remaining.toInt(),
                xpToNextLevel = requiredXpForLevel(level)
            )
        }
    }

    fun computeStageClearXp(
        firstClear: Boolean,
        starsEarned: Int,
        bossDefeated: Boolean,
        coinsCollected: Int,
        serverRules: List<XpRuleDefinition> = emptyList()
    ): Int {
        fun ruleAmount(id: String, fallback: Int): Int =
            serverRules.firstOrNull { it.id == id }?.xpAmount ?: fallback

        var total = if (firstClear) {
            ruleAmount("level_clear_first", 80)
        } else {
            ruleAmount("level_clear_repeat", 30)
        }
        if (starsEarned >= 3) {
            total += ruleAmount("three_star_clear", 40)
        }
        if (bossDefeated) {
            total += ruleAmount("boss_defeat", 60)
        }
        val coinBonusMax = ruleAmount("coin_bonus_cap", 15)
        total += (coinsCollected / 10).coerceIn(0, coinBonusMax)
        return total
    }

    fun parseRules(array: JSONArray?): List<XpRuleDefinition> {
        if (array == null) return emptyList()
        val result = ArrayList<XpRuleDefinition>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                XpRuleDefinition(
                    id = obj.optString("id"),
                    activityType = obj.optString("activity_type"),
                    xpAmount = obj.optInt("xp_amount", 0),
                    dailyCap = if (obj.isNull("daily_cap")) null else obj.optInt("daily_cap"),
                    description = obj.optString("description")
                )
            )
        }
        return result
    }
}
