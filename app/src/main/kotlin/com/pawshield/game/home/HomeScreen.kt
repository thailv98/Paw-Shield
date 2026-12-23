package com.pawshield.game.home

import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import com.pawshield.core.game.StarRating
import com.pawshield.core.level.LevelCatalog
import com.pawshield.core.progress.Progress
import com.pawshield.core.progress.currentLevel
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.audio.Sound
import com.pawshield.game.render.GameTheme
import com.pawshield.game.ui.SceneryDrawable

/** The main menu. It takes on the look of the world the player has reached. */
class HomeScreen(
    private val root: View,
    private val catalog: LevelCatalog,
    feedback: Feedback,
    onPlay: () -> Unit,
    onMap: () -> Unit,
    onSettings: () -> Unit,
    onMute: () -> Unit,
) {
    private val stage: StageView = root.findViewById(R.id.stage)
    private val mute: ImageButton = root.findViewById(R.id.home_mute)
    private var theme: GameTheme? = null

    init {
        feedback.onTap(root.findViewById(R.id.home_play), onPlay)
        feedback.onTap(root.findViewById(R.id.home_map), onMap)
        feedback.onTap(root.findViewById(R.id.home_settings), onSettings)
        feedback.onTap(mute, onMute)
        stage.setOnClickListener {
            stage.pet()
            feedback.audio.play(Sound.BARK)
            feedback.haptics.tap()
        }
    }

    fun show(progress: Progress) {
        val level = catalog.currentLevel(progress).id
        val world = catalog.worldOf(level)
        val context = root.context
        val stars = catalog.worlds.sumOf(progress::starsIn)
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

    fun showMuted(muted: Boolean) {
        mute.setImageResource(if (muted) R.drawable.ic_muted else R.drawable.ic_sound)
        mute.contentDescription = root.context.getString(if (muted) R.string.unmute else R.string.mute)
    }
}
