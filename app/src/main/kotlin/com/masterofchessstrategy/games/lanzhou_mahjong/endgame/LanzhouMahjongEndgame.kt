package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongMeldKind
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.games.lanzhou_mahjong.applyLanzhouPracticeAction
import com.masterofchessstrategy.games.lanzhou_mahjong.fixedLanzhouPracticeRound
import com.masterofchessstrategy.games.lanzhou_mahjong.withLanzhouPracticeRound

internal enum class LanzhouMahjongEndgameTheme(val id: String, val title: String) {
    DISCARD_WIN("discard-win", "接牌点炮"),
    SEVEN_PAIRS("seven-pairs", "七对自摸"),
    KONG_DRAW("kong-draw", "杠上开花"),
    READY("ready", "报听"),
    ROB_KONG("rob-kong", "抢杠胡"),
    LAST_TILE("last-tile", "捉老鼠"),
}

internal enum class LanzhouMahjongEndgame(
    val id: String,
    val title: String,
    val goal: String,
    val theme: LanzhouMahjongEndgameTheme,
) {
    DISCARD_WIN("discard-win", "接住南家弃牌", "你是东家。判断能否接南家打出的牌，完成点炮胡。",
        LanzhouMahjongEndgameTheme.DISCARD_WIN),
    SEVEN_PAIRS("seven-pairs", "七对自摸", "你是东家。选一张手牌打出，等下一轮摸牌后尝试以七对自摸。",
        LanzhouMahjongEndgameTheme.SEVEN_PAIRS),
    EXPOSED_KONG("exposed-kong", "明杠补牌", "你是东家。回应南家弃牌，争取从牌墙尾补牌并杠上开花。",
        LanzhouMahjongEndgameTheme.KONG_DRAW),
    ADDED_KONG("added-kong", "续杠补成对", "你已经碰牌，再摸到最后一张同牌。找出能续杠的牌，等其他三席过牌后补牌自摸。",
        LanzhouMahjongEndgameTheme.KONG_DRAW),
    READY_WIN("ready-win", "报听原张打出", "选一张牌打出并报听。下一轮若不能胡，只能打出刚摸到的牌，争取报听自摸。",
        LanzhouMahjongEndgameTheme.READY),
    CONCEALED_KONG("concealed-kong", "暗杠补张", "从手牌中找出四张相同的牌暗杠，争取从牌墙尾补牌自摸。",
        LanzhouMahjongEndgameTheme.KONG_DRAW),
    ROB_KONG("rob-kong", "截住南家续杠", "南家已碰四条，正用第四张四条续杠。判断东家能否抢杠胡。",
        LanzhouMahjongEndgameTheme.ROB_KONG),
    READY_ROB_KONG("ready-rob-kong", "报听后抢杠", "先打出一张牌报听。南家续杠时，判断这张牌是否正是你的等张。",
        LanzhouMahjongEndgameTheme.ROB_KONG),
    READY_SEVEN_PAIRS("ready-seven-pairs", "报听七对", "先弃一张牌报听七对。摸到不成对的牌时遵守报听限制，再等自摸。",
        LanzhouMahjongEndgameTheme.SEVEN_PAIRS),
    READY_CLAIM("ready-claim", "报听接炮", "打出一张牌报听。南家出牌后，判断是否能用这张牌补成顺子胡牌。",
        LanzhouMahjongEndgameTheme.DISCARD_WIN),
    READY_PAIRS_CLAIM("ready-pairs-claim", "七对接炮", "保留六对，打出一张牌报听。判断南家的弃牌能否补齐最后一对。",
        LanzhouMahjongEndgameTheme.DISCARD_WIN),
    THREE_SIDED("three-sided", "三面听接炮", "保留三至七条的连张，打出一张牌报听。判断南家的弃牌能否组成两副顺子。",
        LanzhouMahjongEndgameTheme.DISCARD_WIN),
    READY_KONG("ready-kong", "报听后看等张", "选牌报听。摸到第四张一万后，判断暗杠会不会改变等张，能杠就杠。", LanzhouMahjongEndgameTheme.READY),
    KEEP_WAITS("keep-waits", "再看第四张", "万子换了两张。先报听，再判断能否保留全部等张，能杠就杠。", LanzhouMahjongEndgameTheme.READY),
    LAST_PAIRS("last-pairs", "末巡凑七对", "留六对报听，争取用最后一张牌自摸。", LanzhouMahjongEndgameTheme.LAST_TILE),
    LAST_CLAIM("last-claim", "末张接炮", "选牌报听，判断南家最后摸打的牌能否补成顺子。", LanzhouMahjongEndgameTheme.LAST_TILE);

    val checksKong get() = this == READY_KONG || this == KEEP_WAITS

    val lastTile get() = theme == LanzhouMahjongEndgameTheme.LAST_TILE
    val requiresReady get() = lastTile || checksKong || this == READY_WIN || this == READY_ROB_KONG || this == READY_SEVEN_PAIRS ||
        this == READY_CLAIM || this == READY_PAIRS_CLAIM || this == THREE_SIDED
    val robsKong get() = this == ROB_KONG || this == READY_ROB_KONG
}

