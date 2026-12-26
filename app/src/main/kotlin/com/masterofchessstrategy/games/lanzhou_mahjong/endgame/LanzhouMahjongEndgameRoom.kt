package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.masterofchessstrategy.data.LocalDataMigrationEntity
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongStorageEpochGate
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Entity(tableName = "lanzhou_mahjong_endgame_progress")
internal data class LanzhouMahjongEndgameProgressRow(@PrimaryKey val slot: Int, val payload: ByteArray)

@Dao
internal interface LanzhouMahjongEndgameProgressDao {
    @Query("SELECT * FROM lanzhou_mahjong_endgame_progress ORDER BY slot LIMIT 2")
    suspend fun readBoundedRows(): List<LanzhouMahjongEndgameProgressRow>

    @Query("SELECT * FROM lanzhou_mahjong_endgame_progress ORDER BY slot LIMIT 2")
    fun observeBoundedRows(): Flow<List<LanzhouMahjongEndgameProgressRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(row: LanzhouMahjongEndgameProgressRow)

    @Query("DELETE FROM lanzhou_mahjong_endgame_progress")
    suspend fun deleteAll()
}

internal fun createLanzhouMahjongEndgameProgressTable(database: SupportSQLiteDatabase) {
    database.execSQL("CREATE TABLE IF NOT EXISTS `lanzhou_mahjong_endgame_progress` " +
        "(`slot` INTEGER NOT NULL, `payload` BLOB NOT NULL, PRIMARY KEY(`slot`))")
}

internal class RoomLanzhouMahjongEndgameProgressRepository(
    private val database: MocsDatabase,
    private val dao: LanzhouMahjongEndgameProgressDao,
    private val legacy: LanzhouMahjongEndgameLegacySource?,
) : LanzhouMahjongEndgameProgressRepository {
    private val gate = LanzhouMahjongStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()
    val epoch get() = gate.epoch
    val ownerEpoch get() = owner.epoch

    override suspend fun load() = gate.access(owner) {
        database.withTransaction { readOrImportLanzhouMahjongEndgameProgress(database, dao, legacy) ?: LanzhouMahjongEndgameProgress() }
    }

    override suspend fun complete(puzzle: LanzhouMahjongEndgame) = update { it.complete(puzzle) }

    override suspend fun selectDaily(date: LocalDate) = update { it.selectDaily(date) }

    private suspend fun update(transform: (LanzhouMahjongEndgameProgress) -> LanzhouMahjongEndgameProgress) = gate.access(owner) {
        database.withTransaction {
            val current = readOrImportLanzhouMahjongEndgameProgress(database, dao, legacy) ?: LanzhouMahjongEndgameProgress()
            val next = transform(current)
            if (next != current) dao.saveVerified(next)
            next
        }
    }
}

internal const val LANZHOU_MAHJONG_ENDGAME_LEGACY_SCOPE = "lanzhou-mahjong-legacy-endgame-progress"

/** The caller holds the Lanzhou Mahjong gate and a Room transaction, including during full export. */
internal suspend fun readOrImportLanzhouMahjongEndgameProgress(
    database: MocsDatabase,
    dao: LanzhouMahjongEndgameProgressDao,
    legacy: LanzhouMahjongEndgameLegacySource?,
): LanzhouMahjongEndgameProgress? {
    check(database.inTransaction())
    dao.readStored()?.let { return it }
    if (legacy == null || database.lanzhouMahjongEndgameLegacySealed()) return null
    val adopted = legacy.readCommitted()?.takeIf { it.completed > 0 }
    adopted?.let { dao.saveVerified(it) }
    database.sealLanzhouMahjongEndgameLegacyForRestore()
    return adopted
}

/** Fence the old source even when the new snapshot has no endgame extension. */
internal suspend fun MocsDatabase.sealLanzhouMahjongEndgameLegacyForRestore() {
    check(inTransaction())
    localDataMigrationDao().insert(LocalDataMigrationEntity(LANZHOU_MAHJONG_ENDGAME_LEGACY_SCOPE, 1))
    check(lanzhouMahjongEndgameLegacySealed())
}

private suspend fun MocsDatabase.lanzhouMahjongEndgameLegacySealed(): Boolean {
    val marker = localDataMigrationDao().find(LANZHOU_MAHJONG_ENDGAME_LEGACY_SCOPE) ?: return false
    require(marker.handledVersion >= 1) { "兰州麻将残局进度迁移标记无效" }
    return true
}

internal suspend fun LanzhouMahjongEndgameProgressDao.saveVerified(progress: LanzhouMahjongEndgameProgress) {
    require(progress.hasData)
    save(LanzhouMahjongEndgameProgressRow(0, LanzhouMahjongEndgameProgressCodec.encode(progress)))
    if (readStored() != progress) throw IOException("兰州麻将残局进度写入校验失败")
}

internal fun observeLanzhouMahjongEndgameRewards(database: MocsDatabase): Flow<EndgameRewardTotals> =
    database.lanzhouMahjongEndgameProgressDao().observeBoundedRows().map { rows ->
        try {
            decodeStoredProgress(rows)?.rewards ?: EndgameRewardTotals()
        } catch (_: IOException) {
            EndgameRewardTotals()
        }
    }.distinctUntilChanged()

private suspend fun LanzhouMahjongEndgameProgressDao.readStored() = decodeStoredProgress(readBoundedRows())

private fun decodeStoredProgress(rows: List<LanzhouMahjongEndgameProgressRow>): LanzhouMahjongEndgameProgress? {
    if (rows.size > 1 || rows.any { it.slot != 0 }) throw IOException("兰州麻将残局进度存储位无效")
    return rows.singleOrNull()?.let { row ->
        LanzhouMahjongEndgameProgressCodec.decode(row.payload).also {
            if (!it.hasData) throw IOException("兰州麻将残局进度为空")
        }
    }
}
