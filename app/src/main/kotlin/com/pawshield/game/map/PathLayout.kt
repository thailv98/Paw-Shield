package com.pawshield.game.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.ViewGroup

/** Places its children along a winding road: left to right, then right to left, and so on. */
class PathLayout(context: Context, roadColor: Int, edgeColor: Int) : ViewGroup(context) {
    private val density = resources.displayMetrics.density
    private val road = Path()
    private val edgePaint = roadPaint(edgeColor, 30 * density)
    private val roadPaint = roadPaint(roadColor, 23 * density)
    private val dashPaint = roadPaint(0xB3FFFFFF.toInt(), 3 * density).apply {
        pathEffect = DashPathEffect(floatArrayOf(8 * density, 10 * density), 0f)
    }

    init {
        setWillNotDraw(false)
    }

    private fun roadPaint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val unlimited = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (i in 0 until childCount) getChildAt(i).measure(unlimited, unlimited)
        val rows = (childCount + COLUMNS - 1) / COLUMNS
        val height = if (rows == 0) 0 else rows * rowHeight() + wave().toInt()
        val widest = (MAX_WIDTH_DP * density).toInt()
        setMeasuredDimension(minOf(MeasureSpec.getSize(widthMeasureSpec), widest), height)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        road.rewind()
        val columnWidth = width / COLUMNS
        var lastX = 0f
        var lastY = 0f
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val row = i / COLUMNS
            val step = i % COLUMNS
            val column = if (row % 2 == 0) step else COLUMNS - 1 - step
            val left = column * columnWidth + (columnWidth - child.measuredWidth) / 2
            // The middle of each row sags a little, which keeps the road from looking like a grid.
            val top = row * rowHeight() + if (column % 2 == 1) wave().toInt() else 0
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
            val x = left + child.measuredWidth / 2f
            val y = top + LevelNodeView.DISC_CENTER_DP * density
            when {
                i == 0 -> road.moveTo(x, y)
                // The turn at the end of a row bulges outwards.
                step == 0 -> {
                    val bulge = columnWidth * 0.4f * if (column == 0) -1 else 1
                    road.cubicTo(x + bulge, lastY + (y - lastY) * 0.15f, x + bulge, y - (y - lastY) * 0.15f, x, y)
                }
                else -> road.cubicTo((lastX + x) / 2, lastY, (lastX + x) / 2, y, x, y)
            }
            lastX = x
            lastY = y
        }
    }

    private fun rowHeight() = (0 until childCount).maxOf { getChildAt(it).measuredHeight }

    private fun wave() = 14 * density

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(road, edgePaint)
        canvas.drawPath(road, roadPaint)
        canvas.drawPath(road, dashPaint)
    }

    /** The children never overlap, so they can be faded without an off-screen buffer. */
    override fun hasOverlappingRendering() = false

    fun childFor(tag: Any): View? = (0 until childCount).map(::getChildAt).firstOrNull { it.tag == tag }

    private companion object {
        const val COLUMNS = 3
        const val MAX_WIDTH_DP = 420
    }
}