internal enum class LanzhouMahjongEndgameStep { Claim, Discard, AddedKong, ConcealedKong, CheckKong, ReadyDiscard, SelfDraw, Missed, Won }

internal enum class ThreeSidedWait(val tile: Int, val label: String, val sequences: String) {
    MIDDLE(13, "五条", "三四五条、五六七条"),
    LOW(10, "二条", "二三四条、五六七条"),
    HIGH(16, "八条", "三四五条、六七八条");

    fun next() = entries[(ordinal + 1) % entries.size]
}

/** Fixed authentic actions own an isolated Native history. A puzzle result never updates match statistics. */
internal class LanzhouMahjongEndgameAttempt(
    private val puzzle: LanzhouMahjongEndgame,
    wait: ThreeSidedWait = ThreeSidedWait.MIDDLE,
) {
    private val claimTile = when (puzzle) {
        LanzhouMahjongEndgame.THREE_SIDED -> wait.tile
        LanzhouMahjongEndgame.LAST_CLAIM -> 7
        else -> CLAIM_TILE
    }
    private var history = when (puzzle) {
        LanzhouMahjongEndgame.LAST_PAIRS -> lastTurn(sevenPairs = true, winningTile = 15)
        LanzhouMahjongEndgame.LAST_CLAIM -> lastTurn(sevenPairs = false, winningTile = claimTile)
        LanzhouMahjongEndgame.ROB_KONG -> southOffersKong(apply(beforeRobKong(), 0, discard(18)))
        LanzhouMahjongEndgame.READY_ROB_KONG -> beforeRobKong()
        LanzhouMahjongEndgame.DISCARD_WIN -> {
            val opening = fixedLanzhouPracticeRound(
                (0..8).toList() + listOf(11, 12, 13, 14, 26), mapOf(53 to 11),
            )
            southDiscard(opening, initialDiscard = 26, claimedTile = 11)
        }
        LanzhouMahjongEndgame.SEVEN_PAIRS -> fixedLanzhouPracticeRound(
            listOf(0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 9, 9, 10, 18),
            mapOf(53 to 24, 54 to 25, 55 to 26, 56 to 10),
        )
        LanzhouMahjongEndgame.EXPOSED_KONG -> {
            val opening = fixedLanzhouPracticeRound(
                (9..14).toList() + listOf(18, 19, 20, 25, 21, 21, 21, 0), mapOf(53 to 21, 107 to 25),
            )
            southDiscard(opening, initialDiscard = 0, claimedTile = 21)
        }
        LanzhouMahjongEndgame.ADDED_KONG -> {
            val opening = fixedLanzhouPracticeRound(
                (9..14).toList() + listOf(18, 19, 20, 25, 21, 21, 0, 1),
                mapOf(53 to 21, 54 to 24, 55 to 25, 56 to 26, 57 to 21, 107 to 25),
            )
            val claimed = southDiscard(opening, initialDiscard = 0, claimedTile = 21)
            var position = apply(apply(apply(claimed, 0, PUNG), 2, PASS), 3, PASS)
            position = passClaims(apply(position, 0, discard(1)), from = 0)
            nextEastDraw(position)
        }
        LanzhouMahjongEndgame.CONCEALED_KONG -> fixedLanzhouPracticeRound(
            // 暗杠也计入花色，整手仅用万和筒，保留缺一门。
            (0..6).toList() + listOf(18, 18, 18, 18, 21, 22, 23),
            mapOf(107 to 6),
        )
        // 六对加九条单张，打掉一筒缺筒。先摸二筒，下一巡才摸到九条。
        LanzhouMahjongEndgame.READY_SEVEN_PAIRS -> fixedLanzhouPracticeRound(
            listOf(0, 0, 3, 3, 6, 6, 9, 9, 12, 12, 15, 15, 17, 18),
            mapOf(53 to 24, 54 to 25, 55 to 26, 56 to READY_MISS, 57 to 24, 58 to 25, 59 to 26, 60 to 17),
        )
        // 打九筒缺筒，二条作将，四条和六条嵌听南家即将摸打的五条。
        LanzhouMahjongEndgame.READY_CLAIM -> fixedLanzhouPracticeRound(
            listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 10, 12, 14, 26),
            mapOf(53 to CLAIM_TILE),
        )
        // 同样接南家的五条，这次将单张配成第七对。
        LanzhouMahjongEndgame.READY_PAIRS_CLAIM -> fixedLanzhouPracticeRound(
            listOf(0, 0, 3, 3, 6, 6, 9, 9, 12, 12, 13, 16, 16, 26),
            mapOf(53 to CLAIM_TILE),
        )
        // 固定东家手牌，只改变南家下一张摸牌及随后打出的牌。
        LanzhouMahjongEndgame.THREE_SIDED -> fixedLanzhouPracticeRound(
            listOf(0, 1, 2, 4, 4, 6, 7, 8, 11, 12, 13, 14, 15, 26),
            mapOf(53 to claimTile),
        )
        // 两副条子顺子固定，九筒是唯一的筒子。东家下一巡摸第四张一万。
        LanzhouMahjongEndgame.READY_KONG, LanzhouMahjongEndgame.KEEP_WAITS -> {
            val characters = if (puzzle == LanzhouMahjongEndgame.READY_KONG)
                listOf(0, 0, 0, 1, 1, 2, 4) else listOf(0, 0, 0, 1, 2, 2, 3)
            fixedLanzhouPracticeRound(characters + (9..14) + 26,
                mapOf(53 to 24, 54 to 25, 55 to 26, 56 to 0, 57 to 4, 107 to 3))
        }
        LanzhouMahjongEndgame.READY_WIN -> fixedLanzhouPracticeRound(
            (0..8).toList() + listOf(9, 9, 9, 12, 18),
            mapOf(53 to 24, 54 to 25, 55 to 26, 56 to READY_MISS, 57 to 24, 58 to 25, 59 to 26, 60 to 12),
        )
    }
    private val responses = when (puzzle) {
        LanzhouMahjongEndgame.LAST_CLAIM,
        LanzhouMahjongEndgame.KEEP_WAITS,
        LanzhouMahjongEndgame.THREE_SIDED, LanzhouMahjongEndgame.DISCARD_WIN,
        LanzhouMahjongEndgame.READY_CLAIM, LanzhouMahjongEndgame.READY_PAIRS_CLAIM,
        LanzhouMahjongEndgame.ROB_KONG, LanzhouMahjongEndgame.READY_ROB_KONG ->
            listOf(LanzhouMahjongActionKind.WIN, LanzhouMahjongActionKind.PASS)
        LanzhouMahjongEndgame.SEVEN_PAIRS, LanzhouMahjongEndgame.READY_SEVEN_PAIRS,
        LanzhouMahjongEndgame.LAST_PAIRS -> emptyList()
        LanzhouMahjongEndgame.ADDED_KONG, LanzhouMahjongEndgame.CONCEALED_KONG,
        LanzhouMahjongEndgame.READY_KONG, LanzhouMahjongEndgame.READY_WIN -> emptyList()
        LanzhouMahjongEndgame.EXPOSED_KONG ->
            listOf(LanzhouMahjongActionKind.EXPOSED_KONG, LanzhouMahjongActionKind.PUNG, LanzhouMahjongActionKind.PASS)
    }
    var step = when {
        puzzle == LanzhouMahjongEndgame.ADDED_KONG -> LanzhouMahjongEndgameStep.AddedKong
        puzzle == LanzhouMahjongEndgame.CONCEALED_KONG -> LanzhouMahjongEndgameStep.ConcealedKong
        responses.isEmpty() || puzzle.requiresReady -> LanzhouMahjongEndgameStep.Discard
        else -> LanzhouMahjongEndgameStep.Claim
    }
        private set
    var board = withLanzhouPracticeRound(history, 0) { it.snapshot() }
        private set
    val claimActions get() = if (step == LanzhouMahjongEndgameStep.Claim) responses else emptyList()
    var replacementTile: Int? = null
        private set
    // 训练固定由东家胡牌。保留确认前的杠分，用原生净分差说明本次胡牌收支。
    var scoreBeforeWin: Long? = null
        private set

    init {
        if (step == LanzhouMahjongEndgameStep.Claim) {
            checkResponses()
        } else {
            check(board.phase == LanzhouMahjongPhase.DISCARD && board.currentSeat == 0)
        }
    }

    private fun checkResponses() {
        val phase = if (puzzle.robsKong)
            LanzhouMahjongPhase.ROB_KONG else LanzhouMahjongPhase.CLAIM
        check(board.phase == phase && board.pendingSeat == 1)
        val nativeClaims = withLanzhouPracticeRound(history, 0) { it.legalActions().map { action -> action.kind }.toSet() }
        check(nativeClaims == claimActions.toSet())
    }

    fun claim(kind: LanzhouMahjongActionKind) {
        if (step != LanzhouMahjongEndgameStep.Claim || kind !in claimActions) return
        val east = apply(history, 0, LanzhouMahjongAction(kind))
        val resolved = apply(apply(east, 2, PASS), 3, PASS)
        when (kind) {
            LanzhouMahjongActionKind.WIN -> publishWin(resolved, payer = 1,
                sevenPairs = puzzle == LanzhouMahjongEndgame.READY_PAIRS_CLAIM)
            LanzhouMahjongActionKind.EXPOSED_KONG -> showKongReplacement(resolved)
            else -> publish(resolved, LanzhouMahjongEndgameStep.Missed)
        }
    }

    fun discardTile(tile: Int) {
        if (tile !in board.seats.first().concealedTiles) return
        when (step) {
            LanzhouMahjongEndgameStep.ConcealedKong -> {
                val resolved = applyLanzhouPracticeAction(history, 0,
                    LanzhouMahjongAction(LanzhouMahjongActionKind.CONCEALED_KONG, tile))
                if (resolved == null) { step = LanzhouMahjongEndgameStep.Missed; return }
                // 暗杠来源为本人，直接补牌，不走续杠的抢杠响应阶段。
                showKongReplacement(resolved, tile, 0)
            }
            LanzhouMahjongEndgameStep.AddedKong -> {
                val offered = applyLanzhouPracticeAction(history, 0, LanzhouMahjongAction(LanzhouMahjongActionKind.ADDED_KONG, tile))
                if (offered == null) { step = LanzhouMahjongEndgameStep.Missed; return }
                check(withLanzhouPracticeRound(offered, 0) { it.snapshot().phase } == LanzhouMahjongPhase.ROB_KONG)
                val resolved = passClaims(offered, from = 0)
                showKongReplacement(resolved, tile, board.seats.first().melds.single().fromSeat)
            }
            LanzhouMahjongEndgameStep.Discard, LanzhouMahjongEndgameStep.ReadyDiscard -> {
                val declareReady = puzzle.requiresReady && step == LanzhouMahjongEndgameStep.Discard
                val kind = if (declareReady) LanzhouMahjongActionKind.READY_DISCARD else LanzhouMahjongActionKind.DISCARD
                val offered = applyLanzhouPracticeAction(history, 0, LanzhouMahjongAction(kind, tile))
                if (offered == null) { step = LanzhouMahjongEndgameStep.Missed; return }
                if (declareReady && puzzle.checksKong) {
                    publish(nextEastDraw(passClaims(offered, from = 0)), LanzhouMahjongEndgameStep.CheckKong)
                    return
                }
                if (declareReady && responses.isNotEmpty()) {
                    // 先处理东家的报听弃牌，再让南家出牌或申请续杠，保留东家确认窗口。
                    val pending = if (puzzle.robsKong) southOffersKong(offered) else southDrawAndDiscard(offered, claimTile)
                    publish(pending, if (canWin(pending)) LanzhouMahjongEndgameStep.Claim else LanzhouMahjongEndgameStep.Missed)
                    if (step == LanzhouMahjongEndgameStep.Claim) checkResponses()
                    return
                }
                val drawn = nextEastDraw(passClaims(offered, from = 0))
                val next = when {
                    canWin(drawn) -> LanzhouMahjongEndgameStep.SelfDraw
                    declareReady -> {
                        val actions = withLanzhouPracticeRound(drawn, 0) { it.legalActions() }
                        check(actions == listOf(discard(READY_MISS)))
                        LanzhouMahjongEndgameStep.ReadyDiscard
                    }
                    else -> LanzhouMahjongEndgameStep.Missed
                }
                publish(drawn, next)
            }
            else -> Unit
        }
    }

    // 先作答，再按原生合法动作判定。可杠时摸切也合法，但没有完成本题目标。
    fun decideKong(canKong: Boolean) {
        if (step != LanzhouMahjongEndgameStep.CheckKong) return
        val kong = LanzhouMahjongAction(LanzhouMahjongActionKind.CONCEALED_KONG, 0)
        val legal = withLanzhouPracticeRound(history, 0) { it.legalActions() }
        check(discard(0) in legal && (kong in legal) == (puzzle == LanzhouMahjongEndgame.READY_KONG))
        when {
            canKong != (kong in legal) -> step = LanzhouMahjongEndgameStep.Missed
            canKong -> showKongReplacement(apply(history, 0, kong), 0, 0)
            else -> {
                publish(southDrawAndDiscard(apply(history, 0, discard(0)), 4), LanzhouMahjongEndgameStep.Claim)
                checkResponses()
            }
        }
    }

    fun winFromDraw() {
        if (step != LanzhouMahjongEndgameStep.SelfDraw) return
        publishWin(apply(history, 0, WIN), payer = null,
            sevenPairs = puzzle.theme == LanzhouMahjongEndgameTheme.SEVEN_PAIRS || puzzle == LanzhouMahjongEndgame.LAST_PAIRS,
            kongDraw = replacementTile != null)
    }

    private fun showKongReplacement(position: ByteArray, tile: Int? = board.pendingTile, fromSeat: Int? = board.pendingSeat) {
        val next = withLanzhouPracticeRound(position, 0) { it.snapshot() }
        val local = next.seats.first()
        val before = board.seats.first().concealedTiles
        val meld = local.melds.single()
        val expectedKind = if (fromSeat == 0)
            LanzhouMahjongMeldKind.CONCEALED_KONG else LanzhouMahjongMeldKind.EXPOSED_KONG
        check(meld.kind == expectedKind && meld.tile == tile && meld.fromSeat == fromSeat)
        check(next.currentSeat == 0 && next.phase == LanzhouMahjongPhase.DISCARD && canWin(position))
        replacementTile = local.concealedTiles.distinct().single { tile ->
            local.concealedTiles.count { it == tile } > before.count { it == tile }
        }
        history = position
        board = next
        step = LanzhouMahjongEndgameStep.SelfDraw
    }

    private fun publishWin(position: ByteArray, payer: Int?, sevenPairs: Boolean, kongDraw: Boolean = false) {
        val result = withLanzhouPracticeRound(position, 0) { it.snapshot() }
        with(result.outcome) {
            check(result.phase == LanzhouMahjongPhase.WON && winnerSeat == 0 && !falseWin &&
                payerSeat == payer && this.sevenPairs == sevenPairs && this.kongDraw == kongDraw &&
                ready == puzzle.requiresReady && lastTile == puzzle.lastTile)
        }
        scoreBeforeWin = board.netScores.first()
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
        val PUNG = LanzhouMahjongAction(LanzhouMahjongActionKind.PUNG)
        const val READY_MISS = 19
        const val CLAIM_TILE = 13

        fun discard(tile: Int) = LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, tile)

        // 南家碰后东家摸第 104 张，西家碰后东家摸第 107 张。其余前序一律摸切、过牌。
        fun lastTurn(sevenPairs: Boolean, winningTile: Int): ByteArray {
            val caller = if (sevenPairs) 1 else 2
            val turn = if (sevenPairs) 103 else 106
            val hand = if (sevenPairs) listOf(1, 1, 4, 4, 7, 7, 10, 10, 13, 13, 15, 16, 16)
                else listOf(5, 5, 6, 8) + (9..17)
            val fixed = buildMap {
                put(caller, 21)
                put(caller + 4, 21)
                put(caller + 8, 22)
                put(turn, 18)
                if (sevenPairs) for (seat in 1..3) put(turn + seat, 23 + seat)
                put(107, winningTile)
            }
            return fixedLanzhouPracticeRound(hand + 21, fixed) { wall ->
                buildList {
                    fun discardAndPass(seat: Int, tile: Int) {
                        add(seat to discard(tile))
                        for (offset in 1..3) add((seat + offset) % 4 to PASS)
                    }
                    add(0 to discard(21))
                    for (seat in 1..3) add(seat to if (seat == caller) PUNG else PASS)
                    discardAndPass(caller, 22)
                    var seat = (caller + 1) % 4
                    for (index in 53 until turn) {
                        add(seat to DRAW)
                        discardAndPass(seat, wall[index])
                        seat = (seat + 1) % 4
                    }
                    check(seat == 0)
                    add(0 to DRAW)
                }
            }
        }
        fun apply(history: ByteArray, seat: Int, action: LanzhouMahjongAction) =
            checkNotNull(applyLanzhouPracticeAction(history, seat, action))

        fun passClaims(history: ByteArray, from: Int): ByteArray = (1..3).fold(history) { record, offset ->
            apply(record, (from + offset) % 4, PASS)
        }

        // 南家碰四条。东家下轮摸五条，打掉一筒后只剩万、条两门，三五条嵌听四条。
        fun beforeRobKong(): ByteArray {
            val opening = fixedLanzhouPracticeRound(
                (0..8).toList() + listOf(11, 12, 16, 16, 18),
                mapOf(1 to 12, 5 to 12, 9 to 24, 53 to 25, 54 to 26, 55 to 13, 56 to 12),
            )
            val claimed = apply(apply(opening, 0, discard(12)), 1, PUNG)
            var position = apply(apply(claimed, 2, PASS), 3, PASS)
            position = passClaims(apply(position, 1, discard(24)), from = 1)
            for (seat in 2..3) {
                position = apply(position, seat, DRAW)
                position = passClaims(apply(position, seat, discard(23 + seat)), from = seat)
            }
            return apply(position, 0, DRAW)
        }

        fun southOffersKong(afterDiscard: ByteArray): ByteArray {
            val drawn = apply(passClaims(afterDiscard, from = 0), 1, DRAW)
            return apply(drawn, 1, LanzhouMahjongAction(LanzhouMahjongActionKind.ADDED_KONG, 12))
        }

        fun nextEastDraw(afterPass: ByteArray): ByteArray {
            var position = afterPass
            for (seat in 1..3) {
                position = apply(position, seat, DRAW)
                position = passClaims(apply(position, seat, discard(23 + seat)), from = seat)
            }
            return apply(position, 0, DRAW)
        }

        fun southDiscard(opening: ByteArray, initialDiscard: Int, claimedTile: Int): ByteArray {
            return southDrawAndDiscard(apply(opening, 0, discard(initialDiscard)), claimedTile)
        }

        fun southDrawAndDiscard(offered: ByteArray, claimedTile: Int): ByteArray {
            val afterEast = passClaims(offered, from = 0)
            return apply(apply(afterEast, 1, DRAW), 1, discard(claimedTile))
        }
    }
}
