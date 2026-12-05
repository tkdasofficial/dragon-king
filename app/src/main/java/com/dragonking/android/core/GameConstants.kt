package com.dragonking.android.core

/**
 * Tuned Nintendo-style 2D platformer physics and grid constants.
 * All units are in logical pixels and seconds.
 */
object GameConstants {
    const val TILE_SIZE = 16
    const val VIRTUAL_HEIGHT = 192 // 12 tiles vertically
    const val MIN_VIRTUAL_WIDTH = 256
    const val MAX_VIRTUAL_WIDTH = 480

    const val FIXED_DT = 1f / 60f
    const val MAX_FRAME_DELTA = 0.05f

    // Dragon King 2D & 3D dimensions
    const val DRAGON_WIDTH = 12f
    const val DRAGON_HEIGHT = 18f
    const val DRAGON_SPRITE_W = 28
    const val DRAGON_SPRITE_H = 24
    const val DRAGON_3D_RADIUS = 1.6f
    const val DRAGON_3D_HEIGHT = 4.2f

    // 3D Third-Person Physics & Movement (1 unit = 1 meter, +Y up, calibrated for 30/60/90 FPS)
    const val WALK_SPEED_3D = 15.5f
    const val RUN_SPEED_3D = 26.5f
    const val ACCEL_GROUND_3D = 92f
    const val DECEL_GROUND_3D = 110f
    const val ACCEL_AIR_3D = 54f
    const val DECEL_AIR_3D = 18f
    const val DRAGON_TURN_RATE_RAD = 12.5f

    const val GRAVITY_3D = -86.0f
    const val JUMP_3D_VELOCITY = 38.05f
    const val DOUBLE_JUMP_3D_VELOCITY = 34.5f
    const val MAX_FALL_SPEED_3D = -72.0f
    const val STEP_UP_MAX_3D = 1.45f

    // Third-Person Camera Constants
    const val CAMERA_PITCH_MIN = 0.08f
    const val CAMERA_PITCH_MAX = 0.92f
    const val CAMERA_DEFAULT_YAW = 0f
    const val CAMERA_DEFAULT_PITCH = 0.34f
    const val CAMERA_DIST_CLOSE = 19f
    const val CAMERA_DIST_NORMAL = 25f
    const val CAMERA_DIST_FAR = 33f

    // Legacy 2D Physics Constants (preserved for helper compatibility)
    const val MOVE_ACCEL_GROUND = 1080f
    const val MOVE_DECEL_GROUND = 1350f
    const val MOVE_ACCEL_AIR = 880f
    const val MOVE_DECEL_AIR = 340f
    const val MAX_RUN_SPEED = 124f

    const val GRAVITY_UP = 580f
    const val GRAVITY_DOWN = 880f
    const val MAX_FALL_SPEED = 255f
    const val JUMP_VELOCITY = -263f
    const val DOUBLE_JUMP_VELOCITY = -263f
    const val MAX_JUMPS = 2
    const val DOUBLE_JUMP_WING_BOOST_TIME = 0.42f
    const val JUMP_CUT_MULTIPLIER = 0.45f

    const val COYOTE_TIME = 0.12f
    const val JUMP_BUFFER_TIME = 0.14f

    // Fire Breath & Dragon Combat Abilities (3D calibrated ranges)
    const val FIRE_DURATION = 0.24f
    const val FIRE_SPAWN_INTERVAL = 0.022f
    const val FIRE_RANGE_X = 34f
    const val FIRE_RANGE_Y = 12f
    const val NORMAL_FIRE_COOLDOWN = 0f
    const val NORMAL_FIRE_DAMAGE = 1
    const val NORMAL_FIRE_HIT_INTERVAL = 0.24f

    const val TAIL_SWIPE_COOLDOWN = 1.0f
    const val TAIL_SWIPE_DURATION = 0.36f
    const val TAIL_SWIPE_RADIUS = 24f
    const val TAIL_SWIPE_DAMAGE = 2
    const val TAIL_SWIPE_KNOCKBACK_MULT = 2.1f

    const val FIRE_BLAST_COOLDOWN = 5.0f
    const val FIRE_BLAST_DURATION = 0.42f
    const val FIRE_BLAST_RANGE_X = FIRE_RANGE_X * 2f
    const val FIRE_BLAST_DAMAGE = NORMAL_FIRE_DAMAGE * 3
    const val FIRE_BLAST_KNOCKBACK_MULT = 1.45f

    const val MAX_PARTICLES = 130

    const val INVULN_TIME = 1.15f
    const val MAX_HP = 3
}
