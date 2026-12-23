package com.pawshield.game.map

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.Button
import com.pawshield.core.game.StarRating
import com.pawshield.core.level.LevelIcon
import com.pawshield.core.progress.LevelState
import com.pawshield.game.R
import com.pawshield.game.render.Brush
import com.pawshield.game.render.Palette
import com.pawshield.game.render.darker
import com.pawshield.game.render.layer
import com.pawshield.game.render.lighter
import com.pawshield.game.render.withAlpha
import com.pawshield.game.ui.Fonts

/** One stop on the map: an icon on a disc, the level number and the stars earned so far. */
@SuppressLint("ViewConstructor")
class LevelNodeView(
    context: Context,
    private val number: Int,
    icon: LevelIcon,
    private val accentColor: Int,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val brush = Brush()
    private val star = Path()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.panel)
        textAlign = Paint.Align.CENTER
        textSize = 15f
        typeface = Fonts.title(this@LevelNodeView)
    }
    private val iconImage = context.getDrawable(icon.drawable)!!.mutate()
    private val lockImage = context.getDrawable(R.drawable.ic_lock)!!.mutate()

    var state = LevelState.LOCKED
        private set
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

    override fun onDraw(canvas: Canvas) = canvas.layer {
        // Not the canvas's own density, which is something else.
        val dp = this@LevelNodeView.density
        scale(dp, dp)
        if (isCurrent) drawCircle(CENTER_X, DISC_CENTER_DP, RADIUS + 6 + 5 * pulseSize, brush.fill(withAlpha(-1, 0.75f - 0.3f * pulseSize)))
        val face = when {
            state == LevelState.LOCKED -> LOCKED
            state == LevelState.OPEN -> Palette.cream
            stars == StarRating.MAX_STARS -> Palette.star
            else -> accentColor
        }
        // A thick button, like those of the menus. Locked ones lie flat.
        val height = if (state == LevelState.LOCKED) 0f else 5f
        drawCircle(CENTER_X, DISC_CENTER_DP + height, RADIUS, brush.fill(Palette.ink))
        drawCircle(CENTER_X, DISC_CENTER_DP + height, RADIUS - 3, brush.fill(darker(face, 0.28f)))
        drawCircle(CENTER_X, DISC_CENTER_DP, RADIUS, brush.fill(Palette.ink))
        drawCircle(CENTER_X, DISC_CENTER_DP, RADIUS - 3, brush.fill(lighter(face, 0.6f)))
        drawCircle(CENTER_X, DISC_CENTER_DP + 1.5f, RADIUS - 4.5f, brush.fill(face))

        val image = if (state == LevelState.LOCKED) lockImage else iconImage
        val size = if (state == LevelState.LOCKED) 13 else 17
        image.setBounds(-size, -size, size, size)
        layer {
            translate(CENTER_X, DISC_CENTER_DP)
            image.draw(this)
        }

        drawCircle(CENTER_X - 24, DISC_CENTER_DP - 23, 13f, brush.fill(Palette.ink))
        drawText(number.toString(), CENTER_X - 24, DISC_CENTER_DP - 17.6f, text)

        if (state == LevelState.COMPLETED) {
            for (i in 0 until StarRating.MAX_STARS) {
                val offset = i - (StarRating.MAX_STARS - 1) / 2f
                val y = DISC_CENTER_DP + RADIUS + if (offset == 0f) 12f else 8f
                brush.starPath(star, CENTER_X + offset * 20, y, 9.5f)
                drawPath(star, brush.stroke(Palette.ink, 5f))
                drawPath(star, brush.fill(if (i < stars) Palette.star else LOCKED))
            }
        }
    }

    /** Springs up, for a level that has just been unlocked. */
    fun pop() {
        scaleX = 0.3f
        scaleY = 0.3f
        animate().scaleX(1f).scaleY(1f).setStartDelay(350).setDuration(600).setInterpolator(OvershootInterpolator(3f))
    }

    /** Refuses. */
    fun shake() {
        ObjectAnimator.ofFloat(this, "translationX", 0f, 7 * density, -7 * density, 4 * density, -4 * density, 0f).apply {
            duration = 320
            start()
        }
    }

    companion object {
        /** Distance from the top of the view to the centre of its disc. */
        const val DISC_CENTER_DP = 46f
        private const val RADIUS = 32f
        private const val LOCKED = 0xFFBDB4C6.toInt()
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
