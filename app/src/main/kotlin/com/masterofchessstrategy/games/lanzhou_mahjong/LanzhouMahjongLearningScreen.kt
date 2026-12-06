package com.masterofchessstrategy.games.lanzhou_mahjong

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun LanzhouMahjongLearningRoute(viewModel: LanzhouMahjongLearningViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val currentOnBack by rememberUpdatedState(onBack)
    var leaving by remember(viewModel) { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (!leaving) {
            leaving = true
            val completion = viewModel.beginRetirement()
            scope.launch {
                completion.await()
                currentOnBack()
            }
        }
    }
    val drill = state.drill
    if (drill != null && !state.retired) {
        BackHandler { if (!state.isBusy) viewModel.closeDrill() }
        LanzhouMahjongDrillScreen(drill, state, viewModel::chooseDrillTile, viewModel::declareDrillWin,
            viewModel::closeDrill, viewModel::retrySave, viewModel::reload)
    } else {
        BackHandler(onBack = leave)
        LanzhouMahjongLearningScreen(state, viewModel::selectLesson, viewModel::submit, viewModel::reload,
            leave, viewModel::retrySave, viewModel::openDrill)
    }
}

@Composable
internal fun LanzhouMahjongLearningScreen(
    state: LanzhouMahjongLearningState,
    onSelectLesson: (Int) -> Unit,
    onAnswer: (Int) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    onRetrySave: () -> Unit,
    onOpenDrill: (() -> Unit)? = null,
) {
    Surface(Modifier.fillMaxSize().testTag("lanzhou_mahjong_learning")) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onBack, enabled = !state.isBusy) { Text("返回") }
                Text("兰州麻将 · 规则与练习", style = MaterialTheme.typography.titleLarge)
            }
            if (state.retired) {
                Text(state.feedback ?: "请返回后重新进入教程")
            } else if (!state.loaded) {
                Text(state.feedback ?: "正在读取教程进度…")
                if (!state.isBusy && state.feedback != null) Button(onReload) { Text("重新读取") }
            } else {
                val lessons = LanzhouMahjongLearningLibrary.lessons
                Text("已掌握 ${state.completedCount}/${lessons.size} 课")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lessons.forEachIndexed { index, lesson ->
                        OutlinedButton({ onSelectLesson(index) },
                            enabled = !state.isBusy && !state.hasPendingSave && index <= state.completedCount,
                            modifier = Modifier.testTag("lanzhou_mahjong_lesson_$index")) {
                            Text("${index + 1} · ${lesson.title}")
                        }
                    }
                }
                Text(state.lesson.title, style = MaterialTheme.typography.titleLarge)
                Text(state.lesson.explanation)
                if (state.lesson.exampleHand.isNotEmpty()) {
                    Text("示例手牌：" + state.lesson.exampleHand.joinToString(" ", transform = ::tileName))
                }
                val drill = LanzhouMahjongLessonDrill.forLesson(state.lesson.id)
                if (drill != null && onOpenDrill != null) {
                    OutlinedButton(onOpenDrill, enabled = !state.isBusy && !state.hasPendingSave,
                        modifier = Modifier.testTag("lanzhou_mahjong_drill_open")) { Text(drill.title) }
                }
                Text(state.lesson.question, style = MaterialTheme.typography.titleMedium)
                state.lesson.options.forEachIndexed { index, option ->
                    Button({ onAnswer(index) }, enabled = !state.isBusy && !state.hasPendingSave,
                        modifier = Modifier.fillMaxWidth().testTag("lanzhou_mahjong_answer_$index")) {
                        Text(option)
                    }
                }
                state.feedback?.let { Text(it, modifier = Modifier.testTag("lanzhou_mahjong_learning_feedback")) }
                if (state.requiresReload) {
                    Button(onReload, enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth().testTag("lanzhou_mahjong_learning_reload")) {
                        Text("重新读取教程进度")
                    }
                } else if (state.hasPendingSave) {
                    Button(onRetrySave, enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth().testTag("lanzhou_mahjong_learning_retry")) {
                        Text("重试保存本题")
                    }
                }
                if (state.isCompleted) {
                    Text("教程已完成", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("lanzhou_mahjong_learning_complete"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ onSelectLesson(state.lessonIndex - 1) },
                        enabled = !state.isBusy && !state.hasPendingSave && state.lessonIndex > 0) { Text("上一课") }
                    OutlinedButton({ onSelectLesson(state.lessonIndex + 1) },
                        enabled = !state.isBusy && !state.hasPendingSave && state.lessonIndex < lessons.lastIndex &&
                            state.lessonIndex < state.completedCount) { Text("下一课") }
                }
            }
        }
    }
}

