package com.masterofchessstrategy.games.tiger_goat.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.games.tiger_goat.TigerGoatGameScreen
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun TigerGoatFormalRoute(model: TigerGoatFormalViewModel, onBack: () -> Unit, soundEnabled: Boolean = false) {
    val page by model.uiState.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val stage by lifecycle.currentStateAsState()
    ChineseChessSoundEffect(model.sounds, soundEnabled && !leaving && !page.retired &&
        stage.isAtLeast(Lifecycle.State.STARTED))
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmRecoveryRestart by remember { mutableStateOf(false) }
    var exitError by remember { mutableStateOf<String?>(null) }
    val searching = page.thinking || page.hintInProgress
    LaunchedEffect(model, lifecycle, searching) {
        if (searching) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                model.advance()
                delay(50)
            }
        }
    }
    fun leaveNow() {
        if (leaving) return
        leaving = true
        scope.launch {
            try {
                model.beginRetirement().await()
                onBack()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                exitError = "对局资源释放失败，请重试返回"
            } finally {
                leaving = false
            }
        }
    }
    fun leave() {
        if (!page.retired && (page.busy || page.canRetrySave)) confirmLeave = true
        else leaveNow()
    }
    BackHandler { leave() }
    val spec = page.boardSpec
    val game = page.game
    if (spec != null && game != null) {
        val side = if (page.config?.humanSide == 2) "执羊" else "执虎"
        val hint = page.hint
        val status = when {
            page.hintInProgress -> "正在生成提示…"
            page.hintUnavailable -> "暂时无法生成提示，可继续行棋或重试"
            else -> hint?.describeHint()
        }
        TigerGoatGameScreen(spec, game.copy(feedback = if (page.thinking) "AI 正在行棋…" else game.feedback),
            model::tap, model::endChain, model::undo, model::restart, model::resign, ::leave, model::passGoat,
            modifier = Modifier.testTag("tiger_goat_formal_board"), title = "正式人机 · ${page.config?.tier?.label.orEmpty()} · $side",
            hintRemaining = page.hintRemaining, undoRemaining = page.undoRemaining,
            onHint = model::requestHint, hintEnabled = page.canRequestHint, hintStatus = status,
            hintedPoints = hint?.let { setOf(it.from, it.to).filter { point -> point >= 0 }.toSet() }.orEmpty(),
            resignNotice = "确认后本局判对方获胜，终局不可悔棋。",
            onNextGame = model::startNextGame)
    } else {
        Column(Modifier.padding(24.dp)) {
            Text("正在载入正式人机…")
            TextButton(onClick = ::leave) { Text("返回") }
        }
    }
    val error = exitError ?: page.error ?: if (page.retired && !leaving) "请返回后重新打开虎羊棋" else null
    if (error != null && !confirmLeave && !confirmRecoveryRestart) {
        AlertDialog(onDismissRequest = {}, title = { Text("正式人机暂未就绪") }, text = { Text(error) },
            confirmButton = { TextButton(onClick = ::leaveNow, enabled = !leaving) { Text("返回") } },
            dismissButton = {
                if (!page.retired) when {
                    page.canRetrySave -> TextButton(onClick = model::retrySave) { Text("重试保存") }
                    page.canRetryAi -> Column {
                        TextButton(onClick = model::retryAi) { Text("重试 AI") }
                        if (game?.canUndo == true) TextButton(onClick = model::undo) { Text("悔棋") }
                    }
                    page.recoveryBlocked -> Column {
                        TextButton(onClick = model::retryLoad) { Text("重试载入") }
                        if (page.canRestartRecovery) TextButton(
                            onClick = { confirmRecoveryRestart = true },
                            modifier = Modifier.testTag("tiger_goat_recovery_restart"),
                        ) { Text("重开对局") }
                    }
                    else -> Unit
                }
            })
    }
    if (confirmRecoveryRestart && page.canRestartRecovery) {
        AlertDialog(
            onDismissRequest = { confirmRecoveryRestart = false },
            title = { Text("覆盖损坏存档并重开？") },
            text = { Text("确认后将以新的正式人机对局替换此存档。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRecoveryRestart = false
                    model.restart()
                }, modifier = Modifier.testTag("tiger_goat_recovery_confirm")) { Text("确认重开") }
            },
            dismissButton = { TextButton(onClick = { confirmRecoveryRestart = false }) { Text("取消") } },
        )
    }
    if (confirmLeave) {
        AlertDialog(onDismissRequest = { confirmLeave = false }, title = { Text("对局正在保存") },
            text = { Text("退出后将从最后成功保存的棋局继续。") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; leaveNow() }) { Text("仍然返回") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("取消") } })
    }
}

private fun TigerGoatAction.describeHint(): String? = when (kind) {
    TigerGoatActionKind.REMOVE_GOAT -> "建议移除落点 $from 的羊"
    TigerGoatActionKind.PLACE_GOAT -> "建议在落点 $to 摆羊"
    TigerGoatActionKind.STEP -> "建议从落点 $from 走到 $to"
    TigerGoatActionKind.CAPTURE -> "建议从落点 $from 跳吃至 $to"
    TigerGoatActionKind.END_CHAIN -> "建议结束连跳"
    TigerGoatActionKind.PASS_GOAT -> "建议羊方停着"
    TigerGoatActionKind.RESIGN -> null
}
