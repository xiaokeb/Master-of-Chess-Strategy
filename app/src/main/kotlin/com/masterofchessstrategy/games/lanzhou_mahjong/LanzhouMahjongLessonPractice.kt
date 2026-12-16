package com.masterofchessstrategy.games.lanzhou_mahjong

import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.games.lanzhou_mahjong.applyLanzhouPracticeAction as apply
import com.masterofchessstrategy.games.lanzhou_mahjong.withLanzhouPracticeRound as withRound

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
        LanzhouMahjongActionKind.READY_DISCARD, listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 4, 18), 4),
    DISCARD_WIN("payment", "点炮胡实战", "选一张手牌打出，查看下家的弃牌。若能胡牌，确认后对照四席得分。",
        LanzhouMahjongActionKind.DISCARD, listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 4, 18), 4);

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
                LanzhouMahjongLessonDrill.MISSING_SUIT,
                LanzhouMahjongLessonDrill.DISCARD_WIN -> "这张牌暂时不能打出，请重新选择。"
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
        val next = when (drill) {
            LanzhouMahjongLessonDrill.MISSING_SUIT -> nextDealerDraw(candidate)
            LanzhouMahjongLessonDrill.DISCARD_WIN -> {
                val drawn = checkNotNull(apply(passThree(candidate, 0), 1, DRAW))
                checkNotNull(apply(drawn, 1, LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, drill.winTile)))
            }
            else -> candidate
        }
        withRound(next, 0) { session ->
            val board = session.snapshot()
            if (WIN !in session.legalActions()) {
                val feedback = if (drill == LanzhouMahjongLessonDrill.DISCARD_WIN) {
                    "这张弃牌不能胡。已回到起手，检查手牌是否仍有三门。"
                } else {
                    "这一轮摸牌后仍不能胡。已回到起手，检查手牌是否仍有三门。"
                }
                state = state.copy(feedback = feedback)
                return@withRound
            }
            history = next
            val feedback = when (drill) {
                LanzhouMahjongLessonDrill.MISSING_SUIT ->
                    "打出${tileName(tile)}后只剩两门。摸到${tileName(drill.winTile)}，可以胡牌。"
                LanzhouMahjongLessonDrill.DISCARD_WIN -> {
                    check(board.phase == LanzhouMahjongPhase.CLAIM && board.pendingSeat == 1)
                    "2号席打出${tileName(checkNotNull(board.pendingTile))}，可以点炮胡。"
                }
                else -> "暗杠${tileName(tile)}后从牌墙尾部补到${tileName(drill.winTile)}，现在可以胡牌。"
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
        val claimed = checkNotNull(apply(history, 0, WIN))
        val next = if (drill == LanzhouMahjongLessonDrill.DISCARD_WIN) {
            val westPassed = checkNotNull(apply(claimed, 2, PASS))
            checkNotNull(apply(westPassed, 3, PASS))
        } else claimed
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
            LanzhouMahjongLessonDrill.DISCARD_WIN -> {
                check(board.outcome.payerSeat == 1)
                "点炮胡。2号席付3分，其余两席无需付分。"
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

    private fun snapshot(bytes: ByteArray): LanzhouMahjongPublicView = withRound(bytes, 0) { it.snapshot() }

    private fun project(board: LanzhouMahjongPublicView, stage: LanzhouMahjongDrillStage, feedback: String?) =
        LanzhouMahjongDrillState(drill, stage, board.seats.first().concealedTiles.sorted(), board.netScores, feedback)

    private fun initialHistory(): ByteArray = fixedLanzhouPracticeRound(drill.openingHand, buildMap {
        when (drill) {
            LanzhouMahjongLessonDrill.MISSING_SUIT -> {
                OTHER_DRAWS.forEachIndexed { index, tile -> put(53 + index, tile) }
                put(56, drill.winTile)
            }
            LanzhouMahjongLessonDrill.CONCEALED_KONG -> put(107, drill.winTile)
            LanzhouMahjongLessonDrill.DISCARD_WIN -> put(53, drill.winTile)
            LanzhouMahjongLessonDrill.READY -> {
                OTHER_DRAWS.forEachIndexed { index, tile ->
                    put(53 + index, tile)
                    put(57 + index, tile)
                }
                put(56, READY_MISS)
                put(60, drill.winTile)
            }
        }
    })

    private companion object {
        const val READY_MISS = 19
        val OTHER_DRAWS = listOf(24, 25, 26)
        val DRAW = LanzhouMahjongAction(LanzhouMahjongActionKind.DRAW)
        val PASS = LanzhouMahjongAction(LanzhouMahjongActionKind.PASS)
        val WIN = LanzhouMahjongAction(LanzhouMahjongActionKind.WIN)
    }
}
