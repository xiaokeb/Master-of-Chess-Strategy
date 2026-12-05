package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.settings.LocalDataWriterRetirement
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class LanzhouMahjongAutoPage(
    val game: LanzhouMahjongAutoState? = null,
    val failure: String? = null,
    val retired: Boolean = false,
)

internal class LanzhouMahjongAutoViewModel(
    private val store: RoomLanzhouMahjongAutoStore,
) : ViewModel(), LocalDataWriterRetirement {
    private val mutableState = MutableStateFlow(LanzhouMahjongAutoPage())
    val state = mutableState.asStateFlow()
    private val mutableSounds = MutableSharedFlow<ChineseChessSoundCue>(extraBufferCapacity = 4)
    val sounds = mutableSounds.asSharedFlow()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val retry = Channel<Unit>(Channel.CONFLATED)
    private val retirement = CompletableDeferred<Unit>()
    override val retirementCompletion get() = retirement
    private var stopped = false
    private var host = LanzhouMahjongAutoHost.STOPPED
    private var playback: LanzhouMahjongAutoPlayback? = null
    private var committed: LanzhouMahjongAutoCheckpoint? = null
    private var nextDifficulty: Difficulty? = null
    private var pendingNext: LanzhouMahjongAutoCheckpoint? = null

    init {
        viewModelScope.launch { store.epoch.collect { if (it != store.ownerEpoch) beginRetirement() } }
        viewModelScope.launch { runPlayback() }.invokeOnCompletion { failure ->
            if (failure == null || failure is CancellationException) retirement.complete(Unit)
            else retirement.completeExceptionally(failure)
        }
    }

    fun setForeground(visible: Boolean) {
        if (stopped) return
        host = if (visible) LanzhouMahjongAutoHost.FOREGROUND else LanzhouMahjongAutoHost.STOPPED
        playback?.setHost(host)
        wake.trySend(Unit)
    }

    fun controls(value: LanzhouMahjongAutoControls) {
        if (stopped || nextDifficulty != null || state.value.failure != null || state.value.game == null) return
        playback?.setControls(value)
        wake.trySend(Unit)
    }

    fun nextRound(difficulty: Difficulty) {
        if (stopped || nextDifficulty != null || state.value.failure != null || state.value.game?.finished != true) return
        nextDifficulty = difficulty
        wake.trySend(Unit)
    }

    fun finishedCheckpoint(): LanzhouMahjongAutoCheckpoint? =
        committed?.takeIf { !stopped && nextDifficulty == null && state.value.failure == null &&
            state.value.game?.finished == true }

    fun finishedHistory(): ByteArray? = finishedCheckpoint()?.history()

    fun retry() { if (!stopped && state.value.failure != null) retry.trySend(Unit) }

    private suspend fun runPlayback() {
        var engine: LanzhouMahjongAutoEngine? = null
        try {
            while (!stopped) {
                try {
                    val native = engine ?: LanzhouMahjongAutoEngine.create().also { engine = it }
                    val active = playback ?: open(native, store.loadOrCreate { newRound() })
                    val requested = nextDifficulty
                    if (requested != null) {
                        val expected = checkNotNull(committed)
                        val dealer = active.state.value.board.outcome.nextDealer
                        val next = pendingNext ?: withContext(Dispatchers.Default) { newRound(dealer, expected, requested) }
                            .also { pendingNext = it }
                        check(withContext(Dispatchers.Default) { store.startNext(expected, next) })
                        pendingNext = null
                        nextDifficulty = null
                        playback = null
                        open(native, next)
                        continue
                    }
                    val result = if (state.value.failure == null) active.tick() else active.retrySave()
                    if (stopped) break
                    if (result == LanzhouMahjongAutoTick.NEEDS_SAVE) {
                        showFailure("自动演局保存失败，请重试")
                    } else {
                        val retrying = state.value.failure != null
                        mutableState.value = LanzhouMahjongAutoPage(active.state.value)
                        if (!retrying && result == LanzhouMahjongAutoTick.FINISHED && canAutoContinue(active.state.value)) {
                            val interrupted = withTimeoutOrNull(2_500) { wake.receive() }
                            if (interrupted == null && !stopped && canAutoContinue(active.state.value)) {
                                nextDifficulty = active.state.value.difficulty
                            }
                        } else if (!retrying && result in listOf(LanzhouMahjongAutoTick.WAITING, LanzhouMahjongAutoTick.FINISHED)) {
                            wake.receive()
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (!stopped) showFailure(if (playback == null) "自动演局存档读取失败" else "自动演局暂时无法继续")
                }
            }
        } finally {
            engine?.close()
        }
    }

    private fun canAutoContinue(game: LanzhouMahjongAutoState) = nextDifficulty == null &&
        host == LanzhouMahjongAutoHost.FOREGROUND && game.controls.hasNextInSeries && !game.controls.paused

    private suspend fun showFailure(message: String) {
        mutableState.value = state.value.copy(failure = message)
        retry.receive()
    }

    private suspend fun open(engine: LanzhouMahjongAutoEngine, checkpoint: LanzhouMahjongAutoCheckpoint): LanzhouMahjongAutoPlayback {
        val board = withContext(Dispatchers.Default) { engine.project(checkpoint.history()) }
        committed = checkpoint
        return LanzhouMahjongAutoPlayback(engine, Dispatchers.Default, checkpoint, board, onSound = {
            if (!stopped && host == LanzhouMahjongAutoHost.FOREGROUND) mutableSounds.tryEmit(it)
        }) { expected, next ->
            store.save(expected, next).also { if (it) committed = next }
        }.also { active ->
            playback = active
            active.setHost(if (stopped) LanzhouMahjongAutoHost.STOPPED else host)
            if (!stopped) mutableState.value = LanzhouMahjongAutoPage(active.state.value)
        }
    }

    private fun newRound(dealer: Int = 0, previous: LanzhouMahjongAutoCheckpoint? = null,
        difficulty: Difficulty = Difficulty.EASY) = LanzhouMahjongAutoCheckpoint(
        UUID.randomUUID().toString(), difficulty, seed(), 0,
        previous?.controls?.forNextRound() ?: LanzhouMahjongAutoControls(), LanzhouMahjongAutoEngine.initial(seed(), dealer, 1),
    )

    private fun seed() = Random.nextLong() and Long.MAX_VALUE

    override fun beginRetirement(): CompletableDeferred<Unit> {
        if (!stopped) {
            stopped = true
            playback?.setHost(LanzhouMahjongAutoHost.STOPPED)
            mutableState.value = state.value.copy(retired = true)
            wake.trySend(Unit)
            retry.trySend(Unit)
        }
        return retirement
    }

    override fun onCleared() { beginRetirement() }
}

internal val LanzhouMahjongAutoState.finished: Boolean
    get() = board.phase == LanzhouMahjongPhase.WON || board.phase == LanzhouMahjongPhase.EXHAUSTIVE_DRAW
