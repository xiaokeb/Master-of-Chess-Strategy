package com.masterofchessstrategy.games.tiger_goat.endgame

import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.games.tiger_goat.NativeTigerGoatRulesSession
import com.masterofchessstrategy.games.tiger_goat.TigerGoatGameController
import com.masterofchessstrategy.games.tiger_goat.TigerGoatPhase
import com.masterofchessstrategy.games.tiger_goat.TigerGoatWinner

internal enum class TigerGoatEndgameTheme(val label: String) {
    TIGER_CAPTURE("虎方跳吃"),
    GOAT_BLOCKADE("羊方围堵"),
}

internal enum class TigerGoatEndgameChapter(val label: String, val firstClearScore: Int) {
    SIMPLE("简单篇", 10),
    MEDIUM("中等篇", 20),
    HARD("困难篇", 40),
    MASTER("大师篇", 80),
}

/** Original static positions encoded as native MOCT v2 seeds with no move history. */
internal enum class TigerGoatEndgamePuzzle(
    val id: String,
    val title: String,
    val goal: String,
    val winner: TigerGoatWinner,
    val theme: TigerGoatEndgameTheme,
    private val seed: String,
    val maxActions: Int = 1,
    val chapter: TigerGoatEndgameChapter = TigerGoatEndgameChapter.SIMPLE,
    private val initialReserve: Int = 0,
    val forcedTigerStep: Boolean = false,
    val allowsTigerCapture: Boolean = false,
) {
    FINAL_CAPTURE(
        "final-capture", "一跳制胜", "虎先，一步跳吃让剩余羊少于八只。", TigerGoatWinner.TIGER,
        TigerGoatEndgameTheme.TIGER_CAPTURE,
        // Tigers: 6,14. Goats: 7,20,21,22,23,24,28,36. No reserve.
        "4d4f435402010101000e00000000000001020000000000000100000000000202020202000000020000000000000002000085db95a1",
    ),
    CLOSE_ESCAPE(
        "close-escape", "封住退路", "羊先，一步封住两只虎的所有走步和跳吃。", TigerGoatWinner.GOAT,
        TigerGoatEndgameTheme.GOAT_BLOCKADE,
        // Tigers: 0,4. Goats: 1,2,3,5,8,9,10,25. No reserve.
        "4d4f435402010102000e010202020102000002020200000000000000000000000000000200000000000000000000000000de31d95a",
    ),
    TURNING_DOUBLE_CAPTURE(
        "turning-double-capture", "转向双跳", "虎先，同一只虎在本回合连续跳吃两只羊并获胜。", TigerGoatWinner.TIGER,
        TigerGoatEndgameTheme.TIGER_CAPTURE,
        // Tigers: 6,20. Goats: 7,10,12,13,17,21,26,30,34. No reserve.
        "4d4f435402010101000d00000000000001020000020002020000000200000102000000000200000002000000020000000048ba5d09",
        maxActions = 2,
    ),
    TRIPLE_CAPTURE_PIVOT(TigerGoatIntermediateEndgameSeed.TRIPLE_CAPTURE),
    QUADRUPLE_CAPTURE_SWEEP(TigerGoatIntermediateEndgameSeed.QUADRUPLE_CAPTURE),
    PLACE_LAST_EXIT(
        "place-last-exit", "补住最后一口", "羊先，从待摆区放入一只羊，堵住还能行动的那只虎。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020901020000000002020202000002000000010202020002000000000000000000000102020000000000c6d9bfdc",
        chapter = TigerGoatEndgameChapter.MEDIUM, initialReserve = 9,
    ),
    PLACE_SHARED_EXIT(
        "place-shared-exit", "一羊封双虎", "羊先，找到两只虎都能走到的空点，摆入一只羊围住双虎。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020a03000002000200020202010000000000000002020100000000020000000002000000000000000000c74985a4",
        chapter = TigerGoatEndgameChapter.MEDIUM, initialReserve = 10,
    ),
    MOUNTAIN_DIAGONAL(
        "mountain-diagonal", "山口斜移", "羊已摆完。沿山口的一条斜线移动一只羊，封住双虎。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f435402010102000302000202000102020200000000000201020202020202020000020000020200020000000002000051b21998",
        chapter = TigerGoatEndgameChapter.MEDIUM, initialReserve = 0,
    ),
    BOTTOM_EDGE(
        "bottom-edge", "底线赶虎", "沿底线摆羊，逼虎平移后再堵住退路。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020203020000000000000202000002020200000202020000010002020002000000020202010002020000133ad0b0",
        maxActions = 3, chapter = TigerGoatEndgameChapter.MEDIUM, initialReserve = 2, forcedTigerStep = true,
    ),
    CORNER_TRAP(
        "corner-trap", "角上合围", "先堵住角虎，再封住另一只虎的退路。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f43540201010203050000000201000202000100020202020002000202000000000200000202000000020000000000004a1856d2",
        maxActions = 3, chapter = TigerGoatEndgameChapter.MEDIUM, initialReserve = 3, forcedTigerStep = true,
    ),
    SOUTH_TRAP(
        "south-trap", "逼虎到底", "把虎逼到底线，再摆一只羊完成围堵。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020402000000000200020202010002020202000102020202000202020000020000000000000000000000ac24b03a",
        maxActions = 3, chapter = TigerGoatEndgameChapter.MEDIUM, initialReserve = 4, forcedTigerStep = true,
    ),
    LEFT_ESCAPE(
        "left-escape", "截住左路", "待摆羊已用完。移动一只羊逼虎沿左边线走，再移羊封住退路。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f435402010102000302000200020002020202010202000002000202020002000000000200020102020200000000000053f9d5b1",
        maxActions = 3, chapter = TigerGoatEndgameChapter.MEDIUM, forcedTigerStep = true,
    ),
    RIGHT_CORNER(
        "right-corner", "逼虎入右角", "羊已全部上场。先堵住右侧山口，逼虎进角，再堵住它的退路。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020003020002020002020202010000020200020202000200000002000202000000000002000201020000497856a6",
        maxActions = 3, chapter = TigerGoatEndgameChapter.MEDIUM, forcedTigerStep = true,
    ),
    DOUBLE_RETREAT(
        "double-retreat", "连逼两步", "羊先，连续两次只留一条虎路，第三步封住双虎。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020003000202020002020202000000020201020202000200000002000202000000000002000201020000ab3b25c5",
        maxActions = 5, chapter = TigerGoatEndgameChapter.MEDIUM, forcedTigerStep = true,
    ),
    TWIN_FORK(
        "twin-fork", "双虎择路", "两虎都能吃。选对起跳的虎，在同一回合连吃五羊。",
        TigerGoatWinner.TIGER, TigerGoatEndgameTheme.TIGER_CAPTURE,
        "4d4f435402010101000a00000001000002020200000002000000020002010000020002000200000200000000020002000061e4e5cf",
        maxActions = 5, chapter = TigerGoatEndgameChapter.HARD,
    ),
    MOUNTAIN_DROP(
        "mountain-drop", "出山回折", "连吃五羊。第四跳有两条路，别提前走入死角。",
        TigerGoatWinner.TIGER, TigerGoatEndgameTheme.TIGER_CAPTURE,
        "4d4f435402010101000a02020201000200000000000200000000020200020002000200000000020000000200000100000091f413dc",
        maxActions = 5, chapter = TigerGoatEndgameChapter.HARD,
    ),
    SIX_JUMPS(
        "six-jumps", "三岔连环", "连吃六羊。第三跳有三个落点，找出能继续追击的方向。",
        TigerGoatWinner.TIGER, TigerGoatEndgameTheme.TIGER_CAPTURE,
        "4d4f4354020101010009000200000002020202000002000200020000000000020101000202000000000000020200000000864904c2",
        maxActions = 6, chapter = TigerGoatEndgameChapter.HARD,
    ),
    SEVEN_JUMPS(
        "seven-jumps", "两次转折", "同一回合连吃七羊。先后两次选路，不能回到本链落过的点。",
        TigerGoatWinner.TIGER, TigerGoatEndgameTheme.TIGER_CAPTURE,
        "4d4f4354020101010008000200020002020200020002000001000202000002020002000002000000000001000000020000db78f369",
        maxActions = 7, chapter = TigerGoatEndgameChapter.MASTER,
    ),
    EIGHT_JUMPS(
        "eight-jumps", "八跳收网", "连吃八羊。保留最后两跳的通路，把羊群减到七只。",
        TigerGoatWinner.TIGER, TigerGoatEndgameTheme.TIGER_CAPTURE,
        "4d4f4354020101010007000200020002020002000000010200020000020200020002000202000000000100000002020000c0bb5231",
        maxActions = 8, chapter = TigerGoatEndgameChapter.MASTER,
    ),
    SOUTH_BAIT(
        "south-bait", "引虎南下", "羊先，三步内封住双虎。第一步让虎只能跳吃，随后堵住退路。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f435402010102000302000200020202000200000002020102000202020000020200020200000000000200020102000023d0745d",
        maxActions = 5, chapter = TigerGoatEndgameChapter.MASTER, forcedTigerStep = true, allowsTigerCapture = true,
    ),
    NORTH_BAIT(
        "north-bait", "舍羊入角", "羊先，四步内封住双虎。引虎跳入北角，再逐步收紧包围。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020003020202020002000200020000020001020202020200000000020002000200000002000201020000fb293a0c",
        maxActions = 7, chapter = TigerGoatEndgameChapter.MASTER, forcedTigerStep = true, allowsTigerCapture = true,
    ),
    EDGE_BAIT(
        "edge-bait", "沿边合围", "羊先，五步内封住双虎。先引虎横跳吃羊，再用后排羊补位。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f435402010102000302020002010200020200020002020202000200000000020200020002000000000200020102000037f74bf0",
        maxActions = 9, chapter = TigerGoatEndgameChapter.MASTER, forcedTigerStep = true, allowsTigerCapture = true,
    ),
    MOUNTAIN_GATE(
        "mountain-gate", "横封山门", "羊先，四步内封住双虎。先收紧山口，再用斜步调羊。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020003020002020102020200000000000002020202020200000202020202000000000200000002010000f1aff6e1",
        maxActions = 7, chapter = TigerGoatEndgameChapter.HARD, forcedTigerStep = true,
    ),
    LOWER_CORNER(
        "lower-corner", "南角接力", "羊先，四步内封住双虎。封好山口后，调两只羊配合。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f43540201010200030200020002020002000200020202000002000200000202010002020000000200020002010200008522dbe5",
        maxActions = 7, chapter = TigerGoatEndgameChapter.HARD, forcedTigerStep = true,
    ),
    NORTH_EDGE(
        "north-edge", "北沿换防", "羊先，四步内封住双虎。先转移北边的羊，再让后排补位。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020003020002010202000200000002020202020200000200000002020002000200000002000201020000b1a472bc",
        maxActions = 7, chapter = TigerGoatEndgameChapter.HARD, forcedTigerStep = true,
    ),
    CROSS_BLOCK(
        "cross-block", "斜线回堵", "羊先，四步内封住双虎。先守住东侧，再从北边收口。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f4354020101020003020202010202020200000000000200020202020200000000000002020000020002000201020000f5fc4027",
        maxActions = 7, chapter = TigerGoatEndgameChapter.HARD, forcedTigerStep = true,
    ),
    CORNER_RELAY(
        "corner-relay", "角上接应", "羊先，四步内封住双虎。从北侧起步，轮流补住空点。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f43540201010200030200020200020200010000020002020002020202020200000002020000000000020002010200006fff65b4",
        maxActions = 7, chapter = TigerGoatEndgameChapter.HARD, forcedTigerStep = true,
    ),
    NORTH_CHASE(
        "north-chase", "逐虎向北", "羊先，四步内封住双虎。先从侧翼补位，再沿虎的退路追堵。",
        TigerGoatWinner.GOAT, TigerGoatEndgameTheme.GOAT_BLOCKADE,
        "4d4f435402010102000302000202000202020000000002010202020202020000000200020200000000000200020102000025ea5752",
        maxActions = 7, chapter = TigerGoatEndgameChapter.HARD, forcedTigerStep = true,
    );

    constructor(seed: TigerGoatIntermediateEndgameSeed) : this(
        seed.id, seed.title, seed.goal, TigerGoatWinner.TIGER, TigerGoatEndgameTheme.TIGER_CAPTURE,
        seed.seed, seed.maxActions, TigerGoatEndgameChapter.MEDIUM,
    )

    val startsWithPlacement get() = initialReserve > 0

    fun open(mirrored: Boolean = false): NativeTigerGoatRulesSession {
        require(!mirrored || this == LEFT_ESCAPE)
        // 同一关的换边练习，只替换题面，沿用原关卡的步数和首通记录。
        val position = if (mirrored) "4d4f43540201010200030200020002020202020000000202010202020002000000020002020000000000020002010200004b9a8d53" else seed
        val native = NativeTigerGoatSession()
        try {
            val session = NativeTigerGoatRulesSession(native)
            check(session.restore(position.hexToByteArray()))
            val state = session.snapshot()
            check(state.phase == TigerGoatPhase.PLAY && state.winner == TigerGoatWinner.NONE)
            check(state.toMove == (if (winner == TigerGoatWinner.GOAT) 2 else 1))
            check(state.reserve == initialReserve && session.actionCount == 0 && session.legalActions().isNotEmpty())
            return session
        } catch (failure: Throwable) {
            native.close()
            throw failure
        }
    }
}

