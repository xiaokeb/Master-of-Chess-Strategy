package com.masterofchessstrategy.games.lanzhou_mahjong

import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.NativeLanzhouMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Build an authored Native v2 deal. Native restore validates every optional lead-in action. */
internal fun fixedLanzhouPracticeRound(
    dealerHand: List<Int>,
    fixedWallTiles: Map<Int, Int>,
    leadIn: (List<Int>) -> List<Pair<Int, LanzhouMahjongAction>> = { emptyList() },
): ByteArray {
    require(dealerHand.size == 14)
    val opening = NativeLanzhouMahjongSession(0).use { it.serialize() }
    check(opening.size == 130 && LanzhouMahjongNativeHistory.actionCount(opening) == 0)
    val wall = IntArray(108) { -1 }
    val copies = IntArray(27) { 4 }
    fun place(index: Int, tile: Int) {
        check(wall[index] == -1 && copies[tile] > 0)
        wall[index] = tile
        copies[tile]--
    }
    // East gets one tile every four positions and gets the extra tile at 52.
    dealerHand.forEachIndexed { index, tile -> place(4 * index, tile) }
    fixedWallTiles.forEach(::place)
    var tile = 0
    wall.indices.filter { wall[it] == -1 }.forEach { index ->
        while (copies[tile] == 0) tile++
        place(index, tile)
    }
    // 一次编码长前序，避免每个摸打动作都从头还原整局。
    val actions = leadIn(wall.toList())
    require(actions.size <= 1000)
    val history = opening.copyOf(opening.size + actions.size * 3)
    val output = ByteBuffer.wrap(history).order(ByteOrder.LITTLE_ENDIAN)
    output.position(14)
    wall.forEach { output.put(it.toByte()) }
    output.putInt(actions.size)
    actions.forEach { (seat, action) ->
        require(seat in 0..3)
        output.put(action.kind.code.toByte()).put(seat.toByte()).put(action.tile.toByte())
    }
    var checksum = 0x811c9dc5.toInt()
    for (index in 0 until history.size - 4) {
        checksum = (checksum xor (history[index].toInt() and 255)) * 16777619
    }
    output.putInt(checksum)
    return history
}

internal fun <T> withLanzhouPracticeRound(
    history: ByteArray,
    viewer: Int,
    block: (NativeLanzhouMahjongSession) -> T,
): T = NativeLanzhouMahjongSession(0, viewerSeat = viewer).use { session ->
    check(session.restore(history) == RestoreResult.Restored)
    block(session)
}

internal fun applyLanzhouPracticeAction(history: ByteArray, seat: Int, action: LanzhouMahjongAction): ByteArray? =
    withLanzhouPracticeRound(history, seat) { session ->
        if (action !in session.legalActions() || session.apply(action) != ActionResult.Accepted) null
        else session.serialize()
    }
