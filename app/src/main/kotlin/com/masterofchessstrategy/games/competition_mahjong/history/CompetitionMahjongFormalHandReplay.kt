package com.masterofchessstrategy.games.competition_mahjong.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.masterofchessstrategy.engine.CompetitionMahjongPublicView
import com.masterofchessstrategy.games.competition_mahjong.CompetitionMahjongTableScreen
import com.masterofchessstrategy.games.competition_mahjong.competitionMahjongTableState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun CompetitionMahjongFormalHandReplay(
    handIndex: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    loadFrames: suspend () -> List<CompetitionMahjongPublicView>?,
) {
    var retry by remember(handIndex) { mutableIntStateOf(0) }
    val frames by produceState<List<CompetitionMahjongPublicView>?>(null, handIndex, retry) {
        value = null
        value = try {
            loadFrames().orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }
    val ready = frames
    if (ready.isNullOrEmpty()) {
        Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (ready == null) "正在校验第${handIndex + 1}盘回放…" else "无法读取这盘的回放记录。")
            if (ready != null) Button(onClick = { retry++ }) { Text("重新读取") }
            OutlinedButton(onClick = onBack) { Text("返回成绩单") }
        }
        return
    }
    FormalHandReplayContent(handIndex, ready, onBack, modifier)
}

@Composable
private fun FormalHandReplayContent(
    handIndex: Int,
    frames: List<CompetitionMahjongPublicView>,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    var position by rememberSaveable(handIndex) { mutableIntStateOf(0) }
    var speed by rememberSaveable(handIndex) { mutableIntStateOf(1_000) }
    val index = position.coerceIn(0, frames.lastIndex)
    var playing by remember(frames) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) playing = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(frames, index, speed, playing) {
        if (playing && index < frames.lastIndex) {
            delay(1_000_000L / speed)
            if (playing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                position = index + 1
                if (position == frames.lastIndex) playing = false
            }
        }
    }
    fun seek(next: Int) {
        playing = false
        position = next
    }
    val controls: @Composable (Modifier) -> Unit = { side ->
        Column(side.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.testTag("competition_formal_replay_back")) {
                Text("返回成绩单")
            }
            Text("第${handIndex + 1}盘 · 本席复盘", style = MaterialTheme.typography.titleMedium)
            Text("第 $index / ${frames.lastIndex} 步", Modifier.testTag("competition_formal_replay_step"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { seek(index - 1) }, enabled = index > 0,
                    modifier = Modifier.testTag("competition_formal_replay_previous")) { Text("上一步") }
                OutlinedButton(onClick = { seek(index + 1) }, enabled = index < frames.lastIndex,
                    modifier = Modifier.testTag("competition_formal_replay_next")) { Text("下一步") }
                OutlinedButton(onClick = { seek(frames.lastIndex) }, enabled = index < frames.lastIndex,
                    modifier = Modifier.testTag("competition_formal_replay_end")) { Text("终局") }
            }
            Button(onClick = { playing = !playing }, enabled = index < frames.lastIndex,
                modifier = Modifier.testTag("competition_formal_replay_play")) {
                Text(if (playing) "暂停播放" else "播放")
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((rate, label) in replaySpeeds) {
                    FilterChip(selected = speed == rate, onClick = { speed = rate }, label = { Text(label) },
                        modifier = Modifier.testTag("competition_formal_replay_speed_$rate"))
                }
            }
        }
    }
    val board: @Composable (Modifier) -> Unit = { boardModifier ->
        val table = remember(frames, index) {
            competitionMahjongTableState(frames[index], emptyList(), canRestart = false, canUndo = false,
                readOnlyReplay = true)
        }
        CompetitionMahjongTableScreen(table, onAction = {}, onBack = null, onRestart = null,
            onSettings = null, modifier = boardModifier, onUndo = null)
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= 650.dp) {
            Row(Modifier.fillMaxSize()) {
                controls(Modifier.width(250.dp).fillMaxHeight())
                board(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                controls(Modifier.fillMaxWidth().heightIn(max = 210.dp))
                board(Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

private val replaySpeeds = listOf(500 to "0.5×", 1_000 to "1×", 2_000 to "2×", 4_000 to "4×")
