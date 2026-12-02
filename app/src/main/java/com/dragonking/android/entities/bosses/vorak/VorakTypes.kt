package com.dragonking.android.entities.bosses.vorak

enum class VorakAnimationId(val key: String, val durationSec: Float, val loop: Boolean) {
    IDLE("idle", 1.8f, true),
    AWAKENING("awakening", 1.6f, false),
    WALK("walk", 1.0f, true),
    CHARGE("charge", 0.9f, true),
    BASIC_ATTACK("basicAttack", 1.25f, false),
    GROUND_SLAM("groundSlam", 1.85f, false),
    HORIZONTAL_SWEEP("horizontalSweep", 1.45f, false),
    STOMP("stomp", 1.25f, false),
    DEFEND("defend", 1.50f, false),
    HIT("hit", 0.36f, false),
    STAGGER("stagger", 0.95f, false),
    PHASE_TRANSITION("phaseTransition", 2.40f, false),
    DEATH("death", 2.20f, false)
}

enum class VorakMaterialId {
    OBSIDIAN,
    DARK_STEEL,
    FORGED_IRON,
    CRIMSON_CORE,
    CRIMSON_EYES,
    ANCIENT_GOLD,
    ASH_PLATE
}

data class VorakMaterialSpec(
    val id: VorakMaterialId,
    val argb: Int,
    val emissive: Float = 0f,
    val roughness: Float = 0.6f
)

object VorakColors {
    const val OBSIDIAN = 0xFF191422.toInt()
    const val DARK_STEEL = 0xFF2D2A3C.toInt()
    const val FORGED_IRON = 0xFF4F4A63.toInt()
    const val CRIMSON_CORE = 0xFFE61E3A.toInt()
    const val CRIMSON_EYES = 0xFFFF4A64.toInt()
    const val ANCIENT_GOLD = 0xFFD49E38.toInt()
    const val ASH_PLATE = 0xFF706A82.toInt()
}

data class VorakVec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
)

data class VorakBox(
    val px: Float,
    val py: Float,
    val pz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val color: Int,
    val emissive: Float = 0f,
    val materialId: VorakMaterialId = VorakMaterialId.OBSIDIAN
)

data class VorakRigSpec(
    val torsoBoxes: List<VorakBox>,
    val headBoxes: List<VorakBox>,
    val leftArmBoxes: List<VorakBox>,
    val rightArmBoxes: List<VorakBox>,
    val legBoxes: List<VorakBox>,
    val warhammerShaftBoxes: List<VorakBox>,
    val warhammerHeadBoxes: List<VorakBox>,
    val floatingFragments: List<VorakBox>
)

data class VorakState(
    val animation: VorakAnimationId = VorakAnimationId.IDLE
) {
    val isDead: Boolean
        get() = animation == VorakAnimationId.DEATH

    fun transition(next: VorakAnimationId): VorakState {
        if (animation == VorakAnimationId.DEATH) return this
        return copy(animation = next)
    }

    fun completeOneShot(): VorakState {
        if (animation == VorakAnimationId.DEATH) return this
        return copy(animation = VorakAnimationId.IDLE)
    }
}

enum class VorakBossState {
    DORMANT,
    AWAKENING,
    COMBAT,
    PHASE_TRANSITION,
    DYING,
    DEFEATED
}

data class VorakImpactEvent(
    val x: Float,
    val y: Float,
    val radius: Float,
    val destructionForce: Float,
    val phaseMultiplier: Float = 1f,
    val allowGroundCracks: Boolean = true,
    val shakeStrength: Float = 0.18f
)

data class VorakShockwave(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var radius: Float = 0f,
    var maxRadius: Float = 80f,
    var progress: Float = 0f,
    var phase: Int = 1
)
