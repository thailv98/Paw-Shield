package com.pawshield.game.ui

import android.content.Context
import android.util.AttributeSet
import android.view.animation.OvershootInterpolator
import android.widget.TextView

/** A short message that pops up at the bottom and leaves by itself, in the style of the game. */
class MessageView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : TextView(context, attrs) {
    private val hide = Runnable { animate().alpha(0f).translationY(height.toFloat()).setDuration(200).withEndAction { visibility = GONE } }

    init {
        visibility = GONE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    fun show(message: String) {
        text = message
        removeCallbacks(hide)
        animate().cancel()
        visibility = VISIBLE
        alpha = 0f
        translationY = 40 * resources.displayMetrics.density
        animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(OvershootInterpolator()).withEndAction(null)
        postDelayed(hide, SHOW_MS)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hide)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val SHOW_MS = 2200L
    }
}
