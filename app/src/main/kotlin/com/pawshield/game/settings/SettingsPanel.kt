package com.pawshield.game.settings

import android.view.View
import android.widget.CompoundButton
import android.widget.SeekBar
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.ui.popIn
import com.pawshield.game.ui.popOut
import kotlin.math.roundToInt

/**
 * Shows the settings over any screen.
 *
 * @param onPreview called while a slider moves, to hear the change
 * @param onChange called with every change that should be remembered
 */
class SettingsPanel(
    private val root: View,
    private val feedback: Feedback,
    private val onPreview: (Settings) -> Unit,
    private val onChange: ((Settings) -> Settings) -> Unit,
    private val onClose: () -> Unit,
) {
    private var settings = Settings()
    private val music: SeekBar = root.findViewById(R.id.setting_music)
    private val sound: SeekBar = root.findViewById(R.id.setting_sound)
    private val mute: CompoundButton = root.findViewById(R.id.setting_mute)
    private val vibration: CompoundButton = root.findViewById(R.id.setting_vibration)
    private val motion: CompoundButton = root.findViewById(R.id.setting_motion)
    private var isSliding = false

    var isOpen = false
        private set

    init {
        slider(music) { settings, volume -> settings.copy(musicVolume = volume) }
        slider(sound) { settings, volume -> settings.copy(soundVolume = volume) }
        switch(mute) { settings, on -> settings.copy(muted = on) }
        switch(vibration) { settings, on -> settings.copy(vibration = on) }
        switch(motion) { settings, on -> settings.copy(reduceMotion = on) }
        feedback.onTap(root.findViewById(R.id.settings_done), ::close)
    }

    /** Call whenever the stored settings change. */
    fun show(settings: Settings) {
        this.settings = settings
        if (!isSliding) {
            music.progress = (settings.musicVolume * music.max).roundToInt()
            sound.progress = (settings.soundVolume * sound.max).roundToInt()
        }
        mute.isChecked = settings.muted
        vibration.isChecked = settings.vibration
        motion.isChecked = settings.reduceMotion
    }

    fun open() {
        isOpen = true
        root.popIn(root.findViewById(R.id.settings_card))
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        root.popOut()
        onClose()
    }

    private fun slider(bar: SeekBar, set: (Settings, Float) -> Settings) =
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            private val volume get() = bar.progress / bar.max.toFloat()

            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                onPreview(set(settings, volume))
                // Keyboards and screen readers move the slider without touching it.
                if (!isSliding) save()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
                isSliding = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                isSliding = false
                save()
                feedback.click()
            }

            private fun save() {
                val chosen = volume
                onChange { set(it, chosen) }
            }
        })

    /** Reacts to clicks only, as [show] changes the state too. */
    private fun switch(view: CompoundButton, set: (Settings, Boolean) -> Settings) = feedback.onTap(view) {
        val on = view.isChecked
        onChange { set(it, on) }
    }
}
