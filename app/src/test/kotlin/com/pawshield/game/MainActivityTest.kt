package com.pawshield.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.game.render.Viewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * Drives the real activity with touches. Set the SCREENSHOT_DIR environment variable to also get
 * pictures of what the player sees.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityTest {
    init {
        // Frames follow the test's clock; otherwise Robolectric never considers the game loop idle.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    private val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity = controller.get()
    private val gameView = activity.findViewById<GameView>(R.id.game_view)
    private val session: GameSession get() = gameView.session!!

    private val arch = listOf(3.9f to 12.8f, 3.9f to 11.2f, 6.1f to 11.2f, 6.1f to 12.8f)
    private val uselessLine = listOf(1f to 6f, 3f to 6f)

    @Test
    fun `the list offers ten levels and each one opens`() {
        val grid = activity.findViewById<ViewGroup>(R.id.level_grid)
        assertEquals(10, grid.childCount)
        passTime(0.1f)
        screenshot("levels")
        for (i in 0 until grid.childCount) {
            openLevel(i)
            passTime(0.2f)
            assertEquals(Phase.DRAWING, session.phase)
            screenshot("level_${i + 1}")
            activity.onBackPressedDispatcher.onBackPressed()
            assertNull(gameView.session)
        }
    }

    @Test
    fun `drawing an arch wins the level and leads to the next`() {
        openLevel(0)
        draw(arch)
        assertEquals(Phase.SURVIVING, session.phase)
        passTime(5f)
        screenshot("surviving")
        passTime(5f)
        assertEquals(Phase.WON, session.phase)
        assertEquals(activity.getString(R.string.won_title), text(R.id.overlay_title))
        screenshot("won")
        click(R.id.overlay_primary)
        assertTrue(text(R.id.level_name).startsWith("2."))
        assertEquals(Phase.DRAWING, session.phase)
        assertFalse(isVisible(R.id.overlay))
    }

    @Test
    fun `an unprotected puppy loses and the level can be restarted`() {
        openLevel(0)
        draw(uselessLine)
        passTime(4.5f)
        screenshot("stung")
        passTime(3f)
        assertEquals(Phase.LOST, session.phase)
        assertTrue(isVisible(R.id.overlay))
        assertFalse(isVisible(R.id.overlay_primary))
        screenshot("lost")
        val old = session
        click(R.id.overlay_restart)
        assertNotSame(old, session)
        assertEquals(Phase.DRAWING, session.phase)
        assertFalse(isVisible(R.id.overlay))
    }

    @Test
    fun `pause stops the clock and resume continues it`() {
        openLevel(0)
        draw(arch)
        passTime(1f)
        click(R.id.pause_button)
        val time = session.secondsLeft
        passTime(3f)
        assertEquals(time, session.secondsLeft)
        screenshot("paused")
        click(R.id.overlay_primary)
        passTime(1f)
        assertTrue(session.secondsLeft < time)
    }

    @Test
    fun `leaving the app pauses the game`() {
        openLevel(0)
        draw(arch)
        controller.pause()
        assertTrue(session.isPaused)
        controller.resume()
        assertTrue(session.isPaused)
        assertTrue(isVisible(R.id.overlay))
    }

    @Test
    fun `the level survives process death`() {
        openLevel(3)
        val state = Bundle()
        controller.pause().stop().saveInstanceState(state)
        val restored = Robolectric.buildActivity(MainActivity::class.java).setup(state).get()
        assertNotNull(restored.findViewById<GameView>(R.id.game_view).session)
        assertTrue(restored.findViewById<TextView>(R.id.level_name).text.startsWith("4."))
    }

    private fun openLevel(index: Int) {
        activity.findViewById<ViewGroup>(R.id.level_grid).getChildAt(index).performClick()
        passTime(0.1f)
    }

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        passTime(0.1f)
    }

    /** Advances frame by frame, as layout and the game both happen on frames. */
    private fun passTime(seconds: Float) =
        repeat((seconds * 1000 / 16).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }

    private fun draw(points: List<Pair<Float, Float>>) {
        val viewport = Viewport.fit(gameView.width, gameView.height, gameView.topInset)
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, point: Pair<Float, Float>) {
            val x = point.first * viewport.scale + viewport.offsetX
            val y = point.second * viewport.scale + viewport.offsetY
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
            activity.dispatchTouchEvent(event)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, points.first())
        points.drop(1).forEach { send(MotionEvent.ACTION_MOVE, it) }
        send(MotionEvent.ACTION_UP, points.last())
    }

    private fun text(id: Int) = activity.findViewById<TextView>(id).text.toString()

    private fun isVisible(id: Int) = activity.findViewById<View>(id).visibility == View.VISIBLE

    private fun screenshot(name: String) {
        val directory = System.getenv("SCREENSHOT_DIR") ?: return
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(directory).mkdirs()
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
