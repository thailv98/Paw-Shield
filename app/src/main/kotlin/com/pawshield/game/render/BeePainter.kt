package com.pawshield.game.render

import android.graphics.Canvas
import com.pawshield.core.physics.PhysicsBody
import kotlin.math.abs
import kotlin.math.sin

class BeePainter(private val brush: Brush) {
    private val theme = brush.theme

    fun drawBee(canvas: Canvas, bee: PhysicsBody, radius: Float, index: Int, time: Float) {
        canvas.save()
        canvas.translate(bee.x, bee.y + sin(time * 11 + index) * 0.03f)
        canvas.scale(if (bee.velocityX < 0) -radius else radius, radius)
        canvas.rotate(bee.velocityY.coerceIn(-3f, 3f) * 8)

        // One unit is the bee's radius; it faces right.
        val flap = 0.35f + 0.65f * abs(sin(time * 45 + index))
        brush.path.rewind()
        brush.path.moveTo(-0.9f, -0.2f)
        brush.path.lineTo(-1.45f, 0.05f)
        brush.path.lineTo(-0.9f, 0.25f)
        brush.path.close()
        canvas.drawPath(brush.path, brush.fill(theme.outline))
        canvas.drawOval(-1.05f, -0.72f, 1.05f, 0.78f, brush.fill(theme.beeBody))
        canvas.drawLine(-0.35f, -0.6f, -0.35f, 0.65f, brush.stroke(theme.outline, 0.26f))
        canvas.drawLine(0.15f, -0.62f, 0.15f, 0.68f, brush.stroke(theme.outline, 0.26f))
        canvas.drawOval(-1.05f, -0.72f, 1.05f, 0.78f, brush.stroke(theme.outline, 0.14f))
        canvas.drawCircle(0.66f, -0.08f, 0.15f, brush.fill(theme.outline))
        canvas.drawLine(0.5f, -0.42f, 0.85f, -0.28f, brush.stroke(theme.outline, 0.12f))
        drawWing(canvas, -0.35f, flap)
        drawWing(canvas, 0.15f, flap)
        canvas.restore()
    }

    private fun drawWing(canvas: Canvas, x: Float, flap: Float) {
        val top = -0.55f - 1.1f * flap
        canvas.drawOval(x - 0.38f, top, x + 0.38f, -0.5f, brush.fill(theme.beeWing))
        canvas.drawOval(x - 0.38f, top, x + 0.38f, -0.5f, brush.stroke(theme.outline, 0.1f))
    }

    fun drawHive(canvas: Canvas, x: Float, y: Float, radius: Float, time: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(sin(time * 5 + x) * 3)
        canvas.scale(radius, radius)
        for (i in BAND_WIDTHS.indices) {
            val top = -1f + i * 0.4f
            val half = BAND_WIDTHS[i]
            val color = if (i % 2 == 0) theme.hive else theme.hiveBand
            canvas.drawRoundRect(-half, top, half, top + 0.46f, 0.23f, 0.23f, brush.fill(color))
            canvas.drawRoundRect(-half, top, half, top + 0.46f, 0.23f, 0.23f, brush.stroke(theme.outline, 0.07f))
        }
        canvas.drawCircle(0f, 0.3f, 0.24f, brush.fill(theme.outline))
        canvas.restore()
    }

    private companion object {
        val BAND_WIDTHS = floatArrayOf(0.45f, 0.8f, 0.95f, 0.85f, 0.55f)
    }
}
