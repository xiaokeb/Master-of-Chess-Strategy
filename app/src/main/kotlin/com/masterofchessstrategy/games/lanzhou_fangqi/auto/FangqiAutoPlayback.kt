package com.masterofchessstrategy.games.lanzhou_fangqi.auto

import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiRejection
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSession
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSnapshot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class FangqiAutoTiming(
    val paused: Boolean = true,
    val speedPermille: Int = 1_000,
    val baseDelayMillis: Long = 1_000,
    val backgroundEnabled: Boolean = false,
    val backgroundDelayMillis: Long = 2_000,
) {
    init {
        require(speedPermille in 500..4_000)
        require(baseDelayMillis in 100..60_000)
        require(backgroundDelayMillis in 2_000..60_000)
    }
}

internal data class FangqiAutoHost(
    val foreground: Boolean = false,
    val backgroundAuthorized: Boolean = false,
)

internal data class FangqiAutoPlaybackState(
    val timing: FangqiAutoTiming,
    val host: FangqiAutoHost = FangqiAutoHost(),
    val revision: Long = 0,
) {
    val delayMillis: Long? get() {
        if (timing.paused) return null
        val scaled = (timing.baseDelayMillis * 1_000 + timing.speedPermille - 1) / timing.speedPermille
        return when {
            host.foreground -> scaled
            host.backgroundAuthorized && timing.backgroundEnabled -> maxOf(scaled, timing.backgroundDelayMillis)
            else -> null
        }
    }
}

internal sealed interface FangqiAutoTick {
    data object Waiting : FangqiAutoTick
    data object Busy : FangqiAutoTick
    data object Invalidated : FangqiAutoTick
    data object Finished : FangqiAutoTick
    data object NoAction : FangqiAutoTick
    data object NeedsSave : FangqiAutoTick
    data class Rejected(val reason: FangqiRejection) : FangqiAutoTick
    data class Saved(val board: FangqiSnapshot) : FangqiAutoTick
}

/** Use from one serialized owner dispatcher. Only Native search is dispatched to [worker]. */
internal class FangqiAutoPlayback(
    private val session: FangqiSession,
    private val difficulty: Difficulty,
    private val worker: CoroutineDispatcher,
    timing: FangqiAutoTiming,
    /** Acknowledges the complete history after Room commits. Terminal archiving belongs to that transaction. */
    private val saveCheckpoint: suspend (FangqiSnapshot, ByteArray) -> Boolean,
) {
    private val mutableState = MutableStateFlow(FangqiAutoPlaybackState(timing))
    val state = mutableState.asStateFlow()
    private val operation = Mutex()
    private data class Checkpoint(val board: FangqiSnapshot, val history: ByteArray)
    private var pending: Checkpoint? = null
    private var checkpointRequired = false

    fun setHost(host: FangqiAutoHost) = update(state.value.copy(host = host))

    /** Publish a user's pause immediately. The host persists settings separately from gameplay pacing. */
    fun setTiming(timing: FangqiAutoTiming) = update(state.value.copy(timing = timing))

    private fun update(next: FangqiAutoPlaybackState) {
        if (next != state.value) mutableState.value = next.copy(revision = next.revision + 1)
    }

    /**
     * Delay, search and apply at most one action, including one capture of a multi-capture turn.
     * Re-evaluate after Invalidated. Stop on NeedsSave, NoAction, Rejected or Finished.
     * Do not cancel a live tick to change timing or host; stop scheduling and join before closing Native.
     */
    suspend fun tick(): FangqiAutoTick {
        if (!operation.tryLock()) return FangqiAutoTick.Busy
        try {
            if (checkpointRequired) return FangqiAutoTick.NeedsSave
            if (session.snapshot().result != GameResult.ONGOING) return FangqiAutoTick.Finished
            val ticket = state.value
            val delay = ticket.delayMillis ?: return FangqiAutoTick.Waiting
            val changed = withTimeoutOrNull(delay) { state.first { it.revision != ticket.revision } }
            if (changed != null || state.value.revision != ticket.revision) return FangqiAutoTick.Invalidated
            val action = withContext(worker) { session.chooseAction(difficulty) }
            if (state.value.revision != ticket.revision) return FangqiAutoTick.Invalidated
            if (action == null) return FangqiAutoTick.NoAction
            val result = session.apply(action)
            if (!result.accepted) return FangqiAutoTick.Rejected(result.rejection)
            checkpointRequired = true
            return savePending()
        } finally {
            operation.unlock()
        }
    }

    suspend fun retryCheckpoint(): FangqiAutoTick {
        if (!operation.tryLock()) return FangqiAutoTick.Busy
        try {
            return savePending()
        } finally {
            operation.unlock()
        }
    }

    private suspend fun savePending(): FangqiAutoTick {
        if (!checkpointRequired) return FangqiAutoTick.Waiting
        val checkpoint = pending ?: Checkpoint(session.snapshot(), session.serialize()).also { pending = it }
        if (!saveCheckpoint(checkpoint.board, checkpoint.history.copyOf())) return FangqiAutoTick.NeedsSave
        pending = null
        checkpointRequired = false
        return FangqiAutoTick.Saved(checkpoint.board)
    }
}
