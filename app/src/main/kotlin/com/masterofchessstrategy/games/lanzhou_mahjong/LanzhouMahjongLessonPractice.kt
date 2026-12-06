package com.masterofchessstrategy.games.lanzhou_mahjong

import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.engine.NativeLanzhouMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal enum class LanzhouMahjongLessonDrill(
    val lessonId: String,
    val title: String,
    val instruction: String,
    val firstAction: LanzhouMahjongActionKind,
    val openingHand: List<Int>,
    val winTile: Int,
) {
    MISSING_SUIT("missing-suit", "缺一门实战", "选一张手牌打出。其余三席依次摸打后，检查自己能否胡牌。",
        LanzhouMahjongActionKind.DISCARD, listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 4, 18), 4),
    CONCEALED_KONG("kongs", "暗杠补牌实战", "选出能暗杠的四张同牌。暗杠后查看补牌与四席得分，再声明胡牌。",
        LanzhouMahjongActionKind.CONCEALED_KONG, listOf(0, 0, 0, 0, 3, 4, 5, 6, 7, 8, 9, 10, 11, 13), 13),
    READY("ready", "报听实战", "选一张牌打出并报听。摸到不能胡的牌时，选出刚摸到的牌打出，再继续摸牌。",
        LanzhouMahjongActionKind.READY_DISCARD, listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 4, 18), 4);

    companion object {
        fun forLesson(id: String): LanzhouMahjongLessonDrill? = entries.singleOrNull { it.lessonId == id }
    }
}

internal enum class LanzhouMahjongDrillStage { ChooseTile, DiscardDrawnTile, DeclareWin, Completed }

internal data class LanzhouMahjongDrillState(
    val drill: LanzhouMahjongLessonDrill,
    val stage: LanzhouMahjongDrillStage,
    val hand: List<Int>,
    val scores: List<Long>,
    val feedback: String? = null,
)

/** Fixed authored walls are real Native records; only the local seat is projected to the page. */
internal class LanzhouMahjongLessonPractice(private val drill: LanzhouMahjongLessonDrill) {
    private val initial = initialHistory()
    private var history = initial
    var state = project(snapshot(initial), LanzhouMahjongDrillStage.ChooseTile, null)
        private set

