package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Shared paints and shape helpers, so that painters stay short and allocate nothing per frame. */
class Brush {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaded = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val path = Path()

    fun fill(color: Int): Paint = fill.also { it.color = color }

    fun shaded(shader: Shader): Paint = shaded.also { it.shader = shader }

    fun stroke(color: Int, width: Float): Paint = stroke.also {
        it.color = color
        it.strokeWidth = width
    }

    fun oval(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, paint: Paint) =
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint)

    /** A filled oval with an ink outline of the given width around it. */
    fun outlined(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, width: Float, paint: Paint) {
        // The outline goes first and reaches outwards only, which keeps small shapes from clogging up.
        canvas.drawOval(cx - rx - width, cy - ry - width, cx + rx + width, cy + ry + width, inkFill)
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint)
    }

    private val inkFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.ink }

    fun starPath(target: Path, cx: Float, cy: Float, radius: Float, rotation: Float = 0f): Path {
        target.rewind()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) radius else radius * 0.5f
            val a = rotation - PI_HALF + i * PI_HALF * 0.4f
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            if (i == 0) target.moveTo(x, y) else target.lineTo(x, y)
        }
        target.close()
        return target
    }

    private companion object {
        const val PI_HALF = 1.5707964f
    }
}

/** Saves and restores around [draw]; inlined, so it costs nothing extra. */
inline fun Canvas.layer(draw: Canvas.() -> Unit) {
    val count = save()
    draw()
    restoreToCount(count)
}
