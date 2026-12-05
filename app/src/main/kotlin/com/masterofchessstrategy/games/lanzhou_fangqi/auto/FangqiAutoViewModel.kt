package com.masterofchessstrategy.games.lanzhou_fangqi.auto

import androidx.lifecycle.ViewModel
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSnapshot
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.NativeLanzhouFangqiSession
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiStoredMode
import com.masterofchessstrategy.games.lanzhou_fangqi.fangqiSound
import com.masterofchessstrategy.settings.LocalDataWriterRetirement
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class FangqiAutoPage(
    val board: FangqiSnapshot? = null,
    val actions: Int = 0,
    val paused: Boolean = true,
    val speed: Int = 1_000,
    val busy: Boolean = true,
    val error: Failure? = null,
    val retired: Boolean = false,
    val opening: FangqiAutoOpening? = null,
    val seriesLimit: Int = 0,
    val seriesRound: Int = 1,
    val highlightMessage: String? = null,
) {
    enum class Failure { LOAD, OPENING, CONTROL, CHECKPOINT, SEARCH, NEXT_ROUND }
}

internal class FangqiAutoViewModel(private val store: FangqiAutoStore) : ViewModel(), LocalDataWriterRetirement {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutablePage = MutableStateFlow(FangqiAutoPage())
    val page = mutablePage.asStateFlow()
    private val mutableSounds = MutableSharedFlow<ChineseChessSoundCue>(extraBufferCapacity = 4)
    val sounds = mutableSounds.asSharedFlow()
    private val completion = CompletableDeferred<Unit>()
    override val retirementCompletion get() = completion
    private var session: NativeLanzhouFangqiSession? = null
    private var playback: FangqiAutoPlayback? = null
    private var saved: FangqiAutoEntity? = null
    private var pendingControl: FangqiAutoEntity? = null
    private var requestedOpening: FangqiAutoOpening? = null
    private var pendingOpening: FangqiAutoEntity? = null
    private var pendingNext: FangqiAutoEntity? = null
    private var continuation: Job? = null
    private var loop: Job? = null
    private var command: Job? = null
    private var foreground = false
    private var retired = false

    init {
        retry()
        scope.launch { store.epoch.collect { if (it != store.ownerEpoch) beginRetirement() } }
    }

    fun setForeground(value: Boolean) {
        foreground = value
        if (!value) cancelContinuation()
        playback?.setHost(FangqiAutoHost(foreground = value))
        schedule()
    }

    fun changeControls(paused: Boolean, speed: Int) {
        val prior = saved ?: return
        if (page.value.busy || page.value.error != null || retired) return
        if (prior.paused == paused && prior.speedPermille == speed) return
        pendingControl = prior.copy(revision = prior.revision + 1, paused = paused, speedPermille = speed)
        runCommand { persistControls() }
    }

    fun changeSeries(limit: Int) {
        val prior = saved ?: return
        if (page.value.busy || page.value.error != null || retired || limit == prior.seriesLimit) return
        require(limit == 0 || limit in maxOf(2, prior.seriesRound)..20)
        pendingControl = prior.copy(seriesLimit = limit, seriesRound = if (limit == 0) 1 else prior.seriesRound)
        runCommand { persistControls() }
    }

    fun chooseOpening(opening: FangqiAutoOpening) {
        if (page.value.busy || page.value.error != null || retired) return
        requestedOpening = opening
        runCommand { startOpening() }
    }

    fun saveHighlight() {
        val board = page.value.board ?: return
        if (board.result == GameResult.ONGOING || page.value.busy || page.value.error != null) return
        runCommand {
            val message = try {
                store.saveHighlight(checkNotNull(saved))
                "已保存到棋谱收藏"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "保存棋谱失败，可重试"
            }
            mutablePage.value = page.value.copy(highlightMessage = message)
        }
    }

    fun completedReplay(): FangqiAutoEntity? {
        val current = page.value
        if (retired || current.busy || current.error != null ||
            current.board?.result?.let { it != GameResult.ONGOING } != true
        ) return null
        return saved?.let { it.copy(engineState = it.engineState.copyOf()) }
    }

