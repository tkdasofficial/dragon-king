package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.entities.enemies.basicenemy.Quatf
import com.dragonking.android.entities.enemies.basicenemy.Vec3f
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin articulated rig + zero-allocation analytic 2-bone arm IK solver matching
 * `Bosses/Vorak/buildVorakRig.ts`, `Bosses/Vorak/buildWeaponAndHead.ts`, and `Bosses/Vorak/twoHandIk.ts`.
 */
class VorakRigRuntime {
    // Damped joint state driven by VorakAnimationDriver (matches animateVorak.ts)
    var pelvisY = VorakModelData.PELVIS_DEFAULT_Y
    var pelvisZ = 0f
    var pelvisRx = 0f
    var pelvisRy = 0f
    var pelvisRz = 0f

    var torsoRx = 0.04f
    var torsoRy = 0f
    var torsoRz = 0f
    var headRx = 0.04f
    var headRy = 0f

    var lArmRx = -0.18f
    var lArmRz = 0.14f
    var lForeRx = -0.32f

    var rArmRx = 0.06f
    var rArmRz = 0.12f
    var rForeRx = -0.24f
    var rHandRx = 0.18f
    var weaponMountRy = 0f
    var weaponMountRz = 0f

    var centerX = 0f
    var centerY = 1.28f
    var centerZ = 1.28f
    var centerRx = 0.25f
    var centerRy = 0f
    var centerRz = 0f
    var warhammerSpinY = 0f

    var lThighRx = -0.06f
    var lShinRx = 0.12f
    var rThighRx = 0.06f
    var rShinRx = 0.08f

    var coreIntensity = 2.1f
    var eyeIntensity = 2.9f
    var veinIntensity = 1.35f
    var fragSpread = 0f

    // Weapon attachment & drop physics
    var weaponInCenter = false
    var weaponDetached = false
    val detachedWeaponPos = Vec3f()
    val detachedWeaponRot = Vec3f()
    val weaponDropVelocity = Vec3f()

    // Computed IK/FK arm transforms
    val leftUpperArmQuat = Quatf()
    var leftForearmRx = lForeRx
    val rightUpperArmQuat = Quatf()
    var rightForearmRx = rForeRx

    // World/root-space solved matrices (column-major 4x4)
    val matRoot = FloatArray(16)
    val matPelvis = FloatArray(16)
    val matTorso = FloatArray(16)
    val matHead = FloatArray(16)
    val matLeftHorn = FloatArray(16)
    val matRightHorn = FloatArray(16)
    val matLeftShoulder = FloatArray(16)
    val matRightShoulder = FloatArray(16)
    val matLeftUpperArm = FloatArray(16)
    val matLeftForearm = FloatArray(16)
    val matLeftHand = FloatArray(16)
    val matRightUpperArm = FloatArray(16)
    val matRightForearm = FloatArray(16)
    val matRightHand = FloatArray(16)
    val matWeaponMount = FloatArray(16)
    val matCenterWeaponPivot = FloatArray(16)
    val matWarhammer = FloatArray(16)
    val matWarhammerHead = FloatArray(16)
    val matLeftThigh = FloatArray(16)
    val matLeftShin = FloatArray(16)
    val matLeftFoot = FloatArray(16)
    val matRightThigh = FloatArray(16)
    val matRightShin = FloatArray(16)
    val matRightFoot = FloatArray(16)
    val matFragments = Array(6) { FloatArray(16) }

    val fragmentPos = Array(6) { i ->
        val f = VorakModelData.floatingFragments[i]
        Vec3f(f.baseX, f.baseY, f.baseZ)
    }
    val fragmentYaw = FloatArray(6)

    val leftGripWorld = Vec3f()
    val rightGripWorld = Vec3f()
    val pommelWorld = Vec3f()
    val strikeFaceWorld = Vec3f()

