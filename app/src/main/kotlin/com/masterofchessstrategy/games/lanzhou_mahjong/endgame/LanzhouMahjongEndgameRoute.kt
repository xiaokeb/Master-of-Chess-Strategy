package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongMeldKind
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongTile
import com.masterofchessstrategy.games.lanzhou_mahjong.lanzhouMahjongResultSound
import com.masterofchessstrategy.games.lanzhou_mahjong.tileName
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

@Composable
internal fun LanzhouMahjongEndgameRoute(database: MocsDatabase, soundEnabled: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val repository = remember(context, database) {
        RoomLanzhouMahjongEndgameProgressRepository(database, database.lanzhouMahjongEndgameProgressDao(),
            LanzhouMahjongEndgameLegacySource.from(context, database))
    }
    val epoch by repository.epoch.collectAsState()
    LanzhouMahjongEndgameContent(repository, epoch != repository.ownerEpoch, soundEnabled, onBack)
}

@Composable
private fun LanzhouMahjongEndgameContent(
    repository: LanzhouMahjongEndgameProgressRepository,
    retired: Boolean,
    soundEnabled: Boolean,
    onBack: () -> Unit,
) {
    var progress by remember(repository) { mutableStateOf<LanzhouMahjongEndgameProgress?>(null) }
    var loadFailed by remember(repository) { mutableStateOf(false) }
    var reload by remember(repository) { mutableIntStateOf(0) }
    var selected by remember(repository) { mutableStateOf<LanzhouMahjongEndgame?>(null) }
    var dailyDate by remember(repository) { mutableStateOf<LocalDate?>(null) }
    var openingDaily by remember(repository) { mutableStateOf(false) }
    var dailyFailed by remember(repository) { mutableStateOf(false) }
    var theme by rememberSaveable { mutableStateOf<LanzhouMahjongEndgameTheme?>(null) }
    var attempt by remember(repository) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(repository, reload, retired) {
        if (retired) return@LaunchedEffect
        loadFailed = false
        try {
            progress = repository.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
        }
    }

    val puzzle = selected
    val ready = progress
    if (!retired && puzzle != null && ready != null) {
        var wait by remember(repository, puzzle) { mutableStateOf(ThreeSidedWait.MIDDLE) }
        key(repository, puzzle, attempt, wait) {
            LanzhouMahjongEndgamePlay(puzzle, ready, dailyDate, wait, soundEnabled, onNextWait = { wait = wait.next() },
                onComplete = { progress = repository.complete(puzzle) }, onReplay = { attempt++ }, onList = {
                    selected = null
                    dailyDate = null
                })
        }
        return
    }
    BackHandler { if (!openingDaily) onBack() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
            .testTag("lanzhou_mahjong_endgame_catalog"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onBack, enabled = !openingDaily, modifier = Modifier.testTag("lanzhou_mahjong_endgame_leave")) { Text("返回") }
        Text("兰州麻将 · 残局挑战", style = MaterialTheme.typography.titleLarge)
        when {
            retired -> Text("本地数据已替换，请返回后重新打开残局。")
            loadFailed -> {
                Text("残局进度无法读取，原记录已保留。", color = MaterialTheme.colorScheme.error)
                Button(onClick = { reload++ }) { Text("重试读取") }
            }
            ready == null -> Text("正在读取残局进度…")
            else -> {
                val mode = if (theme == null) "主线" else "主题"
                Text("简单 · $mode · 已通关 ${ready.completed}/${LanzhouMahjongEndgame.entries.size}")
                EndgameRewards(ready)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = theme == null, onClick = { theme = null }, label = { Text("全部主题") },
                        modifier = Modifier.testTag("lanzhou_mahjong_endgame_theme_all"))
                    for (option in LanzhouMahjongEndgameTheme.entries) {
                        FilterChip(selected = theme == option, onClick = { theme = option }, label = { Text(option.title) },
                            modifier = Modifier.testTag("lanzhou_mahjong_endgame_theme_${option.id}"))
                    }
                }
                val visible = LanzhouMahjongEndgame.entries.filter { theme == null || it.theme == theme }
                val pool = visible.filter(ready::isOpen)
                OutlinedButton(onClick = { pool.randomOrNull()?.let { selected = it } }, enabled = !openingDaily && pool.isNotEmpty(),
                    modifier = Modifier.testTag("lanzhou_mahjong_endgame_random")) {
                    Text(if (theme == null) "随机挑战" else "随机挑战此主题")
                }
                OutlinedButton(onClick = {
                    if (!openingDaily) {
                        openingDaily = true
                        dailyFailed = false
                        val date = LocalDate.now()
                        scope.launch {
                            try {
                                val updated = repository.selectDaily(date)
                                val daily = checkNotNull(updated.daily)
                                progress = updated
                                dailyDate = daily.date
                                selected = daily.puzzle
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                dailyFailed = true
                            } finally {
                                openingDaily = false
                            }
                        }
                    }
                }, enabled = !openingDaily, modifier = Modifier.testTag("lanzhou_mahjong_endgame_daily")) {
                    Text(if (openingDaily) "正在打开每日挑战…" else "每日挑战")
                }
                if (dailyFailed) Text("每日挑战打开失败，请重试。",
                    Modifier.testTag("lanzhou_mahjong_endgame_daily_error"), color = MaterialTheme.colorScheme.error)
                if (pool.isEmpty()) Text("当前主题暂无已解锁关卡。",
                    modifier = Modifier.testTag("lanzhou_mahjong_endgame_random_empty"))
                for (entry in visible) {
                    val status = when {
                        ready.isComplete(entry) -> " · 已通关"
                        !ready.isOpen(entry) -> " · 完成上一关后解锁"
                        else -> ""
                    }
                    Button(onClick = { selected = entry }, enabled = !openingDaily && ready.isOpen(entry),
                        modifier = Modifier.testTag("lanzhou_mahjong_endgame_${entry.id}")) {
                        Text("${entry.ordinal + 1}. ${entry.title}$status")
                    }
                }
            }
        }
    }
}

