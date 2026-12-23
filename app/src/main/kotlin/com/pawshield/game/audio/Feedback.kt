package com.pawshield.game.audio

import android.view.View

/** The sound and touch of the user interface. */
class Feedback(val audio: GameAudio, val haptics: Haptics) {
    fun click() {
        audio.play(Sound.CLICK, 0.7f)
        haptics.tap()
    }

    fun denied() {
        audio.play(Sound.DENIED, 0.8f)
        haptics.tap()
    }

    /** Like setOnClickListener, but it can be heard and felt. */
    fun onTap(view: View, action: () -> Unit) = view.setOnClickListener {
        click()
        action()
    }
}
