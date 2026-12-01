package com.dragonking.android.entities.bosses.vorak

/**
 * Strongly-typed definitions mirroring `models/Bosses/Vorak/types.ts`,
 * `models/Bosses/Vorak/materials.ts`, and `models/Bosses/Vorak/Animations/types.ts`.
 */
enum class VorakAnimationId(
    val code: String,
    val id: String,
    val label: String,
    val loop: Boolean,
    val durationSec: Float
) {
    IDLE("A", "idle", "Idle", loop = true, durationSec = 3.2f),
    AWAKENING("B", "awakening", "Awakening", loop = false, durationSec = 3.0f),
    WALK("C", "walk", "Walk", loop = true, durationSec = 1.5f),
    CHARGE("D", "charge", "Charge", loop = false, durationSec = 2.0f),
    BASIC_ATTACK("E", "basicAttack", "Hammer Strike", loop = false, durationSec = 1.25f),
    GROUND_SLAM("F", "groundSlam", "Ground Slam", loop = false, durationSec = 1.85f),
    HORIZONTAL_SWEEP("G", "horizontalSweep", "Hammer Sweep", loop = false, durationSec = 1.45f),
    STOMP("H", "stomp", "Stomp", loop = false, durationSec = 1.25f),
    DEFEND("I", "defend", "Defend", loop = false, durationSec = 1.5f),
    HIT("J", "hit", "Hit Reaction", loop = false, durationSec = 0.65f),
    STAGGER("K", "stagger", "Stagger", loop = false, durationSec = 1.7f),
    PHASE_TRANSITION("L", "phaseTransition", "Phase II", loop = false, durationSec = 2.4f),
    DEATH("M", "death", "Death", loop = false, durationSec = 2.8f);

    companion object {
        fun fromId(id: String): VorakAnimationId =
            entries.firstOrNull { it.id == id || it.name.equals(id, ignoreCase = true) } ?: IDLE
    }
}

enum class VorakMaterialId {
    OBSIDIAN,
    CHARCOAL,
    GUNMETAL,
    METALLIC_GREY,
    MUTED_IRON,
    AGED_SILVER,
    FACEPLATE,
    CRIMSON_CORE,
    CRIMSON_EYES,
    CRIMSON_VEIN
}

data class VorakMaterialSpec(
    val id: VorakMaterialId,
    val argb: Int,
    val emissiveRgb: Int = 0,
    val baseEmissiveIntensity: Float = 0f,
    val roughness: Float,
    val metalness: Float,
    val usesForgedBump: Boolean = false,
    val bumpScale: Float = 0f
)

data class VorakBoxSpec(
    val w: Float,
    val h: Float,
    val d: Float,
    val material: VorakMaterialId,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val rz: Float = 0f
)

data class VorakFloatingFragmentSpec(
    val index: Int,
    val baseX: Float,
    val baseY: Float,
    val baseZ: Float,
    val phaseOffset: Float,
    val speed: Float,
    val boxes: List<VorakBoxSpec>
)

data class VorakVec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): VorakVec3 {
        x = nx; y = ny; z = nz
        return this
    }

    fun copyFrom(other: VorakVec3): VorakVec3 {
        x = other.x; y = other.y; z = other.z
        return this
    }
}

/**
 * Complete kinematic pose vector matching `BASE_POSE` in `Bosses/Vorak/Animations/types.ts`.
 */
