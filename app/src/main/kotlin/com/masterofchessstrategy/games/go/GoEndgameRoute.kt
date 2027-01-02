package com.masterofchessstrategy.games.go

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import com.masterofchessstrategy.engine.*
import java.time.LocalDate

data class GoEndgameUiState(
    val loading: Boolean = true,
    val exercise: GoEndgameState? = null,
    val completedIds: Set<String> = emptySet(),
    val error: String? = null,
    val needsSave: Boolean = false,
    val mode: GoEndgameChallengeMode = GoEndgameChallengeMode.MAINLINE,
    val dailyDate: LocalDate? = null,
    val legacyNext: String? = null,
    val lockedRequestedPuzzleId: String? = null,
) {
    val canOperate get() = !loading && !needsSave && error == null && exercise != null
    val nextMainline get() = GoEndgameLibrary.mainline.firstOrNull { it.id !in completedIds }
    fun isUnlocked(id: String): Boolean {
        return id in completedIds || id == legacyNext || id == nextMainline?.id
    }
}

@Composable
fun GoEndgameRoute(onBack: () -> Unit, modifier: Modifier = Modifier,
    repository: GoEndgameProgressRepository? = null,
    viewModelKey: String = "go-endgame",
    onWriterReady: (ViewModel) -> Unit = {},
    initialPuzzleId: String? = null,
    sourceLessonTitle: String? = null,
    initialRequestState: SavedStateHandle? = null,
    soundEnabled: Boolean,
) {
    val context = LocalContext.current.applicationContext
    val storage = remember(context, repository) { repository ?: GoEndgameFileRepository(context) }
    val factory = remember(storage, onWriterReady, initialPuzzleId, initialRequestState) { object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            GoEndgameViewModel(storage, initialPuzzleId = initialPuzzleId,
                initialRequestState = initialRequestState ?: extras.createSavedStateHandle()).also(onWriterReady) as T
    } }
    val model: GoEndgameViewModel = viewModel(key = viewModelKey, factory = factory)
    onWriterReady(model)
    val state by model.state.collectAsState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (soundEnabled && lifecycle.isAtLeast(Lifecycle.State.STARTED)) {
        ChineseChessSoundEffect(model.sounds, enabled = true)
    }
    GoEndgameScreen(state, model::answer, { model.select(it) }, model::reset, model::retry, onBack, modifier,
        onDaily = model::openDaily, onRandom = model::openRandom,
        onThemedSelect = { model.select(it, GoEndgameChallengeMode.THEME) },
        onRequiredMainline = model::openRequiredMainline, sourceLessonTitle = sourceLessonTitle)
}

