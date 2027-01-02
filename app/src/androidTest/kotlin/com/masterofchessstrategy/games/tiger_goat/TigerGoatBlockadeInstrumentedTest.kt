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
    @Test fun twoPlacementsForceOneTigerStepFromReachableBoards() {
        verifyForced(TigerGoatEndgamePuzzle.BOTTOM_EDGE, 18, 20, 21, 22,
            "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000" +
                "00000000001a00000bff01ff0c020e0901ff18020a0501ff1e02050001ff2402000101ff1f02090e01ff" +
                "0003010b030b1501ff17020e2001ff1a02202101ff0b02212001ff1002151401ff2302202101ff200214" +
                "15ded81576")
        verifyForced(TigerGoatEndgamePuzzle.CORNER_TRAP, 21, 2, 9, 8,
            "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000" +
                "00000000001900000dff01ff18020e0901ff13030a0c030c1601ff2002161701ff1c03170d030d0301ff" +
                "0d02090e01ff0c02030801ff1b020e0901ff1202090e01ff0b020e0901ff0e02090401ff03020809b391" +
                "2b58")
        verifyForced(TigerGoatEndgamePuzzle.SOUTH_TRAP, 19, 15, 16, 21,
            "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000" +
                "000000000016000011ff01ff18020e0901ff16020a0f01ff14030f1104ffff01ff0402111001ff130209" +
                "0e01ff0c020e0901ff0e02101101ff1b02111001ff1102101501ff17021510248e584a")
    }

    @Test fun twoGoatMovesForceOneTigerStepAfterReservesRunOut() {
        verifyForced(TigerGoatEndgamePuzzle.LEFT_ESCAPE, 37, 20, 10, 5,
            "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000" +
                "000000000040000006ff01ff14020a0501ff16020e2001ff0602201f01ff02021f2001ff1f02200e01ff" +
                "03030e0c030c0a01ff00020a1a01ff1902050a01ff1d020a0f01ff24021a0a01ff15020a0501ff130205" +
                "0a01ff1c020a0501ff21020f0a02210e020a0f021d1e02050a020e09020a1a02110c021a1d021617020f" +
                "0a022421021d1a02210e020a0b021716021a1d02191a020b0a020c0b020a0f02100c020f0a021611020a" +
                "05020e2002050a020304020a0f021410020f0a021014020a0502140f02050a32af3019",
            firstSource = 21, lastSource = 11)
    }

    @Test fun mirroredEscapeHasExactlyOneForcedLineFromTheStandardOpening() {
        verifyForced(TigerGoatEndgamePuzzle.LEFT_ESCAPE, 37, 24, 14, 9,
            "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000" +
                "000000000040000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff" +
                "01030a0c030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f0209" +
                "0e01ff22020e0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c0220230216150213" +
                "0e021e1b022320021b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e" +
                "09020a1a02090e020100020e1302181202130e021218020e0902181302090e50e58e07",
            firstSource = 23, lastSource = 13, mirrored = true)
    }

    @Test fun rightCornerHasOneForcedLineAfterAllGoatsArePlaced() {
        // 从标准开局重放 66 手，核对题面与唯一两步封锁。
        verifyForced(TigerGoatEndgamePuzzle.RIGHT_CORNER, 38, 14, 9, 4,
            "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000" +
                "000000000042000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff" +
                "01030a0c030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f0209" +
                "0e01ff22020e0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c0220230216150213" +
                "0e021e1b022320021b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e" +
                "09020a1a02090e020100020e1302181202130e021218020e0902181302090e020403020e095026638e",
            firstSource = 13, lastSource = 8)
    }

    @Test fun doubleRetreatRequiresExactlyTwoForcedReplies() {
        val puzzle = TigerGoatEndgamePuzzle.DOUBLE_RETREAT
        val replay = "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000" +
                "000000000044000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff" +
                "01030a0c030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f0209" +
                "0e01ff22020e0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c0220230216150213" +
                "0e021e1b022320021b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e" +
                "09020a1a02090e020100020e1302181202130e021218020e0902181302090e020403020e090200010209" +
                "0eb8e352e9"
        val (counts, wins) = forcedLines(puzzle, replay)
        fun step(from: Int, to: Int) = TigerGoatAction(TigerGoatActionKind.STEP, from, to)
        assertEquals(listOf(35, 36, 37), counts)
        assertEquals(listOf(listOf(step(23, 24), step(14, 9), step(13, 14), step(9, 4), step(8, 9))), wins)
    }

    @Test fun masterBlockadesRequireOneCaptureAndAnUnambiguousFinish() {
        for (case in baitCases) {
            val (counts, wins) = forcedLines(case.level, case.replay)
            assertEquals(case.examined, counts.sum())
            assertEquals(case.level.id, listOf(case.line), wins)
            assertEquals(1, case.line.count { it.kind == TigerGoatActionKind.CAPTURE })
        }
    }

    @Test fun fourGoatMovesForceThreeSingleStepsAndOneFinish() {
        for (case in hardBlockades) {
            val (counts, wins) = forcedLines(case.level, case.replay)
            assertEquals(case.examined, counts.sum())
            assertEquals(case.level.id, listOf(case.line), wins)
            assertEquals(7, case.line.size)
            assertTrue(case.line.all { it.kind == TigerGoatActionKind.STEP })
        }
    }

    private fun forcedLines(
        puzzle: TigerGoatEndgamePuzzle,
        replay: String,
    ): Pair<List<Int>, List<List<TigerGoatAction>>> {
        NativeTigerGoatSession().use { session ->
            val opening = session.snapshot()
            assertTrue(session.restore(replay.hexToByteArray()))
            val reached = session.snapshot()
            if (puzzle == TigerGoatEndgamePuzzle.DOUBLE_RETREAT) assertEquals(68, reached.actionCount)
            assertTrue(reached.actionCount > 0)
            repeat(reached.actionCount) { assertTrue(session.undo()) }
            assertEquals(opening, session.snapshot())
            assertTrue(session.restore(puzzle.open().use { it.serialize() }))
            assertEquals(reached.copy(actionCount = 0), session.snapshot())

            // 只沿唯一虎步递归，保留所有更短的胜法以检查是否存在捷径。
            val wins = mutableListOf<List<TigerGoatAction>>()
            val counts = mutableListOf<Int>()
            fun search(path: List<TigerGoatAction>) {
                val start = session.snapshot()
                val choices = session.legalActions()
                counts.add(choices.size)
                for (move in choices) {
                    assertEquals(0, session.apply(move))
                    if (session.snapshot().outcome == TigerGoatOutcome.GOAT_WINS) {
                        wins.add(path + move)
                    } else if (path.size + 1 < puzzle.maxActions) {
                        val reply = session.legalActions().singleOrNull()
                        if (reply != null && (reply.kind == TigerGoatActionKind.STEP ||
                                (puzzle.allowsTigerCapture && reply.kind == TigerGoatActionKind.CAPTURE))) {
                            assertEquals(0, session.apply(reply))
                            // 续跳阶段仍由虎方选择，不能代替虎方主动停跳。
                            if (session.snapshot().side == 2) search(path + move + reply)
                            assertTrue(session.undo())
                        }
                    }
                    assertTrue(session.undo())
                    assertEquals(start, session.snapshot())
                }
            }
            search(emptyList())
            return counts to wins
        }
    }

    private fun verifyForced(
        puzzle: TigerGoatEndgamePuzzle, count: Int, first: Int, from: Int, to: Int, replay: String,
        firstSource: Int = -1, lastSource: Int = -1, mirrored: Boolean = false,
    ) {
        val kind = if (puzzle.startsWithPlacement) TigerGoatActionKind.PLACE_GOAT else TigerGoatActionKind.STEP
        val expectedFirst = TigerGoatAction(kind, firstSource, first)
        val expectedLast = TigerGoatAction(kind, lastSource, from)
        NativeTigerGoatSession().use { session ->
            val opening = session.snapshot()
            assertTrue(session.restore(replay.hexToByteArray()))
            val reached = session.snapshot()
            repeat(reached.actionCount) { assertTrue(session.undo()) }
            assertEquals(opening, session.snapshot())
            assertTrue(session.restore(puzzle.open(mirrored).use { it.serialize() }))
            val start = session.snapshot()
            assertEquals(reached.copy(actionCount = 0), start)
            val choices = session.legalActions()
            assertEquals(count, choices.size)
            val forced = choices.filter { placement ->
                assertEquals(0, session.apply(placement))
                assertEquals(TigerGoatOutcome.ONGOING, session.snapshot().outcome)
                val replies = session.legalActions()
                val coversAll = replies.isNotEmpty() && replies.all { reply ->
                    assertEquals(0, session.apply(reply))
                    val wins = if (session.snapshot().side != 2) emptyList() else session.legalActions().filter { last ->
                        assertEquals(0, session.apply(last))
                        val won = session.snapshot().outcome == TigerGoatOutcome.GOAT_WINS
                        assertTrue(session.undo())
                        won
                    }
                    if (placement == expectedFirst) {
                        assertEquals(listOf(TigerGoatAction(TigerGoatActionKind.STEP, from, to)), replies)
                        assertEquals(listOf(expectedLast), wins)
                    }
                    assertTrue(session.undo())
                    wins.isNotEmpty()
                }
                assertTrue(session.undo())
                assertEquals(start, session.snapshot())
                coversAll
            }
            assertEquals(listOf(expectedFirst), forced)
        }
    }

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

