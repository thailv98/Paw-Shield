package com.pawshield.game.ui

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View

/** A view that is redrawn every frame while it can be seen, and costs nothing while it cannot. */
abstract class AnimatedView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var lastDraw = 0L

    protected var time = 0f
        private set

    protected abstract fun onFrame(canvas: Canvas, seconds: Float)

    final override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val seconds = if (lastDraw == 0L) 0f else ((now - lastDraw) / 1000f).coerceAtMost(0.1f)
        lastDraw = now
        time += seconds
        onFrame(canvas, seconds)
        if (isShown) postInvalidateOnAnimation()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        lastDraw = 0L
        if (isVisible) invalidate()
    }
}
