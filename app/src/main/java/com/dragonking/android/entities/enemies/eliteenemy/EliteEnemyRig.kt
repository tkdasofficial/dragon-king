package com.dragonking.android.entities.enemies.eliteenemy

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Independent two-bone IK and greatsword rig solver for [EliteEnemy].
 * Preallocates scratch structs inside [EliteEnemyRigSolver] for zero per-frame allocations.
 */
object EliteEnemyRigConstants {
    const val U = 1f / 8f
    const val SHOULDER_Y = 11.2f * U
    const val UPPER_ARM = 5.6f * U
    const val FOREARM = 5.6f * U
    const val REACH = UPPER_ARM + FOREARM
    const val GRIP_TOP = 1.9f * U
    const val GRIP_LOW = -2.2f * U
    const val HEAD_PIVOT_Y = 12.2f * U
    const val THIGH = 6f * U

    const val SHOULDER_X = 6.3f * U
}

data class EliteVec3f(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): EliteVec3f {
        x = nx; y = ny; z = nz
        return this
    }

    fun copyFrom(o: EliteVec3f): EliteVec3f {
        x = o.x; y = o.y; z = o.z
        return this
    }

    fun lengthSq(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSq())

    fun normalize(): EliteVec3f {
        val len = length()
        if (len > 1e-6f) {
            val inv = 1f / len
            x *= inv; y *= inv; z *= inv
        }
        return this
    }

    fun dot(o: EliteVec3f): Float = x * o.x + y * o.y + z * o.z

    fun lerpFrom(a: EliteVec3f, b: EliteVec3f, t: Float) {
        x = a.x + (b.x - a.x) * t
        y = a.y + (b.y - a.y) * t
        z = a.z + (b.z - a.z) * t
    }

    fun applyQuat(q: EliteQuatf): EliteVec3f {
        val ix = q.w * x + q.y * z - q.z * y
        val iy = q.w * y + q.z * x - q.x * z
        val iz = q.w * z + q.x * y - q.y * x
        val iw = -q.x * x - q.y * y - q.z * z
        x = ix * q.w + iw * -q.x + iy * -q.z - iz * -q.y
        y = iy * q.w + iw * -q.y + iz * -q.x - ix * -q.z
        z = iz * q.w + iw * -q.z + ix * -q.y - iy * -q.x
        return this
    }
}

data class EliteQuatf(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f, var w: Float = 1f) {
    fun setIdentity(): EliteQuatf {
        x = 0f; y = 0f; z = 0f; w = 1f
        return this
    }

    fun copyFrom(o: EliteQuatf): EliteQuatf {
        x = o.x; y = o.y; z = o.z; w = o.w
        return this
    }

    fun invertSelf(): EliteQuatf {
        x = -x; y = -y; z = -z
        return this
    }

    fun normalizeSelf(): EliteQuatf {
        val len = sqrt(x * x + y * y + z * z + w * w)
        if (len > 1e-6f) {
            val inv = 1f / len
            x *= inv; y *= inv; z *= inv; w *= inv
        } else {
            setIdentity()
        }
        return this
    }

    fun setFromEulerXYZ(ex: Float, ey: Float, ez: Float): EliteQuatf {
        val c1 = cos(ex * 0.5f)
        val c2 = cos(ey * 0.5f)
        val c3 = cos(ez * 0.5f)
        val s1 = sin(ex * 0.5f)
        val s2 = sin(ey * 0.5f)
        val s3 = sin(ez * 0.5f)
        x = s1 * c2 * c3 + c1 * s2 * s3
        y = c1 * s2 * c3 - s1 * c2 * s3
        z = c1 * c2 * s3 + s1 * s2 * c3
        w = c1 * c2 * c3 - s1 * s2 * s3
        return this
    }

