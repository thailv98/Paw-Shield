package com.pawshield.game.map

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.pawshield.core.game.StarRating
import com.pawshield.core.level.LevelCatalog
import com.pawshield.core.level.World
import com.pawshield.core.progress.LevelState
import com.pawshield.core.progress.Progress
import com.pawshield.core.progress.currentLevel
import com.pawshield.core.progress.stateOf
import com.pawshield.game.R
import com.pawshield.game.render.GameTheme
import com.pawshield.game.render.darker
import com.pawshield.game.render.lighter
import com.pawshield.game.ui.SceneryDrawable

/** The scrolling map: one themed section per world with its levels along a road. */
class WorldMapView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    ScrollView(context, attrs) {

    var onLevelChosen: (levelId: String) -> Unit = {}

    /** A locked level was tapped; gets the level that has to be completed first. */
    var onLockedChosen: (nextLevelId: String) -> Unit = {}

    private class Section(val world: World, val view: View, val road: PathLayout)

    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private lateinit var catalog: LevelCatalog
    private var sections = emptyList<Section>()
    private var scrollTarget: String? = null
    private var current: String? = null

    /** The furthest level the player has seen open on this map. */
    private var seenCurrent: String? = null

    init {
        isFillViewport = true
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun setCatalog(catalog: LevelCatalog) {
        this.catalog = catalog
        column.removeAllViews()
        sections = catalog.worlds.map(::createSection)
    }

    private fun createSection(world: World): Section {
        val theme = GameTheme.of(world.theme)
        val view = LayoutInflater.from(context).inflate(R.layout.world_section, column, false)
        view.background = SceneryDrawable(theme, horizon = 0.3f, unit = 46 * resources.displayMetrics.density)
        view.findViewById<TextView>(R.id.world_name).text = world.name
        val road = PathLayout(context, lighter(theme.terrain, 0.35f), darker(theme.terrain, 0.35f))
        for (level in world.levels) {
            val node = LevelNodeView(context, catalog.numberOf(level.id), level.icon, theme.accent)
            node.tag = level.id
            node.setOnClickListener {
                if (node.state != LevelState.LOCKED) {
                    onLevelChosen(level.id)
                } else {
                    node.shake()
                    onLockedChosen(current!!)
                }
            }
            road.addView(node)
        }
        view.findViewById<ViewGroup>(R.id.world_road).addView(
            road,
            FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL),
        )
        column.addView(view)
        return Section(world, view, road)
    }

    fun show(progress: Progress) {
        val current = catalog.currentLevel(progress).id
        this.current = current
        for (section in sections) {
            val world = section.world
            section.view.findViewById<TextView>(R.id.world_stars).text = context.getString(
                R.string.stars_of, progress.starsIn(world), world.levels.size * StarRating.MAX_STARS,
            )
            section.view.findViewById<View>(R.id.world_done).visibility =
                if (progress.isCompleted(world)) View.VISIBLE else View.GONE
            for (level in world.levels) {
                val node = section.road.childFor(level.id) as LevelNodeView
                node.show(
                    catalog.stateOf(level.id, progress),
                    progress.starsFor(level.id),
                    isCurrent = level.id == current && !progress.isCompleted(level.id),
                )
            }
        }
    }

    /** Call when the map comes into view: a level that opened meanwhile gets a little fanfare. */
    fun celebrateUnlocked(): Boolean {
        val isNew = seenCurrent != null && seenCurrent != current
        seenCurrent = current
        if (isNew) (findNode(current!!) as LevelNodeView).pop()
        return isNew
    }

    fun findNode(levelId: String): View? = sections.firstNotNullOfOrNull { it.road.childFor(levelId) }

    /** Centres the level, as soon as the map has been laid out. */
    fun scrollToLevel(levelId: String) {
        scrollTarget = levelId
        requestLayout()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val node = scrollTarget?.let(::findNode) ?: return
        scrollTarget = null
        val bounds = Rect(0, 0, node.width, node.height)
        offsetDescendantRectToMyCoords(node, bounds)
        scrollTo(0, bounds.centerY() - height / 2)
    }
}
