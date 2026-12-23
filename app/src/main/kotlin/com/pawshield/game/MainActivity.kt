package com.pawshield.game

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.LossReason
import com.pawshield.core.game.Phase
import com.pawshield.core.level.LevelRepository
import kotlin.math.ceil

/** Switches between the level list and the game, and shows the HUD, pause and result panels. */
class MainActivity : ComponentActivity() {
    private lateinit var levels: LevelRepository
    private lateinit var gameView: GameView
    private lateinit var hud: View
    private lateinit var countdown: TextView
    private lateinit var inkBar: ProgressBar
    private lateinit var hint: TextView
    private lateinit var overlay: View
    private lateinit var overlayPrimary: Button

    /** The level being played, or [NO_LEVEL] while the level list is showing. */
    private var levelIndex = NO_LEVEL
    private var shownSeconds = -1

    private val backToLevels = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showLevels()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        levels = LevelRepository(AssetLevelSource(assets))
        gameView = findViewById(R.id.game_view)
        hud = findViewById(R.id.hud)
        countdown = findViewById(R.id.countdown)
        inkBar = findViewById(R.id.ink_bar)
        hint = findViewById(R.id.hint)
        overlay = findViewById(R.id.overlay)
        overlayPrimary = findViewById(R.id.overlay_primary)

        gameView.onFrame = ::updateHud
        hud.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, _ -> gameView.topInset = bottom }
        findViewById<View>(R.id.pause_button).setOnClickListener { pause() }
        findViewById<View>(R.id.restart_button).setOnClickListener { play(levelIndex) }
        findViewById<View>(R.id.overlay_restart).setOnClickListener { play(levelIndex) }
        findViewById<View>(R.id.overlay_levels).setOnClickListener { showLevels() }
        onBackPressedDispatcher.addCallback(this, backToLevels)
        keepClearOfSystemBars()
        fillLevelGrid()

        val savedLevel = savedInstanceState?.getInt(KEY_LEVEL, NO_LEVEL) ?: NO_LEVEL
        if (savedLevel in 0 until levels.count) play(savedLevel) else showLevels()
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
        outState.putInt(KEY_LEVEL, levelIndex)
    }

    // region Navigation

    private fun showLevels() {
        levelIndex = NO_LEVEL
        gameView.session = null
        backToLevels.isEnabled = false
        findViewById<View>(R.id.level_screen).visibility = View.VISIBLE
        findViewById<View>(R.id.game_screen).visibility = View.GONE
    }

    /** Starts a level from scratch; also used to restart. */
    private fun play(index: Int) {
        val level = levels.load(index)
        levelIndex = index
        shownSeconds = -1
        gameView.session = GameSession(level)
        findViewById<TextView>(R.id.level_name).text = getString(R.string.level_title, index + 1, level.name)
        hint.text = level.hint
        overlay.visibility = View.GONE
        backToLevels.isEnabled = true
        findViewById<View>(R.id.level_screen).visibility = View.GONE
        findViewById<View>(R.id.game_screen).visibility = View.VISIBLE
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
        val seconds = ceil(session.secondsLeft).toInt()
        if (seconds != shownSeconds) {
            shownSeconds = seconds
            countdown.text = seconds.toString()
            countdown.contentDescription = getString(R.string.seconds_left, seconds)
        }
        val showHint = session.phase == Phase.DRAWING && session.strokePoints.isEmpty() && hint.text.isNotEmpty()
        hint.visibility = if (showHint) View.VISIBLE else View.GONE
        if (overlay.visibility != View.VISIBLE) showResultIfFinished(session)
    }

    private fun showResultIfFinished(session: GameSession) {
        if (session.secondsSinceEnd < RESULT_DELAY_SECONDS) return
        if (session.phase == Phase.WON) {
            if (levelIndex + 1 < levels.count) {
                showOverlay(R.string.won_title, R.string.won_message, R.string.next_level) { play(levelIndex + 1) }
            } else {
                showOverlay(R.string.won_title, R.string.won_message, null) {}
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

    private fun showOverlay(title: Int, message: Int?, primaryLabel: Int?, onPrimary: () -> Unit) {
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

    private fun fillLevelGrid() {
        val grid = findViewById<GridLayout>(R.id.level_grid)
        for (index in 0 until levels.count) {
            val button = LayoutInflater.from(this).inflate(R.layout.level_button, grid, false) as Button
            button.text = (index + 1).toString()
            button.setOnClickListener { play(index) }
            grid.addView(button)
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
            findViewById<View>(R.id.level_screen).setPadding(0, top, 0, bottom)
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
        const val NO_LEVEL = -1

        /** Leaves a moment to see what happened before the result covers the scene. */
        const val RESULT_DELAY_SECONDS = 1f
    }
}
