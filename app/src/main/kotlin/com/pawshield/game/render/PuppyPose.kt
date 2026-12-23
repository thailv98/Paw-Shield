package com.pawshield.game.render

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

enum class Mood { CALM, CURIOUS, SCARED, HURT, HAPPY, VICTORY, SAD }

/** Everything about the puppy that moves. Lengths are in puppy radii. */
class PuppyPose {
    /** 0 closed, 1 normal, above that wide open. */
    var eyes = 1f
    /** Closed eyes curve up when happy (1) and down when hurt (-1). */
    var eyeCurve = 0f
    /** -1 sad mouth .. 1 big smile. */
    var smile = 0.5f
    var mouthOpen = 0f
    var tongue = 0f
    /** 0 none .. 1 very worried. */
    var worry = 0f
    /** -1 ears flat .. 1 ears up. */
    var ears = 0f
    var blush = 0.6f
    var tears = 0f
    /** Red flash after a sting, 0..1. */
    var flash = 0f
    var lookX = 0f
    var lookY = 0f
    /** Height above the ground. */
    var hop = 0f
    /** Positive is flat and wide. */
    var squash = 0f
    var sway = 0f
    var tilt = 0f
    var tail = 0f
}

/** Moves a [pose] smoothly from one mood to the next and adds the little motions of being alive. */
class PuppyAnimator(private val phase: Float = 0f) {
    val pose = PuppyPose()

    private var time = phase
    private var tailPhase = 0f
    private var hurtTime = 0f
    private var landing = 0f
    private var lastHop = 0f

    /** Starts the short hurt reaction. */
    fun hurt() {
        hurtTime = HURT_SECONDS
    }

    /** Compresses the puppy as if it just landed. */
    fun squash(strength: Float) {
        landing = maxOf(landing, strength)
    }

    /** [lookX] and [lookY] point at what the puppy watches, each -1..1. */
    fun update(seconds: Float, wanted: Mood, lookX: Float = 0f, lookY: Float = 0f) {
        time += seconds
        hurtTime = (hurtTime - seconds).coerceAtLeast(0f)
        landing *= exp(-9 * seconds)
        val mood = if (hurtTime > 0) Mood.HURT else wanted
        val ease = 1 - exp(-11 * seconds)
        fun ease(from: Float, to: Float) = from + (to - from) * ease

        val p = pose
        p.eyes = ease(p.eyes, eyesFor(mood))
        p.eyeCurve = ease(p.eyeCurve, if (mood == Mood.VICTORY || mood == Mood.HAPPY) 1f else if (mood == Mood.HURT) -1f else 0f)
        p.smile = ease(p.smile, smileFor(mood))
        p.mouthOpen = ease(p.mouthOpen, mouthFor(mood))
        p.tongue = ease(p.tongue, if (mood == Mood.VICTORY || mood == Mood.HAPPY) 1f else 0f)
        p.worry = ease(p.worry, if (mood == Mood.SCARED || mood == Mood.SAD) 1f else if (mood == Mood.HURT) 0.8f else 0f)
        p.ears = ease(p.ears, earsFor(mood))
        p.blush = ease(p.blush, if (mood == Mood.VICTORY || mood == Mood.HAPPY) 1f else 0.5f)
        p.tears = ease(p.tears, if (mood == Mood.SAD) 1f else 0f)
        p.flash = hurtTime / HURT_SECONDS
        p.lookX = ease(p.lookX, lookX.coerceIn(-1f, 1f))
        p.lookY = ease(p.lookY, lookY.coerceIn(-1f, 1f))

        tailPhase += seconds * when (mood) {
            Mood.VICTORY, Mood.HAPPY -> 20f
            Mood.SCARED, Mood.SAD -> 1.5f
            else -> 7f
        }
        p.tail = sin(tailPhase) * if (mood == Mood.SCARED || mood == Mood.SAD) 0.25f else 1f

        val jump = if (mood == Mood.VICTORY) abs(sin(time * 6.5f)) else 0f
        if (lastHop > 0.2f && jump <= 0.2f) landing = maxOf(landing, 0.6f)
        lastHop = jump
        p.hop = jump * 0.75f
        p.squash = landing * 0.22f + sin(time * 2.6f) * 0.018f - p.hop * 0.08f
        p.sway = when (mood) {
            Mood.SCARED -> sin(time * 44) * 0.018f
            Mood.HURT -> sin(time * 62) * 0.09f * p.flash
            else -> 0f
        }
        p.tilt = when (mood) {
            Mood.VICTORY -> sin(time * 6.5f) * 7f
            Mood.CURIOUS -> ease(p.tilt, p.lookX * 9f)
            Mood.HURT -> sin(time * 30) * 8f * p.flash
            else -> ease(p.tilt, sin(time * 0.9f) * 2f)
        }
    }

    private fun eyesFor(mood: Mood) = when (mood) {
        Mood.VICTORY, Mood.HAPPY, Mood.HURT -> 0f
        Mood.SCARED -> 1.28f
        Mood.SAD -> 0.85f
        // A blink every few seconds, now and then a double one.
        else -> if (time % 3.7f < 0.11f || time % 7.4f in 0.22f..0.33f) 0f else 1f
    }

    private fun smileFor(mood: Mood) = when (mood) {
        Mood.VICTORY, Mood.HAPPY -> 1f
        Mood.CALM -> 0.6f
        Mood.CURIOUS -> 0.4f
        else -> -1f
    }

    private fun mouthFor(mood: Mood) = when (mood) {
        Mood.VICTORY -> 1f
        Mood.HAPPY -> 0.8f
        Mood.HURT -> 0.9f
        Mood.SCARED -> 0.35f + 0.1f * sin(time * 25)
        else -> 0f
    }

    private fun earsFor(mood: Mood) = when (mood) {
        Mood.VICTORY -> 0.6f + 0.4f * sin(time * 13)
        Mood.HAPPY -> 0.6f
        Mood.CURIOUS -> 0.9f
        Mood.CALM -> 0.15f + 0.1f * sin(time * 1.7f)
        else -> -1f
    }

    companion object {
        private const val HURT_SECONDS = 0.55f

        /** Spreads several puppies over the breathing cycle. */
        fun forIndex(index: Int) = PuppyAnimator(index * PI.toFloat() * 0.7f)
    }
}
