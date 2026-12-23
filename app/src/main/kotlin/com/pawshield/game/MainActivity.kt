package com.pawshield.game

import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.pawshield.core.game.StarRating
import com.pawshield.core.progress.Progress
import com.pawshield.core.progress.currentLevel
import com.pawshield.game.audio.Feedback
import com.pawshield.game.audio.GameAudio
import com.pawshield.game.audio.Haptics
import com.pawshield.game.audio.Music
import com.pawshield.game.audio.Sound
import com.pawshield.game.home.HomeScreen
import com.pawshield.game.map.WorldMapView
import com.pawshield.game.play.PlayScreen
import com.pawshield.game.settings.Settings
import com.pawshield.game.settings.SettingsPanel
import com.pawshield.game.ui.Fonts
import com.pawshield.game.ui.IrisView
import com.pawshield.game.ui.MessageView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Connects the screens with each other, with saved data and with sound. */
class MainActivity : ComponentActivity(), PlayScreen.Navigation {
    private enum class Screen(val viewId: Int) {
        HOME(R.id.home_screen), MAP(R.id.map_screen), GAME(R.id.game_screen)
    }

    private val app get() = application as PawShieldApp
    private val catalog get() = app.levels.catalog

    private lateinit var audio: GameAudio
    private lateinit var feedback: Feedback
    private lateinit var home: HomeScreen
    private lateinit var worldMap: WorldMapView
    private lateinit var play: PlayScreen
    private lateinit var settingsPanel: SettingsPanel
    private lateinit var iris: IrisView
    private lateinit var message: MessageView

    /** Null until the saved progress has been read and the first screen appears. */
    private var screen: Screen? = null
    private var progress = Progress()
    private var isResumed = false

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = goBack()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Every world has a light sky, also when the system is in dark mode.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContentView(R.layout.activity_main)
        audio = GameAudio(this)
        feedback = Feedback(audio, Haptics(this))
        iris = findViewById(R.id.iris)
        message = findViewById(R.id.message)
        play = PlayScreen(findViewById(R.id.game_screen), app.levels, feedback, this)
        settingsPanel = SettingsPanel(
            findViewById(R.id.settings_panel), feedback,
            onPreview = audio::apply,
            onChange = { app.settingsStore.update(it) },
            onClose = ::updateBack,
        )
        home = HomeScreen(
            findViewById(R.id.home_screen), catalog, feedback,
            onPlay = { openLevel(catalog.currentLevel(progress).id) },
            onMap = ::openMap,
            onSettings = ::openSettings,
            onMute = { app.settingsStore.update { it.copy(muted = !it.muted) } },
        )
        setUpMap()
        Fonts.applyTo(findViewById(R.id.root))
        keepClearOfSystemBars()
        onBackPressedDispatcher.addCallback(this, back)
        lifecycleScope.launch { app.settingsStore.settings.collect(::applySettings) }
        lifecycleScope.launch {
            showProgress(app.progressStore.progress.first())
            restore(savedInstanceState)
            app.progressStore.progress.collect(::showProgress)
        }
    }

    private fun setUpMap() {
        worldMap = findViewById(R.id.world_map)
        worldMap.setCatalog(catalog)
        worldMap.onLevelChosen = {
            feedback.click()
            openLevel(it)
        }
        worldMap.onLockedChosen = {
            feedback.denied()
            message.show(getString(R.string.complete_first, catalog.numberOf(it)))
        }
        feedback.onTap(findViewById(R.id.map_home), ::openHome)
    }

    private fun restore(state: Bundle?) {
        val level = state?.getString(KEY_LEVEL)
        when {
            level != null && level in catalog -> showLevel(level)
            state?.getString(KEY_SCREEN) == Screen.MAP.name -> showMap()
            else -> show(Screen.HOME)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SCREEN, screen?.name)
        outState.putString(KEY_LEVEL, play.levelId)
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        audio.resume()
        if (screen == Screen.GAME) play.start()
    }

    override fun onPause() {
        isResumed = false
        play.pause()
        play.stop()
        audio.pause()
        super.onPause()
    }

    override fun onDestroy() {
        audio.release()
        super.onDestroy()
    }

    // region Navigation

    override fun openLevel(id: String) = iris.run { showLevel(id) }

    override fun openMap() = iris.run(::showMap)

    override fun openHome() = iris.run {
        play.leave()
        show(Screen.HOME)
    }

    override fun openSettings() {
        settingsPanel.open()
        updateBack()
    }

    override fun recordWin(levelId: String, stars: Int) {
        app.progressStore.recordWin(levelId, stars)
    }

    private fun showLevel(id: String) {
        play.play(id, progress)
        show(Screen.GAME)
    }

    private fun showMap() {
        worldMap.scrollToLevel(play.levelId ?: catalog.currentLevel(progress).id)
        play.leave()
        show(Screen.MAP)
        if (worldMap.celebrateUnlocked()) audio.play(Sound.STAR, 0.6f)
    }

    private fun show(new: Screen) {
        screen = new
        for (screen in Screen.entries) {
            findViewById<View>(screen.viewId).visibility = if (screen == new) View.VISIBLE else View.GONE
        }
        if (new == Screen.GAME) {
            if (isResumed) play.start()
        } else {
            audio.music(Music.MENU)
        }
        // While playing, nothing but the game is on the screen; elsewhere the bars are useful.
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (new == Screen.GAME) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
        updateBack()
    }

    /** On the main menu, back is left to the system and closes the game. */
    private fun updateBack() {
        back.isEnabled = settingsPanel.isOpen || (screen != null && screen != Screen.HOME)
    }

    private fun goBack() {
        when {
            iris.isRunning -> Unit
            settingsPanel.isOpen -> settingsPanel.close()
            screen == Screen.MAP -> openHome()
            // The first press pauses, the second one leaves.
            screen == Screen.GAME -> if (!play.pause()) openMap()
        }
    }

    // endregion

    private fun showProgress(new: Progress) {
        progress = new
        worldMap.show(new)
        home.show(new)
        findViewById<TextView>(R.id.map_stars).apply {
            val stars = catalog.worlds.sumOf(new::starsIn)
            val all = catalog.levels.size * StarRating.MAX_STARS
            text = getString(R.string.stars_of, stars, all)
            contentDescription = getString(R.string.stars_total, stars, all)
        }
    }

    private fun applySettings(settings: Settings) {
        audio.apply(settings)
        feedback.haptics.isEnabled = settings.vibration
        play.setReduceMotion(settings.reduceMotion)
        iris.reduceMotion = settings.reduceMotion
        settingsPanel.show(settings)
        home.showMuted(settings.muted)
    }

    private fun keepClearOfSystemBars() {
        val padded = listOf(R.id.home_screen, R.id.map_header, R.id.hud, R.id.settings_panel, R.id.overlay)
            .map { findViewById<View>(it) }
            .map { it to Insets.of(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom) }
        val messageMargin = (message.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            for ((view, own) in padded) {
                val isTopBar = view.id == R.id.map_header || view.id == R.id.hud
                view.setPadding(
                    own.left + bars.left, own.top + bars.top, own.right + bars.right,
                    own.bottom + if (isTopBar) 0 else bars.bottom,
                )
            }
            message.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = messageMargin + bars.bottom }
            worldMap.updatePadding(bottom = bars.bottom)
            insets
        }
    }

    private companion object {
        const val KEY_LEVEL = "level"
        const val KEY_SCREEN = "screen"
    }
}
