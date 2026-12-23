package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.Shader
import com.pawshield.core.geometry.Box
import com.pawshield.core.geometry.Circle
import com.pawshield.core.geometry.PlacedShape
import com.pawshield.core.level.HazardDef
import com.pawshield.core.level.HazardKind
import com.pawshield.core.level.Level
import com.pawshield.core.level.Scenery
import kotlin.math.floor
import kotlin.math.max
import kotlin.random.Random

/**
 * Paints a level's solids as one piece of land: soil with stones, a surface of grass, sand or snow
 * that drips over the edges, and little things growing on top. Slow, so meant for a bitmap.
 */
class TerrainPainter(private val brush: Brush) {
    /** Draws in world units. */
    fun draw(canvas: Canvas, level: Level, theme: GameTheme) {
        val solids = level.solids.map { it.placed }
        level.hazards.filter { it.kind == HazardKind.SPIKES }.forEach { drawSpikes(canvas, it, theme) }
        if (solids.isEmpty()) return
        val land = outlineOf(solids)
        val surface = findSurface(solids)
        val random = Random(level.name.hashCode())

        canvas.layer {
            translate(0f, 0.14f)
            drawPath(land, brush.stroke(0x1F3B2F4A, 0.24f))
        }
        surface.forEach { (x, y) -> drawGrowth(canvas, x, y, theme, random) }
        canvas.drawPath(land, brush.stroke(Palette.ink, OUTLINE * 2))
        canvas.layer {
            clipPath(land)
            drawSoil(this, theme, random)
            drawEdges(this, land, theme)
            drawSurface(this, land, surface, theme, random)
        }
    }

    private fun outlineOf(solids: List<PlacedShape>): Path {
        val land = Path()
        for (solid in solids) {
            val piece = Path()
            when (val shape = solid.shape) {
                is Box -> piece.addRoundRect(
                    -shape.width / 2, -shape.height / 2, shape.width / 2, shape.height / 2, 0.06f, 0.06f, Path.Direction.CW,
                )
                is Circle -> piece.addCircle(0f, 0f, shape.radius, Path.Direction.CW)
            }
            piece.transform(
                Matrix().apply {
                    setRotate(Math.toDegrees(solid.angle.toDouble()).toFloat())
                    postTranslate(solid.x, solid.y)
                },
            )
            land.op(piece, Path.Op.UNION)
        }
        return land
    }

    /** Points where open air meets land below it, found by looking down in narrow columns. */
    private fun findSurface(solids: List<PlacedShape>): List<Pair<Float, Float>> = buildList {
        var x = -MARGIN
        while (x <= Level.WIDTH + MARGIN) {
            var wasInside = true
            var y = -1f
            while (y < Level.HEIGHT) {
                val inside = solids.any { it.distanceTo(x, y) == 0f }
                if (inside && !wasInside) add(x to y)
                wasInside = inside
                y += 0.05f
            }
            x += COLUMN
        }
    }

