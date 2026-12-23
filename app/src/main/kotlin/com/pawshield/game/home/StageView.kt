package com.pawshield.game.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.util.AttributeSet
import com.pawshield.game.render.BeePainter
import com.pawshield.game.render.Brush
import com.pawshield.game.render.GameTheme
import com.pawshield.game.render.Mood
import com.pawshield.game.render.Palette
import com.pawshield.game.render.ParticleShape
import com.pawshield.game.render.Particles
import com.pawshield.game.render.PuppyAnimator
import com.pawshield.game.render.PuppyPainter
import com.pawshield.game.render.darker
import com.pawshield.game.render.layer
import com.pawshield.game.render.lighter
import com.pawshield.game.ui.AnimatedView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The title scene: Biscuit safe under a line while bees circle outside. Reacts to being petted. */
class StageView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : AnimatedView(context, attrs) {
    var theme = GameTheme()
        set(value) {
            field = value
            ground = null
            invalidate()
        }

    private val brush = Brush()
    private val puppy = PuppyPainter(brush)
    private val bees = BeePainter(brush)
    private val animator = PuppyAnimator()
    private val particles = Particles(40)
    private var ground: Shader? = null
    private var happyFor = 0f

    /** The puppy is delighted for a moment. */
    fun pet() {
        happyFor = 1.6f
        particles.burst(ParticleShape.STAR, 10, 0f, -0.4f, 4f, 0.16f, 0.8f, Palette.star, gravity = 3f)
        invalidate()
    }

    override fun onFrame(canvas: Canvas, seconds: Float) {
        happyFor = (happyFor - seconds).coerceAtLeast(0f)
        // One unit is a puppy radius; the scene is 6.4 wide and 5.2 high.
        val unit = minOf(width / 6.4f, height / 5.2f)
        val centerX = width / 2f
        val centerY = height - unit * 1.95f
        canvas.layer {
            translate(centerX, centerY)
            scale(unit, unit)
            drawGround(this)
            val lead = 1.1f + time * 1.1f
            animator.update(
                seconds,
                if (happyFor > 0) Mood.VICTORY else Mood.CALM,
                cos(lead), sin(lead) * 0.5f - 0.3f,
            )
            puppy.draw(this, 0f, 0f, 1f, animator.pose, time)
            drawShield(this)
            for (i in 0 until BEES) {
                val angle = lead + i * 2 * PI.toFloat() / BEES
                // They keep to the air above the ground.
                val swing = PI.toFloat() + (0.5f + 0.5f * sin(angle)) * PI.toFloat()
                val direction = cos(angle)
                bees.drawBee(
                    this, cos(swing) * 2.65f, sin(swing) * 2.6f + 0.1f + sin(time * 3 + i * 2) * 0.12f,
                    -sin(swing) * direction * 3, cos(swing) * direction, 0.27f, i, time,
                )
            }
            particles.update(seconds)
            particles.draw(this, brush)
        }
    }

    private fun drawGround(canvas: Canvas) {
        val shader = ground ?: LinearGradient(
            0f, 0.7f, 0f, 1.7f, lighter(theme.surface, 0.12f), darker(theme.surface, 0.12f), Shader.TileMode.CLAMP,
        ).also { ground = it }
        brush.outlined(canvas, 0f, 1.35f, 2.75f, 0.48f, 0.06f, brush.shaded(shader))
        brush.oval(canvas, 0f, 1.12f, 2.1f, 0.16f, brush.fill(lighter(theme.surface, 0.35f)))
    }

    private fun drawShield(canvas: Canvas) {
        val path = brush.path
        path.rewind()
        path.moveTo(-1.75f, 1.05f)
        path.cubicTo(-2.1f, -3f, 2.1f, -3f, 1.75f, 1.05f)
        canvas.drawPath(path, brush.stroke(Palette.ink, 0.26f))
        canvas.drawPath(path, brush.stroke(Palette.line, 0.15f))
        canvas.drawPath(path, brush.stroke(Palette.lineLight, 0.045f))
    }

    private companion object {
        const val BEES = 3
    }
}
