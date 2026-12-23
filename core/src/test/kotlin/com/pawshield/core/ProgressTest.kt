package com.pawshield.core

import com.pawshield.core.game.GameConfig
import com.pawshield.core.game.GameSession
import com.pawshield.core.game.StarRating
import com.pawshield.core.geometry.Vec
import com.pawshield.core.progress.LevelState
import com.pawshield.core.progress.Progress
import com.pawshield.core.progress.currentLevel
import com.pawshield.core.progress.stateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ProgressTest {
    private val levels = testLevels()
    private val catalog = levels.catalog
    private val ids = catalog.levels.map { it.id }

    @Test
    fun `levels open one after another, across worlds`() {
        assertEquals(LevelState.OPEN, catalog.stateOf(ids[0], Progress()))
        assertEquals(LevelState.LOCKED, catalog.stateOf(ids[1], Progress()))

        val firstWorldDone = Progress(ids.take(10).associateWith { 2 })
        assertEquals(LevelState.COMPLETED, catalog.stateOf(ids[9], firstWorldDone))
        assertEquals(LevelState.OPEN, catalog.stateOf(ids[10], firstWorldDone))
        assertEquals(LevelState.LOCKED, catalog.stateOf(ids[11], firstWorldDone))
        assertEquals(ids[10], catalog.currentLevel(firstWorldDone).id)
        assertTrue(firstWorldDone.isCompleted(catalog.worlds[0]))
        assertFalse(firstWorldDone.isCompleted(catalog.worlds[1]))
        assertEquals(20, firstWorldDone.starsIn(catalog.worlds[0]))
    }

    @Test
    fun `a new result only counts when it is better`() {
        val progress = Progress().with(ids[0], 2)
        assertEquals(2, progress.starsFor(ids[0]))
        assertEquals(2, progress.with(ids[0], 1).starsFor(ids[0]))
        assertEquals(3, progress.with(ids[0], 3).starsFor(ids[0]))
        assertEquals(LevelState.OPEN, catalog.stateOf(ids[1], progress))
    }

    @Test
    fun `the last level has no next one`() {
        assertEquals(ids[1], catalog.next(ids[0])?.id)
        assertNull(catalog.next(ids.last()))
        assertEquals(ids.last(), catalog.currentLevel(Progress(ids.associateWith { 1 })).id)
    }

    @Test
    fun `stars reward an unhurt puppy and a short line`() {
        assertEquals(1, StarRating(unhurt = false, inkSaved = false).stars)
        assertEquals(2, StarRating(unhurt = true, inkSaved = false).stars)
        assertEquals(2, StarRating(unhurt = false, inkSaved = true).stars)
        assertEquals(3, StarRating(unhurt = true, inkSaved = true).stars)
    }

    @Test
    fun `a wasteful line costs the ink star`() {
        val session = GameSession(levels.load(ids[0]), random = Random(1))
        assertNull(session.rating)
        session.draw(listOf(Vec(2.5f, 12.8f), Vec(2.5f, 9.8f), Vec(7.5f, 9.8f), Vec(7.5f, 12.8f)))
        session.run(session.level.surviveSeconds + 1)
        assertEquals(StarRating(unhurt = true, inkSaved = false), session.rating)
    }

    @Test
    fun `a sting costs a star but not the level`() {
        val tough = GameConfig(puppyHealth = 100)
        val session = GameSession(levels.load(ids[0]), tough, Random(1))
        session.draw(listOf(Vec(0.3f, 1f), Vec(1.2f, 1f)))
        session.run(session.level.surviveSeconds + 1)
        assertEquals(StarRating(unhurt = false, inkSaved = true), session.rating)
    }
}
