package com.masterofchessstrategy.games.competition_mahjong.challenge

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import com.masterofchessstrategy.game.ChineseChessSoundCue
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import kotlin.random.Random

class CompetitionMahjongChallengeViewModelTest {
    private class MemoryRepository(
        var progress: CompetitionMahjongChallengeProgress = CompetitionMahjongChallengeProgress(),
    ) : CompetitionMahjongChallengeProgressRepository {
        var failSelect = false
        var failComplete = false
        val selectedIds = mutableListOf<String>()
        val dailyAttempts = mutableListOf<Pair<LocalDate, String>>()
        override suspend fun load() = progress
        override suspend fun select(id: String, mode: CompetitionMahjongChallengeMode): CompetitionMahjongChallengeProgress {
            selectedIds += id
            if (failSelect) { failSelect = false; throw IOException("selection failure") }
            return progress.select(id, mode).also { progress = it }
        }
        override suspend fun selectDaily(date: LocalDate, id: String): CompetitionMahjongChallengeProgress {
            dailyAttempts += date to id
            if (failSelect) { failSelect = false; throw IOException("selection failure") }
            return progress.selectDaily(date, id).also { progress = it }
        }
        override suspend fun complete(id: String): CompetitionMahjongChallengeProgress {
            if (failComplete) { failComplete = false; throw IOException("completion failure") }
            return progress.complete(id).also { progress = it }
        }
    }

    private class Harness(initial: CompetitionMahjongChallengeProgress = CompetitionMahjongChallengeProgress()) {
        val repository = MemoryRepository(initial)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var date = LocalDate.of(2026, 10, 15)
        val game = CompetitionMahjongChallengeViewModel(repository, scope, Dispatchers.Unconfined,
            today = { date }, random = Random(7))
        suspend fun ready() = withTimeout(2_000) { game.state.first { !it.loading && it.exercise != null } }
        fun close() = scope.cancel()
    }

    @Test fun loadWrongAnswerAndCorrectCompletionUnlockExactlyOneQuestion() = runBlocking {
        val harness = Harness()
        try {
            var state = harness.ready()
            assertEquals("seven-plus-flowers", state.exercise!!.challenge.id)
            harness.game.answer("a").join()
            state = harness.game.state.value
            assertFalse(state.exercise!!.completed)
            assertTrue(state.completedIds.isEmpty())

            harness.game.answer("b").join()
            state = harness.game.state.value
            assertTrue(state.exercise!!.completed)
            assertEquals(setOf("seven-plus-flowers"), state.completedIds)
            assertTrue(state.isUnlocked("last-wall-self-draw"))
            assertFalse(state.needsSave)
        } finally { harness.close() }
    }

    @Test fun soundBelongsOnlyToTheLiveAttemptAndNeverReplaysOnReload() = runBlocking {
        val harness = Harness()
        val game = harness.game
        val cues = mutableListOf<ChineseChessSoundCue>()
        try {
            harness.ready()
            val listener = harness.scope.launch { game.sounds.collect { cues.add(it) } }
            game.answer("a").join()
            game.answer("b").join()
            game.answer("b").join()
            game.reset().join()
            game.answer("b").join()
            game.reload().join()
            assertEquals(listOf(ChineseChessSoundCue.DEFEAT, ChineseChessSoundCue.VICTORY,
                ChineseChessSoundCue.VICTORY), cues)
            listener.cancelAndJoin()
            game.answer("a").join()
            harness.scope.launch { game.sounds.collect { cues.add(it) } }
            assertEquals(3, cues.size)
        } finally { harness.close() }
    }

    @Test fun completionSaveFailureKeepsSolvedQuestionForExplicitRetry() = runBlocking {
        val harness = Harness()
        val cues = mutableListOf<ChineseChessSoundCue>()
        harness.scope.launch { harness.game.sounds.collect { cues.add(it) } }
        try {
            harness.ready()
            harness.repository.failComplete = true
            harness.game.answer("b").join()
            var state = harness.game.state.value
            assertTrue(state.exercise!!.completed)
            assertTrue(state.needsSave)
            assertNotNull(state.error)
            assertTrue(state.completedIds.isEmpty())

            harness.game.retry().join()
            state = harness.game.state.value
            assertFalse(state.needsSave)
            assertNull(state.error)
            assertTrue("seven-plus-flowers" in state.completedIds)
            assertTrue(cues.isEmpty())
        } finally { harness.close() }
    }

