package com.pawshield.game.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import com.pawshield.game.render.Brush
import com.pawshield.game.render.GameTheme
import com.pawshield.game.render.SceneryPainter
import kotlin.math.max

/**
 * A world's landscape as a background. It is painted once, at half resolution as it is soft anyway,
 * when it first comes into view, and forgotten when its screen is hidden.
 *
 * @param horizon where the hills begin, as a fraction of the height
 * @param unit size of a tree in pixels
 */
class SceneryDrawable(private val theme: GameTheme, private val horizon: Float, private val unit: Float) : Drawable() {
    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        val width = max(1, bounds.width() / 2)
        val height = max(1, bounds.height() / 2)
        val picture = bitmap?.takeIf { it.width == width && it.height == height } ?: paint(width, height).also { bitmap = it }
        canvas.drawBitmap(picture, null, bounds, paint)
    }

    private fun paint(width: Int, height: Int): Bitmap {
        val new = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        SceneryPainter(Brush()).draw(Canvas(new), theme, width.toFloat(), height.toFloat(), height * horizon, unit / 2)
        return new
    }

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        if (!visible) bitmap = null
        return super.setVisible(visible, restart)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}
