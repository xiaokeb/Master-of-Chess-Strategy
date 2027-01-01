package com.masterofchessstrategy.games.tiger_goat.endgame

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TigerGoatDailyRotationTest {

    @Test
    fun `daily selection covers all unlocked puzzles without repetition`() {
        val totalEntries = TigerGoatEndgameChallenges.mainline.size

        for (completed in 0..totalEntries) {
            val unlockedCount = minOf(completed + 1, totalEntries)
            val expectedSelections = TigerGoatEndgameChallenges.mainline.take(unlockedCount)
            val startDate = LocalDate.ofEpochDay(-1)

            var progress = TigerGoatEndgameProgress(completed = completed)
            val selectedPuzzles = mutableListOf<TigerGoatEndgamePuzzle>()

            for (day in 0 until unlockedCount) {
                val date = startDate.plusDays(day.toLong())
                progress = progress.selectDaily(date)

                val daily = progress.daily
                require(daily != null) { "daily should not be null after selectDaily" }
                assertEquals(date, daily.date)

                selectedPuzzles.add(daily.puzzle)
            }

            assertEquals(
                "Each day should select a distinct puzzle",
                unlockedCount,
                selectedPuzzles.toSet().size
            )
            assertEquals(
                "Selected puzzles should cover all unlocked entries",
                expectedSelections.toSet(),
                selectedPuzzles.toSet()
            )
        }
    }

    @Test
    fun `encode decode preserves daily selection and rewards`() {
        val totalEntries = TigerGoatEndgameChallenges.mainline.size

        for (completed in 0..totalEntries) {
            val unlockedCount = minOf(completed + 1, totalEntries)
            val startDate = LocalDate.ofEpochDay(-1)

            var progress = TigerGoatEndgameProgress(completed = completed)
            for (day in 0 until unlockedCount) {
                val date = startDate.plusDays(day.toLong())
                progress = progress.selectDaily(date)

                val daily = progress.daily!!
                val bytes = TigerGoatEndgameProgressCodec.encode(progress)
                val restored = TigerGoatEndgameProgressCodec.decode(bytes)

                assertEquals(progress.endgameRewards, restored.endgameRewards)

                assertEquals(progress.daily, restored.daily)

                // 通关后可选题池扩大，重新打开当天挑战仍应保持原题。
                if (completed < totalEntries) {
                    val nextPuzzle = TigerGoatEndgameChallenges.mainline[completed]
                    val afterComplete = restored.complete(nextPuzzle)
                    val saved = TigerGoatEndgameProgressCodec.encode(afterComplete)
                    val reopened = TigerGoatEndgameProgressCodec.decode(saved).selectDaily(date)
                    assertEquals(completed + 1, reopened.completed)
                    assertEquals(daily, reopened.daily)
                    assertEquals(afterComplete.endgameRewards, reopened.endgameRewards)
                    assertEquals(reopened, reopened.complete(nextPuzzle))
                }
                progress = restored
            }
        }
    }
}
