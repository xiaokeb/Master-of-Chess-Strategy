package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.engine.GameType
import kotlin.io.encoding.Base64

internal class LanzhouMahjongAutoBackupAdapter(
    slot: BackupStorageSlot,
    private val daoFor: (MocsDatabase) -> LanzhouMahjongAutoDao,
) : GameBackupAdapter {
    override val descriptor = GameBackupDescriptor("LANZHOU_AUTO_ACTIVE", 5, slot, 1, 37, 4_608)

    init { require(slot.gameType == GameType.LANZHOU_MAHJONG) }

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> {
        check(database.inTransaction())
        return listOfNotNull(daoFor(database).find()?.let { row ->
            row.checkpoint()
            encode(row)
        })
    }

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5)
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedGameBackup {
        val row = decode(record)
        LanzhouMahjongAutoEngine.create().use { it.project(row.history) }
        return object : PreparedGameBackup {
            override val storageSlot = descriptor.storageSlot

            override suspend fun write(database: MocsDatabase) {
                check(database.inTransaction())
                daoFor(database).insert(row)
            }
        }
    }

    private fun encode(row: LanzhouMahjongAutoRow) = GameBackupRecord(descriptor.kind, listOf(
        GameType.LANZHOU_MAHJONG.code.toString(), "1", row.sessionId, row.difficultyCode.toString(),
        row.choiceSeed.toString(), row.revision.toString(), if (row.paused) "1" else "0",
        row.speedPermille.toString(), Base64.encode(row.history),
    ))

    private fun decode(record: GameBackupRecord): LanzhouMahjongAutoRow {
        val fields = record.fields
        require(record.kind == descriptor.kind && record.encodedSizeBytes <= descriptor.maximumRecordBytes &&
            fields.size == 9 && fields[0] == GameType.LANZHOU_MAHJONG.code.toString() && fields[1] == "1")
        val row = LanzhouMahjongAutoRow(0, fields[2], fields[3].toInt(), fields[4].toLong(), fields[5].toLong(),
            fields[6] == "1", fields[7].toInt(), Base64.decode(fields[8]))
        row.checkpoint()
        require(encode(row).fields == fields) { "兰州麻将自动演局备份编码无效" }
        return row
    }
}
