package com.masterofchessstrategy.games.go

import com.masterofchessstrategy.engine.*
import com.masterofchessstrategy.progress.EndgameRewardTotals

enum class GoEndgameTheme(val label: String) { CAPTURE("提子"), ESCAPE("逃出打吃"), CONNECTION("连接"), LIFE("做活") }
enum class GoEndgameLevel(val label: String, internal val firstClearScore: Int) {
    SIMPLE("简单", 10), MEDIUM("中等", 20), HARD("困难", 40), MASTER("大师", 80),
}

class GoEndgamePuzzle(
    val id: String,
    val title: String,
    val theme: GoEndgameTheme,
    val level: GoEndgameLevel,
    val instruction: String,
    val success: String,
    val boardSize: Int,
    setup: List<BoardPosition>,
    val answer: BoardPosition,
    captured: Set<BoardPosition> = emptySet(),
    targetStones: Set<BoardPosition> = emptySet(),
    val maxBlackMoves: Int = 1,
    val requiredEyes: Int = 2,
) {
    val setup: List<BoardPosition> = java.util.Collections.unmodifiableList(setup.toList())
    val captured: Set<BoardPosition> = java.util.Collections.unmodifiableSet(captured.toSet())
    val targetStones: Set<BoardPosition> = java.util.Collections.unmodifiableSet(targetStones.toSet())
    init {
        require(id.matches(Regex("[a-z0-9-]{1,48}")) && title.isNotBlank())
        require(boardSize in setOf(9, 13, 19) && setup.size in 2..128 && setup.size % 2 == 0)
        require(instruction.isNotBlank() && success.isNotBlank())
        require((setup + answer + captured + targetStones).all { it.x in 0 until boardSize && it.y in 0 until boardSize })
        require(setup.distinct().size == setup.size && answer !in setup && captured.all(setup::contains))
        require(targetStones.all(setup::contains))
        require(maxBlackMoves in 1..4 && (maxBlackMoves == 1 || theme == GoEndgameTheme.CAPTURE ||
            theme == GoEndgameTheme.LIFE && maxBlackMoves == 2))
        require(requiredEyes == 2 || theme == GoEndgameTheme.LIFE && requiredEyes == 3)
        require(when (theme) {
            GoEndgameTheme.CAPTURE -> captured.isNotEmpty() && targetStones.isEmpty()
            GoEndgameTheme.ESCAPE -> captured.isEmpty() && targetStones.isNotEmpty()
            GoEndgameTheme.CONNECTION -> captured.isEmpty() && targetStones.size >= 2
            GoEndgameTheme.LIFE -> captured.isEmpty() && targetStones.isNotEmpty()
        })
    }
}

class GoEndgamePlan internal constructor(
    val puzzle: GoEndgamePuzzle,
    bytes: ByteArray,
    internal val tacticalCapture: GoTacticalCapturePlan? = null,
) {
    private val initial = bytes.copyOf()
    fun copyInitialBytes() = initial.copyOf()
}

data class GoEndgameState(
    val puzzle: GoEndgamePuzzle,
    val stones: List<Int>,
    val completed: Boolean = false,
    val attempts: Int = 0,
    val lastMoveIndex: Int? = null,
    val feedback: String = puzzle.instruction,
    val trueEyes: Set<BoardPosition> = emptySet(),
)

/** Project-authored seed positions. They are rules-verified exercises, not a licensed classic problem set. */
object GoEndgameLibrary {
    const val CONTENT_VERSION = 1
    private fun p(x: Int, y: Int) = BoardPosition(x, y)
    private fun puzzle(id: String, title: String, theme: GoEndgameTheme, level: GoEndgameLevel,
        instruction: String, success: String, vararg setup: Pair<Int, Int>, answer: Pair<Int, Int>,
        captured: Set<Pair<Int, Int>> = emptySet(), targets: Set<Pair<Int, Int>> = emptySet()) = GoEndgamePuzzle(id, title, theme, level,
        instruction, success, 9, setup.map { p(it.first, it.second) }, p(answer.first, answer.second),
        captured.map { p(it.first, it.second) }.toSet(), targets.map { p(it.first, it.second) }.toSet())

