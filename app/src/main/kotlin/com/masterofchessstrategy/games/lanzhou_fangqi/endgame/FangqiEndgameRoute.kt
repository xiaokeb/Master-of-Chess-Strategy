package com.masterofchessstrategy.games.lanzhou_fangqi.endgame

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSession
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiStoredMode
import com.masterofchessstrategy.games.lanzhou_fangqi.fangqiSound
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.delay
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiAction
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiPoint
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSide
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiBoard
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiFeedback
import com.masterofchessstrategy.games.lanzhou_fangqi.LanzhouFangqiInteraction
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningSnapshot
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiStorageEpochGate
import com.masterofchessstrategy.games.lanzhou_fangqi.data.RoomFangqiLearningStore
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun FangqiEndgameRoute(database: MocsDatabase, soundEnabled: Boolean, onBack: () -> Unit) {
    val gate = remember(database) { FangqiStorageEpochGate.forDatabase(database) }
    val owner = remember(gate) { gate.captureOwner() }
    val store = remember(database, owner) {
        RoomFangqiLearningStore(database, database.fangqiLearningProgressDao(), gate, owner)
    }
    val epoch by gate.epoch.collectAsState()
    val retired = epoch != owner.epoch
    var progress by remember(store) { mutableStateOf<FangqiLearningSnapshot?>(null) }
    var loadFailed by remember(store) { mutableStateOf(false) }
    var loadAttempt by remember(store) { mutableIntStateOf(0) }
    var selected by remember(store) { mutableStateOf<FangqiEndgame?>(null) }
    var dailyDate by remember(store) { mutableStateOf<LocalDate?>(null) }
    var selectingDaily by remember(store) { mutableStateOf(false) }
    var dailyFailed by remember(store) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var round by remember(store) { mutableIntStateOf(0) }
    var theme by rememberSaveable { mutableStateOf<FangqiEndgameTheme?>(null) }
    LaunchedEffect(store, loadAttempt, retired) {
        if (!retired) {
            try {
                progress = store.load()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadFailed = true
            }
        }
    }

    val puzzle = selected
    if (!retired && puzzle != null) {
        key(store, puzzle.id, round) {
            FangqiEndgameRound(
                puzzle = puzzle,
                soundEnabled = soundEnabled,
                dailyDate = dailyDate,
                completed = puzzle.id in checkNotNull(progress).completedEndgames,
                rewards = checkNotNull(progress).endgameRewards,
                onComplete = { bytes -> progress = store.completeEndgame(puzzle.id, bytes) },
                onRestart = { round++ },
                onList = {
                    selected = null
                    dailyDate = null
                },
            )
        }
    } else {
        BackHandler(onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
                .testTag("fangqi_endgame_catalog"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onBack, modifier = Modifier.testTag("fangqi_endgame_leave")) { Text("返回") }
            Text("兰州方棋 · 残局挑战", style = MaterialTheme.typography.titleLarge)
            val completed = progress?.completedEndgames
            when {
                retired -> Text("本地数据已替换，请返回后重新打开残局")
                loadFailed -> {
                    Text("暂时无法读取方棋残局进度")
                    Button(onClick = {
                        loadFailed = false
                        loadAttempt++
                    }) { Text("重试读取") }
                }
                completed == null -> Text("正在读取残局进度")
                else -> {
                    val puzzles = FangqiEndgameContent.puzzles
                    Text(if (theme == null) "简单 · 主线" else "简单 · 主题")
                    OutlinedButton(
                        onClick = {
                            if (!selectingDaily) {
                                selectingDaily = true
                                dailyFailed = false
                                scope.launch {
                                    try {
                                        val updated = store.selectDailyEndgame(LocalDate.now())
                                        val choice = checkNotNull(updated.dailyEndgame)
                                        progress = updated
                                        dailyDate = choice.date
                                        selected = FangqiEndgameContent.requirePuzzle(choice.puzzleId)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        dailyFailed = true
                                    } finally {
                                        selectingDaily = false
                                    }
                                }
                            }
                        },
                        enabled = !selectingDaily,
                        modifier = Modifier.testTag("fangqi_endgame_daily"),
                    ) { Text(if (selectingDaily) "正在打开每日挑战" else "每日挑战") }
                    if (dailyFailed) Text("每日挑战打开失败，请重试", modifier = Modifier.testTag("fangqi_endgame_daily_error"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(theme == null, onClick = { theme = null }, label = { Text("全部") },
                            modifier = Modifier.testTag("fangqi_endgame_theme_all"))
                        FangqiEndgameTheme.entries.forEach { candidate ->
                            FilterChip(theme == candidate, onClick = { theme = candidate }, label = { Text(candidate.title) },
                                modifier = Modifier.testTag("fangqi_endgame_theme_${candidate.name.lowercase()}"))
                        }
                    }
                    val visible = puzzles.withIndex().filter { theme == null || it.value.theme == theme }
                    val randomPool = visible.filter { it.index <= completed.size }
                    OutlinedButton(
                        onClick = { selected = randomPool.randomOrNull()?.value },
                        enabled = !selectingDaily && randomPool.isNotEmpty(),
                        modifier = Modifier.testTag("fangqi_endgame_random"),
                    ) { Text(if (theme == null) "随机挑战" else "随机挑战此主题") }
                    visible.forEach { (index, entry) ->
                        val open = index <= completed.size
                        val title = "${index + 1}. ${entry.title}"
                        val caption = when {
                            entry.id in completed -> "$title · 已通关"
                            open -> title
                            else -> "$title · 先完成上一关"
                        }
                        Button(
                            onClick = { selected = entry },
                            enabled = !selectingDaily && open,
                            modifier = Modifier.testTag("fangqi_endgame_${entry.id}"),
                        ) { Text(caption) }
                    }
                    Text("已通关 ${completed.size} / ${puzzles.size}")
                    FangqiEndgameRewards(checkNotNull(progress).endgameRewards)
                }
            }
        }
    }
}

/** Compare actual positions so selection, rejection and save retries stay silent. */
internal class FangqiEndgameTurn(private val session: FangqiSession, private val forcedReply: Boolean) {
    val interaction = LanzhouFangqiInteraction(session, humanSide = if (forcedReply) null else FangqiSide.RED)
    var replied = false
        private set

    fun tap(point: FangqiPoint, sound: (ChineseChessSoundCue) -> Unit) {
        if (interaction.state.value.snapshot.currentPlayer != FangqiSide.RED) return
        fun applyTap(target: FangqiPoint) {
            val before = interaction.state.value.snapshot
            interaction.tap(target)
            val after = interaction.state.value.snapshot
            if (before != after) sound(fangqiSound(before, after, FangqiStoredMode.HUMAN_VS_AI))
        }
        applyTap(point)
        if (!forcedReply || replied || interaction.state.value.snapshot.currentPlayer != FangqiSide.BLACK) return
        // 只执行原生规则给出的唯一黑方应手。
        val reply = session.legalActions().singleOrNull() as? FangqiAction.Move ?: return
        applyTap(reply.from)
        applyTap(reply.to)
        replied = interaction.state.value.snapshot.currentPlayer == FangqiSide.RED
    }
}

@Composable
private fun FangqiEndgameRound(
    puzzle: FangqiEndgame,
    soundEnabled: Boolean,
    dailyDate: LocalDate?,
    completed: Boolean,
    rewards: EndgameRewardTotals,
    onComplete: suspend (ByteArray) -> Unit,
    onRestart: () -> Unit,
    onList: () -> Unit,
) {
    val session = remember(puzzle) {
        try {
            puzzle.open()
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null
        }
    }
    if (session == null) {
        BackHandler(onBack = onList)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("暂时无法打开这道残局")
            Button(onRestart) { Text("重试") }
            OutlinedButton(onList) { Text("返回残局") }
        }
        return
    }
    val turn = remember(session) { FangqiEndgameTurn(session, puzzle.forcedReply) }
    val interaction = turn.interaction
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val audible = soundEnabled && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    // Replacing the stream on mute also cancels a queued forced reply.
    val sounds = remember(session, audible) { MutableSharedFlow<ChineseChessSoundCue>(extraBufferCapacity = 4) }
    val playback = remember(sounds) {
        sounds.transform { cue ->
            emit(cue)
            // Separate the two synchronous moves without delaying board input.
            if (cue == ChineseChessSoundCue.MOVE) delay(100)
        }
    }
    ChineseChessSoundEffect(playback, audible)
    fun play(point: FangqiPoint) {
        turn.tap(point) { if (audible) sounds.tryEmit(it) }
    }
    DisposableEffect(interaction) {
        onDispose {
            interaction.seal()
            session.close()
        }
    }
    val state by interaction.state.collectAsState()
    val snapshot = state.snapshot
    val won = snapshot.result == GameResult.FIRST_PLAYER_WIN
    val playable = snapshot.result == GameResult.ONGOING && snapshot.currentPlayer == FangqiSide.RED
    var retry by remember(session) { mutableIntStateOf(0) }
    var saveFailed by remember(session) { mutableStateOf(false) }
    val saving = won && !completed && !saveFailed
    LaunchedEffect(session, won, retry) {
        if (won && !completed) {
            try {
                onComplete(session.serialize())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                saveFailed = true
            }
        }
    }
    BackHandler { if (!saving) onList() }
    val status = when {
        won && completed -> "本题已通关"
        saveFailed -> "通关进度保存失败"
        saving -> "正在保存通关进度"
        !playable && puzzle.forcedReply && !turn.replied -> "黑方仍有多种走法，请重试"
        !playable -> "本回合未能获胜，请重试"
        state.feedback == FangqiFeedback.REPEATED -> "这一步会重复本题已出现的局面"
        state.feedback == FangqiFeedback.SELECT_OWN -> "请先选一枚红子"
        state.feedback == FangqiFeedback.SELECT_CAPTURE -> "请选择一枚可吃的黑子"
        state.feedback != FangqiFeedback.NONE -> "这一步不能走"
        snapshot.pendingCaptures > 0 -> "红方待吃 ${snapshot.pendingCaptures} 子"
        turn.replied && puzzle.forcedBlockade -> "黑方已应手，请封住退路"
        turn.replied -> "黑方已应手，请回位成方"
        else -> "红方行棋"
    }
    Row(
        Modifier.fillMaxSize().padding(12.dp).testTag("fangqi_endgame_round"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FangqiBoard(state, if (playable) ::play else null, Modifier.weight(1f).fillMaxHeight())
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(puzzle.title, style = MaterialTheme.typography.titleLarge)
            if (dailyDate != null) Text("每日挑战 · $dailyDate", modifier = Modifier.testTag("fangqi_endgame_daily_date"))
            Text(puzzle.instruction)
            Text(status, Modifier.testTag("fangqi_endgame_status"))
            FangqiEndgameRewards(rewards)
            if (saveFailed) Button(onClick = {
                saveFailed = false
                retry++
            },
                modifier = Modifier.testTag("fangqi_endgame_retry_save")) { Text("重试保存") }
            OutlinedButton(onRestart, enabled = !saving, modifier = Modifier.testTag("fangqi_endgame_restart")) {
                Text("重来")
            }
            OutlinedButton(onList, enabled = !saving, modifier = Modifier.testTag("fangqi_endgame_back")) {
                Text("返回残局")
            }
        }
    }
}

@Composable
private fun FangqiEndgameRewards(rewards: EndgameRewardTotals) {
    Text("残局奖励 ${rewards.stars} 星 · ${rewards.score} 分", Modifier.testTag("fangqi_endgame_rewards"))
}
