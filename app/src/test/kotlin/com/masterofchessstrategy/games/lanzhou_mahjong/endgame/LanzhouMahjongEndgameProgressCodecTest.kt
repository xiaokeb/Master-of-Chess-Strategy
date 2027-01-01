package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.IOException
import java.time.LocalDate
import java.util.zip.CRC32
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class LanzhouMahjongEndgameProgressCodecTest {
    @Test fun lastTilePairPreservesFourteenClearsAndDailyAndAwardsOnlyOnce() {
        val codec = LanzhouMahjongEndgameProgressCodec
        val day = LocalDate.of(2027, 1, 1)
        val old = LanzhouMahjongEndgameProgress(14, LanzhouMahjongDailyEndgame(day, LanzhouMahjongEndgame.KEEP_WAITS))
        val restored = codec.decode(codec.encode(old))
        assertFalse(restored.isOpen(LanzhouMahjongEndgame.LAST_CLAIM))
        val result = restored.complete(LanzhouMahjongEndgame.LAST_PAIRS)
            .complete(LanzhouMahjongEndgame.LAST_CLAIM).complete(LanzhouMahjongEndgame.LAST_CLAIM)
        assertEquals(old.daily, result.selectDaily(day).daily)
        assertEquals(EndgameRewardTotals(16, 16, 160), codec.decode(codec.encode(result)).rewards)
    }

    @Test fun lockedKongPairExtendsTwelveWithoutDuplicateRewards() {
        val first = LanzhouMahjongEndgame.READY_KONG
        val second = LanzhouMahjongEndgame.KEEP_WAITS
        val old = LanzhouMahjongEndgameProgress(12)
        assertFalse(old.isOpen(second))
        val codec = LanzhouMahjongEndgameProgressCodec
        val result = codec.decode(codec.encode(old)).complete(first).complete(second).complete(second)
        assertEquals(EndgameRewardTotals(14, 14, 140), codec.decode(codec.encode(result)).rewards)
    }

    @Test fun threeSidedWaitsCycleWithoutChangingTheFirstDeal() {
        val cycle = generateSequence(ThreeSidedWait.MIDDLE) { it.next() }.take(4).map { it.tile }.toList()
        assertEquals(listOf(13, 10, 16, 13), cycle)
    }

    @Test fun threeSidedClaimKeepsPreviousDailyAndRequiresElevenClears() {
        val puzzle = LanzhouMahjongEndgame.THREE_SIDED
        assertFalse(LanzhouMahjongEndgameProgress(10).isOpen(puzzle))
        val day = LocalDate.ofEpochDay(10)
        val previous = LanzhouMahjongEndgameProgress(10).selectDaily(day)
            .complete(LanzhouMahjongEndgame.READY_PAIRS_CLAIM)
        val codec = LanzhouMahjongEndgameProgressCodec
        val restored = codec.decode(codec.encode(previous))
        assertEquals(previous, restored)
        val selected = previous.selectDaily(day.plusDays(1))
        assertEquals(puzzle, selected.daily?.puzzle)
        assertEquals(EndgameRewardTotals(12, 12, 120), selected.complete(puzzle).complete(puzzle).rewards)
    }

    @Test fun readyPairsClaimRequiresTenClearsAndRewardsOnce() {
        val puzzle = LanzhouMahjongEndgame.READY_PAIRS_CLAIM
        assertFalse(LanzhouMahjongEndgameProgress(9).isOpen(puzzle))
        val selected = LanzhouMahjongEndgameProgress(10).selectDaily(LocalDate.ofEpochDay(10))
        assertEquals(puzzle, selected.daily?.puzzle)
        val won = selected.complete(puzzle)
        assertEquals(EndgameRewardTotals(11, 11, 110), won.complete(puzzle).rewards)
        assertEquals(won, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(won)))
    }

    @Test fun readyClaimUnlocksAfterNineAndKeepsOldDailyChoice() {
        val tenth = LanzhouMahjongEndgame.READY_CLAIM
        val day = LocalDate.ofEpochDay(9)
        val before = LanzhouMahjongEndgameProgress(8).selectDaily(day)
        assertFalse(before.isOpen(tenth))
        val unlocked = before.complete(LanzhouMahjongEndgame.READY_SEVEN_PAIRS)
        assertEquals(before.daily, unlocked.selectDaily(day).daily)
        val selected = unlocked.selectDaily(day.plusDays(10))
        assertEquals(tenth, selected.daily?.puzzle)
        val won = selected.complete(tenth)
        assertEquals(EndgameRewardTotals(10, 10, 100), won.complete(tenth).rewards)
        assertEquals(won, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(won)))
    }

    @Test fun publishedFilePayloadsStayByteIdentical() {
        val formats = listOf(
            "LZEP\n1\n\nab1d8471\n",
            "LZEP\n1\ndiscard-win\ne4c05f6a\n",
            "LZEP\n1\ndiscard-win,seven-pairs\nf01b07b5\n",
            "LZEP\n1\ndiscard-win,seven-pairs,exposed-kong\n16d0c79b\n",
        )
        for ((count, original) in formats.withIndex()) {
            val bytes = original.toByteArray()
            val progress = LanzhouMahjongEndgameProgressCodec.decode(bytes)
            assertEquals(count, progress.completed)
            assertEquals(EndgameRewardTotals(count, count, count * 10), progress.rewards)
            assertArrayEquals(bytes, LanzhouMahjongEndgameProgressCodec.encode(progress))
        }
    }

    @Test fun skippedPrefixValidCrcBadCrcAndTrailingBytesAreRejected() {
        val invalid = listOf(
            "LZEP\n1\nseven-pairs\n55490506\n".toByteArray(),
            "LZEP\n1\ndiscard-win\n00000000\n".toByteArray(),
            "LZEP\n1\ndiscard-win\ne4c05f6a\n\n".toByteArray(),
            "LZEP\n2\ndiscard-win\ne4c05f6a\n".toByteArray(),
            byteArrayOf(), ByteArray(LanzhouMahjongEndgameProgressCodec.MAX_BYTES + 1),
        )
        for (bytes in invalid) assertThrows(IOException::class.java) { LanzhouMahjongEndgameProgressCodec.decode(bytes) }
    }

    @Test fun dailyStaysFixedAfterCompletionAndDoesNotAwardForOpening() {
        val date = LocalDate.ofEpochDay(-1)
        val first = LanzhouMahjongEndgame.DISCARD_WIN
        val selected = LanzhouMahjongEndgameProgress().selectDaily(date)
        assertEquals(LanzhouMahjongDailyEndgame(date, first), selected.daily)
        assertEquals(EndgameRewardTotals(), selected.rewards)
        assertEquals(selected, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(selected)))

        val clear = selected.complete(first)
        assertEquals(clear, clear.complete(first))
        assertEquals(clear, clear.selectDaily(date))
        val tomorrow = clear.selectDaily(LocalDate.ofEpochDay(1))
        assertEquals(LanzhouMahjongEndgame.SEVEN_PAIRS, tomorrow.daily?.puzzle)
        assertEquals(clear.rewards, tomorrow.rewards)
        assertEquals(tomorrow, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(tomorrow)))
    }

    @Test fun robKongUnlocksBeforeReadyRobKongAndKeepsTheDailyChoice() {
        val old = LanzhouMahjongEndgameProgress(6)
        val first = LanzhouMahjongEndgame.ROB_KONG
        val second = LanzhouMahjongEndgame.READY_ROB_KONG
        val day = LocalDate.ofEpochDay(6)
        assertThrows(IllegalArgumentException::class.java) { old.complete(second) }
        val seventh = old.selectDaily(day).complete(first)
        assertEquals(first, seventh.selectDaily(day).daily?.puzzle)
        val eighth = seventh.selectDaily(day.plusDays(1)).complete(second)
        assertEquals(second, eighth.daily?.puzzle)
        assertEquals(EndgameRewardTotals(8, 8, 80), eighth.complete(second).rewards)
        assertEquals(eighth, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(eighth)))
    }

    @Test fun eighthClearUnlocksReadyPairsAndPreservesTheSelectedDay() {
        val ninth = LanzhouMahjongEndgame.READY_SEVEN_PAIRS
        assertFalse(LanzhouMahjongEndgameProgress(7).isOpen(ninth))
        val selected = LanzhouMahjongEndgameProgress(8).selectDaily(LocalDate.ofEpochDay(8))
        assertEquals(ninth, selected.daily?.puzzle)
        val won = selected.complete(ninth)
        assertEquals(EndgameRewardTotals(9, 9, 90), won.complete(ninth).rewards)
        assertEquals(won, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(won)))
    }

    @Test fun appendedPuzzlesKeepOldPrefixAndDailyCannotSkipLockedStages() {
        val expanded = LanzhouMahjongEndgameProgress(3)
        val fourth = LanzhouMahjongEndgame.ADDED_KONG
        val fifth = LanzhouMahjongEndgame.READY_WIN
        val fourthDaily = expanded.selectDaily(LocalDate.ofEpochDay(3))
        assertEquals(fourth, fourthDaily.daily?.puzzle)
        val fifthDaily = fourthDaily.complete(fourth).selectDaily(LocalDate.ofEpochDay(4))
        assertEquals(fifth, fifthDaily.daily?.puzzle)
        val won = fifthDaily.complete(fifth)
        assertEquals(EndgameRewardTotals(5, 5, 50), won.rewards)
        val sixth = LanzhouMahjongEndgame.CONCEALED_KONG
        assertThrows(IllegalArgumentException::class.java) { fifthDaily.complete(sixth) }
        val daily = won.selectDaily(LocalDate.ofEpochDay(5))
        assertEquals(sixth, daily.daily?.puzzle)
        val all = daily.complete(sixth)
        assertEquals(EndgameRewardTotals(6, 6, 60), all.rewards)
        assertEquals(all, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(all)))
        assertEquals(won, LanzhouMahjongEndgameProgressCodec.decode(LanzhouMahjongEndgameProgressCodec.encode(won)))

        for (fields in listOf("2026-12-25\nready-win", "2026-02-31\ndiscard-win", "2026-12-25\nunknown")) {
            val body = "LZEP\n2\n\n$fields\n"
            val crc = CRC32().apply { update(body.toByteArray()) }.value.toString(16).padStart(8, '0')
            assertThrows(IOException::class.java) { LanzhouMahjongEndgameProgressCodec.decode("$body$crc\n".toByteArray()) }
        }
    }
}
