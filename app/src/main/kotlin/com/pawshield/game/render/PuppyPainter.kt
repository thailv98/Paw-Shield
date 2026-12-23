package com.pawshield.game.render

import android.graphics.Canvas
import com.pawshield.core.game.Puppy
import kotlin.math.abs
import kotlin.math.sin

enum class Mood { CALM, SCARED, HAPPY, SAD }

/** Draws a puppy inside its circular body, facing the player. */
class PuppyPainter(private val brush: Brush) {
    private val theme = brush.theme

    fun draw(canvas: Canvas, puppy: Puppy, radius: Float, mood: Mood, time: Float) {
        val hurt = puppy.sinceHurt < HURT_SECONDS
        canvas.save()
        canvas.translate(puppy.body.x, puppy.body.y)
        when {
            hurt -> canvas.translate(sin(time * 60) * 0.05f, 0f)
            mood == Mood.HAPPY -> canvas.translate(0f, -abs(sin(time * 7)) * 0.35f)
            mood == Mood.SCARED -> canvas.translate(sin(time * 40) * 0.012f, 0f)
        }
        // Squash and stretch around the feet makes it breathe.
        val breath = 1 + sin(time * 3) * 0.02f
        canvas.translate(0f, radius)
        canvas.scale(radius / breath, radius * breath)
        canvas.translate(0f, -1f)
        drawBody(canvas, if (hurt) theme.hurt else theme.fur, mood, time)
        drawFace(canvas, if (hurt) Mood.SCARED else mood, time)
        canvas.restore()
        drawHealth(canvas, puppy, radius)
    }

    /** From here on one unit is the puppy's radius. */
    private fun drawBody(canvas: Canvas, fur: Int, mood: Mood, time: Float) {
        val wag = sin(time * if (mood == Mood.HAPPY) 18f else 6f) * 14
        canvas.save()
        canvas.rotate(35 + wag, 0.5f, 0.6f)
        brush.outlinedOval(canvas, 0.62f, 0.3f, 0.13f, 0.34f, theme.furDark)
        canvas.restore()

        brush.outlinedOval(canvas, 0f, 0.58f, 0.6f, 0.4f, fur)
        brush.outlinedOval(canvas, -0.32f, 0.88f, 0.2f, 0.12f, theme.muzzle)
        brush.outlinedOval(canvas, 0.32f, 0.88f, 0.2f, 0.12f, theme.muzzle)
        canvas.drawLine(-0.42f, 0.42f, 0.42f, 0.42f, brush.stroke(theme.collar, 0.16f))

        brush.outlinedOval(canvas, 0f, -0.2f, 0.74f, 0.66f, fur)
        val earTilt = when (mood) {
            Mood.SCARED, Mood.SAD -> 8f
            else -> 22f + sin(time * 3) * 4
        }
        drawEar(canvas, -1f, earTilt)
        drawEar(canvas, 1f, earTilt)
    }

    private fun drawEar(canvas: Canvas, side: Float, tilt: Float) {
        canvas.save()
        canvas.rotate(-side * tilt, side * 0.6f, -0.6f)
        brush.outlinedOval(canvas, side * 0.68f, -0.24f, 0.2f, 0.42f, theme.furDark)
        canvas.restore()
    }

    private fun drawFace(canvas: Canvas, mood: Mood, time: Float) {
        canvas.drawOval(-0.36f, -0.16f, 0.36f, 0.32f, brush.fill(theme.muzzle))
        val blinking = time % 3.1f < 0.12f
        for (side in SIDES) {
            val x = side * 0.3f
            when {
                mood == Mood.HAPPY -> canvas.drawArc(
                    x - 0.11f, -0.36f, x + 0.11f, -0.14f, 180f, 180f, false, brush.stroke(theme.outline, 0.07f),
                )
                blinking -> canvas.drawLine(x - 0.09f, -0.24f, x + 0.09f, -0.24f, brush.stroke(theme.outline, 0.07f))
                else -> {
                    val size = if (mood == Mood.SCARED) 0.15f else 0.11f
                    canvas.drawCircle(x, -0.26f, size, brush.fill(theme.outline))
                    canvas.drawCircle(x + 0.04f, -0.31f, size * 0.35f, brush.fill(theme.muzzle))
                }
            }
        }
        if (mood == Mood.HAPPY) canvas.drawOval(-0.1f, 0.1f, 0.1f, 0.34f, brush.fill(theme.tongue))
        canvas.drawOval(-0.13f, -0.12f, 0.13f, 0.04f, brush.fill(theme.outline))
        val mouth = brush.stroke(theme.outline, 0.05f)
        if (mood == Mood.CALM || mood == Mood.HAPPY) {
            canvas.drawArc(-0.2f, -0.02f, 0f, 0.18f, 0f, 160f, false, mouth)
            canvas.drawArc(0f, -0.02f, 0.2f, 0.18f, 20f, 160f, false, mouth)
        } else {
            canvas.drawArc(-0.12f, 0.12f, 0.12f, 0.3f, 180f, 180f, false, mouth)
        }
    }

    private fun drawHealth(canvas: Canvas, puppy: Puppy, radius: Float) {
        if (puppy.health == puppy.maxHealth) return
        val gap = 0.3f
        val left = puppy.body.x - gap * (puppy.maxHealth - 1) / 2
        for (i in 0 until puppy.maxHealth) {
            val color = if (i < puppy.health) theme.hurt else theme.heartEmpty
            drawHeart(canvas, left + i * gap, puppy.body.y - radius - 0.35f, 0.12f, color)
        }
    }

    private fun drawHeart(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        val path = brush.path
        path.rewind()
        path.moveTo(x, y + size)
        path.cubicTo(x - size * 2, y - size * 0.3f, x - size * 0.8f, y - size * 1.6f, x, y - size * 0.4f)
        path.cubicTo(x + size * 0.8f, y - size * 1.6f, x + size * 2, y - size * 0.3f, x, y + size)
        canvas.drawPath(path, brush.fill(color))
    }

    private companion object {
        const val HURT_SECONDS = 0.35f
        val SIDES = floatArrayOf(-1f, 1f)
    }
}