internal object TigerGoatEndgameChallenges {
    // 枚举顺序固定已发布的题号，主线按篇章推进，同篇仍按题号排列。
    val mainline = TigerGoatEndgamePuzzle.entries.sortedBy { it.chapter }
    val masters = mainline.filter { it.chapter == TigerGoatEndgameChapter.MASTER }

    fun catalog(theme: TigerGoatEndgameTheme?, chapter: TigerGoatEndgameChapter? = null) =
        mainline.filter {
            (chapter == null || it.chapter == chapter) && (theme == null || it.theme == theme)
        }

    fun randomPool(catalog: List<TigerGoatEndgamePuzzle>, progress: TigerGoatEndgameProgress) = catalog.filter(progress::isOpen)
}

internal enum class TigerGoatEndgameResult { PLAYING, SOLVED, MISSED }

internal class TigerGoatEndgameAttempt(val puzzle: TigerGoatEndgamePuzzle, mirrored: Boolean = false) : AutoCloseable {
    private val rules = puzzle.open(mirrored)
    private val playerSide = rules.snapshot().toMove
    private val controller = TigerGoatGameController(rules)
    val boardSpec get() = controller.boardSpec
    val board get() = controller.uiState
    val tigerReplies get() = if (puzzle.forcedTigerStep) rules.actionCount / 2 else 0
    var lastReplyCaptured = false
        private set
    val result: TigerGoatEndgameResult
        get() {
            val state = rules.snapshot()
            val moves = rules.actionCount
            return when {
                moves in 1..puzzle.maxActions && state.winner == puzzle.winner -> TigerGoatEndgameResult.SOLVED
                moves >= puzzle.maxActions || state.toMove != playerSide || state.winner != TigerGoatWinner.NONE ->
                    TigerGoatEndgameResult.MISSED
                else -> TigerGoatEndgameResult.PLAYING
            }
        }

