package com.pawshield.core

import com.pawshield.core.game.GameSession
import com.pawshield.core.game.LossReason
import com.pawshield.core.game.Phase
import com.pawshield.core.geometry.Vec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Plays every shipped level with a known answer and with a useless line. */
class LevelsTest {
    private val levels = testLevels()

    private val solutions = listOf(
        listOf(Vec(3.9f, 12.8f), Vec(3.9f, 11.2f), Vec(6.1f, 11.2f), Vec(6.1f, 12.8f)),
        listOf(Vec(3.9f, 10.5f), Vec(3.9f, 9f), Vec(6.1f, 9f), Vec(6.1f, 10.5f)),
        listOf(Vec(2.2f, 9.8f), Vec(7.8f, 9.8f)),
        listOf(Vec(2.2f, 10.8f), Vec(7.8f, 10.8f), Vec(6.3f, 8.7f), Vec(3.7f, 8.7f), Vec(2.4f, 10.5f)),
        listOf(Vec(3.4f, 10.8f), Vec(3.4f, 9.6f), Vec(5.6f, 9.6f), Vec(5.6f, 11.3f)),
        listOf(Vec(3.2f, 8.5f), Vec(6.8f, 8.5f)),
        listOf(Vec(4.4f, 12.8f), Vec(4.8f, 11.3f), Vec(6.8f, 11.3f), Vec(7.2f, 12.8f)),
        listOf(Vec(1.8f, 12.8f), Vec(1.8f, 11.1f), Vec(8.2f, 11.1f), Vec(8.2f, 12.8f)),
        listOf(Vec(3.6f, 12f), Vec(3.6f, 9.7f), Vec(6.4f, 9.7f), Vec(6.4f, 12f)),
        listOf(Vec(3.3f, 9.6f), Vec(3.3f, 7.4f), Vec(6.7f, 7.4f), Vec(6.7f, 9.6f)),
    )

    @Test
    fun `there are ten levels and each has a known answer`() {
        assertEquals(10, levels.count)
        assertEquals(levels.count, solutions.size)
    }

    @Test
    fun `every level can be won`() {
        val report = solutions.indices.map { i ->
            val wins = SEEDS.count { play(i, solutions[i], it).phase == Phase.WON }
            "level ${i + 1}: $wins/${SEEDS.count()}" to (wins >= SEEDS.count() * 0.9)
        }
        report.forEach { println(it.first) }
        assertTrue(report.filterNot { it.second }.joinToString { it.first }, report.all { it.second })
    }

    @Test
    fun `every level is lost without protection`() {
        val corner = listOf(Vec(0.3f, 1f), Vec(1.2f, 1f))
        val survived = solutions.indices.flatMap { i ->
            SEEDS.map { seed -> play(i, corner, seed) }
                .filter { it.phase != Phase.LOST }.map { i + 1 }
        }
        assertTrue("survived unprotected: $survived", survived.isEmpty())
    }

    @Test
    fun `an unsupported puppy falls into the water`() {
        val session = play(3, listOf(Vec(0.3f, 1f), Vec(1.2f, 1f)), seed = 1)
        assertEquals(LossReason.HAZARD, session.lossReason)
    }

    private fun play(index: Int, line: List<Vec>, seed: Int): GameSession {
        val session = GameSession(levels.load(index), random = Random(seed))
        session.draw(line)
        session.run(session.level.surviveSeconds + 1)
        return session
    }

    private companion object {
        val SEEDS = 1..20
    }
}
