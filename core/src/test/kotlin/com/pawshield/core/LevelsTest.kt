package com.pawshield.core

import com.pawshield.core.game.GameConfig
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.LossReason
import com.pawshield.core.game.Phase
import com.pawshield.core.geometry.Vec
import com.pawshield.core.level.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Plays every shipped level with its solution and with a useless line. */
class LevelsTest {
    private val levels = testLevels()
    private val catalog = levels.catalog

    private fun solutionOf(id: String) = levels.load(id).solution.map { Vec(it.x, it.y) }

    @Test
    fun `there are five worlds of ten levels`() {
        assertEquals(List(5) { 10 }, catalog.worlds.map { it.levels.size })
    }

    @Test
    fun `every level can be won with three stars`() {
        val tooHard = checkAll { id ->
            val stars = SEEDS.map { play(id, solutionOf(id), it).rating?.stars ?: 0 }
            "$stars".takeIf { stars.count { it == 3 } < SEEDS.count() * 0.8 }
        }
        assertTrue(tooHard.joinToString("\n"), tooHard.isEmpty())
    }

    @Test
    fun `every level forgives a shaky hand`() {
        val tooStrict = checkAll { id ->
            val solution = solutionOf(id)
            val wins = SEEDS.count { seed ->
                val random = Random(seed * 77)
                fun jitter(amount: Float) = (random.nextFloat() * 2 - 1) * amount
                val shiftX = jitter(0.12f)
                val shiftY = jitter(0.08f)
                val line = solution.map { Vec(it.x + shiftX + jitter(0.1f), it.y + shiftY + jitter(0.1f)) }
                // A line that starts inside something is refused, as on screen: that counts as a miss.
                val session = GameSession(levels.load(id), random = Random(seed))
                session.draw(line) && session.apply { run(level.surviveSeconds + 1) }.phase == Phase.WON
            }
            "won only $wins times".takeIf { wins < SEEDS.count() / 2 }
        }
        assertTrue(tooStrict.joinToString("\n"), tooStrict.isEmpty())
    }

    @Test
    fun `every level is lost without protection`() {
        val corner = listOf(Vec(0.3f, 1f), Vec(1.2f, 1f))
        val tooEasy = checkAll { id ->
            val survived = SEEDS.count { play(id, corner, it).phase == Phase.WON }
            "survived $survived times".takeIf { survived > 0 }
        }
        assertTrue(tooEasy.joinToString("\n"), tooEasy.isEmpty())
    }

    @Test
    fun `each world is harder than the one before`() {
        val pressure = catalog.worlds.map { world -> world.levels.map { pressureOf(levels.load(it.id)) }.average() }
        assertEquals(pressure.sorted().distinct(), pressure)
        val spareInk = catalog.worlds.map { world ->
            world.levels.map { ref -> levels.load(ref.id).let { it.ink / it.starInk } }.average()
        }
        assertEquals(spareInk.sortedDescending().distinct(), spareInk)
    }

    @Test
    fun `nothing starts inside the terrain`() {
        val config = GameConfig()
        val buried = checkAll { id ->
            val level = levels.load(id)
            val solids = level.solids.map { it.placed }
            fun fits(x: Float, y: Float, radius: Float) = solids.all { it.distanceTo(x, y) >= radius - 0.05f }
            "something is buried".takeUnless {
                level.puppies.all { fits(it.x, it.y, config.puppyRadius) } &&
                    level.hives.all { fits(it.x, it.y, config.hiveRadius) } &&
                    level.props.all { fits(it.x, it.y, if (it.r > 0) it.r else minOf(it.w, it.h) / 2) }
            }
        }
        assertTrue(buried.joinToString("\n"), buried.isEmpty())
    }

    @Test
    fun `an unsupported puppy falls into the water`() {
        val session = play("lake/01", listOf(Vec(0.3f, 1f), Vec(1.2f, 1f)), seed = 1)
        assertEquals(LossReason.HAZARD, session.lossReason)
    }

    /** How long how many bees attack, and how fast. */
    private fun pressureOf(level: Level) = level.hives.sumOf { it.bees } * level.surviveSeconds * level.beeSpeed

    /** Runs the check on all levels in parallel and describes the ones it complains about. */
    private fun checkAll(complaint: (String) -> String?): List<String> =
        catalog.levels.map { it.id }.parallelStream()
            .map { id -> complaint(id)?.let { "$id: $it" }.orEmpty() }
            .toList().filter { it.isNotEmpty() }

    private fun play(id: String, line: List<Vec>, seed: Int): GameSession {
        val session = GameSession(levels.load(id), random = Random(seed))
        assertTrue("$id: the line was not accepted", session.draw(line))
        session.run(session.level.surviveSeconds + 1)
        return session
    }

    private companion object {
        val SEEDS = 1..10
    }
}
