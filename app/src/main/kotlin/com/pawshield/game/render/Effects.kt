package com.pawshield.game.render

import com.pawshield.core.game.GameEvent
import com.pawshield.core.level.Level
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Turns game events into particles, a shaking screen and flashes. */
class Effects {
    val particles = Particles()

    /** Keeps the picture still and free of flashes; particles stay, as they are not disorienting. */
    var reduceMotion = false

    var theme = GameTheme()

    var shakeX = 0f
        private set
    var shakeY = 0f
        private set

    /** Red veil after a sting, 0..1. */
    var hurtFlash = 0f
        private set

    /** Glow of the line right after it became solid, 0..1. */
    var lineFlash = 0f
        private set

    private var shake = 0f
    private var time = 0f
    private val random = Random(2)

    fun clear() {
        particles.clear()
        shake = 0f
        hurtFlash = 0f
        lineFlash = 0f
    }

    fun update(seconds: Float) {
        time += seconds
        particles.update(seconds)
        shake *= exp(-9 * seconds)
        hurtFlash *= exp(-5 * seconds)
        lineFlash *= exp(-6 * seconds)
        val amount = if (reduceMotion || shake < 0.004f) 0f else shake
        shakeX = sin(time * 71) * amount
        shakeY = sin(time * 57 + 1) * amount
    }

    fun on(event: GameEvent) {
        val x = event.x
        val y = event.y
        when (event) {
            is GameEvent.LineReleased -> {
                lineFlash = 1f
                particles.burst(ParticleShape.STAR, 7, x, y, 3f, 0.16f, 0.5f, Palette.star)
            }
            is GameEvent.Impact -> {
                val count = 3 + (event.strength * 9).toInt()
                val dust = withAlpha(lighter(theme.surface, 0.45f), 0.8f)
                particles.burst(ParticleShape.PUFF, count, x, y, 1.2f + 2 * event.strength, 0.14f + 0.1f * event.strength, 0.55f, dust, gravity = -0.6f, drag = 4f)
                shake += 0.02f + 0.09f * event.strength
            }
            is GameEvent.BeeBump -> particles.burst(ParticleShape.SPARK, 4, x, y, 3.4f, 0.07f, 0.25f, Palette.star)
            is GameEvent.BeeReleased -> particles.burst(ParticleShape.PUFF, 2, x, y, 0.8f, 0.14f, 0.4f, 0x99FFE9B0.toInt())
            is GameEvent.PuppyStung -> {
                hurtFlash = if (reduceMotion) 0f else 1f
                shake += 0.14f
                particles.add(ParticleShape.RING, x, y, 0f, 0f, 0.7f, 0.35f, Palette.hurt)
                particles.burst(ParticleShape.STAR, 6, x, y, 4f, 0.17f, 0.5f, Palette.hurt)
                particles.burst(ParticleShape.SPARK, 6, x, y, 5f, 0.08f, 0.3f, Palette.cream)
            }
            is GameEvent.Splash -> {
                particles.burst(ParticleShape.DOT, 16, x, y, 6f, 0.13f, 0.7f, lighter(theme.liquid, 0.35f), gravity = 14f, drag = 0.5f, direction = UP, spread = 0.7f)
                particles.add(ParticleShape.RING, x, y, 0f, 0f, 0.8f, 0.5f, lighter(theme.liquid, 0.6f))
                shake += 0.05f
            }
            is GameEvent.BeeDefeated -> {
                particles.burst(ParticleShape.PUFF, 4, x, y, 1.4f, 0.2f, 0.45f, 0xE6FFFFFF.toInt())
                particles.burst(ParticleShape.STAR, 4, x, y, 3f, 0.15f, 0.55f, Palette.star)
                particles.add(ParticleShape.RING, x, y, 0f, 0f, 0.5f, 0.3f, Palette.cream)
            }
            is GameEvent.Won -> confetti()
            is GameEvent.Lost -> {
                shake += 0.18f
                particles.burst(ParticleShape.PUFF, 8, x, y, 1.8f, 0.26f, 0.8f, withAlpha(Palette.ink, 0.35f), gravity = -1f)
            }
        }
    }

    private fun confetti() {
        for (i in 0 until 70) {
            val left = i % 2 == 0
            particles.add(
                ParticleShape.CONFETTI,
                if (left) -0.3f else Level.WIDTH + 0.3f,
                Level.HEIGHT * 0.62f,
                (if (left) 1 else -1) * (2 + random.nextFloat() * 9),
                -(6 + random.nextFloat() * 13),
                0.12f + random.nextFloat() * 0.07f,
                1.8f + random.nextFloat() * 1.2f,
                Palette.confetti[i % Palette.confetti.size],
                gravity = 9f,
                drag = 1.1f,
            )
        }
    }

    /** Crumbs behind the pencil. */
    fun pencil(x: Float, y: Float) =
        particles.burst(ParticleShape.DOT, 1, x, y, 0.8f, 0.06f, 0.4f, Palette.line, gravity = 3f)

    private companion object {
        const val UP = -PI.toFloat() / 2
    }
}
