package com.dragonking.android.entities.bosses.vorak.animations

import com.dragonking.android.entities.bosses.vorak.VorakAnimationId
import com.dragonking.android.entities.bosses.vorak.VorakModelData
import com.dragonking.android.entities.bosses.vorak.VorakPose
import com.dragonking.android.entities.bosses.vorak.VorakRigRuntime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

sealed class VorakVfxEvent {
    data class Shockwave(
        val x: Float,
        val z: Float,
        val maxRadius: Float,
        val duration: Float
    ) : VorakVfxEvent()

    data class ImpactBurst(
        val x: Float,
        val y: Float,
        val z: Float,
        val count: Int,
        val colorRgb: Int,
        val speedScale: Float
    ) : VorakVfxEvent()
}

data class VorakAnimationRuntime(
    var current: VorakAnimationId = VorakAnimationId.IDLE,
    var elapsed: Float = 0f,
    var totalTime: Float = 0f,
    var phase: Int = 1,
    val firedEvents: MutableSet<String> = mutableSetOf(),
    var stepIndex: Int = -1,
    var twoHandBlend: Float = 0f
)

fun interface VorakAnimationEvaluator {
    fun evaluate(ctx: VorakAnimationStepContext)
}

class VorakAnimationStepContext(
    val rig: VorakRigRuntime,
    val rt: VorakAnimationRuntime,
    val pose: VorakPose,
    val vfxOut: MutableList<VorakVfxEvent>?
) {
    var t: Float = 0f
    var p: Float = 0f
    var duration: Float = 1f
    var phaseBoost: Float = 1f
}

/**
 * Exact procedural port of all 13 VORAK animations (`Bosses/Vorak/Animations/{movement,combat,reactions,index}.ts`
 * and `Bosses/Vorak/animateVorak.ts`).
 */
object VorakAnimations {
    fun lerpNum(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    inline fun fireOnce(rt: VorakAnimationRuntime, key: String, block: () -> Unit) {
        if (rt.firedEvents.add(key)) {
            block()
        }
    }

    /** A: Idle — slow ominous breathing, pulsing crimson core, grounded stance */
    val evalIdle = VorakAnimationEvaluator { ctx ->
        val t = ctx.t
        val breath = sin(t * 2.0f)
        val p = ctx.pose
        p.pelvisY = 2.42f + breath * 0.04f
        p.torsoRx = 0.05f + breath * 0.03f
        p.headRx = 0.03f - breath * 0.02f
        p.headRy = sin(t * 0.7f) * 0.14f
        p.lArmRx = -0.18f + breath * 0.04f
        p.rArmRx = 0.06f - breath * 0.03f
        p.rArmRz = 0.12f
        p.rForeRx = -0.24f
        p.rHandRx = 0.18f
        val flicker = if (sin(t * 17f) > 0.96f) 0.55f else 0f
        p.coreIntensity = (1.7f + (breath * 0.5f + 0.5f) * 1.1f + flicker) * ctx.phaseBoost
        p.fragSpread = if (ctx.rt.phase == 2) 0.25f else 0f
    }

    /** B: Awakening — dormant kneel -> head lift -> eyes & core ignite -> rise with hammer */
    val evalAwakening = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val headLift = smooth((pVal - 0.12f) / 0.35f)
        val coreIgnite = smooth((pVal - 0.35f) / 0.32f)
        val hammerLift = smooth((pVal - 0.55f) / 0.42f)
        val pose = ctx.pose
        pose.pelvisY = lerpNum(2.14f, 2.42f, hammerLift)
        pose.torsoRx = lerpNum(0.38f, 0.04f, hammerLift)
        pose.headRx = lerpNum(0.58f, 0.02f, headLift)
        pose.lArmRx = lerpNum(0.14f, -0.18f, hammerLift)
        pose.rArmRx = lerpNum(0.34f, 0.06f, hammerLift)
        pose.rArmRz = lerpNum(-0.15f, 0.12f, hammerLift)
        pose.rForeRx = lerpNum(-0.08f, -0.24f, hammerLift)
        pose.rHandRx = lerpNum(0.45f, 0.18f, hammerLift)
        pose.lThighRx = lerpNum(-0.28f, -0.06f, hammerLift)
        pose.lShinRx = lerpNum(0.52f, 0.12f, hammerLift)
        pose.eyeIntensity = smooth((pVal - 0.24f) / 0.22f) * 3.4f
        pose.coreIntensity = coreIgnite * 3.6f
        pose.veinIntensity = coreIgnite * 1.6f
        if (pVal > 0.46f) {
            fireOnce(ctx.rt, "awaken_pulse") {
                ctx.vfxOut?.add(VorakVfxEvent.Shockwave(0f, 0f, 3.2f, 0.7f))
            }
        }
    }

