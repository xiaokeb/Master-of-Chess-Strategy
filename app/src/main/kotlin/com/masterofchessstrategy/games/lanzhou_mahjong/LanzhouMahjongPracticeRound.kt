package com.masterofchessstrategy.games.lanzhou_mahjong

import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.NativeLanzhouMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Build an empty Native v2 record with an authored wall, preserving four copies of every tile. */
internal fun fixedLanzhouPracticeRound(dealerHand: List<Int>, fixedWallTiles: Map<Int, Int>): ByteArray {
    require(dealerHand.size == 14)
    val history = NativeLanzhouMahjongSession(0).use { it.serialize() }
    check(history.size == 130 && LanzhouMahjongNativeHistory.actionCount(history) == 0)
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
    wall.forEachIndexed { index, value -> history[14 + index] = value.toByte() }
    var checksum = 0x811c9dc5.toInt()
    for (index in 0 until history.size - 4) {
        checksum = (checksum xor (history[index].toInt() and 255)) * 16777619
    }
    ByteBuffer.wrap(history).order(ByteOrder.LITTLE_ENDIAN).putInt(history.size - 4, checksum)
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
