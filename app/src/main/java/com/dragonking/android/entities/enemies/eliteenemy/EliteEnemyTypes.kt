package com.dragonking.android.entities.enemies.eliteenemy

import kotlin.math.PI

enum class EliteSwordSocket {
    BACK,
    HAND,
    GROUND
}

enum class EliteEase {
    SMOOTH,
    IN,
    OUT,
    LINEAR
}

/**
 * Articulated 3D pose for [EliteEnemy].
 * Mutable fields + [copyFrom] allow zero-allocation per-frame animation blending.
 */
data class EliteEnemyPose(
    var rootY: Float = 0f,
    var rootRx: Float = 0f,
    var hipsY: Float = 0f,
    var hipsRx: Float = 0f,
    var hipsRy: Float = 0f,
    var headRx: Float = 0f,
    var headRy: Float = 0f,
    var armLRx: Float = 0f,
    var armLRy: Float = 0f,
    var armLRz: Float = 0f,
    var elbowL: Float = -0.15f,
    var armRRx: Float = 0f,
    var armRRy: Float = 0f,
    var armRRz: Float = 0f,
    var elbowR: Float = -0.15f,
    var legLRx: Float = 0f,
    var legRRx: Float = 0f,
    var kneeL: Float = 0.03f,
    var kneeR: Float = 0.03f,
    var cape: Float = 0.05f,
    var gripX: Float = 0f,
    var gripY: Float = 8.5f,
    var gripZ: Float = 6.5f,
    var bladeP: Float = 0.3f,
    var bladeY: Float = 0f,
    var bladeR: Float = 0f,
    var bladeT: Float = 0f,
    var swordRx: Float = (PI * 0.5).toFloat(),
    var swordRz: Float = 0f,
    var twoHand: Float = 0f,
    var socket: EliteSwordSocket = EliteSwordSocket.BACK
) {
    fun copyFrom(o: EliteEnemyPose) {
        rootY = o.rootY
        rootRx = o.rootRx
        hipsY = o.hipsY
        hipsRx = o.hipsRx
        hipsRy = o.hipsRy
        headRx = o.headRx
        headRy = o.headRy
        armLRx = o.armLRx
        armLRy = o.armLRy
        armLRz = o.armLRz
        elbowL = o.elbowL
        armRRx = o.armRRx
        armRRy = o.armRRy
        armRRz = o.armRRz
        elbowR = o.elbowR
        legLRx = o.legLRx
        legRRx = o.legRRx
        kneeL = o.kneeL
        kneeR = o.kneeR
        cape = o.cape
        gripX = o.gripX
        gripY = o.gripY
        gripZ = o.gripZ
        bladeP = o.bladeP
        bladeY = o.bladeY
        bladeR = o.bladeR
        bladeT = o.bladeT
        swordRx = o.swordRx
        swordRz = o.swordRz
        twoHand = o.twoHand
        socket = o.socket
    }

    companion object {
        fun lerpInto(
            a: EliteEnemyPose,
            b: EliteEnemyPose,
            w: Float,
            socket: EliteSwordSocket,
            out: EliteEnemyPose
        ) {
            out.rootY = a.rootY + (b.rootY - a.rootY) * w
            out.rootRx = a.rootRx + (b.rootRx - a.rootRx) * w
            out.hipsY = a.hipsY + (b.hipsY - a.hipsY) * w
            out.hipsRx = a.hipsRx + (b.hipsRx - a.hipsRx) * w
            out.hipsRy = a.hipsRy + (b.hipsRy - a.hipsRy) * w
            out.headRx = a.headRx + (b.headRx - a.headRx) * w
            out.headRy = a.headRy + (b.headRy - a.headRy) * w
            out.armLRx = a.armLRx + (b.armLRx - a.armLRx) * w
            out.armLRy = a.armLRy + (b.armLRy - a.armLRy) * w
            out.armLRz = a.armLRz + (b.armLRz - a.armLRz) * w
            out.elbowL = a.elbowL + (b.elbowL - a.elbowL) * w
            out.armRRx = a.armRRx + (b.armRRx - a.armRRx) * w
            out.armRRy = a.armRRy + (b.armRRy - a.armRRy) * w
            out.armRRz = a.armRRz + (b.armRRz - a.armRRz) * w
            out.elbowR = a.elbowR + (b.elbowR - a.elbowR) * w
            out.legLRx = a.legLRx + (b.legLRx - a.legLRx) * w
            out.legRRx = a.legRRx + (b.legRRx - a.legRRx) * w
            out.kneeL = a.kneeL + (b.kneeL - a.kneeL) * w
            out.kneeR = a.kneeR + (b.kneeR - a.kneeR) * w
            out.cape = a.cape + (b.cape - a.cape) * w
            out.gripX = a.gripX + (b.gripX - a.gripX) * w
            out.gripY = a.gripY + (b.gripY - a.gripY) * w
            out.gripZ = a.gripZ + (b.gripZ - a.gripZ) * w
            out.bladeP = a.bladeP + (b.bladeP - a.bladeP) * w
            out.bladeY = a.bladeY + (b.bladeY - a.bladeY) * w
            out.bladeR = a.bladeR + (b.bladeR - a.bladeR) * w
            out.bladeT = a.bladeT + (b.bladeT - a.bladeT) * w
            out.swordRx = a.swordRx + (b.swordRx - a.swordRx) * w
            out.swordRz = a.swordRz + (b.swordRz - a.swordRz) * w
            out.twoHand = a.twoHand + (b.twoHand - a.twoHand) * w
            out.socket = socket
        }
    }
}

data class EliteEnemyKey(
    val t: Float,
    val pose: EliteEnemyPose,
    val ease: EliteEase = EliteEase.SMOOTH
)

data class EliteEnemyClip(
    val id: String,
    val label: String,
    val duration: Float,
    val loop: Boolean,
    val keys: List<EliteEnemyKey>,
    val lockStart: Float? = null,
    val lockEnd: Float? = null
) {
    fun isLocked(normalizedProgress: Float): Boolean {
        val start = lockStart ?: return false
        val end = lockEnd ?: return false
        return normalizedProgress >= start && normalizedProgress < end
    }
}

enum class EliteEnemyAiState {
    IDLE,
    PATROL,
    ALERT_LOOK,
    DRAW_SWORD,
    CHASE,
    WAIT_AT_EDGE,
    LOWERED_TRACK,
    DEFEND,
    STUNNED,
    ATTACK_SLASH,
    ATTACK_RECOVER,
    SEARCH,
    RETURN_SHEATH,
    HIT,
    DEAD
}

enum class EliteEnemyLifecycleState {
    ALIVE,
    DYING,
    DEAD,
    CLEANUP
}