    fun retry() = runCommand {
        when (page.value.error) {
            FangqiAutoPage.Failure.CHECKPOINT -> handle(checkNotNull(playback).retryCheckpoint())
            FangqiAutoPage.Failure.CONTROL -> persistControls()
            FangqiAutoPage.Failure.OPENING -> startOpening()
            FangqiAutoPage.Failure.NEXT_ROUND -> if (foreground) startNext()
            FangqiAutoPage.Failure.SEARCH -> mutablePage.value = page.value.copy(error = null)
            FangqiAutoPage.Failure.LOAD, null -> load()
        }
    }

    private fun runCommand(action: suspend () -> Unit) {
        if (retired || command?.isActive == true) return
        cancelContinuation()
        mutablePage.value = page.value.copy(busy = true)
        val player = playback
        // Changing persisted controls invalidates a not-yet-applied search. An already-applied action commits first.
        if (player != null) player.setTiming(player.state.value.timing.copy(paused = true))
        command = scope.launch {
            loop?.join()
            if (!retired) {
                action()
                playback?.setTiming(checkNotNull(saved).timing().let { timing ->
                    if (page.value.error == null) timing else timing.copy(paused = true)
                })
                playback?.setHost(FangqiAutoHost(foreground = foreground))
                mutablePage.value = page.value.copy(busy = false)
                schedule()
            }
        }
    }

    private suspend fun load() {
        try {
            val row = store.load()
            if (row != null) open(row)
            else mutablePage.value = page.value.copy(error = null)
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutablePage.value = page.value.copy(error = FangqiAutoPage.Failure.LOAD)
        }
    }

    private suspend fun startOpening() {
        if (page.value.error == FangqiAutoPage.Failure.CHECKPOINT) {
            requestedOpening = null
            return
        }
        try {
            val opening = checkNotNull(requestedOpening)
            val before = saved
            val next = pendingOpening ?: withContext(Dispatchers.Default) {
                initialRow(opening, true, before?.speedPermille ?: 1_000, before?.seriesLimit ?: 0, 1)
            }.also { pendingOpening = it }
            val row = if (before == null) store.create(next) else next.also { store.replaceOpening(before, it) }
            open(row)
            pendingOpening = null
            requestedOpening = null
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutablePage.value = page.value.copy(error = FangqiAutoPage.Failure.OPENING)
        }
    }

    private fun initialRow(
        opening: FangqiAutoOpening, paused: Boolean, speed: Int, limit: Int, round: Int,
    ): FangqiAutoEntity = NativeLanzhouFangqiSession().use {
        opening.applyTo(it)
        FangqiAutoEntity(0, UUID.randomUUID().toString(), 1, opening.actionCount,
            it.serialize(), paused, speed, opening.code, limit, round)
    }

    private suspend fun startNext() {
        val before = checkNotNull(saved)
        if (!before.canContinueSeries || page.value.board?.result == GameResult.ONGOING) return
        try {
            val next = pendingNext ?: withContext(Dispatchers.Default) {
                initialRow(before.opening, false, before.speedPermille, before.seriesLimit, before.seriesRound + 1)
            }.also { pendingNext = it }
            if (!foreground || retired) return
            withContext(Dispatchers.Default) { store.startNext(before, next) }
            open(next)
            pendingNext = null
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutablePage.value = page.value.copy(error = FangqiAutoPage.Failure.NEXT_ROUND)
        }
    }

    private suspend fun open(row: FangqiAutoEntity) {
        val native = NativeLanzhouFangqiSession()
        try {
            withContext(Dispatchers.Default) {
                check(native.restore(row.engineState) && native.serialize().contentEquals(row.engineState))
                row.opening.requirePrefix(row)
            }
            val player = FangqiAutoPlayback(native, Difficulty.EASY, Dispatchers.Default, row.timing(), ::commitAction)
            val board = native.snapshot()
            session?.close()
            saved = row
            session = native
            playback = player
            mutablePage.value = page.value.copy(highlightMessage = null)
            publish(row, board)
        } catch (failure: Exception) {
            native.close()
            throw failure
        }
    }

