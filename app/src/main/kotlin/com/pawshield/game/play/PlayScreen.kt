package com.pawshield.game.play

import android.view.View
import android.widget.TextView
import com.pawshield.core.economy.HintResult
import com.pawshield.core.economy.SaveData
import com.pawshield.core.economy.WinReward
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.core.game.StarRating
import com.pawshield.core.game.TipState
import com.pawshield.core.level.LevelRepository
import com.pawshield.core.progress.Progress
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.audio.Music
import com.pawshield.game.audio.Sound
import com.pawshield.game.render.GameTheme
import java.util.UUID

/** Plays levels: owns the attempt, its HUD, its hint and the pause and result panel. */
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

        /**
         * Saves a win as soon as it happens, before the result is shown. [attempt] tells attempts
         * apart, so that one win is never paid twice. [onSaved] gets what it paid, or null when it
         * could not be saved.
         */
        fun recordWin(levelId: String, stars: Int, attempt: String, onSaved: (WinReward?) -> Unit)

        /** Buys the hint of a level; [onDone] gets the result, or null when it could not be saved. */
        fun buyHint(levelId: String, free: Boolean, onDone: (HintResult?) -> Unit)

        /** Shows a short message over the screen. */
        fun announce(text: String)
    }

    private val catalog = levels.catalog
    private val gameView: GameView = root.findViewById(R.id.game_view)
    private val countdown: CountdownView = root.findViewById(R.id.countdown)
    private val inkBar: InkBarView = root.findViewById(R.id.ink_bar)
    private val hint: TextView = root.findViewById(R.id.hint)
    private val panel = ResultPanel(root.findViewById(R.id.overlay), feedback)
    private val economy = levels.economy
    private val hintCell: View = root.findViewById(R.id.hint_cell)
    private val hintPrice: TextView = root.findViewById(R.id.hint_price)
    val hintPanel = HintPanel(root.findViewById(R.id.hint_panel), feedback, economy, onBuy = ::buyHint)
    private val playFeedback = PlayFeedback(feedback, gameView.effects)

    /** The level being played, or null while another screen is showing. */
    var levelId: String? = null
        private set

    private var save = SaveData()
    private var progressBefore = Progress()
    private var isResultSaved = false
    private var shownHint: String? = null
    private var tooShortFor = 0f
    private var guideTipFor = 0f

    /** Tells this attempt's win apart from every other. */
    private var attempt = ""
    private var balanceBefore = 0
    private var reward: WinReward? = null
    private var isRewardShown = false

    /** Lost attempts in a row, per level, since the game started. */
    private val losses = mutableMapOf<String, Int>()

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
        feedback.onTap(root.findViewById(R.id.hint_button), ::offerHint)
    }

    /** Call whenever the save changes. */
    fun show(save: SaveData) {
        this.save = save
        if (hintPanel.isOpen) hintPanel.show(save, isHintFree)
        val free = isHintFree || save.hintTokens > 0
        hintPrice.text = if (free) root.context.getString(R.string.free) else economy.config.hintCost.toString()
        hintPrice.setCompoundDrawablesRelativeWithIntrinsicBounds(if (free) 0 else R.drawable.ic_coin_small, 0, 0, 0)
        root.findViewById<View>(R.id.hint_button).contentDescription = root.context.getString(
            if (free) R.string.hint_free_description else R.string.hint_description, economy.config.hintCost,
        )
    }

    private val isHintFree get() = levelId?.let { economy.isHintFree(losses[it] ?: 0) } == true

    fun setReduceMotion(reduce: Boolean) {
        gameView.effects.reduceMotion = reduce
    }

    /** Starts a level from scratch. [progress] is what the player had achieved until now. */
    fun play(id: String, progress: Progress = save.progress) {
        val level = levels.load(id)
        levelId = id
        progressBefore = progress
        isResultSaved = false
        tooShortFor = 0f
        guideTipFor = 0f
        attempt = UUID.randomUUID().toString()
        reward = null
        isRewardShown = false
        gameView.show(GameSession(level), GameTheme.of(catalog.worldOf(id).theme))
        // A hint, once bought, is there for every attempt.
        if (id in save.hints) gameView.showGuide()
        hintPanel.close()
        show(save)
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
        hintPanel.close()
        playFeedback.reset()
    }

    fun start() = gameView.start()

    fun stop() = gameView.stop()

    /** Returns false when there was nothing to pause. */
    fun pause(): Boolean {
        val session = gameView.session ?: return false
        if (panel.isOpen || hintPanel.isOpen) return false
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
        guideTipFor -= seconds
        hintCell.visibility = if (canOfferHint(session)) View.VISIBLE else View.GONE
        showHint(hintFor(session))
        if (!panel.isOpen) finish(session)
    }

    private fun hintFor(session: GameSession): String? = when {
        session.phase != Phase.DRAWING || session.isPaused -> null
        session.tipState == TipState.OUT_OF_INK -> root.context.getString(R.string.hint_out_of_ink)
        session.tipState == TipState.BLOCKED -> root.context.getString(R.string.hint_blocked)
        session.strokePoints.isNotEmpty() -> null
        tooShortFor > 0 -> root.context.getString(R.string.hint_too_short)
        guideTipFor > 0 -> root.context.getString(R.string.hint_shown)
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

    // region Hint

    /** Hints help before the line is drawn, and only once. */
    private fun canOfferHint(session: GameSession) =
        session.phase == Phase.DRAWING && !session.isPaused && !gameView.showsGuide && !panel.isOpen

    private fun offerHint() {
        val session = gameView.session ?: return
        if (!canOfferHint(session)) return
        session.cancelStroke()
        hintPanel.show(save, isHintFree)
        hintPanel.open()
    }

    private fun buyHint() {
        val id = levelId ?: return
        val forAttempt = attempt
        navigation.buyHint(id, isHintFree) { result ->
            if (attempt != forAttempt) return@buyHint
            when (result) {
                null -> {
                    hintPanel.close()
                    navigation.announce(root.context.getString(R.string.hint_failed))
                }
                HintResult.NOT_ENOUGH_COINS -> hintPanel.show(save, isHintFree)
                else -> {
                    hintPanel.close()
                    gameView.showGuide()
                    guideTipFor = GUIDE_TIP_SECONDS
                    feedback.audio.play(Sound.REWARD, 0.7f)
                    feedback.haptics.tap()
                }
            }
        }
    }

    // endregion

    // region Result

    private fun finish(session: GameSession) {
        val id = levelId ?: return
        val rating = session.rating
        if (!isResultSaved && (rating != null || session.phase == Phase.LOST)) {
            isResultSaved = true
            if (rating != null) recordWin(id, rating.stars) else losses[id] = (losses[id] ?: 0) + 1
            hintPanel.close()
        }
        if (session.secondsSinceEnd < RESULT_DELAY_SECONDS) return
        if (rating != null) {
            val next = catalog.next(id)
            panel.showWon(rating, rewardFor(id, rating), next?.let { { navigation.openLevel(it.id) } })
            reward?.let(::showReward)
        } else if (session.phase == Phase.LOST) {
            panel.showLost(session.lossReason, ::restart)
        }
    }

    private fun recordWin(id: String, stars: Int) {
        losses.remove(id)
        balanceBefore = save.coins
        val forAttempt = attempt
        navigation.recordWin(id, stars, forAttempt) { result ->
            if (attempt != forAttempt) return@recordWin
            reward = result
            if (panel.isOpen && result != null) showReward(result)
        }
    }

    private fun showReward(reward: WinReward) {
        if (isRewardShown) return
        isRewardShown = true
        panel.showReward(reward, balanceBefore)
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
        const val GUIDE_TIP_SECONDS = 4f
    }
}
