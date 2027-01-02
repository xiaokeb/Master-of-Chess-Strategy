package com.masterofchessstrategy.games.tiger_goat.data

import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.BackupStorageTable
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.GameBackupSnapshotGuard
import com.masterofchessstrategy.data.GameRecordEntity
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.data.toGameRecord
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatBackupWire.decodeHex
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatBackupWire.toHex

/** Completed histories have their own wire kind and share the active room's backup transaction. */
internal class TigerGoatCompletedBackupAdapter : GameBackupAdapter, GameBackupSnapshotGuard {
    override val descriptor = GameBackupDescriptor(KIND, 5, SLOT, 200_000, 35, MAX_RECORD_BYTES)

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> =
        database.gameRecordDao().listAll().filter { it.gameTypeCode == GameType.TIGER_AND_GOAT.code }.map(::encode)

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5)
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedGameBackup {
        val row = decode(record)
        requireCompletedTigerGoatRecord(requireNotNull(row.toGameRecord()))
        return PreparedCompleted(row)
    }

    override fun validatePreparedSnapshot(records: List<PreparedGameBackup>) {
        val active = records.filterIsInstance<TigerGoatBackupAdapter.PreparedTigerGoatBackup>().singleOrNull()
            ?: return
        val archived = records.filterIsInstance<PreparedCompleted>().firstOrNull { it.row.recordId == active.sessionId }
        require(archived == null || active.matchesCompleted(archived.row)) {
            "Tiger-goat active and completed histories disagree"
        }
    }

    private fun encode(row: GameRecordEntity): GameBackupRecord {
        require(Difficulty.entries.any { it.code == row.difficultyCode } && !row.isEndgame)
        val version = when (row.modeCode) {
            StoredGameMode.HUMAN_VS_AI.code -> if (row.difficultyCode == Difficulty.EASY.code) "1" else "3"
            StoredGameMode.AI_AUTO_PLAY.code -> "2".also { require(row.difficultyCode == Difficulty.EASY.code) }
            else -> error("Unknown tiger-goat record mode")
        }
        return GameBackupRecord(KIND, listOf(
            GameType.TIGER_AND_GOAT.code.toString(), version, row.recordId.toByteArray(Charsets.UTF_8).toHex(),
            row.engineFormatVersion.toString(), row.moveCount.toString(), row.completedAtEpochMillis.toString(),
            row.playerIndex.toString(), row.resultCode.toString(), if (row.isFavorite) "1" else "0",
            row.engineState.toHex(),
        ) + if (version == "3") listOf(row.difficultyCode.toString()) else emptyList())
    }

    private fun decode(record: GameBackupRecord): GameRecordEntity {
        val fields = record.fields
        val ranked = fields.getOrNull(1) == "3"
        require(record.kind == KIND && fields.size == (if (ranked) 11 else 10) && record.encodedSizeBytes <= MAX_RECORD_BYTES)
        require(fields[0] == GameType.TIGER_AND_GOAT.code.toString() && fields[8] in listOf("0", "1"))
        val mode = when (fields[1]) {
            "1", "3" -> StoredGameMode.HUMAN_VS_AI
            "2" -> StoredGameMode.AI_AUTO_PLAY
            else -> throw IllegalArgumentException("Unknown tiger-goat record version")
        }
        val archive = TigerGoatActiveArchive(
            decodeHex(fields[2], MAX_ID_BYTES).toString(Charsets.UTF_8),
            decodeHex(fields[9], TigerGoatActiveArchive.MAX_STATE_BYTES),
            fields[4].toInt(), fields[5].toLong(),
        )
        require(archive.engineFormatVersion == fields[3].toInt())
        val row = GameRecordEntity(
            recordId = archive.sessionId,
            gameTypeCode = GameType.TIGER_AND_GOAT.code,
            modeCode = mode.code,
            difficultyCode = if (ranked) fields[10].toInt() else Difficulty.EASY.code,
            resultCode = fields[7].toInt().also { require(it in 1..2) },
            engineFormatVersion = archive.engineFormatVersion,
            engineState = archive.engineState,
            moveCount = archive.actionCount,
            isFavorite = fields[8] == "1",
            completedAtEpochMillis = archive.updatedAtEpochMillis,
            playerIndex = fields[6].toInt().also {
                require(it == 0 || mode == StoredGameMode.HUMAN_VS_AI && it == 1)
            },
        )
        require(encode(row) == record) { "Tiger-goat record backup is not canonical" }
        return row
    }

    private class PreparedCompleted(val row: GameRecordEntity) : PreparedGameBackup {
        override val storageSlot = SLOT
        override val completedRecordIds: Set<String> get() = setOf(row.recordId)
        override suspend fun write(database: MocsDatabase) {
            check(database.gameRecordDao().insert(row) != -1L) { "虎羊棋恢复棋谱时编号冲突" }
        }
    }

    private companion object {
        const val KIND = "TIGER_GOAT_RECORD"
        const val MAX_ID_BYTES = 256
        const val MAX_RECORD_BYTES = 128 + MAX_ID_BYTES * 2 + TigerGoatActiveArchive.MAX_STATE_BYTES * 2
        val SLOT = BackupStorageSlot(BackupStorageTable.TIGER_GOAT_RECORD, GameType.TIGER_AND_GOAT)
    }
}
