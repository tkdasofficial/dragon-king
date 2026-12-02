package com.dragonking.android.entities.enemies.eliteenemy

import kotlin.math.PI

/**
 * Independent 15-clip animation library and cross-fade [EliteEnemyAnimationPlayer]
 * for [EliteEnemy].
 */
object EliteEnemyClips {
    const val BLEND_TIME = 0.14f

    private fun p(
        from: EliteEnemyPose = BASE_POSE,
        block: EliteEnemyPose.() -> Unit
    ): EliteEnemyPose = from.copy().apply(block)

    private fun k(t: Float, pose: EliteEnemyPose, ease: EliteEase = EliteEase.SMOOTH) =
        EliteEnemyKey(t = t, pose = pose, ease = ease)

    val BASE_POSE = EliteEnemyPose()

    val COMBAT_POSE = p {
        socket = EliteSwordSocket.HAND
        armRRx = -1.45f
        armRRz = -0.45f
        elbowR = -0.55f
        armLRx = -1.45f
        armLRz = 0.45f
        elbowL = -0.55f
        twoHand = 1f
        swordRx = 2.45f
        swordRz = 0.45f
        legLRx = -0.3f
        kneeL = 0.25f
        legRRx = 0.25f
        kneeR = 0.35f
        hipsY = -0.06f
        hipsRx = 0.05f
        cape = 0.1f
    }

    val LOWERED_POSE = p {
        socket = EliteSwordSocket.HAND
        armRRx = -0.25f
        armRRz = 0.05f
        elbowR = -0.35f
        swordRx = 2.75f
        armLRx = -0.1f
        armLRz = 0.1f
        elbowL = -0.3f
        hipsRx = 0.08f
        kneeL = 0.12f
        kneeR = 0.18f
        hipsY = -0.02f
    }

    val OVER_SHOULDER = p {
        armRRx = -2.7f
        armRRz = 0.35f
        elbowR = -1.6f
        headRy = 0.25f
        armLRx = -0.2f
        hipsRy = 0.15f
    }

    val SLASH_LOW = p(COMBAT_POSE) {
        gripX = 1.2f
        gripY = 6f
        gripZ = 5.6f
        bladeP = 1.85f
        hipsRx = 0.3f
        legLRx = -0.55f
        kneeL = 0.5f
        legRRx = 0.4f
        kneeR = 0.3f
        hipsY = -0.12f
        cape = 0.35f
    }

    private fun c(block: EliteEnemyPose.() -> Unit): EliteEnemyPose = p(COMBAT_POSE, block)

    private fun gait(
        leg: Float,
        arm: Float,
        knee: Float,
        elbow: Float,
        bob: Float,
        extra: EliteEnemyPose.() -> Unit
    ): List<EliteEnemyKey> {
        fun stride(dir: Float): EliteEnemyPose = p {
            legLRx = dir * leg
            legRRx = -dir * leg
            armLRx = -dir * arm
            armRRx = dir * arm
            elbowL = elbow
            elbowR = elbow
            kneeL = 0.08f
            kneeR = 0.08f
            hipsY = -bob * 0.4f
            extra()
        }
        return listOf(
            k(0f, stride(1f)),
            k(0.25f, p {
                legLRx = -0.1f
                legRRx = 0.1f
                kneeL = knee
                kneeR = 0.1f
                armLRx = 0f
                armRRx = 0f
                elbowL = elbow
                elbowR = elbow
                hipsY = bob
                extra()
            }),
            k(0.5f, stride(-1f)),
            k(0.75f, p {
                legLRx = 0.1f
                legRRx = -0.1f
                kneeL = 0.1f
                kneeR = knee
                armLRx = 0f
                armRRx = 0f
                elbowL = elbow
                elbowR = elbow
                hipsY = bob
                extra()
            }),
            k(1f, stride(1f))
        )
    }

