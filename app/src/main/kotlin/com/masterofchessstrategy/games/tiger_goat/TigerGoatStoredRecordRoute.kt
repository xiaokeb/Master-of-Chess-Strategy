package com.masterofchessstrategy.games.tiger_goat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.masterofchessstrategy.data.GameRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.toGameRecord
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatStorageEpochGate
import com.masterofchessstrategy.games.tiger_goat.data.requireCompletedTigerGoatRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class TigerGoatRecordedRound private constructor(private val history: ByteArray, val stepCount: Int) {
    suspend fun frame(step: Int): Pair<TigerGoatBoardSpec, TigerGoatDisplayState> =
        withContext(Dispatchers.Default) {
            require(step in 0..stepCount)
            NativeTigerGoatRulesSession(NativeTigerGoatSession()).use { rules ->
                if (step == stepCount) {
                    require(rules.restore(history))
                } else {
                    repeat(step) { index ->
                        if (index % 64 == 0) ensureActive()
                        val offset = ACTIONS_OFFSET + index * 3
                        val kind = TigerGoatActionKind.entries.first { it.code == history[offset].toInt() }
                        val action = TigerGoatAction(kind, history[offset + 1].toInt(), history[offset + 2].toInt())
                        require(rules.apply(action) == 0)
                    }
                }
                val snapshot = rules.snapshot()
                val forcedPass = rules.legalActions().singleOrNull()?.kind == TigerGoatActionKind.PASS_GOAT
                rules.spec to TigerGoatDisplayState(snapshot.pieces, snapshot.phase, snapshot.toMove,
                    snapshot.reserve, snapshot.captured, snapshot.winner, chainVisited = snapshot.chainVisited,
                    canPassGoat = forcedPass, busy = true)
            }
        }

    companion object {
        private const val ACTIONS_OFFSET = 49

        suspend fun open(record: GameRecord): TigerGoatRecordedRound = withContext(Dispatchers.Default) {
            val owned = record.defensiveCopy()
            requireCompletedTigerGoatRecord(owned)
            TigerGoatRecordedRound(owned.engineState, owned.moveCount)
        }
    }
}

@Composable
internal fun TigerGoatStoredRecordRoute(recordId: String, database: MocsDatabase, onBack: () -> Unit) {
    val gate = remember(database) { TigerGoatStorageEpochGate.forDatabase(database) }
    val owner = remember(gate, recordId) { gate.captureOwner() }
    val epoch by gate.epoch.collectAsState()
    var retry by rememberSaveable(recordId) { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize().testTag("tiger_goat_record_detail")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onBack) { Text("返回") }
                Text("老虎吃羊棋复盘", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            }
            if (epoch != owner.epoch) {
                Text("本地数据已更换，请返回后重新打开棋谱")
            } else {
                val loaded = recordRequest(recordId to retry) {
                    val row = gate.access(owner) { database.gameRecordDao().find(recordId) }
                    row?.let { TigerGoatRecordedRound.open(requireNotNull(it.toGameRecord())) }
                }
                when {
                    loaded == null -> Text("正在读取棋谱…")
                    loaded.isFailure -> {
                        Text("棋谱无法读取，原记录已保留")
                        OutlinedButton({ retry++ }) { Text("重新读取") }
                    }
                    else -> {
                        val round = loaded.getOrThrow()
                        if (round == null) Text("这份棋谱已不存在") else key(recordId) { TigerGoatRecordSteps(round) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TigerGoatRecordSteps(round: TigerGoatRecordedRound) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var speed by rememberSaveable { mutableIntStateOf(1_000) }
    var playing by remember(round) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val stage by lifecycle.currentStateAsState()
    val visible = stage.isAtLeast(Lifecycle.State.RESUMED)
    val selected = step.coerceIn(0, round.stepCount)
    val frame = recordRequest(round to selected) { round.frame(selected) }
    val rate = speed
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) playing = false }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(round, selected, frame, playing, rate, visible) {
        if (!visible || selected == round.stepCount || frame?.isFailure == true) {
            playing = false
        } else if (playing && frame?.isSuccess == true) {
            // Begin each delay only after the original rules engine has rebuilt this step.
            delay(1_000_000L / rate)
            if (playing && step == selected && speed == rate && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                step = selected + 1
            }
        }
    }
    fun seek(target: Int) {
        playing = false
        step = target
    }
    val controls: @Composable () -> Unit = {
        Text("$selected / ${round.stepCount} 步", Modifier.testTag("tiger_goat_record_step"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ seek(selected - 1) }, enabled = selected > 0) { Text("上一步") }
            OutlinedButton({ seek(selected + 1) }, enabled = selected < round.stepCount) { Text("下一步") }
            OutlinedButton({ seek(round.stepCount) }, enabled = selected < round.stepCount) { Text("终局") }
        }
        Text(when {
            frame == null -> "正在恢复棋谱步骤…"
            frame.isFailure -> "这一棋谱步骤无法恢复"
            else -> frame.getOrThrow().second.message()
        })
        OutlinedButton(onClick = { playing = !playing }, modifier = Modifier.testTag("tiger_goat_record_play"),
            enabled = visible && (playing || frame?.isSuccess == true && selected < round.stepCount)) {
            Text(if (playing) "暂停播放" else "播放棋谱")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((option, label) in recordPlaybackSpeeds) {
                FilterChip(selected = option == speed, onClick = { speed = option }, label = { Text(label) },
                    modifier = Modifier.testTag("tiger_goat_record_speed_$option"))
            }
        }
    }
    val board = frame?.getOrNull()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(2f).height(260.dp)) {
                    if (board != null) TigerGoatBoard(board.first, board.second, {}, Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { controls() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                controls()
                Box(Modifier.fillMaxWidth().height(260.dp)) {
                    if (board != null) TigerGoatBoard(board.first, board.second, {}, Modifier.fillMaxSize())
                }
            }
        }
    }
}

private val recordPlaybackSpeeds = listOf(500 to "0.5×", 1_000 to "1×", 2_000 to "2×", 4_000 to "4×")

@Composable
private fun <T> recordRequest(request: Any, load: suspend () -> T): Result<T>? = key(request) {
    produceState<Result<T>?>(null) {
        value = try {
            Result.success(load())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        } catch (failure: LinkageError) {
            Result.failure(failure)
        }
    }.value
}