@Composable
private fun LanzhouMahjongEndgamePlay(
    puzzle: LanzhouMahjongEndgame,
    progress: LanzhouMahjongEndgameProgress,
    dailyDate: LocalDate?,
    wait: ThreeSidedWait,
    soundEnabled: Boolean,
    onNextWait: () -> Unit,
    onComplete: suspend () -> Unit,
    onReplay: () -> Unit,
    onList: () -> Unit,
) {
    val attempt = remember(puzzle, wait) {
        try {
            LanzhouMahjongEndgameAttempt(puzzle, wait)
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null
        }
    }
    var step by remember(attempt) { mutableStateOf(attempt?.step) }
    var selectedIndex by remember(attempt) { mutableStateOf<Int?>(null) }
    var actionFailed by remember(attempt) { mutableStateOf(false) }
    var saveFailed by remember(attempt) { mutableStateOf(false) }
    var retry by remember(attempt) { mutableIntStateOf(0) }
    val completed = progress.isComplete(puzzle)
    val won = step == LanzhouMahjongEndgameStep.Won
    val saving = won && !completed && !saveFailed
    LaunchedEffect(attempt, won, retry) {
        if (won && !completed) {
            try {
                onComplete()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                saveFailed = true
            }
        }
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val audible = soundEnabled && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    val sounds = remember(attempt) { MutableSharedFlow<ChineseChessSoundCue>(extraBufferCapacity = 2) }
    if (audible && attempt != null && !actionFailed) ChineseChessSoundEffect(sounds, enabled = true)
    fun play(action: LanzhouMahjongEndgameAttempt.() -> Unit) {
        if (attempt == null || actionFailed) return
        try {
            val cue = attempt.playWithCue(action)
            step = attempt.step
            selectedIndex = null
            if (audible && cue != null) sounds.tryEmit(cue)
        } catch (_: Exception) {
            actionFailed = true
        }
    }

    // 报听后切换到响应区，避免继承选牌时滚动到页面底部的位置。
    val roundScroll = key(step) { rememberScrollState() }
    BackHandler { if (!saving) onList() }
    Column(
        Modifier.fillMaxSize().verticalScroll(roundScroll).padding(12.dp)
            .testTag("lanzhou_mahjong_endgame_round"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 横屏时标题与导航共用一行，窄屏或超大字号下自然换行。
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onList, enabled = !saving, modifier = Modifier.testTag("lanzhou_mahjong_endgame_back")) {
                Text("返回关卡")
            }
            OutlinedButton(onReplay, enabled = !saving, modifier = Modifier.testTag("lanzhou_mahjong_endgame_replay")) {
                Text("重来")
            }
            Text(puzzle.title, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleLarge)
        }
        if (dailyDate != null) Text("每日挑战 · $dailyDate", Modifier.testTag("lanzhou_mahjong_endgame_daily_date"))
        Text(puzzle.goal)
        if (attempt == null || actionFailed) {
            Text("残局无法继续，请重来。", color = MaterialTheme.colorScheme.error)
            return
        }
        val board = attempt.board
        if (puzzle.lastTile) Text("牌墙余牌 ${board.wallRemaining} 张",
            Modifier.testTag("lanzhou_mahjong_endgame_wall"))
        val local = board.seats.first()
        val hand = local.concealedTiles.sorted()
        val robKong = puzzle.robsKong
        val turn = when (step) {
            LanzhouMahjongEndgameStep.Claim -> when {
                puzzle.lastTile -> "南家摸打末张，东家回应"
                !robKong && local.ready -> "东家已报听，回应南家弃牌"
                !robKong -> "东家回应南家弃牌"
                local.ready -> "东家已报听，南家申请续杠"
                else -> "南家申请续杠，东家回应"
            }
            LanzhouMahjongEndgameStep.Discard -> if (puzzle.requiresReady) "选牌报听" else "轮到东家出牌"
            LanzhouMahjongEndgameStep.AddedKong -> "东家已碰牌，选牌续杠"
            LanzhouMahjongEndgameStep.ConcealedKong -> "东家选牌暗杠"
            LanzhouMahjongEndgameStep.CheckKong -> "已报听，摸到第四张一万。暗杠后等张是否完全相同？"
            LanzhouMahjongEndgameStep.ReadyDiscard -> "已报听，刚摸到2筒，只能原张打出"
            LanzhouMahjongEndgameStep.SelfDraw ->
                when {
                    puzzle.lastTile -> "东家摸到末张七条"
                    puzzle == LanzhouMahjongEndgame.ADDED_KONG -> "三席过牌，东家续杠成功并从牌墙尾补牌"
                    puzzle == LanzhouMahjongEndgame.READY_KONG -> "仍只听四万，暗杠成立，从牌墙尾补牌"
                    puzzle == LanzhouMahjongEndgame.CONCEALED_KONG -> "东家暗杠后从牌墙尾补牌"
                    attempt.replacementTile != null -> "东家明杠后从牌墙尾补牌"
                    board.seats.first().ready -> "报听后摸到等张"
                    else -> "轮到东家，已摸牌"
                }
            else -> null
        }
        turn?.let {
            Text(it, Modifier.testTag("lanzhou_mahjong_endgame_turn"), style = MaterialTheme.typography.titleMedium)
        }
        if (step == LanzhouMahjongEndgameStep.Claim) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (robKong) "南家续杠" else "南家弃牌")
                    LanzhouMahjongTile(checkNotNull(board.pendingTile), Modifier.testTag("lanzhou_mahjong_endgame_pending"))
                }
                for (action in attempt.claimActions) {
                    val respond = { play { claim(action) } }
                    when (action) {
                        LanzhouMahjongActionKind.WIN -> Button(respond,
                            modifier = Modifier.testTag("lanzhou_mahjong_endgame_win")) { Text(if (robKong) "抢杠胡" else "胡牌") }
                        LanzhouMahjongActionKind.EXPOSED_KONG -> Button(respond,
                            modifier = Modifier.testTag("lanzhou_mahjong_endgame_kong")) { Text("明杠") }
                        LanzhouMahjongActionKind.PUNG -> OutlinedButton(respond,
                            modifier = Modifier.testTag("lanzhou_mahjong_endgame_pung")) { Text("碰") }
                        LanzhouMahjongActionKind.PASS -> OutlinedButton(respond,
                            modifier = Modifier.testTag("lanzhou_mahjong_endgame_pass")) { Text("过") }
                        else -> error("Unsupported endgame claim: $action")
                    }
                }
            }
        }
        if (step == LanzhouMahjongEndgameStep.SelfDraw) attempt.replacementTile?.let { tile ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("补到")
                LanzhouMahjongTile(tile, Modifier.testTag("lanzhou_mahjong_endgame_replacement"))
            }
        }
        val choosing = step in listOf(LanzhouMahjongEndgameStep.Discard, LanzhouMahjongEndgameStep.AddedKong,
            LanzhouMahjongEndgameStep.ConcealedKong, LanzhouMahjongEndgameStep.ReadyDiscard)
        val selected = selectedIndex?.let(hand::getOrNull)
        Card(Modifier.fillMaxWidth().testTag("lanzhou_mahjong_endgame_hand")) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("东家手牌 · ${hand.size} 张")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    hand.forEachIndexed { index, tile ->
                        LanzhouMahjongTile(tile, Modifier.testTag("lanzhou_mahjong_endgame_hand_$index"),
                            selected = choosing && index == selectedIndex,
                            onClick = if (choosing) ({ selectedIndex = index }) else null)
                    }
                }
                for (meld in local.melds) {
                    val label = when (meld.kind) {
                        LanzhouMahjongMeldKind.PUNG -> "东家碰牌"
                        LanzhouMahjongMeldKind.EXPOSED_KONG -> "东家明杠"
                        LanzhouMahjongMeldKind.CONCEALED_KONG -> "东家暗杠"
                    }
                    Text("$label ${tileName(meld.tile)}", Modifier.testTag("lanzhou_mahjong_endgame_local_meld"))
                }
                if (choosing) {
                    val label = when {
                        step == LanzhouMahjongEndgameStep.AddedKong -> "续杠"
                        step == LanzhouMahjongEndgameStep.ConcealedKong -> "暗杠"
                        step == LanzhouMahjongEndgameStep.Discard && puzzle.requiresReady -> "报听并打出"
                        else -> "打出"
                    }
                    Text(selected?.let { "已选${tileName(it)}" } ?: if (label == "打出") "点选一张手牌，再确认弃牌。" else "点选一张手牌，再确认操作。",
                        Modifier.testTag("lanzhou_mahjong_endgame_selection"))
                    Button({ selected?.let { tile -> play { discardTile(tile) } } }, enabled = selected != null,
                        modifier = Modifier.testTag("lanzhou_mahjong_endgame_discard")) {
                        Text(selected?.let { "$label${tileName(it)}" } ?: when (label) {
                            "打出" -> "确认弃牌"
                            else -> "确认$label"
                        })
                    }
                }
            }
        }
        val directions = listOf("东家", "南家", "西家", "北家")
        FlowRow(Modifier.testTag("lanzhou_mahjong_endgame_opponents"), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (seat in board.seats.drop(1)) {
                Text("${directions[seat.seat]}暗牌 ${seat.concealedCount} 张",
                    Modifier.testTag("lanzhou_mahjong_endgame_opponent_${seat.seat}"))
            }
        }
        when (step) {
            LanzhouMahjongEndgameStep.CheckKong -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ play { decideKong(true) } }, Modifier.testTag("lanzhou_mahjong_endgame_same")) {
                    Text("不变，暗杠")
                }
                Button({ play { decideKong(false) } }, Modifier.testTag("lanzhou_mahjong_endgame_changed")) {
                    Text("改变，打一万")
                }
            }
            LanzhouMahjongEndgameStep.Claim,
            LanzhouMahjongEndgameStep.Discard, LanzhouMahjongEndgameStep.AddedKong,
            LanzhouMahjongEndgameStep.ConcealedKong, LanzhouMahjongEndgameStep.ReadyDiscard -> Unit
            LanzhouMahjongEndgameStep.SelfDraw -> {
                if (attempt.replacementTile != null) EndgameScores(board.netScores, directions)
                Button({ play { winFromDraw() } }, modifier = Modifier.testTag("lanzhou_mahjong_endgame_win")) { Text("自摸") }
            }
            LanzhouMahjongEndgameStep.Missed -> Text(when {
                puzzle.lastTile && local.ready -> "末张已过，牌墙无牌可摸。重来试试接炮。"
                puzzle.lastTile -> "留万、条两门，打掉唯一的筒子报听。"
                puzzle.checksKong && local.ready && local.concealedTiles.count { it == 0 } == 4 ->
                    if (puzzle == LanzhouMahjongEndgame.READY_KONG) "杠前杠后都只听四万。本题请尝试暗杠。"
                    else "原听二、三、五万，杠后只听三万。报听后不能这样杠。"
                else -> "本次未达成目标，可以重来。"
            },
                modifier = Modifier.testTag("lanzhou_mahjong_endgame_missed"))
            LanzhouMahjongEndgameStep.Won -> {
                Text(when {
                    board.outcome.lastTile && board.outcome.sevenPairs -> "报听七对自摸，捉老鼠再加一番"
                    board.outcome.lastTile -> "七九万嵌八万，南家点炮，捉老鼠加一番"
                    robKong -> if (board.outcome.ready) "报听后抢杠胡，南家续杠未成立" else "抢杠胡，南家续杠未成立"
                    board.outcome.sevenPairs && board.outcome.payerSeat != null -> "报听后七对胡牌，南家点炮"
                    board.outcome.sevenPairs -> if (board.outcome.ready) "报听后七对自摸" else "七对自摸"
                    puzzle == LanzhouMahjongEndgame.ADDED_KONG -> "续杠后自摸，杠上开花"
                    puzzle == LanzhouMahjongEndgame.CONCEALED_KONG -> "暗杠后自摸，杠上开花"
                    puzzle == LanzhouMahjongEndgame.READY_KONG -> "报听后暗杠，补四万杠上开花"
                    puzzle == LanzhouMahjongEndgame.KEEP_WAITS -> "仍听二、三、五万，南家五万点炮"
                    board.outcome.kongDraw -> "明杠后自摸，杠上开花"
                    puzzle == LanzhouMahjongEndgame.THREE_SIDED -> "听二、五、八条，南家${wait.label}点炮"
                    board.outcome.ready && board.outcome.payerSeat != null -> "报听后胡牌，南家点炮"
                    board.outcome.ready -> "报听后自摸"
                    else -> "南家点炮，东家胡牌"
                })
                EndgameScores(board.netScores, directions)
                Text(attempt.paymentExplanation(directions), Modifier.testTag("lanzhou_mahjong_endgame_payment"))
                EndgameRewards(progress)
                if (completed) {
                    // 横屏保留手牌对照空间，窄屏允许顺子说明和换题按钮换行。
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("本题已通关", Modifier.align(Alignment.CenterVertically)
                            .testTag("lanzhou_mahjong_endgame_complete"))
                        if (puzzle == LanzhouMahjongEndgame.THREE_SIDED) {
                            Text("组成顺子：${wait.sequences}", Modifier.align(Alignment.CenterVertically))
                            OutlinedButton(onNextWait, modifier = Modifier.testTag("lanzhou_mahjong_endgame_next_wait")) {
                                Text("换一张练习")
                            }
                        }
                    }
                } else if (saveFailed) Button(onClick = { saveFailed = false; retry++ },
                    modifier = Modifier.testTag("lanzhou_mahjong_endgame_retry_save")) { Text("重试保存") }
                else Text("正在保存通关进度…")
            }
            null -> Unit
        }
    }
}

