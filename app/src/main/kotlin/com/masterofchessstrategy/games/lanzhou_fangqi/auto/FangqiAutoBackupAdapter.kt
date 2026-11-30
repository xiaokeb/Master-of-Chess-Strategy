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
        FangqiBackupAdapter.MAX_RECORD_BYTES + 27)

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> =
        listOfNotNull(database.fangqiAutoDao().active()?.let { row ->
            row.validate()
            val state = admission.admit(toSession(row))
            val controls = listOf(row.revision.toString(), if (row.paused) "1" else "0", row.speedPermille.toString())
            GameBackupRecord(KIND, controls + activeCodec.encode(state).fields)
        })

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5)
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedGameBackup {
        val row = decode(record)
        val restored = row.copy(engineState = admission.admit(toSession(row)).engineState)
        return object : PreparedGameBackup {
            override val storageSlot = SLOT
            override suspend fun write(database: MocsDatabase) {
                database.fangqiAutoDao().insert(restored.copy(engineState = restored.engineState.copyOf()))
            }
        }
    }

    private fun decode(record: GameBackupRecord): FangqiAutoEntity {
        val fields = record.fields
        require(record.kind == KIND && fields.size == 14 && record.encodedSizeBytes <= descriptor.maximumRecordBytes)
        val revision = requireNotNull(fields[0].toLongOrNull())
        require(revision.toString() == fields[0] && fields[1] in listOf("0", "1"))
        val speed = requireNotNull(fields[2].toIntOrNull())
        require(speed.toString() == fields[2])
        val session = activeCodec.decode(GameBackupRecord(FangqiBackupAdapter.KIND, fields.drop(3)))
        require(session.mode == FangqiStoredMode.AI_AUTO_PLAY && session.difficulty == Difficulty.EASY &&
            session.updatedAtEpochMillis == 0L && session.undoUseCount == 0 && session.hintUseCount == 0)
        return FangqiAutoEntity(0, session.sessionId, revision, session.acceptedActionCount, session.engineState,
            fields[1] == "1", speed).also { it.validate() }
    }

    private fun toSession(row: FangqiAutoEntity) = FangqiStoredSession(
        FangqiStoredMode.AI_AUTO_PLAY, Difficulty.EASY, row.engineState, row.sessionId, 0L, row.actionCount,
    )

    private companion object {
        const val KIND = "FANGQI_AUTO"
        val SLOT = BackupStorageSlot(BackupStorageTable.FANGQI_AUTO, GameType.LANZHOU_SQUARE_CHESS)
    }
}
