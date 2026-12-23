package com.pawshield.core.game

import com.pawshield.core.geometry.Vec
import com.pawshield.core.physics.PhysicsBody
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** What a swarm knows about the level. Shared by all bees and refreshed a few times per second. */
class SwarmMap(beeRadius: Float) {
    /** Routes around everything, including the player's line. */
    internal val open = NavigationGrid(beeRadius)

    /** Routes around terrain only; leads bees up to the line so they can ram it. */
    internal val breach = NavigationGrid(beeRadius)

    internal fun waypoint(x: Float, y: Float): Vec? = open.nextWaypoint(x, y) ?: breach.nextWaypoint(x, y)
}

/**
 * Steers one bee: leave the hive, then chase the nearest puppy through any gap. When the puppy is
 * sealed in, the bee rams the shield, bounces off and charges again.
 */
internal class BeeBrain(private val config: GameConfig, private val random: Random) {
    private enum class State { LEAVE_HIVE, CHASE, RECOIL, FLEE }

    private var state = State.LEAVE_HIVE
    private var stateTime = LEAVE_SECONDS
    private var heading = random.nextFloat() * 2 * PI.toFloat()
    private var blockedTime = 0f
    private var stingCooldown = 0f
    private val wobblePhase = random.nextFloat() * 10
    private var age = 0f

    val canSting get() = stingCooldown <= 0f && state != State.FLEE

    fun onSting(body: PhysicsBody, victim: PhysicsBody) {
        stingCooldown = config.stingCooldown
        recoilFrom(body, Vec(victim.x, victim.y))
    }

    fun flee() {
        state = State.FLEE
        heading = -(PI.toFloat() / 2) + (random.nextFloat() - 0.5f) * 1.6f
    }

    fun update(body: PhysicsBody, seconds: Float, map: SwarmMap, puppies: List<Puppy>) {
        age += seconds
        stingCooldown -= seconds
        stateTime -= seconds
        if ((state == State.LEAVE_HIVE || state == State.RECOIL) && stateTime <= 0) {
            state = State.CHASE
            blockedTime = 0f
        }
        if (state == State.CHASE) chase(body, seconds, map, puppies) else fly(body, cos(heading), sin(heading))
    }

    private fun chase(body: PhysicsBody, seconds: Float, map: SwarmMap, puppies: List<Puppy>) {
        val prey = puppies.minBy { hypot(it.body.x - body.x, it.body.y - body.y) }.body
        val distanceToPrey = hypot(prey.x - body.x, prey.y - body.y)
        val waypoint = map.waypoint(body.x, body.y)
        val target = if (waypoint == null || distanceToPrey < CLOSE_RANGE) Vec(prey.x, prey.y) else waypoint

        val dx = target.x - body.x
        val dy = target.y - body.y
        val distance = hypot(dx, dy).coerceAtLeast(0.01f)
        val wobble = sin((age + wobblePhase) * WOBBLE_RATE) * WOBBLE_AMOUNT
        fly(body, dx / distance - dy / distance * wobble, dy / distance + dx / distance * wobble)

        val speed = hypot(body.velocityX, body.velocityY)
        blockedTime = if (speed < config.beeSpeed * 0.25f) blockedTime + seconds else 0f
        if (blockedTime > RAM_SECONDS) recoilFrom(body, target)
    }

    private fun recoilFrom(body: PhysicsBody, point: Vec) {
        val dx = body.x - point.x
        val dy = body.y - point.y
        heading = atan2(dy, dx) + (random.nextFloat() - 0.5f) * 2f
        state = State.RECOIL
        stateTime = RECOIL_SECONDS * (0.7f + 0.6f * random.nextFloat())
    }

    /** Accelerates towards full speed in the given direction, limited by the bee's strength. */
    private fun fly(body: PhysicsBody, directionX: Float, directionY: Float) {
        var ax = (directionX * config.beeSpeed - body.velocityX) * RESPONSIVENESS
        var ay = (directionY * config.beeSpeed - body.velocityY) * RESPONSIVENESS
        val magnitude = hypot(ax, ay)
        if (magnitude > config.beeAcceleration) {
            ax *= config.beeAcceleration / magnitude
            ay *= config.beeAcceleration / magnitude
        }
        body.applyForce(ax * body.mass, ay * body.mass)
    }

    private companion object {
        const val LEAVE_SECONDS = 0.35f
        const val RAM_SECONDS = 0.5f
        const val RECOIL_SECONDS = 0.35f
        const val RESPONSIVENESS = 8f
        const val WOBBLE_RATE = 9f
        const val WOBBLE_AMOUNT = 0.35f
        const val CLOSE_RANGE = 0.9f
    }
}
