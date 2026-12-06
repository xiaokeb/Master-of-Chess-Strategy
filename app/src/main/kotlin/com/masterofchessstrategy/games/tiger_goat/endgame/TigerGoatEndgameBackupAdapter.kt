package com.masterofchessstrategy.games.tiger_goat.endgame

import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.BackupStorageTable
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.engine.GameType

internal class TigerGoatEndgameBackupAdapter(private val legacy: TigerGoatEndgameLegacySource? = null) : GameBackupAdapter {
    override val descriptor = GameBackupDescriptor(KIND, 5, SLOT, 1, 46,
        64 + 2 * TigerGoatEndgameProgressCodec.MAX_BYTES)

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> {
        val progress = readOrImportTigerGoatEndgameProgress(database, legacy) ?: return emptyList()
        require(progress.completed > 0) { "虎羊棋残局空进度不可存为记录" }
        return listOf(GameBackupRecord(KIND,
            listOf(GAME_CODE, TigerGoatEndgameProgressCodec.encode(progress).toHexString())))
    }

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5)
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedGameBackup {
        val progress = decode(record)
        return object : PreparedGameBackup {
            override val storageSlot = SLOT
            override suspend fun write(database: MocsDatabase) {
                check(database.inTransaction())
                database.tigerGoatEndgameProgressDao().save(progress.toRow())
            }
        }
    }

    private fun decode(record: GameBackupRecord): TigerGoatEndgameProgress {
        require(record.kind == KIND && record.fields.size == 2 && record.fields[0] == GAME_CODE &&
            record.encodedSizeBytes <= descriptor.maximumRecordBytes)
        val hex = record.fields[1]
        require(hex.length in 2..2 * TigerGoatEndgameProgressCodec.MAX_BYTES && hex.length % 2 == 0 &&
            hex.all { it in '0'..'9' || it in 'a'..'f' })
        return TigerGoatEndgameProgressCodec.decode(hex.hexToByteArray()).also { require(it.completed > 0) }
    }

    companion object {
        const val KIND = "TIGER_GOAT_ENDGAME"
        private val GAME_CODE = GameType.TIGER_AND_GOAT.code.toString()
        val SLOT = BackupStorageSlot(BackupStorageTable.TIGER_GOAT_ENDGAME, GameType.TIGER_AND_GOAT)
    }
}