    val IDLE = EliteEnemyClip(
        id = "idle",
        label = "Idle",
        duration = 3.0f,
        loop = true,
        keys = listOf(
            k(0f, BASE_POSE),
            k(0.5f, p {
                hipsY = -0.015f
                armLRz = 0.06f
                armRRz = -0.06f
                elbowL = -0.22f
                elbowR = -0.22f
                headRx = 0.05f
                headRy = 0.06f
                cape = 0.08f
            }),
            k(1f, BASE_POSE)
        )
    )

    val WALK = EliteEnemyClip(
        id = "walk",
        label = "Walk",
        duration = 1.0f,
        loop = true,
        keys = gait(0.55f, 0.45f, 0.75f, -0.3f, 0.04f) {
            cape = 0.2f
            hipsRx = 0.04f
        }
    )

    val RUN = EliteEnemyClip(
        id = "run",
        label = "Run",
        duration = 0.62f,
        loop = true,
        keys = gait(1.0f, 0.9f, 1.6f, -1.3f, 0.1f) {
            hipsRx = 0.28f
            headRx = -0.18f
            cape = 0.6f
        }
    )

    val DRAW = EliteEnemyClip(
        id = "draw",
        label = "Draw Greatsword",
        duration = 1.2f,
        loop = false,
        lockStart = 0.05f,
        lockEnd = 0.75f,
        keys = listOf(
            k(0f, BASE_POSE),
            k(0.32f, OVER_SHOULDER, EliteEase.OUT),
            k(0.38f, p(OVER_SHOULDER) {
                socket = EliteSwordSocket.HAND
                swordRx = (PI * 0.5).toFloat()
            }),
            k(0.55f, p {
                socket = EliteSwordSocket.HAND
                armRRx = -2.9f
                armRRz = 0.4f
                elbowR = -0.4f
                swordRx = 1.8f
                hipsRy = 0.1f
                headRy = 0.15f
            }, EliteEase.IN),
            k(0.75f, p {
                socket = EliteSwordSocket.HAND
                armRRx = -1.8f
                armRRz = -0.2f
                elbowR = -0.5f
                swordRx = 2.2f
                armLRx = -0.8f
                armLRz = 0.3f
                elbowL = -0.5f
                twoHand = 0.5f
                cape = 0.2f
            }),
            k(0.9f, c {
                hipsY = -0.08f
                kneeL = 0.32f
                kneeR = 0.42f
            }, EliteEase.OUT),
            k(1f, COMBAT_POSE)
        )
    )

    val SLASH_1 = EliteEnemyClip(
        id = "slash1",
        label = "Slash 1 (Overhead)",
        duration = 1.0f,
        loop = false,
        keys = listOf(
            k(0f, COMBAT_POSE),
            k(0.15f, c {
                gripX = 0.5f; gripY = 12f; gripZ = 6.5f; bladeP = 0.05f
                hipsRy = 0.1f; headRx = -0.05f
            }),
            k(0.36f, c {
                gripX = 0.8f; gripY = 14.5f; gripZ = 6.6f; bladeP = -0.02f
                hipsRx = -0.16f; hipsRy = 0.15f; headRx = 0.1f
                legLRx = -0.2f; legRRx = 0.3f; kneeR = 0.2f; cape = 0.2f
            }, EliteEase.OUT),
            k(0.44f, c {
                gripX = 0.8f; gripY = 14.8f; gripZ = 6.6f; bladeP = -0.04f
                hipsRx = -0.18f; hipsRy = 0.16f; headRx = 0.12f
                legLRx = -0.2f; legRRx = 0.3f; kneeR = 0.2f; cape = 0.2f
            }),
            k(0.58f, c {
                gripX = 1f; gripY = 7f; gripZ = 6.5f; bladeP = 1.5f
                hipsRx = 0.25f; legLRx = -0.55f; kneeL = 0.5f
                legRRx = 0.4f; kneeR = 0.3f; hipsY = -0.1f; cape = 0.5f
            }, EliteEase.IN),
            k(0.7f, SLASH_LOW, EliteEase.OUT),
            k(0.84f, p(SLASH_LOW) {
                hipsRx = 0.27f; hipsY = -0.11f; gripY = 6.2f; bladeP = 1.8f
            }),
            k(1f, SLASH_LOW, EliteEase.OUT)
        )
    )