    // Scratch buffers for zero-allocation IK solving
    private val tmpTargetLocal = Vec3f()
    private val tmpDir = Vec3f()
    private val tmpPole = Vec3f()
    private val tmpElbowDir = Vec3f()
    private val tmpUpperDir = Vec3f()
    private val tmpXAxis = Vec3f()
    private val tmpYAxis = Vec3f()
    private val tmpZAxis = Vec3f()
    private val tmpIkQuat = Quatf()
    private val tmpFkQuat = Quatf()
    private val tmpRotMat = FloatArray(16)

    init {
        VorakMat4.setIdentity(matRoot)
        updateTransforms(twoHandBlend = 0f)
    }

    fun reset() {
        val base = VorakPose.BASE_POSE
        pelvisY = base.pelvisY
        pelvisZ = base.pelvisZ
        pelvisRx = base.pelvisRx
        pelvisRy = base.pelvisRy
        pelvisRz = base.pelvisRz
        torsoRx = base.torsoRx
        torsoRy = base.torsoRy
        torsoRz = base.torsoRz
        headRx = base.headRx
        headRy = base.headRy
        lArmRx = base.lArmRx
        lArmRz = base.lArmRz
        lForeRx = base.lForeRx
        rArmRx = base.rArmRx
        rArmRz = base.rArmRz
        rForeRx = base.rForeRx
        rHandRx = base.rHandRx
        weaponMountRy = base.weaponMountRy
        weaponMountRz = base.weaponMountRz
        centerX = base.centerX
        centerY = base.centerY
        centerZ = base.centerZ
        centerRx = base.centerRx
        centerRy = base.centerRy
        centerRz = base.centerRz
        warhammerSpinY = base.centerSpinY
        lThighRx = base.lThighRx
        lShinRx = base.lShinRx
        rThighRx = base.rThighRx
        rShinRx = base.rShinRx
        coreIntensity = base.coreIntensity
        eyeIntensity = base.eyeIntensity
        veinIntensity = base.veinIntensity
        fragSpread = base.fragSpread
        weaponInCenter = false
        weaponDetached = false
        detachedWeaponPos.set(0f, 0f, 0f)
        detachedWeaponRot.set(0f, 0f, 0f)
        weaponDropVelocity.set(0f, 0f, 0f)
        for (i in fragmentPos.indices) {
            val f = VorakModelData.floatingFragments[i]
            fragmentPos[i].set(f.baseX, f.baseY, f.baseZ)
            fragmentYaw[i] = 0f
        }
        VorakMat4.setIdentity(matRoot)
        updateTransforms(twoHandBlend = 0f)
    }

    fun attachWeaponToHand() {
        weaponDetached = false
        weaponInCenter = false
        warhammerSpinY = 0f
    }

    fun attachWeaponToCenter() {
        if (weaponDetached) return
        if (!weaponInCenter) {
            weaponInCenter = true
            warhammerSpinY = 0f
        }
    }

    fun detachWeaponToRoot() {
        if (weaponDetached) return
        updateTransforms(twoHandBlend = 0f)
        // Extract current warhammer world position relative to root
        detachedWeaponPos.set(matWarhammer[12], matWarhammer[13], matWarhammer[14])
        detachedWeaponRot.set(0f, warhammerSpinY, 0f)
        weaponDetached = true
        weaponInCenter = false
        weaponDropVelocity.set(1.1f, 0.8f, 0.9f)
    }