    private fun drawSoil(canvas: Canvas, theme: GameTheme, random: Random) {
        val soil = LinearGradient(
            0f, 5f, 0f, Level.HEIGHT + 3, lighter(theme.terrain, 0.14f), darker(theme.terrain, 0.24f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(-MARGIN, -5f, Level.WIDTH + MARGIN, Level.HEIGHT + 12, brush.shaded(soil))
        repeat(110) { i ->
            val x = -MARGIN + random.nextFloat() * (Level.WIDTH + 2 * MARGIN)
            val y = 5 + random.nextFloat() * (Level.HEIGHT - 1)
            val size = 0.05f + random.nextFloat() * 0.13f
            val color = if (i % 3 == 0) withAlpha(lighter(theme.terrain, 0.45f), 0.55f) else withAlpha(darker(theme.terrain, 0.45f), 0.32f)
            brush.oval(canvas, x, y, size * 1.4f, size, brush.fill(color))
            if (i % 3 != 0) brush.oval(canvas, x - size * 0.3f, y - size * 0.35f, size * 0.6f, size * 0.3f, brush.fill(0x33FFFFFF))
        }
    }

    /** Light from above left, shade below. */
    private fun drawEdges(canvas: Canvas, land: Path, theme: GameTheme) {
        val shade = Path(land).apply { op(shifted(land, 0f, -0.16f), Path.Op.DIFFERENCE) }
        canvas.drawPath(shade, brush.fill(withAlpha(darker(theme.terrain, 0.6f), 0.45f)))
    }

    private fun drawSurface(
        canvas: Canvas, land: Path, surface: List<Pair<Float, Float>>, theme: GameTheme, random: Random,
    ) {
        val shade = darker(theme.surface, 0.22f)
        for ((x, y) in surface) {
            brush.oval(canvas, x, y + 0.12f, COLUMN * 0.75f, 0.24f + random.nextFloat() * 0.14f, brush.fill(shade))
        }
        val cover = Path(land).apply { op(shifted(land, 0f, 0.2f), Path.Op.DIFFERENCE) }
        canvas.drawPath(cover, brush.fill(theme.surface))
        for ((x, y) in surface) {
            brush.oval(canvas, x, y + 0.1f, COLUMN * 0.62f, 0.17f + random.nextFloat() * 0.1f, brush.fill(theme.surface))
        }
        val light = Path(land).apply { op(shifted(land, 0f, 0.07f), Path.Op.DIFFERENCE) }
        canvas.drawPath(light, brush.fill(lighter(theme.surface, 0.45f)))
    }

    private fun shifted(path: Path, dx: Float, dy: Float) = Path(path).apply { offset(dx, dy) }

    /** Decoration stays low, so that nobody mistakes it for something solid. */
    private fun drawGrowth(canvas: Canvas, x: Float, y: Float, theme: GameTheme, random: Random) {
        val chance = random.nextFloat()
        val dx = x + random.nextFloat() * COLUMN
        val dark = darker(theme.surface, 0.18f)
        when (theme.scenery) {
            Scenery.MEADOW, Scenery.LAKE -> {
                if (chance < 0.55f) {
                    for (blade in -1..1) {
                        canvas.drawLine(dx, y + 0.08f, dx + blade * 0.08f, y - 0.1f - random.nextFloat() * 0.1f, brush.stroke(dark, 0.05f))
                    }
                } else if (chance > 0.9f) {
                    canvas.drawLine(dx, y + 0.05f, dx, y - 0.2f, brush.stroke(dark, 0.04f))
                    val petals = Palette.confetti[random.nextInt(Palette.confetti.size)]
                    for (p in 0 until 4) {
                        canvas.drawCircle(dx + PETALS[p * 2] * 0.05f, y - 0.24f + PETALS[p * 2 + 1] * 0.05f, 0.05f, brush.fill(lighter(petals, 0.35f)))
                    }
                    canvas.drawCircle(dx, y - 0.24f, 0.035f, brush.fill(Palette.star))
                }
            }
            Scenery.CANYON, Scenery.VOLCANO -> if (chance < 0.22f) {
                val r = 0.06f + random.nextFloat() * 0.08f
                brush.outlined(canvas, dx, y - r * 0.3f, r * 1.3f, r, 0.025f, brush.fill(lighter(theme.terrain, 0.15f)))
            }
            Scenery.PEAKS -> if (chance < 0.3f) {
                brush.oval(canvas, dx, y + 0.02f, 0.2f + random.nextFloat() * 0.15f, 0.1f, brush.fill(theme.surface))
            }
        }
    }

    /** Crystals with a light and a dark side. */
    private fun drawSpikes(canvas: Canvas, hazard: HazardDef, theme: GameTheme) {
        val count = max(1, floor(hazard.w / 0.42f).toInt())
        val width = hazard.w / count
        val left = hazard.x - hazard.w / 2
        val bottom = hazard.y + hazard.h / 2 + 0.05f
        val top = hazard.y - hazard.h / 2
        val color = mix(0xFF9A86C8.toInt(), theme.terrain, 0.12f)
        val path = brush.path
        for (i in 0 until count) {
            val x = left + i * width
            val tip = top + if (i % 2 == 0) 0f else 0.1f
            path.rewind()
            path.moveTo(x, bottom)
            path.lineTo(x + width / 2, tip)
            path.lineTo(x + width, bottom)
            path.close()
            canvas.drawPath(path, brush.stroke(Palette.ink, OUTLINE * 2))
            canvas.drawPath(path, brush.fill(lighter(color, 0.35f)))
            path.rewind()
            path.moveTo(x + width / 2, tip)
            path.lineTo(x + width, bottom)
            path.lineTo(x + width * 0.55f, bottom)
            path.close()
            canvas.drawPath(path, brush.fill(darker(color, 0.1f)))
        }
    }

    private companion object {
        const val OUTLINE = 0.06f
        const val COLUMN = 0.26f
        /** How far the land is decorated beyond the playing field, for wide screens. */
        const val MARGIN = 5f
        val PETALS = floatArrayOf(-1f, 0f, 1f, 0f, 0f, -1f, 0f, 1f)
    }
}
