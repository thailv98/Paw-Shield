package com.pawshield.game.home

import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.view.animation.OvershootInterpolator
import com.pawshield.core.economy.AchievementStatus
import com.pawshield.core.economy.Economy
import com.pawshield.core.economy.SaveData
import com.pawshield.core.game.StarRating
import com.pawshield.core.level.LevelCatalog
import com.pawshield.core.progress.currentLevel
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.audio.Sound
import com.pawshield.game.render.GameTheme
import com.pawshield.game.ui.CoinsView
import com.pawshield.game.ui.SceneryDrawable

/** The main menu with the rewards. It takes on the look of the world the player has reached. */
class HomeScreen(
    private val root: View,
    private val economy: Economy,
    feedback: Feedback,
    actions: Actions,
) {
    interface Actions {
        fun play()
        fun openMap()
        fun openSettings()
        fun toggleMute()
        fun openDaily()
        fun openTrophies()
        fun openChest()
    }

    private val catalog: LevelCatalog = economy.catalog
    val coins: CoinsView = root.findViewById(R.id.home_coins)
    private val stage: StageView = root.findViewById(R.id.stage)
    private val mute: ImageButton = root.findViewById(R.id.home_mute)
    private var theme: GameTheme? = null

    init {
        feedback.onTap(root.findViewById(R.id.home_play), actions::play)
        feedback.onTap(root.findViewById(R.id.home_map), actions::openMap)
        feedback.onTap(root.findViewById(R.id.home_settings), actions::openSettings)
        feedback.onTap(mute, actions::toggleMute)
        feedback.onTap(root.findViewById(R.id.home_daily), actions::openDaily)
        feedback.onTap(root.findViewById(R.id.home_trophies), actions::openTrophies)
        // The chest says itself whether it can be opened.
        root.findViewById<View>(R.id.home_chest).setOnClickListener { actions.openChest() }
        stage.setOnClickListener {
            stage.pet()
            feedback.audio.play(Sound.BARK)
            feedback.haptics.tap()
        }
    }

    /** Call whenever the save or the day changes. */
    fun show(save: SaveData, today: Long) {
        val progress = save.progress
        coins.show(save.coins)
        badge(R.id.home_daily_badge, economy.dailyStatus(save, today).canClaim)
        badge(R.id.home_trophies_badge, economy.achievements(save).any { it.status == AchievementStatus.READY })
        val chest = economy.chestStatus(save)
        badge(R.id.home_chest_badge, chest.isReady)
        val done = chest.starsNeeded > catalog.levels.size * StarRating.MAX_STARS
        root.findViewById<TextView>(R.id.home_chest_progress).text = if (done) {
            root.context.getString(R.string.chest_done)
        } else {
            root.context.getString(R.string.chest_progress, minOf(chest.starsCollected, chest.starsNeeded), chest.starsNeeded)
        }
        val level = catalog.currentLevel(progress).id
        val world = catalog.worldOf(level)
        val context = root.context
        val stars = economy.totalStars(progress)
        val all = catalog.levels.size * StarRating.MAX_STARS
        root.findViewById<TextView>(R.id.home_next).text =
            context.getString(R.string.next_up, catalog.numberOf(level), world.name)
        root.findViewById<TextView>(R.id.home_stars).apply {
            text = context.getString(R.string.stars_of, stars, all)
            contentDescription = context.getString(R.string.stars_total, stars, all)
        }
        val new = GameTheme.of(world.theme)
        if (new != theme) {
            theme = new
            stage.theme = new
            root.background = SceneryDrawable(new, horizon = 0.52f, unit = 52 * context.resources.displayMetrics.density)
        }
    }

    private fun badge(id: Int, on: Boolean) {
        val badge = root.findViewById<View>(id)
        val wasOn = badge.visibility == View.VISIBLE
        badge.visibility = if (on) View.VISIBLE else View.GONE
        if (on && !wasOn) {
            badge.scaleX = 0f
            badge.scaleY = 0f
            badge.animate().scaleX(1f).scaleY(1f).setDuration(400).setInterpolator(OvershootInterpolator(3f))
        }
    }

    fun showMuted(muted: Boolean) {
        mute.setImageResource(if (muted) R.drawable.ic_muted else R.drawable.ic_sound)
        mute.contentDescription = root.context.getString(if (muted) R.string.unmute else R.string.mute)
    }
}