    @Test fun failedSelectionPreservesCurrentQuestionAndStoredPosition() = runBlocking {
        val first = CompetitionMahjongChallengeLibrary.challenges.first()
        val second = CompetitionMahjongChallengeLibrary.challenges[1]
        val harness = Harness(CompetitionMahjongChallengeProgress().complete(first.id))
        try {
            harness.ready()
            harness.repository.failSelect = true
            harness.game.select(second.id).join()
            val state = harness.game.state.value
            assertEquals(first.id, state.exercise!!.challenge.id)
            assertEquals(first.id, harness.repository.progress.lastChallengeId)
            assertNotNull(state.error)
            harness.repository.failSelect = true
            harness.game.retry().join()
            assertNotNull(harness.game.state.value.error)
            harness.game.retry().join()
            assertEquals(List(3) { second.id }, harness.repository.selectedIds)
            assertEquals(second.id, harness.game.state.value.exercise!!.challenge.id)
            assertEquals(second.id, harness.repository.progress.lastChallengeId)
            assertNull(harness.game.state.value.error)
        } finally { harness.close() }
    }

    @Test fun retryKeepsTheOriginalDailyDateAndRandomQuestion() = runBlocking {
        val values = CompetitionMahjongChallengeLibrary.challenges
        var initial = CompetitionMahjongChallengeProgress()
        repeat(6) { initial = initial.complete(values[it].id) }
        val harness = Harness(initial)
        try {
            harness.ready()
            val originalDate = harness.date
            harness.repository.failSelect = true
            harness.game.openDaily().join()
            assertNotNull(harness.game.state.value.error)
            val daily = harness.repository.dailyAttempts.single()
            harness.date = originalDate.plusDays(1)
            harness.game.retry().join()
            assertEquals(listOf(daily, daily), harness.repository.dailyAttempts)
            assertEquals(originalDate, harness.game.state.value.dailyDate)
            assertEquals(CompetitionMahjongChallengeMode.DAILY, harness.game.state.value.mode)

            harness.repository.failSelect = true
            harness.game.openRandom(level = CompetitionMahjongChallengeLevel.MEDIUM).join()
            assertNotNull(harness.game.state.value.error)
            val randomId = harness.repository.selectedIds.single()
            harness.game.retry().join()
            assertEquals(listOf(randomId, randomId), harness.repository.selectedIds)
            assertEquals(randomId, harness.game.state.value.exercise!!.challenge.id)
            assertEquals(CompetitionMahjongChallengeMode.RANDOM, harness.game.state.value.mode)
            assertNull(harness.game.state.value.error)
        } finally { harness.close() }
    }

    @Test fun dailyAndFilteredRandomUseOnlyUnlockedContentAndPersistMode() = runBlocking {
        val values = CompetitionMahjongChallengeLibrary.challenges
        var initial = CompetitionMahjongChallengeProgress()
        repeat(6) { initial = initial.complete(values[it].id) }
        val harness = Harness(initial)
        try {
            harness.ready()
            harness.game.openDaily().join()
            var state = harness.game.state.value
            var exercise = checkNotNull(state.exercise)
            assertEquals(CompetitionMahjongChallengeMode.DAILY, state.mode)
            assertEquals(LocalDate.of(2026, 10, 15), state.dailyDate)
            assertTrue(exercise.challenge.id in initial.completedIds || initial.isUnlocked(exercise.challenge.id))

            harness.game.openRandom(level = CompetitionMahjongChallengeLevel.MEDIUM).join()
            state = harness.game.state.value
            exercise = checkNotNull(state.exercise)
            assertEquals(CompetitionMahjongChallengeMode.RANDOM, state.mode)
            assertEquals(CompetitionMahjongChallengeLevel.MEDIUM, exercise.challenge.level)
            assertTrue(initial.isUnlocked(exercise.challenge.id))
        } finally { harness.close() }
    }

    @Test fun parentCancellationClosesStateAndRejectsFurtherChanges() = runBlocking {
        val harness = Harness()
        harness.ready()
        harness.close()
        withTimeout(2_000) { harness.game.state.first { it.closed } }
        val before = harness.game.state.value
        harness.game.answer("b").join()
        assertEquals(before, harness.game.state.value)
    }
}
