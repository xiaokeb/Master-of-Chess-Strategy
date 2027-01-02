package com.masterofchessstrategy.games.competition_mahjong.challenge

import com.masterofchessstrategy.engine.CompetitionMahjongRoundActionKind
import java.util.Collections

enum class CompetitionMahjongChallengeTheme(val label: String) {
    PATTERN("牌型识别"), CONTEXT("竞赛上下文"), EXCLUSION("番种排斥"), THRESHOLD("八分门槛"),
}

enum class CompetitionMahjongChallengeLevel(val label: String) {
    EASY("简单"), MEDIUM("中等"), HARD("困难"), MASTER("大师"),
}

class CompetitionMahjongChallengeChoice(val id: String, val text: String) {
    init { require(id.matches(Regex("[a-d]")) && text.isNotBlank()) }
}

class CompetitionMahjongChallenge(
    val id: String,
    val title: String,
    val theme: CompetitionMahjongChallengeTheme,
    val level: CompetitionMahjongChallengeLevel,
    val prompt: String,
    choices: List<CompetitionMahjongChallengeChoice>,
    val correctChoiceId: String,
    val explanation: String,
    sourceFanIds: Set<Int>,
    val sourceRuleSection: String? = null,
) {
    val choices: List<CompetitionMahjongChallengeChoice> = Collections.unmodifiableList(choices.toList())
    val sourceFanIds: Set<Int> = Collections.unmodifiableSet(sourceFanIds.toSet())

    init {
        require(id.matches(Regex("[a-z0-9-]{1,48}")) && title.isNotBlank())
        require(prompt.isNotBlank() && explanation.isNotBlank())
        if (CompetitionMahjongPracticePosition.isDiscardTraining(id) || CompetitionMahjongPracticePosition.isResponseTraining(id) ||
            CompetitionMahjongPracticePosition.isKongDrawTraining(id)) {
            require(choices.isEmpty() && correctChoiceId.isEmpty())
        } else {
            require(choices.size in 2..4 && choices.map { it.id }.toSet().size == choices.size)
            require(choices.any { it.id == correctChoiceId })
        }
        require(sourceFanIds.all { it in 1..81 } && (sourceFanIds.isNotEmpty() || !sourceRuleSection.isNullOrBlank()))
    }
}

data class CompetitionMahjongChallengeState(
    val challenge: CompetitionMahjongChallenge,
    val attempts: Int = 0,
    val selectedChoiceId: String? = null,
    val completed: Boolean = false,
    val feedback: String = "请选择答案。",
    val visibleHand: List<Int> = emptyList(),
    val discardTraining: Boolean = false,
    val chosenDiscard: Int? = null,
    val winningTile: Int? = null,
    val discardFromSeat: Int? = null,
    val roundFan: Int? = null,
    val roundDeltas: List<Int> = emptyList(),
    val flowers: List<Int> = emptyList(),
    val qualifyingFan: Int? = null,
    val awaitingKongResponses: Boolean = false,
    val declaredKongs: Int = 0,
) {
    val robbingKong: Boolean get() = challenge.id == CompetitionMahjongPracticePosition.ROB_KONG_ID
    val responseTraining: Boolean get() = CompetitionMahjongPracticePosition.isResponseTraining(challenge.id)
    val kongTraining: Boolean get() = CompetitionMahjongPracticePosition.isKongDrawTraining(challenge.id)
    val exposedKong: Boolean get() = CompetitionMahjongPracticePosition.startsWithExposedKong(challenge.id)
    val kongSequence: List<Int> get() = CompetitionMahjongPracticePosition.kongSequence(challenge.id)
    val nextKong: Int? get() = kongSequence.getOrNull(declaredKongs)
    val addedKong: Boolean get() = challenge.id == CompetitionMahjongPracticePosition.ADDED_KONG_DRAW_ID
    val kongLabel: String get() = when {
        addedKong -> "加杠"
        exposedKong && declaredKongs == 0 -> "直明杠"
        else -> "暗杠"
    }
}