    fun setFromEulerYXZ(ex: Float, ey: Float, ez: Float): EliteQuatf {
        val c1 = cos(ex * 0.5f)
        val c2 = cos(ey * 0.5f)
        val c3 = cos(ez * 0.5f)
        val s1 = sin(ex * 0.5f)
        val s2 = sin(ey * 0.5f)
        val s3 = sin(ez * 0.5f)
        x = s1 * c2 * c3 + c1 * s2 * s3
        y = c1 * s2 * c3 - s1 * c2 * s3
        z = c1 * c2 * s3 - s1 * s2 * c3
        w = c1 * c2 * c3 + s1 * s2 * s3
        return this
    }

    fun setFromAxisAngleY(angle: Float): EliteQuatf {
        val half = angle * 0.5f
        x = 0f
        y = sin(half)
        z = 0f
        w = cos(half)
        return this
    }

    fun mulRight(b: EliteQuatf): EliteQuatf {
        val qax = x; val qay = y; val qaz = z; val qaw = w
        val qbx = b.x; val qby = b.y; val qbz = b.z; val qbw = b.w
        x = qax * qbw + qaw * qbx + qay * qbz - qaz * qby
        y = qay * qbw + qaw * qby + qaz * qbx - qax * qbz
        z = qaz * qbw + qaw * qbz + qax * qby - qay * qbx
        w = qaw * qbw - qax * qbx - qay * qby - qaz * qbz
        return this
    }

    fun setFromUnitVectors(vx0: Float, vy0: Float, vz0: Float, vx1: Float, vy1: Float, vz1: Float): EliteQuatf {
        var r = vx0 * vx1 + vy0 * vy1 + vz0 * vz1 + 1f
        if (r < 1e-6f) {
            r = 0f
            if (abs(vx0) > abs(vz0)) {
                x = -vy0; y = vx0; z = 0f; w = r
            } else {
                x = 0f; y = -vz0; z = vy0; w = r
            }
        } else {
            x = vy0 * vz1 - vz0 * vy1
            y = vz0 * vx1 - vx0 * vz1
            z = vx0 * vy1 - vy0 * vx1
            w = r
        }
        return normalizeSelf()
    }

    fun slerpFrom(qa: EliteQuatf, qb: EliteQuatf, t: Float) {
        if (t <= 0f) {
            copyFrom(qa); return
        }
        if (t >= 1f) {
            copyFrom(qb); return
        }
        var bx = qb.x; var by = qb.y; var bz = qb.z; var bw = qb.w
        var cosHalfTheta = qa.x * bx + qa.y * by + qa.z * bz + qa.w * bw
        if (cosHalfTheta < 0f) {
            bx = -bx; by = -by; bz = -bz; bw = -bw
            cosHalfTheta = -cosHalfTheta
        }
        if (cosHalfTheta >= 1f) {
            copyFrom(qa); return
        }
        val sqrSinHalfTheta = 1f - cosHalfTheta * cosHalfTheta
        if (sqrSinHalfTheta <= 1e-6f) {
            val s = 1f - t
            x = s * qa.x + t * bx
            y = s * qa.y + t * by
            z = s * qa.z + t * bz
            w = s * qa.w + t * bw
            normalizeSelf()
            return
        }
        val sinHalfTheta = sqrt(sqrSinHalfTheta)
        val halfTheta = kotlin.math.atan2(sinHalfTheta, cosHalfTheta)
        val ratioA = sin((1f - t) * halfTheta) / sinHalfTheta
        val ratioB = sin(t * halfTheta) / sinHalfTheta
        x = qa.x * ratioA + bx * ratioB
        y = qa.y * ratioA + by * ratioB
        z = qa.z * ratioA + bz * ratioB
        w = qa.w * ratioA + bw * ratioB
    }
}

class EliteArmSolveResult {
    val upper = EliteQuatf()
    val fore = EliteQuatf()
    val fist = EliteVec3f()
}

class EliteSwordTransform {
    var visible = false
    val pos = EliteVec3f()
    val quat = EliteQuatf()
}

class EliteEnemyRigSolver {
    val armR = EliteArmSolveResult()
    val armL = EliteArmSolveResult()
    val sword = EliteSwordTransform()

