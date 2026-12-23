package com.pawshield.game

import android.content.res.AssetManager
import com.pawshield.core.level.LevelSource

class AssetLevelSource(private val assets: AssetManager) : LevelSource {
    override fun fileNames(): List<String> = assets.list(DIRECTORY).orEmpty().toList()

    override fun read(fileName: String): String =
        assets.open("$DIRECTORY/$fileName").bufferedReader().use { it.readText() }

    private companion object {
        const val DIRECTORY = "levels"
    }
}