    fun tap(point: Int) = act {
        controller.onPointTap(point)
        replyIfForced()
    }

    fun endChain() = act { controller.endChain() }

    // 按实际提交的动作发声。选中、取消和非法点击不增加原生动作数。
    private inline fun act(action: () -> Unit): List<ChineseChessSoundCue> {
        if (result != TigerGoatEndgameResult.PLAYING) return emptyList()
        val count = rules.actionCount
        val captured = board.value.captured
        action()
        val added = rules.actionCount - count
        if (added == 0) return emptyList()
        val last = when (result) {
            TigerGoatEndgameResult.SOLVED -> ChineseChessSoundCue.VICTORY
            TigerGoatEndgameResult.MISSED -> ChineseChessSoundCue.DEFEAT
            TigerGoatEndgameResult.PLAYING -> if (board.value.captured > captured) {
                ChineseChessSoundCue.CAPTURE
            } else ChineseChessSoundCue.MOVE
        }
        // 同一次点击只有摆羊或移羊后才可能追加唯一虎步。
        return if (added == 2) listOf(ChineseChessSoundCue.MOVE, last) else listOf(last)
    }

    private fun replyIfForced() {
        // 只执行题目要求的唯一虎步。有多种应手时，不能替玩家挑选有利分支。
        if (!puzzle.forcedTigerStep || rules.actionCount >= puzzle.maxActions) return
        val state = rules.snapshot()
        if (state.toMove != 1 || state.winner != TigerGoatWinner.NONE) return
        val reply = rules.legalActions().singleOrNull() ?: return
        val capture = reply.kind == TigerGoatActionKind.CAPTURE
        if (reply.kind != TigerGoatActionKind.STEP && !(puzzle.allowsTigerCapture && capture)) return
        // 若跳后仍能续跳，虎方可选择停跳或再跳。此时仍轮到虎，按非唯一应手判挑战失败。
        lastReplyCaptured = capture
        controller.onPointTap(reply.from)
        controller.onPointTap(reply.to)
    }

    override fun close() = controller.close()
}
