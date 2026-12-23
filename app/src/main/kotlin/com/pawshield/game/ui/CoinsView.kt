package com.pawshield.game.ui

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import com.pawshield.game.R
import java.text.NumberFormat
import kotlin.math.abs

/** A coin balance that counts towards new values instead of jumping. */
class CoinsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : TextView(context, attrs) {
    /** The value being shown or counted towards. */
    var value = -1
        private set

    private var shown = -1
    private var counter: ValueAnimator? = null
    private val format = NumberFormat.getIntegerInstance()

    /** Shows a balance at once. */
    fun set(coins: Int) {
        counter?.cancel()
        value = coins
        display(coins)
    }

    /** Shows a balance; changes count up or down while the view can be seen. */
    fun show(coins: Int) {
        if (coins == value) return
        val from = shown
        value = coins
        counter?.cancel()
        if (from < 0 || !isShown) {
            display(coins)
            return
        }
        counter = ValueAnimator.ofInt(from, coins).apply {
            duration = (250L + abs(coins - from) * 6L).coerceAtMost(1200L)
            interpolator = DecelerateInterpolator()
            addUpdateListener { display(it.animatedValue as Int) }
            start()
        }
        if (coins > from) pop()
    }

    private fun display(coins: Int) {
        shown = coins
        text = format.format(coins)
        contentDescription = resources.getQuantityString(R.plurals.coins, coins, coins)
    }

    fun pop() {
        animate().cancel()
        scaleX = 1.25f
        scaleY = 1.25f
        animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(3f))
    }

    /** Says no: there are not enough coins. */
    fun shake() {
        animate().cancel()
        val step = 6 * resources.displayMetrics.density
        android.animation.ObjectAnimator.ofFloat(this, "translationX", 0f, step, -step, step * 0.6f, -step * 0.6f, 0f)
            .setDuration(320).start()
    }

    override fun onDetachedFromWindow() {
        counter?.cancel()
        super.onDetachedFromWindow()
    }
}
