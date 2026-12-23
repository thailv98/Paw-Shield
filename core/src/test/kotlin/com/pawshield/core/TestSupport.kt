package com.pawshield.core

import com.pawshield.core.game.GameSession
import com.pawshield.core.geometry.Vec
import com.pawshield.core.level.LevelRepository
import com.pawshield.core.level.LevelSource
import java.io.File

fun testLevels() = LevelRepository(
    object : LevelSource {
        private val directory = File(checkNotNull(System.getProperty("levels.dir")))
        override fun fileNames() = directory.list().orEmpty().toList()
        override fun read(fileName: String) = File(directory, fileName).readText()
    },
)

fun GameSession.draw(points: List<Vec>): Boolean {
    startStroke(points.first().x, points.first().y)
    points.drop(1).forEach { continueStroke(it.x, it.y) }
    return finishStroke()
}

fun GameSession.run(seconds: Float) = repeat((seconds * 60).toInt()) { update(1 / 60f + 1e-5f) }
