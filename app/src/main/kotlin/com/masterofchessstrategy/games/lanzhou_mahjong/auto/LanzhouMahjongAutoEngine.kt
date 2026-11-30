package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongBotSession
import com.masterofchessstrategy.engine.LanzhouMahjongBotStop
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.engine.NativeLanzhouMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongNativeHistory

/** Private working handles. The table sees only the fixed viewer-zero public projection. */
internal class LanzhouMahjongAutoEngine private constructor(
    private val publicViewer: LanzhouMahjongBotSession,
    private val alternateViewer: LanzhouMahjongBotSession,
) : AutoCloseable {
    data class Move(val history: ByteArray, val view: LanzhouMahjongPublicView)

    fun project(history: ByteArray): LanzhouMahjongPublicView {
        publicViewer.restoreChecked(history)
        return publicViewer.snapshot()
    }

    fun next(history: ByteArray, difficulty: Difficulty, seed: Long): Move? {
        val count = checkNotNull(LanzhouMahjongNativeHistory.actionCount(history))
        publicViewer.restoreChecked(history)
        var working = publicViewer
        var result = working.advanceOtherSeats(difficulty, seed, stepLimit = 1)
        // A fixed viewer is the only seat its handle won't play. Native selects claim responders.
        if (result.steps == 0 && result.stop == LanzhouMahjongBotStop.VIEWER_ACTION) {
            working = alternateViewer
            working.restoreChecked(history)
            result = working.advanceOtherSeats(difficulty, seed, stepLimit = 1)
        }
        if (result.steps == 0 && result.stop == LanzhouMahjongBotStop.TERMINAL) return null
        check(result.steps == 1 && result.stop != LanzhouMahjongBotStop.REJECTED)
        val after = working.serialize()
        check(LanzhouMahjongNativeHistory.actionCount(after) == count + 1 &&
            LanzhouMahjongNativeHistory.prefix(after, count)?.contentEquals(history) == true)
        if (working !== publicViewer) publicViewer.restoreChecked(after)
        return Move(after, publicViewer.snapshot())
    }

    override fun close() {
        try { alternateViewer.close() } finally { publicViewer.close() }
    }

    private fun LanzhouMahjongBotSession.restoreChecked(history: ByteArray) {
        check(restore(history) == RestoreResult.Restored) { "Native rejected automatic mahjong history" }
    }

    companion object {
        fun initial(seed: Long, dealer: Int, baseScore: Long): ByteArray =
            NativeLanzhouMahjongSession(seed, dealer, baseScore).use { it.serialize() }

        fun create(): LanzhouMahjongAutoEngine {
            val first = NativeLanzhouMahjongSession(0, viewerSeat = 0)
            try {
                return LanzhouMahjongAutoEngine(first, NativeLanzhouMahjongSession(0, viewerSeat = 1))
            } catch (failure: Throwable) {
                first.close()
                throw failure
            }
        }
    }
}
