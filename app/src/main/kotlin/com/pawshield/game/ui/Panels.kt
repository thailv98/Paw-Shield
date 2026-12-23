package com.pawshield.game.ui

import android.view.View
import android.view.animation.OvershootInterpolator

/** Shows a full screen panel: the dimmed background fades in and its card pops up. */
fun View.popIn(card: View) {
    animate().cancel()
    card.animate().cancel()
    visibility = View.VISIBLE
    alpha = 0f
    animate().alpha(1f).setDuration(160).withEndAction(null)
    card.scaleX = 0.8f
    card.scaleY = 0.8f
    card.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(OvershootInterpolator(1.4f))
}

fun View.popOut() {
    animate().cancel()
    animate().alpha(0f).setDuration(120).withEndAction { visibility = View.GONE }
}