// 一次确认只反馈一次，自动摸打、重组和重试保存都不产生额外音效。
internal fun LanzhouMahjongEndgameAttempt.playWithCue(
    action: LanzhouMahjongEndgameAttempt.() -> Unit,
): ChineseChessSoundCue? {
    val previous = step
    action()
    if (previous == step) return null
    return when (step) {
        LanzhouMahjongEndgameStep.Missed -> ChineseChessSoundCue.DEFEAT
        LanzhouMahjongEndgameStep.Won -> lanzhouMahjongResultSound(board, 0)
        LanzhouMahjongEndgameStep.SelfDraw -> if (replacementTile != null) ChineseChessSoundCue.CAPTURE
            else ChineseChessSoundCue.MOVE
        else -> ChineseChessSoundCue.MOVE
    }
}

private fun LanzhouMahjongEndgameAttempt.paymentExplanation(seats: List<String>): String {
    val prior = checkNotNull(scoreBeforeWin)
    val won = board.netScores.first() - prior
    val outcome = board.outcome
    val bonuses = buildList {
        if (outcome.ready) add("报听")
        if (outcome.sevenPairs) add("七对")
        if (outcome.kongDraw) add("杠上开花")
        if (outcome.lastTile) add("捉老鼠")
    }
    val payment = outcome.payerSeat?.let { "${seats[it]}付 ${won} 分" } ?: "三家各付 ${won / 3} 分"
    return buildString {
        if (bonuses.isNotEmpty()) append("${bonuses.joinToString("、")}，共 ${bonuses.size} 番\n")
        append("胡牌收 $won 分（$payment）")
        if (prior != 0L) append("，另计杠分 $prior 分")
    }
}

@Composable
private fun EndgameRewards(progress: LanzhouMahjongEndgameProgress) {
    val rewards = progress.rewards
    Text("残局奖励 ${rewards.stars} 星 · ${rewards.score} 分", Modifier.testTag("lanzhou_mahjong_endgame_rewards"))
}

@Composable
private fun EndgameScores(scores: List<Long>, seats: List<String>) {
    Text(scores.mapIndexed { seat, score -> "${seats[seat]} $score" }.joinToString(" · "),
        modifier = Modifier.testTag("lanzhou_mahjong_endgame_scores"))
}
