package com.masterofchessstrategy.games.tiger_goat.data

import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import java.util.UUID

internal enum class TigerGoatAutoOpening(
    val code: Int,
    val title: String,
    private val actions: List<TigerGoatAction>,
) {
    STANDARD(0, "标准开局", emptyList()),
    RING_RETURN(1, "中央还位", listOf(
        TigerGoatAction(TigerGoatActionKind.REMOVE_GOAT, from = 6),
        TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, to = 6),
    )),
    MOUNTAIN_PLACEMENT(2, "山侧布羊", listOf(
        TigerGoatAction(TigerGoatActionKind.REMOVE_GOAT, from = 6),
        TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, to = 22),
    ));

    val actionCount: Int get() = actions.size

    fun applyTo(native: NativeTigerGoatSession) {
        for (action in actions) check(native.apply(action) == 0)
    }

    fun initialArchive(sessionId: String = UUID.randomUUID().toString()): TigerGoatActiveArchive =
        NativeTigerGoatSession().use {
            applyTo(it)
            TigerGoatActiveArchive(sessionId, it.serialize(), actionCount, System.currentTimeMillis())
        }

    fun verifyPrefix(state: ByteArray, count: Int) {
        if (this == STANDARD) return
        require(count >= actionCount)
        val openingState = NativeTigerGoatSession().use {
            applyTo(it)
            it.serialize()
        }
        NativeTigerGoatSession().use {
            require(it.restore(state) && it.snapshot().actionCount == count)
            repeat(count - actionCount) { _ -> check(it.undo()) }
            require(it.serialize().contentEquals(openingState)) { "虎羊棋存档与指定开局不符" }
        }
    }

    companion object {
        fun fromCode(code: Int): TigerGoatAutoOpening = entries.single { it.code == code }
    }
}
