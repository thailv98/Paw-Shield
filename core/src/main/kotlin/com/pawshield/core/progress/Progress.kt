package com.pawshield.core.progress

import com.pawshield.core.level.LevelCatalog
import com.pawshield.core.level.World

/** The best result of every completed level. */
data class Progress(private val starsByLevel: Map<String, Int> = emptyMap()) {
    fun starsFor(levelId: String): Int = starsByLevel[levelId] ?: 0

    /** Winning always gives a star, so a level without stars has not been completed. */
    fun isCompleted(levelId: String): Boolean = starsFor(levelId) > 0

    /** This progress plus a result; a worse one than before changes nothing. */
    fun with(levelId: String, stars: Int) = Progress(starsByLevel + (levelId to maxOf(stars, starsFor(levelId))))

    fun starsIn(world: World): Int = world.levels.sumOf { starsFor(it.id) }

    fun isCompleted(world: World): Boolean = world.levels.all { isCompleted(it.id) }
}

enum class LevelState { LOCKED, OPEN, COMPLETED }

/** A level opens when the one before it is completed. Completed levels stay open for replays. */
fun LevelCatalog.stateOf(levelId: String, progress: Progress): LevelState {
    val previous = previous(levelId)
    return when {
        progress.isCompleted(levelId) -> LevelState.COMPLETED
        previous == null || progress.isCompleted(previous.id) -> LevelState.OPEN
        else -> LevelState.LOCKED
    }
}

/** The first level still to be completed, or the last one when everything is done. */
fun LevelCatalog.currentLevel(progress: Progress) =
    levels.firstOrNull { !progress.isCompleted(it.id) } ?: levels.last()
