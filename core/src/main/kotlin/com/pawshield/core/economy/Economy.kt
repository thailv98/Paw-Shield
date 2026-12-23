package com.pawshield.core.economy

import com.pawshield.core.game.StarRating
import com.pawshield.core.level.LevelCatalog
import com.pawshield.core.progress.Progress

/** What winning a level paid, line by line. */
data class WinReward(
    val firstWin: Int = 0,
    val newStars: Int = 0,
    val starCoins: Int = 0,
    val perfect: Int = 0,
    val world: Reward = Reward(),
    val replay: Int = 0,
    /** A win of a completed level without new stars. */
    val isReplay: Boolean = false,
    /** The same attempt had already been counted, so nothing was paid. */
    val isDuplicate: Boolean = false,
    /** Achievements that became ready with this win. */
    val achievements: List<Achievement> = emptyList(),
) {
    val total: Reward get() = Reward(firstWin + starCoins + perfect + replay) + world
}

enum class HintResult {
    /** Bought earlier for this level; shown again for free. */
    ALREADY_OWNED,
    PAID_WITH_TOKEN,
    /** Given away, for example after several lost attempts. */
    FREE,
    PAID_WITH_COINS,
    NOT_ENOUGH_COINS,
}

/** Where the week of daily rewards stands. [day] is the index into the rewards that is next or was just claimed. */
data class DailyStatus(val day: Int, val claimedThisWeek: Int, val canClaim: Boolean)

data class ChestStatus(val starsCollected: Int, val starsNeeded: Int, val isReady: Boolean, val isLast: Boolean)

/**
 * The rules of the economy. Pure functions from one [SaveData] to the next, so every payment can be
 * tested and stored in one atomic step together with what it pays for.
 *
 * Days are counted as whole local days since an arbitrary start, such as the epoch day; only their
 * order matters.
 */
class Economy(val catalog: LevelCatalog, val config: EconomyConfig) {
    private val maxStars = catalog.levels.size * StarRating.MAX_STARS

    /** A fresh save. With [progress] from an older version, completed levels are paid for retroactively. */
    fun newSave(progress: Progress = Progress()): SaveData {
        var save = SaveData(progress = Progress(), coins = config.startingCoins)
        for (level in catalog.levels) {
            val stars = progress.starsFor(level.id)
            if (stars > 0) save = applyWin(save, level.id, stars, today = DailyState.NEVER).save
        }
        return save
    }

    // region Winning

    /** Records a win. [attempt] identifies one play of a level, so that a win is never paid twice. */
    fun win(save: SaveData, levelId: String, stars: Int, attempt: String, today: Long): Transaction<WinReward> {
        if (attempt in save.countedWins) return Transaction(save, WinReward(isDuplicate = true))
        val ready = readyAchievements(save)
        val result = applyWin(save, levelId, stars, today)
        val recent = (result.save.countedWins + attempt).takeLast(RECENT_WINS)
        val after = result.save.copy(countedWins = recent)
        val unlocked = readyAchievements(after).filter { it !in ready }
        return Transaction(after, result.result.copy(achievements = unlocked))
    }

    private fun applyWin(save: SaveData, levelId: String, stars: Int, today: Long): Transaction<WinReward> {
        require(stars in 1..StarRating.MAX_STARS) { "A win has 1 to ${StarRating.MAX_STARS} stars" }
        require(levelId in catalog) { "Unknown level $levelId" }
        val before = save.progress.starsFor(levelId)
        val progress = save.progress.with(levelId, stars)
        val newStars = (stars - before).coerceAtLeast(0)
        val world = catalog.worldOf(levelId)
        val worldIndex = catalog.worlds.indexOf(world)

        var reward = WinReward(
            firstWin = if (before == 0) config.firstWinCoins + worldIndex * config.firstWinCoinsPerWorld else 0,
            newStars = newStars,
            starCoins = newStars * config.coinsPerStar,
            perfect = if (stars == StarRating.MAX_STARS && before < StarRating.MAX_STARS) config.perfectBonus else 0,
            world = if (!save.progress.isCompleted(world) && progress.isCompleted(world)) config.worldBonus else Reward(),
        )
        val isReplay = before > 0 && newStars == 0
        var replayDay = save.replayDay
        var replaysToday = if (save.replayDay == today) save.replaysToday else 0
        reward = reward.copy(isReplay = isReplay)
        if (isReplay && replaysToday < config.replayRewardsPerDay) {
            reward = reward.copy(replay = config.replayCoins)
            replayDay = today
            replaysToday++
        }
        val stats = save.stats.copy(wins = save.stats.wins + 1, replays = save.stats.replays + if (isReplay) 1 else 0)
        val paid = pay(save.copy(progress = progress, stats = stats, replayDay = replayDay, replaysToday = replaysToday), reward.total)
        return Transaction(paid, reward)
    }

    /** Replay rewards still to be had today. */
    fun replaysLeft(save: SaveData, today: Long) =
        config.replayRewardsPerDay - if (save.replayDay == today) save.replaysToday else 0

    // endregion

    // region Hints

    fun canAffordHint(save: SaveData) = save.hintTokens > 0 || save.coins >= config.hintCost

