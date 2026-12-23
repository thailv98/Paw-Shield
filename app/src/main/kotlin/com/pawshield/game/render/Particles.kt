package com.pawshield.game.render

import android.graphics.Canvas
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class ParticleShape { DOT, PUFF, STAR, SPARK, CONFETTI, RING }

/** A fixed pool of particles in plain arrays: no garbage, and never more work than the pool is big. */
class Particles(private val capacity: Int = 220) {
    private val shape = arrayOfNulls<ParticleShape>(capacity)
    private val x = FloatArray(capacity)
    private val y = FloatArray(capacity)
    private val vx = FloatArray(capacity)
    private val vy = FloatArray(capacity)
    private val gravity = FloatArray(capacity)
    private val drag = FloatArray(capacity)
    private val size = FloatArray(capacity)
    private val spin = FloatArray(capacity)
    private val age = FloatArray(capacity)
    private val life = FloatArray(capacity)
    private val color = IntArray(capacity)
    private var next = 0
    private val random = Random(1)

    /** Whether there is anything to draw. */
    var isActive = false
        private set

    fun add(
        shape: ParticleShape, x: Float, y: Float, vx: Float, vy: Float, size: Float, seconds: Float, color: Int,
        gravity: Float = 0f, drag: Float = 0f,
    ) {
        val i = next
        next = (next + 1) % capacity
        this.shape[i] = shape
        this.x[i] = x
        this.y[i] = y
        this.vx[i] = vx
        this.vy[i] = vy
        this.gravity[i] = gravity
        this.drag[i] = drag
        this.size[i] = size
        spin[i] = (random.nextFloat() - 0.5f) * 14
        age[i] = 0f
        life[i] = seconds
        this.color[i] = color
        isActive = true
    }

    /** Throws [count] particles from a point, towards [direction] radians give or take [spread]. */
    fun burst(
        shape: ParticleShape, count: Int, x: Float, y: Float, speed: Float, size: Float, seconds: Float, color: Int,
        gravity: Float = 0f, drag: Float = 2f, direction: Float = 0f, spread: Float = PI.toFloat(),
    ) = repeat(count) {
        val angle = direction + (random.nextFloat() * 2 - 1) * spread
        val v = speed * (0.4f + 0.6f * random.nextFloat())
        add(
            shape, x, y, cos(angle) * v, sin(angle) * v, size * (0.6f + 0.6f * random.nextFloat()),
            seconds * (0.6f + 0.6f * random.nextFloat()), color, gravity, drag,
        )
    }

    fun update(seconds: Float) {
        if (!isActive) return
        var alive = false
        for (i in 0 until capacity) {
            if (shape[i] == null) continue
            age[i] += seconds
            if (age[i] >= life[i]) {
                shape[i] = null
                continue
            }
            alive = true
            vy[i] += gravity[i] * seconds
            val keep = exp(-drag[i] * seconds)
            vx[i] *= keep
            vy[i] *= keep
            x[i] += vx[i] * seconds
            y[i] += vy[i] * seconds
        }
        isActive = alive
    }

    fun clear() {
        shape.fill(null)
        isActive = false
    }

    fun draw(canvas: Canvas, brush: Brush) {
        if (!isActive) return
        for (i in 0 until capacity) {
            val kind = shape[i] ?: continue
            val t = age[i] / life[i]
            val fade = withAlpha(color[i], (1 - t) * 1.6f * ((color[i] ushr 24) / 255f))
            when (kind) {
                ParticleShape.DOT -> canvas.drawCircle(x[i], y[i], size[i] * (1 - t * 0.6f), brush.fill(fade))
                ParticleShape.PUFF -> canvas.drawCircle(x[i], y[i], size[i] * (0.5f + t), brush.fill(fade))
                ParticleShape.RING ->
                    canvas.drawCircle(x[i], y[i], size[i] * (0.3f + t), brush.stroke(fade, size[i] * 0.2f * (1 - t)))
                ParticleShape.STAR -> {
                    brush.starPath(brush.path, x[i], y[i], size[i] * (1 - t * 0.5f), age[i] * spin[i] * 0.4f)
                    canvas.drawPath(brush.path, brush.fill(fade))
                }
                ParticleShape.SPARK -> canvas.drawLine(
                    x[i], y[i], x[i] - vx[i] * 0.05f, y[i] - vy[i] * 0.05f, brush.stroke(fade, size[i] * (1 - t)),
                )
                ParticleShape.CONFETTI -> canvas.layer {
                    translate(x[i], y[i])
                    rotate(age[i] * spin[i] * 40)
                    scale(1f, cos(age[i] * spin[i]))
                    drawRect(-size[i], -size[i] * 0.6f, size[i], size[i] * 0.6f, brush.fill(fade))
                }
            }
        }
    }
}