internal data class BlockadeLine(
    val level: TigerGoatEndgamePuzzle,
    val examined: Int,
    val replay: String,
    val line: List<TigerGoatAction>,
)

private fun walk(from: Int, to: Int) = TigerGoatAction(TigerGoatActionKind.STEP, from, to)
private fun jump(from: Int, to: Int) = TigerGoatAction(TigerGoatActionKind.CAPTURE, from, to)

internal val baitCases = listOf(
    BlockadeLine(TigerGoatEndgamePuzzle.SOUTH_BAIT, 473,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "0000004c000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e0902101602090e020d12020e090203040209" +
            "0e020c0d020e0902070c02090e4b788c59",
        listOf(walk(8, 9), jump(14, 24), walk(13, 14), walk(24, 19), walk(23, 24))),
    BlockadeLine(TigerGoatEndgamePuzzle.NORTH_BAIT, 365,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "0000004c000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e0902191c02090e020d12020e0d021718020d" +
            "0e020809020e0d020601020d0e08283edc",
        listOf(walk(18, 13), jump(14, 4), walk(13, 14), walk(4, 9), walk(12, 8), walk(9, 4), walk(8, 9))),
    BlockadeLine(TigerGoatEndgamePuzzle.EDGE_BAIT, 1645,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "00000050000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e0902221f020904020201022322021a1b0222" +
            "2302060a02040902101602232202130e022223021f220209049c612db8",
        listOf(walk(8, 9), jump(4, 2), walk(9, 4), walk(2, 3), walk(12, 8), walk(3, 2), walk(17, 12), walk(2, 3), walk(7, 2))),
)

