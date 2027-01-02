package com.masterofchessstrategy.games.go

import com.masterofchessstrategy.engine.*
import com.masterofchessstrategy.progress.EndgameRewardTotals
import org.junit.Assert.*
import org.junit.Test

class GoEndgameLibraryTest {
    @Test fun catalogHasStableUniqueMetadataAndLinearDifficultyOrder() {
        val puzzles = GoEndgameLibrary.puzzles
        assertEquals(37, puzzles.size); assertEquals(puzzles.size, puzzles.map { it.id }.toSet().size)
        assertTrue(puzzles.all { it.setup.size % 2 == 0 })
        assertEquals(setOf(9, 13, 19), puzzles.map { it.boardSize }.toSet())
        assertEquals(GoEndgameLevel.entries, puzzles.map { it.level }.distinct())
        assertEquals(listOf("corner-capture", "side-capture", "escape-atari", "bridge-groups", "capture-pair",
            "connect-under-pressure", "two-corners-two-moves", "corner-counter-capture", "connect-between-white-groups"),
            puzzles.take(9).map { it.id })
        assertEquals(GoEndgameTheme.entries.toSet(),
            puzzles.map { it.theme }.toSet())
    }

    @Test fun everyAuthoredSetupAndAnswerPassThroughRulesEngine() {
        for (puzzle in GoEndgameLibrary.puzzles.filter { it.maxBlackMoves == 1 }) {
            val plan = GoEndgameLibrary.open(puzzle, factory)
            val session = GoEndgameSession(plan, factory)
            val initial = session.state()
            val solved = session.answer(puzzle.answer)
            assertFalse(initial.completed); assertTrue(solved.completed); assertEquals(1, solved.attempts)
            assertEquals(GoStone.BLACK.code, solved.stones[puzzle.answer.y * puzzle.boardSize + puzzle.answer.x])
            puzzle.captured.forEach { assertEquals(GoStone.EMPTY.code, solved.stones[it.y * puzzle.boardSize + it.x]) }
        }
    }

