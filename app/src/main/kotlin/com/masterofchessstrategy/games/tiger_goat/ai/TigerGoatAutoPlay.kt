package com.masterofchessstrategy.games.tiger_goat.ai

import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAiPositionSnapshot
import com.masterofchessstrategy.games.tiger_goat.TigerGoatAiPositionStamp
import com.masterofchessstrategy.games.tiger_goat.TigerGoatRulesSession
import com.masterofchessstrategy.games.tiger_goat.TigerGoatSnapshot
import com.masterofchessstrategy.games.tiger_goat.TigerGoatWinner
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoCheckpoint
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoOpening
import com.masterofchessstrategy.games.tiger_goat.tigerGoatSound
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal interface TigerGoatAutoSearch {
    val failed: Boolean
    fun start(position: TigerGoatAiPositionSnapshot): Boolean
    fun take(position: TigerGoatAiPositionSnapshot): TigerGoatAction?
    fun cancel()
}

internal data class TigerGoatAutoState(
    val board: TigerGoatSnapshot? = null,
    val actions: Int = 0,
    val paused: Boolean = true,
    val speed: Int = 1_000,
    val saving: Boolean = false,
    val error: Failure? = null,
    val opening: TigerGoatAutoOpening = TigerGoatAutoOpening.STANDARD,
    val roundLimit: Int = 0,
    val completedRounds: Int = 0,
) {
    enum class Failure { LOAD, SAVE, SEARCH }
}

/** Called serially by the game ViewModel. The persisted board advances by one Native action. */
internal class TigerGoatAutoPlay(
    private val rules: TigerGoatRulesSession,
    private val search: TigerGoatAutoSearch,
    private val read: suspend () -> TigerGoatAutoCheckpoint,
    private val write: suspend (TigerGoatAutoCheckpoint) -> Unit,
    private val now: () -> Long,
    private val onSound: (ChineseChessSoundCue) -> Unit = {},
    private val newArchive: (TigerGoatAutoOpening) -> TigerGoatActiveArchive = { it.initialArchive() },
) {
    private class Pending(
        val checkpoint: TigerGoatAutoCheckpoint,
        val sound: ChineseChessSoundCue? = null,
        val replacesRound: Boolean = false,
    )

    private val mutableState = MutableStateFlow(TigerGoatAutoState())
    val state = mutableState.asStateFlow()
    private var committed: TigerGoatAutoCheckpoint? = null
    private var pending: Pending? = null
    private var active: TigerGoatAiPositionSnapshot? = null
    private var nextActionAt = 0L
    private var foreground = true

    suspend fun load() {
        try {
            val saved = read()
            check(rules.restore(saved.archive.engineState) && rules.actionCount == saved.archive.actionCount)
            committed = saved
            nextActionAt = now() + delayFor(saved.speed, finished = finished())
            publish(saved)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = TigerGoatAutoState(error = TigerGoatAutoState.Failure.LOAD)
        }
    }

    suspend fun setControls(paused: Boolean, speed: Int, roundLimit: Int? = null) {
        val saved = committed ?: return
        require(speed in 500..4_000)
        val limit = roundLimit ?: saved.roundLimit
        if (pending != null || saved.paused == paused && saved.speed == speed && saved.roundLimit == limit) return
        search.cancel()
        active = null
        pending = Pending(saved.copy(revision = saved.revision + 1, paused = paused, speed = speed, roundLimit = limit))
        retrySave()
    }

    suspend fun startNextSeries() {
        val saved = committed ?: return
        if (pending != null || state.value.error != null || !finished()) return
        stageNext(saved, manual = true)
    }

    suspend fun tick(visible: Boolean) {
        val saved = committed ?: return
        if (foreground != visible) {
            foreground = visible
            search.cancel()
            active = null
            nextActionAt = now() + delayFor(saved.speed, finished = finished())
        }
        if (saved.paused || pending != null || state.value.error != null || now() < nextActionAt) return
        if (finished()) {
            if (saved.roundLimit > saved.completedRounds + 1) stageNext(saved, manual = false)
            return
        }
        try {
            val position = active
            if (position == null) {
                val request = TigerGoatAiPositionSnapshot(
                    TigerGoatAiPositionStamp(saved.archive.sessionId, saved.revision), saved.archive.engineState,
                )
                if (search.start(request)) active = request
                return
            }
            check(!search.failed)
            val action = search.take(position) ?: return
            active = null
            val before = rules.snapshot()
            check(action in rules.legalActions() && rules.apply(action) == 0)
            val archive = saved.archiveWith(rules.serialize(), rules.actionCount)
            pending = Pending(saved.copy(revision = saved.revision + 1, archive = archive),
                tigerGoatSound(before, rules.snapshot()))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            search.cancel()
            active = null
            check(rules.restore(saved.archive.engineState))
            mutableState.value = state.value.copy(error = TigerGoatAutoState.Failure.SEARCH)
            return
        }
        retrySave()
    }

    private suspend fun stageNext(saved: TigerGoatAutoCheckpoint, manual: Boolean) {
        try {
            val next = saved.copy(archive = newArchive(saved.opening), revision = saved.revision + 1,
                paused = manual, completedRounds = if (manual) 0 else saved.completedRounds + 1)
            check(next.archive.sessionId != saved.archive.sessionId)
            pending = Pending(next, replacesRound = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = state.value.copy(error = TigerGoatAutoState.Failure.SEARCH)
            return
        }
        retrySave()
    }

    fun retrySearch() {
        if (state.value.error == TigerGoatAutoState.Failure.SEARCH) {
            mutableState.value = state.value.copy(error = null)
        }
    }

    suspend fun retrySave() {
        val attempt = pending ?: return
        mutableState.value = state.value.copy(saving = true, error = null)
        try {
            write(attempt.checkpoint)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = state.value.copy(saving = false, error = TigerGoatAutoState.Failure.SAVE)
            return
        }
        val checkpoint = attempt.checkpoint
        if (attempt.replacesRound) {
            check(rules.restore(checkpoint.archive.engineState) && rules.actionCount == checkpoint.archive.actionCount)
        }
        committed = checkpoint
        pending = null
        nextActionAt = now() + delayFor(checkpoint.speed, finished = finished())
        publish(checkpoint)
        attempt.sound?.let(onSound)
    }

    private fun publish(checkpoint: TigerGoatAutoCheckpoint) {
        mutableState.value = TigerGoatAutoState(rules.snapshot(), checkpoint.archive.actionCount,
            checkpoint.paused, checkpoint.speed, opening = checkpoint.opening,
            roundLimit = checkpoint.roundLimit, completedRounds = checkpoint.completedRounds)
    }

    private fun finished() = rules.snapshot().winner != TigerGoatWinner.NONE

    private fun delayFor(speed: Int, finished: Boolean) =
        (1_000_000L / speed).coerceAtLeast(if (foreground && !finished) 0 else 2_000)
}
