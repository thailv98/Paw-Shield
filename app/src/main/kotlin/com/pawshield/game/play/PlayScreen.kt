package com.pawshield.game.play

import android.view.View
import android.widget.TextView
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.core.game.StarRating
import com.pawshield.core.game.TipState
import com.pawshield.core.level.LevelRepository
import com.pawshield.core.progress.Progress
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.audio.Music
import com.pawshield.game.render.GameTheme

/** Plays levels: owns the attempt, its HUD and the pause and result panel. */
class PlayScreen(
    private val root: View,
    private val levels: LevelRepository,
    private val feedback: Feedback,
    private val navigation: Navigation,
) {
    interface Navigation {
        fun openLevel(id: String)
        fun openMap()
        fun openHome()
        fun openSettings()

        /** Reports a win, before the result is shown. */
        fun recordWin(levelId: String, stars: Int)
    }

    private val catalog = levels.catalog
    private val gameView: GameView = root.findViewById(R.id.game_view)
    private val countdown: CountdownView = root.findViewById(R.id.countdown)
    private val inkBar: InkBarView = root.findViewById(R.id.ink_bar)
    private val hint: TextView = root.findViewById(R.id.hint)
    private val panel = ResultPanel(root.findViewById(R.id.overlay), feedback)
    private val playFeedback = PlayFeedback(feedback, gameView.effects)

    /** The level being played, or null while another screen is showing. */
    var levelId: String? = null
        private set

    private var progressBefore = Progress()
    private var isResultSaved = false
    private var shownHint: String? = null
    private var tooShortFor = 0f

    init {
        gameView.onFrame = ::onFrame
        gameView.onEvent = playFeedback::on
        gameView.onStrokeTooShort = {
            tooShortFor = 2f
            feedback.denied()
        }
        root.findViewById<View>(R.id.hud).addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, _ -> gameView.topInset = bottom }
        feedback.onTap(root.findViewById(R.id.pause_button)) { pause() }
        feedback.onTap(root.findViewById(R.id.restart_button), ::restart)
        feedback.onTap(root.findViewById(R.id.overlay_restart), ::restart)
        feedback.onTap(root.findViewById(R.id.overlay_settings), navigation::openSettings)
        feedback.onTap(root.findViewById(R.id.overlay_map), navigation::openMap)
        feedback.onTap(root.findViewById(R.id.overlay_home), navigation::openHome)
    }

    fun setReduceMotion(reduce: Boolean) {
        gameView.effects.reduceMotion = reduce
    }

    /** Starts a level from scratch. [progress] is what the player had achieved until now. */
    fun play(id: String, progress: Progress) {
        val level = levels.load(id)
        levelId = id
        progressBefore = progress
        isResultSaved = false
        tooShortFor = 0f
        gameView.show(GameSession(level), GameTheme.of(catalog.worldOf(id).theme))
        root.findViewById<TextView>(R.id.level_name).text =
            root.context.getString(R.string.level_title, catalog.numberOf(id), level.name)
        panel.close()
        playFeedback.reset()
        feedback.audio.music(Music.GAME)
    }

    private fun restart() {
        val id = levelId ?: return
        // What was just won counts as achieved.
        val earned = gameView.session?.rating?.stars ?: 0
        play(id, if (earned > 0) progressBefore.with(id, earned) else progressBefore)
    }

    /** Ends the level without a result. */
    fun leave() {
        levelId = null
        gameView.stop()
        gameView.clear()
        panel.close()
        playFeedback.reset()
    }

    fun start() = gameView.start()

    fun stop() = gameView.stop()

    /** Returns false when there was nothing to pause. */
    fun pause(): Boolean {
        val session = gameView.session ?: return false
        if (panel.isOpen) return false
        session.cancelStroke()
        session.pause()
        if (!session.isPaused) return false
        feedback.audio.stopLoops()
        panel.showPaused {
            session.resume()
            panel.close()
        }
        return true
    }

    private fun onFrame(session: GameSession, seconds: Float) {
        inkBar.show(session.inkLeft, 1 - session.level.starInk / session.level.ink)
        countdown.show(session.secondsLeft, session.level.surviveSeconds)
        playFeedback.onFrame(session, seconds)
        tooShortFor -= seconds
        showHint(hintFor(session))
        if (!panel.isOpen) finish(session)
    }

    private fun hintFor(session: GameSession): String? = when {
        session.phase != Phase.DRAWING || session.isPaused -> null
        session.tipState == TipState.OUT_OF_INK -> root.context.getString(R.string.hint_out_of_ink)
        session.tipState == TipState.BLOCKED -> root.context.getString(R.string.hint_blocked)
        session.strokePoints.isNotEmpty() -> null
        tooShortFor > 0 -> root.context.getString(R.string.hint_too_short)
        else -> session.level.hint.ifEmpty { null }
    }

    private fun showHint(text: String?) {
        if (text == shownHint) return
        shownHint = text
        hint.animate().cancel()
        if (text == null) {
            hint.visibility = View.GONE
        } else {
            hint.text = text
            hint.visibility = View.VISIBLE
            hint.scaleX = 0.85f
            hint.scaleY = 0.85f
            hint.animate().scaleX(1f).scaleY(1f).setDuration(140)
        }
    }

    // region Result

    private fun finish(session: GameSession) {
        val id = levelId ?: return
        val rating = session.rating
        if (rating != null && !isResultSaved) {
            isResultSaved = true
            navigation.recordWin(id, rating.stars)
        }
        if (session.secondsSinceEnd < RESULT_DELAY_SECONDS) return
        if (rating != null) {
            val next = catalog.next(id)
            panel.showWon(rating, rewardFor(id, rating), next?.let { { navigation.openLevel(it.id) } })
        } else if (session.phase == Phase.LOST) {
            panel.showLost(session.lossReason, ::restart)
        }
    }

    private fun rewardFor(id: String, rating: StarRating): String? {
        val before = progressBefore.starsFor(id)
        val next = catalog.next(id)
        return when {
            before == 0 && next == null -> root.context.getString(R.string.won_everything)
            before == 0 && next != null && catalog.worldOf(next.id) != catalog.worldOf(id) ->
                root.context.getString(R.string.world_unlocked, catalog.worldOf(next.id).name)
            before in 1 until rating.stars -> root.context.getString(R.string.new_best)
            else -> null
        }
    }

    // endregion

    private companion object {
        /** Leaves a moment to see what happened, and the bees pop, before the panel covers the scene. */
        const val RESULT_DELAY_SECONDS = 1.4f
    }
}
