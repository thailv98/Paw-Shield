package com.pawshield.game.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * Draws Biscuit, the hero: a round puppy with one patched eye, one perky ear, one floppy ear and a
 * red scarf. All coordinates are in puppy radii, with the feet at y = 1.
 */
class PuppyPainter(private val brush: Brush) {
    private val fur = glow(-0.2f, -0.6f, 1.25f, Palette.furLight, Palette.fur, Palette.furShade)
    private val bodyFur = glow(-0.1f, 0.35f, 0.8f, Palette.furLight, Palette.fur, Palette.furShade)
    private val patch = glow(-0.7f, -0.6f, 0.8f, mix(Palette.patch, Palette.fur, 0.3f), Palette.patch, Palette.patchShade)
    private val patchRight = glow(0.6f, -0.8f, 0.8f, mix(Palette.patch, Palette.fur, 0.3f), Palette.patch, Palette.patchShade)
    private val scarf = LinearGradient(
        0f, 0.3f, 0f, 0.8f, Palette.scarf, Palette.scarfShade, Shader.TileMode.CLAMP,
    )

    private fun glow(x: Float, y: Float, r: Float, inner: Int, middle: Int, outer: Int) =
        RadialGradient(x, y, r, intArrayOf(inner, middle, outer), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)

    /** ([x], [y]) is the centre of the puppy's body circle with the given [radius]. */
    fun draw(canvas: Canvas, x: Float, y: Float, radius: Float, pose: PuppyPose, time: Float) = canvas.layer {
        translate(x, y + radius)
        scale(radius, radius)
        // The shadow stays on the ground and shrinks as the puppy jumps.
        val shadow = 1 - pose.hop * 0.4f
        brush.oval(this, 0f, 0f, 0.78f * shadow, 0.1f * shadow, brush.fill(SHADOW))

        translate(pose.sway, -pose.hop)
        scale(1 + pose.squash, 1 - pose.squash)
        rotate(pose.tilt * 0.35f)
        translate(0f, -1f)
        drawTail(this, pose)
        drawBody(this)
        layer {
            rotate(pose.tilt, 0f, 0.35f)
            translate(pose.lookX * 0.04f, pose.lookY * 0.03f)
            drawHead(this, pose, time)
        }
    }

    private fun drawTail(canvas: Canvas, pose: PuppyPose) = canvas.layer {
        rotate(pose.tail * 24, 0.42f, 0.72f)
        val path = brush.path
        path.rewind()
        path.moveTo(0.42f, 0.74f)
        path.cubicTo(0.78f, 0.78f, 0.95f, 0.5f, 0.82f, 0.24f)
        drawPath(path, brush.stroke(Palette.ink, 0.3f))
        drawPath(path, brush.stroke(Palette.fur, 0.19f))
        drawCircle(0.82f, 0.24f, 0.095f, brush.fill(Palette.cream))
    }

    private fun drawBody(canvas: Canvas) {
        brush.outlined(canvas, 0f, 0.55f, 0.54f, 0.42f, LINE, brush.shaded(bodyFur))
        brush.oval(canvas, 0f, 0.66f, 0.3f, 0.28f, brush.fill(Palette.cream))
        for (side in SIDES) {
            brush.outlined(canvas, side * 0.3f, 0.87f, 0.2f, 0.12f, LINE, brush.fill(Palette.cream))
            canvas.drawLine(side * 0.25f, 0.85f, side * 0.25f, 0.93f, brush.stroke(Palette.furShade, 0.03f))
            canvas.drawLine(side * 0.35f, 0.85f, side * 0.35f, 0.93f, brush.stroke(Palette.furShade, 0.03f))
        }
        // The scarf: a band and a corner hanging down in front.
        val path = brush.path
        path.rewind()
        path.moveTo(-0.5f, 0.3f)
        path.quadTo(0f, 0.52f, 0.5f, 0.3f)
        path.lineTo(0.44f, 0.46f)
        path.quadTo(0.24f, 0.56f, 0.1f, 0.78f)
        path.quadTo(0.05f, 0.84f, 0f, 0.78f)
        path.quadTo(-0.2f, 0.56f, -0.44f, 0.46f)
        path.close()
        canvas.drawPath(path, brush.stroke(Palette.ink, LINE * 2))
        canvas.drawPath(path, brush.shaded(scarf))
        canvas.drawCircle(0.04f, 0.61f, 0.05f, brush.fill(Palette.cream))
        for (toe in -1..1) canvas.drawCircle(0.04f + toe * 0.06f, 0.54f - (1 - toe * toe) * 0.02f, 0.024f, brush.fill(Palette.cream))
    }