    val puzzles: List<GoEndgamePuzzle> = listOf(
        puzzle("corner-capture", "角上一口气", GoEndgameTheme.CAPTURE, GoEndgameLevel.SIMPLE,
            "黑先：找到角上白子的最后一口气。", "白子被提走，角部重新成为空点。",
            1 to 0, 0 to 0, answer = 0 to 1, captured = setOf(0 to 0)),
        puzzle("side-capture", "边上一口气", GoEndgameTheme.CAPTURE, GoEndgameLevel.SIMPLE,
            "黑先：封住边上白子的唯一出口。", "边上白子已经没有气并被提走。",
            0 to 1, 1 to 1, 1 to 0, 8 to 8, 2 to 1, 7 to 7,
            answer = 1 to 2, captured = setOf(1 to 1)),
        puzzle("escape-atari", "逃出打吃", GoEndgameTheme.ESCAPE, GoEndgameLevel.SIMPLE,
            "黑先：中央黑子只剩一口气，把它连向外侧。", "黑子获得了新的气，已经逃出打吃。",
            1 to 1, 0 to 1, 8 to 8, 1 to 0, 7 to 7, 2 to 1, answer = 1 to 2, targets = setOf(1 to 1)),
        puzzle("bridge-groups", "连接两子", GoEndgameTheme.CONNECTION, GoEndgameLevel.SIMPLE,
            "黑先：在两颗黑子之间落子，把它们连接起来。", "三颗黑子已正交相连。",
            0 to 1, 8 to 8, 2 to 1, 7 to 7, answer = 1 to 1, targets = setOf(0 to 1, 2 to 1)),
        puzzle("capture-pair", "提走两子", GoEndgameTheme.CAPTURE, GoEndgameLevel.MEDIUM,
            "黑先：白方两子相连，封住它们共同的最后一口气。", "两颗白子作为同一棋组被一起提走。",
            0 to 1, 1 to 1, 1 to 0, 2 to 1, 2 to 0, 8 to 8, 3 to 1, 7 to 7,
            1 to 2, 6 to 6, answer = 2 to 2, captured = setOf(1 to 1, 2 to 1)),
        puzzle("connect-under-pressure", "受压连接", GoEndgameTheme.CONNECTION, GoEndgameLevel.MEDIUM,
            "黑先：连接两颗黑子，同时扩大这组棋的气。", "连接完成，局部棋组可以整体计算气。",
            2 to 2, 1 to 2, 2 to 4, 3 to 2, 8 to 8, 7 to 7, answer = 2 to 3, targets = setOf(2 to 2, 2 to 4)),
        GoTacticalCaptureLibrary.twoCorners.let { puzzle ->
            GoEndgamePuzzle(puzzle.id, puzzle.title, GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
                "黑先：两手内提走两个角上的目标白子。", "目标白子已全部提走。", puzzle.boardSize,
                puzzle.setup, puzzle.firstMove, captured = puzzle.targets, maxBlackMoves = puzzle.maxBlackMoves)
        },
        GoEndgamePuzzle("corner-counter-capture", "反提救角", GoEndgameTheme.ESCAPE, GoEndgameLevel.HARD,
            "黑先：左上边上的黑子只剩一口气。找到一手棋，让它至少有两口气。",
            "角上的白子被提走，受打吃的黑子获得第二口气。", 13,
            listOf(p(1, 0), p(0, 0), p(10, 10), p(2, 0), p(10, 9), p(2, 1), p(9, 10), p(1, 2)),
            p(0, 1), targetStones = setOf(p(1, 0))),
        GoEndgamePuzzle("connect-between-white-groups", "夹缝双路", GoEndgameTheme.CONNECTION, GoEndgameLevel.HARD,
            "黑先：在白棋围住的中央，把左右两组黑子连成一组。",
            "左右黑棋已经连成一组。另一处空点也能完成连接。", 19,
            listOf(p(8, 8), p(7, 8), p(8, 9), p(7, 9), p(10, 8), p(11, 8), p(10, 9), p(11, 9),
                p(8, 10), p(9, 10), p(10, 7), p(9, 7)), p(9, 8), targetStones = setOf(p(8, 8), p(10, 8))),
        GoTacticalCaptureLibrary.cornerLibertyRace.let { puzzle ->
            GoEndgamePuzzle(puzzle.id, puzzle.title, GoEndgameTheme.CAPTURE, GoEndgameLevel.MASTER,
                "黑先：三手内提走标记的两颗白子。注意右下角白棋的两口气。", "目标白子已全部提走。",
                puzzle.boardSize, puzzle.setup, puzzle.firstMove, captured = puzzle.targets, maxBlackMoves = puzzle.maxBlackMoves)
        },
        puzzle("corner-separate-eyes", "三空分双眼", GoEndgameTheme.LIFE, GoEndgameLevel.MEDIUM,
            "黑先：边角黑棋只剩三个相连的空点。下一手把它们分成两只真眼。",
            "同一个黑棋棋组围住两只互不相连的真眼，已做活。",
            0 to 1, 0 to 2, 1 to 1, 1 to 2, 2 to 1, 2 to 2,
            3 to 1, 3 to 2, 3 to 0, 4 to 1, 4 to 0, 5 to 0,
            answer = 1 to 0, targets = setOf(1 to 1)),
        puzzle("link-one-eye-groups", "两组借眼", GoEndgameTheme.LIFE, GoEndgameLevel.HARD,
            "黑先：标记处是两组各有一只眼的黑棋。找一手棋让两组共用双眼。",
            "两组相连，保留原来的两只真眼，已做活。",
            0 to 1, 0 to 2, 1 to 1, 1 to 2, 1 to 0, 2 to 1, 3 to 1, 2 to 2,
            3 to 0, 3 to 2, 4 to 1, 4 to 2, 5 to 1, 5 to 2, 5 to 0, 6 to 1,
            answer = 2 to 0, targets = setOf(0 to 1, 4 to 1)),
        GoEndgamePuzzle("corner-life-counter-capture", "护眼反提", GoEndgameTheme.LIFE, GoEndgameLevel.MASTER,
            "黑先：在两手内做出两只真眼。白方可以点入眼形，注意提掉侵入的白子。",
            "黑棋提走侵入棋子，保住两只真眼。", 9,
            listOf(p(0, 1), p(0, 2), p(1, 1), p(1, 2), p(2, 1), p(2, 2), p(3, 1), p(3, 2),
                p(4, 1), p(4, 2), p(4, 0), p(5, 2), p(8, 8), p(5, 1), p(7, 8), p(5, 0)),
            p(1, 0), targetStones = setOf(p(0, 1), p(3, 1)), maxBlackMoves = 2),
        run {
            val empty = setOf(p(5, 5), p(6, 5), p(7, 5), p(6, 6))
            val black = (4..7).flatMap { y -> (4..8).map { x -> p(x, y) } }.filterNot { it in empty }
            val white = (0..3).flatMap { y -> (0..3).map { x -> p(x, y) } }
            GoEndgamePuzzle("interior-three-eyes", "四空分三眼", GoEndgameTheme.LIFE, GoEndgameLevel.HARD,
                "黑先。在中央黑棋围住的四个空点中下一手，把相连的空点分成三只真眼。",
                "同一棋组围住三只互不相连的真眼，白方无法填入其中任何一只。", 13,
                black.zip(white).flatMap { (own, other) -> listOf(own, other) },
                p(6, 5), targetStones = setOf(p(5, 4), p(6, 7)), requiredEyes = 3)
        },
        puzzle("shared-liberty-double-capture", "一气双提", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先。两颗白子各只剩一口气，找出它们共有的气，一手提掉两子。",
            "两颗白子虽不相连，却因共同的最后一口气被填，同时被提走。",
            2 to 4, 3 to 4, 3 to 3, 5 to 4, 3 to 5, 0 to 0,
            6 to 4, 1 to 0, 5 to 3, 2 to 0, 5 to 5, 3 to 0,
            answer = 4 to 4, captured = setOf(3 to 4, 5 to 4)),
        GoEndgamePuzzle("join-three-groups", "一点接三组", GoEndgameTheme.CONNECTION, GoEndgameLevel.HARD,
            "黑先。把标出的三组黑棋用一手连成同一组。",
            "三组棋共用同一连接点，现在可以合在一起计算气。", 13,
            listOf(p(5, 6), p(5, 5), p(7, 6), p(7, 5), p(6, 5), p(6, 7)),
            p(6, 6), targetStones = setOf(p(5, 6), p(7, 6), p(6, 5))),
        puzzle("corner-ko-capture", "先提一手劫", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先。左上单颗白子只剩一口气，找出提劫的位置。",
            "黑棋已经提劫。白方若立即回提，整个盘面会重现，规则禁止这手。",
            0 to 1, 1 to 1, 1 to 0, 0 to 2, 2 to 1, 2 to 2, 8 to 8, 1 to 3,
            answer = 1 to 2, captured = setOf(1 to 1)),
        GoTacticalCaptureLibrary.cornerSnapback.let { puzzle ->
            GoEndgamePuzzle(puzzle.id, puzzle.title, GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
                "黑先。角上的白棋只剩两口气。用两手提掉标记的棋组，留意白方先提一子的反击。",
                "黑棋先送一子，再回提整个白棋棋组。回提后的棋盘没有重现先前局面。", puzzle.boardSize,
                puzzle.setup, puzzle.firstMove, captured = puzzle.targets, maxBlackMoves = puzzle.maxBlackMoves)
        },
        GoEndgamePuzzle("shared-liberty-triple-capture", "一气三提", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先。中央三颗白子各自成组，找到它们共有的最后一口气。",
            "三组白棋共用同一个最后气点。黑棋填上这一点，三颗白子同时被提走。", 19,
            listOf(p(7, 9), p(8, 9), p(11, 9), p(10, 9), p(9, 7), p(9, 8), p(8, 8), p(0, 0),
                p(8, 10), p(1, 0), p(10, 8), p(2, 0), p(10, 10), p(3, 0)),
            p(9, 9), captured = setOf(p(8, 9), p(9, 8), p(10, 9))),
        GoEndgamePuzzle("edge-escape-link", "沿边接应", GoEndgameTheme.ESCAPE, GoEndgameLevel.MEDIUM,
            "黑先。左边两颗黑子只剩一口气。沿边接上附近的黑子，让受困棋组至少有两口气。",
            "沿边落子接上了外侧黑子，原来受困的棋组现在有三口气。", 13,
            listOf(p(0, 5), p(0, 4), p(0, 6), p(1, 5), p(1, 7), p(1, 6)),
            p(0, 7), targetStones = setOf(p(0, 5))),
        GoEndgamePuzzle("corner-bent-chain-capture", "角上曲三子", GoEndgameTheme.CAPTURE, GoEndgameLevel.MEDIUM,
            "黑先。右上角三颗白子弯成一组。数清整组的气，再一手提掉三子。",
            "黑棋堵住角上弯形白棋的最后一口气，三颗相连的白子同时被提走。", 13,
            listOf(p(2, 10), p(12, 0), p(10, 0), p(11, 0), p(11, 1), p(12, 1)),
            p(12, 2), captured = setOf(p(12, 0), p(11, 0), p(12, 1))),
        GoEndgamePuzzle("sealed-interior-liberties", "封网收气", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先，两手内提掉中央的白子。白棋的两个出口都在黑棋包围圈内。",
            "封住两个出口后，圈内白子被提走。", 9,
            listOf(p(2, 4), p(4, 4), p(3, 3), p(0, 0), p(3, 5), p(1, 0), p(4, 3), p(2, 0),
                p(4, 5), p(3, 0), p(5, 3), p(4, 0), p(5, 5), p(5, 0), p(6, 4), p(6, 0)),
            p(3, 4), captured = setOf(p(4, 4)), maxBlackMoves = 2),
        GoEndgamePuzzle("edge-extension-net", "沿边追提", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先，两手内提掉左边相连的两颗白子。注意白棋延伸后，最后一口气会移动。",
            "黑棋堵住白棋实际留下的最后一口气，提掉边上的棋组。", 9,
            listOf(p(0, 1), p(0, 3), p(1, 2), p(0, 4), p(1, 3), p(8, 0),
                p(1, 4), p(8, 1), p(1, 5), p(8, 2)),
            p(0, 2), captured = setOf(p(0, 3), p(0, 4)), maxBlackMoves = 2),
        GoEndgamePuzzle("shared-liberty-squeeze", "并气双提", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先，两手内提掉中央两颗互不相连的白子。先让它们的最后一口气重合。",
            "两组白棋的最后一口气重合，黑棋填上这个点，同时提走两颗白子。", 9,
            listOf(p(2, 4), p(3, 4), p(3, 5), p(5, 4), p(5, 3), p(0, 0), p(5, 5), p(1, 0),
                p(6, 4), p(2, 0), p(4, 3), p(3, 0), p(4, 5), p(4, 0)),
            p(3, 3), captured = setOf(p(3, 4), p(5, 4)), maxBlackMoves = 2),
        GoEndgamePuzzle("three-enclosed-exits", "三门收紧", GoEndgameTheme.CAPTURE, GoEndgameLevel.MASTER,
            "黑先。中央白子有三个气点。观察白方应手，在三手内提掉标出的白子。",
            "白棋的三个出口都在包围圈内。封住剩余气点后，标出的白子被提走。", 9,
            listOf(p(4, 5), p(4, 4), p(3, 3), p(0, 0), p(3, 5), p(1, 0), p(2, 4), p(2, 0),
                p(4, 2), p(3, 0), p(5, 3), p(4, 0), p(6, 4), p(5, 0), p(5, 5), p(6, 0)),
            p(3, 4), captured = setOf(p(4, 4)), maxBlackMoves = 3),
        GoEndgamePuzzle("edge-four-move-chase", "沿边四手追提", GoEndgameTheme.CAPTURE, GoEndgameLevel.MASTER,
            "黑先。左边白子可沿边延伸。封住它通向中央的出口，在四手内提掉标出的白子。",
            "白棋沿边延伸时，黑棋封住向中央的出口，再收掉边上最后一口气。", 9,
            listOf(p(1, 4), p(0, 4), p(1, 7), p(8, 0), p(5, 7), p(8, 1)),
            p(0, 3), captured = setOf(p(0, 4)), maxBlackMoves = 4),
        GoEndgamePuzzle("shared-escape", "双组同时解危", GoEndgameTheme.ESCAPE, GoEndgameLevel.HARD,
            "黑先。标出的两颗黑子各只剩一口气。找出一手棋，同时让两者摆脱打吃。",
            "两颗黑子连成一组，并取得两口共同的气。", 13,
            listOf(p(2, 3), p(1, 3), p(4, 3), p(2, 2), p(12, 12), p(2, 4),
                p(11, 12), p(4, 2), p(10, 12), p(4, 4), p(9, 12), p(5, 3)),
            p(3, 3), targetStones = setOf(p(2, 3), p(4, 3))),
        puzzle("connection-counter-capture", "提子补断", GoEndgameTheme.CONNECTION, GoEndgameLevel.HARD,
            "黑先。两组黑棋之间有断点，上方白子也只剩一气。用一手棋补断并提走白子。",
            "黑棋同时补断与提子，两组标记棋已连接。", 2 to 3, 3 to 2, 4 to 3, 8 to 8,
            2 to 2, 8 to 7, 4 to 2, 8 to 6, 3 to 1, 7 to 8,
            answer = 3 to 3, targets = setOf(2 to 3, 4 to 3)),
        puzzle("repair-separated-eye", "补断成双眼", GoEndgameTheme.LIFE, GoEndgameLevel.HARD,
            "黑先。上方棋组有一只真眼，下方空点由两组黑棋共同围住。连接这两组，使同一棋组有两只真眼。",
            "右侧断点已补好，两组黑棋合为一组，围出了两只独立真眼。",
            0 to 0, 8 to 8, 1 to 0, 8 to 7, 1 to 1, 8 to 6, 0 to 2, 8 to 5,
            1 to 2, 7 to 8, 1 to 3, 7 to 7, 0 to 4, 7 to 6,
            answer = 1 to 4, targets = setOf(0 to 0, 0 to 4)),
        GoEndgamePuzzle("diagonal-shared-exits", "斜邻封口", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先，两手内提掉斜邻的两颗白子。两口公气中，哪一口能让白棋接通后逃出？",
            "先封住外侧公气，白棋在内侧接通也没有气。黑棋再收内侧，提走两子。", 9,
            listOf(p(2, 4), p(3, 4), p(3, 5), p(4, 3), p(4, 2), p(0, 0),
                p(5, 3), p(1, 0), p(2, 3), p(2, 0), p(3, 2), p(3, 0)),
            p(4, 4), captured = setOf(p(3, 4), p(4, 3)), maxBlackMoves = 2),
        GoEndgamePuzzle("distant-countercapture", "远处解围", GoEndgameTheme.CAPTURE, GoEndgameLevel.HARD,
            "黑先，两手内提掉上边和左下角的两颗白子。两处都只剩一气，先提哪一处？",
            "先提上边，右侧三颗黑子就多了一口气。若先提左下角，白棋可在右上角提掉三颗黑子，为上边解围。", 9,
            listOf(p(2, 0), p(4, 0), p(3, 1), p(5, 1), p(4, 1), p(6, 1),
                p(5, 0), p(7, 1), p(6, 0), p(0, 8), p(7, 0), p(8, 8),
                p(1, 8), p(7, 8), p(1, 7), p(8, 7), p(0, 6), p(7, 7)),
            p(3, 0), captured = setOf(p(4, 0), p(0, 8)), maxBlackMoves = 2),
        GoEndgamePuzzle("split-countercapture", "隔空双救", GoEndgameTheme.ESCAPE, GoEndgameLevel.HARD,
            "黑先。两颗标记黑子各只剩一口气，怎样一手同时解救？",
            "落在两颗白子的共同气上，一手提两子。两组黑棋各增加一口气，不必相连。", 9,
            listOf(p(3, 3), p(3, 4), p(5, 5), p(5, 4), p(2, 4), p(2, 3),
                p(3, 5), p(3, 2), p(6, 4), p(6, 5), p(5, 3), p(5, 6)),
            p(4, 4), targetStones = setOf(p(3, 3), p(5, 5))),
        GoEndgamePuzzle("four-arm-link", "四路归一", GoEndgameTheme.CONNECTION, GoEndgameLevel.HARD,
            "黑先。四组黑棋彼此斜邻，找出唯一能把它们全部连通的落点。",
            "补在十字中央，同时接上四组黑棋。斜向相邻的棋子不能直接相连。", 9,
            listOf(p(2, 5), p(2, 4), p(4, 5), p(4, 4), p(3, 4), p(2, 6), p(3, 6), p(4, 6)),
            p(3, 5), targetStones = setOf(p(2, 5), p(4, 5), p(3, 4), p(3, 6))),
        GoEndgamePuzzle("corner-eye-capture", "提白留眼", GoEndgameTheme.LIFE, GoEndgameLevel.HARD,
            "黑先。白棋侵入左上角，怎样一手做出两只真眼？",
            "提走侵入的白子。提子留下的空点与角上的空点被黑棋隔开，各成一眼。", 9,
            listOf(p(0, 1), p(2, 0), p(1, 1), p(8, 8), p(2, 1), p(7, 8),
                p(3, 1), p(8, 7), p(3, 0), p(7, 7)),
            p(1, 0), targetStones = setOf(p(0, 1), p(3, 0))),
        run {
            // 左右黑棋各有一眼。仅连接还不够，还须提掉上边白子，留下第三眼。
            val gaps = setOf(p(1, 1), p(7, 1), p(4, 0), p(4, 1), p(4, 2))
            val black = (0..2).flatMap { y -> (0..8).map { x -> p(x, y) } }.filterNot { it in gaps }
            GoEndgamePuzzle("bridge-third-eye", "提接生眼", GoEndgameTheme.LIFE, GoEndgameLevel.MASTER,
                "黑先。上边两组黑棋各有一眼。用一手把它们连成一组，并围出三只真眼。",
                "在白子下方补断，提子处成为第三眼。只从下一路连接，白子仍在。", 9,
                lifeSetup(black, listOf(p(4, 0))), p(4, 1), targetStones = setOf(p(3, 1), p(5, 1)), requiredEyes = 3)
        },
        run {
            val invaders = listOf(p(3, 4), p(5, 4), p(4, 3))
            val black = (2..5).flatMap { y -> (2..6).map { x -> p(x, y) } }
                .filterNot { it in invaders || it == p(4, 4) }
            GoEndgamePuzzle("triple-eye-capture", "一提三眼", GoEndgameTheme.LIFE, GoEndgameLevel.MASTER,
                "黑先。三颗白子侵入中央，怎样一手使标记棋组围出三只真眼？",
                "填上三颗白子共有的最后一气。黑棋从下方接入，三个提子点各成一眼。", 9,
                lifeSetup(black, invaders), p(4, 4), targetStones = setOf(p(4, 5)), requiredEyes = 3)
        },
        run {
            val black = listOf(p(2, 0), p(4, 0), p(7, 0)) + (0..7).map { p(it, 1) }
            GoEndgamePuzzle("defend-two-pockets", "两侧护眼", GoEndgameTheme.LIFE, GoEndgameLevel.MASTER,
                "黑先。中间已有一只真眼。两手内保住它，并在左右各做一眼，注意白方点入。",
                "先在一侧分出真眼，再应对白方，另一侧也留下独立的眼。", 9,
                lifeSetup(black, emptyList()), p(1, 0), targetStones = setOf(p(5, 1)),
                maxBlackMoves = 2, requiredEyes = 3)
        },
    )

