package com.pawshield.game.play

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import com.pawshield.core.game.GameEvent
import com.pawshield.core.game.GameSession
import com.pawshield.core.geometry.Vec
import com.pawshield.game.render.Backdrop
import com.pawshield.game.render.Effects
import com.pawshield.game.render.GameTheme
import com.pawshield.game.render.SceneRenderer
import com.pawshield.game.render.Viewport

/** Runs the frame loop for a [GameSession], draws it and turns touches into a line. */
class GameView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs), Choreographer.FrameCallback {

    /** Called once per frame, after the session has been updated. */
    var onFrame: (GameSession, seconds: Float) -> Unit = { _, _ -> }

    var onEvent: (GameEvent) -> Unit = {}

    /** The player let go before the line was long enough to count. */
    var onStrokeTooShort: () -> Unit = {}

    /** Space at the top that is covered by the HUD, in pixels. */
    var topInset = 0
        set(value) {
            if (field == value) return
            field = value
            updateViewport()
        }

    val effects = Effects()

    var session: GameSession? = null
        private set
    private var renderer: SceneRenderer? = null
    private var backdrop: Backdrop? = null
    private val backdropPixels =
        if ((context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice) 700_000 else 4_500_000

    private var viewport = Viewport.fit(1, 1, 0)
    private var drawingPointer = MotionEvent.INVALID_POINTER_ID
    private var finger: Vec? = null
    private var lastFrameNanos = 0L
    private var isRunning = false

    fun show(session: GameSession, theme: GameTheme) {
        val scene = backdrop?.takeIf { it.level == session.level && it.theme == theme }
            ?: Backdrop(session.level, theme, backdropPixels)
        backdrop = scene
        effects.clear()
        effects.theme = theme
        renderer = SceneRenderer(session, scene, effects)
        this.session = session
        endTouch()
        invalidate()
    }

    /** Whether the solution of the level is shown to trace. */
    val showsGuide get() = renderer?.showsGuide == true

    fun showGuide() {
        renderer?.showsGuide = true
        invalidate()
    }

    /** Lets go of the level and the memory it needs. */
    fun clear() {
        session = null
        renderer = null
        backdrop = null
        effects.clear()
        endTouch()
    }

    fun start() {
        if (isRunning) return
        isRunning = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        isRunning = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning) return
        val seconds = if (lastFrameNanos == 0L) 0f else ((frameTimeNanos - lastFrameNanos) / 1e9f).coerceAtMost(0.1f)
        lastFrameNanos = frameTimeNanos
        session?.let {
            if (!it.isPaused) {
                it.update(seconds)
                it.drainEvents(::handle)
                effects.update(seconds)
                renderer?.update(seconds)
                invalidate()
            }
            onFrame(it, seconds)
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun handle(event: GameEvent) {
        effects.on(event)
        renderer?.on(event)
        onEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateViewport()
        // Lines may start at the very edge, where a swipe would otherwise mean "back".
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
    }

    private fun updateViewport() {
        viewport = Viewport.fit(width, height, topInset)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        renderer?.draw(canvas, viewport, finger)
    }

    // Drawing a line has no meaningful click equivalent.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val session = session ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawingPointer = event.getPointerId(0)
                val start = Vec(viewport.toWorldX(event.x), viewport.toWorldY(event.y))
                finger = start
                session.startStroke(start.x, start.y)
            }

            MotionEvent.ACTION_MOVE -> {
                val pointer = event.findPointerIndex(drawingPointer)
                if (pointer < 0) return true
                for (i in 0 until event.historySize) {
                    session.continueStroke(
                        viewport.toWorldX(event.getHistoricalX(pointer, i)),
                        viewport.toWorldY(event.getHistoricalY(pointer, i)),
                    )
                }
                val now = Vec(viewport.toWorldX(event.getX(pointer)), viewport.toWorldY(event.getY(pointer)))
                finger = now
                session.continueStroke(now.x, now.y)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(event.actionIndex) == drawingPointer) {
                    val wasDrawing = session.strokePoints.isNotEmpty()
                    if (!session.finishStroke() && wasDrawing) onStrokeTooShort()
                    endTouch()
                }

            MotionEvent.ACTION_CANCEL -> {
                session.cancelStroke()
                endTouch()
            }
        }
        return true
    }

    private fun endTouch() {
        drawingPointer = MotionEvent.INVALID_POINTER_ID
        finger = null
    }
}
