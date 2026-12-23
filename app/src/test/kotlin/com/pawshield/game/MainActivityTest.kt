package com.pawshield.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import com.pawshield.core.economy.AchievementStatus
import com.pawshield.core.economy.SaveData
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.core.progress.LevelState
import com.pawshield.game.map.LevelNodeView
import com.pawshield.game.map.WorldMapView
import com.pawshield.game.play.GameView
import com.pawshield.game.settings.Settings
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
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowMediaPlayer.MediaInfo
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
        ShadowMediaPlayer.setMediaInfoProvider { MediaInfo(40_000, 0) }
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

    private val economy = app.economy
    private val config = economy.config
    private var today = 20_000L

    @Before
    fun waitForSavedProgress() {
        app.today = { today }
        waitUntil { isVisible(R.id.home_screen) }
    }

    @Test
    fun `a new player can only open the first level`() {
        assertEquals(50, catalog.levels.size)
        openMap()
        assertEquals(LevelState.OPEN, node(0).state)
        assertTrue(catalog.levels.indices.drop(1).all { node(it).state == LevelState.LOCKED })
        screenshot("map_new")
        tap(node(1))
        passTime(1f)
        assertNull(gameView.session)
        assertEquals("Complete level 1 first", text(R.id.message))
        assertTrue(isVisible(R.id.message))
        screenshot("map_locked")
        tap(node(0))
        passTime(1f)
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
            pressBack()
            assertTrue(session.isPaused)
            pressBack()
            assertNull(gameView.session)
            assertTrue(isVisible(R.id.map_screen))
        }
    }

    @Test
    fun `the map shows completed, open and locked levels`() {
        completeUpTo(13)
        openMap()
        assertEquals(LevelState.COMPLETED, node(12).state)
        assertEquals(LevelState.OPEN, node(13).state)
        assertEquals(LevelState.LOCKED, node(14).state)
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
        passTime(3.4f)
        assertEquals(Phase.WON, session.phase)
        screenshot("winning")
        passTime(3.5f)
        assertEquals(activity.getString(R.string.won_perfect_title), text(R.id.overlay_title))
        animate(1.6f)
        screenshot("won")
        waitUntil { node(1).state == LevelState.OPEN }
        assertEquals(3, savedProgress().starsFor(catalog.levels[0].id))
        val paid = config.firstWinCoins + 3 * config.coinsPerStar + config.perfectBonus
        assertEquals(config.startingCoins + paid, savedGame().coins)
        assertTrue(isVisible(R.id.overlay_reward))
        assertEquals("+$paid", text(R.id.overlay_reward_total))
        assertTrue(text(R.id.overlay_reward_lines).contains("First Shield"))
        click(R.id.overlay_primary)
        passTime(1f)
        assertTrue(text(R.id.level_name).startsWith("2."))
        assertEquals(Phase.DRAWING, session.phase)
        assertFalse(isVisible(R.id.overlay))
    }

    @Test
    fun `replaying a level never lowers its stars`() {
        val level = catalog.levels[0].id
        win(level, 3)
        win(level, 1)
        win(catalog.levels[1].id, 2)
        assertEquals(3, savedProgress().starsFor(level))
        waitUntil { node(2).state == LevelState.OPEN }
        openLevel(0)
        assertEquals(Phase.DRAWING, session.phase)
    }

    @Test
    fun `an unprotected puppy loses and the level can be restarted`() {
        openLevel(0)
        draw(uselessLine)
        passTime(4f)
        screenshot("attack")
        passTime(4f)
        assertEquals(Phase.LOST, session.phase)
        assertTrue(isVisible(R.id.overlay))
        assertFalse(isVisible(R.id.overlay_stars))
        assertEquals(activity.getString(R.string.retry), text(R.id.overlay_primary))
        animate(1f)
        screenshot("lost")
        val old = session
        assertFalse(savedProgress().isCompleted(catalog.levels[0].id))
        click(R.id.overlay_primary)
        assertNotSame(old, session)
        assertEquals(Phase.DRAWING, session.phase)
        assertFalse(isVisible(R.id.overlay))
    }

    @Test
    fun `replaying a won level pays a small bonus once per attempt`() {
        completeUpTo(1)
        val before = savedGame().coins
        openLevel(0)
        draw(arch)
        passTime(9f)
        waitUntil { savedGame().coins > before }
        assertEquals(before + config.replayCoins, savedGame().coins)
        animate(2f)
        assertEquals("+${config.replayCoins}", text(R.id.overlay_reward_total))
        // Waiting on the result panel does not pay again.
        passTime(2f)
        assertEquals(before + config.replayCoins, savedGame().coins)
    }

    @Test
    fun `the first level shows its solution for free`() {
        openLevel(0)
        assertTrue(gameView.showsGuide)
        assertFalse(isVisible(R.id.hint_cell))
        assertEquals(config.startingCoins, savedGame().coins)
    }

    @Test
    fun `a hint costs coins once and shows the way`() {
        completeUpTo(1)
        val before = savedGame().coins
        openLevel(1)
        assertTrue(isVisible(R.id.hint_cell))
        assertEquals(config.hintCost.toString(), text(R.id.hint_price))
        click(R.id.hint_button)
        assertTrue(isVisible(R.id.hint_panel))
        screenshot("hint_offer")
        // Back only closes the offer.
        pressBack()
        assertFalse(isVisible(R.id.hint_panel))
        assertEquals(before, savedGame().coins)
        click(R.id.hint_button)
        click(R.id.hint_buy)
        waitUntil { !isVisible(R.id.hint_panel) }
        assertEquals(before - config.hintCost, savedGame().coins)
        assertTrue(gameView.showsGuide)
        assertFalse(isVisible(R.id.hint_cell))
        assertEquals(activity.getString(R.string.hint_shown), text(R.id.hint))
        passTime(1f)
        screenshot("hint_shown")
        click(R.id.restart_button)
        assertTrue(gameView.showsGuide)
        assertEquals(before - config.hintCost, savedGame().coins)
    }

    @Test
    fun `without enough coins a hint is refused and nothing is taken`() {
        completeUpTo(1)
        change { it.copy(coins = config.hintCost - 1) }
        openLevel(1)
        click(R.id.hint_button)
        click(R.id.hint_buy)
        assertTrue(isVisible(R.id.hint_panel))
        assertEquals(activity.resources.getQuantityString(R.plurals.hint_not_enough, 1, 1), text(R.id.hint_balance))
        screenshot("hint_poor")
        passTime(0.5f)
        assertEquals(config.hintCost - 1, savedGame().coins)
        assertFalse(gameView.showsGuide)
    }

    @Test
    fun `after three losses in a row the hint is free`() {
        completeUpTo(1)
        change { it.copy(coins = 0) }
        openLevel(1)
        assertEquals(config.hintCost.toString(), text(R.id.hint_price))
        repeat(config.freeHintAfterLosses) {
            draw(uselessLine)
            passTime(9f)
            assertEquals(Phase.LOST, session.phase)
            click(R.id.overlay_primary)
        }
        assertEquals(activity.getString(R.string.free), text(R.id.hint_price))
        click(R.id.hint_button)
        click(R.id.hint_buy)
        waitUntil { gameView.showsGuide }
        assertEquals(0, savedGame().coins)
    }

    @Test
    fun `daily treats are claimed once a day and build a week`() {
        assertTrue(isVisible(R.id.home_daily_badge))
        click(R.id.home_daily)
        assertTrue(isVisible(R.id.daily_panel))
        animate(0.5f)
        screenshot("daily")
        click(R.id.daily_claim)
        waitUntil { savedGame().coins == config.startingCoins + config.daily[0].coins }
        animate(1f)
        screenshot("daily_claimed")
        assertFalse(activity.findViewById<View>(R.id.daily_claim).isEnabled)
        click(R.id.daily_claim)
        passTime(0.5f)
        assertEquals(config.startingCoins + config.daily[0].coins, savedGame().coins)
        pressBack()
        assertFalse(isVisible(R.id.daily_panel))
        assertFalse(isVisible(R.id.home_daily_badge))

        // The next day, after the game was away for a while.
        today++
        controller.pause().resume()
        passTime(0.2f)
        assertTrue(isVisible(R.id.home_daily_badge))
        click(R.id.home_daily)
        click(R.id.daily_claim)
        waitUntil { savedGame().daily.streak == 2 }
        assertEquals(config.startingCoins + config.daily[0].coins + config.daily[1].coins, savedGame().coins)
    }

    @Test
    fun `trophies are earned by playing and collected on the trophy screen`() {
        assertFalse(isVisible(R.id.home_trophies_badge))
        completeUpTo(10)
        passTime(0.5f)
        assertTrue(isVisible(R.id.home_trophies_badge))
        click(R.id.home_trophies)
        assertTrue(isVisible(R.id.trophies_panel))
        animate(0.3f)
        screenshot("trophies")
        val before = savedGame().coins
        val ready = economy.achievements(savedGame()).filter { it.status == AchievementStatus.READY }
        assertTrue(ready.map { it.achievement.id }.containsAll(listOf("first_shield", "levels_10", "worlds_1")))
        val list = activity.findViewById<android.view.ViewGroup>(R.id.trophies_list)
        val first = list.getChildAt(config.achievements.indexOfFirst { it.id == "first_shield" })
        first.findViewById<View>(R.id.trophy_claim).performClick()
        waitUntil { "first_shield" in savedGame().claimedAchievements }
        assertEquals(before + config.achievements.first { it.id == "first_shield" }.reward.coins, savedGame().coins)
        passTime(0.3f)
        assertEquals(View.GONE, first.findViewById<View>(R.id.trophy_claim).visibility)
        assertEquals(activity.getString(R.string.trophy_claimed), first.findViewById<TextView>(R.id.trophy_reward).text.toString())
    }

    @Test
    fun `a chest opens for every ten stars`() {
        click(R.id.home_chest)
        assertEquals("Collect 10 more stars to open the chest", text(R.id.message))
        completeUpTo(5)
        passTime(0.3f)
        assertTrue(isVisible(R.id.home_chest_badge))
        val before = savedGame().coins
        click(R.id.home_chest)
        waitUntil { savedGame().chestsOpened == 1 }
        assertEquals(before + config.chest.coins, savedGame().coins)
        passTime(0.3f)
        assertFalse(isVisible(R.id.home_chest_badge))
        assertEquals("11/20", text(R.id.home_chest_progress))
    }

    @Test
    fun `coins are shown the same on every screen`() {
        completeUpTo(1)
        change { it.copy(coins = 1234) }
        passTime(2f)
        assertEquals("1,234", text(R.id.home_coins))
        openMap()
        assertEquals("1,234", text(R.id.map_coins))
        openLevel(1)
        click(R.id.hint_button)
        passTime(1f)
        assertEquals("1,234", text(R.id.hint_coins))
    }

    @Test
    fun `a win is kept when the game is closed right after it`() {
        openLevel(0)
        draw(arch)
        passTime(6.5f)
        assertEquals(Phase.WON, session.phase)
        controller.pause().stop().destroy()
        waitUntil { savedProgress().starsFor(catalog.levels[0].id) == 3 }
        assertTrue(savedGame().coins > config.startingCoins)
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
        val view = restored.findViewById<GameView>(R.id.game_view)
        waitUntil { view.session != null }
        assertNotNull(restored.findViewById<GameView>(R.id.game_view).session)
        assertTrue(restored.findViewById<TextView>(R.id.level_name).text.startsWith("4."))
    }

    @Test
    fun `a newly unlocked level pops up on the map`() {
        openMap()
        openLevel(0)
        draw(arch)
        passTime(9f)
        waitUntil { node(1).state == LevelState.OPEN }
        activity.findViewById<View>(R.id.overlay_map).performClick()
        waitUntil { isVisible(R.id.map_screen) }
        assertTrue(node(1).scaleX < 0.5f)
        passTime(1.5f)
        assertEquals(1f, node(1).scaleX)
    }

    @Test
    fun `play continues where the player left off`() {
        animate(1f)
        screenshot("home")
        activity.findViewById<View>(R.id.stage).performClick()
        animate(0.4f)
        screenshot("home_petted")
        completeUpTo(4)
        passTime(0.5f)
        screenshot("home_later")
        assertEquals("Level 5 · Sunny Meadow", text(R.id.home_next))
        tap(activity.findViewById(R.id.home_play))
        passTime(0.1f)
        screenshot("transition")
        passTime(1f)
        assertTrue(text(R.id.level_name).startsWith("5."))
        assertFalse(isVisible(R.id.home_screen))
    }

    @Test
    fun `back leads from the game over the map to the menu`() {
        openLevel(0)
        pressBack()
        assertTrue(isVisible(R.id.overlay))
        pressBack()
        assertTrue(isVisible(R.id.map_screen))
        pressBack()
        assertTrue(isVisible(R.id.home_screen))
        assertFalse(activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun `the panel leads to the map and to the menu`() {
        openLevel(0)
        click(R.id.pause_button)
        click(R.id.overlay_home)
        passTime(1f)
        assertTrue(isVisible(R.id.home_screen))
        assertNull(gameView.session)
        openLevel(0)
        click(R.id.pause_button)
        click(R.id.overlay_map)
        passTime(1f)
        assertTrue(isVisible(R.id.map_screen))
        click(R.id.map_home)
        passTime(1f)
        assertTrue(isVisible(R.id.home_screen))
    }

    @Test
    fun `settings are saved and shown again`() {
        click(R.id.home_settings)
        passTime(0.5f)
        screenshot("settings")
        for (id in listOf(R.id.setting_vibration, R.id.setting_motion, R.id.setting_mute)) click(id)
        val expected = Settings(vibration = false, reduceMotion = true, muted = true)
        waitUntil { savedSettings() == expected }
        pressBack()
        assertFalse(isVisible(R.id.settings_panel))
        assertEquals(activity.getString(R.string.unmute), activity.findViewById<View>(R.id.home_mute).contentDescription)
        click(R.id.home_mute)
        waitUntil { savedSettings() == expected.copy(muted = false) }
    }

    @Test
    fun `settings can be changed while paused`() {
        openLevel(0)
        click(R.id.pause_button)
        click(R.id.overlay_settings)
        assertTrue(isVisible(R.id.settings_panel))
        pressBack()
        assertFalse(isVisible(R.id.settings_panel))
        assertTrue(isVisible(R.id.overlay))
        assertTrue(session.isPaused)
    }

    @Test
    fun `a tap is too short to be a line and says so`() {
        openLevel(0)
        draw(listOf(2f to 6f, 2.05f to 6f))
        passTime(0.1f)
        assertEquals(Phase.DRAWING, session.phase)
        assertEquals(activity.getString(R.string.hint_too_short), text(R.id.hint))
    }

    @Test
    fun `drawing shows the line, obstacles and an empty pencil`() {
        openLevel(0)
        passTime(1.6f)
        screenshot("demo")
        touch(MotionEvent.ACTION_DOWN, 2f, 9f)
        touch(MotionEvent.ACTION_MOVE, 4f, 6f)
        touch(MotionEvent.ACTION_MOVE, 7f, 6f)
        passTime(0.2f)
        screenshot("drawing")
        repeat(20) { touch(MotionEvent.ACTION_MOVE, if (it % 2 == 0) 2f else 8f, 6f + it * 0.1f) }
        passTime(0.2f)
        assertEquals(activity.getString(R.string.hint_out_of_ink), text(R.id.hint))
        screenshot("out_of_ink")
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-hdpi")
    fun `everything fits a small phone`() = visitScreens("small")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun `everything fits a tall phone`() = visitScreens("tall")

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun `everything fits a tablet`() = visitScreens("tablet")

    private fun visitScreens(prefix: String) {
        screenshot("${prefix}_home")
        val play = activity.findViewById<View>(R.id.home_play)
        val map = activity.findViewById<View>(R.id.home_map)
        assertTrue(play.height > 0 && map.isFullyOnScreen())
        click(R.id.home_settings)
        passTime(0.5f)
        screenshot("${prefix}_settings")
        pressBack()
        click(R.id.home_daily)
        animate(0.5f)
        screenshot("${prefix}_daily")
        pressBack()
        click(R.id.home_trophies)
        animate(0.3f)
        screenshot("${prefix}_trophies")
        assertTrue(activity.findViewById<View>(R.id.trophies_done).height > 0)
        pressBack()
        completeUpTo(1)
        openMap()
        screenshot("${prefix}_map")
        openLevel(1)
        assertTrue(gameView.topInset in 1 until gameView.height / 4)
        screenshot("${prefix}_game")
        click(R.id.hint_button)
        animate(0.3f)
        screenshot("${prefix}_hint")
        pressBack()
        pressBack()
        pressBack()
        openLevel(0)
        draw(arch)
        passTime(9.5f)
        assertEquals(Phase.WON, session.phase)
        animate(2.5f)
        screenshot("${prefix}_won")
    }

    private fun View.isFullyOnScreen(): Boolean {
        val corner = IntArray(2).also(::getLocationInWindow)
        return corner[1] >= 0 && corner[1] + height <= activity.window.decorView.height
    }

    private fun savedSettings() = runBlocking { app.settingsStore.settings.first() }

    private fun openMap() {
        click(R.id.home_map)
        passTime(1.2f)
        assertTrue(isVisible(R.id.map_screen))
    }

    private fun pressBack() {
        activity.onBackPressedDispatcher.onBackPressed()
        passTime(1f)
    }

    private fun openLevel(index: Int) {
        assertTrue(node(index).performClick())
        passTime(1f)
    }

    private fun node(index: Int) = worldMap.findNode(catalog.levels[index].id) as LevelNodeView

    private fun completeUpTo(count: Int) {
        for (i in 0 until count) win(catalog.levels[i].id, 1 + (i * 2 + 2) % 3)
        waitUntil { node(count - 1).contentDescription.contains("completed") }
    }

    private var wins = 0

    private fun win(level: String, stars: Int) = runBlocking {
        app.saveStore.change { economy.win(it, level, stars, "test win ${wins++}", today) }.await()
    }

    private fun change(edit: (SaveData) -> SaveData) {
        runBlocking { app.saveStore.change { com.pawshield.core.economy.Transaction(edit(it), Unit) }.await() }
        passTime(0.2f)
    }

    private fun savedGame(): SaveData = runBlocking { app.saveStore.save.first() }

    private fun savedProgress() = savedGame().progress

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
        passTime(0.3f)
    }

    /** Advances frame by frame, as layout and the game both happen on frames. */
    private fun passTime(seconds: Float) =
        repeat((seconds * 1000 / 16).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }

    private fun draw(points: List<Pair<Float, Float>>) {
        points.first().let { (x, y) -> touch(MotionEvent.ACTION_DOWN, x, y) }
        points.drop(1).forEach { (x, y) -> touch(MotionEvent.ACTION_MOVE, x, y) }
        points.last().let { (x, y) -> touch(MotionEvent.ACTION_UP, x, y) }
    }

    /** Touches a point given in world coordinates. */
    private fun touch(action: Int, worldX: Float, worldY: Float) {
        val viewport = Viewport.fit(gameView.width, gameView.height, gameView.topInset)
        val x = worldX * viewport.scale + viewport.offsetX
        val y = worldY * viewport.scale + viewport.offsetY
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x, y, 0)
        activity.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun text(id: Int) = activity.findViewById<TextView>(id).text.toString()

    private fun isVisible(id: Int) = activity.findViewById<View>(id).visibility == View.VISIBLE

    /** Draws the screen, which also proves that it can be drawn; Robolectric does not do so itself. */
    private fun screenshot(name: String) {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val directory = System.getenv("SCREENSHOT_DIR") ?: return
        File(directory).mkdirs()
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Lets views that animate themselves while drawn, such as the stars, play on. */
    private fun animate(seconds: Float) {
        val view = activity.window.decorView
        // Tiny, but everything has to be inside, as views off the canvas are skipped.
        val canvas = Canvas(Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888))
        canvas.scale(32f / view.width, 32f / view.height)
        repeat((seconds / 0.064f).toInt()) {
            view.draw(canvas)
            passTime(0.064f)
        }
    }
}