    // 九路题从空盘黑白交替落子。白方其余着手放在下边，避开上方题形。
    private fun lifeSetup(black: List<BoardPosition>, invaders: List<BoardPosition>): List<BoardPosition> {
        val lowerEdge = (8 downTo 6).flatMap { y -> (0..8).map { x -> p(x, y) } }
        val white = invaders + lowerEdge.take(black.size - invaders.size)
        require(white.size == black.size)
        return black.zip(white).flatMap { (b, w) -> listOf(b, w) }
    }

    // Published numbers and encoded IDs follow publication order, even across chapters.
    internal val mainline = puzzles.sortedBy { it.level }

    init { require(puzzles.map { it.id }.toSet().size == puzzles.size) }
    fun puzzle(id: String): GoEndgamePuzzle? = puzzles.firstOrNull { it.id == id }

    internal fun rewards(completedIds: Set<String>): EndgameRewardTotals {
        val completed = puzzles.filter { it.id in completedIds }
        return EndgameRewardTotals(completed.size, completed.size, completed.sumOf { it.level.firstClearScore })
    }

    fun open(puzzle: GoEndgamePuzzle,
        engineFactory: (Int, Int, Int) -> GoRecordEngine = { size, komi, handicap -> NativeGoEngine(size, komi, handicap) },
    ): GoEndgamePlan {
        if (puzzle.maxBlackMoves > 1 && puzzle.theme == GoEndgameTheme.CAPTURE) {
            val capture = GoTacticalCapturePuzzle(puzzle.id, puzzle.title, puzzle.boardSize, puzzle.setup,
                puzzle.captured, puzzle.answer, puzzle.maxBlackMoves)
            val plan = GoTacticalCaptureLibrary.open(capture, engineFactory)
            return GoEndgamePlan(puzzle, plan.copyInitialBytes(), plan)
        }
        val initial = engineFactory(puzzle.boardSize, 15, 0).use { engine ->
            require(engine.boardSize == puzzle.boardSize && engine.handicapStones == 0 && engine.blackKomiQuarters == 15)
            puzzle.setup.forEach { require(engine.apply(GoAction.Place(it)) == ActionResult.Accepted) {
                "残局 ${puzzle.id} 初始着手不合法。" } }
            require(engine.phase == GoPhase.PLAYING && engine.gameResult() == GameResult.ONGOING)
            require(engine.currentPlayer.value == GoPlayer.BLACK.code && engine.stoneAt(puzzle.answer) == GoStone.EMPTY)
            require(engine.eventHistory() == puzzle.setup.map { GoAction.Place(it) })
            puzzle.captured.forEach { require(engine.stoneAt(it) == GoStone.WHITE) }
            puzzle.targetStones.forEach { require(engine.stoneAt(it) == GoStone.BLACK) }
            if (puzzle.theme == GoEndgameTheme.ESCAPE) {
                val groups = puzzle.targetStones.map { goEndgameGroup(engine, it) }
                require(groups.distinct().size == groups.size &&
                    groups.all { goEndgameLiberties(engine, it).size == 1 })
            }
            if (puzzle.theme == GoEndgameTheme.CONNECTION) require(
                puzzle.targetStones.map { goEndgameGroup(engine, it) }.distinct().size >= 2)
            if (puzzle.theme == GoEndgameTheme.LIFE) require(!goEndgameGoalReached(puzzle, engine))
            engine.serialize()
        }
        engineFactory(puzzle.boardSize, 15, 0).use { solution ->
            require(solution.restore(initial) == RestoreResult.Restored)
            require(solution.apply(GoAction.Place(puzzle.answer)) == ActionResult.Accepted) {
                "残局 ${puzzle.id} 答案不合法。" }
            require(solution.stoneAt(puzzle.answer) == GoStone.BLACK)
            require(solution.phase == GoPhase.PLAYING && solution.gameResult() == GameResult.ONGOING)
            if (puzzle.maxBlackMoves == 2) {
                require(!goEndgameGoalReached(puzzle, solution))
                require(goEndgameLifeDefense(puzzle, solution, engineFactory) != null) {
                    "残局 ${puzzle.id} 无法应对全部合法防守。" }
            } else require(goEndgameGoalReached(puzzle, solution)) { "残局 ${puzzle.id} 未达到题目目标。" }
        }
        return GoEndgamePlan(puzzle, initial)
    }
}

