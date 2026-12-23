package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.pawshield.core.game.GameEvent
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.core.game.Puppy
import com.pawshield.core.game.ShieldLine
import com.pawshield.core.game.TipState
import com.pawshield.core.geometry.Box
import com.pawshield.core.geometry.Circle
import com.pawshield.core.geometry.Vec
import com.pawshield.core.level.HazardKind
import com.pawshield.core.level.Level
import com.pawshield.core.level.Scenery
import com.pawshield.core.level.Weather
import com.pawshield.core.physics.PhysicsBody
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Draws one [GameSession]. Everything that does not move comes from the [Backdrop]; per frame only
 * characters, water, the line and effects remain. It never changes the session.
 */
class SceneRenderer(
    private val session: GameSession,
    private val backdrop: Backdrop,
    private val effects: Effects,
) {
    private val theme = backdrop.theme
    private val brush = Brush()
    private val puppyPainter = PuppyPainter(brush)
    private val beePainter = BeePainter(brush)
    private val level = session.level
    private val liquids = level.hazards.filter { it.kind == HazardKind.WATER }
    private val puppies = session.puppies.indices.map { PuppyAnimator.forIndex(it) }
    private val hiveAnger = FloatArray(level.hives.size)
    /** The solution, shown as a line to trace: from the start on teaching levels, otherwise once a hint is used. */
    var showsGuide = level.showSolution
        set(value) {
            if (value && !field) guideSince = 0f
            field = value
        }
    private val guide = level.solution.map { Vec(it.x, it.y) }
    private val guidePath = Path().apply {
        moveTo(guide[0].x, guide[0].y)
        for (point in guide.drop(1)) lineTo(point.x, point.y)
    }
    private var guideSince = 10f
    private val linePath = Path()
    private val guideDashes = DashPathEffect(floatArrayOf(0.25f, 0.18f), 0f)
    private var pathOwner: ShieldLine? = null
    private val waterPath = Path()

    private var time = 0f

    private val boulder = when (theme.scenery) {
        Scenery.PEAKS -> 0xFFF3F8FF.toInt()
        Scenery.VOLCANO -> 0xFF8A6A78.toInt()
        else -> 0xFFB9AFC4.toInt()
    }
    private val boulderShader = RadialGradient(
        -0.35f, -0.45f, 1.5f, intArrayOf(lighter(boulder, 0.45f), boulder, darker(boulder, 0.4f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
    )
    private val waterShader = liquids.map {
        val top = it.y - it.h / 2
        LinearGradient(
            0f, top, 0f, top + 3, if (theme.hasLava) mix(theme.liquid, Palette.star, 0.75f) else withAlpha(lighter(theme.liquid, 0.3f), 0.85f),
            withAlpha(darker(theme.liquid, 0.15f), 0.95f), Shader.TileMode.CLAMP,
        )
    }

    /** Lets the characters react; call for every event. */
    fun on(event: GameEvent) {
        when (event) {
            is GameEvent.PuppyStung -> nearestPuppy(event.x, event.y).hurt()
            is GameEvent.BeeReleased -> {
                val hive = level.hives.indices.minBy { hypot(level.hives[it].x - event.x, level.hives[it].y - event.y) }
                hiveAnger[hive] = 1f
            }
            is GameEvent.Impact -> {
                val i = session.puppies.indices.minBy { distance(session.puppies[it], event.x, event.y) }
                if (distance(session.puppies[i], event.x, event.y) < session.config.puppyRadius * 1.2f) {
                    puppies[i].squash(event.strength)
                }
            }
            else -> Unit
        }
    }

    private fun nearestPuppy(x: Float, y: Float) = puppies[session.puppies.indices.minBy { distance(session.puppies[it], x, y) }]

    private fun distance(puppy: Puppy, x: Float, y: Float) = hypot(puppy.body.x - x, puppy.body.y - y)

    fun update(seconds: Float) {
        time += seconds
        guideSince += seconds
        for (i in hiveAnger.indices) hiveAnger[i] *= exp(-6 * seconds)
        for (i in puppies.indices) {
            val body = session.puppies[i].body
            var nearest = Float.MAX_VALUE
            var lookX = 0f
            var lookY = 0f
            val tip = session.strokePoints.lastOrNull()
            if (tip != null) {
                lookX = (tip.x - body.x) / 3
                lookY = (tip.y - body.y) / 3
            }
            for (bee in session.bees) {
                val d = hypot(bee.body.x - body.x, bee.body.y - body.y)
                if (d < nearest) {
                    nearest = d
                    lookX = (bee.body.x - body.x) / 2.5f
                    lookY = (bee.body.y - body.y) / 2.5f
                }
            }
            val mood = when (session.phase) {
                Phase.DRAWING -> if (tip != null) Mood.CURIOUS else Mood.CALM
                Phase.SURVIVING -> if (nearest < SCARE_DISTANCE) Mood.SCARED else Mood.CURIOUS
                Phase.WON -> Mood.VICTORY
                Phase.LOST -> Mood.SAD
            }
            puppies[i].update(seconds, mood, lookX, lookY)
        }
    }

    fun draw(canvas: Canvas, viewport: Viewport, finger: Vec?) {
        val shakeX = effects.shakeX * viewport.scale
        val shakeY = effects.shakeY * viewport.scale
        backdrop.draw(canvas, viewport, shakeX, shakeY)

        canvas.layer {
            translate(viewport.offsetX + shakeX, viewport.offsetY + shakeY)
            scale(viewport.scale, viewport.scale)
            drawWeather(this)
            for (i in level.hives.indices) {
                val hive = level.hives[i]
                beePainter.drawHive(this, hive.x, hive.y, session.config.hiveRadius, hiveAnger[i], time)
            }
            session.props.forEach { drawProp(this, it) }
            val radius = session.config.puppyRadius
            for (i in puppies.indices) {
                val body = session.puppies[i].body
                puppyPainter.draw(this, body.x, body.y, radius, puppies[i].pose, time)
            }
            drawLines(this, finger)
            for (i in liquids.indices) drawLiquid(this, i, viewport)
            session.bees.forEachIndexed { i, bee ->
                val body = bee.body
                beePainter.drawBee(this, body.x, body.y, body.velocityX, body.velocityY, session.config.beeRadius, i, time)
            }
            session.puppies.forEach { drawHealth(this, it, radius) }
            effects.particles.draw(this, brush)
        }
        if (effects.hurtFlash > 0.02f) {
            canvas.drawColor(withAlpha(Palette.hurt, 0.16f * effects.hurtFlash))
        }
    }

    // region Air

    private fun drawWeather(canvas: Canvas) {
        drawCloud(canvas, 2f, 2f, 1f, 0.12f)
        drawCloud(canvas, 7f, 4.6f, 0.75f, 0.08f)
        val falling = when (theme.weather) {
            Weather.CLOUDS -> return
            Weather.SNOW -> 0.8f
            Weather.EMBERS -> -0.55f
        }
        val color = if (theme.weather == Weather.SNOW) 0xE6FFFFFF.toInt() else 0xD9FF8A4A.toInt()
        for (i in 0 until FLAKES) {
            val speed = falling * (0.7f + 0.6f * (i % 5) / 4f)
            val x = (i * 3.7f) % Level.WIDTH + sin(time * 0.9f + i) * 0.3f
            val y = (i * 2.3f + time * speed).mod(Level.HEIGHT)
            canvas.drawCircle(x, y, 0.035f + 0.022f * (i % 3), brush.fill(color))
        }
    }

    private fun drawCloud(canvas: Canvas, startX: Float, y: Float, size: Float, speed: Float) = canvas.layer {
        translate((startX + 3 + time * speed) % (Level.WIDTH + 6) - 3, y)
        scale(size, size)
        for (pass in 0..1) {
            val paint = brush.fill(if (pass == 0) 0x40FFFFFF else 0xA6FFFFFF.toInt())
            val grow = if (pass == 0) 0.12f else 0f
            drawRoundRect(-1.3f - grow, -0.25f - grow, 1.3f + grow, 0.4f + grow, 0.4f, 0.4f, paint)
            drawCircle(-0.4f, -0.3f, 0.5f + grow, paint)
            drawCircle(0.35f, -0.15f, 0.38f + grow, paint)
        }
    }

    // endregion

    private fun drawProp(canvas: Canvas, body: PhysicsBody) = canvas.layer {
        translate(body.x, body.y)
        rotate(Math.toDegrees(body.angle.toDouble()).toFloat())
        when (val shape = body.parts[0].shape) {
            is Circle -> {
                scale(shape.radius, shape.radius)
                drawCircle(0f, 0f, 1f, brush.fill(Palette.ink))
                scale(0.9f, 0.9f)
                drawCircle(0f, 0f, 1f, brush.shaded(boulderShader))
                val mark = brush.fill(withAlpha(darker(boulder, 0.5f), 0.4f))
                brush.oval(this, 0.42f, 0.1f, 0.18f, 0.13f, mark)
                brush.oval(this, -0.1f, 0.5f, 0.22f, 0.14f, mark)
                brush.oval(this, -0.45f, -0.15f, 0.12f, 0.1f, mark)
            }
            is Box -> {
                val x = shape.width / 2
                val y = shape.height / 2
                drawRoundRect(-x, -y, x, y, 0.08f, 0.08f, brush.fill(Palette.ink))
                drawRoundRect(-x + 0.06f, -y + 0.06f, x - 0.06f, y - 0.06f, 0.05f, 0.05f, brush.fill(CRATE))
                drawLine(-x + 0.2f, y - 0.2f, x - 0.2f, -y + 0.2f, brush.stroke(CRATE_DARK, 0.17f))
                val plank = brush.stroke(CRATE_DARK, 0.05f)
                for (i in 1..2) drawLine(-x + 0.08f, -y + shape.height * i / 3, x - 0.08f, -y + shape.height * i / 3, plank)
                drawRoundRect(-x + 0.12f, -y + 0.12f, x - 0.12f, y - 0.12f, 0.04f, 0.04f, brush.stroke(CRATE_LIGHT, 0.09f))
            }
        }
    }

    private fun drawLiquid(canvas: Canvas, index: Int, viewport: Viewport) {
        val hazard = liquids[index]
        // Open water continues to the edges of the screen, however wide that is.
        val left = max(hazard.x - hazard.w / 2, -viewport.offsetX / viewport.scale - 1)
        val right = minOf(hazard.x + hazard.w / 2, Level.WIDTH + viewport.offsetX / viewport.scale + 1)
        val top = hazard.y - hazard.h / 2
        val bottom = hazard.y + hazard.h / 2 + 8
        waterPath.rewind()
        waterPath.moveTo(left, bottom)
        var x = left
        while (x < right) {
            waterPath.lineTo(x, waveAt(x, top))
            x += 0.2f
        }
        waterPath.lineTo(right, waveAt(right, top))
        waterPath.lineTo(right, bottom)
        waterPath.close()
        canvas.drawPath(waterPath, brush.shaded(waterShader[index]))

        waterPath.rewind()
        waterPath.moveTo(left, waveAt(left, top))
        x = left
        while (x < right) {
            waterPath.lineTo(x, waveAt(x, top))
            x += 0.2f
        }
        waterPath.lineTo(right, waveAt(right, top))
        canvas.drawPath(waterPath, brush.stroke(lighter(theme.liquid, if (theme.hasLava) 0.55f else 0.8f), 0.1f))
        for (i in 0 until 6) {
            val rise = (time * 0.22f + i * 0.37f) % 1f
            val bubbleX = left + (right - left) * ((i * 0.31f + 0.12f) % 1f)
            canvas.drawCircle(bubbleX, top + 2 - rise * 1.7f, 0.05f + 0.03f * (i % 3), brush.fill(withAlpha(-1, 0.35f * (1 - rise))))
        }
    }

    private fun waveAt(x: Float, top: Float) = top + sin(x * 2.6f + time * 2.4f) * 0.06f + sin(x * 1.1f - time * 1.3f) * 0.04f

    // region Lines

    private fun drawLines(canvas: Canvas, finger: Vec?) {
        session.shield?.let { shield ->
            if (pathOwner !== shield) {
                tracePath(shield.points)
                pathOwner = shield
            }
            canvas.layer {
                translate(shield.body.x, shield.body.y)
                rotate(Math.toDegrees(shield.body.angle.toDouble()).toFloat())
                drawInk(this, effects.lineFlash)
            }
            return
        }
        val points = session.strokePoints
        if (showsGuide && session.phase == Phase.DRAWING) drawGuide(canvas, animate = points.isEmpty())
        if (points.isEmpty()) return
        pathOwner = null
        tracePath(points)
        drawInk(canvas, 0f)
        drawPencil(canvas, points.last(), finger)
    }

    private fun tracePath(points: List<Vec>) {
        linePath.rewind()
        linePath.moveTo(points[0].x, points[0].y)
        if (points.size == 1) linePath.lineTo(points[0].x + 0.001f, points[0].y)
        for (i in 1 until points.size) linePath.lineTo(points[i].x, points[i].y)
    }

    private fun drawInk(canvas: Canvas, flash: Float) {
        val thickness = session.config.lineThickness
        if (flash > 0.02f) canvas.drawPath(linePath, brush.stroke(withAlpha(Palette.star, 0.6f * flash), thickness * (1.5f + 2 * flash)))
        canvas.drawPath(linePath, brush.stroke(Palette.ink, thickness * 1.15f))
        canvas.drawPath(linePath, brush.stroke(mix(Palette.line, -1, flash * 0.7f), thickness * 0.62f))
        canvas.drawPath(linePath, brush.stroke(Palette.lineLight, thickness * 0.17f))
    }

    /** The pencil sits at the tip. When the tip is stuck a dotted line leads on to the finger. */
    private fun drawPencil(canvas: Canvas, tip: Vec, finger: Vec?) {
        val state = session.tipState
        val stuck = state != TipState.FREE
        if (stuck && finger != null) {
            val length = hypot(finger.x - tip.x, finger.y - tip.y)
            var d = 0.35f
            while (d < length) {
                val t = d / length
                canvas.drawCircle(tip.x + (finger.x - tip.x) * t, tip.y + (finger.y - tip.y) * t, 0.05f, brush.fill(withAlpha(Palette.hurt, 0.7f)))
                d += 0.28f
            }
        }
        val pulse = 0.5f + 0.5f * sin(time * 12)
        canvas.drawCircle(tip.x, tip.y, 0.3f + 0.08f * pulse, brush.fill(withAlpha(if (stuck) Palette.hurt else Palette.star, 0.35f)))
        canvas.layer {
            translate(tip.x, tip.y)
            rotate(35 + if (stuck) sin(time * 40) * 4 else 0f)
            val body = if (state == TipState.OUT_OF_INK) 0xFFB8B0C0.toInt() else Palette.line
            drawRoundRect(-0.17f, -1.5f, 0.17f, -0.32f, 0.08f, 0.08f, brush.fill(Palette.ink))
            drawRect(-0.11f, -1.24f, 0.11f, -0.34f, brush.fill(body))
            drawRect(-0.11f, -1.24f, -0.03f, -0.34f, brush.fill(0x4DFFFFFF))
            drawRoundRect(-0.11f, -1.44f, 0.11f, -1.24f, 0.06f, 0.06f, brush.fill(Palette.tongue))
            brush.path.rewind()
            brush.path.moveTo(-0.17f, -0.36f)
            brush.path.lineTo(0f, 0.02f)
            brush.path.lineTo(0.17f, -0.36f)
            brush.path.close()
            drawPath(brush.path, brush.fill(Palette.ink))
            brush.path.rewind()
            brush.path.moveTo(-0.1f, -0.34f)
            brush.path.lineTo(0f, -0.12f)
            brush.path.lineTo(0.1f, -0.34f)
            brush.path.close()
            drawPath(brush.path, brush.fill(Palette.cream))
        }
        if (state == TipState.BLOCKED) {
            val r = 0.13f
            canvas.drawCircle(tip.x, tip.y, r * 1.9f, brush.fill(Palette.hurt))
            val cross = brush.stroke(-1, 0.07f)
            canvas.drawLine(tip.x - r, tip.y - r, tip.x + r, tip.y + r, cross)
            canvas.drawLine(tip.x - r, tip.y + r, tip.x + r, tip.y - r, cross)
        }
    }

    /** A dashed line to trace and, until drawing starts, a ghost paw that draws it over and over. */
    private fun drawGuide(canvas: Canvas, animate: Boolean) {
        val thickness = session.config.lineThickness
        // Appears with a flash, so that it is clear what the hint bought.
        val flash = exp(-3 * guideSince)
        canvas.drawPath(guidePath, brush.stroke(withAlpha(-1, 0.55f + 0.4f * flash), thickness * (1.5f + flash)))
        val dashes = brush.stroke(withAlpha(Palette.line, 0.6f), thickness * 0.6f)
        dashes.pathEffect = guideDashes
        canvas.drawPath(guidePath, dashes)
        dashes.pathEffect = null
        if (!animate) return
        val demo = guide
        var total = 0f
        for (i in 1 until demo.size) total += demo[i - 1].distanceTo(demo[i])
        val cycle = time % DEMO_SECONDS / DEMO_SECONDS
        val reach = total * (cycle * 1.3f).coerceAtMost(1f)
        val alpha = if (cycle > 0.85f) (1 - cycle) / 0.15f else 1f
        linePath.rewind()
        linePath.moveTo(demo[0].x, demo[0].y)
        var walked = 0f
        var x = demo[0].x
        var y = demo[0].y
        for (i in 1 until demo.size) {
            val length = demo[i - 1].distanceTo(demo[i])
            val t = ((reach - walked) / length).coerceIn(0f, 1f)
            x = demo[i - 1].x + (demo[i].x - demo[i - 1].x) * t
            y = demo[i - 1].y + (demo[i].y - demo[i - 1].y) * t
            linePath.lineTo(x, y)
            walked += length
            if (walked >= reach) break
        }
        canvas.drawPath(linePath, brush.stroke(withAlpha(Palette.line, 0.5f * alpha), session.config.lineThickness))
        val paw = brush.fill(withAlpha(-1, 0.95f * alpha))
        canvas.drawCircle(x, y, 0.42f, brush.fill(withAlpha(Palette.ink, 0.35f * alpha)))
        brush.oval(canvas, x, y + 0.09f, 0.17f, 0.13f, paw)
        for (toe in 0 until 4) {
            val side = toe - 1.5f
            canvas.drawCircle(x + side * 0.115f, y - 0.1f - (if (toe in 1..2) 0.06f else 0f), 0.055f, paw)
        }
    }

    // endregion

    private fun drawHealth(canvas: Canvas, puppy: Puppy, radius: Float) {
        if (puppy.health == puppy.maxHealth || session.phase == Phase.WON) return
        val beat = 1 + 0.4f * exp(-6 * puppy.sinceHurt)
        val left = puppy.body.x - HEART_GAP * (puppy.maxHealth - 1) / 2
        for (i in 0 until puppy.maxHealth) {
            val x = left + i * HEART_GAP
            val y = puppy.body.y - radius * 2 - 0.25f
            drawHeart(canvas, x, y, 0.19f * beat, Palette.ink)
            drawHeart(canvas, x, y, 0.13f * beat, if (i < puppy.health) Palette.hurt else 0xFF8C829A.toInt())
        }
    }

    private fun drawHeart(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        val path = brush.path
        path.rewind()
        path.moveTo(x, y + size)
        path.cubicTo(x - size * 2, y - size * 0.3f, x - size * 0.8f, y - size * 1.6f, x, y - size * 0.4f)
        path.cubicTo(x + size * 0.8f, y - size * 1.6f, x + size * 2, y - size * 0.3f, x, y + size)
        canvas.drawPath(path, brush.fill(color))
    }

    private companion object {
        const val FLAKES = 28
        const val SCARE_DISTANCE = 3.6f
        const val DEMO_SECONDS = 2.8f
        const val HEART_GAP = 0.42f
        const val CRATE = 0xFFD9A066.toInt()
        const val CRATE_DARK = 0xFFA86F3E.toInt()
        const val CRATE_LIGHT = 0xFFEFC08A.toInt()
    }
}
