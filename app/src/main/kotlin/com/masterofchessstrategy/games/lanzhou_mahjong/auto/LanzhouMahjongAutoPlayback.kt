package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongNativeHistory
import com.masterofchessstrategy.games.lanzhou_mahjong.lanzhouMahjongActionSound
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class LanzhouMahjongAutoControls(
    val paused: Boolean = true,
    val speedPermille: Int = 1_000,
    val seriesLimit: Int = 0,
    val seriesRound: Int = 1,
) {
    init {
        require(speedPermille in 500..4_000)
        require(if (seriesLimit == 0) seriesRound == 1 else seriesLimit in 2..20 && seriesRound in 1..seriesLimit)
    }

    val hasNextInSeries: Boolean get() = seriesRound < seriesLimit

    fun forNextRound() = if (hasNextInSeries) copy(seriesRound = seriesRound + 1)
        else copy(seriesLimit = 0, seriesRound = 1)
}

internal enum class LanzhouMahjongAutoHost { STOPPED, FOREGROUND, AUTHORIZED_BACKGROUND }

internal class LanzhouMahjongAutoCheckpoint(
    val id: String,
    val difficulty: Difficulty,
    val choiceSeed: Long,
    val revision: Long,
    val controls: LanzhouMahjongAutoControls,
    history: ByteArray,
) {
    init { require(id.isNotBlank() && choiceSeed >= 0 && revision in 0 until Long.MAX_VALUE) }

    private val bytes = history.copyOf()
    fun history(): ByteArray = bytes.copyOf()

    fun withControls(next: LanzhouMahjongAutoControls) =
        LanzhouMahjongAutoCheckpoint(id, difficulty, choiceSeed, revision + 1, next, bytes)

    fun afterMove(history: ByteArray) = LanzhouMahjongAutoCheckpoint(
        id, difficulty, (choiceSeed + 1) and Long.MAX_VALUE, revision + 1, controls, history,
    )
}

internal data class LanzhouMahjongAutoState(
    val board: LanzhouMahjongPublicView,
    val controls: LanzhouMahjongAutoControls,
    val revision: Long,
    val difficulty: Difficulty,
)

internal enum class LanzhouMahjongAutoTick { WAITING, BUSY, INVALIDATED, FINISHED, NEEDS_SAVE, SAVED }

/**
 * Call from a single owner dispatcher. Revoke the host before shutting down, then join the
 * current tick before closing Native. The only device view exposed is the fixed public board.
 */
internal class LanzhouMahjongAutoPlayback(
    private val engine: LanzhouMahjongAutoEngine,
    private val worker: CoroutineDispatcher,
    initial: LanzhouMahjongAutoCheckpoint,
    initialView: LanzhouMahjongPublicView,
    private val onSound: (ChineseChessSoundCue) -> Unit = {},
    /** Atomically acknowledge this exact revision, including terminal archiving when applicable. */
    private val save: suspend (expected: LanzhouMahjongAutoCheckpoint, next: LanzhouMahjongAutoCheckpoint) -> Boolean,
) {
    private data class Timing(
        val controls: LanzhouMahjongAutoControls,
        val host: LanzhouMahjongAutoHost = LanzhouMahjongAutoHost.STOPPED,
        val version: Long = 0,
    )

    private data class Commit(
        val checkpoint: LanzhouMahjongAutoCheckpoint,
        val board: LanzhouMahjongPublicView,
        val sound: ChineseChessSoundCue? = null,
    )
    private val timing = MutableStateFlow(Timing(initial.controls))
    private val mutableState = MutableStateFlow(LanzhouMahjongAutoState(initialView, initial.controls, initial.revision, initial.difficulty))
    val state = mutableState.asStateFlow()
    private val operation = Mutex()
    private var committed = initial
    private var pending: Commit? = null

    fun setControls(controls: LanzhouMahjongAutoControls) {
        val before = timing.value
        if (before.controls != controls) timing.value = before.copy(controls = controls, version = before.version + 1)
    }

    fun setHost(host: LanzhouMahjongAutoHost) {
        val before = timing.value
        if (before.host != host) timing.value = before.copy(host = host, version = before.version + 1)
    }

    suspend fun tick(): LanzhouMahjongAutoTick {
        if (!operation.tryLock()) return LanzhouMahjongAutoTick.BUSY
        try {
            if (pending != null) return LanzhouMahjongAutoTick.NEEDS_SAVE
            val ticket = timing.value
            val initialView = state.value.board
            if (ticket.controls != committed.controls) {
                pending = Commit(committed.withControls(ticket.controls), initialView)
                return savePending()
            }
            if (initialView.phase == LanzhouMahjongPhase.WON || initialView.phase == LanzhouMahjongPhase.EXHAUSTIVE_DRAW) {
                return LanzhouMahjongAutoTick.FINISHED
            }
            if (ticket.controls.paused || ticket.host == LanzhouMahjongAutoHost.STOPPED) {
                return LanzhouMahjongAutoTick.WAITING
            }
            val scaled = 1_000_000L / ticket.controls.speedPermille
            val delay = if (ticket.host == LanzhouMahjongAutoHost.AUTHORIZED_BACKGROUND) maxOf(scaled, 2_000) else scaled
            val changed = withTimeoutOrNull(delay) { timing.first { it.version != ticket.version } }
            if (changed != null || timing.value.version != ticket.version) return LanzhouMahjongAutoTick.INVALIDATED
            val before = committed
            val move = withContext(worker) { engine.next(before.history(), before.difficulty, before.choiceSeed) }
            // The worker mutated temporary handles only. A cancellation can safely discard its result.
            if (timing.value.version != ticket.version) return LanzhouMahjongAutoTick.INVALIDATED
            checkNotNull(move) { "Non-terminal automatic mahjong position has no action" }
            val sound = when (move.view.phase) {
                LanzhouMahjongPhase.WON -> ChineseChessSoundCue.VICTORY
                LanzhouMahjongPhase.EXHAUSTIVE_DRAW -> ChineseChessSoundCue.DRAW
                else -> {
                    val count = checkNotNull(LanzhouMahjongNativeHistory.actionCount(move.history))
                    LanzhouMahjongNativeHistory.actionKind(move.history, count - 1)?.let(::lanzhouMahjongActionSound)
                }
            }
            pending = Commit(before.afterMove(move.history), move.view, sound)
            return savePending()
        } finally {
            operation.unlock()
        }
    }

    suspend fun retrySave(): LanzhouMahjongAutoTick {
        if (!operation.tryLock()) return LanzhouMahjongAutoTick.BUSY
        try { return savePending() } finally { operation.unlock() }
    }

    private suspend fun savePending(): LanzhouMahjongAutoTick {
        val next = pending ?: return LanzhouMahjongAutoTick.WAITING
        if (!save(committed, next.checkpoint)) return LanzhouMahjongAutoTick.NEEDS_SAVE
        committed = next.checkpoint
        pending = null
        mutableState.value = LanzhouMahjongAutoState(next.board, committed.controls, committed.revision, committed.difficulty)
        next.sound?.let(onSound)
        return LanzhouMahjongAutoTick.SAVED
    }
}