    val SLASH_2 = EliteEnemyClip(
        id = "slash2",
        label = "Slash 2 (Diagonal)",
        duration = 1.0f,
        loop = false,
        keys = listOf(
            k(0f, COMBAT_POSE),
            k(0.15f, c {
                gripX = 1.5f; gripY = 12f; gripZ = 6.5f; bladeP = 0f; bladeR = -0.3f
                hipsRy = 0.2f; headRy = -0.1f
            }),
            k(0.36f, c {
                gripX = 3f; gripY = 14f; gripZ = 5.5f; bladeP = -0.1f; bladeR = -0.6f
                hipsRy = 0.5f; headRy = -0.2f; legRRx = 0.35f; kneeR = 0.3f; cape = 0.2f
            }, EliteEase.OUT),
            k(0.44f, c {
                gripX = 3.2f; gripY = 14.3f; gripZ = 5.5f; bladeP = -0.12f; bladeR = -0.65f
                hipsRy = 0.55f; headRy = -0.25f; legRRx = 0.35f; kneeR = 0.3f; cape = 0.2f
            }),
            k(0.6f, c {
                gripX = 0f; gripY = 6.8f; gripZ = 6f; bladeP = 1.45f; bladeR = 0.6f
                hipsRy = -0.6f; hipsRx = 0.22f; headRy = 0.2f
                legLRx = -0.5f; kneeL = 0.45f; legRRx = 0.4f; kneeR = 0.3f; hipsY = -0.08f; cape = 0.5f
            }, EliteEase.IN),
            k(0.72f, c {
                gripX = 0.3f; gripY = 6f; gripZ = 5.2f; bladeP = 1.75f; bladeR = 0.7f
                hipsRy = -0.68f; hipsRx = 0.26f; headRy = 0.2f
                legLRx = -0.5f; kneeL = 0.5f; legRRx = 0.4f; kneeR = 0.3f; hipsY = -0.1f; cape = 0.35f
            }, EliteEase.OUT),
            k(0.86f, c {
                gripX = 0.3f; gripY = 6.2f; gripZ = 5.2f; bladeP = 1.7f; bladeR = 0.68f
                hipsRy = -0.64f; hipsRx = 0.24f; headRy = 0.2f
                legLRx = -0.5f; kneeL = 0.48f; legRRx = 0.4f; kneeR = 0.3f; hipsY = -0.1f; cape = 0.3f
            }),
            k(1f, c {
                gripX = 0.3f; gripY = 6f; gripZ = 5.2f; bladeP = 1.75f; bladeR = 0.7f
                hipsRy = -0.66f; hipsRx = 0.25f; headRy = 0.2f
                legLRx = -0.5f; kneeL = 0.5f; legRRx = 0.4f; kneeR = 0.3f; hipsY = -0.1f; cape = 0.3f
            }, EliteEase.OUT)
        )
    )

