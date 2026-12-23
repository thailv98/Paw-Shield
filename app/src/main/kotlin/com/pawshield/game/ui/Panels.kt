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

/** A card over a dimmed screen that is opened and closed, and closed by the back button. */
open class Panel(val root: View, private val card: View) {
    /** Called whenever the panel opens or closes. */
    var onChange: () -> Unit = {}

    var isOpen = false
        private set

    open fun open() {
        isOpen = true
        root.scrollTo(0, 0)
        root.popIn(card)
        onChange()
    }

    open fun close() {
        if (!isOpen) return
        isOpen = false
        root.popOut()
        onChange()
    }
}