@Composable
fun GoEndgameScreen(
    state: GoEndgameUiState,
    onAnswer: (BoardPosition) -> Unit,
    onSelect: (String) -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onDaily: () -> Unit = {},
    onRandom: (GoEndgameTheme?, GoEndgameLevel?) -> Unit = { _, _ -> },
    onThemedSelect: (String) -> Unit = onSelect,
    onRequiredMainline: () -> Unit = {},
    sourceLessonTitle: String? = null,
) {
    var catalog by remember { mutableStateOf(false) }
    var theme by remember { mutableStateOf<GoEndgameTheme?>(null) }
    var level by remember { mutableStateOf<GoEndgameLevel?>(null) }
    val exercise = state.exercise
    Surface(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
            val board: @Composable (Modifier) -> Unit = { boardModifier ->
                if (exercise == null) Box(boardModifier) { Text(when {
                    state.loading -> "正在验证残局…"
                    state.lockedRequestedPuzzleId != null -> "对应练习尚未解锁，请先完成前置主线。"
                    else -> "残局暂不可用"
                }) }
                else {
                    val puzzle = exercise.puzzle
                    val marked = when {
                        puzzle.theme == GoEndgameTheme.CAPTURE -> puzzle.captured.filter {
                            exercise.stones[it.y * puzzle.boardSize + it.x] == GoStone.WHITE.code
                        }
                        !exercise.completed -> puzzle.targetStones
                        puzzle.theme == GoEndgameTheme.LIFE -> exercise.trueEyes
                        else -> emptySet()
                    }
                    val highlighted = marked.map { it.y * puzzle.boardSize + it.x }.toSet()
                    GoBoard(puzzle.boardSize, exercise.stones,
                        { x, y -> onAnswer(BoardPosition(x, y)) }, boardModifier,
                        lastMoveIndex = exercise.lastMoveIndex, highlightedPoints = highlighted,
                        interactionEnabled = state.canOperate && !exercise.completed)
                }
            }
            val controls: @Composable (Modifier) -> Unit = { controlsModifier ->
                val scroll = key(exercise?.puzzle?.id) { rememberScrollState() }
                Column(controlsModifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("围棋死活练习", style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = onBack, modifier = Modifier.testTag("go_endgame_back")) {
                            Text(if (sourceLessonTitle == null) "返回" else "返回知识点")
                        }
                    }
                    if (sourceLessonTitle != null) Text("来自知识点：$sourceLessonTitle",
                        Modifier.testTag("go_endgame_source_lesson"))
                    state.lockedRequestedPuzzleId?.let { id ->
                        val target = GoEndgameLibrary.puzzle(id)
                        val prerequisite = state.nextMainline
                        Text("${target?.title ?: "对应练习"}尚未解锁。请从“${prerequisite?.title ?: "主线"}”开始完成前置关卡。",
                            Modifier.testTag("go_endgame_practice_locked"))
                        Button(onClick = onRequiredMainline,
                            enabled = !state.loading && !state.needsSave && state.error == null && prerequisite != null,
                            modifier = Modifier.testTag("go_endgame_required_mainline")) { Text("先做前置主线") }
                    }
                    if (exercise != null) {
                        Text(exercise.puzzle.title, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.testTag("go_endgame_title"))
                        Text("${exercise.puzzle.level.label} · ${exercise.puzzle.theme.label}")
                        Text(exercise.feedback, modifier = Modifier.testTag("go_endgame_feedback"))
                        if (exercise.completed && !state.needsSave) Text("本关完成", color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("go_endgame_completed"))
                        if (state.needsSave) Text(
                            if (exercise.completed) "本题已解，通关进度尚未保存。" else "残局进度尚未保存。",
                            modifier = Modifier.testTag("go_endgame_pending_save"),
                        )
                        if (!exercise.completed && exercise.feedback != exercise.puzzle.instruction) Text(exercise.puzzle.instruction)
                        Text("尝试 ${exercise.attempts} 次")
                        Text(if (exercise.puzzle.id in state.completedIds) "首通奖励已计入"
                            else "首通奖励 1 星 · ${exercise.puzzle.level.firstClearScore} 分")
                        OutlinedButton(onClick = onReset, enabled = state.canOperate) { Text("重置本关") }
                        val next = state.nextMainline
                        if (exercise.completed && state.mode == GoEndgameChallengeMode.MAINLINE && next != null) Button(
                            onClick = { onSelect(next.id) }, enabled = state.canOperate && next.id != exercise.puzzle.id) {
                            Text("下一关")
                        }
                        if (state.mode != GoEndgameChallengeMode.MAINLINE) OutlinedButton(onClick = {
                            onSelect((next ?: GoEndgameLibrary.mainline.last()).id)
                        }, enabled = state.canOperate) { Text("返回主线") }
                    }
                    Text("项目自编种子题 · 已完成 ${state.completedIds.size}/${GoEndgameLibrary.puzzles.size}")
                    val rewards = GoEndgameLibrary.rewards(state.completedIds)
                    Text("残局奖励 ${rewards.stars} 星 · ${rewards.score} 分",
                        modifier = Modifier.testTag("go_endgame_rewards"))
                    Text(state.mode.label + if (state.mode == GoEndgameChallengeMode.DAILY) " · ${state.dailyDate}" else "",
                        modifier = Modifier.testTag("go_endgame_mode"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { catalog = true }, enabled = state.canOperate,
                            modifier = Modifier.testTag("go_endgame_catalog")) { Text("关卡目录") }
                        OutlinedButton(onClick = onDaily, enabled = state.canOperate,
                            modifier = Modifier.testTag("go_endgame_daily")) { Text("每日残局") }
                        OutlinedButton(onClick = { onRandom(null, null) }, enabled = state.canOperate,
                            modifier = Modifier.testTag("go_endgame_random")) { Text("随机挑战") }
                    }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error);
                        Button(onClick = onRetry, enabled = !state.loading) { Text("重试") } }
                }
            }
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                board(Modifier.weight(1f).fillMaxSize()); controls(Modifier.width(340.dp))
            } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                board(Modifier.weight(1f).fillMaxWidth()); controls(Modifier.fillMaxWidth().height(300.dp))
            }
        }
    }
    if (catalog) Dialog(onDismissRequest = { catalog = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp).testTag("go_catalog_panel"),
            shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                val filtered = GoEndgameChallenges.catalog(theme, level).sortedBy { it.level }
                val completed = filtered.count { it.id in state.completedIds }
                val unlocked = filtered.count { state.isUnlocked(it.id) }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(level == null, { level = null }, label = { Text("全部难度") })
                    GoEndgameLevel.entries.forEach { option ->
                        val chapter = GoEndgameChallenges.catalog(level = option)
                        val locked = chapter.none { state.isUnlocked(it.id) }
                        val clears = chapter.count { it.id in state.completedIds }
                        FilterChip(level == option, { level = option },
                            label = { Text(option.label + if (locked) " · 未解锁" else " $clears/${chapter.size}") },
                            modifier = Modifier.testTag("go_endgame_level_${option.name}"))
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(theme == null, { theme = null }, label = { Text("全部主题") })
                    GoEndgameTheme.entries.forEach { option ->
                        FilterChip(theme == option, { theme = option }, label = { Text(option.label) },
                            modifier = Modifier.testTag("go_endgame_filter_${option.name}"))
                    }
                }
                // Reset only the grid scroll when a filter changes. Keep the original mainline numbers.
                key(theme, level) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val columns = (maxWidth / (178.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, 5)
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (filtered.isEmpty()) Text("当前筛选没有题目。")
                            else if (unlocked == 0) Text("先完成前置主线关卡，再挑战这些题目。")
                            filtered.chunked(columns).forEach { row ->
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { puzzle ->
                                        GoPuzzleCard(puzzle, state, Modifier.weight(1f).fillMaxHeight()) {
                                            catalog = false
                                            if (theme != null || level != null) onThemedSelect(puzzle.id) else onSelect(puzzle.id)
                                        }
                                    }
                                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("已完成 $completed/${filtered.size}", style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.testTag("go_catalog_progress"))
                        LinearProgressIndicator(progress = { completed.toFloat() / filtered.size.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedButton(onClick = { catalog = false; onRandom(theme, level) },
                        enabled = state.canOperate && unlocked > 0,
                        modifier = Modifier.testTag("go_endgame_filtered_random")) { Text("随机挑战") }
                    TextButton(onClick = { catalog = false }) { Text("关闭") }
                }
            }
        }
    }
}

@Composable
private fun GoPuzzleCard(puzzle: GoEndgamePuzzle, state: GoEndgameUiState, modifier: Modifier, onClick: () -> Unit) {
    val current = puzzle.id == state.exercise?.puzzle?.id
    val unlocked = state.isUnlocked(puzzle.id)
    val number = GoEndgameLibrary.puzzles.indexOf(puzzle) + 1
    val status = when {
        puzzle.id in state.completedIds -> "✓ 已完成"
        !unlocked -> "未解锁"
        else -> "可挑战"
    }
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, enabled = unlocked && state.canOperate, shape = MaterialTheme.shapes.medium,
        color = when {
            current -> colors.primary
            unlocked -> colors.secondaryContainer
            else -> colors.surfaceContainer
        },
        modifier = modifier.testTag("go_endgame_puzzle_${puzzle.id}").semantics { selected = current }) {
        Column(Modifier.padding(12.dp)) {
            Text("$number. ${puzzle.title}", style = MaterialTheme.typography.titleSmall)
            Text("${puzzle.level.label} · $status" + if (current) " · 当前" else "",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}
