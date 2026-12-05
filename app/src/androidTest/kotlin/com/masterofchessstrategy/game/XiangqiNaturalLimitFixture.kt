package com.masterofchessstrategy.game

import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.BoardMove
import com.masterofchessstrategy.engine.BoardPosition
import com.masterofchessstrategy.engine.ChineseChessFenCodec
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import com.masterofchessstrategy.engine.RestoreResult
import org.junit.Assert.assertEquals

/** Deterministic 120-ply no-capture game shared by app-level persistence tests. */
internal fun preparedNaturalLimitGame(): NativeChineseChessEngine {
    val engine = NativeChineseChessEngine()
    try {
        assertEquals(
            RestoreResult.Restored,
            engine.restore(ChineseChessFenCodec.parse(
                "5kr2/9/9/9/5P3/9/R8/9/9/5K3 w - - 0 1",
            ).toEngineState()),
        )
        val red = listOf(
            0 to 6, 1 to 6, 2 to 6, 3 to 6, 3 to 7, 3 to 8,
            3 to 9, 2 to 9, 1 to 9, 0 to 9, 0 to 8, 0 to 7,
        )
        val black = listOf(
            6 to 0, 7 to 0, 8 to 0, 8 to 1, 8 to 2,
            8 to 3, 7 to 3, 6 to 3, 6 to 2, 6 to 1,
        )
        repeat(60) { round ->
            for (path in listOf(red, black)) {
                val from = path[round % path.size]
                val to = path[(round + 1) % path.size]
                assertEquals(ActionResult.Accepted, engine.apply(BoardMove(
                    BoardPosition(from.first, from.second),
                    BoardPosition(to.first, to.second),
                )))
            }
        }
        return engine
    } catch (failure: Throwable) {
        engine.close()
        throw failure
    }
}
