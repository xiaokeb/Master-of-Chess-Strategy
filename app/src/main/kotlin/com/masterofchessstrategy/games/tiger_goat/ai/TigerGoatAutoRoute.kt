package com.masterofchessstrategy.games.tiger_goat.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.games.tiger_goat.TigerGoatBoard
import com.masterofchessstrategy.games.tiger_goat.TigerGoatDisplayState
import com.masterofchessstrategy.games.tiger_goat.TigerGoatRecordSteps
import com.masterofchessstrategy.games.tiger_goat.TigerGoatWinner
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoCheckpoint
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import com.masterofchessstrategy.ui.AutoPlaybackSpeedSlider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun TigerGoatAutoRoute(model: TigerGoatAutoViewModel, onBack: () -> Unit, soundEnabled: Boolean = false) {
    val state by model.state.collectAsState()
    val retired by model.retired.collectAsState()
    val highlightMessage by model.highlightMessage.collectAsState()
    val replay by model.replay.collectAsState()
    val stage by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = stage.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(model, visible) { model.setVisible(visible) }
    ChineseChessSoundEffect(model.sounds, soundEnabled && visible && !retired)

    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    var leaveFailed by remember { mutableStateOf(false) }
    fun leave() {
        if (leaving) return
        leaving = true
        scope.launch {
            try {
                model.beginRetirement().await()
                onBack()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                leaveFailed = true
            } finally {
                leaving = false
            }
        }
    }
    val round = replay?.getOrNull()?.takeUnless { retired }
    BackHandler { if (round != null) model.closeReplay() else leave() }
    if (round != null) {
        Surface(Modifier.fillMaxSize().testTag("tiger_goat_auto_replay")) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
                TextButton(model::closeReplay) { Text("返回演局") }
                TigerGoatRecordSteps(round)
            }
        }
        return
    }

    Surface(Modifier.fillMaxSize().testTag("tiger_goat_auto_game")) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("虎羊自动演局 · 简单", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = ::leave, enabled = !leaving,
                    modifier = Modifier.testTag("tiger_goat_auto_back")) { Text("返回") }
            }
            val board = state.board
            if (board != null) {
                val display = TigerGoatDisplayState(board.pieces, board.phase, board.toMove, board.reserve,
                    board.captured, board.winner, chainVisited = board.chainVisited, busy = true)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TigerGoatBoard(model.boardSpec, display, {}, Modifier.weight(3f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(display.message(), style = MaterialTheme.typography.titleMedium)
                        Text(state.opening.title)
                        Text("已走 ${state.actions} 步 · 已吃 ${board.captured} 只羊")
                        if (!retired) {
                            val enabled = state.error == null && !state.saving
                            val finished = board.winner != TigerGoatWinner.NONE
                            if (!finished || state.roundLimit > state.completedRounds + 1) {
                                Button(model::togglePause, enabled = enabled,
                                    modifier = Modifier.testTag("tiger_goat_auto_pause")) {
                                    Text(if (state.paused) "继续演局" else "暂停演局")
                                }
                            }
                            if (finished) {
                                Button(model::openReplay, enabled = enabled,
                                    modifier = Modifier.testTag("tiger_goat_auto_open_replay")) { Text("逐步复盘") }
                                if (replay?.isFailure == true) Text("复盘无法读取，可重试",
                                    color = MaterialTheme.colorScheme.error)
                                Button(model::saveHighlight, enabled = enabled,
                                    modifier = Modifier.testTag("tiger_goat_auto_highlight")) { Text("收藏棋谱") }
                                highlightMessage?.let { Text(it) }
                                Button(model::startNext, enabled = enabled, modifier = Modifier.testTag("tiger_goat_auto_next")) {
                                    Text("开始新一组")
                                }
                            }
                            FilterChip(selected = state.roundLimit > 0,
                                onClick = { model.changeRoundLimit(if (state.roundLimit > 0) 0 else 2) },
                                label = { Text("自动续局") }, enabled = enabled,
                                modifier = Modifier.testTag("tiger_goat_auto_series_toggle"))
                            if (state.roundLimit > 0) {
                                val completed = state.completedRounds + if (finished) 1 else 0
                                Text("已完成 $completed 局 · 上限 ${state.roundLimit} 局",
                                    modifier = Modifier.testTag("tiger_goat_auto_series_count"))
                                Row {
                                    TextButton(onClick = { model.changeRoundLimit(state.roundLimit - 1) },
                                        enabled = enabled && state.roundLimit > 2,
                                        modifier = Modifier.testTag("tiger_goat_auto_series_decrease")) { Text("减一局") }
                                    TextButton(onClick = { model.changeRoundLimit(state.roundLimit + 1) },
                                        enabled = enabled && state.roundLimit < TigerGoatAutoCheckpoint.MAX_ROUND_LIMIT,
                                        modifier = Modifier.testTag("tiger_goat_auto_series_increase")) { Text("加一局") }
                                }
                            }
                            if (!finished) {
                                AutoPlaybackSpeedSlider(state.speed, enabled, "tiger_goat_auto_speed", model::changeSpeed)
                                for ((speed, label) in playbackSpeeds) {
                                    FilterChip(selected = state.speed == speed, onClick = { model.changeSpeed(speed) },
                                        label = { Text(label) }, enabled = enabled,
                                        modifier = Modifier.testTag("tiger_goat_auto_speed_$speed"))
                                }
                            }
                        }
                        AutoPlayFeedback(state, retired, leaveFailed, model::retry)
                    }
                }
            } else {
                AutoPlayFeedback(state, retired, leaveFailed, model::retry)
            }
        }
    }
}

@Composable
private fun AutoPlayFeedback(state: TigerGoatAutoState, retired: Boolean, leaveFailed: Boolean, retry: () -> Unit) {
    val failure = when {
        leaveFailed -> "对局资源释放失败"
        retired -> "请返回后重新打开虎羊棋"
        state.error == TigerGoatAutoState.Failure.LOAD -> "演局存档无法载入"
        state.error == TigerGoatAutoState.Failure.SAVE -> "演局保存失败"
        state.error == TigerGoatAutoState.Failure.SEARCH -> "AI 暂时无法行棋"
        else -> null
    }
    if (failure != null) {
        Text(failure, color = MaterialTheme.colorScheme.error)
        if (!retired) TextButton(retry, modifier = Modifier.testTag("tiger_goat_auto_retry")) { Text("重试") }
    } else if (state.saving) Text("正在保存…")
    else if (state.board == null) Text("正在载入…")
}

private val playbackSpeeds = listOf(500 to "0.5×", 1_000 to "1×", 2_000 to "2×", 3_000 to "3×", 4_000 to "4×")
