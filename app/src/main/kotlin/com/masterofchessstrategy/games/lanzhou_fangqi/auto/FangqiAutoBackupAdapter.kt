package com.masterofchessstrategy.games.lanzhou_fangqi.auto

import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.BackupStorageTable
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiStoredMode
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiStoredSession
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiSessionAdmission

/** An independent backup row with the existing Fangqi history wire format. */
internal class FangqiAutoBackupAdapter(
    private val admission: FangqiSessionAdmission = FangqiSessionAdmission(),
) : GameBackupAdapter {
    private val activeCodec = FangqiBackupAdapter(admission)
    override val descriptor = GameBackupDescriptor(KIND, 5, SLOT, 1, 36,
        FangqiBackupAdapter.MAX_RECORD_BYTES + 37)

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> =
        listOfNotNull(database.fangqiAutoDao().active()?.let { row ->
            row.validate()
            val state = admission.admit(toSession(row))
            val controls = listOf(row.revision.toString(), if (row.paused) "1" else "0", row.speedPermille.toString())
            row.opening.requirePrefix(row)
            val fields = listOf(SLOT.gameType.code.toString()) + controls + activeCodec.encode(state).fields
            GameBackupRecord(KIND, when {
                row.seriesLimit != 0 -> fields + listOf(row.openingCode.toString(), row.seriesLimit.toString(),
                    row.seriesRound.toString())
                row.opening != FangqiAutoOpening.STANDARD -> fields + row.openingCode.toString()
                else -> fields
            })
        })

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5)
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedGameBackup {
        val row = decode(record)
        val restored = row.copy(engineState = admission.admit(toSession(row)).engineState)
        restored.opening.requirePrefix(restored)
        return object : PreparedGameBackup {
            override val storageSlot = SLOT
            override suspend fun write(database: MocsDatabase) {
                database.fangqiAutoDao().insert(restored.copy(engineState = restored.engineState.copyOf()))
            }
        }
    }

    private fun decode(record: GameBackupRecord): FangqiAutoEntity {
        require(record.kind == KIND && record.fields.size in listOf(14, 15, 16, 18) &&
            record.encodedSizeBytes <= descriptor.maximumRecordBytes)
        require(record.fields.first() == SLOT.gameType.code.toString())
        // Previously exported records lacked an owner field. Only revision 4 passed the registry's ownership check.
        val fields = if (record.fields.size == 14) record.fields else record.fields.drop(1)
        val revision = requireNotNull(fields[0].toLongOrNull())
        require(revision.toString() == fields[0] && fields[1] in listOf("0", "1"))
        val speed = requireNotNull(fields[2].toIntOrNull())
        require(speed.toString() == fields[2])
        val hasSeries = fields.size == 17
        val openingCode = if (fields.size == 14) 0 else canonicalInt(fields[14])
        require(fields.size != 15 || openingCode != 0)
        val seriesLimit = if (hasSeries) canonicalInt(fields[15]).also { require(it in 2..20) } else 0
        val seriesRound = if (hasSeries) canonicalInt(fields[16]) else 1
        val session = activeCodec.decode(GameBackupRecord(FangqiBackupAdapter.KIND, fields.subList(3, 14)))
        require(session.mode == FangqiStoredMode.AI_AUTO_PLAY && session.difficulty == Difficulty.EASY &&
            session.updatedAtEpochMillis == 0L && session.undoUseCount == 0 && session.hintUseCount == 0)
        return FangqiAutoEntity(0, session.sessionId, revision, session.acceptedActionCount, session.engineState,
            fields[1] == "1", speed, openingCode, seriesLimit, seriesRound).also { it.validate() }
    }

    private fun canonicalInt(field: String): Int =
        requireNotNull(field.toIntOrNull()).also { require(it.toString() == field) }

    private fun toSession(row: FangqiAutoEntity) = FangqiStoredSession(
        FangqiStoredMode.AI_AUTO_PLAY, Difficulty.EASY, row.engineState, row.sessionId, 0L, row.actionCount,
    )

    private companion object {
        const val KIND = "FANGQI_AUTO"
        val SLOT = BackupStorageSlot(BackupStorageTable.FANGQI_AUTO, GameType.LANZHOU_SQUARE_CHESS)
    }
}
