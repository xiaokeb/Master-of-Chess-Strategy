package com.masterofchessstrategy.games.tiger_goat.endgame

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.tiger_goat.TigerGoatBoard
import com.masterofchessstrategy.games.tiger_goat.TigerGoatPhase
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatStorageEpochGate
import com.masterofchessstrategy.progress.EndgameRewardTotals
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch

@Composable
internal fun TigerGoatEndgameRoute(database: MocsDatabase, soundEnabled: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val gate = remember(database) { TigerGoatStorageEpochGate.forDatabase(database) }
    val epoch by gate.epoch.collectAsState()
    key(epoch) {
        val repository = remember(context, database) {
            RoomTigerGoatEndgameProgressRepository(database, TigerGoatEndgameLegacySource.from(context, database))
        }
        TigerGoatEndgameRoute(repository, soundEnabled, onBack)
    }
}

@Composable
internal fun TigerGoatEndgameRoute(
    repository: TigerGoatEndgameProgressRepository,
    soundEnabled: Boolean,
    onBack: () -> Unit,
) {
    var mirrored by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTheme by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedChapter by rememberSaveable { mutableStateOf<String?>(null) }
    var activeDailyDate by rememberSaveable { mutableStateOf<String?>(null) }
    var progress by remember(repository) { mutableStateOf<TigerGoatEndgameProgress?>(null) }
    var loadingFailed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var attemptNumber by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var openingDaily by remember { mutableStateOf(false) }
    var dailyOpenFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(repository, reload) {
        loadingFailed = false
        try {
            progress = repository.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadingFailed = true
        }
    }

    val loaded = progress
    val puzzle = TigerGoatEndgamePuzzle.entries.firstOrNull { it.id == selection && loaded?.isOpen(it) == true }
    fun back() {
        if (saving || openingDaily) return
        if (puzzle == null) onBack() else {
            mirrored = false
            selection = null
            activeDailyDate = null
        }
    }
    fun open(level: TigerGoatEndgamePuzzle) {
        activeDailyDate = null
        selection = level.id
    }
    fun openDaily() {
        if (openingDaily) return
        val date = LocalDate.now()
        openingDaily = true
        dailyOpenFailed = false
        scope.launch {
            try {
                val updated = repository.selectDaily(date)
                val daily = checkNotNull(updated.daily)
                progress = updated
                activeDailyDate = daily.date.toString()
                selection = daily.puzzle.id
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                dailyOpenFailed = true
            } finally {
                openingDaily = false
            }
        }
    }
    BackHandler(onBack = ::back)

    Surface(Modifier.fillMaxSize().testTag("tiger_goat_endgame")) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (mirrored && puzzle == TigerGoatEndgamePuzzle.LEFT_ESCAPE) "截住右路" else puzzle?.title ?: "虎羊棋残局挑战", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = ::back, enabled = !saving && !openingDaily) {
                    Text(if (puzzle == null) "返回" else "返回关卡")
                }
            }
            when {
                loadingFailed -> {
                    Text("残局进度无法读取，原记录已保留。", color = MaterialTheme.colorScheme.error)
                    Button(onClick = { reload++ }) { Text("重试读取") }
                }
                loaded == null -> Text("正在读取残局进度…")
                puzzle == null -> Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TigerGoatEndgameRewards(loaded.endgameRewards)
                    val theme = TigerGoatEndgameTheme.entries.firstOrNull { it.name == selectedTheme }
                    val chapterFilter = TigerGoatEndgameChapter.entries.firstOrNull { it.name == selectedChapter }
                    val catalog = TigerGoatEndgameChallenges.catalog(theme, chapterFilter)
                    val randomPool = TigerGoatEndgameChallenges.randomPool(catalog, loaded)
                    val next = loaded.next
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = chapterFilter == null, onClick = { selectedChapter = null },
                            label = { Text("全部难度") }, modifier = Modifier.testTag("tiger_goat_endgame_chapter_all"))
                        for (option in TigerGoatEndgameChapter.entries) {
                            FilterChip(selected = chapterFilter == option, onClick = { selectedChapter = option.name },
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("tiger_goat_endgame_chapter_${option.name}"))
                        }
                        FilterChip(selected = theme == null, onClick = { selectedTheme = null },
                            label = { Text("全部主题") }, modifier = Modifier.testTag("tiger_goat_endgame_theme_all"))
                        for (option in TigerGoatEndgameTheme.entries) {
                            FilterChip(selected = theme == option, onClick = { selectedTheme = option.name },
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("tiger_goat_endgame_theme_${option.name}"))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { randomPool.randomOrNull()?.let(::open) },
                            enabled = !openingDaily && randomPool.isNotEmpty(), modifier = Modifier.testTag("tiger_goat_endgame_random")) {
                            Text(if (chapterFilter == null && theme == null) "随机挑战" else "按筛选随机")
                        }
                        Button(onClick = ::openDaily, enabled = !openingDaily,
                            modifier = Modifier.testTag("tiger_goat_endgame_daily")) {
                            Text(if (openingDaily) "正在打开每日挑战…" else "每日挑战")
                        }
                        // 主线按总进度推进，回到目录仍保留用户之前的筛选。
                        if (next != null) Button(onClick = { open(next) }, enabled = !openingDaily,
                            modifier = Modifier.testTag("tiger_goat_endgame_continue")) {
                            // 固定题号按入库顺序排列，跨章时可能变小。用章节和题名指明实际下一关。
                            Text("继续主线 · ${next.chapter.label} · ${next.title}")
                        }
                    }
                    if (randomPool.isEmpty()) Text(when {
                        catalog.isEmpty() -> "本篇暂无此主题，请切换难度或主题。"
                        chapterFilter == null -> "当前主题暂无已解锁关卡。"
                        else -> "筛选结果尚未解锁，请先继续主线。"
                    })
                    if (dailyOpenFailed) Text("每日挑战打开失败，请重试。", color = MaterialTheme.colorScheme.error)
                    for ((chapter, visibleLevels) in catalog.groupBy { it.chapter }) {
                        val chapterLevels = TigerGoatEndgamePuzzle.entries.filter { it.chapter == chapter }
                        val finished = chapterLevels.count(loaded::isComplete)
                        Text("${chapter.label} · 已通关 $finished/${chapterLevels.size}")
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val columns = (maxWidth / (220.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, 4)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (levels in visibleLevels.chunked(columns)) {
                                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (level in levels) {
                                            val status = when {
                                                loaded.isComplete(level) -> " · 已通关"
                                                !loaded.isOpen(level) && level == TigerGoatEndgamePuzzle.SEVEN_JUMPS ->
                                                    " · 完成困难篇后解锁"
                                                !loaded.isOpen(level) -> " · 完成上一关后解锁"
                                                else -> ""
                                            }
                                            Button(onClick = { open(level) }, enabled = !openingDaily && loaded.isOpen(level),
                                                shape = MaterialTheme.shapes.medium,
                                                modifier = Modifier.weight(1f).fillMaxHeight()
                                                    .testTag("tiger_goat_endgame_${level.id}")) {
                                                Text("${level.ordinal + 1}. ${level.title}$status")
                                            }
                                        }
                                        repeat(columns - levels.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> key(puzzle, attemptNumber, mirrored) {
                    var saved by remember { mutableStateOf(false) }
                    var saveFailed by remember { mutableStateOf(false) }
                    fun save() {
                        if (saving || saved) return
                        if (mirrored) {
                            // 换边只在原关通关后开放，不再提交首通或修改每日选择。
                            saved = true
                            return
                        }
                        saving = true
                        saveFailed = false
                        scope.launch {
                            try {
                                progress = repository.complete(puzzle)
                                saved = true
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                saveFailed = true
                            } finally {
                                saving = false
                            }
                        }
                    }
                    TigerGoatEndgameBoard(puzzle, Modifier.weight(1f), activeDailyDate, saving, saved, saveFailed,
                        soundEnabled = soundEnabled,
                        rewards = loaded.endgameRewards,
                        mirrored = mirrored, onSwitchSide = { mirrored = !mirrored },
                        onRestart = { attemptNumber++ }, onSolved = ::save)
                }
            }
        }
    }
}

