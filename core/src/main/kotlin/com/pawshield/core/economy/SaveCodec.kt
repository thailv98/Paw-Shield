package com.pawshield.core.economy

import com.pawshield.core.progress.Progress

/**
 * Turns [SaveData] into flat key-value pairs and back, for key-value storage such as Android's
 * DataStore. Values are Int, Long or String. Unknown keys are ignored and missing ones take defaults.
 *
 * Saves from before coins existed hold only "stars/<level>"; they are upgraded with [Economy.newSave].
 */
object SaveCodec {
    const val VERSION = 1

    fun encode(save: SaveData): Map<String, Any> = buildMap {
        put(KEY_VERSION, VERSION)
        save.progress.starsByLevel.forEach { (level, stars) -> put(STARS + level, stars) }
        put(KEY_COINS, save.coins)
        put(KEY_HINT_TOKENS, save.hintTokens)
        put(KEY_HINTS, save.hints.sorted().joinToString(SEPARATOR))
        put(KEY_DAILY_DAY, save.daily.lastClaimDay)
        put(KEY_DAILY_STREAK, save.daily.streak)
        put(KEY_ACHIEVEMENTS, save.claimedAchievements.sorted().joinToString(SEPARATOR))
        put(KEY_CHESTS, save.chestsOpened)
        put(KEY_REPLAY_DAY, save.replayDay)
        put(KEY_REPLAYS_TODAY, save.replaysToday)
        put(KEY_COUNTED_WINS, save.countedWins.joinToString(SEPARATOR))
        with(save.stats) {
            put(STAT + "wins", wins)
            put(STAT + "replays", replays)
            put(STAT + "hints", hintsUsed)
            put(STAT + "daily", dailyClaims)
            put(STAT + "coins", coinsEarned)
        }
    }

    fun decode(entries: Map<String, Any?>, economy: Economy): SaveData {
        val progress = Progress(
            entries.entries
                .filter { (key, value) -> key.startsWith(STARS) && value is Int }
                .associate { (key, value) -> key.removePrefix(STARS) to value as Int },
        )
        if (entries[KEY_VERSION] == null) return economy.newSave(progress)
        fun int(key: String) = (entries[key] as? Int ?: 0).coerceAtLeast(0)
        fun long(key: String) = entries[key] as? Long ?: DailyState.NEVER
        fun list(key: String) = (entries[key] as? String).orEmpty().split(SEPARATOR).filter { it.isNotEmpty() }
        return SaveData(
            progress = progress,
            coins = int(KEY_COINS),
            hintTokens = int(KEY_HINT_TOKENS),
            hints = list(KEY_HINTS).toSet(),
            daily = DailyState(long(KEY_DAILY_DAY), int(KEY_DAILY_STREAK)),
            claimedAchievements = list(KEY_ACHIEVEMENTS).toSet(),
            chestsOpened = int(KEY_CHESTS),
            stats = Stats(
                wins = int(STAT + "wins"),
                replays = int(STAT + "replays"),
                hintsUsed = int(STAT + "hints"),
                dailyClaims = int(STAT + "daily"),
                coinsEarned = int(STAT + "coins"),
            ),
            replayDay = long(KEY_REPLAY_DAY),
            replaysToday = int(KEY_REPLAYS_TODAY),
            countedWins = list(KEY_COUNTED_WINS),
        )
    }

    private const val SEPARATOR = ","
    private const val STARS = "stars/"
    private const val STAT = "stat/"
    private const val KEY_VERSION = "version"
    private const val KEY_COINS = "coins"
    private const val KEY_HINT_TOKENS = "hint_tokens"
    private const val KEY_HINTS = "hints"
    private const val KEY_DAILY_DAY = "daily_day"
    private const val KEY_DAILY_STREAK = "daily_streak"
    private const val KEY_ACHIEVEMENTS = "achievements"
    private const val KEY_CHESTS = "chests"
    private const val KEY_REPLAY_DAY = "replay_day"
    private const val KEY_REPLAYS_TODAY = "replays_today"
    private const val KEY_COUNTED_WINS = "counted_wins"
}
