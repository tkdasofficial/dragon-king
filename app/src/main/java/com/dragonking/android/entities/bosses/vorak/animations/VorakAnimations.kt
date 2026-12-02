package com.dragonking.android.entities.bosses.vorak.animations

import com.dragonking.android.entities.bosses.vorak.VorakAnimationId
import com.dragonking.android.entities.bosses.vorak.VorakRigRuntime
import com.dragonking.android.entities.bosses.vorak.VorakVec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class VorakVfxEvent(
    val kind: String,
    val x: Float,
    val y: Float,
    val strength: Float = 1f
)

data class VorakAnimRuntime(
    var current: VorakAnimationId = VorakAnimationId.IDLE,
    var elapsed: Float = 0f,
    var phase: Int = 1,
    var twoHandBlend: Float = 0f
)

fun interface VorakAnimationEvaluator {
    fun evaluate(
        rig: VorakRigRuntime,
        progress: Float,
        runtime: VorakAnimRuntime,
        vfxOut: MutableList<VorakVfxEvent>?
    )
}

object VorakAnimations {
    val evaluators: Map<VorakAnimationId, VorakAnimationEvaluator> = mapOf(
        VorakAnimationId.IDLE to VorakAnimationEvaluator { rig, t, runtime, _ ->
            val bob = sin(t * 2f * PI.toFloat()) * 0.10f
            rig.pelvisY = 2.0f + bob
            rig.rootRx = 0.04f
            rig.torsoRx = 0.05f + sin(t * 2f * PI.toFloat()) * 0.03f
            rig.torsoRy = 0f
            rig.headRx = -0.04f
            rig.headRy = sin(t * 2f * PI.toFloat()) * 0.06f
            rig.leftArmRx = -0.15f + bob * 0.5f
            rig.leftArmRz = 0.30f
            rig.rightArmRx = -0.25f + bob * 0.5f
            rig.rightArmRz = -0.28f
            rig.leftLegRx = 0f
            rig.rightLegRx = 0f
            rig.weaponRx = 0.28f
            rig.weaponRy = 0f
            rig.weaponRz = -0.15f
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0f
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.AWAKENING to VorakAnimationEvaluator { rig, t, runtime, vfxOut ->
            val rise = min(1f, t * 1.4f)
            rig.pelvisY = 1.65f + rise * 0.45f
            rig.torsoRx = -0.35f * (1f - t) + 0.12f * sin(t * PI.toFloat())
            rig.headRx = -0.25f * sin(t * PI.toFloat())
            rig.leftArmRx = -0.9f * sin(t * PI.toFloat())
            rig.rightArmRx = -0.9f * sin(t * PI.toFloat())
            rig.leftArmRz = 0.45f
            rig.rightArmRz = -0.45f
            rig.weaponRx = -0.6f * sin(t * PI.toFloat())
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0f
            if (t in 0.45f..0.55f) {
                vfxOut?.add(VorakVfxEvent("AWAKENING_ROAR", 0f, rig.pelvisY, 1.2f))
            }
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.WALK to VorakAnimationEvaluator { rig, t, runtime, _ ->
            val a = t * 2f * PI.toFloat()
            val stride = sin(a)
            rig.pelvisY = 2.0f + kotlin.math.abs(cos(a)) * 0.14f
            rig.torsoRx = 0.10f
            rig.torsoRy = stride * 0.12f
            rig.leftLegRx = stride * 0.55f
            rig.rightLegRx = -stride * 0.55f
            rig.leftArmRx = -stride * 0.35f
            rig.rightArmRx = stride * 0.35f - 0.18f
            rig.leftArmRz = 0.28f
            rig.rightArmRz = -0.28f
            rig.weaponRx = 0.32f + stride * 0.15f
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0f
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.CHARGE to VorakAnimationEvaluator { rig, t, runtime, _ ->
            val a = t * 4f * PI.toFloat()
            val stride = sin(a)
            rig.pelvisY = 1.85f + kotlin.math.abs(cos(a)) * 0.18f
            rig.torsoRx = 0.32f
            rig.torsoRy = stride * 0.14f
            rig.headRx = -0.20f
            rig.leftLegRx = stride * 0.72f
            rig.rightLegRx = -stride * 0.72f
            rig.leftArmRx = -0.65f
            rig.rightArmRx = -0.55f
            rig.weaponRx = -1.10f
            rig.weaponRz = 0.1f
            rig.weaponInCenter = true
            rig.weaponDetached = false
            runtime.twoHandBlend = 0.6f
            syncWorldGrips(rig, centered = true)
        },
        VorakAnimationId.BASIC_ATTACK to VorakAnimationEvaluator { rig, t, runtime, vfxOut ->
            val swing = if (t < 0.38f) {
                -1.25f * (t / 0.38f)
            } else if (t < 0.65f) {
                -1.25f + 2.55f * ((t - 0.38f) / 0.27f)
            } else {
                1.30f * (1f - (t - 0.65f) / 0.35f)
            }
            rig.pelvisY = 2.0f
            rig.torsoRx = swing * 0.18f
            rig.torsoRy = -swing * 0.25f
            rig.rightArmRx = swing
            rig.leftArmRx = -0.35f
            rig.weaponRx = swing * 1.15f
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0.2f
            if (t in 0.52f..0.60f) {
                vfxOut?.add(VorakVfxEvent("STRIKE_ARC", rig.strikeFaceWorld.x, rig.strikeFaceWorld.y, 1.0f))
            }
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.GROUND_SLAM to VorakAnimationEvaluator { rig, t, runtime, vfxOut ->
            val overhead = when {
                t < 0.32f -> -1.75f * (t / 0.32f)
                t < 0.50f -> -1.75f + 3.20f * ((t - 0.32f) / 0.18f)
                else -> 1.45f * (1f - ((t - 0.50f) / 0.50f))
            }
            rig.pelvisY = if (t < 0.35f) 2.15f else if (t < 0.55f) 1.78f else 2.0f
            rig.torsoRx = overhead * 0.22f
            rig.torsoRy = 0f
            rig.leftArmRx = overhead - 0.25f
            rig.rightArmRx = overhead - 0.25f
            rig.leftArmRz = 0.08f
            rig.rightArmRz = -0.08f
            rig.weaponRx = overhead * 1.25f
            rig.weaponCenterOffsetY = if (t < 0.45f) 0.4f else -0.5f
            rig.weaponInCenter = true
            rig.weaponDetached = false
            runtime.twoHandBlend = 1.0f
            if (t in 0.46f..0.54f) {
                vfxOut?.add(VorakVfxEvent("GROUND_SLAM_SHOCKWAVE", rig.strikeFaceWorld.x, 0f, 1.6f))
            }
            syncWorldGrips(rig, centered = true)
        },
        VorakAnimationId.HORIZONTAL_SWEEP to VorakAnimationEvaluator { rig, t, runtime, vfxOut ->
            val sweep = sin((t - 0.3f) * PI.toFloat() * 1.35f)
            rig.pelvisY = 1.95f
            rig.torsoRy = sweep * 0.85f
            rig.rightArmRx = -0.55f
            rig.rightArmRz = -0.45f + sweep * 0.6f
            rig.leftArmRx = -0.55f
            rig.weaponRx = -0.4f
            rig.weaponRy = sweep * 1.3f
            rig.weaponRz = 1.15f
            rig.weaponInCenter = true
            rig.weaponDetached = false
            runtime.twoHandBlend = 0.85f
            if (t in 0.45f..0.55f) {
                vfxOut?.add(VorakVfxEvent("SWEEP_CLEAVE", rig.strikeFaceWorld.x, rig.strikeFaceWorld.y, 1.2f))
            }
            syncWorldGrips(rig, centered = true)
        },
        VorakAnimationId.STOMP to VorakAnimationEvaluator { rig, t, runtime, vfxOut ->
            val lift = sin(min(1f, t * 2f) * PI.toFloat())
            rig.pelvisY = 2.0f + lift * 0.35f
            rig.rightLegRx = if (t < 0.5f) -lift * 0.9f else 0.25f * (1f - t)
            rig.torsoRx = -0.15f * lift
            rig.leftArmRz = 0.45f
            rig.rightArmRz = -0.45f
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0f
            if (t in 0.52f..0.62f) {
                vfxOut?.add(VorakVfxEvent("STOMP_QUAKE", 0f, 0f, 1.3f))
            }
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.DEFEND to VorakAnimationEvaluator { rig, t, runtime, _ ->
            rig.pelvisY = 1.85f
            rig.torsoRx = 0.14f
            rig.torsoRy = -0.2f
            rig.leftArmRx = -0.85f
            rig.rightArmRx = -0.85f
            rig.weaponRx = -0.15f
            rig.weaponRz = 0.95f
            rig.weaponInCenter = true
            rig.weaponDetached = false
            runtime.twoHandBlend = 0.9f
            syncWorldGrips(rig, centered = true)
        },
        VorakAnimationId.HIT to VorakAnimationEvaluator { rig, t, runtime, _ ->
            val flinch = sin(t * PI.toFloat())
            rig.pelvisY = 2.0f - flinch * 0.08f
            rig.torsoRx = -0.28f * flinch
            rig.headRx = -0.35f * flinch
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0f
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.STAGGER to VorakAnimationEvaluator { rig, t, runtime, _ ->
            val sway = sin(t * 3f * PI.toFloat()) * (1f - t)
            rig.pelvisY = 1.75f
            rig.torsoRx = 0.25f
            rig.torsoRy = sway * 0.3f
            rig.leftArmRx = 0.2f
            rig.rightArmRx = 0.3f
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0f
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.PHASE_TRANSITION to VorakAnimationEvaluator { rig, t, runtime, vfxOut ->
            val pulse = sin(t * 2f * PI.toFloat())
            rig.pelvisY = 2.0f + kotlin.math.abs(pulse) * 0.25f
            rig.torsoRx = -0.40f * sin(t * PI.toFloat())
            rig.headRx = -0.35f * sin(t * PI.toFloat())
            rig.leftArmRz = 0.75f
            rig.rightArmRz = -0.75f
            rig.fragmentOrbitPhase = t * 6f
            rig.weaponInCenter = false
            rig.weaponDetached = false
            runtime.twoHandBlend = 0f
            if (t in 0.45f..0.55f) {
                vfxOut?.add(VorakVfxEvent("PHASE_SURGE", 0f, rig.pelvisY, 1.5f))
            }
            syncWorldGrips(rig, centered = false)
        },
        VorakAnimationId.DEATH to VorakAnimationEvaluator { rig, t, runtime, vfxOut ->
            val collapse = min(1f, t * 1.15f)
            rig.pelvisY = 2.0f - collapse * 1.45f
            rig.rootRx = collapse * 1.35f
            rig.torsoRx = collapse * 0.4f
            rig.headRx = collapse * 0.5f
            rig.leftArmRx = 0.6f * collapse
            rig.rightArmRx = 0.5f * collapse
            rig.weaponDetached = true
            rig.weaponDetachedDropY = -collapse * 1.6f
            rig.weaponRz = 1.2f * collapse
            rig.weaponInCenter = false
            runtime.twoHandBlend = 0f
            if (t in 0.75f..0.85f) {
                vfxOut?.add(VorakVfxEvent("BOSS_DEATH_COLLAPSE", 0f, 0f, 1.8f))
            }
            syncWorldGrips(rig, centered = false)
        }
    )

    private fun syncWorldGrips(rig: VorakRigRuntime, centered: Boolean) {
        val swingSin = sin(rig.weaponRx)
        val swingCos = cos(rig.weaponRx)
        rig.strikeFaceWorld = VorakVec3(
            x = if (centered) 0f else 0.85f,
            y = rig.pelvisY + 0.6f + swingCos * 1.8f,
            z = 0.4f + swingSin * 2.1f
        )
        if (centered) {
            rig.leftGripWorld = VorakVec3(-0.18f, rig.pelvisY + 0.55f, 0.75f)
            rig.rightGripWorld = VorakVec3(0.18f, rig.pelvisY + 0.75f, 0.75f)
        } else {
            rig.leftGripWorld = VorakVec3(-1.15f, rig.pelvisY + 0.35f, 0.35f)
            rig.rightGripWorld = VorakVec3(1.15f, rig.pelvisY + 0.45f + swingCos * 0.4f, 0.35f + swingSin * 0.5f)
        }
    }
}

class VorakAnimationDriver(
    val rig: VorakRigRuntime = VorakRigRuntime(),
    initialAnimation: VorakAnimationId = VorakAnimationId.IDLE
) {
    val runtime = VorakAnimRuntime(current = initialAnimation)
    private val evaluatorMap = VorakAnimations.evaluators

    fun setAnimation(next: VorakAnimationId, resetElapsed: Boolean = true) {
        if (runtime.current == VorakAnimationId.DEATH && next != VorakAnimationId.DEATH) return
        val changed = runtime.current != next
        runtime.current = next
        if (changed && resetElapsed) {
            runtime.elapsed = 0f
        }
    }

    fun forceReset(animation: VorakAnimationId = VorakAnimationId.IDLE) {
        runtime.current = animation
        runtime.elapsed = 0f
        runtime.phase = 1
        runtime.twoHandBlend = 0f
        rig.reset()
        evaluateCurrent(null)
    }

    fun step(dt: Float, vfxOut: MutableList<VorakVfxEvent>? = null): Boolean {
        val anim = runtime.current
        val dur = anim.durationSec.coerceAtLeast(0.05f)
        runtime.elapsed += dt
        val completed: Boolean
        if (anim.loop) {
            runtime.elapsed %= dur
            completed = false
        } else if (runtime.elapsed >= dur) {
            runtime.elapsed = dur
            completed = true
        } else {
            completed = false
        }
        rig.fragmentOrbitPhase += dt * (1.5f + runtime.phase * 0.7f)
        evaluateCurrent(vfxOut)
        return completed
    }

    private fun evaluateCurrent(vfxOut: MutableList<VorakVfxEvent>?) {
        val dur = runtime.current.durationSec.coerceAtLeast(0.05f)
        val progress = (runtime.elapsed / dur).coerceIn(0f, 1f)
        evaluatorMap[runtime.current]?.evaluate(rig, progress, runtime, vfxOut)
    }
}
