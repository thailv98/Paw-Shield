package com.pawshield.game.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import com.pawshield.game.R
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Palette
import com.pawshield.game.render.layer
import com.pawshield.game.ui.AnimatedView
import com.pawshield.game.ui.Fonts
import kotlin.math.sin

/** The game's name, one word per line, in fat bouncing letters under a drawn line. */
class LogoView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : AnimatedView(context, attrs) {
    private val words = context.getString(R.string.app_name).split(' ')
    private val brush = Brush()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.title(this@LogoView)
        strokeJoin = Paint.Join.ROUND
        letterSpacing = 0.02f
        textSize = 100f
    }
    private val widths = words.map { text.measureText(it) }
    private val letters = words.map { word -> word.map { it.toString() } }
    private val advances = letters.map { word -> word.map { text.measureText(it) } }
    private val warm = gradient(0xFFFFD166.toInt(), 0xFFFF8A3D.toInt())
    private val cool = gradient(0xFFFFFFFF.toInt(), 0xFFFFE3B8.toInt())

    private fun gradient(top: Int, bottom: Int) = LinearGradient(0f, -70f, 0f, 5f, top, bottom, Shader.TileMode.CLAMP)

    override fun onFrame(canvas: Canvas, seconds: Float) {
        // Letters are laid out for a text size of 100 and scaled to fit.
        val blockHeight = words.size * LINE_HEIGHT + 56
        val scale = minOf(width / (widths.max() + 90), height / blockHeight)
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale, scale)
        canvas.rotate(-3f)
        val path = brush.path
        path.rewind()
        val reach = widths.max() / 2 + 20
        path.moveTo(-reach, -blockHeight * 0.18f)
        path.cubicTo(-reach, -blockHeight * 0.56f, reach, -blockHeight * 0.56f, reach, -blockHeight * 0.18f)
        canvas.drawPath(path, brush.stroke(Palette.ink, 15f))
        canvas.drawPath(path, brush.stroke(Palette.line, 8f))
        canvas.drawPath(path, brush.stroke(Palette.lineLight, 2.4f))
        // Every outline goes behind every face, so that neighbours do not cut into each other.
        for (pass in 0..2) {
            for (line in words.indices) {
                var x = -widths[line] / 2
                for (i in letters[line].indices) {
                    val bounce = sin(time * 2.4f + i * 0.7f + line) * 2.5f
                    val y = -blockHeight / 2 + 30 + LINE_HEIGHT * (line + 0.82f) + bounce
                    canvas.layer {
                        translate(x, y)
                        drawLetter(this, letters[line][i], pass, if (line % 2 == 0) cool else warm)
                    }
                    x += advances[line][i]
                }
            }
        }
    }

    private fun drawLetter(canvas: Canvas, letter: String, pass: Int, face: Shader) {
        text.shader = null
        when (pass) {
            0 -> {
                text.style = Paint.Style.STROKE
                text.strokeWidth = 24f
                text.color = Palette.ink
                canvas.drawText(letter, 0f, 6f, text)
                canvas.drawText(letter, 0f, 0f, text)
            }
            1 -> {
                text.style = Paint.Style.FILL_AND_STROKE
                text.strokeWidth = 5f
                text.color = 0xFFD96F1C.toInt()
                canvas.drawText(letter, 0f, 4f, text)
            }
            else -> {
                text.style = Paint.Style.FILL_AND_STROKE
                text.strokeWidth = 5f
                text.color = -1
                text.shader = face
                canvas.drawText(letter, 0f, 0f, text)
            }
        }
    }

    private companion object {
        const val LINE_HEIGHT = 82f
    }
}
