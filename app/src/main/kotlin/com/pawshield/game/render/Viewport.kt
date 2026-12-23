package com.pawshield.game.render

import com.pawshield.core.level.Level
import kotlin.math.min

/** Maps world metres to view pixels, keeping the whole level visible below the HUD. */
data class Viewport(val scale: Float, val offsetX: Float, val offsetY: Float) {
    fun toWorldX(px: Float) = (px - offsetX) / scale
    fun toWorldY(py: Float) = (py - offsetY) / scale

    companion object {
        fun fit(width: Int, height: Int, topInset: Int): Viewport {
            val available = (height - topInset).coerceAtLeast(1)
            val scale = min(width / Level.WIDTH, available / Level.HEIGHT).coerceAtLeast(0.01f)
            return Viewport(
                scale,
                (width - Level.WIDTH * scale) / 2,
                topInset + (available - Level.HEIGHT * scale) / 2,
            )
        }
    }
}