    private val fkR = EliteArmSolveResult()
    private val fkL = EliteArmSolveResult()
    private val ikR = EliteArmSolveResult()
    private val ikL = EliteArmSolveResult()
    private val fkSwordPos = EliteVec3f()
    private val fkSwordQuat = EliteQuatf()
    private val auSwordPos = EliteVec3f()
    private val auSwordQuat = EliteQuatf()
    private val targetR = EliteVec3f()
    private val targetL = EliteVec3f()

    private val tmpQ1 = EliteQuatf()
    private val tmpQ2 = EliteQuatf()
    private val tmpV1 = EliteVec3f()
    private val tmpV2 = EliteVec3f()
    private val tmpV3 = EliteVec3f()
    private val tmpDir = EliteVec3f()
    private val tmpPole = EliteVec3f()
    private val tmpElbow = EliteVec3f()

    private val shoulderR = EliteVec3f(EliteEnemyRigConstants.SHOULDER_X, EliteEnemyRigConstants.SHOULDER_Y, 0f)
    private val shoulderL = EliteVec3f(-EliteEnemyRigConstants.SHOULDER_X, EliteEnemyRigConstants.SHOULDER_Y, 0f)
    private val poleR = EliteVec3f(1f, -0.7f, -0.4f).normalize()
    private val poleL = EliteVec3f(-1f, -0.7f, -0.4f).normalize()

    private fun fkArm(rx: Float, ry: Float, rz: Float, elbow: Float, shoulder: EliteVec3f, out: EliteArmSolveResult) {
        out.upper.setFromEulerXYZ(rx, ry, rz)
        out.fore.setFromEulerXYZ(elbow, 0f, 0f)
        out.fist.set(0f, -EliteEnemyRigConstants.FOREARM, 0f)
            .applyQuat(out.fore)
        out.fist.y -= EliteEnemyRigConstants.UPPER_ARM
        out.fist.applyQuat(out.upper)
        out.fist.x += shoulder.x
        out.fist.y += shoulder.y
        out.fist.z += shoulder.z
    }

    private fun solveArm(shoulder: EliteVec3f, polePref: EliteVec3f, target: EliteVec3f, out: EliteArmSolveResult) {
        tmpDir.set(target.x - shoulder.x, target.y - shoulder.y, target.z - shoulder.z)
        val d = min(max(tmpDir.length(), 0.2f * EliteEnemyRigConstants.U), EliteEnemyRigConstants.REACH * 0.999f)
        tmpDir.normalize()
        val uLen = EliteEnemyRigConstants.UPPER_ARM
        val fLen = EliteEnemyRigConstants.FOREARM
        val along = (d * d + uLen * uLen - fLen * fLen) / (2f * d)
        val h = sqrt(max(uLen * uLen - along * along, 0f))

        val poleDot = polePref.dot(tmpDir)
        tmpPole.set(
            polePref.x - tmpDir.x * poleDot,
            polePref.y - tmpDir.y * poleDot,
            polePref.z - tmpDir.z * poleDot
        )
        if (tmpPole.lengthSq() < 1e-6f) {
            tmpPole.set(0f, 0f, -1f)
        }
        tmpPole.normalize()

        tmpElbow.set(
            shoulder.x + tmpDir.x * along + tmpPole.x * h,
            shoulder.y + tmpDir.y * along + tmpPole.y * h,
            shoulder.z + tmpDir.z * along + tmpPole.z * h
        )
        tmpV1.set(tmpElbow.x - shoulder.x, tmpElbow.y - shoulder.y, tmpElbow.z - shoulder.z).normalize()
        out.upper.setFromUnitVectors(0f, -1f, 0f, tmpV1.x, tmpV1.y, tmpV1.z)

        out.fist.set(
            shoulder.x + tmpDir.x * d,
            shoulder.y + tmpDir.y * d,
            shoulder.z + tmpDir.z * d
        )
        tmpQ1.copyFrom(out.upper).invertSelf()
        tmpV2.set(out.fist.x - tmpElbow.x, out.fist.y - tmpElbow.y, out.fist.z - tmpElbow.z)
            .normalize()
            .applyQuat(tmpQ1)
        out.fore.setFromUnitVectors(0f, -1f, 0f, tmpV2.x, tmpV2.y, tmpV2.z)
    }

