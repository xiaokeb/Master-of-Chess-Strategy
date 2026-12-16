package com.masterofchessstrategy.games.tiger_goat.endgame

import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.IOException
import java.time.LocalDate
import java.util.zip.CRC32
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class TigerGoatDailyEndgameTest {
    private val first = TigerGoatEndgamePuzzle.FINAL_CAPTURE
    private val second = TigerGoatEndgamePuzzle.CLOSE_ESCAPE
    private val third = TigerGoatEndgamePuzzle.TURNING_DOUBLE_CAPTURE

    @Test fun firstOpenKeepsTheSameChoiceUntilTheLocalDateChanges() {
        val date = LocalDate.ofEpochDay(1)
        val opened = TigerGoatEndgameProgress().selectDaily(date)
        assertEquals(TigerGoatDailyEndgame(date, first), opened.daily)
        assertFalse(opened.isComplete(first))
        val advanced = opened.complete(first).complete(second)
        assertEquals(advanced, advanced.selectDaily(date))

        val tomorrow = date.plusDays(1)
        val updated = advanced.selectDaily(tomorrow)
        assertEquals(TigerGoatDailyEndgame(tomorrow, third), updated.daily)
        assertEquals(2, updated.completed)
        assertFalse(updated.isComplete(third))
    }

    @Test fun noDailySelectionKeepsReleasedV1BytesAndDailyOnlyUsesV2() {
        val old = "544745500a310a66696e616c2d636170747572652c636c6f73652d6573636170650a34636335623538390a".hexToByteArray()
        val prior = TigerGoatEndgameProgressCodec.decode(old)
        assertEquals(TigerGoatEndgameProgress(2), prior)
        assertArrayEquals(old, TigerGoatEndgameProgressCodec.encode(prior))

        val dailyOnly = TigerGoatEndgameProgress().selectDaily(LocalDate.of(2026, 12, 6))
        val encoded = TigerGoatEndgameProgressCodec.encode(dailyOnly)
        assertArrayEquals(wire("TGEP\n2\n\n2026-12-06\nfinal-capture\n"), encoded)
        assertEquals(dailyOnly, TigerGoatEndgameProgressCodec.decode(encoded))
    }

    @Test fun v2RejectsBadDatesUnknownAndLockedPuzzlesEvenWithValidCrc() {
        for (payload in listOf(
            "TGEP\n2\n\n2026-02-30\nfinal-capture\n",
            "TGEP\n2\n\n2026-12-06\nunknown\n",
            "TGEP\n2\n\n2026-12-06\nclose-escape\n",
            "TGEP\n2\nclose-escape\n2026-12-06\nfinal-capture\n",
        )) {
            assertThrows(IOException::class.java) { TigerGoatEndgameProgressCodec.decode(wire(payload)) }
        }
    }

    @Test fun firstClearRewardsSurviveV1AndV2WithoutCountingDailySelectionOrReplay() {
        val date = LocalDate.of(2026, 12, 6)
        val dailyOnly = TigerGoatEndgameProgress().selectDaily(date)
        assertEquals(EndgameRewardTotals(), roundTrip(dailyOnly).endgameRewards)

        val firstClear = roundTrip(dailyOnly.complete(first))
        assertEquals(EndgameRewardTotals(1, 1, 10), firstClear.endgameRewards)
        val replay = firstClear.complete(first).selectDaily(date.plusDays(1))
        assertEquals(firstClear.endgameRewards, roundTrip(replay).endgameRewards)

        val prior = roundTrip(TigerGoatEndgameProgress(2))
        assertEquals(EndgameRewardTotals(2, 2, 20), prior.endgameRewards)
        assertEquals(EndgameRewardTotals(3, 3, 30), roundTrip(prior.complete(third)).endgameRewards)
    }

    private fun roundTrip(progress: TigerGoatEndgameProgress) =
        TigerGoatEndgameProgressCodec.decode(TigerGoatEndgameProgressCodec.encode(progress))

    private fun wire(payload: String): ByteArray {
        val crc = CRC32().apply { update(payload.toByteArray()) }.value.toString(16).padStart(8, '0')
        return "$payload$crc\n".toByteArray()
    }
}