/** Each attempt restores an independent candidate, so a wrong move never mutates the exercise. */
class GoEndgameSession(
    private val plan: GoEndgamePlan,
    private val engineFactory: (Int, Int, Int) -> GoRecordEngine = { size, komi, handicap -> NativeGoEngine(size, komi, handicap) },
) {
    private val tacticalCapture = plan.tacticalCapture?.let { GoTacticalCaptureSession(it, engineFactory) }
    private var lifeContinuation: ByteArray? = null
    private var state = initialState()
    internal var acceptedBlackMoves = 0
        private set
    fun state() = state.copy(stones = state.stones.toList(), trueEyes = state.trueEyes.toSet())
    fun reset(): GoEndgameState {
        lifeContinuation = null
        acceptedBlackMoves = 0
        state = tacticalCapture?.reset()?.toEndgameState() ?: initialState()
        return state()
    }

    fun answer(point: BoardPosition): GoEndgameState {
        if (state.completed) return state()
        tacticalCapture?.let {
            val result = it.answer(point)
            acceptedBlackMoves = result.blackMoves
            state = result.toEndgameState()
            return state()
        }
        val puzzle = plan.puzzle
        var stones: List<Int>? = null
        var accepted = false
        var eyes: Set<BoardPosition> = emptySet()
        val eyeGoal = if (puzzle.requiredEyes == 3) "三眼" else "双眼"
        var defense: ByteArray? = null
        var lastMove = point.y * puzzle.boardSize + point.x
        engineFactory(puzzle.boardSize, 15, 0).use { candidate ->
            check(candidate.restore(lifeContinuation ?: plan.copyInitialBytes()) == RestoreResult.Restored)
            accepted = candidate.apply(GoAction.Place(point)) == ActionResult.Accepted
            if (accepted) {
                val reached = if (puzzle.theme == GoEndgameTheme.LIFE) {
                    eyes = goEndgameTrueEyes(puzzle, candidate)
                    eyes.size >= puzzle.requiredEyes
                } else goEndgameGoalReached(puzzle, candidate, point)
                if (reached) {
                    stones = snapshot(candidate)
                } else if (puzzle.maxBlackMoves == 2 && lifeContinuation == null) {
                    defense = goEndgameLifeDefense(puzzle, candidate, engineFactory)
                    defense?.let {
                        check(candidate.restore(it) == RestoreResult.Restored)
                        stones = snapshot(candidate)
                        val reply = candidate.eventHistory().lastOrNull() as? GoAction.Place
                        if (reply != null) lastMove = reply.point.y * puzzle.boardSize + reply.point.x
                    }
                }
            }
        }
        state = when {
            !accepted -> state.copy(attempts = state.attempts + 1, feedback = "这手不符合当前围棋规则，题面保持不变。")
            defense != null -> {
                lifeContinuation = defense
                acceptedBlackMoves++
                state.copy(stones = checkNotNull(stones), attempts = state.attempts + 1, lastMoveIndex = lastMove,
                    feedback = "白方已应手。剩余 1 手，请完成$eyeGoal。")
            }
            stones == null -> state.copy(attempts = state.attempts + 1, feedback = when {
                puzzle.theme != GoEndgameTheme.LIFE -> "这手合法，但没有完成本题目标；请继续观察局部的气。"
                puzzle.maxBlackMoves == 1 -> {
                    val eyeCount = if (puzzle.requiredEyes == 3) "三" else "两"
                    "这手合法，还需要让同一棋组围住${eyeCount}只真眼。"
                }
                else -> "这手合法，但无法在剩余手数内完成$eyeGoal。"
            })
            else -> {
                acceptedBlackMoves++
                state.copy(stones = checkNotNull(stones), completed = true,
                    attempts = state.attempts + 1, lastMoveIndex = lastMove,
                    feedback = puzzle.success, trueEyes = eyes)
            }
        }
        return state()
    }

    private fun initialState(): GoEndgameState = tacticalCapture?.state()?.toEndgameState()
        ?: engineFactory(plan.puzzle.boardSize, 15, 0).use { engine ->
            check(engine.restore(plan.copyInitialBytes()) == RestoreResult.Restored)
            GoEndgameState(plan.puzzle, snapshot(engine))
        }

    private fun GoTacticalCaptureState.toEndgameState(): GoEndgameState {
        val feedbackText = when {
            completed -> plan.puzzle.success
            attempts == 0 -> plan.puzzle.instruction
            else -> "$feedback 剩余 ${puzzle.maxBlackMoves - blackMoves} 手。"
        }
        return GoEndgameState(plan.puzzle, stones, completed, attempts,
            lastMoveIndex.takeIf { blackMoves > 0 }, feedbackText)
    }
    private fun snapshot(engine: GoRuleEngine) = List(plan.puzzle.boardSize * plan.puzzle.boardSize) { index ->
        engine.stoneAt(BoardPosition(index % plan.puzzle.boardSize, index / plan.puzzle.boardSize)).code
    }
}