    /** C: Walk — heavy intimidating armored stride with ground impact dust */
    val evalWalk = VorakAnimationEvaluator { ctx ->
        val cyc = (ctx.t / ctx.duration) * (PI.toFloat() * 2f)
        val s = sin(cyc)
        val c = cos(cyc)
        val pose = ctx.pose
        pose.pelvisY = 2.42f - abs(s) * 0.1f
        pose.pelvisRz = s * 0.06f
        pose.torsoRy = -s * 0.1f
        pose.torsoRx = 0.1f
        pose.lThighRx = s * 0.46f
        pose.lShinRx = max(0.06f, -c * 0.48f)
        pose.rThighRx = -s * 0.46f
        pose.rShinRx = max(0.06f, c * 0.48f)
        pose.lArmRx = -s * 0.32f - 0.12f
        pose.rArmRx = s * 0.22f + 0.06f
        pose.rArmRz = 0.12f
        val stepIdx = floor((ctx.t / ctx.duration) * 2f).toInt()
        if (stepIdx != ctx.rt.stepIndex) {
            ctx.rt.stepIndex = stepIdx
            val footX = if (stepIdx % 2 == 0) -0.58f else 0.58f
            ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(footX, 0.08f, 0.15f, 6, 0x8A141C, 1.4f))
        }
    }

    /** D: Charge — forward-leaning unstoppable juggernaut rush */
    val evalCharge = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val recover = smooth((pVal - 0.78f) / 0.22f)
        val run = 1f - recover
        val cyc = ctx.t * 8.5f
        val s = sin(cyc)
        val pose = ctx.pose
        pose.torsoRx = lerpNum(0.42f, 0.05f, recover)
        pose.pelvisY = 2.28f + abs(s) * 0.12f * run + recover * 0.14f
        pose.pelvisZ = sin(pVal * PI.toFloat()) * 0.55f
        pose.lThighRx = s * 0.72f * run
        pose.rThighRx = -s * 0.72f * run
        pose.lShinRx = max(0.12f, -cos(cyc) * 0.65f) * run
        pose.rShinRx = max(0.12f, cos(cyc) * 0.65f) * run
        pose.lArmRx = (-0.5f - s * 0.45f) * run - 0.18f * recover
        pose.rArmRx = (-0.55f + s * 0.25f) * run + 0.06f * recover
        pose.rArmRz = 0.12f
        pose.coreIntensity = (3.4f * run + 2.0f * recover) * ctx.phaseBoost
        if (pVal > 0.22f && pVal < 0.75f) {
            val stepIdx = floor(ctx.t * 4.2f).toInt()
            if (stepIdx != ctx.rt.stepIndex) {
                ctx.rt.stepIndex = stepIdx
                val fx = if (stepIdx % 2 == 0) -0.6f else 0.6f
                ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(fx, 0.08f, pose.pelvisZ, 8, 0xD91A28, 2.0f))
            }
        }
    }

    /** E: Hammer Strike — central-axis two-handed overhead smash */
    val evalBasicAttack = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val pose = ctx.pose
        pose.useCenterWeapon = pVal < 0.92f
        pose.centerX = 0f
        if (pVal < 0.34f) {
            val k = smooth(pVal / 0.34f)
            pose.pelvisY = lerpNum(2.42f, 2.48f, k)
            pose.torsoRx = lerpNum(0.04f, -0.44f, k)
            pose.centerY = lerpNum(1.28f, 2.18f, k)
            pose.centerZ = lerpNum(1.28f, 1.18f, k)
            pose.centerRx = lerpNum(0.25f, -0.22f, k)
            pose.coreIntensity = lerpNum(2.1f, 3.8f, k) * ctx.phaseBoost
        } else if (pVal < 0.48f) {
            val k = smooth((pVal - 0.34f) / 0.14f)
            pose.pelvisY = lerpNum(2.48f, 1.94f, k)
            pose.pelvisZ = lerpNum(0f, 0.18f, k)
            pose.torsoRx = lerpNum(-0.44f, 0.88f, k)
            pose.centerY = lerpNum(2.18f, 0.92f, k)
            pose.centerZ = lerpNum(1.18f, 1.68f, k)
            pose.centerRx = lerpNum(-0.22f, 0.92f, k)
            pose.lThighRx = lerpNum(-0.06f, -0.58f, k)
            pose.lShinRx = lerpNum(0.12f, 1.02f, k)
            pose.rThighRx = lerpNum(0.06f, -0.4f, k)
            pose.rShinRx = lerpNum(0.08f, 0.82f, k)
            pose.coreIntensity = 4.2f * ctx.phaseBoost
        } else if (pVal < 0.7f) {
            pose.pelvisY = 1.94f
            pose.pelvisZ = 0.18f
            pose.torsoRx = 0.88f
            pose.centerY = 0.92f
            pose.centerZ = 1.68f
            pose.centerRx = 0.92f
            pose.lThighRx = -0.58f
            pose.lShinRx = 1.02f
            pose.rThighRx = -0.4f
            pose.rShinRx = 0.82f
            pose.coreIntensity = 4.4f * ctx.phaseBoost
            if (pVal > 0.49f) {
                fireOnce(ctx.rt, "basic_hit") {
                    ctx.rig.updateTransforms(ctx.rt.twoHandBlend)
                    val sz = ctx.rig.strikeFaceWorld.z
                    ctx.vfxOut?.add(VorakVfxEvent.Shockwave(0f, sz, 3.2f, 0.55f))
                    ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(0f, 0.08f, sz, 16, 0xE61C2C, 2.9f))
                }
            }
        } else {
            val k = smooth((pVal - 0.7f) / 0.3f)
            pose.pelvisY = lerpNum(1.94f, 2.42f, k)
            pose.pelvisZ = lerpNum(0.18f, 0f, k)
            pose.torsoRx = lerpNum(0.88f, 0.04f, k)
            pose.centerY = lerpNum(0.92f, 1.28f, k)
            pose.centerZ = lerpNum(1.68f, 1.28f, k)
            pose.centerRx = lerpNum(0.92f, 0.25f, k)
            pose.lThighRx = lerpNum(-0.58f, -0.06f, k)
            pose.lShinRx = lerpNum(1.02f, 0.12f, k)
            pose.rThighRx = lerpNum(-0.4f, 0.06f, k)
            pose.rShinRx = lerpNum(0.82f, 0.08f, k)
        }
    }

    /** F: Ground Slam — heavy earth-shattering two-handed slam with charge tremble */
    val evalGroundSlam = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val t = ctx.t
        val pose = ctx.pose
        pose.useCenterWeapon = pVal < 0.94f
        pose.centerX = 0f
        if (pVal < 0.32f) {
            val k = smooth(pVal / 0.32f)
            pose.pelvisY = lerpNum(2.42f, 2.56f, k)
            pose.torsoRx = lerpNum(0.04f, -0.54f, k)
            pose.centerY = lerpNum(1.28f, 2.28f, k)
            pose.centerZ = lerpNum(1.28f, 1.16f, k)
            pose.centerRx = lerpNum(0.25f, -0.28f, k)
            pose.coreIntensity = lerpNum(2.2f, 4.6f, k) * ctx.phaseBoost
        } else if (pVal < 0.46f) {
            pose.pelvisY = 2.56f + sin(t * 32f) * 0.025f
            pose.torsoRx = -0.54f
            pose.centerY = 2.28f
            pose.centerZ = 1.16f
            pose.centerRx = -0.28f + sin(t * 28f) * 0.03f
            pose.coreIntensity = 5.0f * ctx.phaseBoost
        } else if (pVal < 0.58f) {
            val k = smooth((pVal - 0.46f) / 0.12f)
            pose.pelvisY = lerpNum(2.56f, 1.9f, k)
            pose.pelvisZ = lerpNum(0f, 0.22f, k)
            pose.torsoRx = lerpNum(-0.54f, 0.9f, k)
            pose.centerY = lerpNum(2.28f, 0.9f, k)
            pose.centerZ = lerpNum(1.16f, 1.68f, k)
            pose.centerRx = lerpNum(-0.28f, 0.9f, k)
            pose.lThighRx = -0.62f * k
            pose.lShinRx = 1.08f * k
            pose.rThighRx = -0.44f * k
            pose.rShinRx = 0.88f * k
            pose.coreIntensity = 5.5f * ctx.phaseBoost
        } else if (pVal < 0.78f) {
            pose.pelvisY = 1.9f
            pose.pelvisZ = 0.22f
            pose.torsoRx = 0.9f
            pose.centerY = 0.9f
            pose.centerZ = 1.68f
            pose.centerRx = 0.9f
            pose.lThighRx = -0.62f
            pose.lShinRx = 1.08f
            pose.rThighRx = -0.44f
            pose.rShinRx = 0.88f
            pose.coreIntensity = 5.5f * ctx.phaseBoost
            if (pVal > 0.59f) {
                fireOnce(ctx.rt, "slam_impact") {
                    ctx.rig.updateTransforms(ctx.rt.twoHandBlend)
                    val sz = ctx.rig.strikeFaceWorld.z
                    ctx.vfxOut?.add(VorakVfxEvent.Shockwave(0f, sz, 6.5f, 0.85f))
                    ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(0f, 0.08f, sz, 26, 0xFF1E2D, 4.5f))
                }
            }
        } else {
            val k = smooth((pVal - 0.78f) / 0.22f)
            pose.pelvisY = lerpNum(1.9f, 2.42f, k)
            pose.pelvisZ = lerpNum(0.22f, 0f, k)
            pose.torsoRx = lerpNum(0.9f, 0.04f, k)
            pose.centerY = lerpNum(0.9f, 1.28f, k)
            pose.centerZ = lerpNum(1.68f, 1.28f, k)
            pose.centerRx = lerpNum(0.9f, 0.25f, k)
            pose.lThighRx = lerpNum(-0.62f, -0.06f, k)
            pose.lShinRx = lerpNum(1.08f, 0.12f, k)
            pose.rThighRx = lerpNum(-0.44f, 0.06f, k)
            pose.rShinRx = lerpNum(0.88f, 0.08f, k)
        }
    }

    /** G: Hammer Sweep — full-body two-handed horizontal cleave with forward back bend */
    val evalHorizontalSweep = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val pose = ctx.pose
        val halfPi = (PI * 0.5).toFloat()
        pose.useCenterWeapon = pVal < 0.92f
        if (pVal < 0.34f) {
            val k = smooth(pVal / 0.34f)
            pose.pelvisY = lerpNum(2.42f, 2.18f, k)
            pose.pelvisZ = lerpNum(0f, -0.1f, k)
            pose.pelvisRy = lerpNum(0f, 0.3f, k)
            pose.torsoRy = lerpNum(0f, 0.64f, k)
            pose.torsoRx = lerpNum(0.04f, 0.6f, k)
            pose.headRy = lerpNum(0f, -0.38f, k)
            pose.centerX = lerpNum(0f, 0.18f, k)
            pose.centerY = lerpNum(1.28f, 1.12f, k)
            pose.centerZ = lerpNum(1.28f, 1.64f, k)
            pose.centerRx = lerpNum(0.25f, 0.9f, k)
            pose.centerRz = lerpNum(0f, -0.68f, k)
            pose.centerSpinY = lerpNum(0f, -halfPi, k)
            pose.lThighRx = lerpNum(-0.06f, -0.26f, k)
            pose.lShinRx = lerpNum(0.12f, 0.48f, k)
            pose.rThighRx = lerpNum(0.06f, 0.2f, k)
            pose.rShinRx = lerpNum(0.08f, 0.32f, k)
            pose.coreIntensity = lerpNum(2.2f, 4.0f, k) * ctx.phaseBoost
        } else if (pVal < 0.58f) {
            val k = smooth((pVal - 0.34f) / 0.24f)
            pose.pelvisY = lerpNum(2.18f, 2.12f, k)
            pose.pelvisZ = lerpNum(-0.1f, 0.24f, k)
            pose.pelvisRy = lerpNum(0.3f, -0.3f, k)
            pose.torsoRy = lerpNum(0.64f, -0.64f, k)
            pose.torsoRx = lerpNum(0.6f, 0.68f, k)
            pose.headRy = lerpNum(-0.38f, 0.48f, k)
            pose.centerX = lerpNum(0.18f, -0.14f, k)
            pose.centerY = lerpNum(1.12f, 1.08f, k)
            pose.centerZ = 1.66f
            pose.centerRx = lerpNum(0.9f, 0.86f, k)
            pose.centerRz = lerpNum(-0.68f, 0.68f, k)
            pose.centerSpinY = -halfPi
            pose.lThighRx = lerpNum(-0.26f, -0.4f, k)
            pose.lShinRx = lerpNum(0.48f, 0.72f, k)
            pose.rThighRx = lerpNum(0.2f, 0.26f, k)
            pose.rShinRx = lerpNum(0.32f, 0.36f, k)
            pose.coreIntensity = 4.9f * ctx.phaseBoost
            fun spawnSweepSpark(key: String, count: Int) {
                fireOnce(ctx.rt, key) {
                    ctx.rig.updateTransforms(ctx.rt.twoHandBlend)
                    val s = ctx.rig.strikeFaceWorld
                    ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(s.x, s.y, s.z, count, 0xE61C2C, 3.0f))
                }
            }
            if (pVal > 0.41f) spawnSweepSpark("sweep_arc_1", 8)
            if (pVal > 0.47f) spawnSweepSpark("sweep_arc_2", 14)
            if (pVal > 0.53f) spawnSweepSpark("sweep_arc_3", 10)
        } else if (pVal < 0.72f) {
            val k = smooth((pVal - 0.58f) / 0.14f)
            pose.pelvisY = 2.12f
            pose.pelvisZ = 0.24f
            pose.pelvisRy = lerpNum(-0.3f, -0.34f, k)
            pose.torsoRy = lerpNum(-0.64f, -0.68f, k)
            pose.torsoRx = 0.68f
            pose.headRy = 0.52f
            pose.centerX = -0.14f
            pose.centerY = 1.08f
            pose.centerZ = 1.66f
            pose.centerRx = 0.86f
            pose.centerRz = lerpNum(0.68f, 0.74f, k)
            pose.centerSpinY = -halfPi
            pose.lThighRx = -0.4f
            pose.lShinRx = 0.72f
            pose.rThighRx = 0.26f
            pose.rShinRx = 0.36f
            pose.coreIntensity = 4.2f * ctx.phaseBoost
        } else {
            val k = smooth((pVal - 0.72f) / 0.28f)
            pose.pelvisY = lerpNum(2.12f, 2.42f, k)
            pose.pelvisZ = lerpNum(0.24f, 0f, k)
            pose.pelvisRy = lerpNum(-0.34f, 0f, k)
            pose.torsoRy = lerpNum(-0.68f, 0f, k)
            pose.torsoRx = lerpNum(0.68f, 0.04f, k)
            pose.headRy = lerpNum(0.52f, 0f, k)
            pose.centerX = lerpNum(-0.14f, 0f, k)
            pose.centerY = lerpNum(1.08f, 1.28f, k)
            pose.centerZ = lerpNum(1.66f, 1.28f, k)
            pose.centerRx = lerpNum(0.86f, 0.25f, k)
            pose.centerRz = lerpNum(0.74f, 0f, k)
            pose.centerSpinY = lerpNum(-halfPi, 0f, k)
            pose.lThighRx = lerpNum(-0.4f, -0.06f, k)
            pose.lShinRx = lerpNum(0.72f, 0.12f, k)
            pose.rThighRx = lerpNum(0.26f, 0.06f, k)
            pose.rShinRx = lerpNum(0.36f, 0.08f, k)
        }
    }

    /** H: Stomp — crushing armored foot slam with shockwave */
    val evalStomp = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val pose = ctx.pose
        if (pVal < 0.42f) {
            val k = smooth(pVal / 0.42f)
            pose.pelvisY = lerpNum(2.42f, 2.52f, k)
            pose.pelvisRz = lerpNum(0f, 0.12f, k)
            pose.lThighRx = lerpNum(-0.06f, -1.18f, k)
            pose.lShinRx = lerpNum(0.12f, 1.05f, k)
            pose.torsoRx = -0.14f * k
        } else if (pVal < 0.58f) {
            val k = smooth((pVal - 0.42f) / 0.16f)
            pose.pelvisY = lerpNum(2.52f, 2.24f, k)
            pose.lThighRx = lerpNum(-1.18f, 0.08f, k)
            pose.lShinRx = lerpNum(1.05f, 0.12f, k)
            pose.torsoRx = lerpNum(-0.14f, 0.24f, k)
            pose.coreIntensity = 4.0f * ctx.phaseBoost
            if (pVal > 0.54f) {
                fireOnce(ctx.rt, "stomp_hit") {
                    ctx.vfxOut?.add(VorakVfxEvent.Shockwave(-0.58f, 0.3f, 3.8f, 0.65f))
                    ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(-0.58f, 0.1f, 0.3f, 14, 0xE61C2C, 2.8f))
                }
            }
        } else {
            val k = smooth((pVal - 0.58f) / 0.42f)
            pose.pelvisY = lerpNum(2.24f, 2.42f, k)
            pose.torsoRx = lerpNum(0.24f, 0.04f, k)
        }
    }

    /** I: Defend — two-handed diagonal warhammer guard brace */
    val evalDefend = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val guardIn = smooth(pVal / 0.22f)
        val guardOut = smooth((pVal - 0.78f) / 0.22f)
        val hold = guardIn * (1f - guardOut)
        val pose = ctx.pose
        pose.useCenterWeapon = hold > 0.08f
        pose.centerX = 0f
        pose.centerY = 1.06f
        pose.centerZ = 1.12f
        pose.centerRx = 0.24f
        pose.centerRz = 0.88f * hold
        pose.pelvisY = 2.42f - 0.16f * hold
        pose.torsoRx = 0.16f * hold
        if (pVal > 0.42f) {
            fireOnce(ctx.rt, "defend_spark_1") {
                ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(0.1f, 2.9f, 1.2f, 9, 0xD8D0CC, 2.2f))
            }
        }
        if (pVal > 0.64f) {
            fireOnce(ctx.rt, "defend_spark_2") {
                ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(-0.2f, 2.7f, 1.2f, 7, 0xE61C2C, 1.9f))
            }
        }
    }

    /** J: Hit Reaction — brief armored recoil with core flicker */
    val evalHit = VorakAnimationEvaluator { ctx ->
        val recoil = sin(ctx.p * PI.toFloat())
        val pose = ctx.pose
        pose.pelvisZ = -0.26f * recoil
        pose.torsoRx = -0.28f * recoil
        pose.torsoRy = 0.26f * recoil
        pose.headRx = -0.35f * recoil
        pose.lArmRx = -0.18f - 0.45f * recoil
        pose.rArmRx = -0.32f + 0.35f * recoil
        pose.coreIntensity = (if (sin(ctx.t * 48f) > 0f) 0.5f else 3.2f) * ctx.phaseBoost
    }

    /** K: Stagger — heavy balance break with unstable core surge */
    val evalStagger = VorakAnimationEvaluator { ctx ->
        val bend = sin(ctx.p * PI.toFloat())
        val wobble = sin(ctx.t * 14f) * 0.08f * bend
        val pose = ctx.pose
        pose.pelvisY = 2.42f - 0.32f * bend
        pose.pelvisRz = wobble
        pose.torsoRx = 0.46f * bend
        pose.headRx = 0.42f * bend
        pose.rArmRx = lerpNum(-0.32f, 0.38f, bend)
        pose.lArmRx = lerpNum(-0.18f, 0.34f, bend)
        pose.coreIntensity = (0.4f + abs(sin(ctx.t * 28f)) * 2.8f) * ctx.phaseBoost
        pose.veinIntensity = 0.5f + abs(cos(ctx.t * 24f)) * 1.4f
    }

    /** L: Phase II Transition — abyssal roar, shockwave eruption, expanded fragments */
    val evalPhaseTransition = VorakAnimationEvaluator { ctx ->
        ctx.rt.phase = 2
        val pVal = ctx.p
        val chargeUp = smooth(pVal / 0.38f)
        val roar = smooth((pVal - 0.38f) / 0.25f) * (1f - smooth((pVal - 0.78f) / 0.22f))
        val pose = ctx.pose
        pose.pelvisY = 2.42f - 0.16f * chargeUp + 0.2f * roar
        pose.torsoRx = 0.26f * chargeUp - 0.52f * roar
        pose.headRx = 0.28f * chargeUp - 0.62f * roar
        pose.lArmRx = -0.2f - 0.9f * roar
        pose.lArmRz = 0.14f + 0.95f * roar
        pose.rArmRx = -0.3f - 1.1f * roar
        pose.rArmRz = -0.14f - 0.85f * roar
        pose.coreIntensity = 2.5f + chargeUp * 3.5f + roar * 2.5f
        pose.eyeIntensity = 3.2f + roar * 2.8f
        pose.veinIntensity = 1.6f + roar * 2.6f
        pose.fragSpread = 0.25f + roar * 0.75f
        if (pVal > 0.45f) {
            fireOnce(ctx.rt, "phase_shockwave") {
                ctx.vfxOut?.add(VorakVfxEvent.Shockwave(0f, 0f, 7.2f, 1.0f))
                ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(0f, 2.2f, 0.5f, 22, 0xFF1A2A, 4.5f))
            }
        }
    }

    /** M: Death — permanent defeat, drops warhammer, powers down and collapses */
    val evalDeath = VorakAnimationEvaluator { ctx ->
        val pVal = ctx.p
        val kneel = smooth(pVal / 0.42f)
        val collapse = smooth((pVal - 0.46f) / 0.44f)
        val powerDown = 1f - smooth((pVal - 0.3f) / 0.55f)
        val flicker = if (pVal > 0.25f && pVal < 0.75f && sin(ctx.t * 36f) > 0.5f) 0.5f else 0f

        if (pVal > 0.24f) {
            fireOnce(ctx.rt, "drop_hammer") {
                ctx.rig.detachWeaponToRoot()
            }
        }

        val pose = ctx.pose
        pose.pelvisY = lerpNum(2.42f, 1.48f, kneel) - collapse * 0.96f
        pose.pelvisRx = collapse * 1.42f
        pose.pelvisRz = kneel * 0.14f + collapse * 0.18f
        pose.torsoRx = kneel * 0.48f + collapse * 0.15f
        pose.headRx = kneel * 0.5f + collapse * 0.22f
        pose.lArmRx = kneel * 0.4f - collapse * 0.6f
        pose.lArmRz = 0.2f + collapse * 0.65f
        pose.rArmRx = kneel * 0.35f - collapse * 0.75f
        pose.rArmRz = -0.2f - collapse * 0.55f
        pose.lThighRx = -kneel * 0.9f + collapse * 0.45f
        pose.lShinRx = kneel * 1.6f - collapse * 1.1f
        pose.rThighRx = -kneel * 0.55f + collapse * 0.2f
        pose.rShinRx = kneel * 1.1f - collapse * 0.7f
        pose.coreIntensity = max(0f, powerDown * 2.2f + flicker)
        pose.eyeIntensity = max(0f, powerDown * 2.8f + flicker)
        pose.veinIntensity = max(0f, powerDown * 1.2f)

        if (pVal > 0.85f) {
            fireOnce(ctx.rt, "death_thud") {
                ctx.vfxOut?.add(VorakVfxEvent.ImpactBurst(0f, 0.2f, 0.8f, 14, 0x551218, 2.2f))
            }
        }
    }

    val evaluators: Map<VorakAnimationId, VorakAnimationEvaluator> = mapOf(
        VorakAnimationId.IDLE to evalIdle,
        VorakAnimationId.AWAKENING to evalAwakening,
        VorakAnimationId.WALK to evalWalk,
        VorakAnimationId.CHARGE to evalCharge,
        VorakAnimationId.BASIC_ATTACK to evalBasicAttack,
        VorakAnimationId.GROUND_SLAM to evalGroundSlam,
        VorakAnimationId.HORIZONTAL_SWEEP to evalHorizontalSweep,
        VorakAnimationId.STOMP to evalStomp,
        VorakAnimationId.DEFEND to evalDefend,
        VorakAnimationId.HIT to evalHit,
        VorakAnimationId.STAGGER to evalStagger,
        VorakAnimationId.PHASE_TRANSITION to evalPhaseTransition,
        VorakAnimationId.DEATH to evalDeath
    )
}