class CompetitionMahjongChallengeSession(
    private val challenge: CompetitionMahjongChallenge,
    hand: List<Int> = emptyList(),
    flowers: List<Int> = emptyList(),
) {
    private val discardTraining = CompetitionMahjongPracticePosition.isDiscardTraining(challenge.id)
    private val robbingKong = challenge.id == CompetitionMahjongPracticePosition.ROB_KONG_ID
    private val openTile = CompetitionMahjongPracticePosition.openClaimTile(challenge.id)
    private val lastWall = challenge.id == CompetitionMahjongPracticePosition.LAST_WALL_CLAIM_ID
    private val lastWallSelfDraw = challenge.id == CompetitionMahjongPracticePosition.LAST_WALL_SELF_DRAW_ID
    private val pungPriority = challenge.id == CompetitionMahjongPracticePosition.PUNG_PRIORITY_ID
    private val winPriority = challenge.id == CompetitionMahjongPracticePosition.WIN_PRIORITY_ID
    private val closestWin = challenge.id == CompetitionMahjongPracticePosition.CLOSEST_WIN_ID
    private val responseTraining = CompetitionMahjongPracticePosition.isResponseTraining(challenge.id)
    private val initial = CompetitionMahjongChallengeState(challenge, visibleHand = Collections.unmodifiableList(hand.toList()),
        discardTraining = discardTraining,
        winningTile = when {
            openTile != null -> openTile
            robbingKong -> CompetitionMahjongPracticePosition.ROB_KONG_TILE
            lastWall || lastWallSelfDraw -> CompetitionMahjongPracticePosition.LAST_WALL_TILE
            pungPriority -> CompetitionMahjongPracticePosition.PUNG_PRIORITY_TILE
            winPriority || closestWin -> CompetitionMahjongPracticePosition.WIN_PRIORITY_TILE
            else -> null
        },
        discardFromSeat = when {
            robbingKong -> CompetitionMahjongPracticePosition.ROB_KONG_PAYER
            lastWall -> CompetitionMahjongPracticePosition.LAST_WALL_PAYER
            pungPriority || openTile != null -> 0
            winPriority || closestWin -> CompetitionMahjongPracticePosition.WIN_PRIORITY_PAYER
            else -> null
        },
        flowers = Collections.unmodifiableList(flowers.toList()),
        feedback = when {
            robbingKong -> "请决定是否抢杠和。"
            lastWall -> "牌墙已空，请回应北家的弃牌。"
            lastWallSelfDraw -> "牌墙已空，请选择自摸或打出刚摸到的东风。"
            pungPriority -> "请选择吃牌或过牌。"
            openTile != null || winPriority || closestWin -> "请回应东家的弃牌。"
            challenge.id == CompetitionMahjongPracticePosition.ADDED_KONG_DRAW_ID -> "南家摸到第四张二万，可以把原碰加成杠。"
            CompetitionMahjongPracticePosition.startsWithExposedKong(challenge.id) -> "东家弃二万，请用手中的三张二万直明杠。"
            CompetitionMahjongPracticePosition.kongSequence(challenge.id).isNotEmpty() -> "请暗杠四张二万。"
            discardTraining -> "请选择要打出的手牌。"
            else -> "请选择答案。"
        })
    private var current = initial
    fun state(): CompetitionMahjongChallengeState = current
    fun reset(): CompetitionMahjongChallengeState {
        current = initial
        return current
    }
    fun answer(choiceId: String): CompetitionMahjongChallengeState {
        if (current.completed) return current
        val wait = CompetitionMahjongPracticePosition.waitKind(challenge.id)
        if (wait != null) {
            val selected = requireNotNull(CompetitionMahjongPracticePosition.WaitKind.entries.find { it.key == choiceId })
            if (selected == wait) return confirmWin(selected)
            current = current.copy(attempts = current.attempts + 1,
                feedback = "听法不对。试着重新拆分顺子和将牌，看看还有没有别的和牌。")
            return current
        }
        require(!discardTraining && !responseTraining && !current.kongTraining)
        require(challenge.choices.any { it.id == choiceId }) { "答案不属于当前牌型题" }
        val correct = choiceId == challenge.correctChoiceId
        if (pungPriority) CompetitionMahjongPracticePosition.pungPriority(
            if (correct) CompetitionMahjongRoundActionKind.CHOW else CompetitionMahjongRoundActionKind.PASS,
        )
        current = current.copy(
            attempts = current.attempts + 1,
            selectedChoiceId = choiceId,
            completed = correct,
            feedback = when {
                correct -> challenge.explanation
                pungPriority -> "南家过牌后，西家碰二万并接手出牌。请再试报吃，观察同一张牌有两人认领时如何裁定。"
                challenge.sourceRuleSection != null -> "这项不符合题面条件，请先核对是否听牌，再判断应付罚分。"
                else -> "这项不符合题面条件，请结合番种定义和排斥关系再判断。"
            },
        )
        return current
    }

    internal fun discard(tile: Int): CompetitionMahjongChallengeState {
        require(discardTraining && !current.completed && current.chosenDiscard == null && tile in current.visibleHand)
        val next = CompetitionMahjongPracticePosition.playDiscard(tile, challenge.id)
        current = if (next == null) current.copy(attempts = current.attempts + 1,
            feedback = "按题目给定的摸打继续后无法和牌。请重新选择弃牌。")
        else current.copy(attempts = current.attempts + 1, visibleHand = Collections.unmodifiableList(next.hand),
            chosenDiscard = tile, winningTile = next.tile, discardFromSeat = next.payerSeat,
            flowers = Collections.unmodifiableList(next.flowers.toList()),
            feedback = if (next.payerSeat == null) "三家按题目走完一轮，请确认自摸。" else "请确认点和。")
        return current
    }

    internal fun declareKong(): CompetitionMahjongChallengeState {
        require(current.kongTraining && !current.completed && current.winningTile == null)
        val count = current.declaredKongs + 1
        if (count < current.kongSequence.size) {
            val turn = CompetitionMahjongPracticePosition.kongDraw(challenge.id, declare = true, stopAfter = count)
            current = current.copy(attempts = current.attempts + 1, declaredKongs = count,
                visibleHand = Collections.unmodifiableList(turn.hand),
                feedback = "补牌后凑齐四张相同的牌，请暗杠。")
            return current
        }
        val pending = current.addedKong && !current.awaitingKongResponses
        val turn = CompetitionMahjongPracticePosition.kongDraw(challenge.id, declare = true, holdForResponses = pending)
        current = if (pending) current.copy(attempts = current.attempts + 1, awaitingKongResponses = true,
            feedback = "加杠声明已送出。等待其他三家回应，原碰保留，牌墙尚未补牌。")
        else current.copy(attempts = current.attempts + 1, awaitingKongResponses = false, declaredKongs = current.declaredKongs + 1,
            visibleHand = Collections.unmodifiableList(turn.hand), winningTile = turn.tile,
            feedback = if (current.addedKong) "三家均过，加杠成立。补到东风，请选择自摸。"
                else "${current.kongLabel}后从牌墙尾补到东风。请选择自摸。")
        return current
    }

    internal fun confirmWin(wait: CompetitionMahjongPracticePosition.WaitKind? = null): CompetitionMahjongChallengeState {
        require(wait == CompetitionMahjongPracticePosition.waitKind(challenge.id))
        require((discardTraining || responseTraining || current.kongTraining) && !current.completed)
        val turn = when {
            responseTraining -> applyResponse(CompetitionMahjongRoundActionKind.WIN)
            current.kongTraining -> {
                require(current.winningTile != null)
                CompetitionMahjongPracticePosition.kongDraw(challenge.id, declare = true, settle = true)
            }
            else -> checkNotNull(CompetitionMahjongPracticePosition.playDiscard(
                checkNotNull(current.chosenDiscard), challenge.id, settle = true))
        }
        check(turn.hand == current.visibleHand && turn.tile == current.winningTile &&
            turn.payerSeat == current.discardFromSeat && turn.flowers == current.flowers)
        current = current.copy(completed = true, feedback = challenge.explanation,
            attempts = current.attempts + if (responseTraining || current.kongTraining) 1 else 0,
            roundFan = checkNotNull(turn.totalFan),
            qualifyingFan = turn.qualifyingFan.takeIf { turn.flowers.isNotEmpty() },
            roundDeltas = Collections.unmodifiableList(turn.netScores.toList()))
        return current
    }

    internal fun passClaim(): CompetitionMahjongChallengeState {
        require(responseTraining && !current.completed)
        val turn = applyResponse(CompetitionMahjongRoundActionKind.PASS)
        current = current.copy(attempts = current.attempts + 1,
            roundFan = turn.totalFan.takeIf { closestWin },
            roundDeltas = if (closestWin) Collections.unmodifiableList(turn.netScores.toList()) else emptyList(),
            feedback = when {
                openTile != null -> "过牌后轮到南家摸牌，本题尚未完成。可重新选择点和。"
                robbingKong -> "过牌后，南家完成加杠并补牌。重新选择可练习抢杠和。"
                winPriority -> "南家过牌后，西家碰东风并接手出牌。四席本盘分仍为 0。"
                closestWin -> "南家过牌后，西家以七对点和。可以重新选择点和，观察两家都报和时的裁定。"
                lastWallSelfDraw -> "打出东风后三家均过，本盘流局，四家均为 0 分。可以重新选择自摸。"
                else -> "过牌后本盘流局，四家均为 0 分。重新选择可练习末张点和。"
            })
        return current
    }

    private fun applyResponse(kind: CompetitionMahjongRoundActionKind) = when {
        openTile != null -> CompetitionMahjongPracticePosition.openClaim(challenge.id, kind)
        robbingKong -> CompetitionMahjongPracticePosition.robKong(kind)
        winPriority -> CompetitionMahjongPracticePosition.winPriority(kind)
        closestWin -> CompetitionMahjongPracticePosition.closestWin(kind)
        lastWallSelfDraw -> CompetitionMahjongPracticePosition.lastWallSelfDraw(kind)
        else -> CompetitionMahjongPracticePosition.lastWallClaim(kind)
    }
}

