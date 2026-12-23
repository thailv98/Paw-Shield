package com.pawshield.game.render

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import com.pawshield.core.level.Scenery
import com.pawshield.core.level.Weather
import com.pawshield.core.level.WorldTheme

/** The colours of one world. Those of the characters are in [Palette] and never change. */
data class GameTheme(
    val skyTop: Int = 0xFF8FDBFF.toInt(),
    val skyBottom: Int = 0xFFFFF3CF.toInt(),
    val terrain: Int = 0xFFC48A55.toInt(),
    val surface: Int = 0xFF7ED058.toInt(),
    val liquid: Int = 0xFF3FB4F0.toInt(),
    val accent: Int = 0xFFFFC93C.toInt(),
    val weather: Weather = Weather.CLOUDS,
    val scenery: Scenery = Scenery.MEADOW,
) {
    /** Lava glows from within; water reflects the sky. */
    val hasLava get() = scenery == Scenery.VOLCANO

    companion object {
        fun of(world: WorldTheme) = GameTheme(
            skyTop = Color.parseColor(world.skyTop),
            skyBottom = Color.parseColor(world.skyBottom),
            terrain = Color.parseColor(world.terrain),
            surface = Color.parseColor(world.surface),
            liquid = Color.parseColor(world.liquid),
            accent = Color.parseColor(world.accent),
            weather = world.weather,
            scenery = world.scenery,
        )
    }
}

/** Shared colours of characters, line and effects. A reskin starts here. */
object Palette {
    val ink = 0xFF3B2F4A.toInt()
    val cream = 0xFFFFF8E7.toInt()
    val fur = 0xFFFFC98A.toInt()
    val furLight = 0xFFFFE3B8.toInt()
    val furShade = 0xFFF0A862.toInt()
    val patch = 0xFFA9643A.toInt()
    val patchShade = 0xFF8A4C2A.toInt()
    val blush = 0x99FF8A80.toInt()
    val tongue = 0xFFFF7F96.toInt()
    val scarf = 0xFFE94B5B.toInt()
    val scarfShade = 0xFFC93448.toInt()
    val tear = 0xFF7CD3FF.toInt()
    val hurt = 0xFFFF5A5F.toInt()
    val beeLight = 0xFFFFE27A.toInt()
    val beeDark = 0xFFFFAE1A.toInt()
    val wing = 0xB8E9FAFF.toInt()
    val hiveLight = 0xFFFFC65C.toInt()
    val hiveDark = 0xFFD98A24.toInt()
    val line = 0xFFFF8A3D.toInt()
    val lineLight = 0xFFFFD9A8.toInt()
    val star = 0xFFFFC93C.toInt()
    val good = 0xFF4CC38A.toInt()
    val confetti = intArrayOf(scarf, star, good, 0xFF4DB4F0.toInt(), 0xFFB07CF0.toInt(), line)
}

fun mix(from: Int, to: Int, amount: Float): Int = ColorUtils.blendARGB(from, to, amount)
fun lighter(color: Int, amount: Float) = mix(color, Color.WHITE, amount)
fun darker(color: Int, amount: Float) = mix(color, Palette.ink, amount)
fun withAlpha(color: Int, alpha: Float) = ColorUtils.setAlphaComponent(color, (alpha.coerceIn(0f, 1f) * 255).toInt())
