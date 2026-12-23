package com.pawshield.core

import com.pawshield.core.economy.AchievementStatus
import com.pawshield.core.economy.DailyState
import com.pawshield.core.economy.Economy
import com.pawshield.core.economy.HintResult
import com.pawshield.core.economy.Reward
import com.pawshield.core.economy.SaveCodec
import com.pawshield.core.economy.SaveData
import com.pawshield.core.progress.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomyTest {
    private val levels = testLevels()
    private val economy: Economy = levels.economy
    private val config = economy.config
    private val ids = levels.catalog.levels.map { it.id }
    private val start = economy.newSave()
    private var attempts = 0

    private fun SaveData.win(index: Int, stars: Int, today: Long = DAY) =
        economy.win(this, ids[index], stars, "attempt ${attempts++}", today)

    @Test
    fun `a new player has the starting coins and nothing else`() {
        assertEquals(config.startingCoins, start.coins)
        assertEquals(0, start.hintTokens)
        assertTrue(economy.canAffordHint(start))
    }

    @Test
    fun `a first win pays for the level and each star`() {
        val (save, reward) = start.win(0, 2)
        assertEquals(config.firstWinCoins, reward.firstWin)
        assertEquals(2 * config.coinsPerStar, reward.starCoins)
        assertEquals(0, reward.perfect)
        assertEquals(start.coins + reward.total.coins, save.coins)
        assertEquals(2, save.progress.starsFor(ids[0]))
    }

    @Test
    fun `later worlds pay more for a first win`() {
        val (_, reward) = start.win(20, 1)
        assertEquals(config.firstWinCoins + 2 * config.firstWinCoinsPerWorld, reward.firstWin)
    }

    @Test
    fun `improving a level pays only for the new stars`() {
        val first = start.win(0, 1).save
        val (better, reward) = first.win(0, 3)
        assertEquals(0, reward.firstWin)
        assertEquals(2, reward.newStars)
        assertEquals(2 * config.coinsPerStar, reward.starCoins)
        assertEquals(config.perfectBonus, reward.perfect)
        val (_, again) = better.win(0, 3)
        assertEquals(0, again.starCoins + again.perfect + again.firstWin)
    }

    @Test
    fun `replays pay a little, a limited number of times a day`() {
        var save = start.win(0, 3).save
        repeat(config.replayRewardsPerDay) {
            val (next, reward) = save.win(0, 2)
            assertEquals(config.replayCoins, reward.replay)
            assertEquals(config.replayCoins, next.coins - save.coins)
            assertEquals(3, next.progress.starsFor(ids[0]))
            save = next
        }
        assertEquals(0, economy.replaysLeft(save, DAY))
        assertEquals(0, save.win(0, 3).result.total.coins)
        assertEquals(config.replayCoins, save.win(0, 3, today = DAY + 1).result.replay)
    }

    @Test
    fun `the same attempt is never paid twice`() {
        val (save, reward) = economy.win(start, ids[0], 3, "attempt", DAY)
        val (again, duplicate) = economy.win(save, ids[0], 3, "attempt", DAY)
        assertTrue(duplicate.isDuplicate)
        assertSame(save, again)
        assertTrue(reward.total.coins > 0)
    }

    @Test
    fun `completing a world pays a bonus once`() {
        var save = start
        for (i in 0 until 9) save = save.win(i, 1).save
        val (done, reward) = save.win(9, 1)
        assertEquals(config.worldBonus, reward.world)
        assertEquals(save.hintTokens + config.worldBonus.hints, done.hintTokens)
        assertEquals(Reward(), done.win(9, 2).result.world)
    }

    @Test
    fun `a hint costs coins once and only when it can be paid`() {
        val (bought, result) = economy.buyHint(start, ids[0])
        assertEquals(HintResult.PAID_WITH_COINS, result)
        assertEquals(start.coins - config.hintCost, bought.coins)
        assertTrue(ids[0] in bought.hints)
        val (again, owned) = economy.buyHint(bought, ids[0])
        assertEquals(HintResult.ALREADY_OWNED, owned)
        assertSame(bought, again)

        val poor = bought.copy(coins = config.hintCost - 1)
        val (unchanged, refused) = economy.buyHint(poor, ids[1])
        assertEquals(HintResult.NOT_ENOUGH_COINS, refused)
        assertSame(poor, unchanged)
        assertFalse(economy.canAffordHint(poor))
    }

    @Test
    fun `free hints are used before coins`() {
        val save = start.copy(hintTokens = 1)
        val (bought, result) = economy.buyHint(save, ids[0])
        assertEquals(HintResult.PAID_WITH_TOKEN, result)
        assertEquals(save.coins, bought.coins)
        assertEquals(0, bought.hintTokens)
    }

    @Test
    fun `after a few losses in a row the hint is free`() {
        assertFalse(economy.isHintFree(config.freeHintAfterLosses - 1))
        assertTrue(economy.isHintFree(config.freeHintAfterLosses))
        val poor = start.copy(coins = 0)
        val (bought, result) = economy.buyHint(poor, ids[0], free = true)
        assertEquals(HintResult.FREE, result)
        assertEquals(0, bought.coins)
        assertTrue(ids[0] in bought.hints)
    }

    @Test
    fun `daily rewards follow a week of consecutive days`() {
        var save = start
        for (day in 0 until config.daily.size) {
            val status = economy.dailyStatus(save, DAY + day)
            assertEquals(day, status.day)
            assertTrue(status.canClaim)
            val (next, reward) = economy.claimDaily(save, DAY + day)
            assertEquals(config.daily[day], reward)
            assertEquals(save.coins + reward!!.coins, next.coins)
            save = next
        }
        // The week starts again.
        assertEquals(0, economy.dailyStatus(save, DAY + config.daily.size).day)
        assertEquals(config.daily[0], economy.claimDaily(save, DAY + config.daily.size).result)
        assertEquals(config.daily.size, save.stats.dailyClaims)
    }

    @Test
    fun `a daily reward is claimed once per day`() {
        val (save, reward) = economy.claimDaily(start, DAY)
        assertEquals(config.daily[0], reward)
        val status = economy.dailyStatus(save, DAY)
        assertFalse(status.canClaim)
        assertEquals(1, status.claimedThisWeek)
        val (again, nothing) = economy.claimDaily(save, DAY)
        assertNull(nothing)
        assertSame(save, again)
    }

    @Test
    fun `missing a day starts the week again`() {
        val save = economy.claimDaily(economy.claimDaily(start, DAY).save, DAY + 1).save
        assertEquals(2, economy.dailyStatus(save, DAY + 2).day)
        val late = economy.dailyStatus(save, DAY + 3)
        assertEquals(0, late.day)
        assertTrue(late.canClaim)
        assertEquals(1, economy.claimDaily(save, DAY + 3).save.daily.streak)
    }

    @Test
    fun `turning the clock back gives nothing extra`() {
        val save = economy.claimDaily(start, DAY).save
        assertFalse(economy.dailyStatus(save, DAY - 5).canClaim)
        assertSame(save, economy.claimDaily(save, DAY - 5).save)
        assertTrue(economy.dailyStatus(save, DAY + 1).canClaim)
    }

    @Test
    fun `a chest opens for every few stars`() {
        var save = start
        for (i in 0 until 3) save = save.win(i, 3).save
        assertFalse(economy.chestStatus(save).isReady)
        assertNull(economy.openChest(save).result)
        save = save.win(3, 1).save
        assertTrue(economy.chestStatus(save).isReady)
        val (opened, reward) = economy.openChest(save)
        assertEquals(config.chest, reward)
        assertFalse(economy.chestStatus(opened).isReady)
        assertEquals(2 * config.starsPerChest, economy.chestStatus(opened).starsNeeded)
    }

    @Test
    fun `achievements become ready and are claimed once`() {
        val (save, reward) = start.win(0, 3)
        assertTrue(reward.achievements.any { it.id == "first_shield" })
        val first = economy.achievements(save).first { it.achievement.id == "first_shield" }
        assertEquals(AchievementStatus.READY, first.status)
        val (claimed, paid) = economy.claimAchievement(save, "first_shield")
        assertEquals(first.achievement.reward, paid)
        assertEquals(save.coins + paid!!.coins, claimed.coins)
        assertEquals(AchievementStatus.CLAIMED, economy.achievements(claimed).first { it.achievement.id == "first_shield" }.status)
        assertNull(economy.claimAchievement(claimed, "first_shield").result)
        assertNull(economy.claimAchievement(claimed, "levels_50").result)
        assertTrue(claimed.win(1, 1).result.achievements.none { it.id == "first_shield" })
    }

    @Test
    fun `every achievement can be reached`() {
        var save = start
        for (day in 0 until 7) save = economy.claimDaily(save, DAY + day).save
        for (i in ids.indices) save = save.win(i, 3).save
        repeat(10) { save = save.win(0, 3).save }
        save = economy.buyHint(save, ids[0]).save
        for (item in economy.achievements(save)) save = economy.claimAchievement(save, item.achievement.id).save
        assertTrue(economy.achievements(save).all { it.status == AchievementStatus.CLAIMED })
    }

    @Test
    fun `the save survives storage unchanged`() {
        var save = start.win(0, 3).save.win(1, 2).save
        save = economy.claimDaily(save, DAY).save
        save = economy.buyHint(save, ids[2]).save
        save = economy.claimAchievement(save, "first_shield").save.copy(hintTokens = 2, chestsOpened = 1)
        assertEquals(save, SaveCodec.decode(SaveCodec.encode(save), economy))
        assertEquals(start, SaveCodec.decode(SaveCodec.encode(start), economy))
    }

    @Test
    fun `an old save keeps its stars and is paid for them`() {
        val old = mapOf<String, Any>("stars/${ids[0]}" to 3, "stars/${ids[1]}" to 1)
        val save = SaveCodec.decode(old, economy)
        assertEquals(Progress(mapOf(ids[0] to 3, ids[1] to 1)), save.progress)
        val expected = config.startingCoins + 2 * config.firstWinCoins + 4 * config.coinsPerStar + config.perfectBonus
        assertEquals(expected, save.coins)
        assertEquals(DailyState(), save.daily)
    }

    @Test
    fun `nothing is paid for a broken or unknown save`() {
        val save = SaveCodec.decode(mapOf("version" to 1, "coins" to -50, "stars/nowhere" to 3), economy)
        assertEquals(0, save.coins)
        assertEquals(0, economy.newSave(Progress(mapOf("nowhere" to 3))).progress.starsByLevel.size)
    }

    private companion object {
        const val DAY = 20_000L
    }
}