data class VorakPose(
    var pelvisY: Float = 2.42f,
    var pelvisZ: Float = 0f,
    var pelvisRx: Float = 0f,
    var pelvisRy: Float = 0f,
    var pelvisRz: Float = 0f,
    var torsoRx: Float = 0.04f,
    var torsoRy: Float = 0f,
    var torsoRz: Float = 0f,
    var headRx: Float = 0.04f,
    var headRy: Float = 0f,
    var lArmRx: Float = -0.18f,
    var lArmRz: Float = 0.14f,
    var lForeRx: Float = -0.32f,
    var rArmRx: Float = 0.06f,
    var rArmRz: Float = 0.12f,
    var rForeRx: Float = -0.24f,
    var rHandRx: Float = 0.18f,
    var weaponMountRy: Float = 0f,
    var weaponMountRz: Float = 0f,
    var useCenterWeapon: Boolean = false,
    var centerX: Float = 0f,
    var centerY: Float = 1.28f,
    var centerZ: Float = 1.28f,
    var centerRx: Float = 0.25f,
    var centerRy: Float = 0f,
    var centerRz: Float = 0f,
    var centerSpinY: Float = 0f,
    var lThighRx: Float = -0.06f,
    var lShinRx: Float = 0.12f,
    var rThighRx: Float = 0.06f,
    var rShinRx: Float = 0.08f,
    var coreIntensity: Float = 2.1f,
    var eyeIntensity: Float = 2.9f,
    var veinIntensity: Float = 1.35f,
    var fragSpread: Float = 0f
) {
    fun resetToBase(phaseBoost: Float = 1f) {
        pelvisY = 2.42f
        pelvisZ = 0f
        pelvisRx = 0f
        pelvisRy = 0f
        pelvisRz = 0f
        torsoRx = 0.04f
        torsoRy = 0f
        torsoRz = 0f
        headRx = 0.04f
        headRy = 0f
        lArmRx = -0.18f
        lArmRz = 0.14f
        lForeRx = -0.32f
        rArmRx = 0.06f
        rArmRz = 0.12f
        rForeRx = -0.24f
        rHandRx = 0.18f
        weaponMountRy = 0f
        weaponMountRz = 0f
        useCenterWeapon = false
        centerX = 0f
        centerY = 1.28f
        centerZ = 1.28f
        centerRx = 0.25f
        centerRy = 0f
        centerRz = 0f
        centerSpinY = 0f
        lThighRx = -0.06f
        lShinRx = 0.12f
        rThighRx = 0.06f
        rShinRx = 0.08f
        coreIntensity = 2.1f * phaseBoost
        eyeIntensity = 2.9f
        veinIntensity = 1.35f * phaseBoost
        fragSpread = 0f
    }

    fun copyFrom(o: VorakPose) {
        pelvisY = o.pelvisY
        pelvisZ = o.pelvisZ
        pelvisRx = o.pelvisRx
        pelvisRy = o.pelvisRy
        pelvisRz = o.pelvisRz
        torsoRx = o.torsoRx
        torsoRy = o.torsoRy
        torsoRz = o.torsoRz
        headRx = o.headRx
        headRy = o.headRy
        lArmRx = o.lArmRx
        lArmRz = o.lArmRz
        lForeRx = o.lForeRx
        rArmRx = o.rArmRx
        rArmRz = o.rArmRz
        rForeRx = o.rForeRx
        rHandRx = o.rHandRx
        weaponMountRy = o.weaponMountRy
        weaponMountRz = o.weaponMountRz
        useCenterWeapon = o.useCenterWeapon
        centerX = o.centerX
        centerY = o.centerY
        centerZ = o.centerZ
        centerRx = o.centerRx
        centerRy = o.centerRy
        centerRz = o.centerRz
        centerSpinY = o.centerSpinY
        lThighRx = o.lThighRx
        lShinRx = o.lShinRx
        rThighRx = o.rThighRx
        rShinRx = o.rShinRx
        coreIntensity = o.coreIntensity
        eyeIntensity = o.eyeIntensity
        veinIntensity = o.veinIntensity
        fragSpread = o.fragSpread
    }

    companion object {
        val BASE_POSE = VorakPose()
    }
}

data class VorakState(
    val animation: VorakAnimationId = VorakAnimationId.IDLE,
    val phase: Int = 1,
    val isDead: Boolean = false,
    val triggerId: Int = 0
) {
    fun transition(next: VorakAnimationId): VorakState {
        if (isDead) return this
        return VorakState(
            animation = next,
            phase = if (next == VorakAnimationId.PHASE_TRANSITION) 2 else phase,
            isDead = next == VorakAnimationId.DEATH,
            triggerId = triggerId + 1
        )
    }

    fun completeOneShot(): VorakState {
        if (isDead || animation == VorakAnimationId.DEATH || animation.loop) return this
        return copy(animation = VorakAnimationId.IDLE)
    }

    companion object {
        fun reset(): VorakState = VorakState(
            animation = VorakAnimationId.AWAKENING,
            phase = 1,
            isDead = false,
            triggerId = 0
        )
    }
}
