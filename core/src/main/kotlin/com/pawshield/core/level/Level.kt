package com.pawshield.core.level

import com.pawshield.core.geometry.Box
import com.pawshield.core.geometry.Circle
import com.pawshield.core.geometry.PlacedShape
import com.pawshield.core.geometry.Shape
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One puzzle, as stored in a JSON file. Units are metres in a [WIDTH] x [HEIGHT] portrait world
 * whose origin is the top left corner. Positions are object centres and angles are clockwise degrees.
 */
@Serializable
data class Level(
    val name: String,
    val hint: String = "",
    /** A line that wins with three stars. Hints show it, and tests play every level with it. */
    val solution: List<LinePoint>,
    /** Shows the solution right away and for free, to teach how the game works. */
    val showSolution: Boolean = false,
    /** How long the puppies must stay safe once the line has been drawn. */
    val surviveSeconds: Float,
    /** Longest line the player may draw, in metres. */
    val ink: Float,
    /** Winning with a line no longer than this earns the ink star. */
    val starInk: Float = ink * 0.7f,
    /** Multiplies the speed of the bees, to make later levels more hectic. */
    val beeSpeed: Float = 1f,
    /** Grip of the terrain: 0.6 is grass, 0.1 is ice. */
    val friction: Float = 0.6f,
    val puppies: List<PuppyDef>,
    val hives: List<HiveDef>,
    val solids: List<PieceDef> = emptyList(),
    val props: List<PropDef> = emptyList(),
    val hazards: List<HazardDef> = emptyList(),
) {
    init {
        require(surviveSeconds > 0) { "$name: surviveSeconds must be positive" }
        require(ink > 0) { "$name: ink must be positive" }
        require(starInk > 0 && starInk <= ink) { "$name: starInk must be between 0 and ink" }
        require(beeSpeed > 0) { "$name: beeSpeed must be positive" }
        require(friction >= 0) { "$name: friction must not be negative" }
        require(solution.size > 1) { "$name: solution must be a line" }
        require(puppies.isNotEmpty()) { "$name: needs a puppy" }
        require(hives.isNotEmpty()) { "$name: needs a hive" }
    }

    companion object {
        const val WIDTH = 10f
        const val HEIGHT = 16f

        fun parse(json: String): Level = Json.decodeFromString(json)
    }
}

@Serializable
data class LinePoint(val x: Float, val y: Float)

@Serializable
data class PuppyDef(val x: Float, val y: Float)

@Serializable
data class HiveDef(
    val x: Float,
    val y: Float,
    val bees: Int,
    /** Seconds before the first bee leaves. */
    val delay: Float = 0.3f,
    /** Seconds between bees. */
    val interval: Float = 0.3f,
)

/** Immovable terrain: a circle when [r] is set, otherwise a [w] x [h] box. */
@Serializable
data class PieceDef(
    val x: Float,
    val y: Float,
    val w: Float = 0f,
    val h: Float = 0f,
    val r: Float = 0f,
    val angle: Float = 0f,
) {
    val placed: PlacedShape get() = PlacedShape(shapeOf(w, h, r), x, y, Math.toRadians(angle.toDouble()).toFloat())
}

/** A loose object that falls, rolls and can be pushed. */
@Serializable
data class PropDef(
    val x: Float,
    val y: Float,
    val w: Float = 0f,
    val h: Float = 0f,
    val r: Float = 0f,
    val angle: Float = 0f,
    val density: Float = 1f,
) {
    val placed: PlacedShape get() = PlacedShape(shapeOf(w, h, r), x, y, Math.toRadians(angle.toDouble()).toFloat())
}

@Serializable
enum class HazardKind {
    @SerialName("water") WATER,
    @SerialName("spikes") SPIKES,
}

/** An area that ends the level when a puppy touches it. Everything else passes through. */
@Serializable
data class HazardDef(val kind: HazardKind, val x: Float, val y: Float, val w: Float, val h: Float) {
    val placed: PlacedShape get() = PlacedShape(Box(w, h), x, y)
}

private fun shapeOf(w: Float, h: Float, r: Float): Shape {
    require(r > 0 || (w > 0 && h > 0)) { "A piece needs either r or both w and h" }
    return if (r > 0) Circle(r) else Box(w, h)
}
