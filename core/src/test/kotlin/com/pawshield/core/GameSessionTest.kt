package com.pawshield.core

import com.pawshield.core.game.GameConfig
import com.pawshield.core.game.GameEvent
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.LossReason
import com.pawshield.core.game.Phase
import com.pawshield.core.game.TipState
import com.pawshield.core.geometry.Vec
import com.pawshield.core.level.HiveDef
import com.pawshield.core.level.Level
import com.pawshield.core.level.LinePoint
import com.pawshield.core.level.PieceDef
import com.pawshield.core.level.PuppyDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameSessionTest {
    private val config = GameConfig()

    private val level = Level(
        name = "test",
        solution = listOf(LinePoint(4f, 12.8f), LinePoint(4f, 11.4f), LinePoint(6f, 11.4f), LinePoint(6f, 12.8f)),
        surviveSeconds = 5f,
        ink = 6f,
        puppies = listOf(PuppyDef(5f, 12.5f)),
        hives = listOf(HiveDef(5f, 4f, bees = 3)),
        solids = listOf(PieceDef(5f, 18.5f, w = 20f, h = 11f)),
    )
    private val session = GameSession(level, config, Random(1))
    private val farAwayLine = listOf(Vec(0.5f, 5f), Vec(2.5f, 5f))

    @Test
    fun `nothing moves until a line is drawn`() {
        session.run(3f)
        assertEquals(Phase.DRAWING, session.phase)
        assertEquals(level.surviveSeconds, session.secondsLeft)
        assertTrue(session.bees.isEmpty())
    }

    @Test
    fun `a drawn line becomes a body that falls and lands on the ground`() {
        assertTrue(session.draw(farAwayLine))
        val shield = session.shield!!
        val startY = shield.body.y
        session.run(0.5f)
        assertTrue(shield.body.y > startY + 1)
        session.run(2.5f)
        assertEquals(13f - config.lineThickness / 2, shield.body.y, 0.05f)
    }

    @Test
    fun `a tap is not a line`() {
        assertFalse(session.draw(listOf(Vec(2f, 5f), Vec(2.2f, 5f))))
        assertEquals(Phase.DRAWING, session.phase)
        assertNull(session.shield)
        assertEquals(1f, session.inkLeft)
    }

    @Test
    fun `a line ends when the ink runs out`() {
        session.startStroke(0.5f, 5f)
        session.continueStroke(9.5f, 5f)
        assertEquals(0f, session.inkLeft, 0.01f)
        assertEquals(0.5f + level.ink, session.strokePoints.last().x, 0.02f)
    }

    @Test
    fun `a line cannot be drawn through the puppy or the ground`() {
        session.startStroke(3f, 12.5f)
        session.continueStroke(7f, 12.5f)
        assertTrue(session.strokePoints.last().x < 5f - config.puppyRadius)
        session.cancelStroke()
        session.startStroke(2f, 12f)
        session.continueStroke(2f, 15f)
        assertTrue(session.strokePoints.last().y < 13f)
    }

    @Test
    fun `only one line can be drawn`() {
        session.draw(farAwayLine)
        val shield = session.shield
        assertFalse(session.draw(farAwayLine))
        assertEquals(shield, session.shield)
    }

    @Test
    fun `an unprotected puppy is stung until it loses`() {
        val session = GameSession(level.copy(surviveSeconds = 10f), config, Random(1))
        session.draw(farAwayLine)
        var sawPartialDamage = false
        repeat(600) {
            session.update(1 / 60f)
            if (session.puppies[0].health in 1 until config.puppyHealth) sawPartialDamage = true
        }
        assertTrue(sawPartialDamage)
        assertEquals(Phase.LOST, session.phase)
        assertEquals(LossReason.STUNG, session.lossReason)
        assertEquals(0, session.puppies[0].health)
    }

    @Test
    fun `a sheltered puppy is unharmed and wins when time is up`() {
        session.draw(listOf(Vec(4f, 12.8f), Vec(4f, 11.4f), Vec(6f, 11.4f), Vec(6f, 12.8f)))
        session.run(4.5f)
        assertEquals(Phase.SURVIVING, session.phase)
        session.run(1f)
        assertEquals(Phase.WON, session.phase)
        assertEquals(config.puppyHealth, session.puppies[0].health)
    }

    @Test
    fun `bees fly around a wall through a gap`() {
        // A roof that covers everything but the far left edge.
        val roof = PieceDef(5.75f, 9f, w = 8.5f, h = 0.4f)
        val maze = GameSession(level.copy(solids = level.solids + roof, surviveSeconds = 12f), config, Random(1))
        maze.draw(farAwayLine.map { Vec(it.x + 4, it.y) })
        maze.run(12f)
        assertEquals(LossReason.STUNG, maze.lossReason)
    }

    @Test
    fun `a puppy without ground falls out of the level`() {
        val pit = GameSession(level.copy(solids = emptyList()), config.copy(puppyHealth = 100), Random(1))
        pit.draw(farAwayLine)
        pit.run(4f)
        assertEquals(LossReason.FELL, pit.lossReason)
    }

    @Test
    fun `pause freezes the game and resume continues it`() {
        session.draw(farAwayLine)
        session.run(0.5f)
        session.pause()
        val time = session.secondsLeft
        val y = session.shield!!.body.y
        session.run(2f)
        assertEquals(time, session.secondsLeft)
        assertEquals(y, session.shield!!.body.y)
        session.resume()
        session.run(0.5f)
        assertTrue(session.secondsLeft < time)
    }

    @Test
    fun `a finished game cannot be paused`() {
        session.draw(farAwayLine)
        session.run(5f)
        session.pause()
        assertFalse(session.isPaused)
    }

    private fun eventsOf(session: GameSession) = buildList { session.drainEvents(::add) }

    @Test
    fun `a win is reported once and every bee is defeated`() {
        session.draw(listOf(Vec(4f, 12.8f), Vec(4f, 11.4f), Vec(6f, 11.4f), Vec(6f, 12.8f)))
        session.run(8f)
        val events = eventsOf(session)
        assertEquals(1, events.count { it is GameEvent.LineReleased })
        assertEquals(3, events.count { it is GameEvent.BeeReleased })
        assertTrue(events.any { it is GameEvent.BeeBump })
        assertEquals(1, events.count { it is GameEvent.Won })
        assertEquals(3, events.count { it is GameEvent.BeeDefeated })
        assertTrue(session.bees.isEmpty())
        assertTrue(eventsOf(session).isEmpty())
    }

    @Test
    fun `impacts and stings are reported`() {
        session.draw(farAwayLine)
        session.run(6f)
        val events = eventsOf(session)
        val landing = events.filterIsInstance<GameEvent.Impact>().first()
        assertEquals(13f, landing.y, 0.3f)
        assertTrue(landing.strength > 0.5f)
        assertEquals(config.puppyHealth - session.puppies[0].health, events.count { it is GameEvent.PuppyStung })
        assertTrue(events.any { it is GameEvent.PuppyStung })
    }

    @Test
    fun `the tip of the line tells why it stopped`() {
        session.startStroke(3f, 12f)
        assertEquals(TipState.FREE, session.tipState)
        session.continueStroke(5f, 12.5f)
        assertEquals(TipState.BLOCKED, session.tipState)
        session.continueStroke(3f, 11f)
        assertEquals(TipState.FREE, session.tipState)
        session.continueStroke(3f, 2f)
        assertEquals(TipState.OUT_OF_INK, session.tipState)
    }
}
