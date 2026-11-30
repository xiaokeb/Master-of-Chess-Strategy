package com.masterofchessstrategy.games.lanzhou_fangqi.auto

import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FangqiAutoPlaybackTest {
    @Test fun foregroundSpeedScalesEveryIndividualCapture() = runTest {
        val session = ScriptedCaptures()
        val saves = mutableListOf<Int>()
        val playback = FangqiAutoPlayback(session, Difficulty.EASY, StandardTestDispatcher(testScheduler),
            FangqiAutoTiming(paused = false)) { _, bytes -> saves += bytes.single().toInt(); true }
        playback.setHost(FangqiAutoHost(foreground = true))

        for ((index, speed) in listOf(500, 1_000, 4_000).withIndex()) {
            playback.setTiming(playback.state.value.timing.copy(speedPermille = speed))
            val delay = 1_000_000L / speed
            val signal = async { playback.tick() }
            runCurrent()
            advanceTimeBy(delay - 1)
            runCurrent()
            assertEquals(index, session.actions)
            advanceTimeBy(1)
            runCurrent()
            assertTrue(signal.await() is FangqiAutoTick.Saved)
            assertEquals((1..(index + 1)).toList(), saves)
        }

        assertEquals(FangqiSide.BLACK, session.snapshot().currentPlayer)
    }

    @Test fun pausingInvalidatesAnAlreadyScheduledActionWithoutWaitingForItsOldDelay() = runTest {
        val session = ScriptedCaptures()
        val timing = FangqiAutoTiming(paused = false, speedPermille = 500)
        val playback = FangqiAutoPlayback(session, Difficulty.EASY, StandardTestDispatcher(testScheduler), timing) { _, _ -> true }
        playback.setHost(FangqiAutoHost(foreground = true))
        val signal = async { playback.tick() }
        runCurrent()
        advanceTimeBy(50)
        playback.setTiming(timing.copy(paused = true))
        runCurrent()

        assertEquals(FangqiAutoTick.Invalidated, signal.await())
        assertEquals(50L, testScheduler.currentTime)
        assertEquals(FangqiAutoTick.Waiting, playback.tick())
        assertEquals(0, session.searches)
    }

    @Test fun backgroundExecutionNeedsBothConsentAndAHostAndRunsAtTheLowerRate() = runTest {
        val session = ScriptedCaptures()
        val timing = FangqiAutoTiming(paused = false, speedPermille = 4000, backgroundEnabled = true)
        val playback = FangqiAutoPlayback(session, Difficulty.EASY, StandardTestDispatcher(testScheduler), timing) { _, _ -> true }
        assertEquals(FangqiAutoTick.Waiting, playback.tick())
        playback.setHost(FangqiAutoHost(backgroundAuthorized = true))
        playback.setTiming(timing.copy(backgroundEnabled = false))
        assertEquals(FangqiAutoTick.Waiting, playback.tick())
        playback.setTiming(timing)
        val signal = async { playback.tick() }
        runCurrent()
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(0, session.searches)
        advanceTimeBy(1)
        runCurrent()
        assertTrue(signal.await() is FangqiAutoTick.Saved)
    }

    @Test fun pauseDuringSearchDiscardsLateResultEvenIfResumedBeforeSearchCompletes() = runTest {
        val session = ScriptedCaptures()
        val timing = FangqiAutoTiming(paused = false)
        val playback = FangqiAutoPlayback(session, Difficulty.EASY, StandardTestDispatcher(testScheduler), timing) { _, _ -> true }
        val foreground = FangqiAutoHost(foreground = true)
        playback.setHost(foreground)
        session.onSearch = {
            launch {
                playback.setTiming(timing.copy(paused = true))
                playback.setTiming(timing)
            }
        }

        assertEquals(FangqiAutoTick.Invalidated, playback.tick())
        assertEquals(1, session.searches)
        assertEquals(0, session.actions)
    }

    @Test fun hostLossDuringSaveKeepsTheAcceptedActionAndRetriesItsExactHistory() = runTest {
        val session = ScriptedCaptures()
        val saves = mutableListOf<List<Byte>>()
        val saved = CompletableDeferred<Boolean>()
        val playback = FangqiAutoPlayback(session, Difficulty.EASY, StandardTestDispatcher(testScheduler),
            FangqiAutoTiming(paused = false)) { _, bytes ->
            saves += bytes.toList()
            bytes[0] = 0
            if (saves.size == 1) saved.await() else true
        }
        playback.setHost(FangqiAutoHost(foreground = true))
        val signal = async { playback.tick() }
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()
        playback.setHost(FangqiAutoHost())
        assertEquals(FangqiAutoTick.Busy, playback.retryCheckpoint())
        saved.complete(false)

        assertEquals(FangqiAutoTick.NeedsSave, signal.await())
        assertEquals(FangqiAutoTick.NeedsSave, playback.tick())
        assertTrue(playback.retryCheckpoint() is FangqiAutoTick.Saved)
        assertEquals(listOf(listOf(1.toByte()), listOf(1.toByte())), saves)
        assertEquals(FangqiAutoTick.Waiting, playback.tick())
        assertEquals(1, session.actions)
    }

    private class ScriptedCaptures : FangqiSession {
        var actions = 0
        var searches = 0
        var onSearch: () -> Unit = {}

        override fun snapshot() = FangqiSnapshot(List(49) { 0 },
            if (actions < 3) FangqiSide.RED else FangqiSide.BLACK,
            when (actions) { 1 -> 2; 2 -> 1; else -> 0 }, GameResult.ONGOING, false)

        override fun apply(action: FangqiAction): FangqiMoveResult {
            check(action in legalActions())
            actions++
            return FangqiMoveResult(true, FangqiRejection.NONE)
        }

        override fun legalActions(): List<FangqiAction> = if (actions == 0) {
            listOf(FangqiAction.Move(FangqiPoint(0, 1), FangqiPoint(0, 2)))
        } else {
            listOf(FangqiAction.Capture(FangqiPoint(actions, 3)))
        }

        override fun chooseAction(difficulty: Difficulty): FangqiAction {
            searches++
            onSearch()
            return legalActions().single()
        }

        override fun serialize() = byteArrayOf(actions.toByte())
        override fun restore(data: ByteArray) = error("Not used")
        override fun undo() = error("Not used")
        override fun reset() = error("Not used")
        override fun close() = Unit
    }
}
