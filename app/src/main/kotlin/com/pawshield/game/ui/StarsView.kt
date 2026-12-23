package com.pawshield.game.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import com.pawshield.core.game.StarRating
import com.pawshield.game.R
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Palette
import com.pawshield.game.render.ParticleShape
import com.pawshield.game.render.Particles
import com.pawshield.game.render.darker
import com.pawshield.game.render.layer
import kotlin.math.exp
import kotlin.math.sin

/** The three stars of a result, landing one after another with a burst. */
class StarsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : AnimatedView(context, attrs) {
    /** Called as each earned star lands, with its index. */
    var onStar: (Int) -> Unit = {}

    private var earned = 0
    private var landed = 0
    private var sinceShown = 0f
    private val brush = Brush()
    private val star = Path()
    private val particles = Particles(60)
    private var gold: Shader? = null

    fun show(count: Int) {
        earned = count
        landed = 0
        sinceShown = 0f
        particles.clear()
        contentDescription = context.getString(R.string.stars_earned, count, StarRating.MAX_STARS)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        gold = LinearGradient(0f, -1f, 0f, 1f, 0xFFFFE27A.toInt(), 0xFFFFAE1A.toInt(), Shader.TileMode.CLAMP)
    }

    override fun onFrame(canvas: Canvas, seconds: Float) {
        sinceShown += seconds
        val unit = minOf(width / 6.8f, height / 3f)
        for (i in 0 until StarRating.MAX_STARS) {
            val x = width / 2f + (i - 1) * unit * 2.1f
            // The middle star is bigger and higher.
            val size = unit * if (i == 1) 1.18f else 0.95f
            val y = height / 2f + if (i == 1) -unit * 0.08f else unit * 0.14f
            val tilt = (i - 1) * 9f
            canvas.layer {
                translate(x, y)
                rotate(tilt)
                scale(size, size)
                brush.starPath(star, 0f, 0f, 1f)
                drawPath(star, brush.stroke(Palette.ink, 0.3f))
                drawPath(star, brush.stroke(EMPTY, 0.12f))
                drawPath(star, brush.fill(EMPTY))
            }
            val t = sinceShown - FIRST_DELAY - i * STAR_DELAY
            if (i >= earned || t < 0) continue
            if (t > 0.12f && landed <= i) {
                landed = i + 1
                particles.burst(ParticleShape.STAR, 8, x, y, unit * 9, unit * 0.22f, 0.6f, Palette.star, drag = 3f)
                particles.add(ParticleShape.RING, x, y, 0f, 0f, unit * 1.5f, 0.35f, 0xFFFFF3C0.toInt())
                onStar(i)
            }
            // Falls in large and springs into place.
            val scale = 1 + 1.6f * exp(-14 * t) - 0.22f * exp(-5 * t) * sin(t * 22)
            canvas.layer {
                translate(x, y)
                rotate(tilt + 40 * exp(-12 * t))
                scale(size * scale, size * scale)
                brush.starPath(star, 0f, 0f, 1f)
                drawPath(star, brush.stroke(Palette.ink, 0.3f))
                drawPath(star, brush.stroke(darker(Palette.star, 0.12f), 0.12f))
                drawPath(star, brush.shaded(gold!!))
                brush.oval(this, -0.2f, -0.28f, 0.16f, 0.1f, brush.fill(0x99FFFFFF.toInt()))
            }
        }
        particles.update(seconds)
        particles.draw(canvas, brush)
    }

    private companion object {
        const val EMPTY = 0xFFD9CFC2.toInt()
        const val FIRST_DELAY = 0.35f
        const val STAR_DELAY = 0.38f
    }
}