/** Restore each accepted black action and reconstruct its proven white reply. */
internal fun openGoEndgameAttempt(
    puzzle: GoEndgamePuzzle,
    blackMoves: List<BoardPosition>,
    engineFactory: (Int, Int, Int) -> GoRecordEngine = { size, komi, handicap -> NativeGoEngine(size, komi, handicap) },
): GoEndgameSession {
    val session = GoEndgameSession(GoEndgameLibrary.open(puzzle, engineFactory), engineFactory)
    blackMoves.forEachIndexed { index, point ->
        val result = session.answer(point)
        require(!result.completed && session.acceptedBlackMoves == index + 1) { "围棋残局续解前缀无法重演" }
    }
    return session
}

internal fun goEndgameGoalReached(puzzle: GoEndgamePuzzle, engine: GoRuleEngine,
    move: BoardPosition = puzzle.answer,
): Boolean = when (puzzle.theme) {
    GoEndgameTheme.CAPTURE -> puzzle.captured.all { engine.stoneAt(it) == GoStone.EMPTY }
    GoEndgameTheme.ESCAPE -> puzzle.targetStones.all { target ->
        // A capture outside a group can also give endangered stones a new liberty.
        engine.stoneAt(target) == GoStone.BLACK && goEndgameLiberties(engine, goEndgameGroup(engine, target)).size >= 2
    }
    GoEndgameTheme.CONNECTION -> {
        val group = goEndgameGroup(engine, move)
        engine.stoneAt(move) == GoStone.BLACK && group.containsAll(puzzle.targetStones)
    }
    GoEndgameTheme.LIFE -> goEndgameTrueEyes(puzzle, engine).size >= puzzle.requiredEyes
}

