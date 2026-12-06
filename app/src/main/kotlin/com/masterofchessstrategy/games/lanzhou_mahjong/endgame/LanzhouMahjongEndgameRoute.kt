package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.games.lanzhou_mahjong.tileName
import kotlinx.coroutines.CancellationException

@Composable
internal fun LanzhouMahjongEndgameRoute(database: MocsDatabase, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val repository = remember(context, database) { LanzhouMahjongEndgameProgressFile.open(context, database) }
    LanzhouMahjongEndgameContent(repository, onBack)
}

@Composable
internal fun LanzhouMahjongEndgameContent(repository: LanzhouMahjongEndgameProgressFile, onBack: () -> Unit) {
    var progress by remember(repository) { mutableStateOf<LanzhouMahjongEndgameProgress?>(null) }
    var loadFailed by remember(repository) { mutableStateOf(false) }
    var reload by remember(repository) { mutableIntStateOf(0) }
    var selected by remember(repository) { mutableStateOf<LanzhouMahjongEndgame?>(null) }
    var attempt by remember(repository) { mutableIntStateOf(0) }
    LaunchedEffect(repository, reload) {
        loadFailed = false
        try {
            progress = repository.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
        }
    }

    val puzzle = selected
    val ready = progress
    if (puzzle != null && ready != null) {
        key(repository, puzzle, attempt) {
            LanzhouMahjongEndgamePlay(puzzle, ready.isComplete(puzzle),
                onComplete = { progress = repository.complete(puzzle) }, onReplay = { attempt++ }, onList = { selected = null })
        }
        return
    }
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
            .testTag("lanzhou_mahjong_endgame_catalog"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onBack) { Text("返回") }
        Text("兰州麻将 · 残局挑战", style = MaterialTheme.typography.titleLarge)
        when {
            loadFailed -> {
                Text("残局进度无法读取，原记录已保留。", color = MaterialTheme.colorScheme.error)
                Button(onClick = { reload++ }) { Text("重试读取") }
            }
            ready == null -> Text("正在读取残局进度…")
            else -> {
                Text("简单 · 主线 · 已通关 ${ready.completed}/${LanzhouMahjongEndgame.entries.size}")
                for (entry in LanzhouMahjongEndgame.entries) {
                    val status = when {
                        ready.isComplete(entry) -> " · 已通关"
                        !ready.isOpen(entry) -> " · 完成上一关后解锁"
                        else -> ""
                    }
                    Button(onClick = { selected = entry }, enabled = ready.isOpen(entry),
                        modifier = Modifier.testTag("lanzhou_mahjong_endgame_${entry.id}")) {
                        Text("${entry.ordinal + 1}. ${entry.title}$status")
                    }
                }
            }
        }
    }
}

@Composable
private fun LanzhouMahjongEndgamePlay(
    puzzle: LanzhouMahjongEndgame,
    completed: Boolean,
    onComplete: suspend () -> Unit,
    onReplay: () -> Unit,
    onList: () -> Unit,
) {
    val attempt = remember(puzzle) {
        try {
            LanzhouMahjongEndgameAttempt(puzzle)
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null
        }
    }
    var step by remember(attempt) { mutableStateOf(attempt?.step) }
    var selectedTile by remember(attempt) { mutableStateOf<Int?>(null) }
    var actionFailed by remember(attempt) { mutableStateOf(false) }
    var saveFailed by remember(attempt) { mutableStateOf(false) }
    var retry by remember(attempt) { mutableIntStateOf(0) }
    val won = step == LanzhouMahjongEndgameStep.Won
    val saving = won && !completed && !saveFailed
    LaunchedEffect(attempt, won, retry) {
        if (won && !completed) {
            try {
                onComplete()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                saveFailed = true
            }
        }
    }
    fun play(action: LanzhouMahjongEndgameAttempt.() -> Unit) {
        if (attempt == null || actionFailed) return
        try {
            attempt.action()
            step = attempt.step
        } catch (_: Exception) {
            actionFailed = true
        }
    }

    BackHandler { if (!saving) onList() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
            .testTag("lanzhou_mahjong_endgame_round"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onList, enabled = !saving, modifier = Modifier.testTag("lanzhou_mahjong_endgame_back")) {
                Text("返回关卡")
            }
            OutlinedButton(onReplay, enabled = !saving, modifier = Modifier.testTag("lanzhou_mahjong_endgame_replay")) {
                Text("重来")
            }
        }
        Text(puzzle.title, style = MaterialTheme.typography.titleLarge)
        Text(puzzle.goal)
        if (attempt == null || actionFailed) {
            Text("残局无法继续，请重来。", color = MaterialTheme.colorScheme.error)
            return
        }
        val board = attempt.board
        val hand = board.seats.first().concealedTiles.sorted()
        if (step == LanzhouMahjongEndgameStep.Discard) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                hand.distinct().forEach { tile ->
                    val count = hand.count { it == tile }
                    FilterChip(selectedTile == tile, onClick = { selectedTile = tile },
                        label = { Text(if (count == 1) tileName(tile) else "${tileName(tile)} × $count") },
                        modifier = Modifier.testTag("lanzhou_mahjong_endgame_tile_$tile"))
                }
            }
        } else {
            Text("东家手牌 ${hand.joinToString(" ", transform = ::tileName)}")
        }
        when (step) {
            LanzhouMahjongEndgameStep.Claim -> {
                Text("南家打出${tileName(checkNotNull(board.pendingTile))}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ play { claim(true) } }, modifier = Modifier.testTag("lanzhou_mahjong_endgame_win")) { Text("胡牌") }
                    OutlinedButton({ play { claim(false) } }, modifier = Modifier.testTag("lanzhou_mahjong_endgame_pass")) { Text("过") }
                }
            }
            LanzhouMahjongEndgameStep.Discard -> Button(
                { selectedTile?.let { tile -> play { discardTile(tile) } } }, enabled = selectedTile != null,
                modifier = Modifier.testTag("lanzhou_mahjong_endgame_discard"),
            ) { Text(selectedTile?.let { "打出${tileName(it)}" } ?: "选择要打出的牌") }
            LanzhouMahjongEndgameStep.SelfDraw -> {
                Text("其余三席依次摸打。轮到东家，已摸牌。")
                Button({ play { winFromDraw() } }, modifier = Modifier.testTag("lanzhou_mahjong_endgame_win")) { Text("自摸") }
            }
            LanzhouMahjongEndgameStep.Missed -> Text("本次未达成目标，可以重来。",
                modifier = Modifier.testTag("lanzhou_mahjong_endgame_missed"))
            LanzhouMahjongEndgameStep.Won -> {
                Text(if (board.outcome.sevenPairs) "七对自摸" else "南家点炮，东家胡牌")
                val directions = listOf("东家", "南家", "西家", "北家")
                Text(board.netScores.mapIndexed { seat, score -> "${directions[seat]} $score" }.joinToString(" · "),
                    modifier = Modifier.testTag("lanzhou_mahjong_endgame_scores"))
                if (completed) Text("本题已通关", modifier = Modifier.testTag("lanzhou_mahjong_endgame_complete"))
                else if (saveFailed) Button(onClick = { saveFailed = false; retry++ }) { Text("重试保存") }
                else Text("正在保存通关进度…")
            }
            null -> Unit
        }
    }
}