@Composable
private fun TigerGoatEndgameBoard(
    puzzle: TigerGoatEndgamePuzzle,
    modifier: Modifier,
    dailyDate: String?,
    saving: Boolean,
    saved: Boolean,
    saveFailed: Boolean,
    soundEnabled: Boolean,
    rewards: EndgameRewardTotals,
    onRestart: () -> Unit,
    onSolved: () -> Unit,
    mirrored: Boolean,
    onSwitchSide: () -> Unit,
) {
    var opened by remember { mutableStateOf<TigerGoatEndgameAttempt?>(null) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(puzzle) {
        val attempt = try {
            TigerGoatEndgameAttempt(puzzle, mirrored)
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null
        }
        opened = attempt
        failed = attempt == null
        onDispose { attempt?.close() }
    }

    val attempt = opened
    if (attempt == null) {
        if (failed) {
            Text("残局局面无法读取。", color = MaterialTheme.colorScheme.error)
            Button(onClick = onRestart) { Text("重试开局") }
        } else {
            Text("正在准备残局…")
        }
        return
    }

    val board by attempt.board.collectAsState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val audible = soundEnabled && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    val sounds = remember(attempt) { MutableSharedFlow<List<ChineseChessSoundCue>>(extraBufferCapacity = 4) }
    if (audible) {
        // 只延后同一步的虎方应手。静音、后台或离开本题即取消待播事件。
        val playback = remember(sounds) {
            sounds.transform { cues ->
                cues.forEachIndexed { index, cue ->
                    if (index > 0) delay(100)
                    emit(cue)
                }
            }
        }
        ChineseChessSoundEffect(playback, enabled = true)
    }
    var result by remember(attempt) { mutableStateOf(TigerGoatEndgameResult.PLAYING) }
    fun takeAction(action: () -> List<ChineseChessSoundCue>) {
        if (result != TigerGoatEndgameResult.PLAYING) return
        val cues = action()
        if (audible && cues.isNotEmpty()) sounds.tryEmit(cues)
        result = attempt.result
        if (result == TigerGoatEndgameResult.SOLVED) onSolved()
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TigerGoatBoard(attempt.boardSpec, board.copy(busy = result != TigerGoatEndgameResult.PLAYING), { point ->
            takeAction { attempt.tap(point) }
        }, Modifier.weight(2f).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (dailyDate != null) {
                Text("每日挑战 · $dailyDate", Modifier.testTag("tiger_goat_endgame_daily_date"))
            }
            Text(if (mirrored) "换边练习。移羊逼虎沿右边线走，再封住退路。沿用本关首通奖励。"
                else puzzle.goal, style = MaterialTheme.typography.titleMedium)
            when {
                saved -> {
                    Text("已通关", Modifier.testTag("tiger_goat_endgame_completed"))
                    TigerGoatEndgameRewards(rewards)
                    if (puzzle == TigerGoatEndgamePuzzle.LEFT_ESCAPE) {
                        Button(onClick = onSwitchSide, modifier = Modifier.testTag("tiger_goat_endgame_switch_side")) {
                            Text(if (mirrored) "再练左路" else "换练右路")
                        }
                    }
                }
                saveFailed -> {
                    Text("已达到目标，进度保存失败。", color = MaterialTheme.colorScheme.error)
                    Button(onClick = onSolved) { Text("重试保存") }
                }
                saving -> Text("正在保存通关进度…")
                result == TigerGoatEndgameResult.MISSED -> Text("本次未达到目标，请重新挑战。",
                    Modifier.testTag("tiger_goat_endgame_missed"), color = MaterialTheme.colorScheme.error)
                else -> {
                    if (board.phase == TigerGoatPhase.CAPTURE_CHAIN) {
                        val remaining = board.pieces.count { it == 2 } - 7
                        Text("再跳吃 $remaining 只羊即可通关", Modifier.testTag("tiger_goat_endgame_remaining"))
                    }
                    if (puzzle.forcedTigerStep) {
                        val placing = puzzle.startsWithPlacement
                        Text(when {
                            puzzle.allowsTigerCapture -> {
                                val left = (puzzle.maxActions + 1) / 2 - attempt.tigerReplies
                                val response = when {
                                    attempt.tigerReplies == 0 -> "每步只留一种虎方应手"
                                    attempt.lastReplyCaptured -> "虎已跳吃一只羊"
                                    else -> "虎已走步"
                                }
                                "$response，羊方还可走 $left 步。"
                            }
                            puzzle.maxActions == 7 -> "只留唯一虎步，羊方还可走 ${4 - attempt.tigerReplies} 步。"
                            puzzle.maxActions == 5 && attempt.tigerReplies == 0 -> "请移羊，让虎只能走一步。"
                            puzzle.maxActions == 5 && attempt.tigerReplies == 1 -> "虎已退一步，请再逼退一次。"
                            attempt.tigerReplies > 0 && placing -> "虎已应手，请摆第二只羊。"
                            attempt.tigerReplies > 0 -> "虎已应手，请移羊封住退路。"
                            placing -> "两次摆羊，虎方自动走唯一应手。"
                            else -> "两次移羊，虎方自动走唯一应手。"
                        })
                    }
                    Text(board.message())
                    board.feedback?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (board.phase == TigerGoatPhase.CAPTURE_CHAIN) {
                        Button(onClick = { takeAction(attempt::endChain) },
                            modifier = Modifier.testTag("tiger_goat_endgame_end_chain")) { Text("结束连跳") }
                    }
                }
            }
            TextButton(onClick = onRestart, enabled = !saving && !saveFailed) { Text("重新挑战") }
        }
    }
}

@Composable
private fun TigerGoatEndgameRewards(rewards: EndgameRewardTotals) {
    Text("残局奖励 · ${rewards.stars} 星 / ${rewards.score} 积分", Modifier.testTag("tiger_goat_endgame_rewards"))
}
