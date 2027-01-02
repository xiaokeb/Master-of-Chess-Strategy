package com.masterofchessstrategy.games.go

import androidx.lifecycle.ViewModelStore
import com.masterofchessstrategy.engine.*
import com.masterofchessstrategy.game.ChineseChessSoundCue
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class GoEndgameViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun teardown() { Dispatchers.resetMain() }
    private val first = GoEndgameLibrary.puzzles[0]
    private val second = GoEndgameLibrary.puzzles[1]
    private val factory: (Int, Int, Int) -> GoRecordEngine = { size, _, _ -> GoEndgameLibraryTest.GridRules(size) }

    private fun TestScope.listen(model: GoEndgameViewModel): List<ChineseChessSoundCue> {
        val cues = mutableListOf<ChineseChessSoundCue>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.sounds.collect { cues.add(it) } }
        return cues
    }

    @Test fun multiStepCuesDistinguishCapturesAndNeverReplayOnResume() = runTest(dispatcher) {
        for ((id, expected) in listOf("two-corners-two-moves" to ChineseChessSoundCue.CAPTURE,
            "shared-liberty-squeeze" to ChineseChessSoundCue.MOVE)) {
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            val prior = GoEndgameLibrary.mainline.takeWhile { it.id != id }.map { it.id }.toSet()
            val repository = Repository(GoEndgameProgress(prior, id))
            val store = ViewModelStore()
            try {
                val model = GoEndgameViewModel(repository, dispatcher, factory)
                store.put("qa", model)
                val firstCues = listen(model)
                runCurrent()
                model.answer(puzzle.answer); runCurrent()
                assertEquals(id, listOf(expected), firstCues)
                val resumed = GoEndgameViewModel(repository, dispatcher, factory)
                store.put("qa", resumed)
                val nextCues = listen(resumed)
                runCurrent()
                assertTrue(nextCues.isEmpty())
                resumed.answer(if (id == "two-corners-two-moves") BoardPosition(8, 7) else BoardPosition(4, 4))
                runCurrent()
                assertEquals(listOf(ChineseChessSoundCue.VICTORY), nextCues)
                assertTrue(id in repository.progress.completedIds)
                assertTrue(listen(resumed).isEmpty())
            } finally { store.clear(); runCurrent() }
        }
    }

    @Test fun initialLoadRestoresOnlyPersistedProgressAndLastUnlockedPuzzle() = runTest(dispatcher) {
        val repository = Repository(GoEndgameProgress(setOf(first.id), second.id))
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); assertTrue(model.state.value.canOperate)
            assertEquals(second.id, model.state.value.exercise!!.puzzle.id)
            assertEquals(setOf(first.id), model.state.value.completedIds)
            model.select(GoEndgameLibrary.puzzles[2].id); runCurrent()
            assertEquals(second.id, model.state.value.exercise!!.puzzle.id); assertEquals(0, repository.selections)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun failedCompletionCannotUnlockNextAndRetryPreservesSolvedPuzzle() = runTest(dispatcher) {
        val repository = Repository().apply { failCompletion = true }
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val cues = listen(model)
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.answer(first.answer); runCurrent()
            val failed = model.state.value
            assertTrue(failed.exercise!!.completed); assertTrue(failed.needsSave); assertFalse(failed.canOperate)
            assertTrue(failed.completedIds.isEmpty()); assertFalse(failed.isUnlocked(second.id)); assertNotNull(failed.error)
            model.reset(); model.select(second.id); runCurrent()
            assertTrue(model.state.value.exercise!!.completed); assertEquals(0, repository.selections)
            repository.failCompletion = false; model.retry(); runCurrent()
            assertFalse(model.state.value.needsSave); assertTrue(model.state.value.canOperate)
            assertEquals(setOf(first.id), model.state.value.completedIds); assertEquals(2, repository.completions)
            assertTrue(cues.isEmpty())
            model.select(second.id); runCurrent(); assertEquals(second.id, repository.progress.lastPuzzleId)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun wrongAnswerNeverWritesProgressAndRepeatChallengeNeverCompletesAgain() = runTest(dispatcher) {
        val repository = Repository()
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val cues = listen(model)
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.answer(BoardPosition(4, 4)); runCurrent()
            assertEquals(0, repository.completions); assertFalse(model.state.value.exercise!!.completed)
            model.answer(first.answer); runCurrent(); assertEquals(1, repository.completions)
            model.reset(); runCurrent(); model.answer(first.answer); runCurrent()
            assertEquals(1, repository.completions); assertEquals(setOf(first.id), model.state.value.completedIds)
            assertEquals(listOf(ChineseChessSoundCue.DEFEAT, ChineseChessSoundCue.VICTORY,
                ChineseChessSoundCue.VICTORY), cues)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun selectionSaveFailurePreservesOldPuzzleAndRetrySelectsRequestedPuzzle() = runTest(dispatcher) {
        val repository = Repository(GoEndgameProgress(setOf(first.id))).apply { failSelection = true }
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.select(second.id); runCurrent()
            assertEquals(first.id, model.state.value.exercise!!.puzzle.id); assertNotNull(model.state.value.error)
            assertEquals(first.id, repository.progress.lastPuzzleId)
            repository.failSelection = false; model.retry(); runCurrent()
            assertEquals(second.id, model.state.value.exercise!!.puzzle.id); assertNull(model.state.value.error)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun failedLoadNeverCreatesBlankPlayablePuzzleAndCanRetry() = runTest(dispatcher) {
        val repository = Repository().apply { failLoad = true }
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); assertNull(model.state.value.exercise); assertFalse(model.state.value.canOperate)
            assertNotNull(model.state.value.error)
            repository.failLoad = false; model.retry(); runCurrent()
            assertTrue(model.state.value.canOperate); assertEquals(first.id, model.state.value.exercise!!.puzzle.id)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun closingDuringAcceptedSaveStillCommitsForNextViewModel() = runTest(dispatcher) {
        val repository = Repository().apply { completionGate = CompletableDeferred() }
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val store = ViewModelStore().apply { put("qa", model) }
        runCurrent(); model.answer(first.answer); runCurrent()
        assertTrue(model.state.value.loading); assertFalse(model.state.value.isUnlocked(second.id))
        store.clear(); runCurrent(); repository.completionGate!!.complete(Unit); runCurrent()
        assertEquals(setOf(first.id), repository.progress.completedIds)
        val restored = GoEndgameViewModel(repository, dispatcher, factory)
        val restoredStore = ViewModelStore().apply { put("qa", restored) }
        try { runCurrent(); assertTrue(restored.state.value.isUnlocked(second.id)) }
        finally { restoredStore.clear(); runCurrent() }
    }

    @Test fun repeatedAnswersSelectionsAndRetriesAreRejectedWhileCompletionWriteIsInFlight() = runTest(dispatcher) {
        val repository = Repository().apply { completionGate = CompletableDeferred() }
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.answer(first.answer); runCurrent()
            model.answer(first.answer); model.select(second.id); model.reset(); model.retry(); runCurrent()
            assertEquals(1, repository.completions); assertEquals(0, repository.selections)
            assertFalse(model.state.value.isUnlocked(second.id))
            repository.completionGate!!.complete(Unit); runCurrent()
            assertTrue(model.state.value.isUnlocked(second.id)); assertEquals(1, repository.completions)
        } finally { repository.completionGate!!.complete(Unit); store.clear(); runCurrent() }
    }

    @Test fun dailyReservationSurvivesCompletionAndViewModelRecreationOnSameDate() = runTest(dispatcher) {
        val date = java.time.LocalDate.of(2026, 10, 14)
        val repository = Repository()
        val model = GoEndgameViewModel(repository, dispatcher, factory, today = { date })
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.openDaily(); runCurrent()
            assertEquals(GoEndgameChallengeMode.DAILY, model.state.value.mode)
            assertEquals(first.id, repository.progress.dailyPuzzleId)
            model.answer(first.answer); runCurrent(); model.openDaily(); runCurrent()
            assertEquals(first.id, model.state.value.exercise!!.puzzle.id)
            assertEquals(date, model.state.value.dailyDate)
        } finally { store.clear(); runCurrent() }
        val restored = GoEndgameViewModel(repository, dispatcher, factory, today = { date })
        val nextStore = ViewModelStore().apply { put("qa", restored) }
        try {
            runCurrent(); assertEquals(GoEndgameChallengeMode.DAILY, restored.state.value.mode)
            assertEquals(first.id, restored.state.value.exercise!!.puzzle.id)
            assertEquals(setOf(first.id), restored.state.value.completedIds)
        } finally { nextStore.clear(); runCurrent() }
    }

    @Test fun failedDailySaveKeepsOldModeAndRetriesOriginalCapturedDate() = runTest(dispatcher) {
        var date = java.time.LocalDate.of(2026, 10, 14)
        val repository = Repository().apply { failSelection = true }
        val model = GoEndgameViewModel(repository, dispatcher, factory, today = { date })
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.openDaily(); runCurrent()
            assertEquals(GoEndgameChallengeMode.MAINLINE, model.state.value.mode)
            assertNull(repository.progress.dailyDate); assertNotNull(model.state.value.error)
            date = date.plusDays(1); repository.failSelection = false; model.retry(); runCurrent()
            assertEquals(date.minusDays(1), repository.progress.dailyDate)
            assertEquals(GoEndgameChallengeMode.DAILY, model.state.value.mode)
            model.openDaily(); runCurrent(); assertEquals(date, repository.progress.dailyDate)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun randomSelectionHonorsUnlocksFiltersAndRestoresMode() = runTest(dispatcher) {
        val repository = Repository()
        val model = GoEndgameViewModel(repository, dispatcher, factory, random = kotlin.random.Random(5))
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.openRandom(level = GoEndgameLevel.MEDIUM); runCurrent()
            assertEquals(0, repository.selections); assertEquals(GoEndgameChallengeMode.MAINLINE, model.state.value.mode)
            model.openRandom(); runCurrent()
            assertEquals(first.id, model.state.value.exercise!!.puzzle.id)
            assertEquals(GoEndgameChallengeMode.RANDOM, repository.progress.lastMode)
            model.select(second.id, GoEndgameChallengeMode.THEME); runCurrent()
            assertEquals(first.id, model.state.value.exercise!!.puzzle.id)
        } finally { store.clear(); runCurrent() }
        val restored = GoEndgameViewModel(repository, dispatcher, factory)
        val nextStore = ViewModelStore().apply { put("qa", restored) }
        try { runCurrent(); assertEquals(GoEndgameChallengeMode.RANDOM, restored.state.value.mode) }
        finally { nextStore.clear(); runCurrent() }
    }

    @Test fun themedSelectionPersistsWithoutFabricatingDailyAndReturningMainlineClearsMode() = runTest(dispatcher) {
        val repository = Repository(GoEndgameProgress(setOf(first.id)))
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val store = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent(); model.select(second.id, GoEndgameChallengeMode.DAILY); runCurrent()
            assertEquals(0, repository.selections); assertNull(repository.progress.dailyDate)
            model.select(second.id, GoEndgameChallengeMode.THEME); runCurrent()
            assertEquals(GoEndgameChallengeMode.THEME, model.state.value.mode)
            model.select(first.id); runCurrent()
            assertEquals(GoEndgameChallengeMode.MAINLINE, model.state.value.mode)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun multiMoveSaveRetriesWithoutRepeatingTheMoveAndResetClearsTheStoredAttempt() = runTest(dispatcher) {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("two-corners-two-moves"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = Repository(GoEndgameProgress(preceding, puzzle.id)).apply { failAttempt = true }
        val model = GoEndgameViewModel(repository, dispatcher, factory)
        val cues = listen(model)
        val owner = ViewModelStore().apply { put("qa", model) }
        try {
            runCurrent()
            model.answer(puzzle.answer)
            runCurrent()
            assertTrue(model.state.value.needsSave)
            assertTrue(repository.progress.blackMoves.isEmpty())
            val unsaved = model.state.value.exercise
            repository.failAttempt = false
            model.retry()
            runCurrent()
            assertEquals(unsaved, model.state.value.exercise)
            assertTrue(cues.isEmpty())
            assertFalse(model.state.value.needsSave)
            assertEquals(listOf(puzzle.answer), repository.progress.blackMoves)
            assertEquals(preceding, repository.progress.completedIds)
        } finally { owner.clear(); runCurrent() }

        val loaded = GoEndgameViewModel(repository, dispatcher, factory)
        val nextOwner = ViewModelStore().apply { put("qa", loaded) }
        try {
            runCurrent()
            assertTrue(loaded.state.value.exercise!!.feedback.contains("剩余 1 手"))
            loaded.reset()
            runCurrent()
            assertTrue(repository.progress.blackMoves.isEmpty())
            assertEquals(0, loaded.state.value.exercise!!.attempts)
            assertEquals(preceding, repository.progress.completedIds)
        } finally { nextOwner.clear(); runCurrent() }
    }

    private class Repository(var progress: GoEndgameProgress = GoEndgameProgress()) : GoEndgameProgressRepository {
        var failLoad = false; var failSelection = false; var failCompletion = false
        var failAttempt = false
        var selections = 0; var completions = 0
        var completionGate: CompletableDeferred<Unit>? = null
        override suspend fun load(): GoEndgameProgress { if (failLoad) throw IOException(); return progress }
        override suspend fun select(id: String, mode: GoEndgameChallengeMode): GoEndgameProgress {
            selections++; if (failSelection) throw IOException()
            progress = progress.select(id, mode); return progress
        }
        override suspend fun selectDaily(date: java.time.LocalDate, id: String): GoEndgameProgress {
            selections++; if (failSelection) throw IOException()
            progress = progress.selectDaily(date, id); return progress
        }
        override suspend fun complete(id: String): GoEndgameProgress {
            completions++; completionGate?.await(); if (failCompletion) throw IOException()
            progress = progress.complete(id); return progress
        }
        override suspend fun changeAttempt(expected: GoEndgameProgress, point: BoardPosition?): GoEndgameProgress {
            if (failAttempt) throw IOException()
            progress = progress.changeAttempt(expected, point) { size, _, _ -> GoEndgameLibraryTest.GridRules(size) }
            return progress
        }
    }
}
