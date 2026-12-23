package com.pawshield.game

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import com.pawshield.core.game.GameSession
import com.pawshield.game.render.GameTheme
import com.pawshield.game.render.SceneRenderer
import com.pawshield.game.render.Viewport

/** Runs the frame loop for a [GameSession], draws it and turns touches into a line. */
class GameView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs), Choreographer.FrameCallback {

    var session: GameSession? = null
        set(value) {
            field = value
            drawingPointer = MotionEvent.INVALID_POINTER_ID
            invalidate()
        }

    /** Called once per frame, after the session has been updated. */
    var onFrame: (GameSession) -> Unit = {}

    /** Space at the top that is covered by the HUD, in pixels. */
    var topInset = 0
        set(value) {
            if (field == value) return
            field = value
            updateViewport()
        }

    var theme = GameTheme()
        set(value) {
            if (field == value) return
            field = value
            renderer = SceneRenderer(value)
            invalidate()
        }

    private var renderer = SceneRenderer(theme)
    private var viewport = Viewport.fit(1, 1, 0)
    private var drawingPointer = MotionEvent.INVALID_POINTER_ID
    private var lastFrameNanos = 0L
    private var animationSeconds = 0f
    private var isRunning = false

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
        val seconds = if (lastFrameNanos == 0L) 0f else (frameTimeNanos - lastFrameNanos) / 1e9f
        lastFrameNanos = frameTimeNanos
        session?.let {
            it.update(seconds)
            if (!it.isPaused) animationSeconds += seconds
            onFrame(it)
        }
        invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = updateViewport()

    private fun updateViewport() {
        viewport = Viewport.fit(width, height, topInset)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        session?.let { renderer.draw(canvas, viewport, it, animationSeconds) }
    }

    // Drawing a line has no meaningful click equivalent.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val session = session ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawingPointer = event.getPointerId(0)
                session.startStroke(viewport.toWorldX(event.x), viewport.toWorldY(event.y))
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
                session.continueStroke(
                    viewport.toWorldX(event.getX(pointer)),
                    viewport.toWorldY(event.getY(pointer)),
                )
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(event.actionIndex) == drawingPointer) {
                    session.finishStroke()
                    drawingPointer = MotionEvent.INVALID_POINTER_ID
                }

            MotionEvent.ACTION_CANCEL -> {
                session.cancelStroke()
                drawingPointer = MotionEvent.INVALID_POINTER_ID
            }
        }
        return true
    }
}