private fun goEndgameTrueEyes(puzzle: GoEndgamePuzzle, engine: GoRuleEngine): Set<BoardPosition> {
    val target = puzzle.targetStones.first()
    if (engine.stoneAt(target) != GoStone.BLACK) return emptySet()
    val group = goEndgameGroup(engine, target)
    if (!group.containsAll(puzzle.targetStones)) return emptySet()
    // Two isolated empty points surrounded by the same connected group are unfillable by White.
    return goEndgameLiberties(engine, group).filterTo(mutableSetOf()) { eye ->
        goEndgameNeighbors(eye, engine.boardSize).all { it in group }
    }
}

private fun goEndgameNeighbors(point: BoardPosition, size: Int): List<BoardPosition> =
    listOf(point.x - 1 to point.y, point.x + 1 to point.y, point.x to point.y - 1, point.x to point.y + 1)
        .filter { it.first in 0 until size && it.second in 0 until size }.map { BoardPosition(it.first, it.second) }

internal fun goEndgameGroup(engine: GoRuleEngine, start: BoardPosition): Set<BoardPosition> {
    val color = engine.stoneAt(start)
    if (color == GoStone.EMPTY) return emptySet()
    val group = mutableSetOf(start)
    val pending = ArrayDeque<BoardPosition>().apply { add(start) }
    while (pending.isNotEmpty()) goEndgameNeighbors(pending.removeFirst(), engine.boardSize)
        .filter { engine.stoneAt(it) == color && group.add(it) }.forEach(pending::add)
    return group
}