    fun updateTransforms(twoHandBlend: Float, worldMat: FloatArray? = null) {
        if (worldMat != null) {
            VorakMat4.copy(worldMat, matRoot)
        } else {
            VorakMat4.setIdentity(matRoot)
        }

        // Pelvis
        VorakMat4.copy(matRoot, matPelvis)
        VorakMat4.translate(matPelvis, 0f, pelvisY, pelvisZ)
        VorakMat4.rotateXYZ(matPelvis, pelvisRx, pelvisRy, pelvisRz)

        // Torso
        VorakMat4.copy(matPelvis, matTorso)
        VorakMat4.translate(matTorso, 0f, VorakModelData.TORSO_PIVOT_Y, 0f)
        VorakMat4.rotateXYZ(matTorso, torsoRx, torsoRy, torsoRz)

        // Head & Horns
        VorakMat4.copy(matTorso, matHead)
        VorakMat4.translate(matHead, 0f, VorakModelData.HEAD_PIVOT_Y, VorakModelData.HEAD_PIVOT_Z)
        VorakMat4.rotateXYZ(matHead, headRx, headRy, 0f)

        VorakMat4.copy(matHead, matLeftHorn)
        VorakMat4.translate(matLeftHorn, -VorakModelData.HORN_PIVOT_X, VorakModelData.HORN_PIVOT_Y, VorakModelData.HORN_PIVOT_Z)

        VorakMat4.copy(matHead, matRightHorn)
        VorakMat4.translate(matRightHorn, VorakModelData.HORN_PIVOT_X, VorakModelData.HORN_PIVOT_Y, VorakModelData.HORN_PIVOT_Z)

        // Shoulders
        VorakMat4.copy(matTorso, matLeftShoulder)
        VorakMat4.translate(matLeftShoulder, -VorakModelData.SHOULDER_PIVOT_X, VorakModelData.SHOULDER_PIVOT_Y, 0f)

        VorakMat4.copy(matTorso, matRightShoulder)
        VorakMat4.translate(matRightShoulder, VorakModelData.SHOULDER_PIVOT_X, VorakModelData.SHOULDER_PIVOT_Y, 0f)

        // Center Weapon Pivot
        VorakMat4.copy(matTorso, matCenterWeaponPivot)
        VorakMat4.translate(matCenterWeaponPivot, centerX, centerY, centerZ)
        VorakMat4.rotateXYZ(matCenterWeaponPivot, centerRx, centerRy, centerRz)

        // FK Upper Arms + Forearms (needed before weaponMount if in hand)
        leftUpperArmQuat.setFromEulerXYZ(lArmRx, 0f, lArmRz)
        leftForearmRx = lForeRx
        rightUpperArmQuat.setFromEulerXYZ(rArmRx, 0f, rArmRz)
        rightForearmRx = rForeRx

        rebuildArmHierarchy()
        rebuildWeaponTransform()

        // Two-Hand Analytic 2-Bone IK (exact port of twoHandIk.ts)
        if (twoHandBlend > 0.01f && !weaponDetached) {
            solveArmToGripIK(
                side = -1,
                shoulderMat = matLeftShoulder,
                upperArmLocalX = -VorakModelData.UPPER_ARM_PIVOT_X,
                upperArmLocalY = VorakModelData.UPPER_ARM_PIVOT_Y,
                targetWorldPos = leftGripWorld,
                weight = twoHandBlend,
                inOutUpperQuat = leftUpperArmQuat,
                fkForearmRx = lForeRx
            ).also { leftForearmRx = it }

            solveArmToGripIK(
                side = 1,
                shoulderMat = matRightShoulder,
                upperArmLocalX = VorakModelData.UPPER_ARM_PIVOT_X,
                upperArmLocalY = VorakModelData.UPPER_ARM_PIVOT_Y,
                targetWorldPos = rightGripWorld,
                weight = twoHandBlend,
                inOutUpperQuat = rightUpperArmQuat,
                fkForearmRx = rForeRx
            ).also { rightForearmRx = it }

            rebuildArmHierarchy()
            if (!weaponInCenter) {
                rebuildWeaponTransform()
            }
        }

        // Legs
        VorakMat4.copy(matPelvis, matLeftThigh)
        VorakMat4.translate(matLeftThigh, -VorakModelData.THIGH_PIVOT_X, VorakModelData.THIGH_PIVOT_Y, 0f)
        VorakMat4.rotateX(matLeftThigh, lThighRx)

        VorakMat4.copy(matLeftThigh, matLeftShin)
        VorakMat4.translate(matLeftShin, 0f, VorakModelData.SHIN_PIVOT_Y, 0f)
        VorakMat4.rotateX(matLeftShin, lShinRx)

        VorakMat4.copy(matLeftShin, matLeftFoot)
        VorakMat4.translate(matLeftFoot, 0f, VorakModelData.FOOT_PIVOT_Y, VorakModelData.FOOT_PIVOT_Z)

        VorakMat4.copy(matPelvis, matRightThigh)
        VorakMat4.translate(matRightThigh, VorakModelData.THIGH_PIVOT_X, VorakModelData.THIGH_PIVOT_Y, 0f)
        VorakMat4.rotateX(matRightThigh, rThighRx)

        VorakMat4.copy(matRightThigh, matRightShin)
        VorakMat4.translate(matRightShin, 0f, VorakModelData.SHIN_PIVOT_Y, 0f)
        VorakMat4.rotateX(matRightShin, rShinRx)

        VorakMat4.copy(matRightShin, matRightFoot)
        VorakMat4.translate(matRightFoot, 0f, VorakModelData.FOOT_PIVOT_Y, VorakModelData.FOOT_PIVOT_Z)

        // Floating fragments
        for (i in matFragments.indices) {
            VorakMat4.copy(matTorso, matFragments[i])
            VorakMat4.translate(matFragments[i], fragmentPos[i].x, fragmentPos[i].y, fragmentPos[i].z)
            VorakMat4.rotateY(matFragments[i], fragmentYaw[i])
        }
    }

