package com.dragonking.android.entities.bosses.vorak

class VorakRigRuntime {
    var pelvisY: Float = 2.0f
    var rootRx: Float = 0f
    var torsoRx: Float = 0f
    var torsoRy: Float = 0f
    var headRx: Float = 0f
    var headRy: Float = 0f
    var leftArmRx: Float = 0f
    var leftArmRz: Float = 0.25f
    var rightArmRx: Float = 0f
    var rightArmRz: Float = -0.25f
    var leftLegRx: Float = 0f
    var rightLegRx: Float = 0f
    var weaponRx: Float = 0.2f
    var weaponRy: Float = 0f
    var weaponRz: Float = 0f
    var weaponCenterOffsetY: Float = 0f
    var weaponDetachedDropY: Float = 0f
    var fragmentOrbitPhase: Float = 0f

    var strikeFaceWorld: VorakVec3 = VorakVec3(0f, 2.4f, 1.2f)
    var leftGripWorld: VorakVec3 = VorakVec3(-1.1f, 2.6f, 0.4f)
    var rightGripWorld: VorakVec3 = VorakVec3(1.1f, 2.6f, 0.4f)
    var weaponInCenter: Boolean = false
    var weaponDetached: Boolean = false

    fun reset() {
        pelvisY = 2.0f
        rootRx = 0f
        torsoRx = 0f
        torsoRy = 0f
        headRx = 0f
        headRy = 0f
        leftArmRx = 0f
        leftArmRz = 0.25f
        rightArmRx = 0f
        rightArmRz = -0.25f
        leftLegRx = 0f
        rightLegRx = 0f
        weaponRx = 0.2f
        weaponRy = 0f
        weaponRz = 0f
        weaponCenterOffsetY = 0f
        weaponDetachedDropY = 0f
        fragmentOrbitPhase = 0f
        strikeFaceWorld = VorakVec3(0f, 2.4f, 1.2f)
        leftGripWorld = VorakVec3(-1.1f, 2.6f, 0.4f)
        rightGripWorld = VorakVec3(1.1f, 2.6f, 0.4f)
        weaponInCenter = false
        weaponDetached = false
    }
}
