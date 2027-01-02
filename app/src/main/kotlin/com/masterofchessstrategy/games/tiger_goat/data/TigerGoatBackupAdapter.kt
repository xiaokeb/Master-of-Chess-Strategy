package com.masterofchessstrategy.games.tiger_goat.data

import com.masterofchessstrategy.data.ActiveGameDao
import com.masterofchessstrategy.data.ActiveGameEntity
import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.BackupStorageTable
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.GameRecordEntity
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.data.validateTigerGoatActiveArchive
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalCheckpoint
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalConfig
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatTier
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatBackupWire.decodeHex
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatBackupWire.toHex

/** Keeps the existing MOCT wire envelope independent of Xiangqi and other game adapters. */
internal class TigerGoatBackupAdapter(
    private val nativeAdmission: (TigerGoatActiveArchive) -> Boolean = ::validateTigerGoatActiveArchive,
) : GameBackupAdapter {
    override val descriptor = GameBackupDescriptor(
        kind = KIND,
        minimumContainerVersion = 5,
        storageSlot = SLOT,
        maximumRecords = 1,
        canonicalOrder = 0,
        maximumRecordBytes = MAX_CANONICAL_RECORD_BYTES,
    )

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> = read(database.activeGameDao())

    /** The repository, not this adapter, supplies the complete snapshot transaction. */
    internal suspend fun read(dao: ActiveGameDao): List<GameBackupRecord> =
        dao.find(GameType.TIGER_AND_GOAT.code)?.let { listOf(encodeRow(it)) } ?: emptyList()

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5) { "Tiger-goat backups require container v5" }
        decodeRow(record)
    }

    override fun normalize(record: GameBackupRecord, containerVersion: Int): GameBackupRecord {
        require(containerVersion == 5) { "Tiger-goat backups require container v5" }
        // Legacy numeric spellings and uppercase hex are accepted before canonical byte limits.
        return encodeRow(decodeRow(record))
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedTigerGoatBackup {
        val row = decodeRow(record)
        if (row.modeCode == StoredGameMode.AI_AUTO_PLAY.code) {
            TigerGoatAutoCheckpoint.from(row).validateHistory()
        } else if (row.modeCode == StoredGameMode.HUMAN_VS_AI.code) {
            tigerGoatFormalOutcome(TigerGoatFormalActiveRow.archive(TigerGoatFormalActiveRow.from(row)))
        } else {
            val archive = TigerGoatActiveArchive.fromEntity(row)
            require(nativeAdmission(archive)) { "Native rejected the tiger-goat history" }
        }
        return PreparedTigerGoatBackup(row)
    }

    internal class PreparedTigerGoatBackup(private val row: ActiveGameEntity) : PreparedGameBackup {
        override val storageSlot = SLOT
        val sessionId: String get() = row.sessionId

        /** An active row and an archived row with this ID must describe the same terminal. */
        fun matchesCompleted(record: GameRecordEntity): Boolean =
            row.sessionId == record.recordId && row.modeCode == record.modeCode &&
                row.difficultyCode == record.difficultyCode && row.playerIndex == record.playerIndex &&
                row.updatedAtEpochMillis == record.completedAtEpochMillis &&
                row.engineFormatVersion == record.engineFormatVersion &&
                row.acceptedMoveCount == record.moveCount && row.engineState.contentEquals(record.engineState)

        override suspend fun write(database: MocsDatabase) = write(database.activeGameDao())

        /** No clear or nested transaction: the public restore owns atomic replacement. */
        internal suspend fun write(dao: ActiveGameDao) {
            dao.upsert(row.copy(engineState = row.engineState.copyOf()))
        }
    }

    private fun decodeRow(record: GameBackupRecord): ActiveGameEntity {
        val fields = record.fields
        val format = fields.getOrNull(1)?.toIntOrNull()
        val expectedSize = when (format) {
            FORMAL_FORMAT -> 9
            RANKED_FORMAT -> 12
            AUTO_FORMAT -> 10
            AUTO_OPENING_FORMAT -> 11
            AUTO_SERIES_FORMAT -> 13
            else -> return decodeRecord(record).toEntity()
        }
        require(fields.size == expectedSize)
        val localFields = fields.take(7).toMutableList().also { it[1] = TigerGoatActiveArchive.FORMAT_VERSION.toString() }
        val archive = decodeRecord(GameBackupRecord(record.kind, localFields))
        if (format != FORMAL_FORMAT && format != RANKED_FORMAT) {
            require(fields[8] == "0" || fields[8] == "1")
            val opening = if (format == AUTO_OPENING_FORMAT || format == AUTO_SERIES_FORMAT) {
                TigerGoatAutoOpening.fromCode(fields[10].toInt())
            } else TigerGoatAutoOpening.STANDARD
            if (format == AUTO_OPENING_FORMAT) require(opening != TigerGoatAutoOpening.STANDARD)
            val roundLimit = if (format == AUTO_SERIES_FORMAT) fields[11].toInt() else 0
            val completed = if (format == AUTO_SERIES_FORMAT) fields[12].toInt() else 0
            if (format == AUTO_SERIES_FORMAT) require(roundLimit != 0 || completed != 0)
            return TigerGoatAutoCheckpoint(archive, fields[7].toLong(), fields[8] == "1", fields[9].toInt(),
                opening, roundLimit, completed).toEntity()
        }
        val tier = if (format == RANKED_FORMAT) TigerGoatTier.forCode(fields[9].toInt()).also {
            require(it != TigerGoatTier.EASY)
        } else TigerGoatTier.EASY
        val config = TigerGoatFormalConfig(fields[8].toInt(), tier.difficulty)
        return TigerGoatFormalActiveRow.to(TigerGoatFormalCheckpoint(archive.sessionId, fields[7].toLong(), config,
            archive.actionCount, archive.updatedAtEpochMillis, archive.engineState,
            undoUsed = fields.getOrNull(10)?.toInt() ?: 0, hintUsed = fields.getOrNull(11)?.toInt() ?: 0))
    }

    private fun encodeRow(row: ActiveGameEntity): GameBackupRecord {
        if (row.modeCode == StoredGameMode.AI_AUTO_PLAY.code) {
            val checkpoint = TigerGoatAutoCheckpoint.from(row)
            val fields = encodeArchive(checkpoint.archive).fields.toMutableList()
            val specified = checkpoint.opening != TigerGoatAutoOpening.STANDARD
            val series = checkpoint.roundLimit != 0 || checkpoint.completedRounds != 0
            fields[1] = when {
                series -> AUTO_SERIES_FORMAT
                specified -> AUTO_OPENING_FORMAT
                else -> AUTO_FORMAT
            }.toString()
            fields += checkpoint.revision.toString()
            fields += if (checkpoint.paused) "1" else "0"
            fields += checkpoint.speed.toString()
            if (specified || series) fields += checkpoint.opening.code.toString()
            if (series) {
                fields += checkpoint.roundLimit.toString()
                fields += checkpoint.completedRounds.toString()
            }
            return GameBackupRecord(KIND, fields).also { require(it.encodedSizeBytes <= MAX_CANONICAL_RECORD_BYTES) }
        }
        if (row.modeCode != StoredGameMode.HUMAN_VS_AI.code) return encodeArchive(TigerGoatActiveArchive.fromEntity(row))
        val checkpoint = TigerGoatFormalActiveRow.from(row)
        val fields = encodeArchive(TigerGoatFormalActiveRow.archive(checkpoint)).fields.toMutableList()
        fields[1] = FORMAL_FORMAT.toString()
        fields += checkpoint.revision.toString()
        fields += checkpoint.config.humanSide.toString()
        if (checkpoint.config.tier != TigerGoatTier.EASY) {
            fields[1] = RANKED_FORMAT.toString()
            fields += checkpoint.config.difficulty.code.toString()
            fields += checkpoint.undoUsed.toString()
            fields += checkpoint.hintUsed.toString()
        }
        return GameBackupRecord(KIND, fields).also { require(it.encodedSizeBytes <= MAX_CANONICAL_RECORD_BYTES) }
    }

    /** Envelope conversion only; callers must separately finish actual Native admission. */
    internal fun decodeRecord(record: GameBackupRecord): TigerGoatActiveArchive {
        require(record.kind == KIND && record.fields.size == 7) { "Invalid tiger-goat record shape" }
        val fields = record.fields
        require(fields[0].toIntOrNull() == GameType.TIGER_AND_GOAT.code)
        require(fields[1].toIntOrNull() == TigerGoatActiveArchive.FORMAT_VERSION)
        val nativeVersion = fields[2].toIntOrNull()?.also { require(it in 1..2) }
            ?: throw IllegalArgumentException("Invalid tiger-goat native version")
        val id = if (fields[3] == "-") "" else decodeHex(fields[3], MAX_ID_BYTES).toString(Charsets.UTF_8).also {
            require(it.toByteArray(Charsets.UTF_8).toHex() == fields[3].lowercase()) { "Invalid session ID UTF-8" }
        }
        val actions = fields[4].toIntOrNull()?.also { require(it in 0..65_535) }
            ?: throw IllegalArgumentException("Invalid tiger-goat action count")
        val updated = fields[5].toLongOrNull()?.also { require(it >= 0) }
            ?: throw IllegalArgumentException("Invalid tiger-goat timestamp")
        return TigerGoatActiveArchive(id, decodeHex(fields[6], TigerGoatActiveArchive.MAX_STATE_BYTES), actions, updated)
            .also { require(it.engineFormatVersion == nativeVersion) }
    }

    /** Canonical fields belong to this game module, including migrated backup fixtures. */
    internal fun encodeArchive(archive: TigerGoatActiveArchive) = GameBackupRecord(KIND, listOf(
        GameType.TIGER_AND_GOAT.code.toString(),
        TigerGoatActiveArchive.FORMAT_VERSION.toString(),
        archive.engineFormatVersion.toString(),
        archive.sessionId.toByteArray(Charsets.UTF_8).toHex(),
        archive.actionCount.toString(),
        archive.updatedAtEpochMillis.toString(),
        archive.engineState.toHex(),
    )).also { require(it.encodedSizeBytes <= MAX_CANONICAL_RECORD_BYTES) }

    private companion object {
        const val KIND = "TIGER_GOAT_ACTIVE"
        const val FORMAL_FORMAT = 2
        const val AUTO_FORMAT = 3
        const val AUTO_OPENING_FORMAT = 4
        const val AUTO_SERIES_FORMAT = 5
        const val RANKED_FORMAT = 6
        const val MAX_ID_BYTES = 256 // Existing wire limit; Archive also requires <= 64 UTF-16 units.
        // Includes the optional opening code, series limit and completed count.
        const val MAX_CANONICAL_RECORD_BYTES = 17 + 13 + 3 + MAX_ID_BYTES * 2 + 5 + 19 + 19 + 1 + 4 + 1 + 2 + 2 +
            TigerGoatActiveArchive.MAX_STATE_BYTES * 2
        val SLOT = BackupStorageSlot(BackupStorageTable.ACTIVE_GAME, GameType.TIGER_AND_GOAT)
    }
}

internal object TigerGoatBackupWire {
    private const val HEX = "0123456789abcdef"

    fun decodeHex(value: String, maximumBytes: Int): ByteArray {
        require(value.length % 2 == 0 && value.length / 2 in 1..maximumBytes)
        return ByteArray(value.length / 2) { index ->
            val high = value[index * 2].digitToIntOrNull(16)
                ?: throw IllegalArgumentException("Invalid hex")
            val low = value[index * 2 + 1].digitToIntOrNull(16)
                ?: throw IllegalArgumentException("Invalid hex")
            ((high shl 4) or low).toByte()
        }
    }

    fun ByteArray.toHex(): String = buildString(size * 2) {
        for (byte in this@toHex) {
            append(HEX[(byte.toInt() ushr 4) and 15])
            append(HEX[byte.toInt() and 15])
        }
    }
}