    val SLASH_3 = EliteEnemyClip(
        id = "slash3",
        label = "Slash 3 (Sweep)",
        duration = 1.1f,
        loop = false,
        keys = listOf(
            k(0f, COMBAT_POSE),
            k(0.3f, c {
                gripX = 4f; gripY = 9f; gripZ = 5f; bladeP = 1.45f; bladeY = 1.0f; bladeT = 1.57f
                hipsRy = 0.9f; headRy = -0.5f; hipsY = -0.1f; legRRx = 0.35f; kneeR = 0.3f; kneeL = 0.2f; cape = 0.15f
            }, EliteEase.OUT),
            k(0.4f, c {
                gripX = 4.2f; gripY = 9f; gripZ = 4.8f; bladeP = 1.45f; bladeY = 1.1f; bladeT = 1.57f
                hipsRy = 0.95f; headRy = -0.55f; hipsY = -0.1f; legRRx = 0.35f; kneeR = 0.3f; kneeL = 0.2f; cape = 0.15f
            }),
            k(0.62f, c {
                gripX = -1.2f; gripY = 9f; gripZ = 5f; bladeP = 1.5f; bladeY = -1.0f; bladeT = 1.57f
                hipsRy = -0.95f; headRy = 0.4f; hipsY = -0.12f; legLRx = -0.5f; kneeL = 0.45f; legRRx = 0.2f; kneeR = 0.2f; cape = 0.5f
            }, EliteEase.IN),
            k(0.75f, c {
                gripX = -1.8f; gripY = 9f; gripZ = 4.4f; bladeP = 1.5f; bladeY = -1.2f; bladeT = 1.57f
                hipsRy = -1.05f; headRy = 0.45f; hipsY = -0.12f; legLRx = -0.5f; kneeL = 0.5f; legRRx = 0.2f; kneeR = 0.2f; cape = 0.4f
            }, EliteEase.OUT),
            k(0.88f, c {
                gripX = -1.6f; gripY = 9f; gripZ = 4.5f; bladeP = 1.5f; bladeY = -1.15f; bladeT = 1.57f
                hipsRy = -1.0f; headRy = 0.45f; hipsY = -0.11f; legLRx = -0.5f; kneeL = 0.48f; legRRx = 0.2f; kneeR = 0.2f; cape = 0.3f
            }),
            k(1f, c {
                gripX = -1.8f; gripY = 9f; gripZ = 4.4f; bladeP = 1.5f; bladeY = -1.2f; bladeT = 1.57f
                hipsRy = -1.02f; headRy = 0.45f; hipsY = -0.12f; legLRx = -0.5f; kneeL = 0.5f; legRRx = 0.2f; kneeR = 0.2f; cape = 0.3f
            }, EliteEase.OUT)
        )
    )

    val RECOVER = EliteEnemyClip(
        id = "recover",
        label = "Attack Recovery",
        duration = 0.9f,
        loop = false,
        keys = listOf(
            k(0f, SLASH_LOW),
            k(0.45f, c {
                gripX = 0.8f; gripY = 7.5f; gripZ = 6.2f; bladeP = 0.9f
                hipsRx = 0.12f; hipsY = -0.08f; kneeL = 0.35f
            }),
            k(0.8f, c { hipsY = -0.07f }, EliteEase.OUT),
            k(1f, COMBAT_POSE)
        )
    )

    val LOOK = EliteEnemyClip(
        id = "look",
        label = "Look Around",
        duration = 4.0f,
        loop = true,
        keys = listOf(
            k(0f, BASE_POSE),
            k(0.12f, p { headRy = 0.1f }),
            k(0.25f, p { headRy = 0.95f; hipsRy = 0.18f; headRx = 0.1f; elbowR = -0.3f }, EliteEase.OUT),
            k(0.42f, p { headRy = 0.9f; hipsRy = 0.16f; headRx = -0.18f; elbowR = -0.3f }),
            k(0.5f, p { headRy = 0.3f; hipsRy = 0.05f }),
            k(0.68f, p { headRy = -0.95f; hipsRy = -0.18f; headRx = 0.05f; elbowL = -0.3f }, EliteEase.OUT),
            k(0.86f, p { headRy = -0.9f; hipsRy = -0.16f; headRx = 0.22f; elbowL = -0.3f }),
            k(1f, BASE_POSE)
        )
    )

    val LOWERED = EliteEnemyClip(
        id = "lowered",
        label = "One-Hand Lowered",
        duration = 2.4f,
        loop = true,
        keys = listOf(
            k(0f, LOWERED_POSE),
            k(0.5f, p(LOWERED_POSE) {
                hipsY = -0.035f
                armRRx = -0.32f
                elbowR = -0.42f
                headRy = 0.2f
                cape = 0.1f
            }),
            k(1f, LOWERED_POSE)
        )
    )

