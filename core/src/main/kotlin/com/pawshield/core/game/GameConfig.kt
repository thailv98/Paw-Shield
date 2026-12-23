package com.pawshield.core.game

/** Every gameplay tuning value in one place. A clone can ship its own instance. */
data class GameConfig(
    val gravity: Float = 10f,

    val lineThickness: Float = 0.2f,
    val lineDensity: Float = 1.2f,
    val lineFriction: Float = 0.7f,
    /** Shorter scribbles are treated as an accidental tap and discarded. */
    val minLineLength: Float = 0.6f,

    val puppyRadius: Float = 0.5f,
    val puppyHealth: Int = 3,
    val puppyDensity: Float = 2f,

    val hiveRadius: Float = 0.55f,

    val beeRadius: Float = 0.19f,
    val beeDensity: Float = 1f,
    val beeSpeed: Float = 3.4f,
    /** Acceleration limit; also decides how hard a bee can push a line. */
    val beeAcceleration: Float = 16f,
    /** Seconds before the same bee can sting again. */
    val stingCooldown: Float = 0.7f,
)
