package com.masterofchessstrategy.games.lanzhou_mahjong.auto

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongNativeHistory
import com.masterofchessstrategy.games.lanzhou_mahjong.tileName
import com.masterofchessstrategy.games.lanzhou_mahjong.difficultyName
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import com.masterofchessstrategy.ui.AutoPlaybackSpeedSlider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LanzhouMahjongAutoRoute(
    model: LanzhouMahjongAutoViewModel,
    archive: LanzhouMahjongAutoArchive,
    onBack: () -> Unit,
    soundEnabled: Boolean,
) {
    val page by model.state.collectAsState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    var leaveFailed by remember { mutableStateOf(false) }
    var replay by remember(model) { mutableStateOf<ByteArray?>(null) }
    var showArchive by remember(model) { mutableStateOf(false) }
    var savingArchive by remember(model) { mutableStateOf(false) }
    var archiveMessage by remember(model) { mutableStateOf<String?>(null) }
    val playing = lifecycle.isAtLeast(Lifecycle.State.STARTED) && replay == null && !showArchive && !savingArchive
    LaunchedEffect(model, playing) { model.setForeground(playing) }
    ChineseChessSoundEffect(model.sounds, soundEnabled && !leaving && !page.retired && playing)

    fun leave() {
        if (leaving) return
        if (leaveFailed) { onBack(); return }
        leaving = true
        scope.launch {
            try {
                model.beginRetirement().await()
                onBack()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                leaveFailed = true
                leaving = false
            }
        }
    }
    BackHandler(onBack = ::leave)
    LaunchedEffect(page.retired) {
        if (page.retired) {
            replay = null
            showArchive = false
        }
    }
    val history = replay
    if (history != null && !page.retired) {
        BackHandler { replay = null }
        AutomaticMahjongReplay(history, if (showArchive) "返回演局收藏" else "返回演局终盘") { replay = null }
        return
    }
    if (showArchive && !page.retired) {
        BackHandler { showArchive = false }
        AutomaticMahjongArchive(archive, onOpen = { replay = it }, onBack = { showArchive = false })
        return
    }

    Column(Modifier.fillMaxSize().testTag("lanzhou_auto_table")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("兰州麻将自动演局", style = MaterialTheme.typography.titleLarge)
            TextButton({ model.setForeground(false); showArchive = true }, enabled = !page.retired && !leaving && !savingArchive,
                modifier = Modifier.testTag("lanzhou_auto_archive")) { Text("演局收藏") }
            TextButton(::leave, enabled = !leaving, modifier = Modifier.testTag("lanzhou_auto_back")) { Text("返回") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (leaveFailed) Text("演局资源释放异常，可返回菜单", color = MaterialTheme.colorScheme.error)
            page.failure?.let { failure ->
                Text(failure, color = MaterialTheme.colorScheme.error)
                TextButton(model::retry, enabled = !page.retired,
                    modifier = Modifier.testTag("lanzhou_auto_retry")) { Text("重试") }
            }
            val game = page.game
            if (game == null) {
                if (page.failure == null) Text("正在恢复演局…")
                return@Column
            }
            val enabled = !page.retired && page.failure == null && !leaving && !savingArchive
            val settings = game.controls
            Text("本盘难度：${difficultyName(game.difficulty)}", Modifier.testTag("lanzhou_auto_difficulty"))
            if (settings.seriesLimit > 0) {
                Text("第 ${settings.seriesRound} 盘，共 ${settings.seriesLimit} 盘", Modifier.testTag("lanzhou_auto_series_progress"))
                if (game.finished) Text(when {
                    !settings.hasNextInSeries -> "已达到连续演局上限"
                    settings.paused -> "自动续局已暂停"
                    else -> "即将自动开始下一盘"
                })
            }
            Text("连续演局")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 2, 5, 10, 20).forEach { limit ->
                    FilterChip(settings.seriesLimit == limit, onClick = {
                        model.controls(settings.copy(seriesLimit = limit, seriesRound = if (limit == 0) 1 else settings.seriesRound))
                    }, label = { Text(if (limit == 0) "关闭" else "$limit 盘") },
                        enabled = enabled && (limit == 0 || limit >= settings.seriesRound),
                        modifier = Modifier.testTag("lanzhou_auto_series_$limit"))
                }
            }
            if (!game.finished || settings.hasNextInSeries) {
                Button({ model.controls(settings.copy(paused = !settings.paused)) }, enabled = enabled,
                    modifier = Modifier.testTag("lanzhou_auto_pause")) { Text(if (settings.paused) "继续演局" else "暂停演局") }
            }
            if (game.finished) {
                var nextDifficulty by remember(game.difficulty) { mutableStateOf(game.difficulty) }
                Text("下一盘难度")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Difficulty.entries.forEach { difficulty ->
                        FilterChip(nextDifficulty == difficulty, { nextDifficulty = difficulty },
                            label = { Text(difficultyName(difficulty)) }, enabled = enabled,
                            modifier = Modifier.testTag("lanzhou_auto_next_difficulty_${difficulty.code}"))
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ archiveMessage = null; model.nextRound(nextDifficulty) }, enabled = enabled,
                        modifier = Modifier.testTag("lanzhou_auto_next")) { Text("下一盘") }
                    Button({ model.finishedHistory()?.let { model.setForeground(false); replay = it } }, enabled = enabled,
                        modifier = Modifier.testTag("lanzhou_auto_replay")) { Text("复盘本盘") }
                    Button(onClick = {
                        model.finishedCheckpoint()?.let { checkpoint ->
                            model.setForeground(false)
                            savingArchive = true
                            scope.launch {
                                try {
                                    archive.save(checkpoint, System.currentTimeMillis())
                                    archiveMessage = "已收藏本盘"
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    archiveMessage = "收藏失败，可重试"
                                } finally {
                                    savingArchive = false
                                }
                            }
                        }
                    }, enabled = enabled, modifier = Modifier.testTag("lanzhou_auto_save_archive")) { Text("收藏本盘") }
                }
                archiveMessage?.let { Text(it) }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((speed, label) in speeds) {
                        FilterChip(settings.speedPermille == speed, { model.controls(settings.copy(speedPermille = speed)) },
                            label = { Text(label) }, enabled = enabled, modifier = Modifier.testTag("lanzhou_auto_speed_$speed"))
                    }
                }
                AutoPlaybackSpeedSlider(settings.speedPermille, enabled, "lanzhou_auto_speed") { speed ->
                    model.controls(settings.copy(speedPermille = speed))
                }
            }
            AutomaticMahjongBoard(game.board, game.finished)
        }
    }
}