    private fun drawHead(canvas: Canvas, pose: PuppyPose, time: Float) {
        drawEars(canvas, pose)
        brush.outlined(canvas, 0f, -0.2f, 0.8f, 0.66f, LINE, brush.shaded(fur))
        brush.oval(canvas, -0.35f, -0.27f, 0.3f, 0.31f, brush.shaded(patch))
        // Light on the forehead and a tuft of hair.
        brush.oval(canvas, 0.12f, -0.68f, 0.2f, 0.07f, brush.fill(HIGHLIGHT))
        val path = brush.path
        path.rewind()
        path.moveTo(-0.12f, -0.84f)
        path.quadTo(-0.06f, -1.02f, 0.02f, -0.94f)
        path.quadTo(0.1f, -1.06f, 0.14f, -0.84f)
        canvas.drawPath(path, brush.stroke(Palette.ink, LINE * 2))
        canvas.drawPath(path, brush.fill(Palette.fur))

        for (side in SIDES) {
            brush.oval(canvas, side * 0.56f, 0.04f, 0.13f, 0.08f, brush.fill(withAlpha(Palette.blush, 0.65f * pose.blush)))
        }
        drawMouth(canvas, pose)
        for (side in SIDES) drawEye(canvas, side, pose, time)
        if (pose.flash > 0) brush.oval(canvas, 0f, -0.2f, 0.8f, 0.66f, brush.fill(withAlpha(Palette.hurt, 0.5f * pose.flash)))
    }

    private fun drawEars(canvas: Canvas, pose: PuppyPose) {
        // The floppy one swings around its root.
        canvas.layer {
            rotate(18 - pose.ears * 22, -0.62f, -0.6f)
            brush.outlined(this, -0.8f, -0.2f, 0.2f, 0.46f, LINE, brush.shaded(patch))
        }
        // The perky one stands up when curious and folds back when afraid.
        canvas.layer {
            rotate(30 - pose.ears * 26, 0.5f, -0.6f)
            val path = brush.path
            path.rewind()
            path.moveTo(0.28f, -0.68f)
            path.quadTo(0.42f, -1.22f, 0.7f, -1.2f)
            path.quadTo(0.92f, -1.08f, 0.76f, -0.44f)
            path.close()
            drawPath(path, brush.stroke(Palette.ink, LINE * 2))
            drawPath(path, brush.shaded(patchRight))
            path.rewind()
            path.moveTo(0.46f, -0.76f)
            path.quadTo(0.54f, -1.04f, 0.68f, -1.04f)
            path.quadTo(0.76f, -0.94f, 0.68f, -0.62f)
            path.close()
            drawPath(path, brush.fill(INNER_EAR))
        }
    }

