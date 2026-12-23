package com.pawshield.core.economy

import com.pawshield.core.progress.Progress

/**
 * Everything the game remembers about a player. It only changes through [Economy], which keeps
 * rewards and their bookkeeping in step.
 */
data class SaveData(
    val progress: Progress = Progress(),
    val coins: Int = 0,
    /** Free hints, used before any coins. */
    val hintTokens: Int = 0,
    /** Levels whose hint has been bought; showing it again is free. */
    val hints: Set<String> = emptySet(),
    val daily: DailyState = DailyState(),
    val claimedAchievements: Set<String> = emptySet(),
    val chestsOpened: Int = 0,
    val stats: Stats = Stats(),
    /** The day and number of replay rewards paid on it. */
    val replayDay: Long = DailyState.NEVER,
    val replaysToday: Int = 0,
    /** Attempts whose win has been counted, newest last, so that none is counted twice. */
    val countedWins: List<String> = emptyList(),
)

/** Running totals for achievements. */
data class Stats(
    val wins: Int = 0,
    val replays: Int = 0,
    val hintsUsed: Int = 0,
    val dailyClaims: Int = 0,
    val coinsEarned: Int = 0,
)

/** The daily rewards: the last day one was claimed and how many days in a row that makes. */
data class DailyState(val lastClaimDay: Long = NEVER, val streak: Int = 0) {
    companion object {
        const val NEVER = Long.MIN_VALUE
    }
}

/** A change to the save data with its outcome. Nothing is stored when [save] is unchanged. */
data class Transaction<T>(val save: SaveData, val result: T)
