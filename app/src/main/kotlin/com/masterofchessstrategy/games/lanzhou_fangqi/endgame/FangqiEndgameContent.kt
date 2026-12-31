package com.masterofchessstrategy.games.lanzhou_fangqi.endgame

import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiAction
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiPoint
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSide
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.NativeLanzhouFangqiSession
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiSessionAdmission
import java.io.IOException

internal enum class FangqiEndgameTheme(val title: String) {
    BLOCKADE("封锁"), FORM_SQUARE("成方"), CHOOSE_CAPTURE("选吃");
}

internal class FangqiEndgame(
    val id: String,
    val title: String,
    val instruction: String,
    val theme: FangqiEndgameTheme,
    red: List<FangqiPoint>,
    black: List<FangqiPoint>,
    private val initialPlayer: FangqiSide = FangqiSide.RED,
    private val openingMoves: List<FangqiAction.Move> = emptyList(),
    val rebuildSquare: Boolean = false,
    val forcedBlockade: Boolean = false,
) {
    val forcedReply get() = rebuildSquare || forcedBlockade
    private val board = List(49) { index ->
        when {
            red.any { it.index == index } -> FangqiSide.RED.pieceCode
            black.any { it.index == index } -> FangqiSide.BLACK.pieceCode
            else -> 0
        }
    }

    init {
        require(red.isNotEmpty() && black.isNotEmpty() && (red + black).toSet().size == red.size + black.size)
    }

    fun open(): NativeLanzhouFangqiSession {
        val session = NativeLanzhouFangqiSession.fromPosition(board, initialPlayer)
        if (openingMoves.isEmpty()) return session
        try {
            openingMoves.forEach { check(session.apply(it).accepted) { "方棋残局预置着法无效" } }
            val ready = session.snapshot()
            check(ready.result == GameResult.ONGOING && ready.currentPlayer == FangqiSide.RED &&
                ready.pendingCaptures == 0) { "方棋残局预置历史未到达红方走子阶段" }
            return session
        } catch (failure: Throwable) {
            session.close()
            throw failure
        }
    }

    /** 普通题仍限一回合。拆方题须在唯一黑步后回位，并亲自吃掉黑子。 */
    fun requireWin(history: ByteArray) {
        val count = FangqiSessionAdmission.inspectHistory(history)
        val parts = history.toString(Charsets.US_ASCII).split('|', limit = 6)
        val actions = parts[5].split(';')
        val attempt = actions.drop(openingMoves.size)
        if (forcedBlockade) {
            // 原生重放负责判定末步禁重封锁，题目另要求黑方只有一个合法应手。
            if (attempt.map { it.take(4) } != listOf("m,1,", "m,2,", "m,1,")) {
                throw IOException("禁重封角须依次记录红走、黑应、红封锁")
            }
        } else if (rebuildSquare) {
            val stages = listOf("m,1,", "m,2,", "m,1,", "c,1,")
            if (attempt.size != stages.size || !attempt.zip(stages).all { (step, prefix) -> step.startsWith(prefix) }) {
                throw IOException("拆方题须完整记录红走、黑应、红回位和吃子")
            }
        } else if (count - openingMoves.size !in 1..15 || !attempt.first().startsWith("m,1,") ||
            attempt.drop(1).any { !it.startsWith("c,1,") }
        ) throw IOException("方棋残局需要在红方一回合内获胜")
        open().use { session ->
            val seed = session.serialize().toString(Charsets.US_ASCII).split('|', limit = 6)
            if (parts.take(4) != seed.take(4) || actions.take(openingMoves.size) !=
                seed[5].split(';').take(openingMoves.size)
            ) throw IOException("方棋残局解法须保留本题起始局面及历史")
            if (!session.restore(history) || !session.serialize().contentEquals(history) ||
                session.snapshot().result != GameResult.FIRST_PLAYER_WIN
            ) throw IOException("方棋残局解法未通过原生规则验证")
            if (forcedBlockade && (!session.undo() || !session.undo() ||
                session.snapshot().currentPlayer != FangqiSide.BLACK || session.legalActions().size != 1)
            ) throw IOException("禁重封角须逼出唯一黑步")
            if (rebuildSquare) {
                val finalBoard = session.snapshot().board
                // 原生悔棋按回合退回，第二次红走与吃子一起撤销。
                if (finalBoard != board.map { if (it == FangqiSide.BLACK.pieceCode) 0 else it } ||
                    !session.undo() || !session.undo() || session.snapshot().currentPlayer != FangqiSide.BLACK ||
                    session.legalActions().singleOrNull() !is FangqiAction.Move
                ) throw IOException("拆方题须逼出唯一黑步并重组原方")
            }
        }
    }
}

