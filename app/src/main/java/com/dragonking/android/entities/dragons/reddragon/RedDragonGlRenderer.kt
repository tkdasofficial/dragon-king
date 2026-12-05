package com.dragonking.android.entities.dragons.reddragon

import android.opengl.GLES20
import android.opengl.Matrix
import com.dragonking.android.core.GameConstants
import com.dragonking.android.graphics.PixelPalette
import com.dragonking.android.graphics.gl3d.World3DDynamicSnapshot
import com.dragonking.android.graphics.gl3d.World3DGlRenderer
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.settings.ParticleTier
import com.dragonking.android.settings.ReflectionQuality
import com.dragonking.android.settings.ShadowTier
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

enum class RedDragon3DRenderMode {
    LOBBY_HERO,
    INVENTORY_EMBEDDED,
    GAMEPLAY
}

/**
 * Thread-safe reusable snapshot of frame parameters for [RedDragonGlRenderer].
 * Populated on the UI/simulation side and read by the GL thread without allocations.
 */
class RedDragonRenderSnapshot {
    var mode: RedDragon3DRenderMode = RedDragon3DRenderMode.LOBBY_HERO
    val pose = RedDragonPoseSnapshot()

    // Surface & viewport alignment
    var surfaceWidth: Int = 1
    var surfaceHeight: Int = 1
    var viewportLeft: Float = 0f
    var viewportTop: Float = 0f
    var viewportDrawWidth: Float = 1f
    var viewportDrawHeight: Float = 1f
    var virtualHeight: Int = GameConstants.VIRTUAL_HEIGHT

    // Positioning & facing
    var feetU: Float = 0.5f
    var feetV: Float = 146f / 180f
    var yawRad: Float = 0.44f
    var pitchRad: Float = 0.20f
    var facingRight: Boolean = true

    // Gameplay / status flags
    var isDead: Boolean = false
    var invulnBlinkHidden: Boolean = false
    var onGround: Boolean = true
    var groundShadowDropVoxels: Float = 0f
    var groundShadowAlpha: Float = 0.55f
    var velocityX: Float = 0f
    var velocityY: Float = 0f
    var tailSwipeProgress: Float = -1f
    var animTime: Float = 0f
    var hasEmberAura: Boolean = false

    // Graphics settings
    var lightingTier: LightingTier = LightingTier.HIGH
    var shadowTier: ShadowTier = ShadowTier.HIGH
    var reflectionQuality: ReflectionQuality = ReflectionQuality.LOW
    var particleTier: ParticleTier = ParticleTier.HIGH
    var motionBlur: Boolean = false

    val world3D = World3DDynamicSnapshot()

    fun copyFrom(other: RedDragonRenderSnapshot) {
        mode = other.mode
        legLCopy(other)
        surfaceWidth = other.surfaceWidth
        surfaceHeight = other.surfaceHeight
        viewportLeft = other.viewportLeft
        viewportTop = other.viewportTop
        viewportDrawWidth = other.viewportDrawWidth
        viewportDrawHeight = other.viewportDrawHeight
        virtualHeight = other.virtualHeight
        feetU = other.feetU
        feetV = other.feetV
        yawRad = other.yawRad
        pitchRad = other.pitchRad
        facingRight = other.facingRight
        isDead = other.isDead
        invulnBlinkHidden = other.invulnBlinkHidden
        onGround = other.onGround
        groundShadowDropVoxels = other.groundShadowDropVoxels
        groundShadowAlpha = other.groundShadowAlpha
        velocityX = other.velocityX
        velocityY = other.velocityY
        tailSwipeProgress = other.tailSwipeProgress
        animTime = other.animTime
        hasEmberAura = other.hasEmberAura
        lightingTier = other.lightingTier
        shadowTier = other.shadowTier
        reflectionQuality = other.reflectionQuality
        particleTier = other.particleTier
        motionBlur = other.motionBlur
        world3D.copyFrom(other.world3D)
    }

    private fun legLCopy(other: RedDragonRenderSnapshot) {
        val sp = other.pose
        pose.legLRotX = sp.legLRotX
        pose.legRRotX = sp.legRRotX
        pose.armLRotX = sp.armLRotX
        pose.armRRotX = sp.armRRotX
        pose.bodyPosY = sp.bodyPosY
        pose.bodyRotZ = sp.bodyRotZ
        for (i in 0 until 4) pose.tailRotY[i] = sp.tailRotY[i]
        pose.tailOrbitYaw = sp.tailOrbitYaw
        pose.tailPitchX = sp.tailPitchX
        pose.wingRotZ[0] = sp.wingRotZ[0]
        pose.wingRotZ[1] = sp.wingRotZ[1]
        pose.headRotX = sp.headRotX
        pose.jawRotX = sp.jawRotX
        pose.jaw = sp.jaw
        for (i in pose.fireCubes.indices) {
            val s = sp.fireCubes[i]
            val d = pose.fireCubes[i]
            d.active = s.active
            if (s.active) {
                d.x = s.x
                d.y = s.y
                d.z = s.z
                d.vx = s.vx
                d.vy = s.vy
                d.vz = s.vz
                d.life = s.life
                d.maxLife = s.maxLife
                d.size = s.size
                d.big = s.big
                d.color = s.color
            }
        }
    }
}

