package com.pawshield.game.play

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Palette
import com.pawshield.game.render.lighter

/** How much line is left, with a star at the point that must not be passed to earn it. */
class InkBarView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val brush = Brush()
    private val star = Path()
    private var inkLeft = 1f
    private var starAt = 0.5f

    fun show(inkLeft: Float, starAt: Float) {
        if (inkLeft == this.inkLeft && starAt == this.starAt) return
        this.inkLeft = inkLeft
        this.starAt = starAt
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (layoutDirection == LAYOUT_DIRECTION_RTL) canvas.scale(-1f, 1f, width / 2f, 0f)
        val cy = height / 2f
        val half = height * 0.27f
        val line = height * 0.075f
        val inset = height * 0.4f
        val left = inset
        val right = width - inset
        canvas.drawRoundRect(left - line, cy - half - line, right + line, cy + half + line, half + line, half + line, brush.fill(Palette.ink))
        canvas.drawRoundRect(left, cy - half, right, cy + half, half, half, brush.fill(0xFFE9DDCB.toInt()))
        val hasStar = inkLeft >= starAt
        val end = left + (right - left) * inkLeft
        if (inkLeft > 0.01f) {
            val color = if (inkLeft < 0.1f) Palette.hurt else Palette.line
            val r = minOf(half, (end - left) / 2)
            canvas.drawRoundRect(left, cy - half, end, cy + half, r, r, brush.fill(color))
            if (end - left > half * 2) {
                canvas.drawRoundRect(left + half * 0.7f, cy - half * 0.65f, end - half * 0.7f, cy - half * 0.2f, half, half, brush.fill(lighter(color, 0.45f)))
            }
        }
        brush.starPath(star, left + (right - left) * starAt, cy + height * 0.02f, height * 0.36f)
        canvas.drawPath(star, brush.stroke(Palette.ink, height * 0.16f))
        canvas.drawPath(star, brush.fill(if (hasStar) Palette.star else 0xFFB8ADA8.toInt()))
    }
}
