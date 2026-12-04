package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongNativeHistory
import com.masterofchessstrategy.game.ChineseChessSoundCue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LanzhouMahjongAutoNativeTest {
    @Test fun allFourSeatsCompleteOneRoundAndAlternateViewerHandsStayPrivate() {
        LanzhouMahjongAutoEngine.create().use { engine ->
            var history = LanzhouMahjongAutoEngine.initial(seed = 25, dealer = 0, baseScore = 2)
            val seats = mutableSetOf<Int>()
            var actions = 0
            while (true) {
                val step = engine.next(history, Difficulty.EASY, 7L + actions) ?: break
                assertArrayEquals(history, LanzhouMahjongNativeHistory.prefix(step.history, actions))
                // In the native journal, each action triplet stores kind, acting seat and tile.
                seats += step.history[126 + actions * 3 + 1].toInt()
                assertTrue(++actions <= 1_000)
                assertTrue(step.view.seats.drop(1).all { it.concealedTiles.isEmpty() })
                history = step.history
            }
            val final = engine.project(history)
            assertTrue(final.phase == LanzhouMahjongPhase.WON || final.phase == LanzhouMahjongPhase.EXHAUSTIVE_DRAW)
            assertEquals(0L, final.netScores.sum())
            assertEquals(setOf(0, 1, 2, 3), seats)
        }
    }

    @Test fun revokeBackgroundPermissionAndRetryOnlyThePendingCommittedMove() = runBlocking {
        LanzhouMahjongAutoEngine.create().use { engine ->
            val history = LanzhouMahjongAutoEngine.initial(seed = 25, dealer = 0, baseScore = 1)
            val settings = LanzhouMahjongAutoControls(false, 4_000)
            val start = LanzhouMahjongAutoCheckpoint("test-round", Difficulty.EASY, 50, 0, settings, history)
            val initialView = engine.project(start.history())
            val attempts = mutableListOf<LanzhouMahjongAutoCheckpoint>()
            val sounds = mutableListOf<ChineseChessSoundCue>()
            val player = LanzhouMahjongAutoPlayback(engine, Dispatchers.Default, start, initialView,
                onSound = { sounds += it }) { old, next ->
                assertEquals(old.revision + 1, next.revision)
                attempts.add(next)
                attempts.size > 1
            }
            player.setHost(LanzhouMahjongAutoHost.AUTHORIZED_BACKGROUND)
            val background = async(start = CoroutineStart.UNDISPATCHED) { player.tick() }
            player.setHost(LanzhouMahjongAutoHost.STOPPED)
            assertEquals(LanzhouMahjongAutoTick.INVALIDATED, background.await())
            assertEquals(LanzhouMahjongAutoTick.WAITING, player.tick())
            assertTrue(attempts.isEmpty())

            player.setHost(LanzhouMahjongAutoHost.FOREGROUND)
            assertEquals(LanzhouMahjongAutoTick.NEEDS_SAVE, player.tick())
            assertEquals(initialView, player.state.value.board)
            assertTrue(sounds.isEmpty())
            player.setControls(settings.copy(paused = true))
            assertEquals(LanzhouMahjongAutoTick.NEEDS_SAVE, player.tick())
            assertEquals(LanzhouMahjongAutoTick.SAVED, player.retrySave())
            assertEquals(listOf(ChineseChessSoundCue.MOVE), sounds)
            assertSame(attempts[0], attempts[1])
            assertEquals(51L, attempts[1].choiceSeed)
            assertEquals(1, LanzhouMahjongNativeHistory.actionCount(attempts[1].history()))
            assertEquals(LanzhouMahjongAutoTick.SAVED, player.tick())
            assertEquals(LanzhouMahjongAutoTick.WAITING, player.tick())
            assertEquals(51L, attempts[2].choiceSeed)
            assertArrayEquals(attempts[1].history(), attempts[2].history())
            assertTrue(player.state.value.controls.paused)
            assertEquals(listOf(ChineseChessSoundCue.MOVE), sounds)
        }
    }
}
