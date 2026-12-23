package com.pawshield.game.play

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.pawshield.game.R
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Palette
import com.pawshield.game.render.mix
import com.pawshield.game.ui.Fonts
import kotlin.math.ceil

/** The remaining seconds in a ring that empties and changes from green to red. */
class CountdownView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val brush = Brush()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.ink
        textAlign = Paint.Align.CENTER
        typeface = Fonts.title(this@CountdownView)
    }
    private var total = 1f
    private var left = 1f
    private var seconds = -1

    /** Whole seconds shown at the moment. */
    val shownSeconds get() = seconds

    fun show(left: Float, total: Float) {
        if (left == this.left && total == this.total && seconds >= 0) return
        this.left = left
        this.total = total
        val new = ceil(left).toInt()
        if (new != seconds) {
            seconds = new
            contentDescription = resources.getQuantityString(R.plurals.seconds_left, new, new)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy) * 0.86f
        val fraction = (left / total).coerceIn(0f, 1f)
        // The last seconds beat.
        val urgent = seconds in 1..3 && left < total
        val beat = if (urgent) 1 + 0.12f * (left - (seconds - 1)).coerceIn(0f, 1f) else 1f
        canvas.scale(beat, beat, cx, cy)
        canvas.drawCircle(cx, cy, radius, brush.fill(Palette.ink))
        canvas.drawCircle(cx, cy, radius * 0.92f, brush.fill(Palette.cream))
        val color = if (fraction > 0.5f) mix(Palette.star, Palette.good, fraction * 2 - 1) else mix(Palette.hurt, Palette.star, fraction * 2)
        val ring = radius * 0.78f
        canvas.drawCircle(cx, cy, ring, brush.stroke(0x263B2F4A, radius * 0.2f))
        if (fraction > 0) {
            canvas.drawArc(cx - ring, cy - ring, cx + ring, cy + ring, -90f, 360 * fraction, false, brush.stroke(color, radius * 0.2f))
        }
        text.textSize = radius * 0.86f
        text.color = if (urgent) 0xFFC2283A.toInt() else Palette.ink
        canvas.drawText(seconds.coerceAtLeast(0).toString(), cx, cy - (text.ascent() + text.descent()) / 2, text)
    }
}
