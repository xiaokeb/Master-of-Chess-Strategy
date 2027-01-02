package com.masterofchessstrategy.games.go

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.BoardPosition
import com.masterofchessstrategy.engine.GoAction
import com.masterofchessstrategy.engine.GoStone
import com.masterofchessstrategy.engine.NativeGoEngine
import com.masterofchessstrategy.engine.RestoreResult
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GoEndgameNativeInstrumentedTest {
    @Test fun distantCountercapturePunishesTakingTheCornerFirst() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("distant-countercapture"))
        val plan = GoEndgameLibrary.open(puzzle)
        val solver = GoCaptureSolver(checkNotNull(plan.tacticalCapture).puzzle)
        NativeGoEngine(puzzle.boardSize).use { native ->
            assertEquals(RestoreResult.Restored, native.restore(plan.copyInitialBytes()))
            val candidates = native.legalActions().filterIsInstance<GoAction.Place>()
            assertEquals(63, candidates.size)
            for (move in candidates) {
                assertEquals(RestoreResult.Restored, native.restore(plan.copyInitialBytes()))
                assertEquals(ActionResult.Accepted, native.apply(move))
                val proof = solver.afterBlackMove(native.serialize(), 1)
                val expected = if (move.point == puzzle.answer) GoCaptureProofResult.PROVEN else GoCaptureProofResult.REFUTED
                assertEquals(move.toString(), expected, proof.result)
                if (move.point != BoardPosition(0, 7)) continue
                val rescue = GoAction.Place(BoardPosition(8, 0))
                assertEquals(rescue, proof.defense)
                assertEquals(ActionResult.Accepted, native.apply(rescue))
                for (x in 5..7) assertEquals(GoStone.EMPTY, native.stoneAt(BoardPosition(x, 0)))
                assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(puzzle.answer)))
                assertEquals(GoStone.WHITE, native.stoneAt(BoardPosition(4, 0)))
            }
        }
    }

    @Test fun diagonalPairHasOnlyOneWinningFirstMove() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("diagonal-shared-exits"))
        val plan = GoEndgameLibrary.open(puzzle)
        val solver = GoCaptureSolver(checkNotNull(plan.tacticalCapture).puzzle)
        NativeGoEngine(puzzle.boardSize).use { native ->
            for (y in 0 until puzzle.boardSize) for (x in 0 until puzzle.boardSize) {
                val point = BoardPosition(x, y)
                if (point in puzzle.setup) continue
                assertEquals(RestoreResult.Restored, native.restore(plan.copyInitialBytes()))
                assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(point)))
                val proof = solver.afterBlackMove(native.serialize(), 1)
                val expected = if (point == BoardPosition(4, 4)) GoCaptureProofResult.PROVEN
                    else GoCaptureProofResult.REFUTED
                assertEquals(point.toString(), expected, proof.result)
            }
        }
    }

    @Test fun fourMoveEdgeChaseNeedsTheEntireLineAndRejectsPushingWhiteTheWrongWay() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("edge-four-move-chase"))
        val plan = GoEndgameLibrary.open(puzzle)
        val tactic = checkNotNull(plan.tacticalCapture)
        assertEquals(GoAction.Place(BoardPosition(0, 5)), tactic.firstMoveProof.defense)
        assertTrue(tactic.firstMoveProof.defenses > 65)
        val solver = GoCaptureSolver(tactic.puzzle)
        NativeGoEngine(puzzle.boardSize).use { native ->
            assertEquals(RestoreResult.Restored, native.restore(plan.copyInitialBytes()))
            assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(puzzle.answer)))
            val short = solver.afterBlackMove(native.serialize(), 2)
            assertEquals(GoCaptureProofResult.REFUTED, short.result)
            assertEquals(GoAction.Place(BoardPosition(0, 5)), short.defense)
            assertEquals(RestoreResult.Restored, native.restore(plan.copyInitialBytes()))
            assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(BoardPosition(0, 5))))
            val wrong = solver.afterBlackMove(native.serialize(), 3)
            assertEquals(GoCaptureProofResult.REFUTED, wrong.result)
            assertEquals(GoAction.Place(BoardPosition(0, 3)), wrong.defense)
        }
        val session = GoEndgameSession(plan)
        val moves = listOf(puzzle.answer, BoardPosition(1, 5), BoardPosition(1, 6), BoardPosition(0, 7))
        moves.forEachIndexed { index, point ->
            val state = session.answer(point)
            assertEquals(index + 1, session.acceptedBlackMoves)
            assertEquals(index == moves.lastIndex, state.completed)
        }
        assertEquals(GoStone.EMPTY.code, session.state().stones[4 * puzzle.boardSize])
    }

    @Test fun threeEnclosedExitsAcceptsEveryOpeningOrderButRejectsADistantMove() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("three-enclosed-exits"))
        val plan = GoEndgameLibrary.open(puzzle)
        val exits = listOf(BoardPosition(3, 4), BoardPosition(4, 3), BoardPosition(5, 4))
        NativeGoEngine(puzzle.boardSize).use { native ->
            assertEquals(RestoreResult.Restored, native.restore(plan.copyInitialBytes()))
            assertEquals(exits.toSet(), goEndgameLiberties(native, goEndgameGroup(native, puzzle.captured.single())))
        }
        val proof = checkNotNull(plan.tacticalCapture).firstMoveProof
        assertEquals(GoCaptureProofResult.PROVEN, proof.result)
        assertTrue(proof.defenses > 50)
        val session = GoEndgameSession(plan)
        val initial = session.state()
        val wrong = session.answer(BoardPosition(8, 8))
        assertEquals(initial.stones, wrong.stones)
        assertTrue(wrong.feedback.contains("剩余步数内完成"))
        for (firstPoint in exits) {
            session.reset()
            val first = session.answer(firstPoint)
            assertFalse(first.completed)
            assertTrue(first.feedback.contains("剩余 2 手"))
            val next = exits.filterNot { it == firstPoint }
            val second = session.answer(next.first())
            assertFalse(second.completed)
            assertTrue(second.feedback.contains("剩余 1 手"))
            assertTrue(session.answer(next.last()).completed)
        }
    }

    @Test fun threeAuthoredTwoMovePuzzlesProveEveryReplyAndCompleteViaTheCatalog() {
        val expected = listOf(
            Triple("sealed-interior-liberties", BoardPosition(5, 4), 64),
            Triple("edge-extension-net", BoardPosition(0, 6), 71),
            Triple("shared-liberty-squeeze", BoardPosition(4, 4), 66),
        )
        for ((id, continuation, defenses) in expected) {
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            val plan = GoEndgameLibrary.open(puzzle)
            val proof = checkNotNull(plan.tacticalCapture).firstMoveProof
            assertEquals(id, GoCaptureProofResult.PROVEN, proof.result)
            assertEquals(id, defenses, proof.defenses)
            if (id == "edge-extension-net") {
                assertEquals(GoAction.Place(BoardPosition(0, 5)), proof.defense)
            }
            val exercise = GoEndgameSession(plan)
            val first = exercise.answer(puzzle.answer)
            assertFalse(id, first.completed)
            assertTrue(id, first.feedback.contains("剩余 1 手"))
            assertTrue(id, puzzle.captured.all { first.stones[it.y * puzzle.boardSize + it.x] == GoStone.WHITE.code })
            val solved = exercise.answer(continuation)
            assertTrue(id, solved.completed)
            assertEquals(id, 2, solved.attempts)
            assertTrue(id, puzzle.captured.all { solved.stones[it.y * puzzle.boardSize + it.x] == GoStone.EMPTY.code })
        }
    }
    @Test fun expandedHardChapterHasOneSolutionPerBoard() {
        for (puzzle in GoEndgameLibrary.puzzles.slice(31..33)) {
            val plan = GoEndgameLibrary.open(puzzle)
            val candidates = NativeGoEngine(puzzle.boardSize).use { engine ->
                assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
                engine.legalActions().filterIsInstance<GoAction.Place>()
            }
            assertEquals(81 - puzzle.setup.size, candidates.size)
            val session = GoEndgameSession(plan)
            val winners = candidates.mapNotNull { move ->
                val result = session.answer(move.point)
                if (!result.completed) return@mapNotNull null
                when (puzzle.theme) {
                    GoEndgameTheme.ESCAPE -> {
                        assertEquals(GoStone.EMPTY.code, result.stones[4 * 9 + 3])
                        assertEquals(GoStone.EMPTY.code, result.stones[4 * 9 + 5])
                    }
                    GoEndgameTheme.CONNECTION -> assertEquals(4, puzzle.targetStones.size)
                    GoEndgameTheme.LIFE -> assertEquals(setOf(BoardPosition(0, 0), BoardPosition(2, 0)), result.trueEyes)
                    else -> fail("Unexpected expansion theme")
                }
                session.reset()
                move.point
            }
            assertEquals(puzzle.id, listOf(puzzle.answer), winners)
        }
    }

    @Test fun allAuthoredSetupsAndAnswersRunThroughRealNativeRules() {
        for (puzzle in GoEndgameLibrary.puzzles) {
            val plan = GoEndgameLibrary.open(puzzle)
            val session = GoEndgameSession(plan)
            val initial = session.state()
            val first = session.answer(puzzle.answer)
            val solved = when (puzzle.maxBlackMoves) {
                1 -> first
                2 -> {
                    assertFalse(first.completed)
                    assertTrue(first.feedback.contains("剩余 1 手"))
                    session.answer(when (puzzle.id) {
                        "corner-life-counter-capture" -> BoardPosition(2, 0)
                        "defend-two-pockets" -> BoardPosition(6, 0)
                        "corner-snapback" -> puzzle.answer
                        "sealed-interior-liberties" -> BoardPosition(5, 4)
                        "edge-extension-net" -> BoardPosition(0, 6)
                        "shared-liberty-squeeze" -> BoardPosition(4, 4)
                        "diagonal-shared-exits" -> BoardPosition(3, 3)
                        "distant-countercapture" -> BoardPosition(0, 7)
                        else -> BoardPosition(8, 7)
                    })
                }
                3 -> {
                    assertFalse(first.completed)
                    assertTrue(first.feedback.contains("剩余 2 手"))
                    val remaining = when (puzzle.id) {
                        "three-enclosed-exits" -> listOf(BoardPosition(4, 3), BoardPosition(5, 4))
                        else -> listOf(BoardPosition(8, 7), BoardPosition(7, 8))
                    }
                    val second = session.answer(remaining.first())
                    assertFalse(second.completed)
                    assertTrue(second.feedback.contains("剩余 1 手"))
                    session.answer(remaining.last())
                }
                4 -> {
                    assertFalse(first.completed)
                    assertTrue(first.feedback.contains("剩余 3 手"))
                    session.answer(BoardPosition(1, 5))
                    session.answer(BoardPosition(1, 6))
                    session.answer(BoardPosition(0, 7))
                }
                else -> error("No verified continuation for ${puzzle.id}")
            }
            assertFalse(initial.completed); assertTrue(puzzle.id, solved.completed)
            puzzle.captured.forEach { assertEquals(GoStone.EMPTY.code,
                solved.stones[it.y * puzzle.boardSize + it.x]) }
            assertEquals(initial.stones, session.reset().stones)
        }
    }

    @Test fun authoredTacticsAcceptExactlyTheVerifiedPlacements() {
        val expected = mapOf(
            "bridge-third-eye" to setOf(BoardPosition(4, 1)),
            "triple-eye-capture" to setOf(BoardPosition(4, 4)),
            "corner-counter-capture" to setOf(BoardPosition(0, 1)),
            "connect-between-white-groups" to setOf(BoardPosition(9, 8), BoardPosition(9, 9)),
            "corner-separate-eyes" to setOf(BoardPosition(1, 0)),
            "link-one-eye-groups" to setOf(BoardPosition(2, 0)),
            "interior-three-eyes" to setOf(BoardPosition(6, 5)),
            "shared-liberty-double-capture" to setOf(BoardPosition(4, 4)),
            "join-three-groups" to setOf(BoardPosition(6, 6)),
            "corner-ko-capture" to setOf(BoardPosition(1, 2)),
            "shared-liberty-triple-capture" to setOf(BoardPosition(9, 9)),
            "edge-escape-link" to setOf(BoardPosition(0, 7)),
            "corner-bent-chain-capture" to setOf(BoardPosition(12, 2)),
        )
        for ((id, solutions) in expected) {
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            val plan = GoEndgameLibrary.open(puzzle)
            val moves = NativeGoEngine(puzzle.boardSize).use { engine ->
                assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
                engine.legalActions().filterIsInstance<GoAction.Place>()
            }
            val exercise = GoEndgameSession(plan)
            val accepted = moves.mapNotNull { action ->
                action.point.takeIf { exercise.answer(it).completed }?.also { exercise.reset() }
            }
            assertEquals(id, solutions, accepted.toSet())
        }
    }

    @Test fun sharedEscapeAndConnectionTacticsReachTheirDistinctRulesGoals() {
        val escape = checkNotNull(GoEndgameLibrary.puzzle("shared-escape"))
        val capture = checkNotNull(GoEndgameLibrary.puzzle("connection-counter-capture"))
        val life = checkNotNull(GoEndgameLibrary.puzzle("repair-separated-eye"))
        for (puzzle in listOf(escape, capture, life)) {
            val plan = GoEndgameLibrary.open(puzzle)
            val legalMoves = NativeGoEngine(puzzle.boardSize).use { engine ->
                assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
                engine.legalActions().filterIsInstance<GoAction.Place>()
            }
            val session = GoEndgameSession(plan)
            val winners = legalMoves.mapNotNull { move ->
                move.point.takeIf { session.answer(it).completed }?.also { session.reset() }
            }
            assertEquals(puzzle.id, listOf(puzzle.answer), winners)
        }
        NativeGoEngine(escape.boardSize).use { engine ->
            assertEquals(RestoreResult.Restored, engine.restore(GoEndgameLibrary.open(escape).copyInitialBytes()))
            val before = escape.targetStones.map { goEndgameGroup(engine, it) }
            assertEquals(2, before.distinct().size)
            assertTrue(before.all { goEndgameLiberties(engine, it) == setOf(escape.answer) })
            assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(escape.answer)))
            val group = goEndgameGroup(engine, escape.answer)
            assertTrue(group.containsAll(escape.targetStones))
            assertEquals(setOf(BoardPosition(3, 2), BoardPosition(3, 4)), goEndgameLiberties(engine, group))
        }
        NativeGoEngine(capture.boardSize).use { engine ->
            assertEquals(RestoreResult.Restored, engine.restore(GoEndgameLibrary.open(capture).copyInitialBytes()))
            val victim = BoardPosition(3, 2)
            assertEquals(GoStone.WHITE, engine.stoneAt(victim))
            assertEquals(setOf(capture.answer), goEndgameLiberties(engine, goEndgameGroup(engine, victim)))
            assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(capture.answer)))
            assertEquals(GoStone.EMPTY, engine.stoneAt(victim))
            assertTrue(goEndgameGroup(engine, capture.answer).containsAll(capture.targetStones))
        }
        val plan = GoEndgameLibrary.open(life)
        val eyes = setOf(BoardPosition(0, 1), BoardPosition(0, 3))
        val state = GoEndgameSession(plan).answer(life.answer)
        assertTrue(state.completed)
        assertEquals(eyes, state.trueEyes)
        NativeGoEngine(life.boardSize).use { engine ->
            assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
            assertEquals(2, life.targetStones.map { goEndgameGroup(engine, it) }.distinct().size)
            assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(life.answer)))
            assertTrue(goEndgameGroup(engine, life.answer).containsAll(life.targetStones))
            for (eye in eyes) {
                assertEquals(GoStone.EMPTY, engine.stoneAt(eye))
                assertNotEquals(ActionResult.Accepted, engine.apply(GoAction.Place(eye)))
            }
        }
    }

    @Test fun edgeEscapeConnectsTheEndangeredStonesToThreeLiberties() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("edge-escape-link"))
        val target = puzzle.targetStones.single()
        NativeGoEngine(puzzle.boardSize).use { engine ->
            assertEquals(RestoreResult.Restored, engine.restore(GoEndgameLibrary.open(puzzle).copyInitialBytes()))
            assertEquals(setOf(puzzle.answer), goEndgameLiberties(engine, goEndgameGroup(engine, target)))
            assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(puzzle.answer)))
            val saved = goEndgameGroup(engine, target)
            assertTrue(BoardPosition(1, 7) in saved)
            assertEquals(setOf(BoardPosition(0, 8), BoardPosition(1, 8), BoardPosition(2, 7)),
                goEndgameLiberties(engine, saved))
        }
    }

    @Test fun koCaptureRejectsImmediateRecaptureButAllowsItAfterExchange() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-ko-capture"))
        val plan = GoEndgameLibrary.open(puzzle)
        NativeGoEngine(puzzle.boardSize).use { engine ->
            assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
            assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(puzzle.answer)))
            val recapture = GoAction.Place(BoardPosition(1, 1))
            val checkpoint = engine.serialize()
            assertNotEquals(ActionResult.Accepted, engine.apply(recapture))
            assertArrayEquals(checkpoint, engine.serialize())
            assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(BoardPosition(7, 8))))
            assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(BoardPosition(7, 7))))
            assertEquals(ActionResult.Accepted, engine.apply(recapture))
            assertEquals(GoStone.EMPTY, engine.stoneAt(puzzle.answer))
        }
    }

    @Test fun snapbackProvesBothThrowInsAndCapturesTheFiveStoneGroup() {
        val puzzle = GoTacticalCaptureLibrary.cornerSnapback
        val plan = GoTacticalCaptureLibrary.open(puzzle)
        val options = NativeGoEngine(puzzle.boardSize).use { engine ->
            assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
            engine.legalActions().filterIsInstance<GoAction.Place>().map { it.point }
        }
        val exercise = GoTacticalCaptureSession(plan)
        val initial = exercise.state().stones
        val valid = mutableSetOf<BoardPosition>()
        for (point in options) {
            val first = exercise.answer(point)
            if (first.blackMoves == 0) {
                assertEquals(initial, first.stones)
            } else {
                valid += point
                assertFalse(first.completed)
                val defense = (first.defense as GoAction.Place).point
                assertEquals(GoStone.EMPTY.code, first.stones[point.y * puzzle.boardSize + point.x])
                assertEquals(GoStone.WHITE.code, first.stones[defense.y * puzzle.boardSize + defense.x])
                val finished = exercise.answer(point)
                assertTrue(finished.completed)
                assertEquals(2, finished.blackMoves)
                (puzzle.targets + defense).forEach { removed ->
                    assertEquals(GoStone.EMPTY.code, finished.stones[removed.y * puzzle.boardSize + removed.x])
                }
            }
            exercise.reset()
        }
        assertEquals(setOf(BoardPosition(0, 0), BoardPosition(1, 0)), valid)
    }

    @Test fun eachCompletedLifeGroupRejectsImmediateWhitePlayInEveryEye() {
        val eyesById = mapOf(
            "bridge-third-eye" to listOf(BoardPosition(1, 1), BoardPosition(7, 1), BoardPosition(4, 0)),
            "triple-eye-capture" to listOf(BoardPosition(3, 4), BoardPosition(5, 4), BoardPosition(4, 3)),
            "corner-separate-eyes" to listOf(BoardPosition(0, 0), BoardPosition(2, 0)),
            "link-one-eye-groups" to listOf(BoardPosition(0, 0), BoardPosition(4, 0)),
            "interior-three-eyes" to listOf(BoardPosition(5, 5), BoardPosition(7, 5), BoardPosition(6, 6)),
        )
        for ((id, eyes) in eyesById) {
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            val plan = GoEndgameLibrary.open(puzzle)
            NativeGoEngine(puzzle.boardSize).use { engine ->
                assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
                assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(puzzle.answer)))
                for (eye in eyes) {
                    assertEquals(GoStone.EMPTY, engine.stoneAt(eye))
                    assertFalse(engine.apply(GoAction.Place(eye)) == ActionResult.Accepted)
                }
            }
        }
    }

    @Test fun eitherPocketCanBeProtectedFirstAgainstEveryLegalWhiteResponse() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("defend-two-pockets"))
        val plan = GoEndgameLibrary.open(puzzle)
        NativeGoEngine(9).use { engine ->
            for (first in listOf(0, 1, 5, 6)) {
                assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
                assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(BoardPosition(first, 0))))
                assertFalse(goEndgameGoalReached(puzzle, engine))
                val moves = engine.legalActions().filter { it is GoAction.Place || it == GoAction.Pass }
                val remaining = if (first < 2) listOf(5, 6) else listOf(0, 1)
                assertTrue(GoAction.Pass in moves)
                assertTrue(remaining.all { GoAction.Place(BoardPosition(it, 0)) in moves })
                val afterFirst = engine.serialize()
                for (response in moves) {
                    assertEquals(RestoreResult.Restored, engine.restore(afterFirst))
                    assertEquals(ActionResult.Accepted, engine.apply(response))
                    val next = remaining.first { response != GoAction.Place(BoardPosition(it, 0)) }
                    assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(BoardPosition(next, 0))))
                    assertTrue(goEndgameGoalReached(puzzle, engine))
                }
            }
        }
    }

    @Test fun twoMoveLifeSurvivesBothLocalInvasionsAndPass() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-life-counter-capture"))
        val plan = GoEndgameLibrary.open(puzzle)
        val defenses = mapOf(
            GoAction.Place(BoardPosition(2, 0)) to BoardPosition(3, 0),
            GoAction.Place(BoardPosition(3, 0)) to BoardPosition(2, 0),
            GoAction.Pass to BoardPosition(2, 0),
        )
        for ((defense, reply) in defenses) {
            NativeGoEngine(puzzle.boardSize).use { engine ->
                assertEquals(RestoreResult.Restored, engine.restore(plan.copyInitialBytes()))
                assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(puzzle.answer)))
                assertFalse(goEndgameGoalReached(puzzle, engine))
                assertEquals(ActionResult.Accepted, engine.apply(defense))
                assertEquals(ActionResult.Accepted, engine.apply(GoAction.Place(reply)))
                assertTrue(goEndgameGoalReached(puzzle, engine))
            }
        }
        val alternate = GoEndgameSession(plan)
        assertEquals(GoStone.WHITE.code, alternate.answer(BoardPosition(2, 0)).stones[0])
        assertTrue(alternate.answer(BoardPosition(1, 0)).completed)
    }
}
