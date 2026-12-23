package com.pawshield.core.game

import com.pawshield.core.geometry.Vec
import com.pawshield.core.physics.PhysicsBody

class Puppy internal constructor(val body: PhysicsBody, val maxHealth: Int) {
    var health = maxHealth
        internal set

    /** Seconds since the last sting; large when never stung. */
    var sinceHurt = Float.MAX_VALUE
        internal set
}

class Bee internal constructor(val body: PhysicsBody, internal val brain: BeeBrain)

/** The finished line. [points] are relative to the body's origin. */
class ShieldLine internal constructor(val body: PhysicsBody, val points: List<Vec>)
