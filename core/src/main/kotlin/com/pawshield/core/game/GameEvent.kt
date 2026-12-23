package com.pawshield.core.game

/**
 * Something that just happened at ([x], [y]). Events never influence the game; they exist so that
 * effects, sound and vibration can react to it without the rules knowing about them.
 */
sealed interface GameEvent {
    val x: Float
    val y: Float

    /** The player let go and the line became solid. */
    data class LineReleased(override val x: Float, override val y: Float) : GameEvent

    /** Something other than a bee hit something. [strength] runs from 0 (a touch) to 1 (a crash). */
    data class Impact(override val x: Float, override val y: Float, val strength: Float) : GameEvent

    /** A bee rammed the line. */
    data class BeeBump(override val x: Float, override val y: Float) : GameEvent

    data class BeeReleased(override val x: Float, override val y: Float) : GameEvent

    data class PuppyStung(override val x: Float, override val y: Float) : GameEvent

    /** Something fell into water or lava. */
    data class Splash(override val x: Float, override val y: Float) : GameEvent

    /** A bee gave up after the level was won. */
    data class BeeDefeated(override val x: Float, override val y: Float) : GameEvent

    data class Won(override val x: Float, override val y: Float) : GameEvent

    data class Lost(override val x: Float, override val y: Float, val reason: LossReason) : GameEvent
}
