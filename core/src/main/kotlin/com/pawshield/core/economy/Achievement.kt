package com.pawshield.core.economy

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What an achievement counts. */
@Serializable
enum class Metric {
    @SerialName("levels") LEVELS_COMPLETED,
    @SerialName("stars") STARS,
    @SerialName("perfect") PERFECT_LEVELS,
    @SerialName("worlds") WORLDS_COMPLETED,
    @SerialName("wins") WINS,
    @SerialName("replays") REPLAYS,
    @SerialName("hints") HINTS_USED,
    @SerialName("daily") DAILY_CLAIMS,
    @SerialName("coins") COINS_EARNED,
}

/** A milestone: once [metric] reaches [target], the [reward] can be collected. */
@Serializable
data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val metric: Metric,
    val target: Int,
    val reward: Reward,
) {
    init {
        require(target > 0) { "$id: target must be positive" }
    }
}

enum class AchievementStatus { LOCKED, READY, CLAIMED }

data class AchievementProgress(val achievement: Achievement, val value: Int, val status: AchievementStatus) {
    /** Never more than the target, for progress bars. */
    val shownValue get() = minOf(value, achievement.target)
}
