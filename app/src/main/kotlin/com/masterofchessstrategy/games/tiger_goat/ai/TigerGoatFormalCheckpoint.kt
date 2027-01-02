package com.masterofchessstrategy.games.tiger_goat.ai

import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatSearchLimits

/** 搜索预算是可复现的参数上限，实际棋力另行评测。 */
internal enum class TigerGoatTier(
    val difficulty: Difficulty, val label: String, val winsRequired: Int,
    val allowance: Int?, val limits: TigerGoatSearchLimits,
) {
    EASY(Difficulty.EASY, "简单", 0, null, TigerGoatSearchLimits()),
    MEDIUM(Difficulty.MEDIUM, "中等", 10, 3, TigerGoatSearchLimits(4, 30_000, 2_000)),
    HARD(Difficulty.HARD, "困难", 15, 1, TigerGoatSearchLimits(5, 90_000, 3_000)),
    MASTER(Difficulty.MASTER, "大师", 20, 0, TigerGoatSearchLimits(6, 240_000, 4_500));

    val previous get() = entries.getOrNull(ordinal - 1)
    fun remaining(used: Int) = allowance?.minus(used)

    companion object {
        fun forCode(code: Int?) = requireNotNull(entries.singleOrNull { it.difficulty.code == code })
    }
}

internal data class TigerGoatFormalConfig(
    val humanSide: Int,
    val difficulty: Difficulty = Difficulty.EASY,
) {
    init {
        require(humanSide == 1 || humanSide == 2)
    }
    val tier get() = TigerGoatTier.forCode(difficulty.code)
}

/** Versioned mode metadata surrounds the complete, independently validated MOCT history. */
internal class TigerGoatFormalCheckpoint(
    val sessionId: String,
    val revision: Long,
    val config: TigerGoatFormalConfig,
    val actionCount: Int,
    val updatedAt: Long,
    bytes: ByteArray,
    val version: Int = 1,
    val undoUsed: Int = 0,
    val hintUsed: Int = 0,
) {
    private val history = bytes.copyOf()

    init {
        require(version == 1)
        // 简单档不计数，保持旧档字节及不限次语义。
        val maximum = config.tier.allowance ?: 0
        require(undoUsed in 0..maximum && hintUsed in 0..maximum)
        require(sessionId.isNotBlank() && sessionId.length <= 64)
        require(revision >= 0 && updatedAt >= 0 && actionCount in 0..65_535)
        require(history.isNotEmpty())
    }

    fun copyBytes(): ByteArray = history.copyOf()
    fun copyOwned() = TigerGoatFormalCheckpoint(
        sessionId, revision, config, actionCount, updatedAt, history, version, undoUsed, hintUsed,
    )
}
