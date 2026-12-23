package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** Draws the grumpy bees and the hives they live in. */
class BeePainter(private val brush: Brush) {
    private val body = LinearGradient(0f, -0.8f, 0f, 0.8f, Palette.beeLight, Palette.beeDark, Shader.TileMode.CLAMP)
    private val hive = LinearGradient(-1f, 0f, 1f, 0f, Palette.hiveLight, Palette.hiveDark, Shader.TileMode.CLAMP)

    /** [velocityX] and [velocityY] turn and stretch the bee; [index] keeps the swarm out of step. */
    fun drawBee(
        canvas: Canvas, x: Float, y: Float, velocityX: Float, velocityY: Float, radius: Float, index: Int, time: Float,
    ) = canvas.layer {
        val speed = hypot(velocityX, velocityY)
        translate(x, y + sin(time * 11 + index) * 0.03f)
        scale(if (velocityX < 0) -radius else radius, radius)
        rotate(velocityY.coerceIn(-4f, 4f) * 8)
        val stretch = (speed * 0.035f).coerceAtMost(0.16f)
        scale(1.12f + stretch, 1.12f - stretch)

        // From here on one unit is about the bee's radius and it faces right.
        if (speed > 2.4f) {
            val length = (speed - 2f) * 0.5f
            val trail = brush.stroke(0x66FFFFFF, 0.12f)
            drawLine(-1.5f, -0.35f, -1.5f - length, -0.35f, trail)
            drawLine(-1.6f, 0.3f, -1.6f - length * 0.7f, 0.3f, trail)
        }
        val path = brush.path
        path.rewind()
        path.moveTo(-0.8f, -0.24f)
        path.lineTo(-1.42f, 0.06f)
        path.lineTo(-0.8f, 0.3f)
        path.close()
        drawPath(path, brush.fill(Palette.ink))

        val flap = abs(sin(time * 38 + index))
        drawWing(this, -0.42f, -28 - 30 * flap)
        brush.outlined(this, 0f, 0.05f, 0.98f, 0.76f, 0.13f, brush.shaded(body))
        // Stripes follow the curve of the body.
        path.rewind()
        path.moveTo(-0.5f, -0.52f)
        path.quadTo(-0.28f, 0.05f, -0.5f, 0.62f)
        path.moveTo(-0.02f, -0.62f)
        path.quadTo(0.2f, 0.05f, -0.02f, 0.72f)
        drawPath(path, brush.stroke(Palette.ink, 0.24f))
        brush.oval(this, 0.1f, -0.44f, 0.5f, 0.11f, brush.fill(0x66FFFFFF))
        drawWing(this, -0.05f, 8 - 34 * flap)

        // Face: one big eye under an angry brow, a feeler and a pout.
        path.rewind()
        path.moveTo(0.62f, -0.55f)
        path.quadTo(0.72f, -1f, 1.02f, -1.02f)
        drawPath(path, brush.stroke(Palette.ink, 0.09f))
        drawCircle(1.02f, -1.02f, 0.11f, brush.fill(Palette.ink))
        brush.oval(this, 0.6f, -0.02f, 0.25f, 0.28f, brush.fill(-1))
        drawCircle(0.68f, 0.02f, 0.14f, brush.fill(Palette.ink))
        drawCircle(0.72f, -0.04f, 0.045f, brush.fill(-1))
        drawLine(0.32f, -0.36f, 0.86f, -0.16f, brush.stroke(Palette.ink, 0.14f))
        drawArc(0.62f, 0.4f, 0.86f, 0.6f, 190f, 150f, false, brush.stroke(Palette.ink, 0.08f))
    }

    private fun drawWing(canvas: Canvas, x: Float, angle: Float) = canvas.layer {
        rotate(angle, x, -0.55f)
        brush.oval(this, x - 0.1f, -1.18f, 0.36f, 0.66f, brush.fill(WING_EDGE))
        brush.oval(this, x - 0.1f, -1.18f, 0.29f, 0.58f, brush.fill(Palette.wing))
    }

    /** [anger] makes the hive shake, 0..1. */
    fun drawHive(canvas: Canvas, x: Float, y: Float, radius: Float, anger: Float, time: Float) = canvas.layer {
        translate(x, y)
        rotate(sin(time * 2.2f + x) * 3 + sin(time * 48) * 5 * anger, 0f, -radius * 1.3f)
        scale(radius, radius)
        drawLine(0f, -1.45f, 0f, -0.9f, brush.stroke(Palette.ink, 0.12f))
        for (i in BANDS.indices) {
            val half = BANDS[i] + LINE
            val top = -1.02f + i * 0.4f - LINE
            drawRoundRect(-half, top, half, top + 0.5f + LINE * 2, 0.28f, 0.28f, brush.fill(Palette.ink))
        }
        for (i in BANDS.indices) {
            val half = BANDS[i]
            val top = -1.02f + i * 0.4f
            drawRoundRect(-half, top, half, top + 0.44f, 0.22f, 0.22f, brush.shaded(hive))
            drawRoundRect(-half * 0.8f, top + 0.06f, half * 0.3f, top + 0.13f, 0.04f, 0.04f, brush.fill(0x59FFFFFF))
            drawRoundRect(-half, top + 0.33f, half, top + 0.44f, 0.05f, 0.05f, brush.fill(0x26A0522D))
        }
        // Somebody is looking out.
        brush.oval(this, 0f, 0.28f, 0.36f, 0.33f, brush.fill(Palette.ink))
        if (time % 4.1f > 0.15f) {
            for (side in SIDES) {
                brush.oval(this, side * 0.13f, 0.27f, 0.08f, 0.09f, brush.fill(Palette.beeLight))
                drawLine(side * 0.22f, 0.13f, side * 0.06f, 0.21f, brush.stroke(Palette.ink, 0.07f))
            }
        }
    }

    private companion object {
        const val LINE = 0.09f
        const val WING_EDGE = 0x99546A86.toInt()
        val BANDS = floatArrayOf(0.5f, 0.84f, 1f, 0.88f, 0.56f)
        val SIDES = floatArrayOf(-1f, 1f)
    }
}
