package com.masterofchessstrategy.games.tiger_goat.data

import androidx.room.withTransaction
import com.masterofchessstrategy.data.ActiveGameEntity
import com.masterofchessstrategy.data.LoadTutorialProgressResult
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.RoomTutorialProgressRepository
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.data.toGameRecord
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalCheckpoint
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalConfig
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatTier
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Map<TigerGoatTier, Int>.allows(tier: TigerGoatTier) =
    TigerGoatTier.entries.take(tier.ordinal + 1).all { target ->
        target.previous?.let { (get(it) ?: 0) >= target.winsRequired } ?: true
    }

/** Modes share one row. The UI holds a proposal only until the player confirms it. */
internal class TigerGoatModeChange(private val database: MocsDatabase) {
    private val gate = TigerGoatStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()
    private val dao = database.activeGameDao()
    private val tutorials = RoomTutorialProgressRepository(database.tutorialProgressDao())

    data class Selection(
        val savedMode: Int?, val qualified: Boolean, val autoOpening: TigerGoatAutoOpening?,
        val savedFormal: TigerGoatFormalConfig?, val wins: Map<TigerGoatTier, Int>,
    ) {
        fun unlocked(tier: TigerGoatTier) = entryError(tier) == null

        fun entryError(tier: TigerGoatTier): String? = when {
            !qualified -> "请先完成老虎吃羊棋教程"
            !wins.allows(tier) -> "正式胜场不足，请返回模式选择查看解锁条件"
            else -> null
        }
    }

    suspend fun selection(): Selection = gate.access(owner) {
        database.withTransaction {
            val row = active()
            val formal = row?.takeIf(TigerGoatFormalActiveRow::hasKnownFormat)?.let(TigerGoatFormalActiveRow::config)
            val qualified = isQualified()
            Selection(row?.modeCode, qualified, row?.autoOpening(), formal, if (qualified) qualifyingWins() else emptyMap())
        }
    }

    internal class Proposal internal constructor(
        internal val owner: TigerGoatStorageEpochGate.Owner,
        private val previous: ActiveGameEntity?,
        internal val formal: TigerGoatFormalConfig?,
        internal val opening: TigerGoatAutoOpening?,
    ) {
        val replacesSavedGame: Boolean get() = previous != null
        internal fun matches(current: ActiveGameEntity?) = previous == current
    }

    suspend fun prepare(formal: TigerGoatFormalConfig?, opening: TigerGoatAutoOpening? = null): Proposal = gate.access(owner) {
        require(formal == null || opening == null)
        val row = active()
        require(row == null || canReplace(row, formal, opening)) { "已有此模式棋局或存档无法替换" }
        database.withTransaction { requireQualification(formal, opening) }
        Proposal(owner, row, formal, opening)
    }

    suspend fun start(proposal: Proposal) {
        require(proposal.owner === owner) { "请重新确认虎羊棋模式切换" }
        val opening = proposal.opening
        val archive = withContext(Dispatchers.Default) {
            NativeTigerGoatSession().use { native ->
                opening?.applyTo(native)
                TigerGoatActiveArchive(UUID.randomUUID().toString(), native.serialize(), opening?.actionCount ?: 0,
                    System.currentTimeMillis())
            }
        }
        val formal = proposal.formal
        val newRow = when {
            opening != null -> TigerGoatAutoCheckpoint(archive, opening = opening).toEntity()
            formal != null -> TigerGoatFormalActiveRow.to(TigerGoatFormalCheckpoint(
                archive.sessionId, 1L, formal, 0, archive.updatedAtEpochMillis, archive.engineState,
            ))
            else -> archive.toEntity()
        }
        gate.commitReplacement(owner) {
            database.withTransaction {
                val row = active()
                check(proposal.matches(row) && (row == null || canReplace(row, formal, opening))) {
                    "虎羊棋存档已更新，请重新确认"
                }
                requireQualification(formal, opening)
                dao.upsert(newRow)
            }
        }
    }

    private suspend fun active() = dao.find(GameType.TIGER_AND_GOAT.code)

    private fun canReplace(row: ActiveGameEntity, formal: TigerGoatFormalConfig?, opening: TigerGoatAutoOpening?): Boolean {
        val mode = when (row.modeCode) {
            StoredGameMode.LOCAL_TWO_PLAYER.code -> StoredGameMode.LOCAL_TWO_PLAYER
            StoredGameMode.HUMAN_VS_AI.code -> StoredGameMode.HUMAN_VS_AI
            StoredGameMode.AI_AUTO_PLAY.code -> StoredGameMode.AI_AUTO_PLAY
            else -> return false
        }
        val requested = when {
            opening != null -> StoredGameMode.AI_AUTO_PLAY
            formal != null -> StoredGameMode.HUMAN_VS_AI
            else -> StoredGameMode.LOCAL_TWO_PLAYER
        }
        return mode != requested || opening != null && row.autoOpening() != opening ||
            formal != null && TigerGoatFormalActiveRow.hasKnownFormat(row) && TigerGoatFormalActiveRow.config(row) != formal
    }

    private fun ActiveGameEntity.autoOpening(): TigerGoatAutoOpening? =
        if (modeCode == StoredGameMode.AI_AUTO_PLAY.code) {
            runCatching { TigerGoatAutoCheckpoint.from(this).opening }.getOrNull()
        } else null

    private suspend fun requireQualification(formal: TigerGoatFormalConfig?, opening: TigerGoatAutoOpening?) {
        if (formal == null && opening == null) return
        check(isQualified()) { "请先完成老虎吃羊棋教程" }
        if (formal != null && formal.tier != TigerGoatTier.EASY) {
            check(qualifyingWins().allows(formal.tier)) {
                "正式胜场不足，请返回模式选择查看解锁条件"
            }
        }
    }

    /** 在同一 Room 事务里按主键逐局核验，达到门槛就停止，避免装入其他棋种的完整棋谱。 */
    private suspend fun qualifyingWins(): Map<TigerGoatTier, Int> {
        val wins = mutableMapOf<TigerGoatTier, Int>()
        for (target in TigerGoatTier.entries.drop(1)) {
            val tier = checkNotNull(target.previous)
            var count = 0
            database.openHelper.readableDatabase.query(
                """SELECT recordId FROM game_records WHERE gameTypeCode = ? AND modeCode = ?
                   AND difficultyCode = ? AND isEndgame = 0 AND playerIndex IN (0,1)
                   AND resultCode = playerIndex + 1 ORDER BY completedAtEpochMillis DESC""",
                arrayOf(GameType.TIGER_AND_GOAT.code, StoredGameMode.HUMAN_VS_AI.code, tier.difficulty.code),
            ).use { ids ->
                while (count < target.winsRequired && ids.moveToNext()) {
                    val record = database.gameRecordDao().find(ids.getString(0))?.toGameRecord() ?: continue
                    try {
                        requireCompletedTigerGoatRecord(record)
                        count++
                    } catch (_: IllegalArgumentException) {
                        // 损坏或非标准开局的棋谱不贡献解锁胜场。
                    }
                }
            }
            wins[tier] = count
            if (count < target.winsRequired) break
        }
        return wins
    }

    private suspend fun isQualified(): Boolean {
        val result = tutorials.load(GameType.TIGER_AND_GOAT)
        return result is LoadTutorialProgressResult.Loaded && result.progress.isCompleted
    }
}
