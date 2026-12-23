package com.pawshield.game.map

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.widget.Button
import com.pawshield.core.game.StarRating
import com.pawshield.core.level.LevelIcon
import com.pawshield.core.progress.LevelState
import com.pawshield.game.R

/** One stop on the map: an icon on a disc, the level number and the stars earned so far. */
@SuppressLint("ViewConstructor")
class LevelNodeView(
    context: Context,
    private val number: Int,
    icon: LevelIcon,
    private val accentColor: Int,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.ink)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.panel)
        textAlign = Paint.Align.CENTER
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
    }
    private val iconImage = context.getDrawable(icon.drawable)!!.mutate()
    private val lockImage = context.getDrawable(R.drawable.ic_lock)!!.mutate()
    private val starImage = context.getDrawable(R.drawable.ic_star)!!.mutate()
    private val emptyStarImage = context.getDrawable(R.drawable.ic_star_empty)!!.mutate()

    private var state = LevelState.LOCKED
    private var stars = 0
    private var isCurrent = false

    private val pulse: ObjectAnimator = ObjectAnimator.ofFloat(this, "pulseSize", 0f, 1f).apply {
        duration = 700
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
    }

    /** Animated by [pulse]: how far the ring around the current level has grown, 0..1. */
    @Suppress("unused")
    var pulseSize = 0f
        set(value) {
            field = value
            invalidate()
        }

    init {
        isFocusable = true
        show(LevelState.LOCKED, 0, false)
    }

    fun show(state: LevelState, stars: Int, isCurrent: Boolean) {
        this.state = state
        this.stars = stars
        this.isCurrent = isCurrent
        isEnabled = state != LevelState.LOCKED
        contentDescription = when (state) {
            LevelState.LOCKED -> context.getString(R.string.level_locked, number)
            LevelState.OPEN -> context.getString(R.string.level_open, number)
            LevelState.COMPLETED -> context.getString(R.string.level_completed, number, stars, StarRating.MAX_STARS)
        }
        updatePulse()
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updatePulse()
    }

    private fun updatePulse() {
        if (isCurrent && isShown && isAttachedToWindow) {
            if (!pulse.isStarted) pulse.start()
        } else {
            pulse.cancel()
        }
    }

    override fun onDetachedFromWindow() {
        pulse.cancel()
        super.onDetachedFromWindow()
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val scale = if (isPressed) 0.92f else 1f
        scaleX = scale
        scaleY = scale
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((WIDTH_DP * density).toInt(), (HEIGHT_DP * density).toInt())

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(density, density)
        if (isCurrent) {
            fill.color = accentColor
            fill.alpha = 130
            canvas.drawCircle(CENTER_X, DISC_CENTER_DP, RADIUS + 5 + 5 * pulseSize, fill)
        }
        fill.color = when (state) {
            LevelState.LOCKED -> context.getColor(R.color.locked)
            LevelState.OPEN -> context.getColor(R.color.panel)
            LevelState.COMPLETED -> accentColor
        }
        canvas.drawCircle(CENTER_X, DISC_CENTER_DP, RADIUS, fill)
        canvas.drawCircle(CENTER_X, DISC_CENTER_DP, RADIUS, outline)

        val image = if (state == LevelState.LOCKED) lockImage else iconImage
        image.setBounds(-16, -16, 16, 16)
        drawAt(canvas, CENTER_X, DISC_CENTER_DP) { image.draw(canvas) }

        fill.color = context.getColor(R.color.ink)
        canvas.drawCircle(CENTER_X - 23, DISC_CENTER_DP - 23, 11.5f, fill)
        canvas.drawText(number.toString(), CENTER_X - 23, DISC_CENTER_DP - 18.5f, text)

        if (state == LevelState.COMPLETED) {
            for (i in 0 until StarRating.MAX_STARS) {
                val star = if (i < stars) starImage else emptyStarImage
                star.setBounds(-10, -10, 10, 10)
                val offset = i - (StarRating.MAX_STARS - 1) / 2f
                drawAt(canvas, CENTER_X + offset * 20, DISC_CENTER_DP + RADIUS + 13) { star.draw(canvas) }
            }
        }
        canvas.restore()
    }

    private inline fun drawAt(canvas: Canvas, x: Float, y: Float, draw: () -> Unit) {
        canvas.save()
        canvas.translate(x, y)
        draw()
        canvas.restore()
    }

    companion object {
        /** Distance from the top of the view to the centre of its disc. */
        const val DISC_CENTER_DP = 46f
        private const val RADIUS = 31f
        private const val WIDTH_DP = 92f
        private const val HEIGHT_DP = 106f
        private const val CENTER_X = WIDTH_DP / 2
    }
}

private val LevelIcon.drawable: Int
    get() = when (this) {
        LevelIcon.SHIELD -> R.drawable.ic_level_shield
        LevelIcon.HIVE -> R.drawable.ic_level_hive
        LevelIcon.WATER -> R.drawable.ic_level_water
        LevelIcon.SPIKES -> R.drawable.ic_level_spikes
        LevelIcon.BOULDER -> R.drawable.ic_level_boulder
        LevelIcon.FRIENDS -> R.drawable.ic_level_friends
        LevelIcon.ROOF -> R.drawable.ic_level_roof
        LevelIcon.SLOPE -> R.drawable.ic_level_slope
    }