@Composable
private fun AutomaticMahjongArchive(
    archive: LanzhouMahjongAutoArchive,
    onOpen: (ByteArray) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(0) }
    var revision by remember { mutableIntStateOf(0) }
    var deletion by remember { mutableStateOf<LanzhouMahjongAutoArchiveRow?>(null) }
    var deleteFailed by remember { mutableStateOf(false) }
    val page = key(index, revision) {
        produceState<Result<List<LanzhouMahjongAutoArchiveRow>>?>(null) {
            value = try {
                Result.success(archive.page(index))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
        }.value
    }
    Column(Modifier.fillMaxSize().padding(12.dp).testTag("lanzhou_auto_archive_page")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onBack) { Text("返回演局") }
            Text("演局收藏", style = MaterialTheme.typography.titleLarge)
        }
        if (deleteFailed) Text("无法删除收藏，请重试", color = MaterialTheme.colorScheme.error)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                page == null -> Text("正在读取收藏…")
                page.isFailure -> TextButton({ revision++ }) { Text("读取失败，重试") }
                else -> {
                    val entries = page.getOrThrow()
                    if (entries.isEmpty()) Text(if (index == 0) "暂无演局收藏" else "没有更多收藏")
                    for (entry in entries) {
                        val steps = LanzhouMahjongNativeHistory.actionCount(entry.history)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ onOpen(entry.history) }, enabled = steps != null,
                                modifier = Modifier.testTag("lanzhou_auto_archive_open_${entry.sessionId}")) {
                                Text("${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.savedAtEpochMillis))} · ${steps ?: "棋谱无法读取"} 步")
                            }
                            TextButton({ deletion = entry }) { Text("删除") }
                        }
                    }
                    FlowRow {
                        TextButton({ index-- }, enabled = index > 0) { Text("上一页") }
                        TextButton({ index++ }, enabled = entries.size == LanzhouMahjongAutoArchive.PAGE_SIZE) { Text("下一页") }
                    }
                }
            }
        }
    }
    deletion?.let { entry ->
        AlertDialog(onDismissRequest = { deletion = null }, title = { Text("删除这盘收藏？") },
            confirmButton = {
                TextButton({
                    deletion = null
                    scope.launch {
                        try {
                            archive.delete(entry.sessionId)
                            revision++
                            deleteFailed = false
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            deleteFailed = true
                        }
                    }
                }) { Text("删除收藏") }
            },
            dismissButton = { TextButton({ deletion = null }) { Text("取消") } })
    }
}