/**
 * Pure native Android OpenGL ES 2.0 3D renderer for the Red Dragon character.
 *
 * Uses procedurally generated 3D unit cube, contact shadow disc, and tail-swipe orbital ring meshes
 * from [RedDragon3DMesh], perspective projection, hardware depth testing, backface culling,
 * and a multi-light GLSL shader matching the original DragonScene.tsx lighting rig
 * (warm key light, cool rim light, sky bounce, front fill, Blinn-Phong specular, Fresnel rim,
 * emissive eyes, and premultiplied-alpha compositing for transparent TextureView layering).
 */
class RedDragonGlRenderer {
    companion object {
        const val FOV_Y_DEG = 42f
        private val HALF_FOV_TAN = tan((FOV_Y_DEG * 0.5f) * PI.toFloat() / 180f)
        private const val INVENTORY_VISIBLE_HEIGHT_VOXELS = 30.5f
        private const val GAMEPLAY_VOXEL_TO_PX = 1.24f
        private const val LOBBY_VOXEL_TO_PX = 1.24f * 4f

        const val HERO_YAW = 0.44f
        const val HERO_PITCH = 0.20f
        const val GAMEPLAY_YAW_OFFSET = 0.34f
        const val GAMEPLAY_PITCH = 0.14f

        private const val VERTEX_SHADER_SRC = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            uniform mat3 uNormalMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vLocalPos;
            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = uNormalMatrix * aNormal;
                vLocalPos = aPosition;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER_SRC = """
            precision mediump float;
            uniform vec3 uColor;
            uniform float uAlpha;
            uniform float uEmissive;
            uniform float uEffectMode; // 0.0 = PBR-lit 3D dragon, 1.0 = soft radial shadow, 2.0 = flat/ring glow
            uniform vec3 uCameraPos;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vLocalPos;

            float softToneShoulder(float x) {
                if (x <= 0.90) return x;
                float over = x - 0.90;
                return 0.90 + (over / (1.0 + over * 2.1));
            }

            void main() {
                if (uEffectMode > 1.5) {
                    gl_FragColor = vec4(uColor * uAlpha, uAlpha);
                    return;
                }
                if (uEffectMode > 0.5) {
                    float r = clamp(length(vLocalPos.xz), 0.0, 1.0);
                    float falloff = smoothstep(1.0, 0.22, r);
                    float a = uAlpha * falloff;
                    gl_FragColor = vec4(uColor * a, a);
                    return;
                }
                if (uEmissive >= 1.0) {
                    gl_FragColor = vec4(uColor * uAlpha, uAlpha);
                    return;
                }

                vec3 n = normalize(vWorldNormal);
                vec3 v = normalize(uCameraPos - vWorldPos);

                // Lighting rig matching DragonScene.tsx:
                // Warm key (5, 8, 4), cool rim (-5, 3, -4), sky bounce, front fill, Blinn-Phong & Fresnel
                vec3 kL = normalize(vec3(5.0, 8.0, 4.0));
                vec3 rL = normalize(vec3(-5.0, 3.0, -4.0));

                float keyDot = max(dot(n, kL), 0.0);
                float rimDot = max(dot(n, rL), 0.0);
                float skyBounce = (0.5 + 0.5 * n.y) * 0.14;
                float frontFill = max(n.z, 0.0) * 0.12;

                vec3 h = normalize(kL + v);
                float nDotH = max(dot(n, h), 0.0);
                float spec = pow(nDotH, 16.0) * 0.16;

                float nDotV = clamp(dot(n, v), 0.0, 1.0);
                float invV = 1.0 - nDotV;
                float fresnel = invV * invV * 0.11;

                vec3 rawLight = vec3(
                    0.38 + skyBounce + frontFill + keyDot * 0.88 + rimDot * 0.19 + fresnel * 0.78,
                    0.36 + skyBounce + frontFill * 0.94 + keyDot * 0.78 + rimDot * 0.25 + fresnel * 0.86,
                    0.35 + skyBounce + frontFill * 0.90 + keyDot * 0.67 + rimDot * 0.40 + fresnel * 1.00
                );

                vec3 light = vec3(
                    clamp(softToneShoulder(rawLight.r), 0.36, 1.15),
                    clamp(softToneShoulder(rawLight.g), 0.34, 1.10),
                    clamp(softToneShoulder(rawLight.b), 0.33, 1.06)
                );

                vec3 specTint = vec3(0.1725, 0.1529, 0.1294) * spec;
                vec3 litRgb = clamp(uColor * light + specTint, 0.0, 1.0);
                gl_FragColor = vec4(litRgb * uAlpha, uAlpha);
            }
        """
    }

    private var programId: Int = 0
    private var vertexShaderId: Int = 0
    private var fragmentShaderId: Int = 0

    private var aPositionLoc: Int = -1
    private var aNormalLoc: Int = -1
    private var uMvpMatrixLoc: Int = -1
    private var uModelMatrixLoc: Int = -1
    private var uNormalMatrixLoc: Int = -1
    private var uColorLoc: Int = -1
    private var uAlphaLoc: Int = -1
    private var uEmissiveLoc: Int = -1
    private var uEffectModeLoc: Int = -1
    private var uCameraPosLoc: Int = -1

    private var cubeVboId: Int = 0
    private var cubeIboId: Int = 0
    private var discVboId: Int = 0
    private var discIboId: Int = 0
    private var ringVboId: Int = 0
    private var ringIboId: Int = 0
    private var glInitialized: Boolean = false

