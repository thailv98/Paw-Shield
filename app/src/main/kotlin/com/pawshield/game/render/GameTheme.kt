package com.pawshield.game.render

import android.graphics.Color
import com.pawshield.core.level.Weather
import com.pawshield.core.level.WorldTheme

/** All scene colours. Each world overrides some of them; the defaults belong to the characters. */
data class GameTheme(
    val outline: Int = 0xFF37324A.toInt(),
    val skyTop: Int = 0xFFBFE9FF.toInt(),
    val skyBottom: Int = 0xFFFFF4D6.toInt(),
    val cloud: Int = 0xB3FFFFFF.toInt(),
    val snow: Int = 0xFFFFFFFF.toInt(),
    val ember: Int = 0xFFFF7043.toInt(),
    val terrain: Int = 0xFF9BCF7A.toInt(),
    val prop: Int = 0xFFB9B3C6.toInt(),
    val propShade: Int = 0xFF9992AB.toInt(),
    val water: Int = 0xCC4DB4E8.toInt(),
    val spikes: Int = 0xFF8A839E.toInt(),
    val line: Int = 0xFF37324A.toInt(),
    val fur: Int = 0xFFF6D3A2.toInt(),
    val furDark: Int = 0xFFB97A4A.toInt(),
    val muzzle: Int = 0xFFFFF6E6.toInt(),
    val collar: Int = 0xFF4DB6AC.toInt(),
    val tongue: Int = 0xFFFF8FA3.toInt(),
    val hurt: Int = 0xFFFF6B6B.toInt(),
    val heartEmpty: Int = 0x5537324A,
    val beeBody: Int = 0xFFFFC83D.toInt(),
    val beeWing: Int = 0xCCFFFFFF.toInt(),
    val hive: Int = 0xFFE8A33D.toInt(),
    val hiveBand: Int = 0xFFC9822B.toInt(),
    val weather: Weather = Weather.CLOUDS,
) {
    companion object {
        fun of(world: WorldTheme) = GameTheme(
            skyTop = Color.parseColor(world.skyTop),
            skyBottom = Color.parseColor(world.skyBottom),
            terrain = Color.parseColor(world.terrain),
            // Slightly see-through, so that whatever falls in stays visible.
            water = Color.parseColor(world.liquid) and 0x00FFFFFF or (0xCC shl 24),
            weather = world.weather,
        )
    }
}
