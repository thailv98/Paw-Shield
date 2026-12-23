package com.pawshield.game.rewards

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.pawshield.core.economy.Achievement
import com.pawshield.core.economy.AchievementProgress
import com.pawshield.core.economy.AchievementStatus
import com.pawshield.core.economy.Metric
import com.pawshield.core.economy.Reward
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.render.Palette
import com.pawshield.game.ui.Fonts
import com.pawshield.game.ui.Panel

/** The list of trophies, with what is still to do and what can be collected. */
class AchievementsPanel(
    root: View,
    feedback: Feedback,
    achievements: List<Achievement>,
    onClaim: (id: String) -> Unit,
) : Panel(root, root.findViewById(R.id.trophies_card)) {
    private val summary: TextView = root.findViewById(R.id.trophies_summary)
    private val rows: Map<String, View>

    init {
        val list: ViewGroup = root.findViewById(R.id.trophies_list)
        val inflater = LayoutInflater.from(root.context)
        rows = achievements.associate { achievement ->
            val row = inflater.inflate(R.layout.item_achievement, list, false)
            row.findViewById<TextView>(R.id.trophy_title).text = achievement.title
            row.findViewById<TextView>(R.id.trophy_description).text = achievement.description
            row.findViewById<ImageView>(R.id.trophy_icon).setImageResource(iconOf(achievement.metric))
            row.findViewById<TextView>(R.id.trophy_reward).text = describe(root, achievement.reward)
            row.findViewById<ProgressBar>(R.id.trophy_bar).max = achievement.target
            feedback.onTap(row.findViewById(R.id.trophy_claim)) { onClaim(achievement.id) }
            Fonts.applyTo(row)
            list.addView(row)
            achievement.id to row
        }
        feedback.onTap(root.findViewById(R.id.trophies_close), ::close)
        feedback.onTap(root.findViewById(R.id.trophies_done), ::close)
    }

    fun show(progress: List<AchievementProgress>) {
        val context = summary.context
        val done = progress.count { it.status != AchievementStatus.LOCKED }
        val ready = progress.count { it.status == AchievementStatus.READY }
        summary.text = if (ready > 0) {
            context.getString(R.string.trophies_ready, done, progress.size, ready)
        } else {
            context.getString(R.string.trophies_done, done, progress.size)
        }
        for (item in progress) {
            val row = rows[item.achievement.id] ?: continue
            val target = item.achievement.target
            row.findViewById<ProgressBar>(R.id.trophy_bar).progress = item.shownValue
            row.findViewById<TextView>(R.id.trophy_count).text = context.getString(R.string.trophy_progress, item.shownValue, target)
            row.findViewById<View>(R.id.trophy_claim).visibility = if (item.status == AchievementStatus.READY) View.VISIBLE else View.GONE
            row.findViewById<View>(R.id.trophy_reward).visibility = if (item.status == AchievementStatus.READY) View.GONE else View.VISIBLE
            row.findViewById<TextView>(R.id.trophy_reward).apply {
                if (item.status == AchievementStatus.CLAIMED) setText(R.string.trophy_claimed) else text = describe(row, item.achievement.reward)
            }
            row.findViewById<ImageView>(R.id.trophy_icon).backgroundTintList = ColorStateList.valueOf(
                when (item.status) {
                    AchievementStatus.CLAIMED -> Palette.good
                    AchievementStatus.READY -> Palette.star
                    AchievementStatus.LOCKED -> row.context.getColor(R.color.track)
                },
            )
            row.alpha = if (item.status == AchievementStatus.CLAIMED) 0.75f else 1f
        }
    }

    /** Makes the row of a collected trophy jump. */
    fun celebrate(id: String) {
        val icon = rows[id]?.findViewById<View>(R.id.trophy_icon) ?: return
        icon.scaleX = 1.5f
        icon.scaleY = 1.5f
        icon.animate().scaleX(1f).scaleY(1f).setDuration(500).setInterpolator(OvershootInterpolator(4f))
    }

    private fun describe(view: View, reward: Reward): String {
        val context = view.context
        val coins = context.getString(R.string.plus, reward.coins)
        return if (reward.hints == 0) coins else context.getString(
            R.string.reward_coins_hints, coins, context.resources.getQuantityString(R.plurals.free_hints, reward.hints, reward.hints),
        )
    }

    private fun iconOf(metric: Metric) = when (metric) {
        Metric.LEVELS_COMPLETED -> R.drawable.ic_level_shield
        Metric.STARS, Metric.PERFECT_LEVELS -> R.drawable.ic_star
        Metric.WORLDS_COMPLETED -> R.drawable.ic_map
        Metric.WINS -> R.drawable.ic_trophy
        Metric.REPLAYS -> R.drawable.ic_restart
        Metric.HINTS_USED -> R.drawable.ic_hint
        Metric.DAILY_CLAIMS -> R.drawable.ic_gift
        Metric.COINS_EARNED -> R.drawable.ic_coin
    }
}
