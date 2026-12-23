package com.pawshield.core.economy

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Coins and free hints, paid out together. */
@Serializable
data class Reward(val coins: Int = 0, val hints: Int = 0) {
    init {
        require(coins >= 0 && hints >= 0) { "A reward cannot take anything away" }
    }

    operator fun plus(other: Reward) = Reward(coins + other.coins, hints + other.hints)

    val isEmpty get() = coins == 0 && hints == 0
}

/** Every value of the economy, as stored in economy.json. A clone changes the file, not the code. */
@Serializable
data class EconomyConfig(
    /** What a new player starts with: enough for the first hint. */
    val startingCoins: Int = 60,
    /** Paid the first time a level is won; later worlds pay more. */
    val firstWinCoins: Int = 20,
    val firstWinCoinsPerWorld: Int = 5,
    /** Paid once for each star, the first time it is earned. */
    val coinsPerStar: Int = 10,
    /** Paid once, the first time a level is won with every star. */
    val perfectBonus: Int = 15,
    /** Paid once, when the last level of a world is completed. */
    val worldBonus: Reward = Reward(coins = 100, hints = 1),
    /** Paid for winning a completed level again without new stars, up to a number of times a day. */
    val replayCoins: Int = 5,
    val replayRewardsPerDay: Int = 10,
    val hintCost: Int = 50,
    /** After this many lost attempts in a row on one level, its hint is free. */
    val freeHintAfterLosses: Int = 3,
    /** One reward per day in a row; after the last one the week starts again. */
    val daily: List<Reward> = listOf(
        Reward(20), Reward(30), Reward(40), Reward(25, 1), Reward(60), Reward(80), Reward(150, 1),
    ),
    /** A chest opens for every so many stars collected. */
    val starsPerChest: Int = 10,
    val chest: Reward = Reward(coins = 40, hints = 0),
    val achievements: List<Achievement> = emptyList(),
) {
    init {
        require(daily.isNotEmpty()) { "There must be at least one daily reward" }
        require(starsPerChest > 0) { "starsPerChest must be positive" }
        require(hintCost > 0) { "hintCost must be positive" }
        require(achievements.map { it.id }.toSet().size == achievements.size) { "Achievement ids must be unique" }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): EconomyConfig = json.decodeFromString(text)
    }
}
