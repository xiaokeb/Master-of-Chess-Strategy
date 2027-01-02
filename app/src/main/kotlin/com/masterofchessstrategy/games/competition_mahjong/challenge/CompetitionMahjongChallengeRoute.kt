package com.masterofchessstrategy.games.competition_mahjong.challenge

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.ui.ChineseChessSoundEffect
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.masterofchessstrategy.games.competition_mahjong.MahjongTile
import com.masterofchessstrategy.games.competition_mahjong.competitionMahjongTileName

@Composable
fun CompetitionMahjongChallengeRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    repository: CompetitionMahjongChallengeProgressRepository,
    ownerKey: String,
    soundEnabled: Boolean,
    onWriterReady: (CompetitionMahjongChallengeViewModel) -> Unit,
    initialQuery: String = "",
) {
    val factory = remember(repository, ownerKey) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CompetitionMahjongChallengeViewModel(repository).also(onWriterReady) as T
        }
    }
    val game: CompetitionMahjongChallengeViewModel = viewModel(
        key = ownerKey, factory = factory)
    SideEffect { onWriterReady(game) }
    val state by game.state.collectAsState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (soundEnabled && lifecycle.isAtLeast(Lifecycle.State.STARTED) && !state.closed) {
        ChineseChessSoundEffect(game.sounds, enabled = true)
    }
    BackHandler(onBack = onBack)
    CompetitionMahjongChallengeScreen(
        state = state,
        initialQuery = initialQuery,
        onAnswer = { game.answer(it) },
        onSelect = { game.select(it) },
        onThemedSelect = { game.select(it, CompetitionMahjongChallengeMode.THEME) },
        onDaily = { game.openDaily() },
        onRandom = { theme, level, query -> game.openRandom(theme, level, query) },
        onReset = { game.reset() },
        onRetry = { game.retry() },
        onBack = onBack,
        modifier = modifier,
        onDiscard = { game.discard(it) },
        onConfirmWin = { game.confirmWin() },
        onPassClaim = { game.passClaim() },
        onDeclareKong = { game.declareKong() },
    )
}

