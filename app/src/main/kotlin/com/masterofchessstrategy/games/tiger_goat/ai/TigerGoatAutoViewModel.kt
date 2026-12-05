package com.masterofchessstrategy.games.tiger_goat.ai

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.tiger_goat.NativeTigerGoatRulesSession
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAiPositionSnapshot
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAiSearchCoordinator
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAiSearchState
import com.masterofchessstrategy.games.tiger_goat.TigerGoatRecordedRound
import com.masterofchessstrategy.games.tiger_goat.TigerGoatWinner
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoSessionStore
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatStorageEpochGate
import com.masterofchessstrategy.settings.LocalDataWriterFailure
import com.masterofchessstrategy.settings.LocalDataWriterRetirement
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class TigerGoatAutoViewModel(database: MocsDatabase) : ViewModel(), LocalDataWriterRetirement {
    private val gate = TigerGoatStorageEpochGate.forDatabase(database)
    private val epoch = gate.epoch.value
    private val store = TigerGoatAutoSessionStore(database)
    private val coordinator = TigerGoatAiSearchCoordinator()
    private val rules = NativeTigerGoatRulesSession(NativeTigerGoatSession())
    val boardSpec = rules.spec
    private val mutableSounds = MutableSharedFlow<ChineseChessSoundCue>(extraBufferCapacity = 4)
    val sounds = mutableSounds.asSharedFlow()
    private val player = TigerGoatAutoPlay(rules, object : TigerGoatAutoSearch {
        override val failed: Boolean get() = coordinator.state is TigerGoatAiSearchState.Failed
        override fun start(position: TigerGoatAiPositionSnapshot) = coordinator.setPosition(position) && coordinator.start()
        override fun take(position: TigerGoatAiPositionSnapshot): TigerGoatAction? = coordinator.consume(position)?.let {
            val action = checkNotNull(it.action) { "AI 未返回有效动作" }
            TigerGoatAction(TigerGoatActionKind.valueOf(action.kind.name), action.from, action.to)
        }
        override fun cancel() = coordinator.cancel()
    }, store::load, store::save, SystemClock::elapsedRealtime, { mutableSounds.tryEmit(it) })
    val state = player.state
    private val mutableHighlightMessage = MutableStateFlow<String?>(null)
    val highlightMessage = mutableHighlightMessage.asStateFlow()
    private val mutableReplay = MutableStateFlow<Result<TigerGoatRecordedRound>?>(null)
    val replay = mutableReplay.asStateFlow()
    private var visible = false
    private var operation: Job? = null
    private val leaving = MutableStateFlow(false)
    val retired = leaving.asStateFlow()
    private val retirement = CompletableDeferred<Unit>()
    override val retirementCompletion get() = retirement

    init {
        retry()
        viewModelScope.launch { gate.epoch.collect { if (it != epoch) beginRetirement() } }
        viewModelScope.launch {
            while (!leaving.value) {
                operate {
                    if (mutableReplay.value?.isSuccess != true) tick(visible)
                    if (state.value.board?.winner == TigerGoatWinner.NONE) {
                        mutableHighlightMessage.value = null
                        mutableReplay.value = null
                    }
                }
                delay(if (visible) 50 else 250)
            }
        }
    }

    fun setVisible(value: Boolean) { visible = value }

    fun togglePause() = operate { setControls(!state.value.paused, state.value.speed) }

    fun changeSpeed(speed: Int) = operate { setControls(state.value.paused, speed) }

    fun changeRoundLimit(limit: Int) = operate { setControls(state.value.paused, state.value.speed, limit) }

    fun startNext() = operate { startNextSeries() }

    fun openReplay() = operate {
        val board = state.value.board ?: return@operate
        if (board.winner == TigerGoatWinner.NONE || state.value.error != null) return@operate
        mutableReplay.value = try {
            Result.success(store.readCompletedRound())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        } catch (failure: LinkageError) {
            Result.failure(failure)
        }
    }

    fun closeReplay() { mutableReplay.value = null }

    fun saveHighlight() = operate {
        val board = state.value.board ?: return@operate
        if (board.winner == TigerGoatWinner.NONE || state.value.error != null) return@operate
        mutableHighlightMessage.value = try {
            store.saveHighlight()
            "已保存到棋谱收藏"
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            "保存棋谱失败，可重试"
        }
    }

    fun retry() = operate {
        when (state.value.error) {
            TigerGoatAutoState.Failure.SAVE -> retrySave()
            TigerGoatAutoState.Failure.SEARCH -> retrySearch()
            TigerGoatAutoState.Failure.LOAD, null -> load()
        }
    }

    private fun operate(action: suspend TigerGoatAutoPlay.() -> Unit) {
        if (leaving.value || operation?.isActive == true) return
        operation = viewModelScope.launch { player.action() }
    }

    override fun beginRetirement(): CompletableDeferred<Unit> {
        if (leaving.value) return retirement
        leaving.value = true
        coordinator.seal()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            operation?.join()
            val errors = mutableListOf<Throwable>()
            try {
                withContext(Dispatchers.IO) { coordinator.closeAndJoinBlocking() }
            } catch (failure: Throwable) {
                errors += failure
            }
            try {
                rules.close()
            } catch (failure: Throwable) {
                errors += failure
            }
            val failure = LocalDataWriterFailure.combine(errors)
            if (failure == null) retirement.complete(Unit) else retirement.completeExceptionally(failure)
        }
        return retirement
    }

    override fun onCleared() { beginRetirement() }
}