    @Test fun rewardsUseKnownFirstClearIdsAndTheirVersionedDifficultyValues() {
        val puzzles = GoEndgameLibrary.puzzles
        val older = GoEndgameProgress(puzzles.take(7).map { it.id }.toSet(), legacyClears = 7)
        val decoded = checkNotNull(GoEndgameProgressCodec.decode(GoEndgameProgressCodec.encode(older)))
        assertEquals(EndgameRewardTotals(7, 7, 120), GoEndgameLibrary.rewards(decoded.completedIds))
        assertEquals(EndgameRewardTotals(9, 9, 200), GoEndgameLibrary.rewards(puzzles.take(9).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(10, 10, 280), GoEndgameLibrary.rewards(puzzles.take(10).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(12, 12, 340), GoEndgameLibrary.rewards(puzzles.take(12).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(13, 13, 420), GoEndgameLibrary.rewards(puzzles.take(13).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(14, 14, 460), GoEndgameLibrary.rewards(puzzles.take(14).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(16, 16, 540), GoEndgameLibrary.rewards(puzzles.take(16).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(17, 17, 580), GoEndgameLibrary.rewards(puzzles.take(17).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(18, 18, 620), GoEndgameLibrary.rewards(puzzles.take(18).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(19, 19, 660), GoEndgameLibrary.rewards(puzzles.take(19).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(20, 20, 680), GoEndgameLibrary.rewards(puzzles.take(20).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(21, 21, 700), GoEndgameLibrary.rewards(puzzles.take(21).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(24, 24, 820), GoEndgameLibrary.rewards(puzzles.take(24).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(25, 25, 900), GoEndgameLibrary.rewards(puzzles.take(25).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(26, 26, 980), GoEndgameLibrary.rewards(puzzles.take(26).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(29, 29, 1100), GoEndgameLibrary.rewards(puzzles.take(29).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(30, 30, 1140), GoEndgameLibrary.rewards(puzzles.take(30).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(31, 31, 1180), GoEndgameLibrary.rewards(puzzles.take(31).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(34, 34, 1300), GoEndgameLibrary.rewards(puzzles.take(34).map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(37, 37, 1540), GoEndgameLibrary.rewards(puzzles.map { it.id }.toSet()))
        assertEquals(EndgameRewardTotals(), GoEndgameLibrary.rewards(setOf("unknown")))
        assertEquals(GoEndgameLibrary.rewards(older.completedIds),
            GoEndgameLibrary.rewards(older.complete(puzzles.first().id).completedIds))
    }

    @Test fun oldFullClearOpensOnlyTheFirstNewMasterAndKeepsTheOldRewards() {
        val old = GoEndgameLibrary.mainline.take(34)
        val ids = old.map { it.id }.toSet()
        val prior = GoEndgameProgress(ids, old.last().id)
        val encoded = GoEndgameProgressCodec.encode(prior)
        var updated = checkNotNull(GoEndgameProgressCodec.decode(encoded))
        assertArrayEquals(encoded, GoEndgameProgressCodec.encode(updated))
        val additions = GoEndgameLibrary.mainline.drop(34)
        assertEquals(listOf("bridge-third-eye", "triple-eye-capture", "defend-two-pockets"), additions.map { it.id })
        additions.forEachIndexed { index, puzzle ->
            assertEquals(additions.take(index + 1), additions.filter { updated.isUnlocked(it.id) })
            updated = updated.complete(puzzle.id)
            assertEquals(1380 + 80 * index, GoEndgameLibrary.rewards(updated.completedIds).score)
        }
    }

    @Test fun tacticalCatalogPuzzleKeepsPlayingUntilBothCapturesAreComplete() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("two-corners-two-moves"))
        val session = GoEndgameSession(GoEndgameLibrary.open(puzzle, factory), factory)
        val initial = session.state()
        val first = session.answer(puzzle.answer)
        assertFalse(first.completed)
        assertEquals(1, first.attempts)
        assertTrue(first.feedback.contains("剩余 1 手"))
        assertTrue(initial.stones != first.stones)
        val completed = session.answer(BoardPosition(8, 7))
        assertTrue(completed.completed)
        assertEquals(2, completed.attempts)
        assertEquals(initial, session.reset())
    }

    @Test fun wrongLegalMoveDoesNotMutatePositionAndCorrectRetryCompletes() {
        val puzzle = GoEndgameLibrary.puzzles.first()
        val session = GoEndgameSession(GoEndgameLibrary.open(puzzle, factory), factory)
        val initial = session.state()
        val wrong = session.answer(BoardPosition(4, 4))
        assertFalse(wrong.completed); assertEquals(1, wrong.attempts); assertEquals(initial.stones, wrong.stones)
        val solved = session.answer(puzzle.answer)
        assertTrue(solved.completed); assertEquals(2, solved.attempts)
    }

    @Test fun twoMoveLifeRejectsRefutedAndWastedMovesWithoutLosingCheckpoint() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-life-counter-capture"))
        val session = GoEndgameSession(GoEndgameLibrary.open(puzzle, factory), factory)
        val initial = session.state()
        val refuted = session.answer(BoardPosition(0, 0))
        assertEquals(initial.stones, refuted.stones)
        assertNull(refuted.lastMoveIndex)
        val defended = session.answer(puzzle.answer)
        assertFalse(defended.completed)
        assertEquals(GoStone.WHITE.code, defended.stones[3])
        assertEquals(3, defended.lastMoveIndex)
        assertTrue(defended.feedback.contains("剩余 1 手"))
        val wasted = session.answer(BoardPosition(6, 6))
        assertEquals(defended.stones, wasted.stones)
        assertFalse(wasted.completed)
        val solved = session.answer(BoardPosition(2, 0))
        assertTrue(solved.completed)
        assertEquals(4, solved.attempts)
        assertEquals(setOf(BoardPosition(0, 0), BoardPosition(3, 0)), solved.trueEyes)
        assertEquals(initial, session.reset())
    }

    @Test fun illegalMoveDoesNotMutatePositionOrConsumeAnswer() {
        val puzzle = GoEndgameLibrary.puzzles.first()
        val session = GoEndgameSession(GoEndgameLibrary.open(puzzle, factory), factory)
        val initial = session.state(); val occupied = puzzle.setup.first()
        val rejected = session.answer(occupied)
        assertFalse(rejected.completed); assertEquals(initial.stones, rejected.stones)
        assertTrue(rejected.feedback.contains("不符合")); assertTrue(session.answer(puzzle.answer).completed)
    }

    @Test fun resetRestoresImmutableInitialPositionAndAttemptCounter() {
        val puzzle = GoEndgameLibrary.puzzles[1]
        val session = GoEndgameSession(GoEndgameLibrary.open(puzzle, factory), factory)
        val initial = session.state().stones
        assertTrue(session.answer(puzzle.answer).completed)
        val reset = session.reset()
        assertFalse(reset.completed); assertEquals(0, reset.attempts); assertNull(reset.lastMoveIndex)
        assertEquals(initial, reset.stones)
    }

    @Test fun planBytesAndReturnedStateAreDefensiveCopies() {
        val plan = GoEndgameLibrary.open(GoEndgameLibrary.puzzles.first(), factory)
        val expected = plan.copyInitialBytes(); plan.copyInitialBytes()[0] = 99
        assertArrayEquals(expected, plan.copyInitialBytes())
        val session = GoEndgameSession(plan, factory); val expectedStones = session.state().stones
        val external = session.state().stones as MutableList<Int>; external[0] = 99
        assertEquals(expectedStones, session.state().stones)
    }

    @Test fun invalidExpectedCaptureIsRejectedAndAllCandidatesClose() {
        val puzzle = GoEndgamePuzzle("bad-capture", "坏提子", GoEndgameTheme.CAPTURE, GoEndgameLevel.SIMPLE,
            "验证", "验证", 9, listOf(BoardPosition(0, 0), BoardPosition(8, 8)), BoardPosition(1, 0),
            setOf(BoardPosition(8, 8)))
        val engines = mutableListOf<GridRules>()
        try {
            GoEndgameLibrary.open(puzzle) { size, _, _ -> GridRules(size).also(engines::add) }
            fail("Invalid capture expectation accepted")
        } catch (_: IllegalArgumentException) { }
        assertEquals(2, engines.size); assertTrue(engines.all { it.closed })
    }

    @Test fun uiUnlockPolicyRequiresImmediatelyPreviousPuzzle() {
        val first = GoEndgameLibrary.puzzles[0]; val second = GoEndgameLibrary.puzzles[1]
        val third = GoEndgameLibrary.puzzles[2]
        assertTrue(GoEndgameUiState(loading = false).isUnlocked(first.id))
        assertFalse(GoEndgameUiState(loading = false).isUnlocked(second.id))
        assertTrue(GoEndgameUiState(loading = false, completedIds = setOf(first.id)).isUnlocked(second.id))
        assertFalse(GoEndgameUiState(loading = false, completedIds = setOf(first.id)).isUnlocked(third.id))
    }

    @Test fun alternateLegalConnectionThatMeetsGoalIsAcceptedWithoutMatchingReferencePoint() {
        val targets = setOf(BoardPosition(0, 1), BoardPosition(2, 1))
        val puzzle = GoEndgamePuzzle("two-bridges", "两种连接", GoEndgameTheme.CONNECTION, GoEndgameLevel.SIMPLE,
            "连接两组", "已连接", 9, listOf(BoardPosition(0, 0), BoardPosition(8, 8),
                BoardPosition(0, 1), BoardPosition(7, 7), BoardPosition(2, 0), BoardPosition(6, 6),
                BoardPosition(2, 1), BoardPosition(5, 5)), BoardPosition(1, 0), targetStones = targets)
        val plan = GoEndgameLibrary.open(puzzle, factory)
        val result = GoEndgameSession(plan, factory).answer(BoardPosition(1, 1))
        assertTrue(result.completed); assertEquals(10, result.lastMoveIndex)
    }

    @Test fun legalReferenceMoveThatDoesNotConnectTargetsIsRejected() {
        val puzzle = GoEndgamePuzzle("false-bridge", "错误连接", GoEndgameTheme.CONNECTION, GoEndgameLevel.SIMPLE,
            "连接两组", "已连接", 9, listOf(BoardPosition(0, 1), BoardPosition(8, 8),
                BoardPosition(2, 1), BoardPosition(7, 7)), BoardPosition(4, 4),
            targetStones = setOf(BoardPosition(0, 1), BoardPosition(2, 1)))
        try { GoEndgameLibrary.open(puzzle, factory); fail("Disconnected answer accepted") }
        catch (_: IllegalArgumentException) { }
    }

    @Test fun escapeFixtureMustStartInAtariBeforeClaimingToEscape() {
        val puzzle = GoEndgamePuzzle("false-atari", "错误打吃", GoEndgameTheme.ESCAPE, GoEndgameLevel.SIMPLE,
            "逃出打吃", "已逃出", 9, listOf(BoardPosition(4, 4), BoardPosition(8, 8)),
            BoardPosition(4, 5), targetStones = setOf(BoardPosition(4, 4)))
        try { GoEndgameLibrary.open(puzzle, factory); fail("Non-atari fixture accepted") }
        catch (_: IllegalArgumentException) { }
    }

    @Test fun sharedGroupsAndEyeTacticsHaveOneWinningPointEach() {
        val ids = listOf("shared-escape", "connection-counter-capture", "repair-separated-eye",
            "split-countercapture", "four-arm-link", "corner-eye-capture")
        for (id in ids) {
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            val plan = GoEndgameLibrary.open(puzzle, factory)
            val moves = factory(puzzle.boardSize, 15, 0).use { engine ->
                assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
                engine.legalActions().filterIsInstance<GoAction.Place>()
            }
            val session = GoEndgameSession(plan, factory)
            val initial = session.state()
            val winners = moves.mapNotNull { move ->
                val result = session.answer(move.point)
                if (result.completed) {
                    session.reset()
                    move.point
                } else {
                    assertEquals(initial.stones, result.stones)
                    null
                }
            }
            assertEquals(id, listOf(puzzle.answer), winners)
        }
    }

    @Test fun previousFinalPuzzleUnlocksOnlyTheFirstNewChallengeWithoutChangingOldRewards() {
        val ids = GoEndgameLibrary.puzzles.map { it.id }
        val oldIds = ids.take(26).toSet()
        val old = GoEndgameProgress(oldIds, "edge-four-move-chase", legacyClears = 26)
        val bytes = GoEndgameProgressCodec.encode(old)
        val restored = checkNotNull(GoEndgameProgressCodec.decode(bytes))
        assertArrayEquals(bytes, GoEndgameProgressCodec.encode(restored))
        assertEquals(EndgameRewardTotals(26, 26, 980), GoEndgameLibrary.rewards(restored.completedIds))
        assertTrue(restored.isUnlocked("shared-escape"))
        assertFalse(restored.isUnlocked("connection-counter-capture"))
        assertFalse(restored.isUnlocked("repair-separated-eye"))
        assertTrue(restored.complete("shared-escape").isUnlocked("connection-counter-capture"))
    }

    private val factory: (Int, Int, Int) -> GoRecordEngine = { size, _, _ -> GridRules(size) }

    internal class GridRules(override val boardSize: Int) : GoRecordEngine {
        private var board = IntArray(boardSize * boardSize)
        private val events = mutableListOf<GoAction>()
        var closed = false
        override val gameType = GameType.GO
        override val currentPlayer get() = PlayerId(events.size % 2)
        override val blackKomiQuarters = 15
        override val handicapStones = 0
        override val phase get() = if (events.takeLast(2) == listOf(GoAction.Pass, GoAction.Pass)) GoPhase.SCORING else GoPhase.PLAYING
        override fun stoneAt(point: BoardPosition) = GoStone.entries[board[index(point)]]
        override fun apply(action: GoAction): ActionResult {
            if (phase != GoPhase.PLAYING) return ActionResult.Rejected(EngineError.ILLEGAL_ACTION)
            if (action == GoAction.Pass) { events += action; return ActionResult.Accepted }
            if (action !is GoAction.Place || action.point.x !in 0 until boardSize || action.point.y !in 0 until boardSize ||
                board[index(action.point)] != 0) return ActionResult.Rejected(EngineError.ILLEGAL_ACTION)
            val old = board.copyOf(); val color = events.size % 2 + 1; board[index(action.point)] = color
            neighbors(action.point).filter { board[index(it)] != 0 && board[index(it)] != color }
                .map(::group).distinctBy { it.toSet() }.filter { liberties(it).isEmpty() }
                .flatten().forEach { board[index(it)] = 0 }
            if (liberties(group(action.point)).isEmpty()) { board = old; return ActionResult.Rejected(EngineError.ILLEGAL_ACTION) }
            events += action; return ActionResult.Accepted
        }
        override fun undo() = false
        override fun serialize(): ByteArray = ByteArray(2 + events.size * 2).also { out ->
            out[0] = boardSize.toByte(); out[1] = events.size.toByte()
            events.forEachIndexed { i, event -> val p = if (event is GoAction.Place) event.point.y * boardSize + event.point.x else boardSize * boardSize
                out[2 + i * 2] = p.toByte(); out[3 + i * 2] = (p ushr 8).toByte() }
        }
        override fun restore(data: ByteArray): RestoreResult {
            if (data.size < 2 || data.size != 2 + (data[1].toInt() and 255) * 2 || data[0].toInt() != boardSize)
                return RestoreResult.Rejected(EngineError.CORRUPTED_DATA)
            board.fill(0); events.clear()
            for (o in 2 until data.size step 2) { val n = (data[o].toInt() and 255) or ((data[o + 1].toInt() and 255) shl 8)
                val action = if (n == boardSize * boardSize) GoAction.Pass else GoAction.Place(BoardPosition(n % boardSize, n / boardSize))
                if (n !in 0..board.size || apply(action) != ActionResult.Accepted)
                    return RestoreResult.Rejected(EngineError.CORRUPTED_DATA) }
            return RestoreResult.Restored
        }
        override fun reset() { board.fill(0); events.clear() }
        override fun legalActions(): List<GoAction> {
            if (phase != GoPhase.PLAYING) return emptyList()
            val saved = board.copyOf(); val history = events.toList()
            val moves = board.indices.filter { saved[it] == 0 }.mapNotNull { index ->
                val action = GoAction.Place(BoardPosition(index % boardSize, index / boardSize))
                val legal = apply(action) == ActionResult.Accepted
                board = saved.copyOf(); events.clear(); events.addAll(history)
                action.takeIf { legal }
            }
            return moves + GoAction.Pass
        }
        override fun gameResult() = GameResult.ONGOING
        override fun scoringState() = GoScoringState(phase, 0, false, false, emptyList())
        override fun previewScore(): GoAreaScore? = null
        override fun finalScore(): GoAreaScore? = null
        override fun exportSgf() = "(;GM[1]SZ[$boardSize])"
        override fun restoreSgf(text: String) = RestoreResult.Rejected(EngineError.UNSUPPORTED)
        override fun eventHistory() = events.toList()
        override fun close() { closed = true }
        private fun index(p: BoardPosition) = p.y * boardSize + p.x
        private fun neighbors(p: BoardPosition) = listOf(p.x - 1 to p.y, p.x + 1 to p.y, p.x to p.y - 1, p.x to p.y + 1)
            .filter { it.first in 0 until boardSize && it.second in 0 until boardSize }.map { BoardPosition(it.first, it.second) }
        private fun group(start: BoardPosition): List<BoardPosition> {
            val color = board[index(start)]; val seen = mutableSetOf(start); val queue = ArrayDeque<BoardPosition>(); queue.add(start)
            while (queue.isNotEmpty()) neighbors(queue.removeFirst()).filter { board[index(it)] == color && seen.add(it) }.forEach(queue::add)
            return seen.toList()
        }
        private fun liberties(group: List<BoardPosition>) = group.flatMap(::neighbors).filter { board[index(it)] == 0 }.toSet()
    }
}
