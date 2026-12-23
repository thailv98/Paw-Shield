package com.pawshield.core.level

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** The game's worlds and the order of their levels, as stored in worlds.json. */
@Serializable
data class LevelCatalog(val worlds: List<World>) {
    /** Every level of every world, in playing order. */
    val levels: List<LevelRef> get() = allLevels

    @Transient
    private val allLevels = worlds.flatMap { it.levels }

    @Transient
    private val positions = allLevels.withIndex().associate { (i, level) -> level.id to i }

    init {
        require(allLevels.isNotEmpty()) { "The catalog has no levels" }
        require(positions.size == allLevels.size) { "Level ids must be unique" }
    }

    operator fun contains(levelId: String) = levelId in positions

    /** The level's number as shown to the player, starting at 1. */
    fun numberOf(levelId: String): Int = positions.getValue(levelId) + 1

    fun worldOf(levelId: String): World = worlds.first { world -> world.levels.any { it.id == levelId } }

    fun previous(levelId: String): LevelRef? = allLevels.getOrNull(positions.getValue(levelId) - 1)

    fun next(levelId: String): LevelRef? = allLevels.getOrNull(positions.getValue(levelId) + 1)

    companion object {
        fun parse(json: String): LevelCatalog = Json.decodeFromString(json)
    }
}

@Serializable
data class World(val id: String, val name: String, val theme: WorldTheme, val levels: List<LevelRef>)

/**
 * A level's place on the map. The [id] is both its file (levels/<id>.json) and the key its stars are
 * saved under, so levels can be reordered without losing anyone's progress.
 */
@Serializable
data class LevelRef(val id: String, val icon: LevelIcon = LevelIcon.SHIELD)

/** What a level is mainly about, shown on the map. */
@Serializable
enum class LevelIcon {
    @SerialName("shield") SHIELD,
    @SerialName("hive") HIVE,
    @SerialName("water") WATER,
    @SerialName("spikes") SPIKES,
    @SerialName("boulder") BOULDER,
    @SerialName("friends") FRIENDS,
    @SerialName("roof") ROOF,
    @SerialName("slope") SLOPE,
}

/** Colours are "#RRGGBB". */
@Serializable
data class WorldTheme(
    val skyTop: String,
    val skyBottom: String,
    /** The soil. */
    val terrain: String,
    /** What covers the soil: grass, sand or snow. */
    val surface: String,
    val liquid: String,
    val accent: String,
    val weather: Weather = Weather.CLOUDS,
    val scenery: Scenery = Scenery.MEADOW,
)

@Serializable
enum class Weather {
    @SerialName("clouds") CLOUDS,
    @SerialName("snow") SNOW,
    @SerialName("embers") EMBERS,
}

/** The landscape behind a world's levels. */
@Serializable
enum class Scenery {
    @SerialName("meadow") MEADOW,
    @SerialName("lake") LAKE,
    @SerialName("canyon") CANYON,
    @SerialName("peaks") PEAKS,
    @SerialName("volcano") VOLCANO,
}