    /** Whether the hint is free for someone who has just lost this many times in a row. */
    fun isHintFree(lossesInARow: Int) = config.freeHintAfterLosses in 1..lossesInARow

    /**
     * Buys the hint for a level. Nothing is taken unless the hint is actually unlocked. A [free]
     * hint costs nothing, as with [isHintFree].
     */
    fun buyHint(save: SaveData, levelId: String, free: Boolean = false): Transaction<HintResult> {
        require(levelId in catalog) { "Unknown level $levelId" }
        val bought = save.copy(hints = save.hints + levelId, stats = save.stats.copy(hintsUsed = save.stats.hintsUsed + 1))
        return when {
            levelId in save.hints -> Transaction(save, HintResult.ALREADY_OWNED)
            free -> Transaction(bought, HintResult.FREE)
            save.hintTokens > 0 -> Transaction(bought.copy(hintTokens = save.hintTokens - 1), HintResult.PAID_WITH_TOKEN)
            save.coins >= config.hintCost -> Transaction(bought.copy(coins = save.coins - config.hintCost), HintResult.PAID_WITH_COINS)
            else -> Transaction(save, HintResult.NOT_ENOUGH_COINS)
        }
    }

    // endregion

    // region Daily rewards

    fun dailyStatus(save: SaveData, today: Long): DailyStatus {
        val week = config.daily.size
        val (last, streak) = save.daily
        return when {
            last == DailyState.NEVER -> DailyStatus(0, 0, canClaim = true)
            // Also when the clock was turned back: nothing more until the day after the last claim.
            today <= last -> {
                val claimed = (streak - 1) % week + 1
                DailyStatus(claimed - 1, claimed, canClaim = false)
            }
            today == last + 1 -> DailyStatus(streak % week, streak % week, canClaim = true)
            // A day was missed: the week starts again.
            else -> DailyStatus(0, 0, canClaim = true)
        }
    }

    fun claimDaily(save: SaveData, today: Long): Transaction<Reward?> {
        val status = dailyStatus(save, today)
        if (!status.canClaim) return Transaction(save, null)
        val reward = config.daily[status.day]
        val streak = if (status.day == 0) 1 else save.daily.streak + 1
        val claimed = save.copy(
            daily = DailyState(today, streak),
            stats = save.stats.copy(dailyClaims = save.stats.dailyClaims + 1),
        )
        return Transaction(pay(claimed, reward), reward)
    }

    // endregion

    // region Star chests

    fun chestStatus(save: SaveData): ChestStatus {
        val stars = totalStars(save.progress)
        val needed = (save.chestsOpened + 1) * config.starsPerChest
        val isLast = needed + config.starsPerChest > maxStars
        return ChestStatus(stars, needed, stars >= needed && needed <= maxStars, isLast)
    }

    fun openChest(save: SaveData): Transaction<Reward?> {
        if (!chestStatus(save).isReady) return Transaction(save, null)
        return Transaction(pay(save.copy(chestsOpened = save.chestsOpened + 1), config.chest), config.chest)
    }

    // endregion

    // region Achievements

    fun achievements(save: SaveData): List<AchievementProgress> = config.achievements.map {
        val value = valueOf(save, it.metric)
        val status = when {
            it.id in save.claimedAchievements -> AchievementStatus.CLAIMED
            value >= it.target -> AchievementStatus.READY
            else -> AchievementStatus.LOCKED
        }
        AchievementProgress(it, value, status)
    }

    fun claimAchievement(save: SaveData, id: String): Transaction<Reward?> {
        val ready = achievements(save).firstOrNull { it.achievement.id == id && it.status == AchievementStatus.READY }
            ?: return Transaction(save, null)
        val reward = ready.achievement.reward
        return Transaction(pay(save.copy(claimedAchievements = save.claimedAchievements + id), reward), reward)
    }

    private fun readyAchievements(save: SaveData) =
        achievements(save).filter { it.status == AchievementStatus.READY }.map { it.achievement }

    private fun valueOf(save: SaveData, metric: Metric): Int = when (metric) {
        Metric.LEVELS_COMPLETED -> catalog.levels.count { save.progress.isCompleted(it.id) }
        Metric.STARS -> totalStars(save.progress)
        Metric.PERFECT_LEVELS -> catalog.levels.count { save.progress.starsFor(it.id) == StarRating.MAX_STARS }
        Metric.WORLDS_COMPLETED -> catalog.worlds.count { save.progress.isCompleted(it) }
        Metric.WINS -> save.stats.wins
        Metric.REPLAYS -> save.stats.replays
        Metric.HINTS_USED -> save.stats.hintsUsed
        Metric.DAILY_CLAIMS -> save.stats.dailyClaims
        Metric.COINS_EARNED -> save.stats.coinsEarned
    }

    // endregion

    fun totalStars(progress: Progress) = catalog.worlds.sumOf(progress::starsIn)

    private fun pay(save: SaveData, reward: Reward) = if (reward.isEmpty) save else save.copy(
        coins = save.coins + reward.coins,
        hintTokens = save.hintTokens + reward.hints,
        stats = save.stats.copy(coinsEarned = save.stats.coinsEarned + reward.coins),
    )

    private companion object {
        /** More than anyone can win while one of them is still being saved. */
        const val RECENT_WINS = 20
    }
}