/** Project-authored questions tied to the already verified WMO fan example IDs. */
object CompetitionMahjongChallengeLibrary {
    const val CONTENT_VERSION = 1
    private fun choice(id: String, text: String) = CompetitionMahjongChallengeChoice(id, text)
    private fun challenge(id: String, title: String, theme: CompetitionMahjongChallengeTheme,
                          level: CompetitionMahjongChallengeLevel, prompt: String, correct: String,
                          explanation: String, source: Set<Int>, vararg choices: CompetitionMahjongChallengeChoice) =
        CompetitionMahjongChallenge(id, title, theme, level, prompt, choices.toList(), correct, explanation, source)

    private fun falseWinReview(id: String, title: String, prompt: String, correct: String, explanation: String) =
        CompetitionMahjongChallenge(id, title, CompetitionMahjongChallengeTheme.CONTEXT,
            CompetitionMahjongChallengeLevel.MASTER, prompt, listOf(
                choice("a", "停和，各付 10 分"),
                choice("b", "停和，各付 20 分"),
                choice("c", "允许和牌"),
            ), correct, explanation, emptySet(), sourceRuleSection = "3.11.6")

    val challenges: List<CompetitionMahjongChallenge> = Collections.unmodifiableList(listOf(
        challenge("seven-plus-flowers", "花牌不能补门槛", CompetitionMahjongChallengeTheme.THRESHOLD,
            CompetitionMahjongChallengeLevel.EASY,
            "手牌基本番为7番，另有8张花牌。按竞赛规则能否和牌？", "b",
            "不能。起和门槛只计算花牌以外的番数，7番仍未达到8番。", setOf(81),
            choice("a", "可以，共15番"), choice("b", "不可以，基本番不足8番"), choice("c", "只有自摸才可以")),
        challenge("last-wall-self-draw", "最后一张自摸", CompetitionMahjongChallengeTheme.CONTEXT,
            CompetitionMahjongChallengeLevel.EASY,
            "牌墙最后一张牌由本人摸入并和牌，对应哪项8番番种？", "a",
            "本人摸入牌墙最后一张和牌计妙手回春；海底捞月用于和他人打出的最后一张。", setOf(44, 45),
            choice("a", "妙手回春"), choice("b", "海底捞月"), choice("c", "杠上开花")),
        challenge("edge-wait", "一二等三", CompetitionMahjongChallengeTheme.PATTERN,
            CompetitionMahjongChallengeLevel.EASY,
            "手中一万、二万只等三万完成一二三，等待类型是什么？", "c",
            "一二等三或八九等七属于边张，边张、嵌张、单钓互相排斥。", setOf(77, 78, 79),
            choice("a", "单钓将"), choice("b", "嵌张"), choice("c", "边张")),

        challenge("four-identical-chows", "四副同顺", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.MEDIUM,
            "同一花色四副完全相同的顺子成立一色四同顺时，哪项较低番种不再另计？", "b",
            "一色四同顺按48番计，并排斥一色三同顺等被包含的低番组合。", setOf(14, 23),
            choice("a", "清龙"), choice("b", "一色三同顺"), choice("c", "三色三同顺")),
        challenge("exact-eight", "刚好八番", CompetitionMahjongChallengeTheme.THRESHOLD,
            CompetitionMahjongChallengeLevel.MEDIUM,
            "碰碰和6番、单钓将1番，再有一副幺九刻1番，且无花牌。是否达到起和门槛？", "a",
            "三项合计8个基本番，正好达到竞赛规则的起和门槛。", setOf(49, 73, 79),
            choice("a", "达到，正好8番"), choice("b", "未达到，必须超过8番"), choice("c", "只有庄家达到")),
        challenge("concealed-self-draw", "门清自摸", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.MEDIUM,
            "没有吃、碰、明杠，最终自摸成和。应计哪项4番番种，并不再分别计门前清和自摸？", "c",
            "门清自摸计不求人4番，包含门前清与自摸的含义，不重复叠加。", setOf(56, 62, 80),
            choice("a", "门前清"), choice("b", "自摸"), choice("c", "不求人")),

        challenge("seven-pairs-exclusion", "七对的排斥", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.HARD,
            "标准七对成立并以一张牌补成最后一对时，下列哪项不因等待形状再另计？", "a",
            "七对按24番计，排斥单钓将，也不另计门前清。", setOf(19, 62, 79),
            choice("a", "单钓将"), choice("b", "花牌"), choice("c", "和绝张")),
        challenge("seven-honors-unconnected", "七星不靠", CompetitionMahjongChallengeTheme.PATTERN,
            CompetitionMahjongChallengeLevel.HARD,
            "七种字牌齐全，并配合三色147、258、369中互不相连的序数牌，形成哪项24番特殊和型？", "b",
            "七种字牌齐全的特殊不靠结构为七星不靠；普通全不靠只有12番。", setOf(20, 34),
            choice("a", "十三幺"), choice("b", "七星不靠"), choice("c", "全不靠")),
        challenge("robbing-fourth", "抢第四张加杠", CompetitionMahjongChallengeTheme.CONTEXT,
            CompetitionMahjongChallengeLevel.HARD,
            "他家用全场可见的第四张牌加杠，你在抢杠窗口和牌。主要8番上下文番种是什么？", "c",
            "加杠牌被抢和计抢杠和；同一张虽是第四张，不再另计和绝张。", setOf(47, 58),
            choice("a", "杠上开花"), choice("b", "和绝张"), choice("c", "抢杠和")),

        challenge("four-wind-pungs", "四风齐刻", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.MASTER,
            "东南西北四组刻子同时成立大四喜时，哪组低番项目都不再另计？", "a",
            "大四喜88番包含三风刻、碰碰和及相关风刻，不重复累计这些低番。", setOf(1, 38, 49, 60, 61, 73),
            choice("a", "三风刻、碰碰和及风刻"), choice("b", "七对与门前清"), choice("c", "清一色与无字")),
        challenge("four-kongs", "四组杠", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.MASTER,
            "和牌结构中共有四组杠，计四杠88番后，下列哪组被包含番种不再另计？", "b",
            "四杠排斥三杠、双明杠和明杠等按杠数拆分的低番项目。", setOf(5, 17, 57, 74),
            choice("a", "全带幺与幺九刻"), choice("b", "三杠、双明杠与明杠"), choice("c", "自摸与不求人")),
        challenge("nine-gates", "九莲宝灯", CompetitionMahjongChallengeTheme.PATTERN,
            CompetitionMahjongChallengeLevel.MASTER,
            "门清同一花色具1112345678999，再以该花色任一序数牌成和，对应哪项88番和型？", "c",
            "这一门清同花色基础结构为九莲宝灯，按88番计。", setOf(4, 22),
            choice("a", "清龙"), choice("b", "连七对"), choice("c", "九莲宝灯")),
        challenge(CompetitionMahjongPracticePosition.PUZZLE_ID, "七对起手", CompetitionMahjongChallengeTheme.PATTERN,
            CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家，摸完起手牌。根据当前手牌，选择能成立的和牌方式。", "a",
            "Native 裁定自摸成立，七对计 24 番，已达到八番起和门槛。", setOf(19),
            choice("a", "自摸，七对"), choice("b", "自摸，碰碰和"), choice("c", "不能和牌，继续出牌")),
        challenge(CompetitionMahjongPracticePosition.DISCARD_PUZZLE_ID, "留东听七对", CompetitionMahjongChallengeTheme.PATTERN,
            CompetitionMahjongChallengeLevel.MASTER,
            "打出一张牌，保留六对及一张东风。本题中三家依次摸切，过一轮后轮到你摸牌。", "",
            "七对自摸成立，七对计 24 番。", setOf(19)),
        challenge(CompetitionMahjongPracticePosition.NINE_GATES_PUZZLE_ID, "九莲宝灯怎样计番", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.MASTER,
            "东家起手自摸同色五，牌面已成九莲宝灯。根据新版计分，这手牌还可计不求人或幺九刻吗？", "b",
            "九莲宝灯计 88 番，可以加计不求人 4 番。幺九刻已被九莲宝灯包含。", setOf(4, 56, 73),
            choice("a", "可加计幺九刻"), choice("b", "可加计不求人"), choice("c", "两项均可加计")),
        challenge(CompetitionMahjongPracticePosition.ALL_GREEN_PUZZLE_ID, "绿一色还可计混一色", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.MASTER,
            "当前手牌由二三四条、六条刻、八条刻、发刻和三条将组成，起手自摸三条。计绿一色后，还能加计哪项花色番？", "a",
            "绿一色计 88 番。本题有发且其余都是条子，可以加计混一色 6 番，不能计清一色。", setOf(3, 22, 50),
            choice("a", "混一色 6 番"), choice("b", "清一色 24 番"), choice("c", "两项都不计")),
        challenge(CompetitionMahjongPracticePosition.TERMINALS_PUZZLE_ID, "清幺九的两组双同刻", CompetitionMahjongChallengeTheme.EXCLUSION,
            CompetitionMahjongChallengeLevel.MASTER,
            "当前手牌有一万、九万、一条、九条四副暗刻，以一筒作将起手自摸。清幺九成立后，两组独立的双同刻如何计？", "c",
            "清幺九计 64 番。一万与一条、九万与九条分别组成双同刻，各计 2 番，共 4 番。碰碰和、全带幺、幺九刻和无字不重复计。", setOf(8, 49, 55, 65, 73, 76),
            choice("a", "被清幺九包含，不计"), choice("b", "只能计一组，共 2 番"), choice("c", "两组分别计，共 4 番")),
        challenge(CompetitionMahjongPracticePosition.ORPHANS_DISCARD_ID, "留十三种幺九字", CompetitionMahjongChallengeTheme.PATTERN,
            CompetitionMahjongChallengeLevel.MASTER,
            "你摸完起手牌。请选择一张弃牌，保留十三种不同的幺九牌和字牌。其他三家按题目逐次摸切，过一轮后轮到你自摸。", "",
            "十三种幺九字牌齐全，自摸白板成对，原生裁定十三幺计 88 番。", setOf(7)),
        challenge(CompetitionMahjongPracticePosition.PURE_STRAIGHT_DISCARD_ID, "留万子成清龙",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "打一张牌，保留万子的一至九和一二三条。其他三家依次摸切，一轮后轮到你摸牌。", "",
            "万子的一二三、四五六、七八九各为一副顺子，自摸五筒成将，原生裁定清龙计 16 番。", setOf(28)),
        challenge(CompetitionMahjongPracticePosition.MIXED_TRIPLE_CHOW_DISCARD_ID, "留三色同顺",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "打一张牌，保留万、筒、条各一副一二三顺子。其他三家依次摸切，一轮后轮到你摸牌。", "",
            "万、筒、条各有一二三顺子，自摸东风成将，原生裁定三色三同顺计 8 番。", setOf(41)),
        challenge(CompetitionMahjongPracticePosition.FOUR_CONCEALED_CLAIM_ID, "四暗刻点和",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你是东家。打出一张牌，保留手中的四副暗刻。南家下一手摸切，观察南家的弃牌能否成将。", "",
            "四副暗刻已在手中，南家打出的东风组成将牌，四暗刻计 64 番。三家各付 8 分，南家另付本盘总番。", setOf(12)),
        falseWinReview(CompetitionMahjongPracticePosition.WRONG_TILE_ID, "听东误报南",
            "你坐东家，手中六对加一张东风。南家打出南风，你误报和牌。裁判如何处理？", "a",
            "手牌已听东，南风不能完成七对。本盘停和，三家各得 10 分，东家共付 30 分。"),
        falseWinReview(CompetitionMahjongPracticePosition.NOT_READY_ID, "未听却报和",
            "你坐东家，眼前的十三张手牌还未听牌。南家打出南风，你误报和牌。裁判如何处理？", "b",
            "报和时还未听牌。本盘停和，三家各得 20 分，东家共付 60 分。"),
        challenge(CompetitionMahjongPracticePosition.ROB_KONG_ID, "实战抢杠和",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐西家，十三幺听红中。南家已经碰过红中，摸到第四张后宣布加杠。请选择如何回应。", "",
            "红中补齐十三幺。抢杠和计 8 番，和绝张不叠加。南家原碰保留，本盘直接结算。", setOf(7, 47, 58)),
        challenge(CompetitionMahjongPracticePosition.TRIPLE_PUNG_DISCARD_ID, "保留三色五刻",
            CompetitionMahjongChallengeTheme.EXCLUSION, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。请保留三种花色的五刻和一张南风，打出多余的一张。其他三家依次摸切后轮到你摸牌。", "",
            "南风作将，三同刻计 16 番。同组三副刻子已用于三同刻，双同刻不重复计。", setOf(32, 65)),
        challenge(CompetitionMahjongPracticePosition.FLOWER_REPLACEMENT_ID, "连补两花后自摸",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。保留万、筒、条各一副一二三顺子和一张东风。打出多余的牌并观察补花后的摸牌。", "",
            "从牌墙尾连续补花后摸到东风，自摸成和。两张花牌在和牌后各加 1 分，不计入起和，也不算杠上开花。",
            setOf(41, 46, 81)),
        challenge(CompetitionMahjongPracticePosition.LAST_WALL_CLAIM_ID, "牌墙末张点和",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。北家摸完牌墙后打出东风，你手中只缺一张东风作将。请选择点和或过牌。", "",
            "东风成将，海底捞月计 8 番。三家各付底分 8，北家另付本盘总番。", setOf(44, 45)),
        challenge(CompetitionMahjongPracticePosition.LAST_WALL_SELF_DRAW_ID, "牌墙末张自摸",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐北家，摸到牌墙最后一张东风，可以组成将牌。请选择自摸或打出东风。", "",
            "东风成将，妙手回春计 8 番。三家各付底分 8 和本盘总番。", setOf(44, 45)),
        challenge(CompetitionMahjongPracticePosition.CONCEALED_KONG_DRAW_ID, "暗杠后补牌自摸",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家，手中有四张二万。先暗杠二万，再看从牌墙尾补到的牌能否成和。", "",
            "暗杠后补到东风成将。暗杠计 2 番，杠上开花计 8 番，自摸 1 番不重复计。三家各付底分和本盘总番。", setOf(46, 67, 80)),
        challenge(CompetitionMahjongPracticePosition.EXPOSED_KONG_DRAW_ID, "直明杠后补牌自摸",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐南家，手中有三张二万。认领东家打出的二万组成直明杠，再看牌墙尾的补牌。", "",
            "直明杠后补到东风成将。杠上开花计 8 番，三家各付底分和本盘总番。东家打出的是杠牌，和牌是南家自摸。", setOf(46, 74, 80)),
        challenge(CompetitionMahjongPracticePosition.ADDED_KONG_DRAW_ID, "无人抢杠后补牌自摸",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐南家，已有一副二万碰牌。摸到第四张二万后声明加杠，待三家回应再补牌。", "",
            "三家过牌后加杠才成立。补到东风成将，杠上开花计 8 番，自摸 1 番不重复计。", setOf(46, 47, 74, 80)),
        falseWinReview(CompetitionMahjongPracticePosition.BELOW_MINIMUM_ID, "成牌却不足八番",
            "你坐东家，手中有四副暗顺和一张南风。南家打出南风，你报和。裁判如何处理？", "a",
            "南风成将，门前清 2 番加单钓将 1 番，共 3 番。本盘停和，三家各得 10 分，东家共付 30 分。"),
        challenge(CompetitionMahjongPracticePosition.FULL_FLUSH_DISCARD_ID, "舍字牌成清一色",
            CompetitionMahjongChallengeTheme.EXCLUSION, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。请打一张牌，留下全是万子的四副顺子和一张将牌。其他三家依次摸切，一轮后由你摸牌。", "",
            "自摸九万成将，清一色计 24 番，缺一门与无字均不重复计。", setOf(22, 75, 76)),
        challenge(CompetitionMahjongPracticePosition.MIXED_STRAIGHT_DISCARD_ID, "留三门顺子成花龙",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。打掉一张多余的字牌，保留一二三万、四五六条、七八九筒和南风单骑。", "",
            "自摸南风成将，三门顺子连成一至九，花龙计 8 番。", setOf(39)),
        challenge(CompetitionMahjongPracticePosition.REVERSIBLE_DISCARD_ID, "去掉万子后推不倒",
            CompetitionMahjongChallengeTheme.EXCLUSION, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。请选择一张弃牌，保留可倒置的条、筒和白板，再留一张九条作将。", "",
            "自摸九条成将，推不倒计 8 番，缺一门不重复计。", setOf(40, 75)),
        challenge(CompetitionMahjongPracticePosition.ALL_TYPES_DISCARD_ID, "五门齐靠不求人达到起和",
            CompetitionMahjongChallengeTheme.THRESHOLD, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。打一张牌，保留三门顺子、东风刻子和红中单骑，等待这一轮的摸牌。", "",
            "自摸红中后，五门齐 6 番，不求人 4 番，已达到八番起和。", setOf(52, 56)),
        CompetitionMahjongChallenge(
            CompetitionMahjongPracticePosition.PUNG_PRIORITY_ID, "碰牌优先于吃牌",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐南家，东家打出二万。试着用手里的一万、三万报吃，观察同一张牌有人报碰时由谁出牌。",
            listOf(choice("a", "吃一二三万"), choice("b", "过牌")), "a",
            "南家合法报吃。西家碰二万优先，由西家接手出牌。南家的暗牌保持原样。",
            emptySet(), sourceRuleSection = "3.6.7",
        ),
        CompetitionMahjongChallenge(
            CompetitionMahjongPracticePosition.WIN_PRIORITY_ID, "和牌优先于碰牌",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐南家，东家打出东风，西家报碰。观察自己的手牌，选择点和或过牌。", emptyList(), "",
            "南家以七对点和。和牌优先，西家的碰牌没有成立。", setOf(19), sourceRuleSection = "3.7.1",
        ),
        CompetitionMahjongChallenge(
            CompetitionMahjongPracticePosition.CLOSEST_WIN_ID, "多人报和按座次裁定",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐南家，东家打出东风，西家已报和。观察自己的手牌，选择点和或过牌。", emptyList(), "",
            "南家以七对点和。本盘有两家合法报和，由行牌顺序更靠近东家的南家得分。",
            setOf(19), sourceRuleSection = "3.7.2（4）",
        ),
        challenge(CompetitionMahjongPracticePosition.SHIFTED_PAIRS_DISCARD_ID, "留筒子连七对",
            CompetitionMahjongChallengeTheme.EXCLUSION, CompetitionMahjongChallengeLevel.MASTER,
            "打掉多余的一张牌，保留二至七筒六副对子和一张八筒。其他三家依次摸切，再轮到你摸牌。", "",
            "自摸八筒后组成同色连续七对，连七对计 88 番。七对、清一色和单钓将不再另计。",
            setOf(6, 19, 22, 62, 75, 76, 79)),
        challenge(CompetitionMahjongPracticePosition.GREATER_HONORS_DISCARD_ID, "留七星不靠的一张听牌",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留二五八万、三六九条、一筒和六种字牌，打一张多余的牌，等待一轮后的摸牌。", "",
            "自摸白板后七种字牌齐全，序数牌符合三色组合龙，七星不靠计 24 番。全不靠和五门齐不再另计。",
            setOf(20, 34, 52, 62, 79)),
        challenge(CompetitionMahjongPracticePosition.DOUBLE_DRAGON_DISCARD_ID, "留两门双龙会",
            CompetitionMahjongChallengeTheme.EXCLUSION, CompetitionMahjongChallengeLevel.MASTER,
            "打一张多余的字牌，保留条、筒各一副一二三和七八九，以及一张五万。", "",
            "自摸五万作将，三色双龙会计 16 番。平和、喜相逢、老少副和无字不再另计。",
            setOf(29, 63, 70, 72, 76)),
        challenge(CompetitionMahjongPracticePosition.ALL_BIG_DISCARD_ID, "留高张做全大",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留七、八、九组成的顺子和刻子，留一张八筒等作将。该打哪一张？", "",
            "打五万，自摸八筒成将。全大计 24 番，大于五和无字不再另计。", setOf(25, 36, 76)),
        challenge(CompetitionMahjongPracticePosition.ALL_MIDDLE_DISCARD_ID, "留中张做全中",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "要让和牌里的每张牌都在四到六之间，哪张牌不能留？", "",
            "打一条，自摸五万成将。全中计 24 番，断幺和无字不再另计。", setOf(26, 68, 76)),
        challenge(CompetitionMahjongPracticePosition.ALL_SMALL_DISCARD_ID, "留低张做全小",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留两副一二三筒、一万刻和三万刻，留二条等作将。该打哪一张？", "",
            "打七筒，自摸二条成将。全小计 24 番，小于五和无字不再另计。", setOf(27, 37, 76)),
        challenge(CompetitionMahjongPracticePosition.ALL_FIVES_DISCARD_ID, "每副牌都带五",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "三门顺子、刻子和将牌都要带五。手里的四张五万能分给哪两副牌？该打哪张？", "",
            "打一万，自摸五条成将。一张五万配三四万，另三张五万成刻。全带五计 16 番，不再计断幺。",
            setOf(31, 68)),
        challenge(CompetitionMahjongPracticePosition.UPPER_FOUR_DISCARD_ID, "留六至九做大于五",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留三门六七八顺子、九万刻和一张七筒作将。哪张牌不在六到九之间？", "",
            "打一条，自摸七筒成将。有六就不算全大。大于五计 12 番，不再计无字。", setOf(36, 76)),
        challenge(CompetitionMahjongPracticePosition.LOWER_FOUR_DISCARD_ID, "留一至四做小于五",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留三门二三四顺子、一条刻和一张三万作将。哪张牌不在一到四之间？", "",
            "打九筒，自摸三万成将。有四就不算全小。小于五计 12 番，不再计无字。", setOf(37, 76)),
        challenge(CompetitionMahjongPracticePosition.LITTLE_DRAGONS_DISCARD_ID, "留白板做小三元",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "红中和发财各有一刻。保留两副顺子，等第三种箭牌成将，该打哪张？", "",
            "打九筒，自摸白板成将。两副箭刻加另一种箭牌作将，小三元计 64 番，不另计双箭刻和箭刻。",
            setOf(10, 54, 59)),
        challenge(CompetitionMahjongPracticePosition.BIG_DRAGONS_DISCARD_ID, "三副箭刻做大三元",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "中、发、白都已成刻。保留筒子顺子，等五条成将，该打哪张？", "",
            "打一万，自摸五条成将。三种箭牌都成刻，大三元计 88 番，不另计双箭刻和箭刻。",
            setOf(2, 54, 59)),
        challenge(CompetitionMahjongPracticePosition.LITTLE_WINDS_DISCARD_ID, "留北风做小四喜",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "东、南、西各有一刻。要让第四种风牌作将，哪张条子不属于顺子？", "",
            "打九条，自摸北风成将。三副风刻加第四种风牌作将，小四喜计 64 番，不另计三风刻。",
            setOf(9, 38)),
        challenge(CompetitionMahjongPracticePosition.MIXED_SHIFT_DISCARD_ID, "三门顺子步步高",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "找出万、条、筒各一副顺子，起点依次是二、三、四。保留红中刻子和东风，该打哪张？", "",
            "打九筒，自摸东风成将。三色三步高计 6 番，配合箭刻达到八番。", setOf(51, 59)),
        challenge(CompetitionMahjongPracticePosition.PURE_SHIFT_DISCARD_ID, "同门顺子步步高",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "万子中有二三四、三四五、四五六三副顺子。保留红中刻子，等八筒作将，该打哪张？", "",
            "打东风，自摸八筒成将。三副万子顺子的起点逐次加一，一色三步高计 16 番。", setOf(30)),
        challenge(CompetitionMahjongPracticePosition.FOUR_SHIFT_DISCARD_ID, "四副顺子连成阶梯",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "用万子组成起点为一、二、三、四的四副顺子，留六条等作将，该打哪张？", "",
            "打白板，自摸六条成将。一色四步高计 32 番，不另计一色三步高、连六和老少副。", setOf(16, 30, 71, 72)),
        challenge(CompetitionMahjongPracticePosition.MIXED_PUNGS_DISCARD_ID, "三门刻子连升",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "二万、三条、四筒各有一刻，另有五六七条。留东风作将，该打哪张？", "",
            "打白板，自摸东风成将。三门刻子的数字依次加一，三色三节高计 8 番。", setOf(42)),
        challenge(CompetitionMahjongPracticePosition.PURE_PUNGS_DISCARD_ID, "一门三刻连升",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "二万、三万、四万各三张，另有五六七条。留七筒作将，该打哪张？", "",
            "打东风，自摸七筒成将。一色三节高计 24 番，同组牌不再计一色三同顺。", setOf(24, 23)),
        challenge(CompetitionMahjongPracticePosition.FOUR_PUNGS_DISCARD_ID, "一门四刻连升",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "万子从二到五各有三张，留六条作将，该打哪张？", "",
            "打红中，自摸六条成将。一色四节高计 48 番，不另计一色三同顺、一色三节高和碰碰和。", setOf(15, 23, 24, 49)),
        challenge(CompetitionMahjongPracticePosition.HONOR_SETS_DISCARD_ID, "四刻与将全用字牌",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "南风、西风、红中、发财各有三张，保留东风作将，该打哪张？", "",
            "打五筒，自摸东风成将。字一色计 64 番，不另计碰碰和、全带幺和幺九刻。", setOf(11, 49, 55, 73)),
        challenge(CompetitionMahjongPracticePosition.OUTSIDE_SETS_DISCARD_ID, "幺九与字牌成刻",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留一万、九条、东风和红中四副刻子，等九筒作将，该打哪张？", "",
            "打五条，自摸九筒成将。混幺九计 32 番，不另计碰碰和、全带幺和幺九刻。", setOf(18, 49, 55, 73)),
        challenge(CompetitionMahjongPracticePosition.EVEN_SETS_DISCARD_ID, "偶数牌成刻",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "二万、四条、六筒、八筒各有三张。要让将牌也是偶数牌，该打哪张？", "",
            "打东风，自摸六条成将。全双刻计 24 番，不另计碰碰和、断幺和无字。", setOf(21, 49, 68, 76)),
        challenge(CompetitionMahjongPracticePosition.HIDDEN_SETS_DISCARD_ID, "三副暗刻配一顺",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留二万、五条、八筒三副暗刻和一二三万顺子，等东风作将，该打哪张？", "",
            "打白板，自摸东风成将。三暗刻计 16 番，不另计双暗刻。四张二万分作一刻和一顺，四归一计 2 番。", setOf(33, 64, 66)),
        challenge(CompetitionMahjongPracticePosition.TWIN_DRAGON_DISCARD_ID, "同门两对老少副",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "条子的一二三和七八九各有两副，保留五条作将，该打哪张？", "",
            "打东风，自摸五条成将。一色双龙会计 64 番，不另计七对、清一色、平和、一般高、老少副和无字。", setOf(13, 19, 22, 63, 69, 72, 76)),
        challenge(CompetitionMahjongPracticePosition.KNITTED_DRAGON_DISCARD_ID, "三门交错成龙",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "万子一四七、条子二五八、筒子三六九配东风刻子。留红中作将，该打哪张？", "",
            "打白板，自摸红中成将。三门各取一组间隔为三的数牌，合齐一至九，组合龙计 12 番。", setOf(35)),
        challenge(CompetitionMahjongPracticePosition.DOUBLE_HIDDEN_DISCARD_ID, "两副刻子不碰出",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留红中、发财两副暗刻，另有一二三万和四五六条，留东风作将，该打哪张？", "",
            "打九筒，自摸东风成将。两副刻子均未碰出，双暗刻计 2 番。", setOf(66)),
        challenge(CompetitionMahjongPracticePosition.MATCHING_CHOW_DISCARD_ID, "同门同数两顺",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留两副二三四万、一副四五六条和红中刻子，等东风作将，该打哪张？", "",
            "打白板，自摸东风成将。两副二三四万花色和数字相同，一般高计 1 番。", setOf(69)),
        challenge(CompetitionMahjongPracticePosition.DOUBLE_KONG_ID, "连开两副暗杠",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。暗杠二万后，观察补牌是否能再开一杠。", "",
            "双暗杠计 8 番，不另计暗杠和双暗刻。再补东风成将，杠上开花计 8 番，不另计自摸。",
            setOf(48, 46, 66, 67, 74, 80)),
        challenge(CompetitionMahjongPracticePosition.CHICKEN_ID, "没有其他番种能和吗",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万，七八筒可等六筒或九筒。东家打出六筒，能否点和？", "",
            "已吃牌，非门前清。两面听牌，北风作将，未形成其他番种。无番和计 8 番。", setOf(43)),
        challenge(CompetitionMahjongPracticePosition.MELDED_ID, "四组副露等将牌",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万，碰五条、八筒和红中，只留一张南风。东家打出南风，能否点和？", "",
            "全求人计 6 番，五门齐计 6 番，红中箭刻计 2 番。单钓将不重复计。", setOf(53, 52, 59, 79)),
        challenge(CompetitionMahjongPracticePosition.EDGE_CLAIM_ID, "八九万等哪一张",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万。东家打七万，选出正确的听法点和。", "",
            "八九万只等七万，边张计 1 番。三色三同顺 8 番，全带幺 4 番，老少副 1 番。", setOf(41, 55, 72, 77)),
        challenge(CompetitionMahjongPracticePosition.CLOSED_CLAIM_ID, "七九万之间",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万。东家打八万，选出正确的听法点和。", "",
            "七九万只等中间的八万，嵌张计 1 番。三色三同顺 8 番，全带幺 4 番，老少副 1 番。", setOf(41, 55, 72, 78)),
        challenge(CompetitionMahjongPracticePosition.PAIR_CLAIM_ID, "顺子齐了还缺什么",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万。东家打东风，选出正确的听法点和。", "",
            "四副顺子已齐，只等东风作将，单钓计 1 番。三色三同顺 8 番，全带幺 4 番，老少副 1 番。", setOf(41, 55, 72, 79)),
        challenge(CompetitionMahjongPracticePosition.MULTI_EDGE_ID, "八万与三张九万",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万。东家打七万，选出正确的听法点和。", "",
            "七万补七八九万，八万也能作将配九万刻子。听七万、八万，不计边张。三色三同顺 8 番，全带幺 4 番，平和 2 番，老少副 1 番。", setOf(41, 55, 63, 72, 77)),
        challenge(CompetitionMahjongPracticePosition.MULTI_MIDDLE_ID, "七万与三张九万",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万。东家打八万，选出正确的听法点和。", "",
            "八万补七八九万，七万也能作将配九万刻子。听七万、八万，不计嵌张。三色三同顺 8 番，全带幺 4 番，平和 2 番，老少副 1 番。", setOf(41, 55, 63, 72, 78)),
        challenge(CompetitionMahjongPracticePosition.MULTI_PAIR_ID, "七八万与一对九万",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "南家已吃一二三万。东家打九万，选出正确的听法点和。", "",
            "九万作将，六万也能补六七八万，留下九万作将。听六万、九万，不计单钓。三色三同顺 8 番，全带幺 4 番，平和 2 番，老少副 1 番。", setOf(41, 55, 63, 72, 79)),
        challenge(CompetitionMahjongPracticePosition.BIG_WINDS_DISCARD_ID, "四副风刻做大四喜",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "东南西北各有一刻。留下五条等将，该打哪张？", "",
            "打九筒，自摸五条成将。大四喜计 88 番，不另计三风刻、碰碰和、圈风刻、门风刻和幺九刻。",
            setOf(1, 38, 49, 60, 61, 73)),
        challenge(CompetitionMahjongPracticePosition.GREEN_DISCARD_ID, "留下绿色的条子",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "二三四条可成顺，六条、八条和发财都成刻。要保留绿一色，该打哪张？", "",
            "打东风，自摸二条成将。绿一色计 88 番。手牌含发财和条子，混一色另计 6 番，不另计缺一门。",
            setOf(3, 50, 75)),
        challenge(CompetitionMahjongPracticePosition.TERMINALS_DISCARD_ID, "两组双同刻",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "万、条的一和九各成刻。要留一筒作将并做清幺九，该打哪张？", "",
            "打红中，自摸一筒成将。清幺九计 64 番。两组双同刻共 4 番，不另计碰碰和、全带幺、幺九刻和无字。",
            setOf(8, 65, 49, 55, 73, 76)),
        challenge(CompetitionMahjongPracticePosition.GATES_FIVE_DISCARD_ID, "九莲听风",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留一万到九万都能和的听牌结构，该打哪张？", "",
            "打东风，自摸五万。九莲宝灯计 88 番，另计不求人 4 番、双暗刻 2 番，不另计清一色和幺九刻。",
            setOf(4, 56, 66, 22, 73)),
        challenge(CompetitionMahjongPracticePosition.FOUR_CHOWS_DISCARD_ID, "四顺归中",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "二、三、四条各有四张，想用红中作将保留四副相同的顺子，该打哪张？", "",
            "打东风，自摸红中成将。一色四同顺计 48 番，不另计一色三同顺、一般高和四归一。",
            setOf(14, 23, 69, 64)),
        challenge(CompetitionMahjongPracticePosition.GATES_ONE_DISCARD_ID, "九莲再添一万",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留九面听，等第四张一万。哪张牌不能留？", "",
            "打红中，自摸一万。九莲宝灯计 88 番，另计清龙 16 番、四归一 2 番，不另计清一色和幺九刻。",
            setOf(4, 28, 64, 22, 73)),
        challenge(CompetitionMahjongPracticePosition.LESSER_HONORS_DISCARD_ID, "六字散星",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留三色错位的序数牌，等白板补齐第六种字牌。哪张多余？", "",
            "打三万，自摸白板。全不靠计 12 番。只有六种字牌，不是七星不靠，也不另计五门齐。",
            setOf(34, 20, 52)),
        challenge(CompetitionMahjongPracticePosition.THREE_WINDS_DISCARD_ID, "风起三方",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "已有东南西三副刻子，保留一二三万和五筒。该打哪张？", "",
            "打九条，自摸五筒成将。三风刻计 12 番。将牌不是北风，不计小四喜。",
            setOf(38, 9)),
        challenge(CompetitionMahjongPracticePosition.TWO_DRAGONS_DISCARD_ID, "双箭留将",
            CompetitionMahjongChallengeTheme.PATTERN, CompetitionMahjongChallengeLevel.MASTER,
            "保留红中和发财两副刻子，等五条作将。该打哪张？", "",
            "打东风，自摸五条成将。双箭刻计 6 番，不再分别计箭刻。将牌不是白板，不计小三元。",
            setOf(54, 59, 10)),
        challenge(CompetitionMahjongPracticePosition.TRIPLE_KONG_ID, "三杠连开",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。暗杠二万，留意每次补牌能否组成新的暗杠。保留一二三条。", "",
            "三杠计 32 番。本题三副全是暗杠，另计三暗刻 16 番，不再计双暗杠或暗杠。补东风成将，杠上开花计 8 番。", setOf(17, 48, 67, 46, 33)),
        challenge(CompetitionMahjongPracticePosition.FOUR_KONG_ID, "四杠成局",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐东家。从二万开始，依次声明四副暗杠，最后补牌配成将。", "",
            "四杠计 88 番。本题四副全是暗杠，另计四暗刻 64 番，不再计三杠、双暗杠或暗杠。补东风成将，杠上开花计 8 番，不另计自摸。", setOf(5, 12, 17, 48, 67, 46, 80)),
        challenge(CompetitionMahjongPracticePosition.MIXED_TRIPLE_KONG_ID, "一明两暗",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐南家。用东家打出的二万开直明杠，再观察补牌能组成几副暗杠。", "",
            "三杠计 32 番。五条和七筒另计双暗杠 8 番，不重复计双暗刻、暗杠和明杠。补东风成将，杠上开花计 8 番。",
            setOf(17, 48, 66, 67, 74, 46)),
        challenge(CompetitionMahjongPracticePosition.MIXED_FOUR_KONG_ID, "一明三暗",
            CompetitionMahjongChallengeTheme.CONTEXT, CompetitionMahjongChallengeLevel.MASTER,
            "你坐南家。先用东家的二万开直明杠，再连续暗杠。注意和全暗的四杠有什么不同。", "",
            "四杠计 88 番。二万是明杠，另三副暗杠计三暗刻 16 番，不计四暗刻或双暗杠。补东风成将，杠上开花计 8 番。",
            setOf(5, 74, 33, 12, 48, 46)),
    ))

    init {
        require(challenges.map { it.id }.toSet().size == challenges.size)
        require(CompetitionMahjongChallengeLevel.entries.all { level -> challenges.any { it.level == level } })
        require(CompetitionMahjongChallengeTheme.entries.all { theme -> challenges.any { it.theme == theme } })
    }

    fun challenge(id: String): CompetitionMahjongChallenge? = challenges.firstOrNull { it.id == id }
}
