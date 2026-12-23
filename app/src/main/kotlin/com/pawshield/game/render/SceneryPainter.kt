package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.pawshield.core.level.Scenery
import kotlin.math.sin
import kotlin.random.Random

/**
 * Paints the landscape of a world. It is too detailed to draw every frame, so callers either keep it
 * in a bitmap or in a view that rarely changes.
 */
class SceneryPainter(private val brush: Brush) {
    /**
     * Fills [width] x [height]. The hills begin around [horizon], and [unit] is the size of a puppy's
     * radius times two, which everything else is measured in.
     */
    fun draw(canvas: Canvas, theme: GameTheme, width: Float, height: Float, horizon: Float, unit: Float) {
        val sky = LinearGradient(
            0f, 0f, 0f, horizon * 1.15f, theme.skyTop, theme.skyBottom, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height, brush.shaded(sky))
        val random = Random(theme.scenery.ordinal + 5)
        drawSun(canvas, theme, width * 0.8f, horizon * 0.3f, unit)

        val far = mix(theme.skyBottom, theme.surface, 0.28f)
        val middle = mix(theme.skyBottom, theme.surface, 0.5f)
        val near = mix(theme.skyBottom, theme.surface, 0.72f)
        when (theme.scenery) {
            Scenery.MEADOW -> {
                hills(canvas, width, height, horizon, unit * 1.1f, unit * 5, 0.4f, far)
                hills(canvas, width, height, horizon + unit * 1.3f, unit * 0.8f, unit * 3.6f, 2.1f, middle)
                along(width, unit * 1.5f, random) { x -> tree(canvas, x, horizon + unit * 1.6f, unit * size(random), near, theme) }
                hills(canvas, width, height, horizon + unit * 2.4f, unit * 0.5f, unit * 4.4f, 4f, near)
            }
            Scenery.LAKE -> {
                hills(canvas, width, height, horizon, unit * 1.4f, unit * 4.2f, 1f, far)
                along(width, unit * 1.1f, random) { x -> fir(canvas, x, horizon + unit * 1.5f, unit * size(random), middle) }
                lake(canvas, theme, width, height, horizon + unit * 1.2f, unit, random)
                hills(canvas, width, height, horizon + unit * 3.4f, unit * 0.4f, unit * 3.8f, 0.5f, near)
                along(width, unit * 0.8f, random) { x -> reed(canvas, x, horizon + unit * 3.6f, unit * size(random), theme) }
            }
            Scenery.CANYON -> {
                along(width, unit * 3.4f, random) { x -> mesa(canvas, x, height, horizon - unit * random.nextFloat(), unit * 1.8f * size(random), far) }
                along(width, unit * 4.3f, random) { x -> mesa(canvas, x, height, horizon + unit * 0.8f, unit * 1.7f * size(random), middle) }
                hills(canvas, width, height, horizon + unit * 2.4f, unit * 0.5f, unit * 5, 1.6f, near)
                along(width, unit * 3.1f, random) { x -> cactus(canvas, x, horizon + unit * 2.6f, unit * size(random)) }
            }
            Scenery.PEAKS -> {
                along(width, unit * 3f, random) { x -> peak(canvas, x, height, horizon - unit * (1.5f + random.nextFloat() * 1.6f), unit * 3, far) }
                along(width, unit * 3.4f, random) { x -> peak(canvas, x, height, horizon + unit * 0.2f, unit * 2.4f, mix(theme.skyTop, theme.terrain, 0.5f)) }
                val firs = mix(theme.terrain, 0xFF2F6B6B.toInt(), 0.45f)
                along(width, unit * 1.2f, random) { x -> fir(canvas, x, horizon + unit * 2.7f, unit * size(random), firs) }
                hills(canvas, width, height, horizon + unit * 2.5f, unit * 0.4f, unit * 4, 0f, near)
            }
            Scenery.VOLCANO -> {
                volcano(canvas, theme, width * 0.3f, height, horizon - unit * 2.6f, unit)
                val rock = mix(theme.skyBottom, theme.terrain, 0.55f)
                along(width, unit * 1.7f, random) { x -> crag(canvas, x, height, horizon + unit * (0.6f + random.nextFloat()), unit, rock) }
                hills(canvas, width, height, horizon + unit * 2.6f, unit * 0.5f, unit * 3.4f, 1f, mix(theme.skyBottom, theme.terrain, 0.75f))
            }
        }
        // Haze settles the background behind the playing field.
        val haze = LinearGradient(
            0f, horizon, 0f, height, withAlpha(theme.skyBottom, 0f), withAlpha(theme.skyBottom, 0.55f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, horizon, width, height, brush.shaded(haze))
    }

    private fun size(random: Random) = 0.75f + 0.5f * random.nextFloat()

    private inline fun along(width: Float, gap: Float, random: Random, draw: (x: Float) -> Unit) {
        var x = -gap * random.nextFloat()
        while (x < width + gap) {
            draw(x)
            x += gap * (0.7f + 0.6f * random.nextFloat())
        }
    }

    private fun drawSun(canvas: Canvas, theme: GameTheme, x: Float, y: Float, unit: Float) {
        val color = if (theme.scenery == Scenery.VOLCANO) 0xFFFFE2A8.toInt() else 0xFFFFFBE6.toInt()
        val glow = RadialGradient(
            x, y, unit * 3.4f, withAlpha(color, 0.75f), withAlpha(color, 0f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(x, y, unit * 3.4f, brush.shaded(glow))
        canvas.drawCircle(x, y, unit * 0.95f, brush.fill(color))
    }

    private fun hills(
        canvas: Canvas, width: Float, height: Float, top: Float, rise: Float, length: Float, phase: Float, color: Int,
    ) {
        val path = brush.path
        path.rewind()
        path.moveTo(0f, height)
        var x = 0f
        while (x < width + length / 12) {
            path.lineTo(x, top + rise * (sin(x / length * 3 + phase) * 0.7f + sin(x / length * 7 + phase * 2) * 0.2f))
            x += length / 12
        }
        path.lineTo(width, height)
        path.close()
        canvas.drawPath(path, gradient(top - rise, top + rise * 5, lighter(color, 0.22f), color))
    }

    private fun gradient(top: Float, bottom: Float, from: Int, to: Int): Paint =
        brush.shaded(LinearGradient(0f, top, 0f, bottom, from, to, Shader.TileMode.CLAMP))

    private fun tree(canvas: Canvas, x: Float, y: Float, s: Float, color: Int, theme: GameTheme) {
        canvas.drawRoundRect(x - s * 0.1f, y - s * 0.7f, x + s * 0.1f, y + s, s * 0.1f, s * 0.1f, brush.fill(mix(theme.terrain, color, 0.5f)))
        canvas.drawCircle(x, y - s * 1.15f, s * 0.68f, brush.fill(color))
        canvas.drawCircle(x - s * 0.5f, y - s * 0.75f, s * 0.46f, brush.fill(color))
        canvas.drawCircle(x + s * 0.5f, y - s * 0.75f, s * 0.46f, brush.fill(color))
        canvas.drawCircle(x - s * 0.18f, y - s * 1.35f, s * 0.34f, brush.fill(lighter(color, 0.22f)))
    }

    private fun fir(canvas: Canvas, x: Float, y: Float, s: Float, color: Int) {
        val path = brush.path
        for (tier in 0..2) {
            val top = y - s * (2.3f - tier * 0.55f)
            val half = s * (0.32f + tier * 0.17f)
            path.rewind()
            path.moveTo(x, top)
            path.lineTo(x + half, top + s * 0.95f)
            path.quadTo(x, top + s * 1.1f, x - half, top + s * 0.95f)
            path.close()
            canvas.drawPath(path, brush.fill(if (tier % 2 == 0) color else lighter(color, 0.12f)))
        }
    }

    private fun lake(canvas: Canvas, theme: GameTheme, width: Float, height: Float, top: Float, unit: Float, random: Random) {
        val water = mix(theme.liquid, theme.skyBottom, 0.45f)
        canvas.drawRect(0f, top, width, height, gradient(top, top + unit * 4, lighter(water, 0.35f), water))
        repeat(16) {
            val x = random.nextFloat() * width
            val y = top + unit * (0.2f + random.nextFloat() * 2.2f)
            val half = unit * (0.2f + random.nextFloat() * 0.5f)
            canvas.drawLine(x - half, y, x + half, y, brush.stroke(0x73FFFFFF, unit * 0.05f))
        }
    }

    private fun reed(canvas: Canvas, x: Float, y: Float, s: Float, theme: GameTheme) {
        val color = mix(theme.surface, theme.skyBottom, 0.15f)
        canvas.drawLine(x, y, x + s * 0.12f, y - s * 1.2f, brush.stroke(color, s * 0.07f))
        canvas.drawLine(x, y, x - s * 0.22f, y - s * 0.8f, brush.stroke(color, s * 0.06f))
        canvas.drawLine(x + s * 0.11f, y - s * 1.1f, x + s * 0.13f, y - s * 1.45f, brush.stroke(0xFFB0764A.toInt(), s * 0.15f))
    }

    private fun mesa(canvas: Canvas, x: Float, height: Float, top: Float, half: Float, color: Int) {
        val path = brush.path
        path.rewind()
        path.moveTo(x - half * 1.25f, height)
        path.lineTo(x - half * 0.95f, top + half * 0.5f)
        path.lineTo(x - half * 0.8f, top)
        path.lineTo(x + half * 0.75f, top)
        path.lineTo(x + half, top + half * 0.6f)
        path.lineTo(x + half * 1.25f, height)
        path.close()
        canvas.drawPath(path, brush.fill(color))
        for (i in 0..2) {
            val y = top + half * (0.28f + i * 0.42f)
            canvas.drawLine(x - half * 0.78f, y, x + half * 0.72f, y, brush.stroke(darker(color, 0.07f), half * 0.09f))
        }
    }

    private fun cactus(canvas: Canvas, x: Float, y: Float, s: Float) {
        val path = brush.path
        path.rewind()
        path.moveTo(x, y)
        path.lineTo(x, y - s * 1.4f)
        path.moveTo(x, y - s * 0.5f)
        path.rQuadTo(s * 0.45f, 0f, s * 0.42f, -s * 0.5f)
        path.moveTo(x, y - s * 0.7f)
        path.rQuadTo(-s * 0.42f, 0f, -s * 0.4f, -s * 0.4f)
        canvas.drawPath(path, brush.stroke(0xFF8DB87A.toInt(), s * 0.26f))
        canvas.drawPath(path, brush.stroke(0xFFA9CF93.toInt(), s * 0.09f))
    }

    private fun peak(canvas: Canvas, x: Float, height: Float, top: Float, half: Float, color: Int) {
        val slope = half * 1.25f
        val path = brush.path
        path.rewind()
        path.moveTo(x, top)
        path.lineTo(x + half * 3, top + slope * 3)
        path.lineTo(x + half * 3, height)
        path.lineTo(x - half * 3, height)
        path.lineTo(x - half * 3, top + slope * 3)
        path.close()
        canvas.drawPath(path, gradient(top, top + slope * 2.4f, lighter(color, 0.15f), color))
        path.rewind()
        path.moveTo(x, top)
        path.lineTo(x + half * 0.5f, top + slope * 0.5f)
        path.lineTo(x + half * 0.2f, top + slope * 0.4f)
        path.lineTo(x, top + slope * 0.58f)
        path.lineTo(x - half * 0.22f, top + slope * 0.4f)
        path.lineTo(x - half * 0.5f, top + slope * 0.5f)
        path.close()
        canvas.drawPath(path, brush.fill(0xE6FFFFFF.toInt()))
    }

    private fun volcano(canvas: Canvas, theme: GameTheme, x: Float, height: Float, top: Float, unit: Float) {
        val color = mix(theme.skyBottom, theme.terrain, 0.42f)
        val glow = RadialGradient(x, top, unit * 3, withAlpha(theme.liquid, 0.7f), withAlpha(theme.liquid, 0f), Shader.TileMode.CLAMP)
        canvas.drawCircle(x, top, unit * 3, brush.shaded(glow))
        for (i in 0..3) {
            canvas.drawCircle(x + unit * i * 0.55f, top - unit * (0.6f + i * 0.75f), unit * (0.45f + i * 0.18f), brush.fill(withAlpha(color, 0.4f - i * 0.08f)))
        }
        val path = brush.path
        path.rewind()
        path.moveTo(x - unit * 0.9f, top)
        path.quadTo(x - unit * 2, top + unit * 4, x - unit * 5, height)
        path.lineTo(x + unit * 5.5f, height)
        path.quadTo(x + unit * 2, top + unit * 4, x + unit * 0.9f, top)
        path.quadTo(x, top + unit * 0.35f, x - unit * 0.9f, top)
        path.close()
        canvas.drawPath(path, gradient(top, top + unit * 7, color, lighter(color, 0.2f)))
        path.rewind()
        path.moveTo(x - unit * 0.1f, top + unit * 0.2f)
        path.rCubicTo(unit * 0.3f, unit, -unit * 0.5f, unit * 1.4f, unit * 0.1f, unit * 2.6f)
        canvas.drawPath(path, brush.stroke(lighter(theme.liquid, 0.2f), unit * 0.24f))
        path.rewind()
        path.moveTo(x + unit * 0.45f, top + unit * 0.12f)
        path.rCubicTo(unit * 0.1f, unit * 0.5f, unit * 0.5f, unit * 0.8f, unit * 0.4f, unit * 1.5f)
        canvas.drawPath(path, brush.stroke(lighter(theme.liquid, 0.2f), unit * 0.17f))
    }

    private fun crag(canvas: Canvas, x: Float, height: Float, top: Float, unit: Float, color: Int) {
        val path = brush.path
        path.rewind()
        path.moveTo(x - unit * 1.1f, height)
        path.lineTo(x - unit * 0.5f, top + unit * 0.6f)
        path.lineTo(x - unit * 0.1f, top)
        path.lineTo(x + unit * 0.35f, top + unit * 0.4f)
        path.lineTo(x + unit * 1.1f, height)
        path.close()
        canvas.drawPath(path, brush.fill(color))
        path.rewind()
        path.moveTo(x - unit * 0.1f, top)
        path.lineTo(x + unit * 0.35f, top + unit * 0.4f)
        path.lineTo(x + unit * 1.1f, height)
        path.lineTo(x + unit * 0.2f, height)
        path.close()
        canvas.drawPath(path, brush.fill(darker(color, 0.12f)))
    }
}
