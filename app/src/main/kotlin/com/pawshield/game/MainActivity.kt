package com.pawshield.game

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.children
import androidx.lifecycle.lifecycleScope
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.LossReason
import com.pawshield.core.game.Phase
import com.pawshield.core.game.StarRating
import com.pawshield.core.level.Level
import com.pawshield.core.progress.currentLevel
import com.pawshield.game.map.WorldMapView
import com.pawshield.game.render.GameTheme
import kotlinx.coroutines.launch
import kotlin.math.ceil

/** Switches between the world map and the game, and shows the HUD, pause and result panels. */
class MainActivity : ComponentActivity() {
    private val levels get() = (application as PawShieldApp).levels
    private val catalog get() = levels.catalog
    private val progressStore get() = (application as PawShieldApp).progressStore

    private lateinit var worldMap: WorldMapView
    private lateinit var gameView: GameView
    private lateinit var hud: View
    private lateinit var countdown: TextView
    private lateinit var inkBar: ProgressBar
    private lateinit var inkStar: View
    private lateinit var hint: TextView
    private lateinit var overlay: View
    private lateinit var overlayPrimary: Button

    /** The level being played, or null while the map is showing. */
    private var levelId: String? = null
    private var shownSeconds = -1
    private var isResultSaved = false

    private val backToMap = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showMap()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Every world has a light sky, also when the system is in dark mode.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        worldMap = findViewById(R.id.world_map)
        gameView = findViewById(R.id.game_view)
        hud = findViewById(R.id.hud)
        countdown = findViewById(R.id.countdown)
        inkBar = findViewById(R.id.ink_bar)
        inkStar = findViewById(R.id.ink_star)
        hint = findViewById(R.id.hint)
        overlay = findViewById(R.id.overlay)
        overlayPrimary = findViewById(R.id.overlay_primary)