    fun solve(p: EliteEnemyPose) {
        fkArm(p.armRRx, p.armRRy, p.armRRz, p.elbowR, shoulderR, fkR)
        fkArm(p.armLRx, p.armLRy, p.armLRz, p.elbowL, shoulderL, fkL)

        if (p.socket != EliteSwordSocket.HAND) {
            armR.upper.copyFrom(fkR.upper)
            armR.fore.copyFrom(fkR.fore)
            armR.fist.copyFrom(fkR.fist)
            armL.upper.copyFrom(fkL.upper)
            armL.fore.copyFrom(fkL.fore)
            armL.fist.copyFrom(fkL.fist)
            sword.visible = false
            return
        }

        tmpQ1.setFromEulerXYZ(p.swordRx, 0f, p.swordRz)
        fkSwordQuat.copyFrom(fkR.upper).mulRight(fkR.fore).mulRight(tmpQ1)
        tmpV3.set(0f, -EliteEnemyRigConstants.GRIP_TOP, 0f).applyQuat(fkSwordQuat)
        fkSwordPos.set(fkR.fist.x + tmpV3.x, fkR.fist.y + tmpV3.y, fkR.fist.z + tmpV3.z)

        val w = p.twoHand.coerceIn(0f, 1f)
        if (w <= 0.001f) {
            armR.upper.copyFrom(fkR.upper)
            armR.fore.copyFrom(fkR.fore)
            armR.fist.copyFrom(fkR.fist)
            armL.upper.copyFrom(fkL.upper)
            armL.fore.copyFrom(fkL.fore)
            armL.fist.copyFrom(fkL.fist)
            sword.visible = true
            sword.pos.copyFrom(fkSwordPos)
            sword.quat.copyFrom(fkSwordQuat)
            return
        }

        auSwordPos.set(
            p.gripX * EliteEnemyRigConstants.U,
            p.gripY * EliteEnemyRigConstants.U,
            p.gripZ * EliteEnemyRigConstants.U
        )
        tmpQ2.setFromAxisAngleY(p.bladeT)
        auSwordQuat.setFromEulerYXZ(p.bladeP, p.bladeY, p.bladeR).mulRight(tmpQ2)

        sword.visible = true
        sword.pos.lerpFrom(fkSwordPos, auSwordPos, w)
        sword.quat.slerpFrom(fkSwordQuat, auSwordQuat, w)

        tmpV1.set(0f, EliteEnemyRigConstants.GRIP_TOP, 0f).applyQuat(sword.quat)
        targetR.set(sword.pos.x + tmpV1.x, sword.pos.y + tmpV1.y, sword.pos.z + tmpV1.z)

        tmpV2.set(0f, EliteEnemyRigConstants.GRIP_LOW, 0f).applyQuat(sword.quat)
        targetL.set(sword.pos.x + tmpV2.x, sword.pos.y + tmpV2.y, sword.pos.z + tmpV2.z)

        solveArm(shoulderR, poleR, targetR, ikR)
        solveArm(shoulderL, poleL, targetL, ikL)

        armR.upper.slerpFrom(fkR.upper, ikR.upper, w)
        armR.fore.slerpFrom(fkR.fore, ikR.fore, w)
        armR.fist.lerpFrom(fkR.fist, ikR.fist, w)

        armL.upper.slerpFrom(fkL.upper, ikL.upper, w)
        armL.fore.slerpFrom(fkL.fore, ikL.fore, w)
        armL.fist.lerpFrom(fkL.fist, ikL.fist, w)
    }
}
