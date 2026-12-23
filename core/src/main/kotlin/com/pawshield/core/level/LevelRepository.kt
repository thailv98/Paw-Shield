package com.pawshield.core.level

/** Where game content comes from: Android assets in the app, a directory in tests. */
fun interface ContentSource {
    fun read(path: String): String
}

class LevelRepository(private val source: ContentSource) {
    val catalog: LevelCatalog = LevelCatalog.parse(source.read("worlds.json"))

    fun load(levelId: String): Level = Level.parse(source.read("levels/$levelId.json"))
}
