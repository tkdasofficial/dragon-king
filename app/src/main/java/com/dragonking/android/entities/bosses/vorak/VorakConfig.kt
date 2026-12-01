package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.entities.bosses.BossAssetPathResolver
import com.dragonking.android.entities.bosses.SimpleJson
import com.dragonking.android.entities.bosses.WorkspaceFileBossPathResolver

data class VorakPhaseConfig(
    val phase: Int,
    val title: String,
    val minHp: Int,
    val maxHp: Int,
    val speedMultiplier: Float,
    val cooldownMultiplier: Float,
    val shockwaveScale: Float,
    val destructionMultiplier: Float,
    val fragmentBurstCount: Int
)

data class VorakAttackConfig(
    val damage: Int,
    val windupSec: Float,
    val activeEndSec: Float,
    val durationSec: Float,
    val cooldownSec: Float,
    val reachX: Float,
    val reachY: Float,
    val shockwaveRadius: Float,
    val destructionForce: Float,
    val shake: Float
)

data class VorakRewardConfig(
    val coins: Int,
    val gems: Int,
    val xp: Int
)

/**
 * Authoritative configuration for VORAK parsed directly from `Bosses/Vorak/Config/vorak_config.json`.
 */
data class VorakConfig(
    val id: String,
    val displayName: String,
    val phaseTitles: List<String>,
    val baselineEnemyHp: Int,
    val hpMultiplier: Int,
    val maxHp: Int,
    val hitboxWidth: Float,
    val hitboxHeight: Float,
    val visualHeightTarget: Float,
    val aggression: Float,
    val walkSpeed: Float,
    val chargeSpeed: Float,
    val jumpVelocity: Float,
    val pursueOutsideArena: Boolean,
    val transitionDurationSec: Float,
    val transitionImmune: Boolean,
    val hitInvulnSec: Float,
    val hitFlashSec: Float,
    val requireDefeatToUnlockGoal: Boolean,
    val phases: List<VorakPhaseConfig>,
    val basicAttack: VorakAttackConfig,
    val groundSlam: VorakAttackConfig,
    val horizontalSweep: VorakAttackConfig,
    val stomp: VorakAttackConfig,
    val charge: VorakAttackConfig,
    val defend: VorakAttackConfig,
    val reward: VorakRewardConfig,
    val animations: List<String>
) {
    fun phaseForHp(hp: Int): VorakPhaseConfig {
        val clamped = hp.coerceAtLeast(1)
        return phases.firstOrNull { clamped in it.minHp..it.maxHp }
            ?: phases.last()
    }

    fun attackConfigFor(anim: VorakAnimationId): VorakAttackConfig = when (anim) {
        VorakAnimationId.BASIC_ATTACK -> basicAttack
        VorakAnimationId.GROUND_SLAM -> groundSlam
        VorakAnimationId.HORIZONTAL_SWEEP -> horizontalSweep
        VorakAnimationId.STOMP -> stomp
        VorakAnimationId.CHARGE -> charge
        VorakAnimationId.DEFEND -> defend
        else -> basicAttack
    }
}

object VorakConfigLoader {
    const val CONFIG_RELATIVE_PATH = "Bosses/Vorak/Config/vorak_config.json"

    @Volatile
    private var cachedConfig: VorakConfig? = null

    @Synchronized
    fun load(resolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()): VorakConfig {
        cachedConfig?.let { return it }
        val stream = resolver.open(CONFIG_RELATIVE_PATH)
            ?: error("Missing VORAK authoritative config at '$CONFIG_RELATIVE_PATH'")
        val jsonText = stream.bufferedReader().use { it.readText() }
        val parsed = parse(jsonText)
        cachedConfig = parsed
        return parsed
    }

    fun parse(jsonText: String): VorakConfig {
        val root = SimpleJson.parseObject(jsonText)
        val attacksObj = root.obj("attacks") ?: error("Missing 'attacks' in vorak_config.json")
        val rewardObj = root.obj("reward") ?: error("Missing 'reward' in vorak_config.json")

        val phases = root.objArr("phases").map { p ->
            VorakPhaseConfig(
                phase = p.int("phase", 1),
                title = p.str("title", "The Abyssal King"),
                minHp = p.int("minHp", 1),
                maxHp = p.int("maxHp", 45),
                speedMultiplier = p.float("speedMultiplier", 1f),
                cooldownMultiplier = p.float("cooldownMultiplier", 1f),
                shockwaveScale = p.float("shockwaveScale", 1f),
                destructionMultiplier = p.float("destructionMultiplier", 1f),
                fragmentBurstCount = p.int("fragmentBurstCount", 4)
            )
        }
        check(phases.size == 3) { "VORAK config must define exactly 3 phases." }

        fun parseAttack(key: String): VorakAttackConfig {
            val a = attacksObj.obj(key) ?: error("Missing attack '$key' in vorak_config.json")
            return VorakAttackConfig(
                damage = a.int("damage", 1),
                windupSec = a.float("windupSec", 0.4f),
                activeEndSec = a.float("activeEndSec", 0.7f),
                durationSec = a.float("durationSec", 1.25f),
                cooldownSec = a.float("cooldownSec", 1.0f),
                reachX = a.float("reachX", 46f),
                reachY = a.float("reachY", 44f),
                shockwaveRadius = a.float("shockwaveRadius", 56f),
                destructionForce = a.float("destructionForce", 1.5f),
                shake = a.float("shake", 0.16f)
            )
        }

        val baselineHp = root.int("baselineEnemyHp", 3)
        val hpMult = root.int("hpMultiplier", 15)
        val maxHp = root.int("maxHp", baselineHp * hpMult)
        check(maxHp == baselineHp * hpMult) {
            "VORAK maxHp ($maxHp) must equal baselineEnemyHp ($baselineHp) * hpMultiplier ($hpMult)"
        }

        return VorakConfig(
            id = root.str("id", "VORAK"),
            displayName = root.str("displayName", "VORAK"),
            phaseTitles = root.strArr("phaseTitles"),
            baselineEnemyHp = baselineHp,
            hpMultiplier = hpMult,
            maxHp = maxHp,
            hitboxWidth = root.float("hitboxWidth", 34f),
            hitboxHeight = root.float("hitboxHeight", 56f),
            visualHeightTarget = root.float("visualHeightTarget", 60f),
            aggression = root.float("aggression", 9.5f),
            walkSpeed = root.float("walkSpeed", 68f),
            chargeSpeed = root.float("chargeSpeed", 192f),
            jumpVelocity = root.float("jumpVelocity", -255f),
            pursueOutsideArena = root.bool("pursueOutsideArena", true),
            transitionDurationSec = root.float("transitionDurationSec", 2.4f),
            transitionImmune = root.bool("transitionImmune", true),
            hitInvulnSec = root.float("hitInvulnSec", 0.18f),
            hitFlashSec = root.float("hitFlashSec", 0.18f),
            requireDefeatToUnlockGoal = root.bool("requireDefeatToUnlockGoal", true),
            phases = phases,
            basicAttack = parseAttack("basicAttack"),
            groundSlam = parseAttack("groundSlam"),
            horizontalSweep = parseAttack("horizontalSweep"),
            stomp = parseAttack("stomp"),
            charge = parseAttack("charge"),
            defend = parseAttack("defend"),
            reward = VorakRewardConfig(
                coins = rewardObj.int("coins", 250),
                gems = rewardObj.int("gems", 10),
                xp = rewardObj.int("xp", 500)
            ),
            animations = root.strArr("animations")
        )
    }

    @Synchronized
    fun clearCache() {
        cachedConfig = null
    }
}