    private suspend fun persistControls() {
        if (page.value.error == FangqiAutoPage.Failure.CHECKPOINT) {
            pendingControl = null
            return
        }
        val desired = checkNotNull(pendingControl)
        val prior = checkNotNull(saved)
        // An action may have finished saving after the control was requested.
        val next = prior.copy(revision = prior.revision + 1, paused = desired.paused, speedPermille = desired.speedPermille,
            seriesLimit = desired.seriesLimit, seriesRound = desired.seriesRound)
        if (persist(prior, next)) {
            pendingControl = null
            pendingNext = null
            publish(next, checkNotNull(page.value.board))
        } else {
            mutablePage.value = page.value.copy(error = FangqiAutoPage.Failure.CONTROL)
        }
    }

    private suspend fun commitAction(board: FangqiSnapshot, bytes: ByteArray): Boolean {
        val prior = checkNotNull(saved)
        val next = prior.copy(revision = prior.revision + 1, actionCount = prior.actionCount + 1, engineState = bytes)
        if (!persist(prior, next)) return false
        val before = checkNotNull(page.value.board)
        publish(next, board)
        if (foreground && !retired) mutableSounds.tryEmit(fangqiSound(before, board, FangqiStoredMode.AI_AUTO_PLAY))
        return true
    }

    private suspend fun persist(prior: FangqiAutoEntity, next: FangqiAutoEntity): Boolean {
        return try {
            store.save(prior, next)
            saved = next
            true
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            false
        }
    }

    private fun schedule() {
        val player = playback ?: return
        if (retired || page.value.busy || page.value.error != null) return
        if (page.value.board?.result != GameResult.ONGOING) {
            scheduleNext()
            return
        }
        if (loop?.isActive == true ||
            player.state.value.delayMillis == null) return
        loop = scope.launch {
            while (!retired && !page.value.busy) {
                val tick = try {
                    player.tick()
                } catch (failure: Exception) {
                    if (failure is CancellationException) throw failure
                    mutablePage.value = page.value.copy(error = FangqiAutoPage.Failure.SEARCH)
                    break
                }
                if (!handle(tick)) break
            }
        }
    }

    private fun scheduleNext() {
        if (retired || !foreground || page.value.busy || page.value.error != null ||
            saved?.canContinueSeries != true || continuation?.isActive == true) return
        continuation = scope.launch {
            delay(2_500)
            continuation = null
            if (foreground && !retired) runCommand { startNext() }
        }
    }

    private fun cancelContinuation() {
        continuation?.cancel()
        continuation = null
    }

    private fun handle(tick: FangqiAutoTick): Boolean = when (tick) {
        is FangqiAutoTick.Saved -> if (tick.board.result == GameResult.ONGOING) true else {
            scheduleNext()
            false
        }
        FangqiAutoTick.Invalidated -> true
        FangqiAutoTick.NeedsSave -> {
            mutablePage.value = page.value.copy(error = FangqiAutoPage.Failure.CHECKPOINT)
            false
        }
        FangqiAutoTick.NoAction, is FangqiAutoTick.Rejected -> {
            mutablePage.value = page.value.copy(error = FangqiAutoPage.Failure.SEARCH)
            false
        }
        else -> false
    }

    private fun publish(row: FangqiAutoEntity, board: FangqiSnapshot) {
        mutablePage.value = page.value.copy(board = board, actions = row.actionCount, paused = row.paused,
            speed = row.speedPermille, error = null, opening = row.opening,
            seriesLimit = row.seriesLimit, seriesRound = row.seriesRound)
    }

    private fun FangqiAutoEntity.timing() = FangqiAutoTiming(paused = paused, speedPermille = speedPermille)

    override fun beginRetirement(): CompletableDeferred<Unit> {
        if (retired) return completion
        retired = true
        cancelContinuation()
        mutablePage.value = page.value.copy(retired = true)
        playback?.setHost(FangqiAutoHost())
        scope.launch {
            try {
                loop?.join()
                command?.join()
                session?.close()
                completion.complete(Unit)
            } catch (failure: Exception) {
                completion.completeExceptionally(failure)
            } finally {
                scope.cancel()
            }
        }
        return completion
    }

    override fun onCleared() { beginRetirement() }
}