    val SHEATH = EliteEnemyClip(
        id = "sheath",
        label = "Sheath Sword",
        duration = 1.2f,
        loop = false,
        lockStart = 0.3f,
        lockEnd = 0.85f,
        keys = listOf(
            k(0f, COMBAT_POSE),
            k(0.25f, p {
                socket = EliteSwordSocket.HAND
                armRRx = -1.8f; armRRz = -0.2f; elbowR = -0.5f; swordRx = 2.2f
                armLRx = -0.3f; armLRz = 0.1f; elbowL = -0.3f
            }),
            k(0.45f, p {
                socket = EliteSwordSocket.HAND
                armRRx = -2.9f; armRRz = 0.4f; elbowR = -0.4f; swordRx = 1.8f
                hipsRy = 0.1f; headRy = 0.15f
            }),
            k(0.62f, p(OVER_SHOULDER) { socket = EliteSwordSocket.HAND }, EliteEase.IN),
            k(0.66f, OVER_SHOULDER),
            k(1f, BASE_POSE, EliteEase.OUT)
        )
    )

    val HIT = EliteEnemyClip(
        id = "hit",
        label = "Hit Reaction",
        duration = 0.8f,
        loop = false,
        keys = listOf(
            k(0f, COMBAT_POSE),
            k(0.12f, c {
                hipsRx = -0.45f; headRx = -0.5f; gripY = 10f; gripZ = 6f; bladeP = -0.05f
                legRRx = 0.4f; kneeR = 0.45f; hipsY = 0.02f; cape = 0.45f
            }, EliteEase.OUT),
            k(0.4f, c {
                hipsRx = 0.15f; headRx = 0.12f; hipsY = -0.1f
                kneeL = 0.4f; kneeR = 0.5f; cape = 0.2f
            }),
            k(1f, COMBAT_POSE, EliteEase.OUT)
        )
    )

    val DEATH = EliteEnemyClip(
        id = "death",
        label = "Death",
        duration = 2.2f,
        loop = false,
        keys = listOf(
            k(0f, COMBAT_POSE),
            k(0.1f, c {
                hipsRx = -0.4f; headRx = -0.5f; gripY = 10f; gripZ = 6f; bladeP = -0.05f; cape = 0.4f
            }, EliteEase.OUT),
            k(0.28f, p {
                socket = EliteSwordSocket.GROUND
                hipsRx = 0.4f; hipsY = -0.25f; headRx = 0.4f
                armRRx = -0.3f; armLRx = -0.3f; armRRz = 0.3f; armLRz = -0.3f
                elbowL = -0.25f; elbowR = -0.25f
                legLRx = -0.6f; legRRx = -0.6f; kneeL = 0.95f; kneeR = 0.95f
            }),
            k(0.42f, p {
                socket = EliteSwordSocket.GROUND
                hipsRx = 0.5f; hipsY = -0.35f; headRx = 0.5f
                armRRx = -0.2f; armLRx = -0.2f; armRRz = 0.25f; armLRz = -0.25f
                elbowL = -0.2f; elbowR = -0.2f
                legLRx = -0.9f; legRRx = -0.9f; kneeL = 1.3f; kneeR = 1.3f
            }, EliteEase.OUT),
            k(0.78f, p {
                socket = EliteSwordSocket.GROUND
                rootRx = -1.5f; rootY = 0.25f
                armRRx = -2.7f; armLRx = -2.7f; armRRz = 0.6f; armLRz = -0.6f
                elbowL = -0.3f; elbowR = -0.3f; headRx = -0.25f; headRy = 0.4f
                legLRx = 0.2f; kneeL = 0.25f; kneeR = 0.1f; cape = 0f
            }, EliteEase.IN),
            k(0.87f, p {
                socket = EliteSwordSocket.GROUND
                rootRx = -1.42f; rootY = 0.29f
                armRRx = -2.6f; armLRx = -2.8f; armRRz = 0.6f; armLRz = -0.6f
                elbowL = -0.4f; elbowR = -0.35f; headRx = -0.2f; headRy = 0.5f
                legLRx = 0.2f; kneeL = 0.3f; kneeR = 0.15f; cape = 0f
            }, EliteEase.OUT),
            k(1f, p {
                socket = EliteSwordSocket.GROUND
                rootRx = -1.5f; rootY = 0.25f
                armRRx = -2.7f; armLRx = -2.8f; armRRz = 0.65f; armLRz = -0.6f
                elbowL = -0.3f; elbowR = -0.3f; headRx = -0.3f; headRy = 0.55f
                legLRx = 0.2f; kneeL = 0.25f; kneeR = 0.1f; cape = 0f
            }, EliteEase.OUT)
        )
    )

