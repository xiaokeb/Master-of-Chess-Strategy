package com.masterofchessstrategy.games.tiger_goat.data

import androidx.room.withTransaction
import com.masterofchessstrategy.data.ActiveGameEntity
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.games.tiger_goat.ai.GatedTigerGoatFormalSessionStore
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalCheckpoint
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalConfig
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatTier
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalLoadResult
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The active row contains raw MOCT plus versioned formal metadata. */
internal object TigerGoatFormalActiveRow {
    private fun variant(code: Int?) = if (code == Difficulty.EASY.code) "tiger-goat-ai-v1:" else "tiger-goat-ai-v2:$code:"

    fun hasKnownFormat(row: ActiveGameEntity): Boolean =
        row.modeCode == StoredGameMode.HUMAN_VS_AI.code && Difficulty.entries.any { it.code == row.difficultyCode } &&
            row.sessionVariantId.startsWith(variant(row.difficultyCode)) && row.envelopeVersion == 5 &&
            row.engineFormatVersion in 1..2 && row.playerIndex in 0..1 &&
            (row.engineState.getOrNull(4)?.toInt() ?: -1) in 1..2 &&
            row.engineState.getOrNull(5) == 1.toByte()

    fun from(row: ActiveGameEntity): TigerGoatFormalCheckpoint {
        require(hasKnownFormat(row))
        val prefix = variant(row.difficultyCode)
        val revision = row.sessionVariantId.removePrefix(prefix).toLong()
        require(row.sessionVariantId == "$prefix$revision")
        val config = config(row)
        val archive = TigerGoatActiveArchive.fromEntity(row.copy(modeCode = StoredGameMode.LOCAL_TWO_PLAYER.code,
            difficultyCode = null, sessionVariantId = "", playerIndex = 0, undoUseCount = 0, hintUseCount = 0))
        return TigerGoatFormalCheckpoint(archive.sessionId, revision, config, archive.actionCount,
            archive.updatedAtEpochMillis, archive.engineState, undoUsed = row.undoUseCount, hintUsed = row.hintUseCount)
    }

    fun config(row: ActiveGameEntity) =
        TigerGoatFormalConfig(row.playerIndex + 1, TigerGoatTier.forCode(row.difficultyCode).difficulty)

    fun archive(checkpoint: TigerGoatFormalCheckpoint) = TigerGoatActiveArchive(checkpoint.sessionId,
        checkpoint.copyBytes(), checkpoint.actionCount, checkpoint.updatedAt)

    fun to(checkpoint: TigerGoatFormalCheckpoint) = archive(checkpoint).toEntity().copy(
        modeCode = StoredGameMode.HUMAN_VS_AI.code, difficultyCode = checkpoint.config.difficulty.code,
        sessionVariantId = "${variant(checkpoint.config.difficulty.code)}${checkpoint.revision}", playerIndex = checkpoint.config.humanSide - 1,
        undoUseCount = checkpoint.undoUsed, hintUseCount = checkpoint.hintUsed,
    )
}

/** Compare against the last observed row so a second owner cannot silently replace a newer save. */
private class RoomTigerGoatFormalSessionStore(private val database: MocsDatabase) : TigerGoatFormalSessionStore {
    private val dao = database.activeGameDao()
    private val records = database.gameRecordDao()
    private var observed: ActiveGameEntity? = null
    private var loaded = false
    override val isCurrent = true

    override suspend fun load(): TigerGoatFormalLoadResult {
        val row = dao.find(GameType.TIGER_AND_GOAT.code)
        observed = row
        loaded = true
        if (row == null) return TigerGoatFormalLoadResult.Missing
        if (row.modeCode == StoredGameMode.LOCAL_TWO_PLAYER.code) return TigerGoatFormalLoadResult.LocalGame
        if (!TigerGoatFormalActiveRow.hasKnownFormat(row)) return TigerGoatFormalLoadResult.Incompatible
        val checkpoint = try { TigerGoatFormalActiveRow.from(row) }
        catch (_: IllegalArgumentException) {
            return TigerGoatFormalLoadResult.Damaged(TigerGoatFormalActiveRow.config(row))
        }
        return try {
            withContext(Dispatchers.Default) {
                tigerGoatFormalOutcome(TigerGoatFormalActiveRow.archive(checkpoint))
            }
            TigerGoatFormalLoadResult.Loaded(checkpoint)
        } catch (_: IllegalArgumentException) {
            TigerGoatFormalLoadResult.Damaged(checkpoint.config)
        }
    }

    override suspend fun save(checkpoint: TigerGoatFormalCheckpoint) {
        check(loaded) { "请先读取虎羊棋存档" }
        val row = TigerGoatFormalActiveRow.to(checkpoint)
        val archive = TigerGoatFormalActiveRow.archive(checkpoint)
        val outcome = withContext(Dispatchers.Default) { tigerGoatFormalOutcome(archive) }
        val record = completedTigerGoatRecord(archive, row.playerIndex, outcome, difficulty = checkpoint.config.difficulty)
        database.withTransaction {
            val current = dao.find(GameType.TIGER_AND_GOAT.code)
            check(current == observed || current == row) { "虎羊棋存档已更新，请重新打开" }
            check(current == null || current.modeCode == StoredGameMode.HUMAN_VS_AI.code) { "已有其他模式的虎羊棋局" }
            if (current != row) dao.upsert(row)
            if (record != null) {
                val previous = records.find(record.recordId)
                if (previous == null) {
                    check(records.insert(record) != -1L) { "虎羊棋棋谱保存失败" }
                } else {
                    // A retry must keep the same game and preserve any user favorite.
                    check(previous.copy(isFavorite = false) == record) { "虎羊棋棋谱编号与已有棋谱冲突" }
                }
            }
        }
        observed = row
    }

}

internal fun roomTigerGoatFormalStore(database: MocsDatabase): TigerGoatFormalSessionStore =
    GatedTigerGoatFormalSessionStore(RoomTigerGoatFormalSessionStore(database), TigerGoatStorageEpochGate.forDatabase(database))
