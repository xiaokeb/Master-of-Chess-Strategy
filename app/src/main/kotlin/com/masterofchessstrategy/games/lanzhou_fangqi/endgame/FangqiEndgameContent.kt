package com.masterofchessstrategy.games.lanzhou_fangqi.endgame

import com.masterofchessstrategy.engine.GameResult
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
) {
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

    fun open() = NativeLanzhouFangqiSession.fromPosition(board, FangqiSide.RED)

    /** A solution is one red move and its associated captures, replayed from this exact seed. */
    fun requireWin(history: ByteArray) {
        val count = FangqiSessionAdmission.inspectHistory(history)
        val parts = history.toString(Charsets.US_ASCII).split('|', limit = 6)
        val actions = parts[5].split(';')
        if (count !in 1..15 || parts[2] != "1" || parts[3] != board.joinToString("") ||
            !actions.first().startsWith("m,1,") || actions.drop(1).any { !it.startsWith("c,1,") }
        ) throw IOException("方棋残局需要从本题原始局面在红方一回合内获胜")
        open().use { session ->
            if (!session.restore(history) || !session.serialize().contentEquals(history) ||
                session.snapshot().result != GameResult.FIRST_PLAYER_WIN
            ) throw IOException("方棋残局解法未通过原生规则验证")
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
    )

    fun requirePuzzle(id: String) = requireNotNull(puzzles.find { it.id == id }) { "未知方棋残局" }

    private fun points(vararg coordinates: Pair<Int, Int>) = coordinates.map { (x, y) -> FangqiPoint(x, y) }
}