    val DEFEND = EliteEnemyClip(
        id = "defend",
        label = "Guard Stance",
        duration = 0.6f,
        loop = true,
        keys = listOf(
            k(0f, c {
                gripX = -0.6f; gripY = 10.6f; gripZ = 6.8f
                bladeP = 0.12f; bladeR = -0.95f; bladeT = 0.45f
                hipsRx = 0.16f; hipsRy = 0.28f; headRx = -0.06f
                legLRx = -0.42f; kneeL = 0.48f; legRRx = 0.36f; kneeR = 0.36f
                hipsY = -0.10f; cape = 0.18f
            }),
            k(0.5f, c {
                gripX = -0.8f; gripY = 10.9f; gripZ = 7.0f
                bladeP = 0.08f; bladeR = -1.02f; bladeT = 0.50f
                hipsRx = 0.20f; hipsRy = 0.32f; headRx = -0.08f
                legLRx = -0.46f; kneeL = 0.52f; legRRx = 0.38f; kneeR = 0.40f
                hipsY = -0.12f; cape = 0.22f
            }),
            k(1f, c {
                gripX = -0.6f; gripY = 10.6f; gripZ = 6.8f
                bladeP = 0.12f; bladeR = -0.95f; bladeT = 0.45f
                hipsRx = 0.16f; hipsRy = 0.28f; headRx = -0.06f
                legLRx = -0.42f; kneeL = 0.48f; legRRx = 0.36f; kneeR = 0.36f
                hipsY = -0.10f; cape = 0.18f
            })
        )
    )

    val STUNNED = EliteEnemyClip(
        id = "stunned",
        label = "Guard Broken",
        duration = 0.85f,
        loop = true,
        keys = listOf(
            k(0f, p {
                socket = EliteSwordSocket.HAND
                hipsRx = 0.32f; hipsRy = -0.22f; headRx = 0.35f; headRy = 0.28f
                armRRx = 0.25f; armRRz = -0.45f; elbowR = -0.25f
                armLRx = 0.20f; armLRz = 0.45f; elbowL = -0.25f
                swordRx = 2.95f; twoHand = 0f
                legLRx = -0.4f; kneeL = 0.55f; legRRx = 0.35f; kneeR = 0.50f
                hipsY = -0.16f; cape = 0.08f
            }),
            k(0.5f, p {
                socket = EliteSwordSocket.HAND
                hipsRx = 0.38f; hipsRy = 0.22f; headRx = 0.42f; headRy = -0.28f
                armRRx = 0.32f; armRRz = -0.52f; elbowR = -0.2f
                armLRx = 0.28f; armLRz = 0.52f; elbowL = -0.2f
                swordRx = 3.05f; twoHand = 0f
                legLRx = -0.45f; kneeL = 0.6f; legRRx = 0.40f; kneeR = 0.55f
                hipsY = -0.19f; cape = 0.05f
            }),
            k(1f, p {
                socket = EliteSwordSocket.HAND
                hipsRx = 0.32f; hipsRy = -0.22f; headRx = 0.35f; headRy = 0.28f
                armRRx = 0.25f; armRRz = -0.45f; elbowR = -0.25f
                armLRx = 0.20f; armLRz = 0.45f; elbowL = -0.25f
                swordRx = 2.95f; twoHand = 0f
                legLRx = -0.4f; kneeL = 0.55f; legRRx = 0.35f; kneeR = 0.50f
                hipsY = -0.16f; cape = 0.08f
            })
        )
    )

    val ALL: List<EliteEnemyClip> = listOf(
        IDLE, WALK, RUN, DRAW, SLASH_1, SLASH_2, SLASH_3, RECOVER, LOOK, LOWERED, DEFEND, STUNNED, SHEATH, HIT, DEATH
    )

    val BY_ID: Map<String, EliteEnemyClip> = ALL.associateBy { it.id }

    fun smooth(x: Float): Float = x * x * (3f - 2f * x)

