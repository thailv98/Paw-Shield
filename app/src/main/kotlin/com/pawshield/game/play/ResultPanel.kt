package com.pawshield.game.play

import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.TextView
import com.pawshield.core.economy.WinReward
import com.pawshield.core.game.LossReason
import com.pawshield.core.game.StarRating
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.audio.Sound
import com.pawshield.game.render.Mood
import com.pawshield.game.ui.CoinsView
import com.pawshield.game.ui.PuppyView
import com.pawshield.game.ui.StarsView
import com.pawshield.game.ui.popIn
import com.pawshield.game.ui.popOut

/** The panel over the game when it is paused, won or lost. */
class ResultPanel(private val root: View, private val feedback: Feedback) {
    private val puppy: PuppyView = root.findViewById(R.id.overlay_puppy)
    private val title: TextView = root.findViewById(R.id.overlay_title)
    private val stars: StarsView = root.findViewById(R.id.overlay_stars)
    private val message: TextView = root.findViewById(R.id.overlay_message)
    private val tip: TextView = root.findViewById(R.id.overlay_tip)
    private val primary: Button = root.findViewById(R.id.overlay_primary)
    private val reward: View = root.findViewById(R.id.overlay_reward)
    private val rewardLines: TextView = root.findViewById(R.id.overlay_reward_lines)
    private val rewardTotal: TextView = root.findViewById(R.id.overlay_reward_total)
    private val coins: CoinsView = root.findViewById(R.id.overlay_coins)
    private var counter: ValueAnimator? = null

    var isOpen = false
        private set

    init {
        stars.onStar = { index ->
            feedback.audio.play(Sound.STAR, 0.9f, 1 + 0.12f * index)
            feedback.haptics.tap()
        }
    }

    fun showPaused(onResume: () -> Unit) {
        setUp(R.string.paused, Mood.CALM, null, null, null)
        setPrimary(R.string.resume, onResume)
        setRestart(R.string.restart)
        show(R.id.overlay_settings_cell, true)
        open()
    }

    /** [reward] is good news such as a new world; [onNext] is null after the last level. */
    fun showWon(rating: StarRating, reward: String?, onNext: (() -> Unit)?) {
        val isPerfect = rating.stars == StarRating.MAX_STARS
        setUp(if (isPerfect) R.string.won_perfect_title else R.string.won_title, Mood.VICTORY, rating, reward, null)
        if (onNext != null) setPrimary(R.string.next_level, onNext) else primary.visibility = View.GONE
        setRestart(R.string.replay)
        show(R.id.overlay_settings_cell, false)
        open()
        stars.show(rating.stars)
    }

    private fun ValueAnimator.doOnEnd(action: () -> Unit) = addListener(object : android.animation.AnimatorListenerAdapter() {
        private var cancelled = false

        override fun onAnimationCancel(animation: android.animation.Animator) {
            cancelled = true
        }

        override fun onAnimationEnd(animation: android.animation.Animator) {
            if (!cancelled) action()
        }
    })

    fun showLost(reason: LossReason?, onRetry: () -> Unit) {
        val (what, advice) = when (reason) {
            LossReason.HAZARD -> R.string.lost_hazard to R.string.lost_hazard_tip
            LossReason.FELL -> R.string.lost_fell to R.string.lost_fell_tip
            else -> R.string.lost_stung to R.string.lost_stung_tip
        }
        setUp(R.string.lost_title, Mood.SAD, null, root.context.getString(what), root.context.getString(advice))
        setPrimary(R.string.retry, onRetry)
        // The main button already restarts.
        show(R.id.overlay_restart_cell, false)
        show(R.id.overlay_settings_cell, false)
        open()
    }