    private fun rebuildArmHierarchy() {
        // Left arm
        VorakMat4.copy(matLeftShoulder, matLeftUpperArm)
        VorakMat4.translate(matLeftUpperArm, -VorakModelData.UPPER_ARM_PIVOT_X, VorakModelData.UPPER_ARM_PIVOT_Y, 0f)
        VorakMat4.rotateQuat(matLeftUpperArm, leftUpperArmQuat)

        VorakMat4.copy(matLeftUpperArm, matLeftForearm)
        VorakMat4.translate(matLeftForearm, 0f, VorakModelData.FOREARM_PIVOT_Y, 0f)
        VorakMat4.rotateX(matLeftForearm, leftForearmRx)

        VorakMat4.copy(matLeftForearm, matLeftHand)
        VorakMat4.translate(matLeftHand, 0f, VorakModelData.HAND_PIVOT_Y, 0f)

        // Right arm
        VorakMat4.copy(matRightShoulder, matRightUpperArm)
        VorakMat4.translate(matRightUpperArm, VorakModelData.UPPER_ARM_PIVOT_X, VorakModelData.UPPER_ARM_PIVOT_Y, 0f)
        VorakMat4.rotateQuat(matRightUpperArm, rightUpperArmQuat)

        VorakMat4.copy(matRightUpperArm, matRightForearm)
        VorakMat4.translate(matRightForearm, 0f, VorakModelData.FOREARM_PIVOT_Y, 0f)
        VorakMat4.rotateX(matRightForearm, rightForearmRx)

        VorakMat4.copy(matRightForearm, matRightHand)
        VorakMat4.translate(matRightHand, 0f, VorakModelData.HAND_PIVOT_Y, 0f)
        VorakMat4.rotateX(matRightHand, rHandRx)

        VorakMat4.copy(matRightHand, matWeaponMount)
        VorakMat4.translate(matWeaponMount, 0f, VorakModelData.WEAPON_MOUNT_Y, VorakModelData.WEAPON_MOUNT_Z)
        VorakMat4.rotateXYZ(matWeaponMount, VorakModelData.WEAPON_MOUNT_RX, weaponMountRy, weaponMountRz)
    }

