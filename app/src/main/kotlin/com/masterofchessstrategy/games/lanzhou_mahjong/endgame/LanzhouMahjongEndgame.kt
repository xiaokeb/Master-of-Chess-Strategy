package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.games.lanzhou_mahjong.applyLanzhouPracticeAction
import com.masterofchessstrategy.games.lanzhou_mahjong.fixedLanzhouPracticeRound
import com.masterofchessstrategy.games.lanzhou_mahjong.withLanzhouPracticeRound

internal enum class LanzhouMahjongEndgame(val id: String, val title: String, val goal: String) {
    DISCARD_WIN("discard-win", "接住南家弃牌", "你是东家。判断能否接南家打出的牌，完成点炮胡。"),
    SEVEN_PAIRS("seven-pairs", "七对自摸", "你是东家。选一张手牌打出，等下一轮摸牌后尝试以七对自摸。"),
}

internal enum class LanzhouMahjongEndgameStep { Claim, Discard, SelfDraw, Missed, Won }

/** Fixed authentic actions own an isolated Native history. A puzzle result never updates match statistics. */
internal class LanzhouMahjongEndgameAttempt(private val puzzle: LanzhouMahjongEndgame) {
    private var history = when (puzzle) {
        LanzhouMahjongEndgame.DISCARD_WIN -> {
            val opening = fixedLanzhouPracticeRound(
                (0..8).toList() + listOf(11, 12, 13, 14, 26), mapOf(53 to 11),
            )
            val afterEast = passClaims(apply(opening, 0, discard(26)), from = 0)
            apply(apply(afterEast, 1, DRAW), 1, discard(11))
        }
        LanzhouMahjongEndgame.SEVEN_PAIRS -> fixedLanzhouPracticeRound(
            listOf(0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 9, 9, 10, 18),
            mapOf(53 to 24, 54 to 25, 55 to 26, 56 to 10),
        )
    }
    var step = if (puzzle == LanzhouMahjongEndgame.DISCARD_WIN) LanzhouMahjongEndgameStep.Claim
        else LanzhouMahjongEndgameStep.Discard
        private set
    var board = withLanzhouPracticeRound(history, 0) { it.snapshot() }
        private set

    init {
        if (step == LanzhouMahjongEndgameStep.Claim) {
            check(board.phase == LanzhouMahjongPhase.CLAIM && board.pendingSeat == 1 && canWin(history))
        } else {
            check(board.phase == LanzhouMahjongPhase.DISCARD && board.currentSeat == 0)
        }
    }

    fun claim(winning: Boolean) {
        if (step != LanzhouMahjongEndgameStep.Claim) return
        val east = apply(history, 0, if (winning) WIN else PASS)
        val resolved = apply(apply(east, 2, PASS), 3, PASS)
        if (winning) publishWin(resolved, payer = 1, sevenPairs = false)
        else publish(resolved, LanzhouMahjongEndgameStep.Missed)
    }

    fun discardTile(tile: Int) {
        if (step != LanzhouMahjongEndgameStep.Discard || tile !in board.seats.first().concealedTiles) return
        var position = passClaims(apply(history, 0, discard(tile)), from = 0)
        for (seat in 1..3) {
            position = apply(position, seat, DRAW)
            position = passClaims(apply(position, seat, discard(23 + seat)), from = seat)
        }
        val drawn = apply(position, 0, DRAW)
        publish(drawn, if (canWin(drawn)) LanzhouMahjongEndgameStep.SelfDraw else LanzhouMahjongEndgameStep.Missed)
    }

    fun winFromDraw() {
        if (step == LanzhouMahjongEndgameStep.SelfDraw) publishWin(apply(history, 0, WIN), payer = null, sevenPairs = true)
    }

    private fun publishWin(position: ByteArray, payer: Int?, sevenPairs: Boolean) {
        val result = withLanzhouPracticeRound(position, 0) { it.snapshot() }
        with(result.outcome) {
            check(result.phase == LanzhouMahjongPhase.WON && winnerSeat == 0 && !falseWin &&
                payerSeat == payer && this.sevenPairs == sevenPairs)
        }
        history = position
        board = result
        step = LanzhouMahjongEndgameStep.Won
    }

    private fun publish(position: ByteArray, result: LanzhouMahjongEndgameStep) {
        val next = withLanzhouPracticeRound(position, 0) { it.snapshot() }
        history = position
        board = next
        step = result
    }

    private fun canWin(position: ByteArray) = withLanzhouPracticeRound(position, 0) { WIN in it.legalActions() }

    private companion object {
        val DRAW = LanzhouMahjongAction(LanzhouMahjongActionKind.DRAW)
        val PASS = LanzhouMahjongAction(LanzhouMahjongActionKind.PASS)
        val WIN = LanzhouMahjongAction(LanzhouMahjongActionKind.WIN)

        fun discard(tile: Int) = LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, tile)
        fun apply(history: ByteArray, seat: Int, action: LanzhouMahjongAction) =
            checkNotNull(applyLanzhouPracticeAction(history, seat, action))

        fun passClaims(history: ByteArray, from: Int): ByteArray = (1..3).fold(history) { record, offset ->
            apply(record, (from + offset) % 4, PASS)
        }
    }
}