@Composable
internal fun CompetitionMahjongChallengeScreen(
    state: CompetitionMahjongChallengeUiState,
    onAnswer: (String) -> Unit,
    onSelect: (String) -> Unit,
    onThemedSelect: (String) -> Unit,
    onDaily: () -> Unit,
    onRandom: (CompetitionMahjongChallengeTheme?, CompetitionMahjongChallengeLevel?, String) -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onDiscard: (Int) -> Unit = {},
    onConfirmWin: () -> Unit = {},
    onPassClaim: () -> Unit = {},
    onDeclareKong: () -> Unit = {},
    initialQuery: String = "",
) {
    var query by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var fromResult by rememberSaveable(initialQuery) { mutableStateOf(initialQuery.isNotEmpty()) }
    var catalogOpen by rememberSaveable(initialQuery) { mutableStateOf(fromResult) }
    fun closeCatalog() {
        if (fromResult) onBack() else catalogOpen = false
    }
    var theme by remember { mutableStateOf<CompetitionMahjongChallengeTheme?>(null) }
    var level by remember { mutableStateOf<CompetitionMahjongChallengeLevel?>(null) }
    val exercise = state.exercise
    Surface(modifier.fillMaxSize().testTag("competition_mahjong_challenge_screen")) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
            val question: @Composable (Modifier) -> Unit = { panel ->
                // 结算时将最终手牌移到奖励旁，避免沿用答题时的滚动位置。
                val settled = exercise?.roundFan != null
                val questionScroll = key(exercise?.challenge?.id, settled) { rememberScrollState() }
                Column(panel.verticalScroll(questionScroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("国标麻将 · 牌型训练", style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = onBack, enabled = !state.loading,
                            modifier = Modifier.testTag("competition_mahjong_challenge_back")) { Text("返回") }
                    }
                    Text("已完成 ${state.completedIds.size}/${CompetitionMahjongChallengeLibrary.challenges.size}")
                    if (settled && exercise != null) ChallengeHand(exercise.visibleHand)
                    val rewards = competitionChallengeRewards(state.completedIds)
                    Text("训练奖励 ${rewards.stars} 星 · ${rewards.score} 分",
                        modifier = Modifier.testTag("competition_mahjong_challenge_rewards"))
                    Text(state.mode.label + if (state.mode == CompetitionMahjongChallengeMode.DAILY)
                        " · ${state.dailyDate}" else "", modifier = Modifier.testTag("competition_mahjong_challenge_mode"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { catalogOpen = true }, enabled = state.canOperate,
                            modifier = Modifier.testTag("competition_mahjong_challenge_catalog")) { Text("题目目录") }
                        OutlinedButton(onClick = onDaily, enabled = state.canOperate,
                            modifier = Modifier.testTag("competition_mahjong_challenge_daily")) { Text("每日牌型") }
                        OutlinedButton(onClick = { onRandom(null, null, "") }, enabled = state.canOperate,
                            modifier = Modifier.testTag("competition_mahjong_challenge_random")) { Text("随机挑战") }
                    }
                    if (exercise != null) {
                        Text(exercise.challenge.title, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.testTag("competition_mahjong_challenge_title"))
                        Text("${exercise.challenge.level.label} · ${exercise.challenge.theme.label}")
                        Text(exercise.challenge.prompt,
                            modifier = Modifier.testTag("competition_mahjong_challenge_prompt"))
                        if (!settled) ChallengeHand(exercise.visibleHand)
                        if (exercise.flowers.isNotEmpty()) {
                            Text("补花 " + exercise.flowers.joinToString("、", transform = ::competitionMahjongTileName),
                                modifier = Modifier.testTag("competition_mahjong_challenge_flowers"))
                        }
                        exercise.winningTile?.let { tile ->
                            val name = competitionMahjongTileName(tile)
                            val source = exercise.discardFromSeat
                            Text(when {
                                exercise.challenge.id == CompetitionMahjongPracticePosition.CHICKEN_ID ||
                                    CompetitionMahjongPracticePosition.waitKind(exercise.challenge.id) != null ->
                                    "吃 123万 · 东家弃牌 $name"
                                exercise.challenge.id == CompetitionMahjongPracticePosition.MELDED_ID ->
                                    "吃 123万 · 碰 5条、8筒、中 · 东家弃牌 $name"
                                source == null -> "本次摸牌 $name"
                                exercise.robbingKong -> "${competitionMahjongTileName(27 + source)}家加杠 $name"
                                else -> "${competitionMahjongTileName(27 + source)}家弃牌 $name"
                            })
                        }
                        if (exercise.declaredKongs > 0 && exercise.nextKong != null) {
                            val declared = exercise.concealedKongs.take(exercise.declaredKongs)
                                .joinToString("、", transform = ::competitionMahjongTileName)
                            Text("已暗杠 $declared · 补牌 ${competitionMahjongTileName(checkNotNull(exercise.nextKong))}",
                                modifier = Modifier.testTag("competition_mahjong_challenge_first_kong"))
                        } else if (exercise.kongTraining && exercise.winningTile != null) {
                            val meld = when {
                                exercise.concealedKongs.size > 1 -> "已暗杠 " +
                                    exercise.concealedKongs.joinToString("、", transform = ::competitionMahjongTileName)
                                exercise.addedKong -> "已加杠 2万 · 原碰来自东家"
                                exercise.exposedKong -> "已直明杠 2万 · 来自东家"
                                else -> "已暗杠 2万"
                            }
                            Text(meld, modifier = Modifier.testTag("competition_mahjong_challenge_kong_meld"))
                        } else if (exercise.exposedKong) {
                            Text("东家弃牌 2万")
                        } else if (exercise.addedKong) {
                            Text("原碰 2万 · 来自东家")
                            if (exercise.awaitingKongResponses) {
                                Text("抢杠回应中 · 暂未补牌", modifier = Modifier.testTag("competition_mahjong_challenge_kong_pending"))
                            } else Text("本次摸牌 2万")
                        }
                        val source = exercise.challenge.sourceRuleSection?.let { "竞赛规则第 $it 节" }
                            ?: if (exercise.completed) {
                                "相关番种（含排斥项）" + exercise.challenge.sourceFanIds.sorted().joinToString("、") {
                                    "#$it ${CompetitionMahjongChallenges.fanName(it)}"
                                }
                            } else "官方番种 ID " + exercise.challenge.sourceFanIds.sorted().joinToString("、")
                        Text("规则索引：$source", style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("competition_mahjong_challenge_source"))
                    } else Text(if (state.loading) "正在读取牌型题…" else "牌型题暂不可用")
                }
            }
            val answers: @Composable (Modifier) -> Unit = { panel ->
                Column(panel.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (exercise != null) {
                        if (exercise.kongTraining && !exercise.completed) {
                            if (exercise.winningTile == null) Button(onClick = onDeclareKong, enabled = state.canOperate,
                                modifier = Modifier.testTag("competition_mahjong_challenge_declare_kong")) {
                                Text(when {
                                    exercise.awaitingKongResponses -> "查看三家回应"
                                    exercise.nextKong != null -> "暗杠 ${competitionMahjongTileName(checkNotNull(exercise.nextKong))}"
                                    else -> "${exercise.kongLabel} 2万"
                                })
                            } else Button(onClick = onConfirmWin, enabled = state.canOperate,
                                modifier = Modifier.testTag("competition_mahjong_challenge_confirm_win")) { Text("自摸") }
                        }
                        if (exercise.discardTraining && !exercise.completed) {
                            if (exercise.chosenDiscard == null) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    exercise.visibleHand.distinct().forEach { tile ->
                                        OutlinedButton(onClick = { onDiscard(tile) }, enabled = state.canOperate,
                                            modifier = Modifier.testTag("competition_mahjong_challenge_discard_$tile")) {
                                            Text("打出${competitionMahjongTileName(tile)}")
                                        }
                                    }
                                }
                            } else Button(onClick = onConfirmWin, enabled = state.canOperate,
                                modifier = Modifier.testTag("competition_mahjong_challenge_confirm_win")) {
                                Text(if (exercise.discardFromSeat == null) "自摸" else "点和")
                            }
                        }
                        if (exercise.responseTraining && !exercise.completed) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val selfDraw = exercise.discardFromSeat == null
                                OutlinedButton(onPassClaim, enabled = state.canOperate, modifier = Modifier.testTag(
                                    when {
                                        exercise.robbingKong -> "competition_mahjong_challenge_pass_kong"
                                        selfDraw -> "competition_mahjong_challenge_discard_final_draw"
                                        else -> "competition_mahjong_challenge_pass_discard"
                                    },
                                )) { Text(if (selfDraw) "打出东风" else "过") }
                                if (CompetitionMahjongPracticePosition.waitKind(exercise.challenge.id) != null) {
                                    for (kind in CompetitionMahjongPracticePosition.WaitKind.entries) {
                                        Button(onClick = { onAnswer(kind.key) }, enabled = state.canOperate,
                                            modifier = Modifier.testTag("competition_mahjong_challenge_wait_${kind.key}")) {
                                            Text("${kind.label}点和")
                                        }
                                    }
                                } else Button(onConfirmWin, enabled = state.canOperate,
                                    modifier = Modifier.testTag("competition_mahjong_challenge_confirm_win")) {
                                    Text(when {
                                        exercise.robbingKong -> "抢杠和"
                                        selfDraw -> "自摸"
                                        else -> "点和"
                                    })
                                }
                            }
                        }
                        exercise.challenge.choices.forEach { choice ->
                            val selected = exercise.selectedChoiceId == choice.id
                            if (selected) Button(onClick = { onAnswer(choice.id) },
                                enabled = state.canOperate && !exercise.completed,
                                modifier = Modifier.fillMaxWidth().testTag("competition_mahjong_challenge_choice_${choice.id}")) {
                                Text(choice.text)
                            } else OutlinedButton(onClick = { onAnswer(choice.id) },
                                enabled = state.canOperate && !exercise.completed,
                                modifier = Modifier.fillMaxWidth().testTag("competition_mahjong_challenge_choice_${choice.id}")) {
                                Text(choice.text)
                            }
                        }
                        Text(exercise.feedback, modifier = Modifier.testTag("competition_mahjong_challenge_feedback"),
                            color = if (exercise.completed) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                        exercise.roundFan?.let { fan ->
                            Column(Modifier.testTag("competition_mahjong_challenge_settlement"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("本盘总番 $fan")
                                    Text("尝试 ${exercise.attempts} 次")
                                }
                                exercise.qualifyingFan?.let { qualifying ->
                                    Text("计入起和 $qualifying 番 · 花牌 ${fan - qualifying} 分")
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    exercise.roundDeltas.forEachIndexed { seat, delta ->
                                        val wind = competitionMahjongTileName(27 + seat)
                                        Text("$wind ${if (delta > 0) "+$delta" else "$delta"}", maxLines = 1)
                                    }
                                }
                            }
                        }
                        if (exercise.roundFan == null) Text("尝试 ${exercise.attempts} 次")
                        if (exercise.completed && !state.needsSave) {
                            val index = CompetitionMahjongChallengeLibrary.challenges.indexOfFirst {
                                it.id == exercise.challenge.id }
                            Text(if (index < CompetitionMahjongChallengeLibrary.challenges.lastIndex) {
                                "本题完成，下一道主线题已解锁。"
                            } else "本题完成，主线训练已通关。", color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("competition_mahjong_challenge_completed"))
                            if (state.mode == CompetitionMahjongChallengeMode.MAINLINE &&
                                index < CompetitionMahjongChallengeLibrary.challenges.lastIndex) {
                                Button(onClick = { onSelect(CompetitionMahjongChallengeLibrary.challenges[index + 1].id) },
                                    enabled = state.canOperate && state.isUnlocked(
                                        CompetitionMahjongChallengeLibrary.challenges[index + 1].id),
                                    modifier = Modifier.testTag("competition_mahjong_challenge_next")) { Text("下一题") }
                            }
                        }
                        if (state.needsSave) Text("答案正确，完成进度尚未保存。",
                            modifier = Modifier.testTag("competition_mahjong_challenge_pending_save"))
                        OutlinedButton(onClick = onReset, enabled = state.canOperate && !exercise.completed) { Text("重置本题") }
                    }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("competition_mahjong_challenge_error"))
                        Button(onClick = onRetry, enabled = !state.loading,
                            modifier = Modifier.testTag("competition_mahjong_challenge_retry")) { Text("重试") }
                    }
                    Text("首次答对记录完成并解锁下一题；重复练习不会重复计完成。",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (maxWidth >= 650.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                question(Modifier.weight(1f).fillMaxHeight())
                answers(Modifier.width(360.dp).fillMaxHeight())
            } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                question(Modifier.fillMaxWidth().weight(1f))
                answers(Modifier.fillMaxWidth().heightIn(max = 320.dp))
            }
        }
    }
    if (catalogOpen) Dialog(onDismissRequest = ::closeCatalog,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val focus = LocalFocusManager.current
        // 横屏输入时保留查询和结果，收起键盘后恢复筛选项与统计。
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val filtered = remember(theme, level, query) { CompetitionMahjongChallenges.catalog(theme, level, query) }
        val unlockedCount = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id in state.completedIds }.size + 1
        val numbers = remember { CompetitionMahjongChallengeLibrary.challenges.mapIndexed { i, item -> item.id to i + 1 }.toMap() }
        val hasUnlocked = filtered.any { numbers.getValue(it.id) <= unlockedCount }
        val results: @Composable (Modifier) -> Unit = { bounds ->
            key(theme, level, query) {
                BoxWithConstraints(bounds) {
                    val columns = (maxWidth / (190.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, 5)
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (filtered.isEmpty()) Text("没有匹配的题目")
                        else if (!hasUnlocked) Text("先完成前置主线题，再挑战这些题目。")
                        filtered.chunked(columns).forEach { row ->
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { item ->
                                    val number = numbers.getValue(item.id)
                                    val current = item.id == exercise?.challenge?.id
                                    val unlocked = number <= unlockedCount
                                    val colors = MaterialTheme.colorScheme
                                    val status = when {
                                        item.id in state.completedIds -> "✓ 已完成"
                                        !unlocked -> "未解锁"
                                        else -> "可挑战"
                                    }
                                    Surface(onClick = {
                                        fromResult = false
                                        catalogOpen = false
                                        if (theme != null || level != null || query.isNotBlank()) onThemedSelect(item.id)
                                        else onSelect(item.id)
                                    }, enabled = state.canOperate && unlocked, shape = MaterialTheme.shapes.medium,
                                        color = when {
                                            current -> colors.primary
                                            unlocked -> colors.secondaryContainer
                                            else -> colors.surfaceContainer
                                        },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                            .testTag("competition_mahjong_challenge_item_${item.id}").semantics { selected = current }) {
                                        Column(Modifier.padding(10.dp)) {
                                            Text("$number. ${item.title}", style = MaterialTheme.typography.titleSmall)
                                            Text("${item.level.label} · $status" + if (current) " · 当前" else "",
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
        Surface(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)
            .testTag("competition_mahjong_challenge_catalog_dialog"),
            shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(query, { query = it.take(48) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        label = { Text(if (typing) "检索" else "题号、题名、番种或 #编号") },
                        modifier = Modifier.weight(1f).testTag("competition_mahjong_challenge_search"))
                    if (!typing) TextButton(onClick = { query = ""; theme = null; level = null; focus.clearFocus() },
                        modifier = Modifier.testTag("competition_mahjong_challenge_clear")) { Text("重置筛选") }
                    if (typing) {
                        TextButton(onClick = { focus.clearFocus() },
                            modifier = Modifier.testTag("competition_mahjong_challenge_hide_keyboard")) { Text("收起") }
                        results(Modifier.weight(1.25f).fillMaxHeight())
                    } else TextButton(onClick = ::closeCatalog) { Text("关闭") }
                }
                if (!typing) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(theme == null, { theme = null }, label = { Text("全部主题") })
                    CompetitionMahjongChallengeTheme.entries.forEach { option ->
                        FilterChip(theme == option, { theme = option }, label = { Text(option.label) },
                            modifier = Modifier.testTag("competition_mahjong_challenge_theme_${option.name}"))
                    }
                }
                if (!typing) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(level == null, { level = null }, label = { Text("全部难度") })
                    CompetitionMahjongChallengeLevel.entries.forEach { option ->
                        FilterChip(level == option, { level = option }, label = { Text(option.label) },
                            modifier = Modifier.testTag("competition_mahjong_challenge_level_${option.name}"))
                    }
                }
                if (!typing) results(Modifier.weight(1f).fillMaxWidth())
                if (!typing) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val completed = filtered.count { it.id in state.completedIds }
                    Text("已完成 $completed/${filtered.size} · 番种含排斥项",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f).testTag("competition_mahjong_challenge_filtered_progress"))
                    OutlinedButton(onClick = { fromResult = false; catalogOpen = false; onRandom(theme, level, query) },
                        enabled = state.canOperate && hasUnlocked,
                        modifier = Modifier.testTag("competition_mahjong_challenge_filtered_random")) {
                        Text("按筛选随机")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChallengeHand(tiles: List<Int>) {
    if (tiles.isEmpty()) return
    FlowRow(
        Modifier.testTag("competition_mahjong_challenge_hand"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tiles.forEach { MahjongTile(it, faceUp = true) }
    }
}