    private fun rebuildWeaponTransform() {
        when {
            weaponDetached -> {
                VorakMat4.copy(matRoot, matWarhammer)
                VorakMat4.translate(matWarhammer, detachedWeaponPos.x, detachedWeaponPos.y, detachedWeaponPos.z)
                VorakMat4.rotateXYZ(matWarhammer, detachedWeaponRot.x, detachedWeaponRot.y, detachedWeaponRot.z)
            }
            weaponInCenter -> {
                VorakMat4.copy(matCenterWeaponPivot, matWarhammer)
                VorakMat4.rotateY(matWarhammer, warhammerSpinY)
            }
            else -> {
                VorakMat4.copy(matWeaponMount, matWarhammer)
            }
        }

        VorakMat4.copy(matWarhammer, matWarhammerHead)
        VorakMat4.translate(matWarhammerHead, 0f, VorakModelData.HAMMER_HEAD_Y, 0f)
        VorakMat4.rotateY(matWarhammerHead, VorakModelData.HAMMER_HEAD_RY)

        VorakMat4.transformPoint(matWarhammer, VorakModelData.LEFT_GRIP_LOCAL, leftGripWorld)
        VorakMat4.transformPoint(matWarhammer, VorakModelData.RIGHT_GRIP_LOCAL, rightGripWorld)
        VorakMat4.transformPoint(matWarhammer, VorakModelData.POMMEL_LOCAL, pommelWorld)
        VorakMat4.transformPoint(matWarhammerHead, VorakModelData.STRIKE_FACE_HEAD_LOCAL, strikeFaceWorld)
    }

    /**
     * Exact port of `solveArmToGripIK` from `Bosses/Vorak/twoHandIk.ts`.
     */
    fun solveArmToGripIK(
        side: Int,
        shoulderMat: FloatArray,
        upperArmLocalX: Float,
        upperArmLocalY: Float,
        targetWorldPos: Vec3f,
        weight: Float,
        inOutUpperQuat: Quatf,
        fkForearmRx: Float
    ): Float {
        if (weight <= 0.001f) return fkForearmRx

        val l1 = VorakModelData.IK_UPPER_ARM_LEN
        val l2 = VorakModelData.IK_FOREARM_LEN

        VorakMat4.worldToLocalRigid(shoulderMat, targetWorldPos, tmpTargetLocal)
        tmpTargetLocal.x -= upperArmLocalX
        tmpTargetLocal.y -= upperArmLocalY

        val rawDist = tmpTargetLocal.length()
        if (rawDist < 0.001f) return fkForearmRx

        val minDist = abs(l1 - l2) + 0.05f
        val maxDist = l1 + l2 - 0.02f
        val d = max(minDist, min(maxDist, rawDist))

        tmpDir.set(tmpTargetLocal.x / rawDist, tmpTargetLocal.y / rawDist, tmpTargetLocal.z / rawDist)

        val cosAlpha = ((l1 * l1 + d * d - l2 * l2) / (2f * l1 * d)).coerceIn(-1f, 1f)
        val cosBeta = ((l1 * l1 + l2 * l2 - d * d) / (2f * l1 * l2)).coerceIn(-1f, 1f)
        val alpha = acos(cosAlpha)
        val bendAngle = PI.toFloat() - acos(cosBeta)

        tmpPole.set(side * 0.92f, -0.25f, -0.32f).normalize()
        val poleDot = tmpPole.dot(tmpDir)
        tmpElbowDir.set(
            tmpPole.x - tmpDir.x * poleDot,
            tmpPole.y - tmpDir.y * poleDot,
            tmpPole.z - tmpDir.z * poleDot
        )
        if (tmpElbowDir.lengthSq() < 1e-4f) {
            tmpElbowDir.set(side.toFloat(), 0f, 0f)
        } else {
            tmpElbowDir.normalize()
        }

        val cosA = cos(alpha)
        val sinA = sin(alpha)
        tmpUpperDir.set(
            tmpDir.x * cosA + tmpElbowDir.x * sinA,
            tmpDir.y * cosA + tmpElbowDir.y * sinA,
            tmpDir.z * cosA + tmpElbowDir.z * sinA
        ).normalize()

        tmpYAxis.set(-tmpUpperDir.x, -tmpUpperDir.y, -tmpUpperDir.z)
        val dirDotUpper = tmpDir.dot(tmpUpperDir)
        tmpZAxis.set(
            tmpDir.x - tmpUpperDir.x * dirDotUpper,
            tmpDir.y - tmpUpperDir.y * dirDotUpper,
            tmpDir.z - tmpUpperDir.z * dirDotUpper
        )
        if (tmpZAxis.lengthSq() < 1e-4f) {
            tmpZAxis.set(-tmpElbowDir.x, -tmpElbowDir.y, -tmpElbowDir.z)
        } else {
            tmpZAxis.normalize()
        }

        // xAxis = cross(yAxis, zAxis)
        tmpXAxis.set(
            tmpYAxis.y * tmpZAxis.z - tmpYAxis.z * tmpZAxis.y,
            tmpYAxis.z * tmpZAxis.x - tmpYAxis.x * tmpZAxis.z,
            tmpYAxis.x * tmpZAxis.y - tmpYAxis.y * tmpZAxis.x
        ).normalize()
        // zAxis = cross(xAxis, yAxis)
        tmpZAxis.set(
            tmpXAxis.y * tmpYAxis.z - tmpXAxis.z * tmpYAxis.y,
            tmpXAxis.z * tmpYAxis.x - tmpXAxis.x * tmpYAxis.z,
            tmpXAxis.x * tmpYAxis.y - tmpXAxis.y * tmpYAxis.x
        ).normalize()

        VorakMat4.setBasis(tmpRotMat, tmpXAxis, tmpYAxis, tmpZAxis)
        VorakMat4.matToQuat(tmpRotMat, tmpIkQuat)

        val w = weight.coerceIn(0f, 1f)
        tmpFkQuat.copyFrom(inOutUpperQuat)
        inOutUpperQuat.slerpFrom(tmpFkQuat, tmpIkQuat, w)

        val ikForeX = -bendAngle
        return fkForearmRx + (ikForeX - fkForearmRx) * w
    }
}

