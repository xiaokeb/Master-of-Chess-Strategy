package com.masterofchessstrategy.games.tiger_goat.ai

import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.tiger_goat.tigerGoatSound

import com.masterofchessstrategy.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.games.tiger_goat.TigerGoatBoardSpec
import com.masterofchessstrategy.games.tiger_goat.TigerGoatDisplayState
import com.masterofchessstrategy.games.tiger_goat.TigerGoatGameController
import com.masterofchessstrategy.games.tiger_goat.TigerGoatPhase
import com.masterofchessstrategy.games.tiger_goat.TigerGoatRulesSession
import com.masterofchessstrategy.games.tiger_goat.TigerGoatWinner
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class TigerGoatFormalPageState(
    val boardSpec: TigerGoatBoardSpec? = null,
    val game: TigerGoatDisplayState? = null,
    val config: TigerGoatFormalConfig? = null,
    val busy: Boolean = true,
    val thinking: Boolean = false,
    val error: String? = null,
    val canRetrySave: Boolean = false,
    val canRetryAi: Boolean = false,
    val recoveryBlocked: Boolean = false,
    val retired: Boolean = false,
    val canRequestHint: Boolean = false,
    val hintInProgress: Boolean = false,
    val hint: TigerGoatAction? = null,
    val hintUnavailable: Boolean = false,
    val canRestartRecovery: Boolean = false,
    val undoRemaining: Int? = null,
    val hintRemaining: Int? = null,
)

/**
 * Host calls controls/advanceAi/beginRetirement on one control dispatcher (Android Main).
 * Persistence is serialized here. Host must join retire() outside a cancelled page scope,
 * before releasing the fixed writer or navigating away. No worker mutates the live board.
 */
