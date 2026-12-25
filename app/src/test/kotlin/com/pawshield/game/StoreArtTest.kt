package com.pawshield.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Looper
import android.view.View
import org.robolectric.RuntimeEnvironment
import com.pawshield.game.home.LogoView
import com.pawshield.game.home.StageView
import com.pawshield.game.render.BeePainter
import com.pawshield.game.render.Brush
import com.pawshield.game.render.GameTheme
import com.pawshield.game.render.Mood
import com.pawshield.game.render.Palette
import com.pawshield.game.render.PuppyAnimator
import com.pawshield.game.render.PuppyPainter
import com.pawshield.game.render.darker
import com.pawshield.game.render.lighter
import com.pawshield.game.ui.SceneryDrawable
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Draws the store pictures and the launcher icon with the game's own painters, so that they always
 * look like the game. Runs only when ART_DIR names a folder to write to:
 *
 *     ART_DIR=/some/folder ./gradlew :app:testDebugUnitTest --tests '*StoreArtTest*'
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreArtTest {
    private val directory = System.getenv("ART_DIR")?.let(::File)
    private val app = RuntimeEnvironment.getApplication() as PawShieldApp
    private val theme = GameTheme.of(app.levels.catalog.worlds.first().theme)
    private val brush = Brush()

    @Test
    fun `draw the store pictures and the launcher icon`() {
        val target = directory
        assumeTrue("Set ART_DIR to draw the pictures", target != null)
        target!!.mkdirs()
        save(icon(512, withBackground = true), File(target, "icon-512.png"))
        save(featureGraphic(), File(target, "feature-1024x500.jpg"), Bitmap.CompressFormat.JPEG)
        // The launcher icon's layers: 108 dp each, with the parts that must show inside the middle 66 dp.
        for ((name, scale) in listOf("mdpi" to 1f, "hdpi" to 1.5f, "xhdpi" to 2f, "xxhdpi" to 3f, "xxxhdpi" to 4f)) {
            val size = (108 * scale).toInt()
            save(icon(size, withBackground = false), File(target, "drawable-$name/ic_launcher_foreground.png"))
            save(iconBackground(size), File(target, "drawable-$name/ic_launcher_background.png"))
        }
    }

    // region Icon

    /** The puppy safe under an orange line, with a bee on each side. */
    private fun icon(size: Int, withBackground: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (withBackground) canvas.drawBitmap(iconBackground(size), 0f, 0f, null)
        // On the launcher, everything stays inside the middle 66 of 108 units, which any mask shows.
        val unit = size / if (withBackground) 6.6f else 9f
        canvas.save()
        canvas.translate(size / 2f, size / 2f + unit * 0.55f)
        canvas.scale(unit, unit)
        val ground = LinearGradient(0f, 0.8f, 0f, 1.6f, lighter(theme.surface, 0.15f), darker(theme.surface, 0.1f), Shader.TileMode.CLAMP)
        val groundWidth = if (withBackground) 2.35f else 2.05f
        brush.outlined(canvas, 0f, 1.25f, groundWidth, 0.42f, 0.07f, brush.shaded(ground))
        brush.oval(canvas, 0f, 1.05f, groundWidth - 0.55f, 0.14f, brush.fill(lighter(theme.surface, 0.35f)))
        val puppy = PuppyAnimator()
        repeat(90) { puppy.update(1 / 60f, Mood.HAPPY, 0.3f, -0.4f) }
        PuppyPainter(brush).draw(canvas, 0f, -0.1f, 1.05f, puppy.pose, 1.5f)
        val path = brush.path
        path.rewind()
        path.moveTo(-1.7f, 1.0f)
        path.cubicTo(-2.05f, -3.05f, 2.05f, -3.05f, 1.7f, 1.0f)
        canvas.drawPath(path, brush.stroke(Palette.ink, 0.3f))
        canvas.drawPath(path, brush.stroke(Palette.line, 0.18f))
        canvas.drawPath(path, brush.stroke(Palette.lineLight, 0.055f))
        val bees = BeePainter(brush)
        val beeSize = if (withBackground) 0.36f else 0.33f
        // On the launcher they keep closer, so that a round mask does not cut them.
        val reach = if (withBackground) 1f else 0.86f
        bees.drawBee(canvas, -2.15f * reach, -1.7f - (1 - reach) * 2.5f, 2f, 0.6f, beeSize, 0, 0.4f)
        bees.drawBee(canvas, 2.2f * reach, -1.1f - (1 - reach) * 3.5f, -2f, 0.4f, beeSize, 1, 1.1f)
        canvas.restore()
        return bitmap
    }

    /** A sunny sky with a soft glow behind the puppy. */
    private fun iconBackground(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val sky = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, size.toFloat(), theme.skyTop, theme.skyBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), sky)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size / 2f, size * 0.42f, size * 0.5f,
                intArrayOf(0xAAFFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), glow)
        return bitmap
    }

    // endregion

    /** 1024 x 500: the meadow, the logo on the left and the title scene on the right. */
    private fun featureGraphic(): Bitmap {
        val width = 1024
        val height = 500
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        SceneryDrawable(theme, horizon = 0.66f, unit = 64f).apply {
            setBounds(0, 0, width, height)
            draw(canvas)
        }
        val logo = LogoView(app)
        val stage = StageView(app).apply { this.theme = this@StoreArtTest.theme }
        layOut(logo, 520, 330)
        layOut(stage, 470, 420)
        stage.pet()
        // Lets the animations reach a lively moment.
        repeat(40) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            val scratch = Canvas(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
            logo.draw(scratch)
            stage.draw(scratch)
        }
        canvas.save()
        canvas.translate(30f, 85f)
        logo.draw(canvas)
        canvas.restore()
        canvas.save()
        canvas.translate(530f, 70f)
        stage.draw(canvas)
        canvas.restore()
        return bitmap
    }

    private fun layOut(view: View, width: Int, height: Int) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
    }

    private fun save(bitmap: Bitmap, file: File, format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG) {
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(format, 95, it) }
    }
}