    fun ease(kind: EliteEase, x: Float): Float = when (kind) {
        EliteEase.SMOOTH -> smooth(x)
        EliteEase.LINEAR -> x
        EliteEase.IN -> x * x * x
        EliteEase.OUT -> {
            val inv = 1f - x
            1f - inv * inv * inv
        }
    }

    fun sampleClipInto(clip: EliteEnemyClip, time: Float, out: EliteEnemyPose) {
        val n = if (clip.loop) {
            (((time % clip.duration) + clip.duration) % clip.duration) / clip.duration
        } else {
            (time / clip.duration).coerceIn(0f, 1f)
        }
        val keys = clip.keys
        var i = 0
        while (i < keys.size - 2 && n >= keys[i + 1].t) {
            i++
        }
        val a = keys[i]
        val b = keys.getOrElse(i + 1) { a }
        val span = b.t - a.t
        val w = if (span > 0f) {
            ease(b.ease, ((n - a.t) / span).coerceIn(0f, 1f))
        } else {
            1f
        }
        val socket = if (n >= b.t) b.pose.socket else a.pose.socket
        EliteEnemyPose.lerpInto(a.pose, b.pose, w, socket, out)
    }
}

class EliteEnemyAnimationPlayer {
    var clip: EliteEnemyClip = EliteEnemyClips.IDLE
        private set
    var time: Float = 0f
        private set
    var playing: Boolean = true
        private set
    val pose: EliteEnemyPose = EliteEnemyPose()
    var pending: String? = null
        private set

    private val fromPose = EliteEnemyPose()
    private val targetPose = EliteEnemyPose()
    private var hasFromPose = false
    private var blend = 0f

    val finished: Boolean
        get() = !clip.loop && time >= clip.duration

    val progress: Float
        get() = if (clip.loop) {
            (((time % clip.duration) + clip.duration) % clip.duration) / clip.duration
        } else {
            (time / clip.duration).coerceIn(0f, 1f)
        }

    fun play(id: String, restartIfSame: Boolean = false) {
        if (!restartIfSame && clip.id == id && (playing || !clip.loop)) return
        val next = EliteEnemyClips.BY_ID[id] ?: return
        if (playing && clip.isLocked(progress)) {
            pending = id
            return
        }
        pending = null
        fromPose.copyFrom(pose)
        hasFromPose = true
        blend = 0f
        clip = next
        time = 0f
        playing = true
    }

    fun forcePlay(id: String) {
        val next = EliteEnemyClips.BY_ID[id] ?: return
        pending = null
        fromPose.copyFrom(pose)
        hasFromPose = true
        blend = 0f
        clip = next
        time = 0f
        playing = true
    }

    fun seek(normalized: Float) {
        time = normalized.coerceIn(0f, 1f) * clip.duration
        hasFromPose = false
        EliteEnemyClips.sampleClipInto(clip, time, pose)
    }

    fun reset() {
        clip = EliteEnemyClips.IDLE
        time = 0f
        playing = true
        pending = null
        hasFromPose = false
        blend = 0f
        EliteEnemyClips.sampleClipInto(clip, 0f, pose)
    }

    fun update(dt: Float, speedScale: Float = 1f): EliteEnemyPose {
        if (playing) {
            time += dt * speedScale
            if (!clip.loop && time >= clip.duration) {
                time = clip.duration
                playing = false
            }
            if (hasFromPose) {
                blend += dt
            }
        }
        val queued = pending
        if (queued != null && !clip.isLocked(progress)) {
            play(queued, restartIfSame = true)
        }
        EliteEnemyClips.sampleClipInto(clip, time, targetPose)
        if (hasFromPose && blend < EliteEnemyClips.BLEND_TIME) {
            val w = EliteEnemyClips.smooth((blend / EliteEnemyClips.BLEND_TIME).coerceIn(0f, 1f))
            EliteEnemyPose.lerpInto(fromPose, targetPose, w, targetPose.socket, pose)
        } else {
            hasFromPose = false
            pose.copyFrom(targetPose)
        }
        return pose
    }
}
