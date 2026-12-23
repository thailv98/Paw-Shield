package com.pawshield.core.level

/** Where level files come from: Android assets in the app, a directory in tests. */
interface LevelSource {
    fun fileNames(): List<String>
    fun read(fileName: String): String
}

/** Levels are played in file name order, so adding a level only means adding a file. */
class LevelRepository(private val source: LevelSource) {
    private val files = source.fileNames().filter { it.endsWith(".json") }.sorted()

    val count: Int get() = files.size

    fun load(index: Int): Level = Level.parse(source.read(files[index]))
}
