package com.masterofchessstrategy.games.lanzhou_fangqi.data

import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.BackupStorageTable
import com.masterofchessstrategy.data.GameBackupAdapter
import com.masterofchessstrategy.data.GameBackupDescriptor
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.PreparedGameBackup
import com.masterofchessstrategy.engine.GameType

/** A complete bounded collection; backup restores learning without issuing game rewards. */
internal class FangqiLearningBackupAdapter : GameBackupAdapter {
    override val descriptor = GameBackupDescriptor(KIND, 5, SLOT, 1, 31, MAX_RECORD_BYTES)

    override suspend fun read(database: MocsDatabase): List<GameBackupRecord> =
        read(database.fangqiLearningProgressDao())

    internal suspend fun read(dao: FangqiLearningProgressDao): List<GameBackupRecord> {
        val snapshot = FangqiLearningSnapshot(dao.readAll())
        return if (snapshot.rows.isEmpty()) emptyList() else listOf(encode(snapshot))
    }

    override fun validate(record: GameBackupRecord, containerVersion: Int) {
        require(containerVersion == 5) { "方棋学习备份需要容器版本5" }
        decode(record)
    }

    override fun prepareRestore(record: GameBackupRecord): PreparedLearningBackup =
        PreparedLearningBackup(decode(record))

    internal class PreparedLearningBackup internal constructor(snapshot: FangqiLearningSnapshot) : PreparedGameBackup {
        private val rows = snapshot.rows.toList()
        override val storageSlot = SLOT

        override suspend fun write(database: MocsDatabase) = write(database.fangqiLearningProgressDao())

        /** The repository owns clearing, gates and the single replacement transaction. */
        internal suspend fun write(dao: FangqiLearningProgressDao) {
            rows.forEach { dao.insert(it) }
        }
    }

    internal fun encode(snapshot: FangqiLearningSnapshot): GameBackupRecord {
        require(snapshot.rows.isNotEmpty()) { "空学习集合不应输出备份段" }
        val extended = snapshot.rows.any { it.contentKey !in FangqiLearningCatalog.legacyKeys }
        val fields = mutableListOf(GAME_CODE, if (extended) EXTENDED_FORMAT else LEGACY_FORMAT, snapshot.rows.size.toString())
        snapshot.rows.forEach { row ->
            val rowFields = listOf(row.contentKey, row.contentVersion.toString(), row.completedAtEpochMillis.toString())
            // Keep each progress row within one wire field when the catalog exceeds 32 fields.
            if (extended) fields.add(rowFields.joinToString(",")) else fields.addAll(rowFields)
        }
        return GameBackupRecord(KIND, fields).also { require(it.encodedSizeBytes <= MAX_RECORD_BYTES) }
    }

    internal fun decode(record: GameBackupRecord): FangqiLearningSnapshot {
        require(record.kind == KIND && record.encodedSizeBytes <= MAX_RECORD_BYTES && record.fields.size >= 4) {
            "方棋学习备份种类或大小无效"
        }
        val fields = record.fields
        require(fields[0] == GAME_CODE && fields[1] in listOf(LEGACY_FORMAT, EXTENDED_FORMAT)) { "方棋学习备份归属或版本无效" }
        val extended = fields[1] == EXTENDED_FORMAT
        val count = integer(fields[2], FangqiLearningCatalog.keys.size.toLong()).toInt()
        val rowFieldCount = if (extended) count else 3 * count
        require(count >= 1 && fields.size == 3 + rowFieldCount) { "方棋学习备份记录数量不符" }
        val rows = (0 until count).map { index ->
            val row = if (extended) fields[3 + index].split(',', limit = 4)
                else fields.subList(3 + 3 * index, 6 + 3 * index)
            require(row.size == 3) { "方棋学习备份记录字段不符" }
            FangqiLearningProgressEntity(row[0], integer(row[1], Int.MAX_VALUE.toLong()).toInt(),
                integer(row[2], Long.MAX_VALUE))
        }
        val snapshot = FangqiLearningSnapshot(rows)
        require(encode(snapshot).fields == fields) { "方棋学习备份必须使用规范版本并按内容键排序" }
        return snapshot
    }

    private fun integer(value: String, maximum: Long): Long {
        require(value.matches(Regex("0|[1-9][0-9]{0,18}"))) { "方棋学习备份数字非规范形式" }
        return requireNotNull(value.toLongOrNull()).also { require(it <= maximum) }
    }

    companion object {
        const val KIND = "FANGQI_LEARNING"
        private const val GAME_CODE = "4"
        private const val LEGACY_FORMAT = "1"
        private const val EXTENDED_FORMAT = "2"
        private const val MAX_RECORD_BYTES = 4096
        val SLOT = BackupStorageSlot(BackupStorageTable.FANGQI_LEARNING, GameType.LANZHOU_SQUARE_CHESS)
    }
}
