package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.BackupStorageTable
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongNativeHistory
import kotlin.io.encoding.Base64

internal class LanzhouMahjongAutoArchiveBackupAdapter : GameBackupAdapter {
    override val descriptor = GameBackupDescriptor("LANZHOU_AUTO_ARCHIVE", 5,
        BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_AUTO_ARCHIVE, GameType.LANZHOU_MAHJONG),
        200_000, 38, 4_608)

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> {
        check(database.inTransaction())
        val dao = database.lanzhouMahjongAutoArchiveDao()
        val records = mutableListOf<GameBackupRecord>()
        do {
            val page = dao.page(128, records.size)
            records.addAll(page.map(::encode))
            require(records.size <= 200_000)
        } while (page.size == 128)
        return records
    }

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5)
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedGameBackup {
        val row = decode(record)
        validateLanzhouMahjongAutoTerminal(row.history)
        return object : PreparedGameBackup {
            override val storageSlot = descriptor.storageSlot
            override val completedRecordIds = setOf(row.sessionId)
            override suspend fun write(database: MocsDatabase) {
                check(database.inTransaction())
                database.lanzhouMahjongAutoArchiveDao().insert(row)
            }
        }
    }

    private fun encode(row: LanzhouMahjongAutoArchiveRow) = GameBackupRecord(descriptor.kind, listOf(
        GameType.LANZHOU_MAHJONG.code.toString(), "1", row.sessionId, row.difficultyCode.toString(),
        row.savedAtEpochMillis.toString(), Base64.encode(row.history),
    ))

    private fun decode(record: GameBackupRecord): LanzhouMahjongAutoArchiveRow {
        val fields = record.fields
        require(record.kind == descriptor.kind && record.encodedSizeBytes <= descriptor.maximumRecordBytes &&
            fields.size == 6 && fields[0] == GameType.LANZHOU_MAHJONG.code.toString() && fields[1] == "1")
        val row = LanzhouMahjongAutoArchiveRow(fields[2], fields[3].toInt(), fields[4].toLong(), Base64.decode(fields[5]))
        require(row.sessionId.matches(Regex("[A-Za-z0-9_-]{1,64}")) && row.savedAtEpochMillis >= 0 &&
            Difficulty.entries.any { it.code == row.difficultyCode } &&
            LanzhouMahjongNativeHistory.actionCount(row.history) != null && encode(row).fields == fields)
        return row
    }
}