object VorakMat4 {
    fun setIdentity(m: FloatArray) {
        m.fill(0f)
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
    }

    fun copy(src: FloatArray, dst: FloatArray) {
        src.copyInto(dst)
    }

    fun translate(m: FloatArray, x: Float, y: Float, z: Float) {
        m[12] += m[0] * x + m[4] * y + m[8] * z
        m[13] += m[1] * x + m[5] * y + m[9] * z
        m[14] += m[2] * x + m[6] * y + m[10] * z
    }

    fun scale(m: FloatArray, x: Float, y: Float, z: Float) {
        m[0] *= x; m[1] *= x; m[2] *= x
        m[4] *= y; m[5] *= y; m[6] *= y
        m[8] *= z; m[9] *= z; m[10] *= z
    }

    fun rotateX(m: FloatArray, rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
        val m8 = m[8]; val m9 = m[9]; val m10 = m[10]
        m[4] = m4 * c + m8 * s; m[5] = m5 * c + m9 * s; m[6] = m6 * c + m10 * s
        m[8] = m8 * c - m4 * s; m[9] = m9 * c - m5 * s; m[10] = m10 * c - m6 * s
    }

    fun rotateY(m: FloatArray, rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m8 = m[8]; val m9 = m[9]; val m10 = m[10]
        m[0] = m0 * c - m8 * s; m[1] = m1 * c - m9 * s; m[2] = m2 * c - m10 * s
        m[8] = m0 * s + m8 * c; m[9] = m1 * s + m9 * c; m[10] = m2 * s + m10 * c
    }

    fun rotateZ(m: FloatArray, rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
        m[0] = m0 * c + m4 * s; m[1] = m1 * c + m5 * s; m[2] = m2 * c + m6 * s
        m[4] = m4 * c - m0 * s; m[5] = m5 * c - m1 * s; m[6] = m6 * c - m2 * s
    }

    fun rotateXYZ(m: FloatArray, rx: Float, ry: Float, rz: Float) {
        rotateX(m, rx)
        rotateY(m, ry)
        rotateZ(m, rz)
    }