    // CPU-side direct NIO buffers built once
    private var cubeVb: FloatBuffer? = null
    private var cubeIb: ShortBuffer? = null
    private var discVb: FloatBuffer? = null
    private var discIb: ShortBuffer? = null
    private var ringVb: FloatBuffer? = null
    private var ringIb: ShortBuffer? = null

    // Preallocated rendering scratch matrices (zero per-frame GC allocations)
    private val boneHierarchy = RedDragonBoneHierarchy()
    private val world3DGlRenderer = World3DGlRenderer()
    private val rootMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val normalMatrix3x3 = FloatArray(9)
    private val effectMatrix = FloatArray(16)
    private val fireBoxMatrix = FloatArray(16)

    fun isInitialized(): Boolean = glInitialized

    fun onSurfaceCreated(): Boolean {
        release()
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER_SRC)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_SRC)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES20.glDeleteShader(vs)
            if (fs != 0) GLES20.glDeleteShader(fs)
            return false
        }
        val prog = GLES20.glCreateProgram()
        if (prog == 0) {
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            return false
        }
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            GLES20.glDeleteProgram(prog)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            return false
        }

        vertexShaderId = vs
        fragmentShaderId = fs
        programId = prog

        aPositionLoc = GLES20.glGetAttribLocation(prog, "aPosition")
        aNormalLoc = GLES20.glGetAttribLocation(prog, "aNormal")
        uMvpMatrixLoc = GLES20.glGetUniformLocation(prog, "uMvpMatrix")
        uModelMatrixLoc = GLES20.glGetUniformLocation(prog, "uModelMatrix")
        uNormalMatrixLoc = GLES20.glGetUniformLocation(prog, "uNormalMatrix")
        uColorLoc = GLES20.glGetUniformLocation(prog, "uColor")
        uAlphaLoc = GLES20.glGetUniformLocation(prog, "uAlpha")
        uEmissiveLoc = GLES20.glGetUniformLocation(prog, "uEmissive")
        uEffectModeLoc = GLES20.glGetUniformLocation(prog, "uEffectMode")
        uCameraPosLoc = GLES20.glGetUniformLocation(prog, "uCameraPos")

        val cvb = cubeVb ?: RedDragon3DMesh.createUnitCubeVertexBuffer().also { cubeVb = it }
        val cib = cubeIb ?: RedDragon3DMesh.createUnitCubeIndexBuffer().also { cubeIb = it }
        val dvb = discVb ?: RedDragon3DMesh.createDiscVertexBuffer().also { discVb = it }
        val dib = discIb ?: RedDragon3DMesh.createDiscIndexBuffer().also { discIb = it }
        val rvb = ringVb ?: RedDragon3DMesh.createRingVertexBuffer().also { ringVb = it }
        val rib = ringIb ?: RedDragon3DMesh.createRingIndexBuffer().also { ringIb = it }

        val bufs = IntArray(6)
        GLES20.glGenBuffers(6, bufs, 0)
        cubeVboId = bufs[0]
        cubeIboId = bufs[1]
        discVboId = bufs[2]
        discIboId = bufs[3]
        ringVboId = bufs[4]
        ringIboId = bufs[5]

        uploadFloatVbo(cubeVboId, cvb, RedDragon3DMesh.UNIT_CUBE_VERTICES.size)
        uploadShortIbo(cubeIboId, cib, RedDragon3DMesh.UNIT_CUBE_INDICES.size)
        uploadFloatVbo(discVboId, dvb, RedDragon3DMesh.DISC_VERTICES.size)
        uploadShortIbo(discIboId, dib, RedDragon3DMesh.DISC_INDICES.size)
        uploadFloatVbo(ringVboId, rvb, RedDragon3DMesh.RING_VERTICES.size)
        uploadShortIbo(ringIboId, rib, RedDragon3DMesh.RING_INDICES.size)

        world3DGlRenderer.onSurfaceCreated()

        glInitialized = true
        return true
    }

    fun release() {
        world3DGlRenderer.release()
        val bufs = intArrayOf(cubeVboId, cubeIboId, discVboId, discIboId, ringVboId, ringIboId)
        var deleteCount = 0
        for (i in bufs.indices) {
            if (bufs[i] != 0) {
                bufs[deleteCount++] = bufs[i]
            }
        }
        if (deleteCount > 0) {
            GLES20.glDeleteBuffers(deleteCount, bufs, 0)
        }
        cubeVboId = 0; cubeIboId = 0
        discVboId = 0; discIboId = 0
        ringVboId = 0; ringIboId = 0

        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
        if (vertexShaderId != 0) {
            GLES20.glDeleteShader(vertexShaderId)
            vertexShaderId = 0
        }
        if (fragmentShaderId != 0) {
            GLES20.glDeleteShader(fragmentShaderId)
            fragmentShaderId = 0
        }
        glInitialized = false
    }

    fun drawFrame(snapshot: RedDragonRenderSnapshot) {
        if (!glInitialized) return

        if (snapshot.mode == RedDragon3DRenderMode.GAMEPLAY) {
            drawGameplayWorldFrame(snapshot)
            return
        }

        val surfW = snapshot.surfaceWidth.coerceAtLeast(1)
        val surfH = snapshot.surfaceHeight.coerceAtLeast(1)

        // Clear full surface to transparent alpha = 0 so Lobby/Inventory canvas shows behind cleanly
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        GLES20.glViewport(0, 0, surfW, surfH)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glDepthMask(true)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val vpLeft = snapshot.viewportLeft.toInt()
        val vpW = snapshot.viewportDrawWidth.toInt().coerceAtLeast(1)
        val vpH = snapshot.viewportDrawHeight.toInt().coerceAtLeast(1)
        // OpenGL viewport Y is bottom-up
        val vpBottom = (surfH - (snapshot.viewportTop + snapshot.viewportDrawHeight)).toInt()
        GLES20.glViewport(vpLeft, vpBottom, vpW, vpH)

        val visibleHeightVoxels: Float
        val nearPlane: Float
        val farPlane: Float
        when (snapshot.mode) {
            RedDragon3DRenderMode.INVENTORY_EMBEDDED -> {
                visibleHeightVoxels = INVENTORY_VISIBLE_HEIGHT_VOXELS
                nearPlane = 4f
                farPlane = 240f
            }
            RedDragon3DRenderMode.LOBBY_HERO -> {
                visibleHeightVoxels = GameConstants.VIRTUAL_HEIGHT.toFloat() / LOBBY_VOXEL_TO_PX
                nearPlane = 5f
                farPlane = 260f
            }
            RedDragon3DRenderMode.GAMEPLAY -> {
                visibleHeightVoxels = snapshot.virtualHeight.toFloat() / GAMEPLAY_VOXEL_TO_PX
                nearPlane = 12f
                farPlane = 420f
            }
        }

        val aspect = vpW.toFloat() / vpH.toFloat()
        val camDist = visibleHeightVoxels / (2f * HALF_FOV_TAN)
        val visibleWidthVoxels = visibleHeightVoxels * aspect

        Matrix.perspectiveM(projMatrix, 0, FOV_Y_DEG, aspect, nearPlane, farPlane)
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, camDist, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val modelX = (snapshot.feetU - 0.5f) * visibleWidthVoxels
        val modelY = (0.5f - snapshot.feetV) * visibleHeightVoxels

        val yaw = when (snapshot.mode) {
            RedDragon3DRenderMode.GAMEPLAY -> {
                if (snapshot.facingRight) (PI.toFloat() * 0.5f) - GAMEPLAY_YAW_OFFSET
                else -(PI.toFloat() * 0.5f) + GAMEPLAY_YAW_OFFSET
            }
            RedDragon3DRenderMode.LOBBY_HERO, RedDragon3DRenderMode.INVENTORY_EMBEDDED -> snapshot.yawRad
        }
        val pitch = when (snapshot.mode) {
            RedDragon3DRenderMode.GAMEPLAY -> GAMEPLAY_PITCH
            RedDragon3DRenderMode.LOBBY_HERO, RedDragon3DRenderMode.INVENTORY_EMBEDDED -> HERO_PITCH
        }

        if (snapshot.mode == RedDragon3DRenderMode.GAMEPLAY && snapshot.isDead) {
            return
        }

        GLES20.glUseProgram(programId)
        GLES20.glUniform3f(uCameraPosLoc, 0f, 0f, camDist)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)

        // 1. Ground Contact Shadow Disc (translucent, depth write OFF)
        drawGroundShadow(snapshot, modelX, modelY)

        // 2. Gameplay Tail Swipe 3D Orbital Ring (translucent)
        if (snapshot.mode == RedDragon3DRenderMode.GAMEPLAY && snapshot.tailSwipeProgress in 0f..1f) {
            drawTailSwipeRing(snapshot, modelX, modelY, pitch, yaw)
        }

        // Skip drawing dragon body on invulnerability blink frames, matching original feel
        if (!(snapshot.mode == RedDragon3DRenderMode.GAMEPLAY && snapshot.invulnBlinkHidden)) {
            // 3. Mirrored Floor Reflection (Lobby / Inventory when reflections enabled)
            if ((snapshot.mode == RedDragon3DRenderMode.LOBBY_HERO || snapshot.mode == RedDragon3DRenderMode.INVENTORY_EMBEDDED) &&
                snapshot.reflectionQuality != ReflectionQuality.OFF
            ) {
                val reflAlpha = if (snapshot.reflectionQuality == ReflectionQuality.HIGH) 0.22f else 0.13f
                RedDragonBoneHierarchy.setIdentity(rootMatrix)
                RedDragonBoneHierarchy.translate(rootMatrix, modelX, modelY - 0.35f, 0f)
                RedDragonBoneHierarchy.scale(rootMatrix, 1f, -0.35f, 1f)
                RedDragonBoneHierarchy.rotateX(rootMatrix, pitch)
                RedDragonBoneHierarchy.rotateY(rootMatrix, yaw)

                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                GLES20.glFrontFace(GLES20.GL_CW) // Negative Y scale flips winding
                boneHierarchy.evaluate(snapshot.pose, rootMatrix)
                drawDragonHierarchy(alpha = reflAlpha)
                GLES20.glFrontFace(GLES20.GL_CCW)
            }

            // 4. Optional Gameplay Motion Blur Ghost Trail
            if (snapshot.mode == RedDragon3DRenderMode.GAMEPLAY &&
                snapshot.motionBlur &&
                (abs(snapshot.velocityX) > 95f || abs(snapshot.velocityY) > 150f)
            ) {
                val trailDx = (-snapshot.velocityX * 0.011f).coerceIn(-3.6f, 3.6f)
                val trailDy = (snapshot.velocityY * 0.006f).coerceIn(-2.4f, 2.4f)
                RedDragonBoneHierarchy.setIdentity(rootMatrix)
                RedDragonBoneHierarchy.translate(rootMatrix, modelX + trailDx, modelY + trailDy, -0.6f)
                RedDragonBoneHierarchy.rotateX(rootMatrix, pitch)
                RedDragonBoneHierarchy.rotateY(rootMatrix, yaw)

                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                GLES20.glFrontFace(GLES20.GL_CCW)
                boneHierarchy.evaluate(snapshot.pose, rootMatrix)
                drawDragonHierarchy(alpha = 0.22f)
            }

            // 5. Main Full-3D Red Dragon Character Pass (Opaque, Depth Write ON)
            RedDragonBoneHierarchy.setIdentity(rootMatrix)
            RedDragonBoneHierarchy.translate(rootMatrix, modelX, modelY, 0f)
            RedDragonBoneHierarchy.rotateX(rootMatrix, pitch)
            RedDragonBoneHierarchy.rotateY(rootMatrix, yaw)

            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDepthMask(true)
            GLES20.glFrontFace(GLES20.GL_CCW)
            boneHierarchy.evaluate(snapshot.pose, rootMatrix)
            drawDragonHierarchy(alpha = 1.0f)
        }

        // 6. Pooled 3D Fire Cubes & Cosmetic Ember Aura 3D Cubes (Translucent/Emissive)
        RedDragonBoneHierarchy.setIdentity(rootMatrix)
        RedDragonBoneHierarchy.translate(rootMatrix, modelX, modelY, 0f)
        RedDragonBoneHierarchy.rotateX(rootMatrix, pitch)
        RedDragonBoneHierarchy.rotateY(rootMatrix, yaw)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glFrontFace(GLES20.GL_CCW)

        drawFireCubes(snapshot, rootMatrix)
        if ((snapshot.mode == RedDragon3DRenderMode.LOBBY_HERO || snapshot.mode == RedDragon3DRenderMode.INVENTORY_EMBEDDED) &&
            snapshot.hasEmberAura
        ) {
            drawCosmeticEmberCubes(snapshot, modelX, modelY)
        }

        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawGameplayWorldFrame(snapshot: RedDragonRenderSnapshot) {
        val surfW = snapshot.surfaceWidth.coerceAtLeast(1)
        val surfH = snapshot.surfaceHeight.coerceAtLeast(1)
        val w3d = snapshot.world3D

        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        GLES20.glViewport(0, 0, surfW, surfH)
        if (w3d.isIndoor) {
            GLES20.glClearColor(0.06f, 0.06f, 0.11f, 1.0f)
        } else {
            GLES20.glClearColor(0.46f, 0.74f, 0.92f, 1.0f)
        }
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val aspect = surfW.toFloat() / surfH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 54f, aspect, 0.7f, 620f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            w3d.camPosX, w3d.camPosY, w3d.camPosZ,
            w3d.camTargetX, w3d.camTargetY, w3d.camTargetZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 1. Draw static 3D World Chunks (batched terrain, ramps, trees, ruins, dungeon, ceilings)
        world3DGlRenderer.drawWorldChunks(vpMatrix, w3d)

        // 2. Shared cube shader for dynamic world props, gates, enemies, dragon, and 3D particles
        GLES20.glUseProgram(programId)
        GLES20.glUniform3f(uCameraPosLoc, w3d.camPosX, w3d.camPosY, w3d.camPosZ)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glFrontFace(GLES20.GL_CCW)

        bindMesh(cubeVboId, cubeIboId)
        world3DGlRenderer.drawDynamicEntitiesAndEffects(
            vpMatrix = vpMatrix,
            snap = w3d,
            uMvpLoc = uMvpMatrixLoc,
            uModelLoc = uModelMatrixLoc,
            uNormalLoc = uNormalMatrixLoc,
            uColorLoc = uColorLoc,
            uAlphaLoc = uAlphaLoc,
            uEmissiveLoc = uEmissiveLoc,
            uEffectModeLoc = uEffectModeLoc
        )

        // 3. Draw 3D Red Dragon inside the same world space (scale 0.24f => ~4.3m tall)
        if (!snapshot.isDead && !snapshot.invulnBlinkHidden) {
            val dragonScale = 0.24f

            // Contact shadow disc under dragon feet
            if (snapshot.shadowTier != ShadowTier.NONE) {
                RedDragonBoneHierarchy.setIdentity(effectMatrix)
                RedDragonBoneHierarchy.translate(effectMatrix, w3d.dragonX, w3d.dragonY + 0.02f, w3d.dragonZ)
                RedDragonBoneHierarchy.scale(effectMatrix, 2.2f, 1f, 2.2f)
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                bindMesh(discVboId, discIboId)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, effectMatrix, 0)
                RedDragonBoneHierarchy.computeNormalMatrix3x3(effectMatrix, normalMatrix3x3)
                GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
                GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, effectMatrix, 0)
                GLES20.glUniformMatrix3fv(uNormalMatrixLoc, 1, false, normalMatrix3x3, 0)
                GLES20.glUniform3f(uColorLoc, 0.04f, 0.04f, 0.07f)
                GLES20.glUniform1f(uAlphaLoc, if (snapshot.onGround) 0.45f else 0.22f)
                GLES20.glUniform1f(uEmissiveLoc, 0f)
                GLES20.glUniform1f(uEffectModeLoc, 1.0f)
                GLES20.glDrawElements(GLES20.GL_TRIANGLES, RedDragon3DMesh.DISC_INDICES.size, GLES20.GL_UNSIGNED_SHORT, 0)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }

            // Tail Swipe 3D Orbital Ring
            if (snapshot.tailSwipeProgress in 0f..1f) {
                val prog = snapshot.tailSwipeProgress
                val radius = 2.5f + prog * 18f
                RedDragonBoneHierarchy.setIdentity(effectMatrix)
                RedDragonBoneHierarchy.translate(effectMatrix, w3d.dragonX, w3d.dragonY + 1.8f, w3d.dragonZ)
                RedDragonBoneHierarchy.scale(effectMatrix, radius, 1f, radius)
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                GLES20.glDisable(GLES20.GL_CULL_FACE)
                bindMesh(ringVboId, ringIboId)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, effectMatrix, 0)
                RedDragonBoneHierarchy.computeNormalMatrix3x3(effectMatrix, normalMatrix3x3)
                GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
                GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, effectMatrix, 0)
                GLES20.glUniformMatrix3fv(uNormalMatrixLoc, 1, false, normalMatrix3x3, 0)
                GLES20.glUniform3f(uColorLoc, 1.0f, 0.78f, 0.22f)
                GLES20.glUniform1f(uAlphaLoc, (1f - prog) * 0.8f)
                GLES20.glUniform1f(uEmissiveLoc, 2f)
                GLES20.glUniform1f(uEffectModeLoc, 2.0f)
                GLES20.glDrawElements(GLES20.GL_TRIANGLES, RedDragon3DMesh.RING_INDICES.size, GLES20.GL_UNSIGNED_SHORT, 0)
                GLES20.glEnable(GLES20.GL_CULL_FACE)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }

            RedDragonBoneHierarchy.setIdentity(rootMatrix)
            RedDragonBoneHierarchy.translate(
                rootMatrix,
                w3d.dragonX,
                RedDragon3DMesh.computeRootWorldY(w3d.dragonY, dragonScale),
                w3d.dragonZ
            )
            RedDragonBoneHierarchy.rotateY(rootMatrix, w3d.dragonYawRad)
            RedDragonBoneHierarchy.scale(rootMatrix, dragonScale, dragonScale, dragonScale)

            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDepthMask(true)
            GLES20.glFrontFace(GLES20.GL_CCW)
            boneHierarchy.evaluate(snapshot.pose, rootMatrix)
            drawDragonHierarchy(alpha = 1.0f)
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawGroundShadow(snapshot: RedDragonRenderSnapshot, modelX: Float, modelY: Float) {
        if (snapshot.shadowTier == ShadowTier.NONE) return
        if (snapshot.mode == RedDragon3DRenderMode.GAMEPLAY && !snapshot.onGround && snapshot.shadowTier < ShadowTier.HIGH) {
            return
        }
        val dropVoxels = if (snapshot.mode == RedDragon3DRenderMode.GAMEPLAY && !snapshot.onGround) {
            if (snapshot.groundShadowDropVoxels <= 0f) return
            snapshot.groundShadowDropVoxels
        } else {
            0f
        }
        val radiusX: Float
        val radiusZ: Float
        val alpha: Float
        when (snapshot.mode) {
            RedDragon3DRenderMode.LOBBY_HERO, RedDragon3DRenderMode.INVENTORY_EMBEDDED -> {
                radiusX = 6.2f
                radiusZ = 3.2f
                alpha = if (snapshot.shadowTier >= ShadowTier.HIGH) 0.58f else 0.44f
            }
            RedDragon3DRenderMode.GAMEPLAY -> {
                val heightFade = if (snapshot.onGround) 1f else (1f - (dropVoxels / 62f)).coerceIn(0.15f, 1f)
                radiusX = (4.2f + 2.8f * heightFade)
                radiusZ = (2.1f + 1.2f * heightFade)
                alpha = snapshot.groundShadowAlpha * heightFade * when (snapshot.shadowTier) {
                    ShadowTier.ULTRA -> 0.56f
                    ShadowTier.HIGH -> 0.50f
                    else -> 0.40f
                }
            }
        }
        if (alpha <= 0.02f) return

        RedDragonBoneHierarchy.setIdentity(effectMatrix)
        RedDragonBoneHierarchy.translate(effectMatrix, modelX, modelY - dropVoxels - 0.12f, 0f)
        RedDragonBoneHierarchy.rotateX(effectMatrix, 0.14f)
        RedDragonBoneHierarchy.scale(effectMatrix, radiusX, 1f, radiusZ)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glFrontFace(GLES20.GL_CCW)

        bindMesh(discVboId, discIboId)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, effectMatrix, 0)
        RedDragonBoneHierarchy.computeNormalMatrix3x3(effectMatrix, normalMatrix3x3)
        GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, effectMatrix, 0)
        GLES20.glUniformMatrix3fv(uNormalMatrixLoc, 1, false, normalMatrix3x3, 0)
        GLES20.glUniform3f(uColorLoc, 0.05f, 0.03f, 0.09f)
        GLES20.glUniform1f(uAlphaLoc, alpha)
        GLES20.glUniform1f(uEmissiveLoc, 0f)
        GLES20.glUniform1f(uEffectModeLoc, 1.0f)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, RedDragon3DMesh.DISC_INDICES.size, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun drawTailSwipeRing(
        snapshot: RedDragonRenderSnapshot,
        modelX: Float,
        modelY: Float,
        pitch: Float,
        yaw: Float
    ) {
        val progress = snapshot.tailSwipeProgress.coerceIn(0f, 1f)
        val alpha = (1f - progress) * 0.80f
        if (alpha <= 0.03f) return

        val outerRadius = 10f + progress * 22f
        RedDragonBoneHierarchy.setIdentity(effectMatrix)
        RedDragonBoneHierarchy.translate(effectMatrix, modelX, modelY, 0f)
        RedDragonBoneHierarchy.rotateX(effectMatrix, pitch)
        RedDragonBoneHierarchy.rotateY(effectMatrix, yaw)
        RedDragonBoneHierarchy.translate(effectMatrix, 0f, 6.2f + snapshot.pose.bodyPosY, 0f)
        RedDragonBoneHierarchy.scale(effectMatrix, outerRadius, 1f, outerRadius)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        bindMesh(ringVboId, ringIboId)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, effectMatrix, 0)
        RedDragonBoneHierarchy.computeNormalMatrix3x3(effectMatrix, normalMatrix3x3)
        GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, effectMatrix, 0)
        GLES20.glUniformMatrix3fv(uNormalMatrixLoc, 1, false, normalMatrix3x3, 0)
        GLES20.glUniform3f(uColorLoc, 1.0f, 0.78f, 0.22f)
        GLES20.glUniform1f(uAlphaLoc, alpha)
        GLES20.glUniform1f(uEmissiveLoc, 2f)
        GLES20.glUniform1f(uEffectModeLoc, 2.0f)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, RedDragon3DMesh.RING_INDICES.size, GLES20.GL_UNSIGNED_SHORT, 0)

        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private var hierarchyLastColor = Int.MIN_VALUE
    private var hierarchyLastEmissive = Float.NaN

    private fun drawDragonHierarchy(alpha: Float) {
        bindMesh(cubeVboId, cubeIboId)
        GLES20.glUniform1f(uAlphaLoc, alpha)
        GLES20.glUniform1f(uEffectModeLoc, 0.0f)
        hierarchyLastColor = Int.MIN_VALUE
        hierarchyLastEmissive = Float.NaN

        drawBoxList(RedDragonRigData.legBoxes, boneHierarchy.matLegL)
        drawBoxList(RedDragonRigData.legBoxes, boneHierarchy.matLegR)
        drawBoxList(RedDragonRigData.torsoBoxes, boneHierarchy.matBody)
        drawBoxList(RedDragonRigData.wingLeftBoxes, boneHierarchy.matWingL)
        drawBoxList(RedDragonRigData.wingRightBoxes, boneHierarchy.matWingR)
        drawBoxList(RedDragonRigData.armBoxes, boneHierarchy.matArmL)
        drawBoxList(RedDragonRigData.armBoxes, boneHierarchy.matArmR)
        for (i in 0 until 4) {
            drawBoxList(RedDragonRigData.tailSegmentBoxes[i], boneHierarchy.matTail[i])
        }
        drawBoxList(RedDragonRigData.tailTipBoxes, boneHierarchy.matTailTip)
        drawBoxList(RedDragonRigData.headBoxes, boneHierarchy.matHead)
        drawBoxList(RedDragonRigData.jawBoxes, boneHierarchy.matJaw)
    }

    private fun drawBoxList(boxes: List<VoxelBox>, parentMat: FloatArray) {
        for (i in boxes.indices) {
            val box = boxes[i]
            boneHierarchy.buildBoxModelMatrix(parentMat, box)
            val mat = boneHierarchy.matBox
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, mat, 0)
            RedDragonBoneHierarchy.computeNormalMatrix3x3(mat, normalMatrix3x3)

            GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, mat, 0)
            GLES20.glUniformMatrix3fv(uNormalMatrixLoc, 1, false, normalMatrix3x3, 0)

            val c = box.color
            if (c != hierarchyLastColor) {
                hierarchyLastColor = c
                val r = ((c ushr 16) and 0xFF) / 255f
                val g = ((c ushr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                GLES20.glUniform3f(uColorLoc, r, g, b)
            }
            if (box.emissive != hierarchyLastEmissive) {
                hierarchyLastEmissive = box.emissive
                GLES20.glUniform1f(uEmissiveLoc, box.emissive)
            }

            GLES20.glDrawElements(
                GLES20.GL_TRIANGLES,
                RedDragon3DMesh.UNIT_CUBE_INDEX_COUNT,
                GLES20.GL_UNSIGNED_SHORT,
                0
            )
        }
    }

    private fun drawFireCubes(snapshot: RedDragonRenderSnapshot, rootMat: FloatArray) {
        val invModelScale = 1f / RedDragonConstants.MODEL_SCALE
        val cubes = snapshot.pose.fireCubes
        var bound = false
        for (i in cubes.indices) {
            val pt = cubes[i]
            if (!pt.active) continue
            if (!bound) {
                bindMesh(cubeVboId, cubeIboId)
                GLES20.glUniform1f(uEffectModeLoc, 2.0f)
                GLES20.glUniform1f(uEmissiveLoc, 2.0f)
                bound = true
            }
            val lifeRatio = (pt.life / pt.maxLife.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val vx = pt.x * invModelScale
            val vy = pt.y * invModelScale
            val vz = pt.z * invModelScale
            val vSize = (pt.size * invModelScale * (0.45f + 0.55f * lifeRatio)).coerceAtLeast(0.22f)

            rootMat.copyInto(fireBoxMatrix)
            RedDragonBoneHierarchy.translate(fireBoxMatrix, vx, vy, vz)
            RedDragonBoneHierarchy.scale(fireBoxMatrix, vSize, vSize, vSize)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, fireBoxMatrix, 0)
            RedDragonBoneHierarchy.computeNormalMatrix3x3(fireBoxMatrix, normalMatrix3x3)

            GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, fireBoxMatrix, 0)
            GLES20.glUniformMatrix3fv(uNormalMatrixLoc, 1, false, normalMatrix3x3, 0)

            val c = pt.color
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            GLES20.glUniform3f(uColorLoc, r, g, b)
            GLES20.glUniform1f(uAlphaLoc, (lifeRatio * 1.15f).coerceIn(0f, 0.95f))

            GLES20.glDrawElements(
                GLES20.GL_TRIANGLES,
                RedDragon3DMesh.UNIT_CUBE_INDEX_COUNT,
                GLES20.GL_UNSIGNED_SHORT,
                0
            )
        }
    }

    private fun drawCosmeticEmberCubes(snapshot: RedDragonRenderSnapshot, modelX: Float, modelY: Float) {
        val emberCount = when (snapshot.particleTier) {
            ParticleTier.LOW -> 4
            ParticleTier.MEDIUM -> 6
            ParticleTier.HIGH -> 10
            ParticleTier.ULTRA -> 14
        }
        bindMesh(cubeVboId, cubeIboId)
        GLES20.glUniform1f(uEffectModeLoc, 2.0f)
        GLES20.glUniform1f(uEmissiveLoc, 2.0f)

        for (i in 0 until emberCount) {
            val phase = (snapshot.animTime * 0.55f + i.toFloat() / emberCount.toFloat()) % 1f
            val angle = i * 0.92f + snapshot.animTime * 1.4f
            val orbitR = 5.4f + (i % 3) * 2.1f
            val ex = modelX + cos(angle) * orbitR
            val ez = sin(angle) * orbitR
            val ey = modelY + 1.5f + phase * 18.5f
            val sz = (0.75f - phase * 0.42f).coerceAtLeast(0.28f)
            val alpha = (1f - phase) * 0.88f

            RedDragonBoneHierarchy.setIdentity(fireBoxMatrix)
            RedDragonBoneHierarchy.translate(fireBoxMatrix, ex, ey, ez)
            RedDragonBoneHierarchy.rotateY(fireBoxMatrix, angle * 1.3f)
            RedDragonBoneHierarchy.scale(fireBoxMatrix, sz, sz, sz)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, fireBoxMatrix, 0)
            RedDragonBoneHierarchy.computeNormalMatrix3x3(fireBoxMatrix, normalMatrix3x3)

            GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, fireBoxMatrix, 0)
            GLES20.glUniformMatrix3fv(uNormalMatrixLoc, 1, false, normalMatrix3x3, 0)

            val c = if (i % 2 == 0) PixelPalette.FIRE_YELLOW else PixelPalette.FIRE_ORANGE
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            GLES20.glUniform3f(uColorLoc, r, g, b)
            GLES20.glUniform1f(uAlphaLoc, alpha)

            GLES20.glDrawElements(
                GLES20.GL_TRIANGLES,
                RedDragon3DMesh.UNIT_CUBE_INDEX_COUNT,
                GLES20.GL_UNSIGNED_SHORT,
                0
            )
        }
    }

    private fun bindMesh(vboId: Int, iboId: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(
            aPositionLoc, 3, GLES20.GL_FLOAT, false,
            RedDragon3DMesh.VERTEX_STRIDE_BYTES, 0
        )
        GLES20.glEnableVertexAttribArray(aNormalLoc)
        GLES20.glVertexAttribPointer(
            aNormalLoc, 3, GLES20.GL_FLOAT, false,
            RedDragon3DMesh.VERTEX_STRIDE_BYTES, 3 * RedDragon3DMesh.BYTES_PER_FLOAT
        )
    }

    private fun uploadFloatVbo(vboId: Int, buffer: FloatBuffer, floatCount: Int) {
        buffer.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBufferData(
            GLES20.GL_ARRAY_BUFFER,
            floatCount * RedDragon3DMesh.BYTES_PER_FLOAT,
            buffer,
            GLES20.GL_STATIC_DRAW
        )
    }

    private fun uploadShortIbo(iboId: Int, buffer: ShortBuffer, shortCount: Int) {
        buffer.position(0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
        GLES20.glBufferData(
            GLES20.GL_ELEMENT_ARRAY_BUFFER,
            shortCount * RedDragon3DMesh.BYTES_PER_SHORT,
            buffer,
            GLES20.GL_STATIC_DRAW
        )
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}
