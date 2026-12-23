package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** Shared paints and shape helpers, so painters stay short and allocate nothing per frame. */
class Brush(val theme: GameTheme) {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val path = Path()

    fun fill(color: Int): Paint = fill.also { it.color = color }

    fun stroke(color: Int, width: Float): Paint = stroke.also {
        it.color = color
        it.strokeWidth = width
    }

    fun outlinedOval(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, fill(color))
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, stroke(theme.outline, OUTLINE))
    }

    fun outlinedPath(canvas: Canvas, color: Int) {
        canvas.drawPath(path, fill(color))
        canvas.drawPath(path, stroke(theme.outline, OUTLINE))
    }

    companion object {
        /** Outline width in metres. */
        const val OUTLINE = 0.05f
    }
}