        gameView.onFrame = ::updateHud
        hud.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, _ -> gameView.topInset = bottom }
        findViewById<View>(R.id.pause_button).setOnClickListener { pause() }
        findViewById<View>(R.id.restart_button).setOnClickListener { levelId?.let(::play) }
        findViewById<View>(R.id.overlay_restart).setOnClickListener { levelId?.let(::play) }
        findViewById<View>(R.id.overlay_map).setOnClickListener { showMap() }
        onBackPressedDispatcher.addCallback(this, backToMap)
        keepClearOfSystemBars()
        worldMap.setCatalog(catalog)
        worldMap.onLevelChosen = ::play
        observeProgress()

        val savedLevel = savedInstanceState?.getString(KEY_LEVEL)
        if (savedLevel != null && savedLevel in catalog) play(savedLevel) else showMap()
    }

    override fun onResume() {
        super.onResume()
        gameView.start()
    }

    override fun onPause() {
        gameView.stop()
        pause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_LEVEL, levelId)
    }

    // region Navigation

    private fun showMap() {
        levelId?.let(worldMap::scrollToLevel)
        levelId = null
        gameView.session = null
        backToMap.isEnabled = false
        worldMap.visibility = View.VISIBLE
        findViewById<View>(R.id.game_screen).visibility = View.GONE
    }

    /** Starts a level from scratch; also used to restart and to replay. */
    private fun play(id: String) {
        val level = levels.load(id)
        levelId = id
        shownSeconds = -1
        isResultSaved = false
        gameView.theme = GameTheme.of(catalog.worldOf(id).theme)
        gameView.session = GameSession(level)
        findViewById<TextView>(R.id.level_name).text =
            getString(R.string.level_title, catalog.numberOf(id), level.name)
        hint.text = level.hint
        placeInkStar(level)
        overlay.visibility = View.GONE
        backToMap.isEnabled = true
        worldMap.visibility = View.GONE
        findViewById<View>(R.id.game_screen).visibility = View.VISIBLE
    }

    private fun observeProgress() {
        // Stays hidden until the saved progress is known, so that no wrong state flashes by.
        worldMap.alpha = 0f
        lifecycleScope.launch {
            progressStore.progress.collect { progress ->
                worldMap.show(progress)
                if (worldMap.alpha == 0f) {
                    worldMap.alpha = 1f
                    worldMap.scrollToLevel(catalog.currentLevel(progress).id)
                }
            }
        }
    }

    private fun pause() {
        val session = gameView.session ?: return
        session.cancelStroke()
        session.pause()
        if (!session.isPaused) return
        showOverlay(R.string.paused, null, R.string.resume) {
            session.resume()
            overlay.visibility = View.GONE
        }
    }

    // endregion

    private fun updateHud(session: GameSession) {
        inkBar.progress = (session.inkLeft * inkBar.max).toInt()
        inkStar.alpha = if (session.inkLeft >= inkLeftForStar(session.level)) 1f else 0.3f
        val seconds = ceil(session.secondsLeft).toInt()
        if (seconds != shownSeconds) {
            shownSeconds = seconds
            countdown.text = seconds.toString()
            countdown.contentDescription = getString(R.string.seconds_left, seconds)
        }
        val showHint = session.phase == Phase.DRAWING && session.strokePoints.isEmpty() && hint.text.isNotEmpty()
        hint.visibility = if (showHint) View.VISIBLE else View.GONE
        session.rating?.let(::saveResultOnce)
        if (overlay.visibility != View.VISIBLE) showResultIfFinished(session)
    }

    private fun saveResultOnce(rating: StarRating) {
        if (isResultSaved) return
        isResultSaved = true
        levelId?.let { progressStore.recordWin(it, rating.stars) }
    }

    private fun placeInkStar(level: Level) {
        val position = inkLeftForStar(level)
        setWeight(R.id.ink_star_before, position)
        setWeight(R.id.ink_star_after, 1 - position)
    }

    private fun inkLeftForStar(level: Level) = 1 - level.starInk / level.ink

    private fun setWeight(id: Int, weight: Float) {
        val view = findViewById<View>(id)
        view.layoutParams = (view.layoutParams as LinearLayout.LayoutParams).apply { this.weight = weight }
    }

    private fun showResultIfFinished(session: GameSession) {
        if (session.secondsSinceEnd < RESULT_DELAY_SECONDS) return
        val rating = session.rating
        if (rating != null) {
            val next = levelId?.let(catalog::next)
            val message = when {
                !rating.unhurt -> R.string.won_hurt
                !rating.inkSaved -> R.string.won_ink
                next == null -> R.string.won_everything
                else -> R.string.won_perfect
            }
            showOverlay(R.string.won_title, message, R.string.next_level.takeIf { next != null }, rating.stars) {
                next?.let { play(it.id) }
            }
        } else if (session.phase == Phase.LOST) {
            val message = when (session.lossReason) {
                LossReason.HAZARD -> R.string.lost_hazard
                LossReason.FELL -> R.string.lost_fell
                else -> R.string.lost_stung
            }
            showOverlay(R.string.lost_title, message, null) {}
        }
    }

    private fun showOverlay(title: Int, message: Int?, primaryLabel: Int?, stars: Int? = null, onPrimary: () -> Unit) {
        showStars(stars)
        findViewById<TextView>(R.id.overlay_title).setText(title)
        findViewById<TextView>(R.id.overlay_message).apply {
            visibility = if (message == null) View.GONE else View.VISIBLE
            if (message != null) setText(message)
        }
        overlayPrimary.visibility = if (primaryLabel == null) View.GONE else View.VISIBLE
        if (primaryLabel != null) overlayPrimary.setText(primaryLabel)
        overlayPrimary.setOnClickListener { onPrimary() }
        overlay.visibility = View.VISIBLE
    }

    private fun showStars(count: Int?) {
        val row = findViewById<ViewGroup>(R.id.overlay_stars)
        row.visibility = if (count == null) View.GONE else View.VISIBLE
        if (count == null) return
        row.contentDescription = getString(R.string.stars_earned, count, StarRating.MAX_STARS)
        row.children.forEachIndexed { i, star ->
            (star as ImageView).setImageResource(if (i < count) R.drawable.ic_star else R.drawable.ic_star_empty)
            star.scaleX = 0f
            star.scaleY = 0f
            star.animate().scaleX(1f).scaleY(1f).setStartDelay(150L * i).setDuration(250)
        }
    }

    private fun keepClearOfSystemBars() {
        val hudPadding = hud.paddingTop
        val hintMargin = (hint.layoutParams as FrameLayout.LayoutParams).bottomMargin
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { _, insets ->
            val (top, bottom) = verticalInsets(insets)
            hud.setPadding(hudPadding, hudPadding + top, hudPadding, hudPadding)
            hint.layoutParams = (hint.layoutParams as FrameLayout.LayoutParams)
                .apply { bottomMargin = hintMargin + bottom }
            worldMap.setPadding(0, top, 0, bottom)
            insets
        }
    }

    private fun verticalInsets(insets: WindowInsets): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            bars.top to bars.bottom
        } else {
            @Suppress("DEPRECATION")
            insets.systemWindowInsetTop to insets.systemWindowInsetBottom
        }

    private companion object {
        const val KEY_LEVEL = "level"

        /** Leaves a moment to see what happened before the result covers the scene. */
        const val RESULT_DELAY_SECONDS = 1f
    }
}
