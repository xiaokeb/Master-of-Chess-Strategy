package com.masterofchessstrategy.games.tiger_goat.ai

import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.data.TigerGoatBackupCodecTest.Companion.nativeChecksum
import com.masterofchessstrategy.data.TigerGoatBackupCodecTest.Companion.opening
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAiPositionSnapshot
import com.masterofchessstrategy.games.tiger_goat.TigerGoatBoardSpec
import com.masterofchessstrategy.games.tiger_goat.TigerGoatPhase
import com.masterofchessstrategy.games.tiger_goat.TigerGoatPoint
import com.masterofchessstrategy.games.tiger_goat.TigerGoatRulesSession
import com.masterofchessstrategy.games.tiger_goat.TigerGoatSnapshot
import com.masterofchessstrategy.games.tiger_goat.TigerGoatWinner
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoCheckpoint
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TigerGoatAutoPlayTest {
    @Test fun waitsForTheCommittedSaveBeforeSearchingForTheNextAction() = runBlocking {
        val fixture = Fixture()
        val player = fixture.player
        player.load()
        player.tick(true)
        assertTrue(fixture.stamps.isEmpty())
        player.setControls(paused = false, speed = 4_000)
        fixture.time = 250
        fixture.failSave = true
        player.tick(true)
        player.tick(true)
        assertEquals(TigerGoatAutoState.Failure.SAVE, player.state.value.error)
        assertEquals(0, player.state.value.actions)
        assertEquals(1, fixture.rules.actionCount)
        assertEquals(0, fixture.soundCount)
        player.tick(true)
        assertEquals(listOf(2L), fixture.stamps)
        val attempt = fixture.attempts.last()
        player.retrySave()
        assertSame(attempt, fixture.attempts.last())
        assertEquals(1, player.state.value.actions)
        assertEquals(1, fixture.soundCount)
        fixture.time = 500
        player.tick(true)
        player.tick(true)
        assertEquals(2, player.state.value.actions)
        assertEquals(listOf(2L, 3L), fixture.stamps)
        assertEquals(listOf(TigerGoatActionKind.REMOVE_GOAT, TigerGoatActionKind.PLACE_GOAT), fixture.rules.applied)
    }

    @Test fun restoredControlsAndChangingVisibilityDoNotApplyStaleSearch() = runBlocking {
        val fixture = Fixture()
        fixture.saved = fixture.saved.copy(paused = false, speed = 4_000)
        val player = fixture.player
        player.load()
        assertFalse(player.state.value.paused)
        assertEquals(4_000, player.state.value.speed)
        fixture.time = 250
        player.tick(true)
        player.tick(false)
        assertEquals(1, fixture.cancellations)
        fixture.time = 2_249
        player.tick(false)
        assertEquals(0, player.state.value.actions)
        assertEquals(1, fixture.stamps.size)
        fixture.time = 2_250
        player.tick(false)
        player.tick(false)
        assertEquals(1, player.state.value.actions)
        player.setControls(paused = true, speed = 500)
        fixture.time = 10_000
        player.tick(true)
        assertEquals(1, player.state.value.actions)
        val row = fixture.saved.toEntity()
        assertEquals(StoredGameMode.AI_AUTO_PLAY.code, row.modeCode)
        assertEquals(fixture.saved, TigerGoatAutoCheckpoint.from(row))
    }

    private class Fixture : TigerGoatAutoSearch {
        var time = 0L
        var failSave = false
        var soundCount = 0
        var cancellations = 0
        val stamps = mutableListOf<Long>()
        val attempts = mutableListOf<TigerGoatAutoCheckpoint>()
        val rules = Rules()
        var saved = TigerGoatAutoCheckpoint(TigerGoatActiveArchive("auto", rules.serialize(), 0, 1L))
        val player = TigerGoatAutoPlay(rules, this, { saved }, {
            attempts += it
            if (failSave) {
                failSave = false
                throw IOException("Room write failed")
            }
            saved = it
        }, { time }, { soundCount++ })

        override val failed = false
        override fun start(position: TigerGoatAiPositionSnapshot): Boolean { stamps += position.stamp.revision; return true }
        override fun take(position: TigerGoatAiPositionSnapshot) = rules.legalActions().single()
        override fun cancel() { cancellations++ }
    }

    private class Rules : TigerGoatRulesSession {
        override val spec = TigerGoatBoardSpec(listOf(TigerGoatPoint(0, 0, 0), TigerGoatPoint(1, 1, 0)), emptyList())
        override var actionCount = 0
        val applied = mutableListOf<TigerGoatActionKind>()
        override fun snapshot() = TigerGoatSnapshot(
            if (actionCount == 1) listOf(1, 0) else listOf(1, 2),
            if (actionCount == 0) TigerGoatPhase.OPENING_REMOVAL else TigerGoatPhase.PLAY,
            if (actionCount == 1) 2 else 1, 14, minOf(actionCount, 1), TigerGoatWinner.NONE,
        )
        override fun legalActions() = if (actionCount == 0) listOf(TigerGoatAction(TigerGoatActionKind.REMOVE_GOAT, 1))
            else listOf(TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, to = 1))
        override fun apply(action: TigerGoatAction): Int { applied += action.kind; actionCount++; return 0 }
        override fun undo() = false
        override fun reset() { actionCount = 0 }
        override fun close() = Unit
        override fun serialize() = opening().copyOf(53 + 3 * actionCount).also {
            it[47] = actionCount.toByte()
            nativeChecksum(it)
        }
        override fun restore(bytes: ByteArray): Boolean { actionCount = bytes[47].toInt(); return true }
    }
}