@Composable
private fun LanzhouMahjongDrillScreen(
    practice: LanzhouMahjongDrillState,
    learning: LanzhouMahjongLearningState,
    onTile: (Int) -> Unit,
    onWin: () -> Unit,
    onBack: () -> Unit,
    onRetrySave: () -> Unit,
    onReload: () -> Unit,
) {
    var selectedIndex by remember(practice.drill, practice.stage) { mutableStateOf<Int?>(null) }
    val ready = !learning.isBusy && !learning.hasPendingSave
    val choosing = practice.stage == LanzhouMahjongDrillStage.ChooseTile ||
        practice.stage == LanzhouMahjongDrillStage.DiscardDrawnTile
    Surface(Modifier.fillMaxSize().testTag("lanzhou_mahjong_drill")) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onBack, enabled = !learning.isBusy) { Text("返回课程") }
            Text(practice.drill.title, style = MaterialTheme.typography.titleLarge)
            Text(practice.drill.instruction)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                practice.hand.forEachIndexed { index, tile ->
                    if (choosing) {
                        FilterChip(selectedIndex == index, onClick = { selectedIndex = index },
                            label = { Text(tileName(tile)) }, enabled = ready,
                            modifier = Modifier.testTag("lanzhou_mahjong_drill_tile_$index"))
                    } else {
                        Text(tileName(tile))
                    }
                }
            }
            when (practice.stage) {
                LanzhouMahjongDrillStage.ChooseTile, LanzhouMahjongDrillStage.DiscardDrawnTile -> {
                    val tile = selectedIndex?.let(practice.hand::getOrNull)
                    val actionLabel = when {
                        practice.stage == LanzhouMahjongDrillStage.DiscardDrawnTile -> "打出"
                        practice.drill == LanzhouMahjongLessonDrill.CONCEALED_KONG -> "暗杠"
                        practice.drill == LanzhouMahjongLessonDrill.READY -> "报听"
                        else -> "打出"
                    }
                    Button({ tile?.let(onTile) }, enabled = ready && tile != null,
                        modifier = Modifier.testTag("lanzhou_mahjong_drill_choose")) {
                        Text(when {
                            tile == null -> actionLabel
                            actionLabel == "报听" -> "打出${tileName(tile)}并报听"
                            else -> "$actionLabel${tileName(tile)}"
                        })
                    }
                }
                LanzhouMahjongDrillStage.DeclareWin -> Button(onWin, enabled = ready,
                    modifier = Modifier.testTag("lanzhou_mahjong_drill_win")) { Text("胡牌") }
                LanzhouMahjongDrillStage.Completed -> if (ready && learning.lessonIndex < learning.completedCount) {
                    Text("本课已掌握", modifier = Modifier.testTag("lanzhou_mahjong_drill_complete"))
                }
            }
            practice.feedback?.let { Text(it, modifier = Modifier.testTag("lanzhou_mahjong_drill_feedback")) }
            if (practice.stage != LanzhouMahjongDrillStage.ChooseTile) {
                Text(practice.scores.mapIndexed { seat, score -> "${seat + 1} 号席 $score" }.joinToString(" · "),
                    modifier = Modifier.testTag("lanzhou_mahjong_drill_scores"))
            }
            if (learning.requiresReload || learning.hasPendingSave || learning.lessonIndex >= learning.completedCount) {
                learning.feedback?.let { Text(it) }
            }
            if (learning.requiresReload) {
                Button(onReload, enabled = !learning.isBusy) { Text("重新读取教程进度") }
            } else if (learning.hasPendingSave) {
                Button(onRetrySave, enabled = !learning.isBusy,
                    modifier = Modifier.testTag("lanzhou_mahjong_learning_retry")) { Text("重试保存本题") }
            }
        }
    }
}
