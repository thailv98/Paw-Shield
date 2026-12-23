package com.pawshield.game.play

import com.pawshield.core.game.GameEvent
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.Phase
import com.pawshield.core.game.TipState
import com.pawshield.game.audio.Feedback
import com.pawshield.game.audio.Sound
import com.pawshield.game.render.Effects
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.random.Random

/** What a level sounds and feels like. */
class PlayFeedback(private val feedback: Feedback, private val effects: Effects) {
    private val audio = feedback.audio
    private val haptics = feedback.haptics
    private var lastInk = 1f
    private var drawing = 0f
    private var tip = TipState.FREE
    private var seconds = 0

    /** Call when a level starts. */
    fun reset() {
        lastInk = 1f
        drawing = 0f
        tip = TipState.FREE
        seconds = 0
        audio.stopLoops()
    }

    fun on(event: GameEvent) {
        when (event) {
            is GameEvent.LineReleased -> {
                audio.play(Sound.RELEASE)
                haptics.thud(0.3f)
            }
            is GameEvent.Impact -> {
                audio.play(Sound.IMPACT, 0.25f + 0.75f * event.strength, 1.15f - 0.3f * event.strength)
                if (event.strength > 0.25f) haptics.thud(event.strength)
            }
            is GameEvent.BeeBump -> audio.play(Sound.BUMP, 0.4f, vary())
            is GameEvent.BeeReleased -> audio.play(Sound.POP, 0.25f, 0.8f * vary())
            is GameEvent.PuppyStung -> {
                audio.play(Sound.STING)
                audio.play(Sound.YELP, 0.9f, vary())
                haptics.sting()
            }
            is GameEvent.Splash -> audio.play(Sound.SPLASH, 0.8f, vary())
            is GameEvent.BeeDefeated -> audio.play(Sound.POP, 0.6f, 1.1f * vary())
            is GameEvent.Won -> {
                audio.music(null)
                audio.play(Sound.WIN)
                audio.play(Sound.BARK, 0.8f)
                haptics.success()
            }
            is GameEvent.Lost -> {
                audio.music(null)
                audio.play(Sound.LOSE)
                haptics.failure()
            }
        }
    }

    /** Call every frame, for what lasts longer than a moment. */
    fun onFrame(session: GameSession, elapsed: Float) {
        val points = session.strokePoints
        val drawn = if (points.isEmpty()) 0f else lastInk - session.inkLeft
        lastInk = session.inkLeft
        if (drawn > 0) {
            drawing = 1f
            points.last().let { effects.pencil(it.x, it.y) }
        } else {
            drawing *= exp(-14 * elapsed)
        }
        audio.loop(Sound.DRAW, if (points.isEmpty()) 0f else 0.5f * drawing)

        val swarm = if (session.isPaused || session.phase == Phase.DRAWING) 0 else session.bees.size
        audio.loop(Sound.BUZZ, 0.45f * (swarm / 8f).coerceAtMost(1f))

        if (tip != session.tipState) {
            tip = session.tipState
            if (tip == TipState.OUT_OF_INK) feedback.denied() else if (tip == TipState.BLOCKED) haptics.tap()
        }

        val left = ceil(session.secondsLeft).toInt()
        if (left != seconds) {
            seconds = left
            if (session.phase == Phase.SURVIVING && left in 1..3) audio.play(Sound.TICK, 0.7f, 1.3f - 0.1f * left)
        }
    }

    private fun vary() = 0.92f + 0.16f * Random.nextFloat()
}
