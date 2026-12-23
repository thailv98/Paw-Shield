package com.pawshield.core.game

import com.pawshield.core.geometry.PlacedShape
import com.pawshield.core.geometry.Vec
import com.pawshield.core.level.Level
import kotlin.math.min

/**
 * Follows the finger while a line is drawn. The tip walks towards the finger in small steps and
 * stops at obstacles or when the ink runs out, so a line can never pass through anything.
 */
class StrokeBuilder(
    private val maxLength: Float,
    private val clearance: Float,
    private val obstacles: List<PlacedShape>,
) {
    private val _points = mutableListOf<Vec>()
    val points: List<Vec> get() = _points

    var length = 0f
        private set

    fun moveTo(x: Float, y: Float) {
        val target = Vec(x.coerceIn(0f, Level.WIDTH), y.coerceIn(0f, Level.HEIGHT))
        if (_points.isEmpty()) {
            if (isFree(target)) _points += target
            return
        }
        while (true) {
            val tip = _points.last()
            val remaining = tip.distanceTo(target)
            val step = min(STEP, maxLength - length)
            if (remaining < STEP || step < MIN_STEP) return
            val next = Vec(
                tip.x + (target.x - tip.x) * step / remaining,
                tip.y + (target.y - tip.y) * step / remaining,
            )
            if (!isFree(next)) return
            _points += next
            length += step
        }
    }

    private fun isFree(p: Vec) = obstacles.none { it.distanceTo(p.x, p.y) < clearance }

    private companion object {
        const val STEP = 0.1f
        const val MIN_STEP = 0.01f
    }
}
