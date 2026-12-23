package com.pawshield.game.rewards

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import com.pawshield.core.economy.Reward
import com.pawshield.game.R
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Palette
import com.pawshield.game.render.ParticleShape
import com.pawshield.game.render.Particles
import com.pawshield.game.render.darker
import com.pawshield.game.render.layer
import com.pawshield.game.render.lighter
import com.pawshield.game.render.mix
import com.pawshield.game.render.withAlpha
import com.pawshield.game.ui.AnimatedView
import com.pawshield.game.ui.Fonts
import kotlin.math.exp
import kotlin.math.sin

/** One day of the week of daily treats. */
@SuppressLint("ViewConstructor")
class DailyCellView(context: Context, private val day: Int, private val reward: Reward) : AnimatedView(context, null) {
    enum class State { CLAIMED, TODAY, WAITING, LATER }

    var state = State.LATER
        set(value) {
            if (field == value) return
            field = value
            describe()
            invalidate()
        }

    private val dp = resources.displayMetrics.density
    private val brush = Brush()
    private val particles = Particles(50)
    private val coin: Drawable = context.getDrawable(R.drawable.ic_coin)!!.mutate()
    private val hint: Drawable = context.getDrawable(R.drawable.ic_hint)!!.mutate()
    private val check: Drawable = context.getDrawable(R.drawable.ic_check)!!.mutate()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Fonts.title(this@DailyCellView)
        color = Palette.ink
    }
    private var sinceCelebration = 10f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        describe()
    }

    /** Pops and sparkles, for the day just claimed. */
    fun celebrate() {
        sinceCelebration = 0f
        particles.burst(ParticleShape.STAR, 14, width / 2f, height / 2f, 260 * dp, 7 * dp, 0.8f, Palette.star, drag = 3f)
        particles.burst(ParticleShape.CONFETTI, 10, width / 2f, height / 2f, 200 * dp, 4 * dp, 1f, Palette.confetti[day % 6], gravity = 400 * dp)
    }

    private fun describe() {
        val coins = resources.getQuantityString(R.plurals.coins, reward.coins, reward.coins)
        val what = if (reward.hints == 0) coins else context.getString(
            R.string.reward_coins_hints, coins, resources.getQuantityString(R.plurals.free_hints, reward.hints, reward.hints),
        )
        contentDescription = context.getString(
            when (state) {
                State.CLAIMED -> R.string.daily_cell_claimed
                State.TODAY -> R.string.daily_cell_today
                else -> R.string.daily_cell_later
            },
            day + 1, what,
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (HEIGHT_DP * dp).toInt())

    override fun onFrame(canvas: Canvas, seconds: Float) {
        sinceCelebration += seconds
        val pad = 4 * dp
        val radius = 14 * dp
        val pop = 1 + 0.25f * exp(-7 * sinceCelebration) * sin(sinceCelebration * 18)
        val breathe = if (state == State.TODAY) 1 + 0.035f * sin(time * 4) else 1f
        // Inside the layer, width and height would be the canvas's own.
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.layer {
            scale(pop * breathe, pop * breathe, w / 2f, h / 2f)
            val face = when (state) {
                State.CLAIMED -> mix(Palette.good, Palette.cream, 0.55f)
                State.TODAY -> Palette.star
                State.WAITING, State.LATER -> Palette.cream
            }
            if (state == State.TODAY) {
                drawRoundRect(0f, 0f, w, h, radius + pad, radius + pad, brush.fill(withAlpha(Palette.star, 0.35f + 0.2f * sin(time * 4))))
            }
            drawRoundRect(pad, pad, w - pad, h - pad, radius, radius, brush.fill(Palette.ink))
            drawRoundRect(pad + 2.5f * dp, pad + 2.5f * dp, w - pad - 2.5f * dp, h - pad - 2.5f * dp, radius - 2, radius - 2, brush.fill(darker(face, 0.15f)))
            drawRoundRect(pad + 2.5f * dp, pad + 2.5f * dp, w - pad - 2.5f * dp, h - pad - 6 * dp, radius - 2, radius - 2, brush.fill(face))

            text.textSize = 12 * dp
            text.color = if (state == State.TODAY) Palette.ink else lighter(Palette.ink, 0.25f)
            drawText(context.getString(R.string.daily_day, day + 1), w / 2f, pad + 19 * dp, text)

            val size = (if (reward.coins >= 100) 34 else 28) * dp
            val icons = if (reward.hints > 0) 2 else 1
            val gap = 4 * dp
            var x = w / 2f - (icons * size + (icons - 1) * gap) / 2
            val y = h / 2f - size / 2 + 3 * dp
            for (icon in listOf(coin, hint).take(icons)) {
                icon.setBounds(x.toInt(), y.toInt(), (x + size).toInt(), (y + size).toInt())
                icon.alpha = if (state == State.CLAIMED) 150 else 255
                icon.draw(this)
                x += size + gap
            }
            text.textSize = 15 * dp
            text.color = Palette.ink
            val amount = if (reward.hints > 0) "${reward.coins} + ${reward.hints}" else reward.coins.toString()
            drawText(amount, w / 2f, h - pad - 13 * dp, text)
            if (state == State.CLAIMED) {
                val size = 22 * dp
                val left = w - pad - size + 4 * dp
                val top = pad - 4 * dp
                check.setBounds(left.toInt(), top.toInt(), (left + size).toInt(), (top + size).toInt())
                check.draw(this)
            }
        }
        particles.update(seconds)
        particles.draw(canvas, brush)
    }

    private companion object {
        const val HEIGHT_DP = 104
    }
}