internal val hardBlockades = listOf(
    BlockadeLine(TigerGoatEndgamePuzzle.MOUNTAIN_GATE, 353,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "00000062000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e09020c1202090402100a0204090211100209" +
            "0402242102040902210e020904021011022324021318022423020e1302040902080e02090402201f02232002" +
            "121602202302060b022324022223020409020a10020904020d12020409020b06020904d7133c8f",
        listOf(walk(31, 34), walk(4, 9), walk(2, 8), walk(9, 4), walk(6, 2), walk(4, 9), walk(3, 4))),
    BlockadeLine(TigerGoatEndgamePuzzle.LOWER_CORNER, 314,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "00000056000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e09020f0a0209040210150204090213120209" +
            "04020a1b02040902171602090e021b1e020e0902060b02090e020304020e1302080902131802111002181772" +
            "e10023",
        listOf(walk(9, 14), walk(23, 24), walk(18, 19), walk(24, 23), walk(12, 18), walk(23, 24), walk(18, 23))),
    BlockadeLine(TigerGoatEndgamePuzzle.NORTH_EDGE, 335,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "0000005a000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e0902111202090e02100a020e090203040209" +
            "0e02060b020e0902080e02090802201f020809021f20020908020c06020809020a1002090802191c02080902" +
            "060c020908021218020803928e7252",
        listOf(walk(2, 8), walk(3, 2), walk(8, 3), walk(2, 1), walk(5, 6), walk(1, 2), walk(6, 1))),
    BlockadeLine(TigerGoatEndgamePuzzle.CROSS_BLOCK, 420,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "0000005a000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e0902030402090e02060a020e090217120209" +
            "0e021a1b020e0902101502090e021b1e020e09020a1b02090e02191a020e0902020102090e020802020e0902" +
            "1510020908020c06020803cbda7abd",
        listOf(walk(19, 14), walk(3, 8), walk(4, 9), walk(8, 3), walk(7, 8), walk(3, 4), walk(8, 3))),
    BlockadeLine(TigerGoatEndgamePuzzle.CORNER_RELAY, 441,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "00000050000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e09020c1202090e02070c020e09020f140209" +
            "04021716020409021615020904020c0b02040902080e0209083e3b75c3",
        listOf(walk(2, 7), walk(8, 9), walk(13, 8), walk(9, 4), walk(6, 2), walk(4, 9), walk(3, 4))),
    BlockadeLine(TigerGoatEndgamePuzzle.NORTH_CHASE, 343,
        "4d4f4354020100010e0000000000000002020200010200020100020202000000000000000000000000000000" +
            "00000046000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c" +
            "030c0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e" +
            "0901ff1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b02232002" +
            "1b0a020e0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100" +
            "020e1302181202130e021218020e0902181302090e020403020e0902080e020908020d1202080d59986bc0",
        listOf(walk(16, 11), walk(13, 8), walk(12, 13), walk(8, 9), walk(13, 8), walk(9, 4), walk(8, 9))),
)