    /** Shows what a win paid: the lines, then the total counting up and landing in the balance. */
    fun showReward(won: WinReward, balanceBefore: Int) {
        if (won.isDuplicate) return
        val context = root.context
        val lines = buildList {
            if (won.firstWin > 0) add(context.getString(R.string.reward_level, won.firstWin))
            if (won.starCoins > 0) add(context.getString(R.string.reward_stars, won.starCoins))
            if (won.perfect > 0) add(context.getString(R.string.reward_perfect, won.perfect))
            if (won.world.coins > 0) add(context.getString(R.string.reward_world, won.world.coins))
            if (won.replay > 0) add(context.getString(R.string.reward_replay, won.replay))
            if (won.isReplay && won.replay == 0) add(context.getString(R.string.reward_replay_spent))
            val hints = won.total.hints
            if (hints > 0) add(context.getString(R.string.reward_hints, context.resources.getQuantityString(R.plurals.free_hints, hints, hints)))
            won.achievements.forEach { add(context.getString(R.string.trophy_unlocked, it.title)) }
        }
        val total = won.total.coins
        rewardLines.text = lines.joinToString("\n")
        rewardLines.visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
        rewardTotal.contentDescription = context.getString(
            R.string.reward_total, context.resources.getQuantityString(R.plurals.coins, total, total),
        )
        coins.set(balanceBefore)
        reward.visibility = View.VISIBLE
        reward.alpha = 0f
        reward.animate().alpha(1f).setDuration(200)
        counter?.cancel()
        counter = ValueAnimator.ofInt(0, total).apply {
            startDelay = COUNT_DELAY_MS
            duration = if (total == 0) 0 else (400L + total * 4L).coerceAtMost(1100L)
            interpolator = DecelerateInterpolator()
            addUpdateListener { rewardTotal.text = context.getString(R.string.plus, it.animatedValue as Int) }
            doOnEnd {
                if (total == 0) return@doOnEnd
                coins.show(balanceBefore + total)
                feedback.audio.play(Sound.COIN, 0.9f)
                feedback.haptics.tap()
            }
            start()
        }
        rewardTotal.text = context.getString(R.string.plus, 0)
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        counter?.cancel()
        root.popOut()
    }

    private fun open() {
        isOpen = true
        root.scrollTo(0, 0)
        root.popIn(root.findViewById(R.id.overlay_card))
    }

    private fun setUp(titleText: Int, mood: Mood, rating: StarRating?, messageText: String?, tipText: String?) {
        title.setText(titleText)
        counter?.cancel()
        reward.visibility = View.GONE
        puppy.mood = mood
        show(R.id.overlay_stars, rating != null)
        show(R.id.overlay_goals, rating != null)
        if (rating != null) {
            setGoal(R.id.goal_safe, R.string.goal_safe, true)
            setGoal(R.id.goal_unhurt, R.string.goal_unhurt, rating.unhurt)
            setGoal(R.id.goal_ink, R.string.goal_ink, rating.inkSaved)
        }
        message.text = messageText
        message.visibility = if (messageText == null) View.GONE else View.VISIBLE
        tip.text = tipText
        tip.visibility = if (tipText == null) View.GONE else View.VISIBLE
    }

    private fun setGoal(id: Int, label: Int, reached: Boolean) = root.findViewById<TextView>(id).run {
        val icon = if (reached) R.drawable.ic_check else R.drawable.ic_missed
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, icon, 0, 0)
        contentDescription = context.getString(if (reached) R.string.goal_reached else R.string.goal_missed, context.getString(label))
    }

    private fun setPrimary(label: Int, action: () -> Unit) {
        primary.visibility = View.VISIBLE
        primary.setText(label)
        feedback.onTap(primary, action)
    }

    private fun setRestart(label: Int) {
        show(R.id.overlay_restart_cell, true)
        root.findViewById<TextView>(R.id.overlay_restart_label).setText(label)
        root.findViewById<View>(R.id.overlay_restart).contentDescription = root.context.getString(label)
    }

    private fun show(id: Int, visible: Boolean) {
        root.findViewById<View>(id).visibility = if (visible) View.VISIBLE else View.GONE
    }

    private companion object {
        /** Lets the stars land first. */
        const val COUNT_DELAY_MS = 900L
    }
}
