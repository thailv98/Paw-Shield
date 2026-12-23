package com.pawshield.core.game

import com.pawshield.core.geometry.Box
import com.pawshield.core.geometry.Circle
import com.pawshield.core.geometry.PlacedShape
import com.pawshield.core.geometry.Vec
import com.pawshield.core.geometry.simplify
import com.pawshield.core.level.HiveDef
import com.pawshield.core.level.Level
import com.pawshield.core.physics.BodySpec
import com.pawshield.core.physics.PhysicsBody
import com.pawshield.core.physics.PhysicsWorld
import kotlin.math.atan2
import kotlin.math.min
import kotlin.random.Random

enum class Phase { DRAWING, SURVIVING, WON, LOST }

enum class LossReason { STUNG, HAZARD, FELL }

/**
 * One attempt at a level. The world is frozen while the player draws; letting go turns the line
 * into a physics body, releases the bees and starts the countdown. Restart by creating a new session.
 *
 * Not thread safe: call everything from one thread.
 */
class GameSession(
    val level: Level,
    config: GameConfig = GameConfig(),
    private val random: Random = Random.Default,
) {
    val config = config.copy(beeSpeed = config.beeSpeed * level.beeSpeed)
    private val world = PhysicsWorld(config.gravity)
    private val terrain = level.solids.map { it.placed }

    val puppies: List<Puppy> = level.puppies.map {
        val spec = BodySpec(
            x = it.x,
            y = it.y,
            parts = listOf(PlacedShape(Circle(config.puppyRadius), 0f, 0f)),
            density = config.puppyDensity,
            friction = 0.9f,
            fixedRotation = true,
        )
        Puppy(world.add(spec), config.puppyHealth)
    }

    val props: List<PhysicsBody> = level.props.map {
        val piece = it.placed
        world.add(BodySpec(piece.x, piece.y, piece.angle, listOf(PlacedShape(piece.shape, 0f, 0f)), density = it.density))
    }

    private val hazards: List<PhysicsBody> = level.hazards.map { addStatic(it.placed, sensor = true) }

    private val _bees = mutableListOf<Bee>()
    val bees: List<Bee> get() = _bees

    /** The line being drawn, in world coordinates. */
    val strokePoints: List<Vec> get() = stroke?.points.orEmpty()
    private var stroke: StrokeBuilder? = null

    var shield: ShieldLine? = null
        private set

    var phase = Phase.DRAWING
        private set
    var lossReason: LossReason? = null
        private set
    var isPaused = false
        private set

    var secondsLeft = level.surviveSeconds
        private set

    /** Time since the level was won or lost; the world keeps moving so the ending can play out. */
    var secondsSinceEnd = 0f
        private set

    /** How well the level was played; null until it is won. */
    val rating: StarRating?
        get() = if (phase != Phase.WON) null else StarRating(
            unhurt = puppies.all { it.health == it.maxHealth },
            inkSaved = usedInk <= level.starInk,
        )

    /** Fraction of the ink still available, 0..1. */
    val inkLeft: Float get() = (1 - (stroke?.length ?: usedInk) / level.ink).coerceIn(0f, 1f)
    private var usedInk = 0f

    private val swarmMap = SwarmMap(config.beeRadius)
    private val spawners = level.hives.map { HiveSpawner(it) }
    private var untilMapRefresh = 0f
    private var unspentTime = 0f

    init {
        terrain.forEach { addStatic(it, sensor = false) }
    }

    fun pause() {
        if (phase == Phase.DRAWING || phase == Phase.SURVIVING) isPaused = true
    }

    fun resume() {
        isPaused = false
    }

    // region Drawing

    fun startStroke(x: Float, y: Float) {
        if (phase != Phase.DRAWING || isPaused) return
        val obstacles = terrain + level.props.map { it.placed } +
            level.puppies.map { PlacedShape(Circle(config.puppyRadius), it.x, it.y) } +
            level.hives.map { PlacedShape(Circle(config.hiveRadius), it.x, it.y) }
        stroke = StrokeBuilder(level.ink, config.lineThickness / 2 + DRAWING_GAP, obstacles).also { it.moveTo(x, y) }
    }

    fun continueStroke(x: Float, y: Float) {
        if (!isPaused) stroke?.moveTo(x, y)
    }

    /** Lets go of the line. Returns false when it was too short to count. */
    fun finishStroke(): Boolean {
        val finished = stroke ?: return false
        stroke = null
        if (finished.length < config.minLineLength) return false
        usedInk = finished.length
        shield = createShield(simplify(finished.points, SIMPLIFY_TOLERANCE))
        phase = Phase.SURVIVING
        return true
    }

    fun cancelStroke() {
        stroke = null
    }

    private fun createShield(points: List<Vec>): ShieldLine {
        val origin = Vec(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat())
        val local = points.map { Vec(it.x - origin.x, it.y - origin.y) }
        val joints = local.map { PlacedShape(Circle(config.lineThickness / 2), it.x, it.y) }
        val segments = local.zipWithNext { a, b ->
            PlacedShape(
                Box(a.distanceTo(b), config.lineThickness),
                (a.x + b.x) / 2,
                (a.y + b.y) / 2,
                atan2(b.y - a.y, b.x - a.x),
            )
        }
        val spec = BodySpec(
            origin.x,
            origin.y,
            parts = segments + joints,
            density = config.lineDensity,
            friction = config.lineFriction,
            angularDamping = 0.5f,
        )
        return ShieldLine(world.add(spec), local)
    }

    // endregion

    // region Simulation

    /** Advances the game by real time, in fixed steps so that physics behaves the same everywhere. */
    fun update(seconds: Float) {
        if (isPaused || phase == Phase.DRAWING) return
        // After a hiccup the game slows down instead of trying to catch up all at once.
        unspentTime += min(seconds, MAX_FRAME_SECONDS)
        while (unspentTime >= STEP_SECONDS) {
            unspentTime -= STEP_SECONDS
            step()
        }
    }

    private fun step() {
        val playing = phase == Phase.SURVIVING
        if (playing) {
            spawners.forEach { it.update() }
            refreshSwarmMap()
        }
        for (bee in _bees) bee.brain.update(bee.body, STEP_SECONDS, swarmMap, puppies)
        world.step(STEP_SECONDS)
        for (puppy in puppies) puppy.sinceHurt += STEP_SECONDS
        if (!playing) {
            secondsSinceEnd += STEP_SECONDS
            return
        }

        applyStings()
        lossReason = findLoss()
        if (lossReason != null) {
            phase = Phase.LOST
            return
        }
        secondsLeft = (secondsLeft - STEP_SECONDS).coerceAtLeast(0f)
        if (secondsLeft == 0f) {
            phase = Phase.WON
            _bees.forEach { it.brain.flee() }
        }
    }

    private fun applyStings() {
        for (bee in _bees) {
            if (!bee.brain.canSting) continue
            val victim = puppies.firstOrNull { bee.body.isTouching(it.body) } ?: continue
            victim.health = (victim.health - 1).coerceAtLeast(0)
            victim.sinceHurt = 0f
            bee.brain.onSting(bee.body, victim.body)
        }
    }

    private fun findLoss(): LossReason? = when {
        puppies.any { it.health == 0 } -> LossReason.STUNG
        puppies.any { puppy -> hazards.any { it.isTouching(puppy.body) } } -> LossReason.HAZARD
        puppies.any { it.body.y > Level.HEIGHT + 1 || it.body.x !in -1f..Level.WIDTH + 1 } -> LossReason.FELL
        else -> null
    }

    private fun refreshSwarmMap() {
        untilMapRefresh -= STEP_SECONDS
        if (untilMapRefresh > 0) return
        untilMapRefresh = MAP_REFRESH_SECONDS
        val goals = puppies.map { Vec(it.body.x, it.body.y) }
        val fixed = terrain + props.flatMap { it.placedParts() }
        swarmMap.open.rebuild(fixed + shield?.body?.placedParts().orEmpty(), goals)
        swarmMap.breach.rebuild(fixed, goals)
    }

    private fun addStatic(piece: PlacedShape, sensor: Boolean) = world.add(
        BodySpec(
            piece.x,
            piece.y,
            piece.angle,
            listOf(PlacedShape(piece.shape, 0f, 0f)),
            dynamic = false,
            friction = level.friction,
            sensor = sensor,
        ),
    )

    private inner class HiveSpawner(private val hive: HiveDef) {
        private var remaining = hive.bees
        private var untilNext = hive.delay

        fun update() {
            if (remaining == 0) return
            untilNext -= STEP_SECONDS
            if (untilNext > 0) return
            untilNext += hive.interval
            remaining--
            val spec = BodySpec(
                x = hive.x + (random.nextFloat() - 0.5f) * 0.4f,
                y = hive.y + (random.nextFloat() - 0.5f) * 0.4f,
                parts = listOf(PlacedShape(Circle(config.beeRadius), 0f, 0f)),
                density = config.beeDensity,
                friction = 0.1f,
                restitution = 0.3f,
                gravityScale = 0f,
                fixedRotation = true,
                bullet = true,
            )
            _bees += Bee(world.add(spec), BeeBrain(config, random))
        }
    }

    // endregion

    private companion object {
        const val STEP_SECONDS = 1 / 60f
        const val MAX_FRAME_SECONDS = 0.1f
        const val MAP_REFRESH_SECONDS = 0.2f
        const val DRAWING_GAP = 0.02f
        const val SIMPLIFY_TOLERANCE = 0.03f
    }
}
