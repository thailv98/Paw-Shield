package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.core.game.ShieldLine
import com.pawshield.core.geometry.Box
import com.pawshield.core.geometry.Circle
import com.pawshield.core.geometry.PlacedShape
import com.pawshield.core.geometry.Vec
import com.pawshield.core.level.HazardDef
import com.pawshield.core.level.HazardKind
import com.pawshield.core.level.Level
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/** Draws a [GameSession]. It only reads the session, so it can be replaced without touching gameplay. */
class SceneRenderer(private val theme: GameTheme = GameTheme()) {
    private val brush = Brush(theme)
    private val puppyPainter = PuppyPainter(brush)
    private val beePainter = BeePainter(brush)
    private var sky: Shader? = null
    private var skyHeight = 0

    fun draw(canvas: Canvas, viewport: Viewport, session: GameSession, time: Float) {
        drawSky(canvas)
        canvas.save()
        canvas.translate(viewport.offsetX, viewport.offsetY)
        canvas.scale(viewport.scale, viewport.scale)

        drawCloud(canvas, 2f, 2.2f, time, 0.12f)
        drawCloud(canvas, 7f, 5.4f, time, 0.08f)
        val level = session.level
        level.hazards.filter { it.kind == HazardKind.SPIKES }.forEach { drawSpikes(canvas, it) }
        level.solids.forEach { drawPiece(canvas, it.placed, theme.terrain) }
        level.hives.forEach { beePainter.drawHive(canvas, it.x, it.y, session.config.hiveRadius, time) }
        session.props.forEach { body -> body.placedParts().forEach { drawProp(canvas, it) } }

        val mood = moodOf(session)
        session.puppies.forEach { puppyPainter.draw(canvas, it, session.config.puppyRadius, mood, time) }
        session.shield?.let { drawShield(canvas, it, session.config.lineThickness) }
        drawLine(canvas, session.strokePoints, session.config.lineThickness)
        level.hazards.filter { it.kind == HazardKind.WATER }.forEach { drawWater(canvas, it, time) }
        session.bees.forEachIndexed { i, bee ->
            beePainter.drawBee(canvas, bee.body, session.config.beeRadius, i, time)
        }
        canvas.restore()
    }

    private fun moodOf(session: GameSession) = when (session.phase) {
        Phase.DRAWING -> Mood.CALM
        Phase.SURVIVING -> Mood.SCARED
        Phase.WON -> Mood.HAPPY
        Phase.LOST -> Mood.SAD
    }

    private fun drawSky(canvas: Canvas) {
        if (sky == null || skyHeight != canvas.height) {
            skyHeight = canvas.height
            sky = LinearGradient(
                0f, 0f, 0f, skyHeight.toFloat(), theme.skyTop, theme.skyBottom, Shader.TileMode.CLAMP,
            )
        }
        brush.fill.shader = sky
        brush.fill.alpha = 255
        canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), brush.fill)
        brush.fill.shader = null
    }

    private fun drawCloud(canvas: Canvas, startX: Float, y: Float, time: Float, speed: Float) {
        val span = Level.WIDTH + 6
        val x = (startX + 3 + time * speed) % span - 3
        val paint = brush.fill(theme.cloud)
        canvas.drawRoundRect(x - 1.2f, y - 0.25f, x + 1.2f, y + 0.35f, 0.3f, 0.3f, paint)
        canvas.drawArc(x - 0.8f, y - 0.8f, x + 0.3f, y + 0.3f, 180f, 180f, true, paint)
    }

    private fun drawPiece(canvas: Canvas, piece: PlacedShape, color: Int) {
        canvas.save()
        canvas.translate(piece.x, piece.y)
        canvas.rotate(Math.toDegrees(piece.angle.toDouble()).toFloat())
        when (val shape = piece.shape) {
            is Circle -> brush.outlinedOval(canvas, 0f, 0f, shape.radius, shape.radius, color)
            is Box -> {
                val x = shape.width / 2
                val y = shape.height / 2
                canvas.drawRect(-x, -y, x, y, brush.fill(color))
                canvas.drawRect(-x, -y, x, y, brush.stroke(theme.outline, Brush.OUTLINE))
            }
        }
        canvas.restore()
    }

    private fun drawProp(canvas: Canvas, piece: PlacedShape) {
        drawPiece(canvas, piece, theme.prop)
        canvas.save()
        canvas.translate(piece.x, piece.y)
        canvas.rotate(Math.toDegrees(piece.angle.toDouble()).toFloat())
        // Off-centre speckles make the rolling visible.
        val r = piece.shape.reach
        canvas.drawCircle(-0.35f * r, -0.3f * r, 0.18f * r, brush.fill(theme.propShade))
        canvas.drawCircle(0.4f * r, 0.05f * r, 0.13f * r, brush.fill(theme.propShade))
        canvas.drawCircle(-0.05f * r, 0.45f * r, 0.15f * r, brush.fill(theme.propShade))
        canvas.restore()
    }

    private fun drawSpikes(canvas: Canvas, hazard: HazardDef) {
        val count = max(1, floor(hazard.w / 0.4f).toInt())
        val width = hazard.w / count
        val left = hazard.x - hazard.w / 2
        val bottom = hazard.y + hazard.h / 2
        brush.path.rewind()
        for (i in 0 until count) {
            brush.path.moveTo(left + i * width, bottom)
            brush.path.lineTo(left + (i + 0.5f) * width, hazard.y - hazard.h / 2)
            brush.path.lineTo(left + (i + 1) * width, bottom)
            brush.path.close()
        }
        brush.outlinedPath(canvas, theme.spikes)
    }

    private fun drawWater(canvas: Canvas, hazard: HazardDef, time: Float) {
        val left = hazard.x - hazard.w / 2
        val right = hazard.x + hazard.w / 2
        val top = hazard.y - hazard.h / 2
        val path = brush.path
        path.rewind()
        path.moveTo(left, hazard.y + hazard.h / 2)
        var x = left
        while (x < right) {
            path.lineTo(x, top + sin(x * 3 + time * 3) * 0.08f)
            x += 0.15f
        }
        path.lineTo(right, top + sin(right * 3 + time * 3) * 0.08f)
        path.lineTo(right, hazard.y + hazard.h / 2)
        path.close()
        canvas.drawPath(path, brush.fill(theme.water))
    }

    private fun drawShield(canvas: Canvas, shield: ShieldLine, thickness: Float) {
        canvas.save()
        canvas.translate(shield.body.x, shield.body.y)
        canvas.rotate(Math.toDegrees(shield.body.angle.toDouble()).toFloat())
        drawLine(canvas, shield.points, thickness)
        canvas.restore()
    }

    private fun drawLine(canvas: Canvas, points: List<Vec>, thickness: Float) {
        if (points.isEmpty()) return
        brush.path.rewind()
        brush.path.moveTo(points[0].x, points[0].y)
        if (points.size == 1) brush.path.lineTo(points[0].x + 0.001f, points[0].y)
        for (i in 1 until points.size) brush.path.lineTo(points[i].x, points[i].y)
        canvas.drawPath(brush.path, brush.stroke(theme.line, thickness))
    }
}
