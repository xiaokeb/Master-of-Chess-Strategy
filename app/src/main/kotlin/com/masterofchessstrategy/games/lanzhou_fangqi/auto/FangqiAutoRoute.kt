package com.masterofchessstrategy.games.lanzhou_fangqi.auto

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSide
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiBoard
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiRecordedRound
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiRecordSteps
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiUiState
import com.masterofchessstrategy.games.lanzhou_fangqi.fangqiRecordRequest
import com.masterofchessstrategy.ui.AutoPlaybackSpeedSlider
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import kotlin.math.roundToInt

@Composable
internal fun FangqiAutoRoute(model: FangqiAutoViewModel, onBack: () -> Unit, soundEnabled: Boolean) {
    val page by model.page.collectAsState()
    val stage by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = stage.isAtLeast(Lifecycle.State.STARTED)
    var openingChoices by remember { mutableStateOf(false) }
    var proposal by remember { mutableStateOf<FangqiAutoOpening?>(null) }
    var replay by remember(model) { mutableStateOf<Pair<FangqiAutoEntity, GameResult>?>(null) }
    val activeReplay = replay?.takeUnless { page.retired }
    val playing = visible && activeReplay == null
    DisposableEffect(model, playing) {
        model.setForeground(playing)
        onDispose { model.setForeground(false) }
    }
    ChineseChessSoundEffect(model.sounds, soundEnabled && playing && !page.retired)
    val back = {
        model.setForeground(false)
        onBack()
    }
    BackHandler { if (activeReplay != null) replay = null else back() }

    if (activeReplay != null) {
        val (record, result) = activeReplay
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            val boardSize = if (wide) (maxHeight - 124.dp).coerceIn(144.dp, 304.dp) else 304.dp
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
                    .testTag("fangqi_auto_replay"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = { replay = null }) { Text("返回演局") }
                Text("自动演局复盘", style = MaterialTheme.typography.titleLarge)
                val state = fangqiRecordRequest(record.sessionId) {
                    FangqiRecordedRound.openTerminal(record.engineState, record.actionCount, result)
                }
                when {
                    state == null -> Text("正在读取演局…")
                    state.isFailure -> Text("无法读取这局棋谱")
                    else -> FangqiRecordSteps(state.getOrThrow(), sideBySide = wide, boardSize = boardSize)
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(12.dp).testTag("fangqi_auto_game")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("兰州方棋 · 自动演局", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = back, modifier = Modifier.testTag("fangqi_auto_back")) { Text("返回") }
        }
        val board = page.board
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (board != null) {
                FangqiBoard(FangqiUiState(board), null, Modifier.weight(3f).fillMaxHeight())
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (board != null) {
                    val ongoing = board.result == GameResult.ONGOING
                    val canStartAnother = page.seriesLimit > page.seriesRound
                    val enabled = !page.retired && !page.busy && page.error == null
                    Text(when (board.result) {
                        GameResult.ONGOING -> if (board.currentPlayer == FangqiSide.RED) "红方行棋" else "黑方行棋"
                        GameResult.FIRST_PLAYER_WIN -> "红方胜"
                        GameResult.SECOND_PLAYER_WIN -> "黑方胜"
                        GameResult.DRAW -> "和棋"
                    })
                    Text("已走 ${page.actions} 步", Modifier.testTag("fangqi_auto_count"))
                    if (page.seriesLimit != 0) {
                        Text("第 ${page.seriesRound} 局，共 ${page.seriesLimit} 局", Modifier.testTag("fangqi_auto_series_progress"))
                        if (!ongoing && page.error == null) Text(when {
                            !canStartAnother -> "已达到连续演局上限"
                            page.paused -> "续局已暂停"
                            else -> "即将开始下一局"
                        })
                    }
                    Text(checkNotNull(page.opening).title, Modifier.testTag("fangqi_auto_opening_name"))
                    if (!ongoing && !page.retired) {
                        Button(onClick = {
                            model.completedReplay()?.let { record ->
                                model.setForeground(false)
                                replay = record to board.result
                            }
                        }, enabled = enabled,
                            modifier = Modifier.testTag("fangqi_auto_open_replay")) { Text("逐步复盘") }
                        Button(model::saveHighlight, enabled = enabled,
                            modifier = Modifier.testTag("fangqi_auto_highlight")) { Text("收藏棋谱") }
                        page.highlightMessage?.let { Text(it) }
                    }
                    TextButton(onClick = { openingChoices = !openingChoices },
                        enabled = !page.retired && !page.busy && page.error == null,
                        modifier = Modifier.testTag("fangqi_auto_change_opening")) { Text("更换开局") }
                    if ((ongoing || canStartAnother) && !page.retired) {
                        Button(onClick = { model.changeControls(!page.paused, page.speed) }, enabled = enabled,
                            modifier = Modifier.testTag("fangqi_auto_pause")) {
                            Text(if (page.paused) "继续演局" else "暂停演局")
                        }
                    }
                    if (ongoing && !page.retired) {
                        AutoPlaybackSpeedSlider(page.speed, enabled, "fangqi_auto_speed") { speed ->
                            model.changeControls(page.paused, speed)
                        }
                    }
                    if (!page.retired) SeriesControls(page, enabled, model::changeSeries)
                }
                if (!page.retired && !page.busy && page.error == null && (board == null || openingChoices)) {
                    for (opening in FangqiAutoOpening.entries) {
                        OutlinedButton(onClick = {
                            if (board == null) model.chooseOpening(opening) else proposal = opening
                        }, modifier = Modifier.testTag("fangqi_auto_opening_${opening.code}")) {
                            Text(opening.title)
                        }
                    }
                }
                if (page.retired) Text("本地数据已替换，请返回重新进入方棋")
                else if (page.busy) Text("正在读取或保存演局…")
                else if (page.error != null) {
                    Text(when (checkNotNull(page.error)) {
                        FangqiAutoPage.Failure.LOAD -> "暂时无法打开方棋演局"
                        FangqiAutoPage.Failure.OPENING -> "开局保存失败，原存档已保留"
                        FangqiAutoPage.Failure.CONTROL -> "演局设置保存失败"
                        FangqiAutoPage.Failure.CHECKPOINT -> "本步保存失败，已停止演局"
                        FangqiAutoPage.Failure.SEARCH -> "AI 暂时无法继续走子"
                        FangqiAutoPage.Failure.NEXT_ROUND -> "下一局保存失败，请重试"
                    }, color = MaterialTheme.colorScheme.error)
                    Button(onClick = model::retry, modifier = Modifier.testTag("fangqi_auto_retry")) { Text("重试") }
                }
            }
        }
    }
    proposal?.let { opening ->
        AlertDialog(
            onDismissRequest = { proposal = null },
            title = { Text("替换当前演局？") },
            text = { Text("以「${opening.title}」开启新演局。") },
            confirmButton = {
                TextButton(onClick = {
                    proposal = null
                    openingChoices = false
                    model.chooseOpening(opening)
                }) { Text("确认替换") }
            },
            dismissButton = { TextButton(onClick = { proposal = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun SeriesControls(page: FangqiAutoPage, enabled: Boolean, onChange: (Int) -> Unit) {
    val minimum = maxOf(2, page.seriesRound)
    var limit by remember(page.seriesLimit, minimum) {
        mutableIntStateOf(if (page.seriesLimit == 0) minimum else page.seriesLimit)
    }
    if (page.seriesLimit == 0) Text("自动续局已关闭")
    Text("连续演局上限 $limit 局")
    if (minimum < 20) {
        Slider(value = limit.toFloat(), onValueChange = { limit = it.roundToInt() },
            enabled = enabled, valueRange = minimum.toFloat()..20f, steps = 20 - minimum - 1,
            modifier = Modifier.testTag("fangqi_auto_series_limit"))
    }
    TextButton(onClick = { onChange(limit) }, enabled = enabled && limit != page.seriesLimit,
        modifier = Modifier.testTag("fangqi_auto_series_enable")) {
        Text(if (page.seriesLimit == 0) "开启自动续局" else "保存续局上限")
    }
    if (page.seriesLimit != 0) {
        TextButton(onClick = { onChange(0) }, enabled = enabled, modifier = Modifier.testTag("fangqi_auto_series_disable")) {
            Text("关闭自动续局")
        }
    }
}
