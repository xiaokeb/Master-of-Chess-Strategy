package com.masterofchessstrategy.games.tiger_goat

import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatOutcome
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgamePuzzle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private data class BlockadeCase(
    val puzzle: TigerGoatEndgamePuzzle,
    val replay: String,
    val solution: TigerGoatAction,
    val reserve: Int,
    val choices: Int,
)

private val blockadeCases = listOf(
    BlockadeCase(
        TigerGoatEndgamePuzzle.PLACE_LAST_EXIT,
        "4d4f4354020100010e00000000000000020202000102000201000202020000000000000000000000" +
            "000000000000000b00000dff01ff00020e2001ff2102201f01ff05021f2001ff1402201f01ff2002" +
            "0a0f47dec115",
        TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, -1, 10),
        reserve = 9, choices = 23,
    ),
    BlockadeCase(
        TigerGoatEndgamePuzzle.PLACE_SHARED_EXIT,
        "4d4f4354020100010e00000000000000020202000102000201000202020000000000000000000000" +
            "000000000000000a000010ff01ff1d030a0c04ffff01ff04020e1301ff02030c0e01ff18020e0908" +
            "a65885",
        TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, -1, 14),
        reserve = 10, choices = 26,
    ),
    BlockadeCase(
        TigerGoatEndgamePuzzle.MOUNTAIN_DIAGONAL,
        "4d4f4354020100010e00000000000000020202000102000201000202020000000000000000000000" +
            "0000000000000020000006ff01ff14020a0501ff16020e2001ff0602201f01ff02021f2001ff1f02" +
            "200e01ff03030e0c030c0a01ff00020a1a01ff1902050a01ff1d020a0f01ff24021a0a01ff15020a" +
            "0501ff1302050a01ff1c020a0501ff21020f0a02210e020a0feb1ca8bb",
        TigerGoatAction(TigerGoatActionKind.STEP, 25, 10),
        reserve = 0, choices = 34,
    ),
)

class TigerGoatBlockadeInstrumentedTest {
    @Test fun reachableSeedsHaveOneWinningGoatAction() {
        for (case in blockadeCases) {
            val replayBytes = case.replay.hexToByteArray()
            val seedBytes = case.puzzle.open().use { it.serialize() }
            NativeTigerGoatSession().use { session ->
                val opening = session.snapshot()
                assertTrue(case.puzzle.id, session.restore(replayBytes))
                val reached = session.snapshot()
                assertTrue(reached.actionCount > 0)
                assertEquals(2, reached.side)
                assertEquals(case.reserve, reached.reserve)
                assertEquals(TigerGoatOutcome.ONGOING, reached.outcome)
                repeat(reached.actionCount) { assertTrue(session.undo()) }
                assertEquals(opening, session.snapshot())

                // 题面只去掉开局历史，保留待摆羊、行棋方和全部棋子。
                assertTrue(session.restore(seedBytes))
                val fromSeed = session.snapshot()
                assertEquals(reached.copy(actionCount = 0), fromSeed)
                val actions = session.legalActions()
                assertEquals(case.choices, actions.size)
                val kind = if (case.reserve > 0) TigerGoatActionKind.PLACE_GOAT else TigerGoatActionKind.STEP
                assertTrue(actions.all { it.kind == kind })
                val winningActions = actions.filter { action ->
                    assertEquals(0, session.apply(action))
                    val after = session.snapshot()
                    assertEquals((case.reserve - 1).coerceAtLeast(0), after.reserve)
                    assertTrue(session.undo())
                    assertEquals(fromSeed, session.snapshot())
                    after.outcome == TigerGoatOutcome.GOAT_WINS
                }
                assertEquals(case.puzzle.id, listOf(case.solution), winningActions)
            }
        }
    }
}
