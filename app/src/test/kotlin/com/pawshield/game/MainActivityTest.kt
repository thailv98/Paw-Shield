package com.pawshield.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.core.progress.Progress
import com.pawshield.game.map.WorldMapView
import com.pawshield.game.render.Viewport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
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
    private val app = activity.application as PawShieldApp
    private val catalog = app.levels.catalog
    private val worldMap = activity.findViewById<WorldMapView>(R.id.world_map)
    private val gameView = activity.findViewById<GameView>(R.id.game_view)
    private val session: GameSession get() = gameView.session!!

    private val arch = listOf(3.9f to 12.8f, 3.9f to 11.2f, 6.1f to 11.2f, 6.1f to 12.8f)
    private val uselessLine = listOf(1f to 6f, 3f to 6f)

    @Before
    fun waitForSavedProgress() = waitUntil { worldMap.alpha == 1f }

    @Test
    fun `a new player can only open the first level`() {
        assertEquals(50, catalog.levels.size)
        assertTrue(node(0).isEnabled)
        assertTrue(catalog.levels.indices.drop(1).none { node(it).isEnabled })
        screenshot("map_new")
        tap(node(1))
        assertNull(gameView.session)
        tap(node(0))
        assertEquals(Phase.DRAWING, session.phase)
    }

    @Test
    fun `every level opens and can be left again`() {
        completeUpTo(50)
        for (i in catalog.levels.indices) {
            openLevel(i)
            passTime(0.1f)
            assertEquals(Phase.DRAWING, session.phase)
            screenshot("level_%02d".format(i + 1))
            activity.onBackPressedDispatcher.onBackPressed()
            assertNull(gameView.session)
        }
    }

    @Test
    fun `the map shows completed, open and locked levels`() {
        completeUpTo(13)
        assertTrue(node(13).isEnabled)
        assertFalse(node(14).isEnabled)
        for ((i, world) in catalog.worlds.withIndex()) {
            worldMap.scrollToLevel(world.levels[5].id)
            passTime(0.1f)
            screenshot("map_${i + 1}")
        }
    }

    @Test
    fun `winning saves the stars, unlocks the next level and leads to it`() {
        openLevel(0)
        draw(arch)
        assertEquals(Phase.SURVIVING, session.phase)
        passTime(3f)
        screenshot("surviving")
        passTime(5f)
        assertEquals(Phase.WON, session.phase)
        assertEquals(activity.getString(R.string.won_title), text(R.id.overlay_title))
        screenshot("won")
        waitUntil { node(1).isEnabled }
        assertEquals(3, savedProgress().starsFor(catalog.levels[0].id))
        click(R.id.overlay_primary)
        assertTrue(text(R.id.level_name).startsWith("2."))
        assertEquals(Phase.DRAWING, session.phase)
        assertFalse(isVisible(R.id.overlay))
    }

    @Test
    fun `replaying a level never lowers its stars`() {
        val level = catalog.levels[0].id
        runBlocking {
            app.progressStore.recordWin(level, 3).join()
            app.progressStore.recordWin(level, 1).join()
            app.progressStore.recordWin(catalog.levels[1].id, 2).join()
        }
        assertEquals(3, savedProgress().starsFor(level))
        waitUntil { node(2).isEnabled }
        openLevel(0)
        assertEquals(Phase.DRAWING, session.phase)
    }

    @Test
    fun `an unprotected puppy loses and the level can be restarted`() {
        openLevel(0)
        draw(uselessLine)
        passTime(7f)
        assertEquals(Phase.LOST, session.phase)
        assertTrue(isVisible(R.id.overlay))
        assertFalse(isVisible(R.id.overlay_stars))
        assertFalse(isVisible(R.id.overlay_primary))
        screenshot("lost")
        val old = session
        assertFalse(savedProgress().isCompleted(catalog.levels[0].id))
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
        completeUpTo(3)
        openLevel(3)
        val state = Bundle()
        controller.pause().stop().saveInstanceState(state)
        val restored = Robolectric.buildActivity(MainActivity::class.java).setup(state).get()
        assertNotNull(restored.findViewById<GameView>(R.id.game_view).session)
        assertTrue(restored.findViewById<TextView>(R.id.level_name).text.startsWith("4."))
    }

    private fun openLevel(index: Int) {
        assertTrue(node(index).performClick())
        passTime(0.1f)
    }

    private fun node(index: Int) = worldMap.findNode(catalog.levels[index].id)!!

    private fun completeUpTo(count: Int) {
        runBlocking {
            for (i in 0 until count) app.progressStore.recordWin(catalog.levels[i].id, 1 + (i * 2 + 2) % 3).join()
        }
        waitUntil { node(count - 1).contentDescription.contains("completed") }
    }

    private fun savedProgress(): Progress = runBlocking { app.progressStore.progress.first() }

    /** Saving happens on real background threads, which the test clock does not control. */
    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000
        while (true) {
            passTime(0.05f)
            if (condition()) return
            check(System.nanoTime() < deadline) { "Timed out" }
            Thread.sleep(5)
        }
    }

    private fun tap(view: View) {
        val corner = IntArray(2).also(view::getLocationInWindow)
        val start = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val x = corner[0] + view.width / 2f
            val y = corner[1] + view.height / 2f
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
            activity.dispatchTouchEvent(event)
            event.recycle()
            passTime(0.1f)
        }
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