/** Original seed positions. List order is the stable mainline order. */
internal object FangqiEndgameContent {
    val puzzles = listOf(
        FangqiEndgame(
            "lfq-endgame-seal-01", "封锁两枚黑子", "红先，一步封住两枚黑子的全部出口。",
            FangqiEndgameTheme.BLOCKADE,
            red = points(1 to 0, 1 to 1, 0 to 3, 4 to 4),
            black = points(0 to 0, 0 to 1),
        ),
        FangqiEndgame(
            "lfq-endgame-reform-01", "拆旧方成新方", "红先。一回合内新成方并吃掉黑子。持续保留的旧方不能吃子。",
            FangqiEndgameTheme.FORM_SQUARE,
            red = points(1 to 1, 2 to 1, 1 to 2, 2 to 2, 1 to 3, 4 to 0, 4 to 3),
            black = points(5 to 4),
        ),
        FangqiEndgame(
            "lfq-endgame-capture-block-01", "吃子兼封路", "红先。一步成方后只吃一枚，想想留下哪枚黑子才能封住黑方。",
            FangqiEndgameTheme.CHOOSE_CAPTURE,
            red = points(1 to 1, 3 to 1, 1 to 3, 3 to 4, 5 to 6, 6 to 5),
            black = points(4 to 2, 6 to 6),
        ),
        FangqiEndgame(
            "lfq-endgame-double-square-01", "双成方留一子", "红先。一步新成两个方，依次吃两枚黑子，让剩下的黑子无路可走。",
            FangqiEndgameTheme.CHOOSE_CAPTURE,
            red = points(1 to 1, 3 to 1, 2 to 2, 3 to 2, 1 to 3, 2 to 3, 3 to 4, 6 to 5, 5 to 6),
            black = points(5 to 0, 0 to 5, 6 to 6),
        ),
        FangqiEndgame(
            "lfq-endgame-repetition-block-01", "禁重封三子", "右边的红子刚从左侧走来。试着走回去，观察禁重提示，再用它一步封住三枚黑子的出口。",
            FangqiEndgameTheme.BLOCKADE,
            red = points(5 to 3, 5 to 5, 4 to 6),
            black = points(6 to 5, 5 to 6, 6 to 6),
            initialPlayer = FangqiSide.BLACK,
            openingMoves = listOf(
                FangqiAction.Move(FangqiPoint(6, 5), FangqiPoint(6, 4)),
                FangqiAction.Move(FangqiPoint(5, 3), FangqiPoint(6, 3)),
                FangqiAction.Move(FangqiPoint(6, 4), FangqiPoint(6, 5)),
            ),
        ),
        FangqiEndgame(
            "lfq-endgame-wide-pair-01", "大方锁双子",
            "红先，围成边长至少四格的方。吃掉一枚黑子，留下两枚互相堵住出口的黑子。",
            FangqiEndgameTheme.CHOOSE_CAPTURE,
            red = points(0 to 1, 0 to 6, 1 to 1, 2 to 0, 6 to 1, 6 to 6),
            black = points(0 to 0, 1 to 0, 5 to 6),
        ),
        FangqiEndgame(
            "lfq-endgame-double-pair-01", "双成方封双子",
            "红先，一步成两方，吃掉两枚黑子，让余下的两枚黑子互相封路。",
            FangqiEndgameTheme.CHOOSE_CAPTURE,
            red = points(3 to 0, 3 to 2, 4 to 2, 5 to 0, 5 to 1, 5 to 3, 6 to 2, 6 to 3),
            black = points(1 to 1, 3 to 1, 6 to 0, 6 to 1),
        ),
        FangqiEndgame(
            "lfq-endgame-triple-seal-01", "三方留一子",
            "红先，一步围成三种边长的方。连续吃掉三枚黑子，留下无处落脚的一枚。",
            FangqiEndgameTheme.CHOOSE_CAPTURE,
            red = points(0 to 1, 0 to 5, 1 to 6, 2 to 3, 2 to 5, 3 to 5, 3 to 6, 4 to 1, 4 to 3, 4 to 4, 4 to 6),
            black = points(0 to 6, 1 to 0, 1 to 2, 1 to 3),
        ),
        FangqiEndgame(
            "lfq-endgame-rebuild-corner", "拆角引路",
            "拆开右上小方，逼黑子只剩一步。黑方自动应手后，回位成方并吃子。",
            FangqiEndgameTheme.FORM_SQUARE,
            red = points(5 to 0, 5 to 1, 6 to 0, 6 to 1), black = points(4 to 0),
            rebuildSquare = true,
        ),
        FangqiEndgame(
            "lfq-endgame-rebuild-edge", "让出边线",
            "拆开两格方，把角上的黑子逼向底线。黑方自动应手后，回位成方并吃子。",
            FangqiEndgameTheme.FORM_SQUARE,
            red = points(4 to 2, 4 to 4, 6 to 2, 6 to 4), black = points(6 to 6),
            rebuildSquare = true,
        ),
        FangqiEndgame(
            "lfq-endgame-rebuild-center", "逼入内线",
            "拆开三格方，迫使黑子离开左边线。黑方自动应手后，回位成方并吃子。",
            FangqiEndgameTheme.FORM_SQUARE,
            red = points(0 to 0, 0 to 3, 3 to 0, 3 to 3), black = points(0 to 1),
            rebuildSquare = true,
        ),
        FangqiEndgame(
            "lfq-endgame-history-corner", "禁重封角",
            "红方两步封住左上角黑子。黑方只在唯一应手时自动走子，双方都不能回到旧局面。",
            FangqiEndgameTheme.BLOCKADE,
            red = points(1 to 0, 2 to 0, 3 to 0), black = points(0 to 0),
            initialPlayer = FangqiSide.BLACK,
            openingMoves = listOf(
                FangqiAction.Move(FangqiPoint(0, 0), FangqiPoint(0, 1)),
                FangqiAction.Move(FangqiPoint(1, 0), FangqiPoint(1, 1)),
                FangqiAction.Move(FangqiPoint(0, 1), FangqiPoint(0, 0)),
            ),
            forcedBlockade = true,
        ),
        FangqiEndgame(
            "lfq-endgame-history-pair", "双子锁边",
            "红方两步封锁两颗黑子。守住角上黑子的出口，再利用禁重封住另一颗的退路。",
            FangqiEndgameTheme.BLOCKADE,
            red = points(1 to 1, 3 to 1, 4 to 0, 0 to 1), black = points(0 to 0, 2 to 0),
            initialPlayer = FangqiSide.BLACK,
            openingMoves = listOf(
                FangqiAction.Move(FangqiPoint(2, 0), FangqiPoint(2, 1)),
                FangqiAction.Move(FangqiPoint(1, 1), FangqiPoint(1, 0)),
                FangqiAction.Move(FangqiPoint(2, 1), FangqiPoint(2, 0)),
            ),
            forcedBlockade = true,
        ),
        FangqiEndgame(
            "lfq-endgame-quad-pair", "四方锁双子",
            "红先，一步成四方。逐枚吃掉四子，让余下两枚黑子互相封路。",
            FangqiEndgameTheme.CHOOSE_CAPTURE,
            red = points(0 to 1, 0 to 2, 1 to 2, 2 to 0, 2 to 1,
                1 to 3, 3 to 1, 3 to 3, 1 to 4, 4 to 1, 4 to 4, 1 to 5, 5 to 1, 5 to 5),
            black = points(0 to 0, 1 to 0, 6 to 0, 6 to 3, 3 to 6, 6 to 6),
        ),
    )

    fun requirePuzzle(id: String) = requireNotNull(puzzles.find { it.id == id }) { "未知方棋残局" }

    private fun points(vararg coordinates: Pair<Int, Int>) = coordinates.map { (x, y) -> FangqiPoint(x, y) }
}