    fun chooseTile(tile: Int) {
        if (tile !in state.hand) return
        if (state.stage == LanzhouMahjongDrillStage.DiscardDrawnTile) {
            discardAfterReady(tile)
            return
        }
        if (state.stage != LanzhouMahjongDrillStage.ChooseTile) return
        val candidate = apply(initial, 0, LanzhouMahjongAction(drill.firstAction, tile))
        if (candidate == null) {
            val feedback = when (drill) {
                LanzhouMahjongLessonDrill.CONCEALED_KONG -> "这张牌不能暗杠，请找出四张相同的牌。"
                LanzhouMahjongLessonDrill.READY -> "打出这张牌后还未听牌，请重新选择。"
                LanzhouMahjongLessonDrill.MISSING_SUIT -> "这张牌暂时不能打出，请重新选择。"
            }
            state = state.copy(feedback = feedback)
            return
        }
        if (drill == LanzhouMahjongLessonDrill.READY) {
            val next = nextDealerDraw(candidate)
            withRound(next, 0) { session ->
                val board = session.snapshot()
                check(board.seats.first().ready)
                check(session.legalActions() == listOf(LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, READY_MISS)))
                history = next
                state = project(board, LanzhouMahjongDrillStage.DiscardDrawnTile,
                    "已报听。刚摸到${tileName(READY_MISS)}，此时只能原张打出。")
            }
            return
        }
        val next = if (drill == LanzhouMahjongLessonDrill.MISSING_SUIT) nextDealerDraw(candidate) else candidate
        withRound(next, 0) { session ->
            val board = session.snapshot()
            if (WIN !in session.legalActions()) {
                state = state.copy(feedback = "这一轮摸牌后仍不能胡。已回到起手，检查手牌是否仍有三门。")
                return@withRound
            }
            history = next
            val feedback = if (drill == LanzhouMahjongLessonDrill.MISSING_SUIT) {
                "打出${tileName(tile)}后只剩两门。摸到${tileName(drill.winTile)}，可以胡牌。"
            } else {
                "暗杠${tileName(tile)}后从牌墙尾部补到${tileName(drill.winTile)}，现在可以胡牌。"
            }
            state = project(board, LanzhouMahjongDrillStage.DeclareWin, feedback)
        }
    }

    private fun discardAfterReady(tile: Int) {
        val discarded = apply(history, 0, LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, tile))
        if (discarded == null) {
            state = state.copy(feedback = "报听后手牌已锁定，请打出刚摸到的${tileName(READY_MISS)}。")
            return
        }
        val next = nextDealerDraw(discarded)
        withRound(next, 0) { session ->
            check(WIN in session.legalActions())
            history = next
            state = project(session.snapshot(), LanzhouMahjongDrillStage.DeclareWin,
                "原张打出后，下一轮摸到${tileName(drill.winTile)}，可以自摸。")
        }
    }

    fun declareWin(): Boolean {
        if (state.stage != LanzhouMahjongDrillStage.DeclareWin) return false
        val next = checkNotNull(apply(history, 0, WIN))
        val board = snapshot(next)
        check(board.phase == LanzhouMahjongPhase.WON && board.outcome.winnerSeat == 0 && !board.outcome.falseWin)
        val feedback = when (drill) {
            LanzhouMahjongLessonDrill.MISSING_SUIT -> "缺一门且牌型完整，合法自摸。"
            LanzhouMahjongLessonDrill.CONCEALED_KONG -> {
                check(board.outcome.kongDraw)
                "杠上开花。暗杠得分和自摸得分均已计入。"
            }
            LanzhouMahjongLessonDrill.READY -> {
                check(board.outcome.ready)
                "报听后合法自摸。基础自摸每家付2分，报听翻倍后每家付4分。"
            }
        }
        history = next
        state = project(board, LanzhouMahjongDrillStage.Completed, feedback)
        return true
    }

    private fun nextDealerDraw(afterDiscard: ByteArray): ByteArray {
        var next = passThree(afterDiscard, 0)
        for ((index, tile) in OTHER_DRAWS.withIndex()) {
            val seat = index + 1
            next = checkNotNull(apply(next, seat, DRAW))
            next = checkNotNull(apply(next, seat, LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, tile)))
            next = passThree(next, seat)
        }
        return checkNotNull(apply(next, 0, DRAW))
    }

    private fun passThree(bytes: ByteArray, source: Int): ByteArray =
        (1..3).fold(bytes) { history, offset -> checkNotNull(apply(history, (source + offset) % 4, PASS)) }

    private fun apply(bytes: ByteArray, seat: Int, action: LanzhouMahjongAction): ByteArray? =
        withRound(bytes, seat) { session ->
            if (action !in session.legalActions() || session.apply(action) != ActionResult.Accepted) null
            else session.serialize()
        }

    private fun snapshot(bytes: ByteArray): LanzhouMahjongPublicView = withRound(bytes, 0) { it.snapshot() }

    private fun <T> withRound(bytes: ByteArray, seat: Int, run: (NativeLanzhouMahjongSession) -> T): T =
        NativeLanzhouMahjongSession(0, viewerSeat = seat).use { session ->
            check(session.restore(bytes) == RestoreResult.Restored)
            run(session)
        }

    private fun project(board: LanzhouMahjongPublicView, stage: LanzhouMahjongDrillStage, feedback: String?) =
        LanzhouMahjongDrillState(drill, stage, board.seats.first().concealedTiles.sorted(), board.netScores, feedback)

    private fun initialHistory(): ByteArray {
        val history = NativeLanzhouMahjongSession(0).use { it.serialize() }
        check(history.size == 130 && LanzhouMahjongNativeHistory.actionCount(history) == 0)
        val wall = IntArray(108) { -1 }
        val copies = IntArray(27) { 4 }
        fun place(index: Int, tile: Int) {
            check(wall[index] == -1 && copies[tile] > 0)
            wall[index] = tile
            copies[tile]--
        }
        // The dealer receives one tile every four positions and one extra at 52.
        drill.openingHand.forEachIndexed { index, tile -> place(4 * index, tile) }
        when (drill) {
            LanzhouMahjongLessonDrill.MISSING_SUIT -> {
                OTHER_DRAWS.forEachIndexed { index, tile -> place(53 + index, tile) }
                place(56, drill.winTile)
            }
            LanzhouMahjongLessonDrill.CONCEALED_KONG -> place(wall.lastIndex, drill.winTile)
            LanzhouMahjongLessonDrill.READY -> {
                OTHER_DRAWS.forEachIndexed { index, tile ->
                    place(53 + index, tile)
                    place(57 + index, tile)
                }
                place(56, READY_MISS)
                place(60, drill.winTile)
            }
        }
        var tile = 0
        wall.indices.filter { wall[it] == -1 }.forEach { index ->
            while (copies[tile] == 0) tile++
            place(index, tile)
        }
        wall.forEachIndexed { index, value -> history[14 + index] = value.toByte() }
        // The fixed wall replaces the generated wall in an empty LZMJ v2 record.
        var checksum = 0x811c9dc5.toInt()
        for (index in 0 until history.size - 4) checksum = (checksum xor (history[index].toInt() and 255)) * 16777619
        ByteBuffer.wrap(history).order(ByteOrder.LITTLE_ENDIAN).putInt(history.size - 4, checksum)
        return history
    }

    private companion object {
        const val READY_MISS = 19
        val OTHER_DRAWS = listOf(24, 25, 26)
        val DRAW = LanzhouMahjongAction(LanzhouMahjongActionKind.DRAW)
        val PASS = LanzhouMahjongAction(LanzhouMahjongActionKind.PASS)
        val WIN = LanzhouMahjongAction(LanzhouMahjongActionKind.WIN)
    }
}