/**
 * Zero-allocation animation driver matching `stepVorakAnimation` in `Bosses/Vorak/animateVorak.ts`.
 */
class VorakAnimationDriver(
    val rig: VorakRigRuntime = VorakRigRuntime(),
    initialAnimation: VorakAnimationId = VorakAnimationId.IDLE
) {
    val runtime = VorakAnimationRuntime(current = initialAnimation)
    private val scratchPose = VorakPose()
    private val stepCtx = VorakAnimationStepContext(rig, runtime, scratchPose, null)

    fun setAnimation(id: VorakAnimationId, resetElapsed: Boolean = true) {
        runtime.current = id
        if (resetElapsed) {
            runtime.elapsed = 0f
            runtime.firedEvents.clear()
            runtime.stepIndex = -1
        }
    }

    fun step(
        dt: Float,
        vfxOut: MutableList<VorakVfxEvent>? = null,
        onOneShotComplete: (() -> Unit)? = null
    ) {
        val anim = runtime.current
        runtime.elapsed += dt
        runtime.totalTime += dt

        val t = runtime.elapsed
        val p = min(1f, t / anim.durationSec)
        val phaseBoost = if (runtime.phase == 2) 1.45f else 1.0f

        scratchPose.resetToBase(phaseBoost)

        val ctx = VorakAnimationStepContext(rig, runtime, scratchPose, vfxOut).apply {
            this.t = t
            this.p = p
            this.duration = anim.durationSec
            this.phaseBoost = phaseBoost
        }
        val eval = VorakAnimations.evaluators[anim] ?: VorakAnimations.evalIdle
        eval.evaluate(ctx)

        val isActiveStrike =
            anim == VorakAnimationId.BASIC_ATTACK ||
                anim == VorakAnimationId.GROUND_SLAM ||
                anim == VorakAnimationId.HORIZONTAL_SWEEP ||
                anim == VorakAnimationId.STOMP
        val damp = 1f - exp(-dt * (if (isActiveStrike) 22f else 12f))

        rig.pelvisY = VorakAnimations.lerpNum(rig.pelvisY, scratchPose.pelvisY, damp)
        rig.pelvisZ = VorakAnimations.lerpNum(rig.pelvisZ, scratchPose.pelvisZ, damp)
        rig.pelvisRx = VorakAnimations.lerpNum(rig.pelvisRx, scratchPose.pelvisRx, damp)
        rig.pelvisRy = VorakAnimations.lerpNum(rig.pelvisRy, scratchPose.pelvisRy, damp)
        rig.pelvisRz = VorakAnimations.lerpNum(rig.pelvisRz, scratchPose.pelvisRz, damp)

        rig.torsoRx = VorakAnimations.lerpNum(rig.torsoRx, scratchPose.torsoRx, damp)
        rig.torsoRy = VorakAnimations.lerpNum(rig.torsoRy, scratchPose.torsoRy, damp)
        rig.torsoRz = VorakAnimations.lerpNum(rig.torsoRz, scratchPose.torsoRz, damp)
        rig.headRx = VorakAnimations.lerpNum(rig.headRx, scratchPose.headRx, damp)
        rig.headRy = VorakAnimations.lerpNum(rig.headRy, scratchPose.headRy, damp)

        rig.lArmRx = VorakAnimations.lerpNum(rig.lArmRx, scratchPose.lArmRx, damp)
        rig.lArmRz = VorakAnimations.lerpNum(rig.lArmRz, scratchPose.lArmRz, damp)
        rig.lForeRx = VorakAnimations.lerpNum(rig.lForeRx, scratchPose.lForeRx, damp)

        rig.rArmRx = VorakAnimations.lerpNum(rig.rArmRx, scratchPose.rArmRx, damp)
        rig.rArmRz = VorakAnimations.lerpNum(rig.rArmRz, scratchPose.rArmRz, damp)
        rig.rForeRx = VorakAnimations.lerpNum(rig.rForeRx, scratchPose.rForeRx, damp)
        rig.rHandRx = VorakAnimations.lerpNum(rig.rHandRx, scratchPose.rHandRx, damp)
        rig.weaponMountRy = VorakAnimations.lerpNum(rig.weaponMountRy, scratchPose.weaponMountRy, damp)
        rig.weaponMountRz = VorakAnimations.lerpNum(rig.weaponMountRz, scratchPose.weaponMountRz, damp)

        if (!rig.weaponDetached) {
            if (scratchPose.useCenterWeapon) {
                rig.attachWeaponToCenter()
                rig.centerX = VorakAnimations.lerpNum(rig.centerX, scratchPose.centerX, damp)
                rig.centerY = VorakAnimations.lerpNum(rig.centerY, scratchPose.centerY, damp)
                rig.centerZ = VorakAnimations.lerpNum(rig.centerZ, scratchPose.centerZ, damp)
                rig.centerRx = VorakAnimations.lerpNum(rig.centerRx, scratchPose.centerRx, damp)
                rig.centerRy = VorakAnimations.lerpNum(rig.centerRy, scratchPose.centerRy, damp)
                rig.centerRz = VorakAnimations.lerpNum(rig.centerRz, scratchPose.centerRz, damp)
                rig.warhammerSpinY = VorakAnimations.lerpNum(rig.warhammerSpinY, scratchPose.centerSpinY, damp)
            } else if (rig.weaponInCenter) {
                rig.attachWeaponToHand()
            }
        }

        val targetTwoHand = if (scratchPose.useCenterWeapon && !rig.weaponDetached) 1f else 0f
        runtime.twoHandBlend = VorakAnimations.lerpNum(runtime.twoHandBlend, targetTwoHand, damp)

        rig.lThighRx = VorakAnimations.lerpNum(rig.lThighRx, scratchPose.lThighRx, damp)
        rig.lShinRx = VorakAnimations.lerpNum(rig.lShinRx, scratchPose.lShinRx, damp)
        rig.rThighRx = VorakAnimations.lerpNum(rig.rThighRx, scratchPose.rThighRx, damp)
        rig.rShinRx = VorakAnimations.lerpNum(rig.rShinRx, scratchPose.rShinRx, damp)

        rig.coreIntensity = VorakAnimations.lerpNum(rig.coreIntensity, scratchPose.coreIntensity, damp)
        rig.eyeIntensity = VorakAnimations.lerpNum(rig.eyeIntensity, scratchPose.eyeIntensity, damp)
        rig.veinIntensity = VorakAnimations.lerpNum(rig.veinIntensity, scratchPose.veinIntensity, damp)
        rig.fragSpread = scratchPose.fragSpread

        val fragAlive = if (anim == VorakAnimationId.DEATH) max(0f, 1f - p * 1.4f) else 1f
        for (i in VorakModelData.floatingFragments.indices) {
            val spec = VorakModelData.floatingFragments[i]
            val hoverY = sin(runtime.totalTime * spec.speed + spec.phaseOffset) * 0.14f * fragAlive
            val spread = 1f + scratchPose.fragSpread
            rig.fragmentPos[i].set(
                spec.baseX * spread,
                spec.baseY * fragAlive + hoverY + (1f - fragAlive) * 0.35f,
                spec.baseZ * spread
            )
            rig.fragmentYaw[i] += dt * 0.45f * fragAlive
        }

        if (rig.weaponDetached) {
            if (rig.detachedWeaponPos.y > 0.55f) {
                rig.weaponDropVelocity.y -= 14f * dt
                rig.detachedWeaponPos.x += rig.weaponDropVelocity.x * dt
                rig.detachedWeaponPos.y += rig.weaponDropVelocity.y * dt
                rig.detachedWeaponPos.z += rig.weaponDropVelocity.z * dt
                rig.detachedWeaponRot.x = VorakAnimations.lerpNum(rig.detachedWeaponRot.x, (PI * 0.5).toFloat(), dt * 4f)
                rig.detachedWeaponRot.z = VorakAnimations.lerpNum(rig.detachedWeaponRot.z, 0.35f, dt * 4f)
            } else {
                rig.detachedWeaponPos.y = 0.55f
            }
        }

        rig.updateTransforms(runtime.twoHandBlend)

        if (!anim.loop && runtime.elapsed >= anim.durationSec && anim != VorakAnimationId.DEATH) {
            onOneShotComplete?.invoke()
        }
    }
}
