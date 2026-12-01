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
 * Authoritative configuration for VORAK stored natively under `entities/bosses/vorak/`.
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
    const val CONFIG_RELATIVE_PATH = "entities/bosses/vorak/vorak_config.json"

    val DEFAULT_CONFIG = VorakConfig(
        id = "VORAK",
        displayName = "VORAK",
        phaseTitles = listOf(
            "The Abyssal King",
            "The Awakened Destroyer",
            "The Final Destruction"
        ),
        baselineEnemyHp = 3,
        hpMultiplier = 15,
        maxHp = 45,
        hitboxWidth = 34.0f,
        hitboxHeight = 56.0f,
        visualHeightTarget = 60.0f,
        aggression = 9.5f,
        walkSpeed = 68.0f,
        chargeSpeed = 192.0f,
        jumpVelocity = -255.0f,
        pursueOutsideArena = true,
        transitionDurationSec = 2.4f,
        transitionImmune = true,
        hitInvulnSec = 0.18f,
        hitFlashSec = 0.18f,
        requireDefeatToUnlockGoal = true,
        phases = listOf(
            VorakPhaseConfig(
                phase = 1,
                title = "The Abyssal King",
                minHp = 31,
                maxHp = 45,
                speedMultiplier = 1.0f,
                cooldownMultiplier = 1.0f,
                shockwaveScale = 1.0f,
                destructionMultiplier = 1.0f,
                fragmentBurstCount = 4
            ),
            VorakPhaseConfig(
                phase = 2,
                title = "The Awakened Destroyer",
                minHp = 16,
                maxHp = 30,
                speedMultiplier = 1.24f,
                cooldownMultiplier = 0.80f,
                shockwaveScale = 1.28f,
                destructionMultiplier = 1.35f,
                fragmentBurstCount = 7
            ),
            VorakPhaseConfig(
                phase = 3,
                title = "The Final Destruction",
                minHp = 1,
                maxHp = 15,
                speedMultiplier = 1.48f,
                cooldownMultiplier = 0.62f,
                shockwaveScale = 1.55f,
                destructionMultiplier = 1.75f,
                fragmentBurstCount = 11
            )
        ),
        basicAttack = VorakAttackConfig(
            damage = 1,
            windupSec = 0.42f,
            activeEndSec = 0.72f,
            durationSec = 1.25f,
            cooldownSec = 0.90f,
            reachX = 46.0f,
            reachY = 44.0f,
            shockwaveRadius = 54.0f,
            destructionForce = 1.6f,
            shake = 0.16f
        ),
        groundSlam = VorakAttackConfig(
            damage = 1,
            windupSec = 0.56f,
            activeEndSec = 0.86f,
            durationSec = 1.85f,
            cooldownSec = 2.40f,
            reachX = 64.0f,
            reachY = 50.0f,
            shockwaveRadius = 108.0f,
            destructionForce = 2.8f,
            shake = 0.28f
        ),
        horizontalSweep = VorakAttackConfig(
            damage = 1,
            windupSec = 0.48f,
            activeEndSec = 0.82f,
            durationSec = 1.45f,
            cooldownSec = 1.75f,
            reachX = 60.0f,
            reachY = 42.0f,
            shockwaveRadius = 70.0f,
            destructionForce = 2.1f,
            shake = 0.20f
        ),
        stomp = VorakAttackConfig(
            damage = 1,
            windupSec = 0.52f,
            activeEndSec = 0.76f,
            durationSec = 1.25f,
            cooldownSec = 2.00f,
            reachX = 50.0f,
            reachY = 36.0f,
            shockwaveRadius = 86.0f,
            destructionForce = 2.2f,
            shake = 0.22f
        ),
        charge = VorakAttackConfig(
            damage = 1,
            windupSec = 0.35f,
            activeEndSec = 1.50f,
            durationSec = 2.00f,
            cooldownSec = 3.00f,
            reachX = 42.0f,
            reachY = 52.0f,
            shockwaveRadius = 74.0f,
            destructionForce = 2.5f,
            shake = 0.18f
        ),
        defend = VorakAttackConfig(
            damage = 0,
            windupSec = 0.22f,
            activeEndSec = 1.25f,
            durationSec = 1.50f,
            cooldownSec = 4.80f,
            reachX = 0.0f,
            reachY = 0.0f,
            shockwaveRadius = 0.0f,
            destructionForce = 0.0f,
            shake = 0.06f
        ),
        reward = VorakRewardConfig(
            coins = 250,
            gems = 10,
            xp = 500
        ),
        animations = listOf(
            "idle",
            "awakening",
            "walk",
            "charge",
            "basicAttack",
            "groundSlam",
            "horizontalSweep",
            "stomp",
            "defend",
            "hit",
            "stagger",
            "phaseTransition",
            "death"
        )
    )

    @Volatile
    private var cachedConfig: VorakConfig? = null

    @Synchronized
    fun load(resolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()): VorakConfig {
        cachedConfig?.let { return it }
        val parsed = resolver.open(CONFIG_RELATIVE_PATH)?.bufferedReader()?.use { reader ->
            parse(reader.readText())
        } ?: DEFAULT_CONFIG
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
