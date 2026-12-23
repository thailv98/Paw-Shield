package com.pawshield.game.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/** Short vibrations that go with touches and hits. */
class Haptics(context: Context) {
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    var isEnabled = true

    fun tap() = vibrate(12, 70)

    fun thud(strength: Float) = vibrate(15 + (25 * strength).toLong(), 60 + (150 * strength).toInt())

    fun sting() = vibrate(70, 230)

    fun success() = pattern(longArrayOf(0, 30, 70, 30, 70, 90))

    fun failure() = pattern(longArrayOf(0, 120, 80, 180))

    private fun vibrate(milliseconds: Long, amplitude: Int) {
        val vibrator = vibrator?.takeIf { isEnabled && it.hasVibrator() } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(milliseconds, amplitude))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(milliseconds)
        }
    }

    private fun pattern(timings: LongArray) {
        val vibrator = vibrator?.takeIf { isEnabled && it.hasVibrator() } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(timings, -1)
        }
    }
}