    fun rotateQuat(m: FloatArray, q: Quatf) {
        val x = q.x; val y = q.y; val z = q.z; val w = q.w
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        val r00 = 1f - 2f * (yy + zz)
        val r10 = 2f * (xy + wz)
        val r20 = 2f * (xz - wy)

        val r01 = 2f * (xy - wz)
        val r11 = 1f - 2f * (xx + zz)
        val r21 = 2f * (yz + wx)

        val r02 = 2f * (xz + wy)
        val r12 = 2f * (yz - wx)
        val r22 = 1f - 2f * (xx + yy)

        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
        val m8 = m[8]; val m9 = m[9]; val m10 = m[10]

        m[0] = m0 * r00 + m4 * r10 + m8 * r20
        m[1] = m1 * r00 + m5 * r10 + m9 * r20
        m[2] = m2 * r00 + m6 * r10 + m10 * r20

        m[4] = m0 * r01 + m4 * r11 + m8 * r21
        m[5] = m1 * r01 + m5 * r11 + m9 * r21
        m[6] = m2 * r01 + m6 * r11 + m10 * r21

        m[8] = m0 * r02 + m4 * r12 + m8 * r22
        m[9] = m1 * r02 + m5 * r12 + m9 * r22
        m[10] = m2 * r02 + m6 * r12 + m10 * r22
    }

    fun transformPoint(m: FloatArray, local: VorakVec3, out: Vec3f) {
        out.x = m[0] * local.x + m[4] * local.y + m[8] * local.z + m[12]
        out.y = m[1] * local.x + m[5] * local.y + m[9] * local.z + m[13]
        out.z = m[2] * local.x + m[6] * local.y + m[10] * local.z + m[14]
    }

    fun worldToLocalRigid(m: FloatArray, world: Vec3f, out: Vec3f) {
        val dx = world.x - m[12]
        val dy = world.y - m[13]
        val dz = world.z - m[14]
        out.x = m[0] * dx + m[1] * dy + m[2] * dz
        out.y = m[4] * dx + m[5] * dy + m[6] * dz
        out.z = m[8] * dx + m[9] * dy + m[10] * dz
    }

    fun setBasis(m: FloatArray, xAxis: Vec3f, yAxis: Vec3f, zAxis: Vec3f) {
        m[0] = xAxis.x; m[1] = xAxis.y; m[2] = xAxis.z; m[3] = 0f
        m[4] = yAxis.x; m[5] = yAxis.y; m[6] = yAxis.z; m[7] = 0f
        m[8] = zAxis.x; m[9] = zAxis.y; m[10] = zAxis.z; m[11] = 0f
        m[12] = 0f; m[13] = 0f; m[14] = 0f; m[15] = 1f
    }

    fun matToQuat(m: FloatArray, out: Quatf) {
        val m11 = m[0]; val m12 = m[4]; val m13 = m[8]
        val m21 = m[1]; val m22 = m[5]; val m23 = m[9]
        val m31 = m[2]; val m32 = m[6]; val m33 = m[10]
        val trace = m11 + m22 + m33
        if (trace > 0f) {
            val s = 0.5f / sqrt(trace + 1f)
            out.w = 0.25f / s
            out.x = (m32 - m23) * s
            out.y = (m13 - m31) * s
            out.z = (m21 - m12) * s
        } else if (m11 > m22 && m11 > m33) {
            val s = 2f * sqrt(max(1e-6f, 1f + m11 - m22 - m33))
            out.w = (m32 - m23) / s
            out.x = 0.25f * s
            out.y = (m12 + m21) / s
            out.z = (m13 + m31) / s
        } else if (m22 > m33) {
            val s = 2f * sqrt(max(1e-6f, 1f + m22 - m11 - m33))
            out.w = (m13 - m31) / s
            out.x = (m12 + m21) / s
            out.y = 0.25f * s
            out.z = (m23 + m32) / s
        } else {
            val s = 2f * sqrt(max(1e-6f, 1f + m33 - m11 - m22))
            out.w = (m21 - m12) / s
            out.x = (m13 + m31) / s
            out.y = (m23 + m32) / s
            out.z = 0.25f * s
        }
        out.normalizeSelf()
    }
}