    private fun drawMouth(canvas: Canvas, pose: PuppyPose) {
        brush.oval(canvas, 0f, 0.13f, 0.36f, 0.25f, brush.fill(Palette.cream))
        val path = brush.path
        if (pose.mouthOpen > 0.08f) {
            val depth = 0.3f * pose.mouthOpen
            val width = if (pose.smile > 0) 0.19f else 0.13f
            path.rewind()
            if (pose.smile > 0) {
                path.moveTo(-width, 0.16f)
                path.quadTo(0f, 0.22f, width, 0.16f)
                path.cubicTo(width, 0.16f + depth, -width, 0.16f + depth, -width, 0.16f)
            } else {
                path.moveTo(-width, 0.2f + depth * 0.6f)
                path.cubicTo(-width, 0.13f, width, 0.13f, width, 0.2f + depth * 0.6f)
                path.quadTo(0f, 0.16f + depth * 0.7f, -width, 0.2f + depth * 0.6f)
            }
            path.close()
            canvas.drawPath(path, brush.stroke(Palette.ink, 0.07f))
            canvas.drawPath(path, brush.fill(MOUTH))
            if (pose.tongue > 0.1f) {
                brush.oval(canvas, 0f, 0.16f + depth * 0.6f, 0.1f, 0.09f * pose.tongue, brush.fill(Palette.tongue))
            }
        } else {
            val curve = 0.1f * pose.smile
            path.rewind()
            path.moveTo(-0.18f, 0.2f - curve * 0.4f)
            path.quadTo(-0.09f, 0.2f + curve, 0f, 0.17f)
            path.quadTo(0.09f, 0.2f + curve, 0.18f, 0.2f - curve * 0.4f)
            canvas.drawPath(path, brush.stroke(Palette.ink, 0.055f))
        }
        brush.oval(canvas, 0f, 0.02f, 0.135f, 0.095f, brush.fill(Palette.ink))
        brush.oval(canvas, -0.035f, -0.015f, 0.05f, 0.025f, brush.fill(HIGHLIGHT))
    }

    private fun drawEye(canvas: Canvas, side: Float, pose: PuppyPose, time: Float) {
        val x = side * 0.34f
        val y = -0.23f
        if (pose.eyes < 0.45f) {
            val curve = if (pose.eyeCurve == 0f) 0f else pose.eyeCurve * 0.13f
            val path = brush.path
            path.rewind()
            path.moveTo(x - 0.13f, y + curve * 0.5f)
            path.quadTo(x, y - curve * 1.5f, x + 0.13f, y + curve * 0.5f)
            canvas.drawPath(path, brush.stroke(Palette.ink, 0.075f))
        } else {
            val rx = 0.145f * (0.9f + 0.1f * pose.eyes)
            val ry = 0.175f * pose.eyes
            val lookX = pose.lookX * 0.045f
            val lookY = pose.lookY * 0.04f
            brush.oval(canvas, x, y, rx + 0.035f, ry + 0.035f, brush.fill(Palette.cream))
            brush.oval(canvas, x + lookX * 0.5f, y + lookY * 0.5f, rx, ry, brush.fill(Palette.ink))
            brush.oval(canvas, x + lookX, y + ry * 0.45f + lookY, rx * 0.62f, ry * 0.36f, brush.fill(IRIS))
            canvas.drawCircle(x - 0.045f + lookX, y - ry * 0.4f + lookY, 0.055f, brush.fill(WHITE))
            canvas.drawCircle(x + 0.055f + lookX, y + ry * 0.2f + lookY, 0.026f, brush.fill(WHITE))
        }
        if (pose.worry > 0.1f) {
            // Brows rise towards the middle.
            val lift = 0.1f * pose.worry
            canvas.drawLine(
                x + side * 0.12f, y - 0.24f, x - side * 0.1f, y - 0.24f - lift,
                brush.stroke(withAlpha(Palette.ink, pose.worry), 0.06f),
            )
        }
        if (pose.tears > 0.2f) {
            val fall = (time * 0.9f + (side + 1) * 0.25f) % 1f
            val size = 0.07f * pose.tears * (1 - fall * 0.4f)
            brush.oval(canvas, x + side * 0.08f, y + 0.2f + fall * 0.55f, size * 0.8f, size, brush.fill(Palette.tear))
        }
    }

    private companion object {
        /** Outline width. */
        const val LINE = 0.06f
        const val SHADOW = 0x333B2F4A
        const val HIGHLIGHT = 0x73FFFFFF
        const val WHITE = -1
        const val INNER_EAR = 0xFFFFB0A0.toInt()
        const val MOUTH = 0xFF8E2F45.toInt()
        const val IRIS = 0xFF7A5238.toInt()
        val SIDES = floatArrayOf(-1f, 1f)
    }
}