internal fun goEndgameLiberties(engine: GoRuleEngine, group: Set<BoardPosition>): Set<BoardPosition> =
    group.flatMap { goEndgameNeighbors(it, engine.boardSize) }.filter { engine.stoneAt(it) == GoStone.EMPTY }.toSet()

/** Returns a local white reply only after every legal reply has a black solution. */
private fun goEndgameLifeDefense(
    puzzle: GoEndgamePuzzle,
    afterBlack: GoRecordEngine,
    engineFactory: (Int, Int, Int) -> GoRecordEngine,
): ByteArray? {
    check(puzzle.theme == GoEndgameTheme.LIFE && puzzle.maxBlackMoves == 2)
    check(afterBlack.currentPlayer.value == GoPlayer.WHITE.code && afterBlack.phase == GoPhase.PLAYING)
    val record = afterBlack.serialize()
    val nearTargets = compareBy<GoAction> { action ->
        if (action is GoAction.Place) puzzle.targetStones.minOf {
            kotlin.math.abs(it.x - action.point.x) + kotlin.math.abs(it.y - action.point.y)
        } else Int.MAX_VALUE
    }.thenBy { action ->
        if (action is GoAction.Place) action.point.y * puzzle.boardSize + action.point.x else Int.MAX_VALUE
    }
    val replies = afterBlack.legalActions().filter { it is GoAction.Place || it == GoAction.Pass }.sortedWith(nearTargets)
    var selectedReply: ByteArray? = null
    engineFactory(puzzle.boardSize, 15, 0).use { defender ->
        engineFactory(puzzle.boardSize, 15, 0).use { solver ->
            for (reply in replies) {
                check(defender.restore(record) == RestoreResult.Restored)
                check(defender.apply(reply) == ActionResult.Accepted)
                val afterWhite = defender.serialize()
                val solved = defender.legalActions().filterIsInstance<GoAction.Place>().sortedWith(nearTargets).any { move ->
                    check(solver.restore(afterWhite) == RestoreResult.Restored)
                    check(solver.apply(move) == ActionResult.Accepted)
                    goEndgameGoalReached(puzzle, solver)
                }
                if (!solved) return null
                if (selectedReply == null) selectedReply = afterWhite
            }
        }
    }
    return selectedReply
}
