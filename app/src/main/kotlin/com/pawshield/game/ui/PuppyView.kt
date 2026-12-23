package com.pawshield.game.ui

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Mood
import com.pawshield.game.render.PuppyAnimator
import com.pawshield.game.render.PuppyPainter

/** Biscuit on a panel. */
class PuppyView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : AnimatedView(context, attrs) {
    var mood = Mood.CALM

    private val painter = PuppyPainter(Brush())
    private val animator = PuppyAnimator()

    override fun onFrame(canvas: Canvas, seconds: Float) {
        animator.update(seconds, mood)
        val radius = minOf(width / 2.4f, height / 3.3f)
        painter.draw(canvas, width / 2f, height - radius * 1.15f, radius, animator.pose, time)
    }
}
