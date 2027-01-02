package com.masterofchessstrategy.games.tiger_goat.endgame

import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.time.LocalDate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TigerGoatEndgameChallengesTest {
    private val first = TigerGoatEndgamePuzzle.FINAL_CAPTURE
    private val second = TigerGoatEndgamePuzzle.CLOSE_ESCAPE
    private val third = TigerGoatEndgamePuzzle.TURNING_DOUBLE_CAPTURE
    private val fourth = TigerGoatEndgamePuzzle.TRIPLE_CAPTURE_PIVOT
    private val fifth = TigerGoatEndgamePuzzle.QUADRUPLE_CAPTURE_SWEEP

    private val sixth = TigerGoatEndgamePuzzle.PLACE_LAST_EXIT
    private val seventh = TigerGoatEndgamePuzzle.PLACE_SHARED_EXIT
    private val eighth = TigerGoatEndgamePuzzle.MOUNTAIN_DIAGONAL
    private val forced = listOf(TigerGoatEndgamePuzzle.BOTTOM_EDGE, TigerGoatEndgamePuzzle.CORNER_TRAP,
        TigerGoatEndgamePuzzle.SOUTH_TRAP, TigerGoatEndgamePuzzle.LEFT_ESCAPE,
        TigerGoatEndgamePuzzle.RIGHT_CORNER, TigerGoatEndgamePuzzle.DOUBLE_RETREAT)

    private val hard = listOf(TigerGoatEndgamePuzzle.TWIN_FORK, TigerGoatEndgamePuzzle.MOUNTAIN_DROP,
        TigerGoatEndgamePuzzle.SIX_JUMPS)
    private val blockades = listOf(TigerGoatEndgamePuzzle.MOUNTAIN_GATE, TigerGoatEndgamePuzzle.LOWER_CORNER,
        TigerGoatEndgamePuzzle.NORTH_EDGE, TigerGoatEndgamePuzzle.CROSS_BLOCK, TigerGoatEndgamePuzzle.CORNER_RELAY,
        TigerGoatEndgamePuzzle.NORTH_CHASE)
    private val master = listOf(TigerGoatEndgamePuzzle.SEVEN_JUMPS, TigerGoatEndgamePuzzle.EIGHT_JUMPS)
    private val bait = listOf(TigerGoatEndgamePuzzle.SOUTH_BAIT, TigerGoatEndgamePuzzle.NORTH_BAIT,
        TigerGoatEndgamePuzzle.EDGE_BAIT)

    @Test fun masterBlockadesPreserveTheNineteenPuzzleProgressAndDaily() {
        val codec = TigerGoatEndgameProgressCodec
        val old = TigerGoatEndgameProgress(19, TigerGoatDailyEndgame(LocalDate.ofEpochDay(18), master.last()), inheritedMasters = 2)
        var progress = codec.decode(codec.encode(old))
        assertEquals(old, progress)
        assertEquals(bait, TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.GOAT_BLOCKADE,
            TigerGoatEndgameChapter.MASTER))
        blockades.forEach { progress = progress.complete(it) }
        bait.forEachIndexed { index, puzzle ->
            assertEquals(bait.take(index + 1), TigerGoatEndgameChallenges.randomPool(bait, progress))
            progress = codec.decode(codec.encode(progress.complete(puzzle))).complete(puzzle)
            assertEquals(old.daily, progress.daily)
            assertEquals(EndgameRewardTotals(26 + index, 26 + index, 850 + 80 * index), progress.endgameRewards)
        }
    }

    @Test fun advancedChainsKeepLegacyDailyAndUnlockInOrder() {
        val codec = TigerGoatEndgameProgressCodec
        val date = LocalDate.ofEpochDay(13)
        val old = TigerGoatEndgameProgress(14).selectDaily(date)
        var progress = codec.decode(codec.encode(old))
        assertEquals(EndgameRewardTotals(14, 14, 250), progress.endgameRewards)
        assertEquals(hard + blockades, TigerGoatEndgameChallenges.catalog(null, TigerGoatEndgameChapter.HARD))
        assertEquals(master + bait, TigerGoatEndgameChallenges.catalog(null, TigerGoatEndgameChapter.MASTER))
        val levels = hard + blockades + master
        levels.forEachIndexed { index, level ->
            assertEquals(levels.take(index + 1), TigerGoatEndgameChallenges.randomPool(levels, progress))
            val saved = progress.complete(level)
            progress = codec.decode(codec.encode(saved)).complete(level).selectDaily(date)
            assertEquals(old.daily, progress.daily)
            val score = listOf(290, 330, 370, 410, 450, 490, 530, 570, 610, 690, 770)[index]
            assertEquals(EndgameRewardTotals(15 + index, 15 + index, score), progress.endgameRewards)
        }
    }

    @Test fun chapterAndThemeRestrictRandomUntilTheMainlineReachesEachPuzzle() {
        val simple = TigerGoatEndgameChapter.SIMPLE
        val medium = TigerGoatEndgameChapter.MEDIUM
        val tiger = TigerGoatEndgameTheme.TIGER_CAPTURE
        val goat = TigerGoatEndgameTheme.GOAT_BLOCKADE
        assertEquals(listOf(first, second, third), TigerGoatEndgameChallenges.catalog(null, simple))
        assertEquals(listOf(first, third), TigerGoatEndgameChallenges.catalog(tiger, simple))
        assertEquals(listOf(second), TigerGoatEndgameChallenges.catalog(goat, simple))
        val chains = TigerGoatEndgameChallenges.catalog(tiger, medium)
        assertEquals(listOf(fourth, fifth), chains)
        assertEquals(listOf(sixth, seventh, eighth) + forced, TigerGoatEndgameChallenges.catalog(goat, medium))
        for (count in 0..TigerGoatEndgamePuzzle.entries.size) {
            val expected = chains.filter { it.ordinal <= count }
            assertEquals(expected, TigerGoatEndgameChallenges.randomPool(chains, TigerGoatEndgameProgress(count)))
        }
    }

    @Test fun catalogsKeepMainlineOrderAndMembership() {
        assertEquals(listOf(first, second, third, fourth, fifth, sixth, seventh, eighth) + forced + hard + blockades + master + bait,
            TigerGoatEndgameChallenges.catalog(null))
        assertEquals(forced + blockades + bait, TigerGoatEndgameChallenges.mainline.filter { it.forcedTigerStep })
        assertEquals(bait, TigerGoatEndgamePuzzle.entries.filter { it.allowsTigerCapture })
        val tiger = TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.TIGER_CAPTURE)
        assertEquals(listOf(first, third, fourth, fifth) + hard + master, tiger)
        assertEquals(listOf(1, 3, 4, 5, 15, 16, 17, 18, 19), tiger.map { it.ordinal + 1 })
        assertEquals(listOf(second, sixth, seventh, eighth) + forced + blockades + bait, TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.GOAT_BLOCKADE))
    }

    @Test fun randomPoolIntersectsThemeAndUnlocksWithoutDroppingCompletedPuzzles() {
        val all = TigerGoatEndgameChallenges.catalog(null)
        val tiger = TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.TIGER_CAPTURE)
        val goat = TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.GOAT_BLOCKADE)
        assertEquals(listOf(first), TigerGoatEndgameChallenges.randomPool(all, TigerGoatEndgameProgress()))
        assertEquals(emptyList<TigerGoatEndgamePuzzle>(), TigerGoatEndgameChallenges.randomPool(goat, TigerGoatEndgameProgress()))
        assertEquals(listOf(first), TigerGoatEndgameChallenges.randomPool(tiger, TigerGoatEndgameProgress(1)))
        assertEquals(listOf(second), TigerGoatEndgameChallenges.randomPool(goat, TigerGoatEndgameProgress(1)))
        assertEquals(listOf(first, third), TigerGoatEndgameChallenges.randomPool(tiger, TigerGoatEndgameProgress(2)))
        assertEquals(listOf(first, second, third, fourth), TigerGoatEndgameChallenges.randomPool(all, TigerGoatEndgameProgress(3)))
    }

    @Test fun previousFiveClearsUnlockGoatPlacementsWithoutChangingDailyOrRewards() {
        val goats = TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.GOAT_BLOCKADE)
        val date = LocalDate.ofEpochDay(4)
        val previous = TigerGoatEndgameProgress(5).selectDaily(date)
        val saved = TigerGoatEndgameProgressCodec.encode(previous)
        var progress = TigerGoatEndgameProgressCodec.decode(saved)
        assertArrayEquals(saved, TigerGoatEndgameProgressCodec.encode(progress))
        assertEquals(fifth, progress.daily?.puzzle)
        assertEquals(listOf(second, sixth), TigerGoatEndgameChallenges.randomPool(goats, progress))
        assertFalse(progress.isOpen(seventh))
        (listOf(sixth, seventh, eighth) + forced).forEachIndexed { index, level ->
            assertTrue(progress.isOpen(level))
            progress = progress.complete(level)
            assertEquals(progress, progress.complete(level).selectDaily(date))
            assertEquals(EndgameRewardTotals(6 + index, 6 + index, 90 + 20 * index), progress.endgameRewards)
            assertEquals(progress, TigerGoatEndgameProgressCodec.decode(TigerGoatEndgameProgressCodec.encode(progress)))
        }
        assertEquals(goats - (blockades + bait).toSet(), TigerGoatEndgameChallenges.randomPool(goats, progress))
    }

    @Test fun completedSimpleChapterKeepsLegacyBytesAndUnlocksTheFirstMediumPuzzle() {
        val legacy = "544745500a310a66696e616c2d636170747572652c636c6f73652d6573636170652c7475726e696e672d646f75626c652d636170747572650a39366366336635390a".hexToByteArray()
        val loaded = TigerGoatEndgameProgressCodec.decode(legacy)
        assertArrayEquals(legacy, TigerGoatEndgameProgressCodec.encode(loaded))
        assertEquals(TigerGoatEndgameProgress(3), loaded)
        assertTrue(loaded.isOpen(fourth))
        assertFalse(loaded.isOpen(fifth))
    }

    @Test fun unlockedMediumDailyAndFirstClearRewardsRoundTrip() {
        val date = LocalDate.ofEpochDay(3)
        val daily = TigerGoatEndgameProgress(3).selectDaily(date)
        assertEquals(fourth, daily.daily?.puzzle)
        assertEquals(EndgameRewardTotals(3, 3, 30), daily.endgameRewards)
        val fourthClear = daily.complete(fourth)
        assertEquals(fourthClear, fourthClear.selectDaily(date))
        assertEquals(fourthClear, fourthClear.complete(fourth))
        assertEquals(EndgameRewardTotals(4, 4, 50), fourthClear.endgameRewards)
        val allComplete = fourthClear.complete(fifth)
        assertEquals(EndgameRewardTotals(5, 5, 70), allComplete.endgameRewards)
        assertEquals(allComplete, TigerGoatEndgameProgressCodec.decode(TigerGoatEndgameProgressCodec.encode(allComplete)))
    }
}
