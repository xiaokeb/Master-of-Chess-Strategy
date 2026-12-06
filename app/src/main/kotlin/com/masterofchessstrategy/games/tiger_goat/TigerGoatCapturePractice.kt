package com.masterofchessstrategy.games.tiger_goat

import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatAction as NativeAction
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatActionKind as NativeActionKind
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoOpening

internal enum class TigerGoatCaptureExercise(val label: String, val instructions: String) {
    CONTINUE("练习转向连跳", "先让老虎向中央跳吃，再让同一只老虎转向跳吃。"),
    STOP("练习主动停跳", "这只老虎已经跳吃一次，仍有合法跳吃。请选择结束本回合，交给羊方。"),
}

internal enum class TigerGoatCapturePracticeStatus { IN_PROGRESS, COMPLETE, RETRY }

/** Runs the actual game controller against a fresh Native board without an active-match owner. */
internal class TigerGoatCapturePractice(private val exercise: TigerGoatCaptureExercise) : AutoCloseable {
    private val controller = newController(exercise)
    val boardSpec get() = controller.boardSpec
    val state get() = controller.uiState
    private val openingCaptured = state.value.captured

    fun status(board: TigerGoatDisplayState): TigerGoatCapturePracticeStatus {
        val capturedThisPractice = board.captured - openingCaptured
        val complete = when (exercise) {
            TigerGoatCaptureExercise.CONTINUE -> capturedThisPractice == 2
            TigerGoatCaptureExercise.STOP -> board.toMove == 2 && capturedThisPractice == 0
        }
        return when {
            complete -> TigerGoatCapturePracticeStatus.COMPLETE
            board.toMove != 1 || (exercise == TigerGoatCaptureExercise.STOP && capturedThisPractice > 0) ->
                TigerGoatCapturePracticeStatus.RETRY
            else -> TigerGoatCapturePracticeStatus.IN_PROGRESS
        }
    }

    fun tap(point: Int) {
        if (status(state.value) == TigerGoatCapturePracticeStatus.IN_PROGRESS) controller.onPointTap(point)
    }

    fun endChain() {
        if (status(state.value) == TigerGoatCapturePracticeStatus.IN_PROGRESS) controller.endChain()
    }

    override fun close() = controller.close()

    private fun newController(exercise: TigerGoatCaptureExercise): TigerGoatGameController {
        val native = NativeTigerGoatSession()
        try {
            TigerGoatAutoOpening.RING_RETURN.applyTo(native)
            if (exercise == TigerGoatCaptureExercise.STOP) {
                check(native.apply(NativeAction(NativeActionKind.CAPTURE, from = 10, to = 12)) == 0)
            }
            return TigerGoatGameController(NativeTigerGoatRulesSession(native))
        } catch (failure: Throwable) {
            native.close()
            throw failure
        }
    }
}
