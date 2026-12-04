package com.masterofchessstrategy.games.lanzhou_fangqi.auto

import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiAction
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiPoint
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.NativeLanzhouFangqiSession

/** Project-authored legal moves from the standard 14-piece position. */
internal enum class FangqiAutoOpening(val code: Int, val title: String, private val file: Int?) {
    STANDARD(0, "标准开局", null),
    CENTER(1, "中路对进", 3),
    EDGE(2, "边路对进", 0);

    val actionCount: Int get() = if (file == null) 0 else 2

    fun applyTo(native: NativeLanzhouFangqiSession) {
        val x = file ?: return
        check(native.apply(FangqiAction.Move(FangqiPoint(x, 5), FangqiPoint(x, 4))).accepted)
        check(native.apply(FangqiAction.Move(FangqiPoint(x, 1), FangqiPoint(x, 2))).accepted)
        val board = native.snapshot()
        check(board.result == GameResult.ONGOING && board.pendingCaptures == 0)
    }

    fun requirePrefix(row: FangqiAutoEntity) {
        if (this == STANDARD) return
        require(row.actionCount >= actionCount)
        val prefix = NativeLanzhouFangqiSession().use {
            applyTo(it)
            it.serialize().toString(Charsets.US_ASCII).split('|', limit = 6)
        }
        val current = row.engineState.toString(Charsets.US_ASCII).split('|', limit = 6)
        require(current.take(4) == prefix.take(4) &&
            (current[5] == prefix[5] || current[5].startsWith(prefix[5] + ";"))) {
            "方棋存档与指定开局不符"
        }
    }

    companion object {
        fun fromCode(code: Int) = requireNotNull(entries.firstOrNull { it.code == code }) { "方棋开局编号无效" }
    }
}
