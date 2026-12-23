package com.pawshield.core.physics

import com.pawshield.core.geometry.Box
import com.pawshield.core.geometry.Circle
import com.pawshield.core.geometry.PlacedShape
import org.jbox2d.callbacks.ContactImpulse
import org.jbox2d.callbacks.ContactListener
import org.jbox2d.collision.Manifold
import org.jbox2d.collision.WorldManifold
import org.jbox2d.collision.shapes.CircleShape
import org.jbox2d.collision.shapes.PolygonShape
import org.jbox2d.common.Vec2
import org.jbox2d.dynamics.Body
import org.jbox2d.dynamics.BodyDef
import org.jbox2d.dynamics.BodyType
import org.jbox2d.dynamics.FixtureDef
import org.jbox2d.dynamics.World
import org.jbox2d.dynamics.contacts.Contact
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Everything needed to create a body. [parts] are positioned relative to the body's origin. */
data class BodySpec(
    val x: Float,
    val y: Float,
    val angle: Float = 0f,
    val parts: List<PlacedShape>,
    val dynamic: Boolean = true,
    val density: Float = 1f,
    val friction: Float = 0.6f,
    val restitution: Float = 0f,
    val gravityScale: Float = 1f,
    val linearDamping: Float = 0f,
    val angularDamping: Float = 0f,
    val fixedRotation: Boolean = false,
    /** Continuous collision, for small fast bodies that must not tunnel through thin ones. */
    val bullet: Boolean = false,
    /** Sensors report touches but do not push anything. */
    val sensor: Boolean = false,
)

/** The only file that knows about the JBox2D engine; the rest of the game uses these wrappers. */
class PhysicsWorld(gravity: Float) {
    private val world = World(Vec2(0f, gravity)).apply { setContactListener(TouchReporter()) }

    /**
     * Called during [step] when two bodies start to touch, with the point and the speed at which they
     * met. Bodies must not be added or removed from here. For a sensor the point is the other body.
     */
    var onTouch: (a: PhysicsBody, b: PhysicsBody, x: Float, y: Float, speed: Float) -> Unit = { _, _, _, _, _ -> }

    fun add(spec: BodySpec): PhysicsBody {
        val body = world.createBody(
            BodyDef().apply {
                type = if (spec.dynamic) BodyType.DYNAMIC else BodyType.STATIC
                position.set(spec.x, spec.y)
                angle = spec.angle
                gravityScale = spec.gravityScale
                linearDamping = spec.linearDamping
                angularDamping = spec.angularDamping
                fixedRotation = spec.fixedRotation
                bullet = spec.bullet
            },
        )
        for (part in spec.parts) {
            body.createFixture(
                FixtureDef().apply {
                    shape = part.toEngineShape()
                    density = spec.density
                    friction = spec.friction
                    restitution = spec.restitution
                    isSensor = spec.sensor
                },
            )
        }
        return PhysicsBody(body, spec.parts, spec.sensor).also { body.userData = it }
    }

    fun remove(body: PhysicsBody) = world.destroyBody(body.body)

    fun step(seconds: Float) = world.step(seconds, VELOCITY_ITERATIONS, POSITION_ITERATIONS)

    private fun PlacedShape.toEngineShape() = when (val s = shape) {
        is Box -> PolygonShape().also { it.setAsBox(s.width / 2, s.height / 2, Vec2(x, y), angle) }
        is Circle -> CircleShape().also {
            it.m_radius = s.radius
            it.m_p.set(x, y)
        }
    }

    private inner class TouchReporter : ContactListener {
        private val manifold = WorldManifold()

        override fun beginContact(contact: Contact) {
            val bodyA = contact.fixtureA.body
            val bodyB = contact.fixtureB.body
            val a = bodyA.userData as? PhysicsBody ?: return
            val b = bodyB.userData as? PhysicsBody ?: return
            if (a.isSensor || b.isSensor) {
                val visitor = if (a.isSensor) b else a
                onTouch(a, b, visitor.x, visitor.y, abs(visitor.velocityY))
                return
            }
            contact.getWorldManifold(manifold)
            val point = manifold.points[0]
            val approach = bodyA.getLinearVelocityFromWorldPoint(point)
                .sub(bodyB.getLinearVelocityFromWorldPoint(point))
            onTouch(a, b, point.x, point.y, abs(Vec2.dot(approach, manifold.normal)))
        }

        override fun endContact(contact: Contact) = Unit
        override fun preSolve(contact: Contact, oldManifold: Manifold) = Unit
        override fun postSolve(contact: Contact, impulse: ContactImpulse) = Unit
    }

    private companion object {
        const val VELOCITY_ITERATIONS = 8
        const val POSITION_ITERATIONS = 4
    }
}

class PhysicsBody internal constructor(
    internal val body: Body,
    val parts: List<PlacedShape>,
    val isSensor: Boolean,
) {
    val x: Float get() = body.position.x
    val y: Float get() = body.position.y
    val angle: Float get() = body.angle
    val velocityX: Float get() = body.linearVelocity.x
    val velocityY: Float get() = body.linearVelocity.y
    val mass: Float get() = body.mass
    val isWeightless: Boolean get() = body.gravityScale == 0f

    fun setVelocity(vx: Float, vy: Float) {
        body.linearVelocity = Vec2(vx, vy)
    }

    fun applyForce(fx: Float, fy: Float) = body.applyForceToCenter(Vec2(fx, fy))

    fun isTouching(other: PhysicsBody): Boolean {
        var edge = body.contactList
        while (edge != null) {
            if (edge.other === other.body && edge.contact.isTouching) return true
            edge = edge.next
        }
        return false
    }

    /** The body's parts at their current position in the world. */
    fun placedParts(): List<PlacedShape> {
        val c = cos(angle)
        val s = sin(angle)
        return parts.map {
            PlacedShape(it.shape, x + it.x * c - it.y * s, y + it.x * s + it.y * c, angle + it.angle)
        }
    }
}