internal class TigerGoatFormalGameOwner(
    private val store: TigerGoatFormalSessionStore,
    private val rules: TigerGoatRulesSession,
    private val search: TigerGoatFormalSearch,
    private val initialConfig: TigerGoatFormalConfig,
    private val entryError: (TigerGoatFormalConfig) -> String?,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val onSound: (ChineseChessSoundCue) -> Unit = {},
) {
    private val controlThread = Thread.currentThread()
    private val operations = Mutex()
    private val mutableState = MutableStateFlow(TigerGoatFormalPageState())
    val uiState: StateFlow<TigerGoatFormalPageState> = mutableState
    private var controller = TigerGoatGameController(rules)
    private var config = initialConfig
    private var sessionId = ""
    private var revision = 0L
    private var pendingSave: TigerGoatFormalCheckpoint? = null
    private var pendingSound: ChineseChessSoundCue? = null
    private var hintInProgress = false
    private var hint: TigerGoatAction? = null
    private var hintUnavailable = false
    private var undoUsed = 0
    private var hintUsed = 0
    private var loaded = false
    private var retiring = false
    private var closed = false
    private var retirementFailure: Throwable? = null

    suspend fun load() = operations.withLock {
        control()
        if (!acceptsWork() || loaded || pendingSave != null) return@withLock
        search.cancel()
        publish(busy = true)
        try {
            val result = store.load()
            if (!acceptsWork()) return@withLock
            when (result) {
                TigerGoatFormalLoadResult.Missing -> {
                    entryError(initialConfig)?.let { return@withLock publish(error = it, recoveryBlocked = true) }
                    config = initialConfig
                    rules.reset()
                    controller = TigerGoatGameController(rules)
                    sessionId = newId()
                    revision = 0
                    loaded = true
                    checkpointAndSave()
                }
                TigerGoatFormalLoadResult.LocalGame ->
                    publish(error = "已有本地双人棋局，请从本地对局入口继续", recoveryBlocked = true)
                TigerGoatFormalLoadResult.Incompatible -> recoveryError()
                is TigerGoatFormalLoadResult.Damaged -> damagedCheckpoint(result.config)
                is TigerGoatFormalLoadResult.Loaded -> {
                    if (!acceptsWork()) return@withLock
                    val saved = result.checkpoint
                    // Even a locked save must identify its own tier and side in the recovery UI.
                    config = saved.config
                    entryError(config)?.let { return@withLock publish(error = it, recoveryBlocked = true) }
                    if (!rules.restore(saved.copyBytes()) || rules.actionCount != saved.actionCount) {
                        damagedCheckpoint(saved.config)
                    } else {
                        sessionId = saved.sessionId
                        revision = saved.revision
                        undoUsed = saved.undoUsed
                        hintUsed = saved.hintUsed
                        loaded = true
                        pendingSave = null
                        controller = TigerGoatGameController(rules)
                        armSearch()
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (acceptsWork()) recoveryError()
        }
    }

    suspend fun onPointTap(point: Int) = human { it.onPointTap(point) }
    suspend fun endChain() = human { it.endChain() }
    suspend fun passGoat() = human { it.passGoat() }
    suspend fun resign() = human { it.resign() }

    private suspend fun human(action: (TigerGoatGameController) -> Unit) = operations.withLock {
        control()
        if (!ready() || isAiTurn()) return@withLock
        val beforeBoard = rules.snapshot()
        val before = rules.serialize()
        action(controller)
        if (before.contentEquals(rules.serialize())) publish() else {
            search.cancel()
            clearHint()
            checkpointAndSave(tigerGoatSound(beforeBoard, rules.snapshot(), config.humanSide))
        }
    }

    /** Rewind to the start of the human turn, including both sides' complete jump chains. */
    suspend fun undo() = operations.withLock {
        control()
        if (!ready(allowAiFailure = true) || !canUndoTurn() || rules.snapshot().winner != TigerGoatWinner.NONE) return@withLock
        clearHint()
        search.cancel()
        if (rules.undo()) {
            while (rules.actionCount > 0 && rules.snapshot().let {
                it.toMove != config.humanSide || it.phase == TigerGoatPhase.CAPTURE_CHAIN
            }) {
                if (!rules.undo()) break
            }
            controller = TigerGoatGameController(rules)
            if (config.tier.allowance != null) undoUsed++
            checkpointAndSave()
        } else armSearch()
    }

    /** Host obtains explicit confirmation before replacing an ongoing game or damaged checkpoint. */
    suspend fun restart(terminalOnly: Boolean = false) = operations.withLock {
        control()
        if (!acceptsWork() || pendingSave != null || (!loaded && !uiState.value.canRestartRecovery)) return@withLock
        if (terminalOnly && (!loaded || rules.snapshot().winner == TigerGoatWinner.NONE)) return@withLock
        entryError(config)?.let { return@withLock publish(error = it, recoveryBlocked = true) }
        clearHint()
        search.cancel()
        rules.reset()
        controller = TigerGoatGameController(rules)
        sessionId = newId()
        revision = 0
        undoUsed = 0
        hintUsed = 0
        loaded = true
        checkpointAndSave()
    }

    /** Host polls only while this page is active. Each accepted AI action is saved first. */
    suspend fun advanceAi() = operations.withLock {
        control()
        if (!ready()) return@withLock
        if (hintInProgress) return@withLock advanceHint()
        if (!isAiTurn()) return@withLock
        try {
            if (search.failed) return@withLock aiError()
            val action = search.consume(checkpoint())
            if (action == null) {
                search.start() // A cancelled Native request may still be draining; retry next tick.
                return@withLock
            }
            if (action !in rules.legalActions()) return@withLock aiError()
            val before = rules.snapshot()
            search.cancel()
            if (rules.apply(action) != 0) return@withLock aiError()
            controller = TigerGoatGameController(rules)
            checkpointAndSave(tigerGoatSound(before, rules.snapshot(), config.humanSide))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            aiError()
        }
    }

    suspend fun requestHint() = operations.withLock {
        control()
        if (!ready() || config.tier.remaining(hintUsed) == 0 ||
            rules.snapshot().winner != TigerGoatWinner.NONE || isAiTurn() || hintInProgress || hint != null)
            return@withLock
        clearHint()
        hintInProgress = true
        try {
            search.replace(checkpoint())
            search.start() // A cancelled worker can still be draining; advanceHint retries on the next tick.
            publish()
        } catch (_: Exception) {
            hintFailed()
        }
    }

    private suspend fun advanceHint() {
        try {
            if (search.failed) return hintFailed()
            val suggested = search.consume(checkpoint())
            if (suggested == null) {
                search.start()
                return
            }
            if (suggested.kind == TigerGoatActionKind.RESIGN || suggested !in rules.legalActions()) return hintFailed()
            hintInProgress = false
            hint = suggested
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return hintFailed()
        }
        // 限次提示先保存用量再展示。失败时保留同一快照，重试不会再扣一次。
        if (config.tier.allowance == null) publish() else {
            hintUsed++
            checkpointAndSave()
        }
    }

    private fun hintFailed() {
        search.cancel()
        clearHint()
        hintUnavailable = true
        publish()
    }

    private fun clearHint() {
        hintInProgress = false
        hint = null
        hintUnavailable = false
    }

    suspend fun retryAi() = operations.withLock {
        control()
        if (ready(allowAiFailure = true) && mutableState.value.canRetryAi) armSearch()
    }

    suspend fun retrySave() = operations.withLock {
        control()
        if (acceptsWork() && pendingSave != null) savePending()
    }

    /** Non-blocking admission fence. Call synchronously on leave or storage-epoch change. */
    fun beginRetirement() {
        control()
        if (retiring || closed) return
        retiring = true
        search.seal()
        mutableState.value = mutableState.value.copy(
            busy = true, thinking = false, retired = true, canRetryAi = false,
            canRetrySave = false, game = mutableState.value.game?.copy(busy = true),
            canRequestHint = false, hintInProgress = false, hint = null, hintUnavailable = false,
        )
    }

    suspend fun retire() {
        beginRetirement()
        withContext(NonCancellable) {
            operations.withLock {
                retirementFailure?.let { throw it }
                if (closed) return@withLock
                try {
                    withContext(Dispatchers.IO) { search.closeAndJoinBlocking() }
                    rules.close()
                    closed = true
                    pendingSave = null
                    mutableState.value = mutableState.value.copy(busy = false)
                } catch (failure: Throwable) {
                    retirementFailure = failure
                    mutableState.value = mutableState.value.copy(
                        busy = false, error = "对局资源释放失败，暂时无法安全返回",
                    )
                    throw failure
                }
            }
        }
    }

    private suspend fun checkpointAndSave(sound: ChineseChessSoundCue? = null) {
        check(revision < Long.MAX_VALUE) { "虎羊棋对局版本已达上限" }
        revision += 1
        pendingSave = checkpoint()
        pendingSound = sound
        savePending()
    }

    private suspend fun savePending() {
        val saved = pendingSave ?: return
        publish(busy = true)
        try {
            store.save(saved.copyOwned())
            if (!acceptsWork()) return
            pendingSave = null
            val sound = pendingSound
            pendingSound = null
            armSearch()
            sound?.let(onSound)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (acceptsWork()) publish(error = "存档保存失败，请重试后继续", canRetrySave = true)
        }
    }

    private fun checkpoint() = TigerGoatFormalCheckpoint(
        sessionId, revision, config, rules.actionCount, now(), rules.serialize(),
        undoUsed = undoUsed, hintUsed = hintUsed,
    )

    // 执羊时，虎方开局移羊是 AI 动作，不能单独撤回并扣费。
    private fun canUndoTurn() = config.tier.remaining(undoUsed) != 0 &&
        rules.actionCount > (if (config.humanSide == 2) 1 else 0)

    private fun armSearch() {
        if (!acceptsWork()) return
        try {
            search.replace(checkpoint())
            if (isAiTurn()) search.start()
            publish()
        } catch (_: Exception) {
            aiError()
        }
    }

    private fun isAiTurn() = rules.snapshot().let {
        it.winner == TigerGoatWinner.NONE && it.toMove != config.humanSide
    }

    private fun ready(allowAiFailure: Boolean = false): Boolean = acceptsWork() && loaded &&
        pendingSave == null && !mutableState.value.recoveryBlocked &&
        (mutableState.value.error == null || (allowAiFailure && mutableState.value.canRetryAi))

    private fun acceptsWork(): Boolean {
        if (retiring || closed) return false
        if (!store.isCurrent) {
            beginRetirement()
            mutableState.value = mutableState.value.copy(error = "本地数据已替换，请重新打开虎羊棋")
            return false
        }
        return true
    }

    private fun control() = check(Thread.currentThread() === controlThread) {
        "虎羊棋对局必须在同一控制线程操作"
    }

    private fun recoveryError() = publish(error = "存档无法恢复，请重试载入", recoveryBlocked = true)
    private fun damagedCheckpoint(savedConfig: TigerGoatFormalConfig) {
        val blocked = entryError(savedConfig)
        config = savedConfig
        publish(
            error = blocked ?: "正式存档已损坏，可重试载入或确认重开",
            recoveryBlocked = true,
            canRestartRecovery = blocked == null,
        )
    }
    private fun aiError() {
        search.cancel()
        publish(error = "AI 暂不可用，请重试或悔棋", canRetryAi = true)
    }

    private fun publish(
        busy: Boolean = false,
        error: String? = null,
        canRetrySave: Boolean = false,
        canRetryAi: Boolean = false,
        recoveryBlocked: Boolean = false,
        canRestartRecovery: Boolean = false,
    ) {
        if (!acceptsWork()) return
        val thinking = loaded && pendingSave == null && error == null && isAiTurn()
        val display = controller.uiState.value
        mutableState.value = TigerGoatFormalPageState(
            rules.spec, display.copy(
                busy = busy || error != null || thinking,
                canUndo = display.canUndo && display.winner == TigerGoatWinner.NONE && canUndoTurn(),
            ),
            config, busy, thinking, error, canRetrySave, canRetryAi, recoveryBlocked,
            canRequestHint = loaded && !busy && pendingSave == null && error == null && config.tier.remaining(hintUsed) != 0 &&
                !thinking && !hintInProgress && hint == null && rules.snapshot().winner == TigerGoatWinner.NONE,
            hintInProgress = hintInProgress,
            hint = hint.takeIf { pendingSave == null },
            undoRemaining = config.tier.remaining(undoUsed),
            hintRemaining = config.tier.remaining(hintUsed),
            hintUnavailable = hintUnavailable,
            canRestartRecovery = canRestartRecovery,
        )
    }
}
