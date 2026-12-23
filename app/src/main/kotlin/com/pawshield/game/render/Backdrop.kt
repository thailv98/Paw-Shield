package com.pawshield.game.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.pawshield.core.level.Level
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Everything in a level that does not move, painted into one bitmap. Restarting the level reuses it.
 *
 * @param maxPixels limits the memory used; larger screens get a slightly softer picture
 */
class Backdrop(val level: Level, val theme: GameTheme, private val maxPixels: Int) {
    private var bitmap: Bitmap? = null
    private var viewport: Viewport? = null
    private var scale = 1f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun release() {
        bitmap = null
        viewport = null
    }

    fun draw(canvas: Canvas, viewport: Viewport, shakeX: Float, shakeY: Float) {
        val picture = bitmap?.takeIf { this.viewport == viewport } ?: paint(viewport, canvas.width, canvas.height)
        canvas.layer {
            translate(shakeX - bleed(viewport), shakeY - bleed(viewport))
            scale(1 / scale, 1 / scale)
            drawBitmap(picture, 0f, 0f, paint)
        }
    }

    /** Extra picture around the screen, so that shaking does not reveal the edge. */
    private fun bleed(viewport: Viewport) = viewport.scale * 0.35f

    private fun paint(viewport: Viewport, width: Int, height: Int): Bitmap {
        release()
        val bleed = bleed(viewport)
        val fullWidth = width + 2 * bleed
        val fullHeight = height + 2 * bleed
        scale = min(1f, sqrt(maxPixels / (fullWidth * fullHeight)))
        val new = Bitmap.createBitmap(
            max(1, (fullWidth * scale).toInt()), max(1, (fullHeight * scale).toInt()), Bitmap.Config.ARGB_8888,
        )
        val brush = Brush()
        Canvas(new).layer {
            scale(scale, scale)
            val horizon = bleed + viewport.offsetY + HORIZON * viewport.scale
            SceneryPainter(brush).draw(this, theme, fullWidth, fullHeight, horizon, viewport.scale)
            translate(bleed + viewport.offsetX, bleed + viewport.offsetY)
            scale(viewport.scale, viewport.scale)
            TerrainPainter(brush).draw(this, level, theme)
        }
        new.setHasAlpha(false)
        bitmap = new
        this.viewport = viewport
        return new
    }

    private companion object {
        /** Height in the level at which the hills behind it begin. */
        const val HORIZON = 9.2f
    }
}
