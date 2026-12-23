package com.pawshield.core.geometry

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** World space is measured in metres with x to the right and y pointing DOWN, like the screen. */
data class Vec(val x: Float, val y: Float) {
    fun distanceTo(other: Vec): Float = hypot(other.x - x, other.y - y)
}

sealed interface Shape {
    /** Distance from the shape's centre to its furthest point. */
    val reach: Float
}

data class Box(val width: Float, val height: Float) : Shape {
    override val reach get() = hypot(width, height) / 2
}

data class Circle(val radius: Float) : Shape {
    override val reach get() = radius
}

/** A [shape] positioned at ([x], [y]) and rotated by [angle] radians. */
data class PlacedShape(val shape: Shape, val x: Float, val y: Float, val angle: Float = 0f) {

    /** Distance from the point to the shape's surface; 0 when the point is inside. */
    fun distanceTo(px: Float, py: Float): Float {
        val dx = px - x
        val dy = py - y
        return when (shape) {
            is Circle -> max(0f, hypot(dx, dy) - shape.radius)
            is Box -> {
                val c = cos(angle)
                val s = sin(angle)
                val outsideX = max(0f, abs(dx * c + dy * s) - shape.width / 2)
                val outsideY = max(0f, abs(dy * c - dx * s) - shape.height / 2)
                hypot(outsideX, outsideY)
            }
        }
    }
}

/** Drops points that lie within [tolerance] of the simplified line (Ramer-Douglas-Peucker). */
fun simplify(points: List<Vec>, tolerance: Float): List<Vec> {
    if (points.size < 3) return points
    val keep = BooleanArray(points.size)
    keep[0] = true
    keep[points.lastIndex] = true
    val pending = ArrayDeque(listOf(0 to points.lastIndex))
    while (pending.isNotEmpty()) {
        val (first, last) = pending.removeLast()
        var furthest = -1
        var furthestDistance = tolerance
        for (i in first + 1 until last) {
            val d = distanceToSegment(points[i], points[first], points[last])
            if (d > furthestDistance) {
                furthest = i
                furthestDistance = d
            }
        }
        if (furthest >= 0) {
            keep[furthest] = true
            pending += first to furthest
            pending += furthest to last
        }
    }
    return points.filterIndexed { i, _ -> keep[i] }
}

private fun distanceToSegment(p: Vec, a: Vec, b: Vec): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lengthSquared = dx * dx + dy * dy
    if (lengthSquared == 0f) return p.distanceTo(a)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}
