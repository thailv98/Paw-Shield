package com.pawshield.core.level

import com.pawshield.core.economy.Economy
import com.pawshield.core.economy.EconomyConfig

/** Where game content comes from: Android assets in the app, a directory in tests. */
fun interface ContentSource {
    fun read(path: String): String
}

class LevelRepository(private val source: ContentSource) {
    val catalog: LevelCatalog = LevelCatalog.parse(source.read("worlds.json"))

    val economy: Economy by lazy { Economy(catalog, EconomyConfig.parse(source.read("economy.json"))) }

    fun load(levelId: String): Level = Level.parse(source.read("levels/$levelId.json"))
}
