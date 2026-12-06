package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.engine.GameType

internal class LanzhouMahjongEndgameBackupAdapter(
    private val slot: BackupStorageSlot,
    private val daoProvider: (MocsDatabase) -> LanzhouMahjongEndgameProgressDao,
    private val legacy: LanzhouMahjongEndgameLegacySource? = null,
) : GameBackupAdapter {
    init { require(slot.gameType == GameType.LANZHOU_MAHJONG) }

    override val descriptor = GameBackupDescriptor(KIND, 5, slot, 1, 47,
        64 + 2 * LanzhouMahjongEndgameProgressCodec.MAX_BYTES)

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> {
        val progress = readOrImportLanzhouMahjongEndgameProgress(database, daoProvider(database), legacy) ?: return emptyList()
        return listOf(GameBackupRecord(KIND, listOf(GAME_CODE, LanzhouMahjongEndgameProgressCodec.encode(progress).toHexString())))
    }

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5)
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedGameBackup {
        val progress = decode(record)
        return object : PreparedGameBackup {
            override val storageSlot = slot
            override suspend fun write(database: MocsDatabase) {
                check(database.inTransaction())
                daoProvider(database).saveVerified(progress)
            }
        }
    }

    private fun decode(record: GameBackupRecord): LanzhouMahjongEndgameProgress {
        require(record.kind == KIND && record.fields.size == 2 && record.fields[0] == GAME_CODE &&
            record.encodedSizeBytes <= descriptor.maximumRecordBytes)
        val hex = record.fields[1]
        require(hex.length in 2..2 * LanzhouMahjongEndgameProgressCodec.MAX_BYTES && hex.length % 2 == 0 &&
            hex.all { it in '0'..'9' || it in 'a'..'f' })
        return LanzhouMahjongEndgameProgressCodec.decode(hex.hexToByteArray()).also { require(it.completed > 0) }
    }

    companion object {
        const val KIND = "LANZHOU_MAHJONG_ENDGAME"
        private val GAME_CODE = GameType.LANZHOU_MAHJONG.code.toString()
    }
}