@Composable
private fun AutomaticMahjongReplay(history: ByteArray, backLabel: String, onBack: () -> Unit) {
    val total = checkNotNull(LanzhouMahjongNativeHistory.actionCount(history))
    var step by remember(history) { mutableIntStateOf(total) }
    val requestedStep = step
    val frame = key(history, requestedStep) {
        produceState<Result<LanzhouMahjongPublicView>?>(null) {
            value = try {
                Result.success(withContext(Dispatchers.Default) {
                    val prefix = if (requestedStep == total) history
                        else checkNotNull(LanzhouMahjongNativeHistory.prefix(history, requestedStep))
                    LanzhouMahjongAutoEngine.create().use { it.project(prefix) }
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
        }.value
    }
    Column(Modifier.fillMaxSize().testTag("lanzhou_auto_replay_page")) {
        FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onBack) { Text(backLabel) }
            TextButton({ step = 0 }, enabled = step > 0) { Text("首步") }
            TextButton({ step-- }, enabled = step > 0) { Text("上一步") }
            TextButton({ step++ }, enabled = step < total) { Text("下一步") }
            TextButton({ step = total }, enabled = step < total) { Text("终盘") }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("复盘 $step / $total 步", Modifier.testTag("lanzhou_auto_replay_step"))
            when {
                frame == null -> Text("正在恢复棋谱步骤…")
                frame.isFailure -> Text("无法恢复此步", color = MaterialTheme.colorScheme.error)
                else -> AutomaticMahjongBoard(frame.getOrThrow(), step == total)
            }
        }
    }
}

@Composable
private fun AutomaticMahjongBoard(board: LanzhouMahjongPublicView, finished: Boolean) {
    val outcome = board.outcome
    val phase = when (board.phase) {
        LanzhouMahjongPhase.WON -> if (outcome.falseWin) "${outcome.payerSeat?.plus(1) ?: board.currentSeat + 1} 号席炸胡"
            else "${outcome.winnerSeat?.plus(1) ?: board.currentSeat + 1} 号席胡牌"
        LanzhouMahjongPhase.EXHAUSTIVE_DRAW -> "黄庄"
        LanzhouMahjongPhase.DISCARD -> "${board.currentSeat + 1} 号席出牌"
        LanzhouMahjongPhase.DRAW -> "${board.currentSeat + 1} 号席摸牌"
        LanzhouMahjongPhase.CLAIM -> "等待响应弃牌"
        LanzhouMahjongPhase.ROB_KONG -> "等待响应杠牌"
    }
    Text("$phase · 牌墙 ${board.wallRemaining} 张", style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.testTag("lanzhou_auto_phase"))
    if (finished) {
        ElevatedCard(Modifier.fillMaxWidth().testTag("lanzhou_auto_settlement")) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!outcome.falseWin && outcome.winnerSeat != null) {
                    val payment = outcome.payerSeat?.let { "${it + 1} 号席点炮" } ?: "自摸"
                    val bonuses = listOfNotNull(
                        "七对".takeIf { outcome.sevenPairs },
                        "报听胡".takeIf { outcome.ready },
                        "杠上开花".takeIf { outcome.kongDraw },
                        "捉老鼠".takeIf { outcome.lastTile },
                    )
                    Text((listOf(payment) + bonuses).joinToString(" · "))
                }
                Text("下一庄 ${outcome.nextDealer + 1} 号席")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    board.netScores.forEachIndexed { seat, score ->
                        val signedScore = if (score > 0) "+$score" else score.toString()
                        Text("${seat + 1} 号席 $signedScore")
                    }
                }
            }
        }
    }
    board.pendingTile?.let { Text("当前牌 ${tileName(it)}") }
    for (row in board.seats.chunked(2)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (seat in row) {
                ElevatedCard(Modifier.weight(1f).testTag("lanzhou_auto_seat_${seat.seat}")) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val dealer = if (board.dealerSeat == seat.seat) " · 庄" else ""
                        val ready = if (seat.ready) " · 已报听" else ""
                        Text("${seat.seat + 1} 号席$dealer$ready", style = MaterialTheme.typography.titleMedium)
                        Text("净分 ${board.netScores[seat.seat]} · 手牌 ${seat.concealedCount} 张")
                        if (seat.discards.isNotEmpty()) Text(seat.discards.joinToString(" ", prefix = "弃牌 ", transform = ::tileName))
                        if (seat.melds.isNotEmpty()) Text(seat.melds.joinToString(" ", prefix = "副露 ") { meld ->
                            if (meld.isTileHidden) "暗杠" else tileName(meld.tile)
                        })
                    }
                }
            }
        }
    }
}

private val speeds = listOf(500 to "0.5×", 1_000 to "1×", 2_000 to "2×", 3_000 to "3×", 4_000 to "4×")
