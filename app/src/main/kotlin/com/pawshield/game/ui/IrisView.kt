package com.pawshield.game.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.core.animation.doOnEnd
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Palette
import com.pawshield.game.render.withAlpha
import kotlin.math.hypot

/**
 * The transition between screens: a circle closes, the screen changes unseen, the circle opens again.
 * That also hides the moment it takes to prepare a level. Touches are swallowed meanwhile.
 */
class IrisView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    var reduceMotion = false

    val isRunning get() = visibility == VISIBLE

    private val brush = Brush()
    private val hole = Path().apply { fillType = Path.FillType.EVEN_ODD }

    /** How far the circle is open, 0..1. */
    private var opening = 1f
    private var animator: ValueAnimator? = null

    init {
        isClickable = true
        visibility = GONE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Runs [change] while nothing can be seen. Ignored when a transition is already running. */
    fun run(change: () -> Unit) {
        if (isRunning) return
        visibility = VISIBLE
        animate(0f) {
            change()
            // Give the new screen one frame to lay out and draw before showing it.
            postOnAnimation {
                postOnAnimation { animate(1f) { visibility = GONE } }
            }
        }
    }

    private fun animate(to: Float, onEnd: () -> Unit) {
        animator = ValueAnimator.ofFloat(opening, to).apply {
            duration = if (to == 0f) CLOSE_MS else OPEN_MS
            interpolator = if (to == 0f) AccelerateInterpolator() else DecelerateInterpolator()
            addUpdateListener {
                opening = it.animatedValue as Float
                invalidate()
            }
            doOnEnd { onEnd() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.removeAllListeners()
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (reduceMotion) {
            canvas.drawColor(withAlpha(Palette.ink, 1 - opening))
            return
        }
        val radius = opening * hypot(width / 2f, height / 2f) * 1.05f
        hole.rewind()
        hole.fillType = Path.FillType.EVEN_ODD
        hole.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        hole.addCircle(width / 2f, height / 2f, radius, Path.Direction.CW)
        canvas.drawPath(hole, brush.fill(Palette.ink))
        val rim = 7 * resources.displayMetrics.density
        if (radius > rim) canvas.drawCircle(width / 2f, height / 2f, radius, brush.stroke(Palette.line, rim))
    }

    private companion object {
        const val CLOSE_MS = 240L
        const val OPEN_MS = 340L
    }
}
