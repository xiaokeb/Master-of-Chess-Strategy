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
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiUiState
import com.masterofchessstrategy.ui.ChineseChessSoundEffect

@Composable
internal fun FangqiAutoRoute(model: FangqiAutoViewModel, onBack: () -> Unit, soundEnabled: Boolean) {
    val page by model.page.collectAsState()
    val stage by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = stage.isAtLeast(Lifecycle.State.STARTED)
    var openingChoices by remember { mutableStateOf(false) }
    var proposal by remember { mutableStateOf<FangqiAutoOpening?>(null) }
    DisposableEffect(model, visible) {
        model.setForeground(visible)
        onDispose { model.setForeground(false) }
    }
    ChineseChessSoundEffect(model.sounds, soundEnabled && visible && !page.retired)
    val back = {
        model.setForeground(false)
        onBack()
    }
    BackHandler(onBack = back)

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
                    Text(when (board.result) {
                        GameResult.ONGOING -> if (board.currentPlayer == FangqiSide.RED) "红方行棋" else "黑方行棋"
                        GameResult.FIRST_PLAYER_WIN -> "红方胜"
                        GameResult.SECOND_PLAYER_WIN -> "黑方胜"
                        GameResult.DRAW -> "和棋"
                    })
                    Text("已走 ${page.actions} 步", Modifier.testTag("fangqi_auto_count"))
                    Text(checkNotNull(page.opening).title, Modifier.testTag("fangqi_auto_opening_name"))
                    TextButton(onClick = { openingChoices = !openingChoices },
                        enabled = !page.retired && !page.busy && page.error == null,
                        modifier = Modifier.testTag("fangqi_auto_change_opening")) { Text("更换开局") }
                    if (board.result == GameResult.ONGOING && !page.retired) {
                        val enabled = !page.busy && page.error == null
                        Button(onClick = { model.changeControls(!page.paused, page.speed) }, enabled = enabled,
                            modifier = Modifier.testTag("fangqi_auto_pause")) {
                            Text(if (page.paused) "继续演局" else "暂停演局")
                        }
                        for ((speed, label) in speeds) {
                            FilterChip(selected = page.speed == speed, label = { Text(label) }, enabled = enabled,
                                onClick = { model.changeControls(page.paused, speed) },
                                modifier = Modifier.testTag("fangqi_auto_speed_$speed"))
                        }
                    }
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

private val speeds = listOf(500 to "0.5×", 1_000 to "1×", 2_000 to "2×", 3_000 to "3×", 4_000 to "4×")
