package com.masterofchessstrategy.games.tiger_goat.endgame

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
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatStorageEpochGate
import java.time.LocalDate

@Entity(tableName = "tiger_goat_endgame_progress")
internal data class TigerGoatEndgameProgressRow(@PrimaryKey val slot: Int, val payload: ByteArray)

@Dao
internal interface TigerGoatEndgameProgressDao {
    @Query("SELECT * FROM tiger_goat_endgame_progress ORDER BY slot")
    suspend fun listAll(): List<TigerGoatEndgameProgressRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(row: TigerGoatEndgameProgressRow)

    @Query("DELETE FROM tiger_goat_endgame_progress")
    suspend fun deleteAll()
}

internal fun createTigerGoatEndgameProgressTable(database: SupportSQLiteDatabase) {
    database.execSQL("CREATE TABLE IF NOT EXISTS `tiger_goat_endgame_progress` " +
        "(`slot` INTEGER NOT NULL, `payload` BLOB NOT NULL, PRIMARY KEY(`slot`))")
}

internal class RoomTigerGoatEndgameProgressRepository(
    private val database: MocsDatabase,
    private val legacy: TigerGoatEndgameLegacySource?,
) : TigerGoatEndgameProgressRepository {
    private val gate = TigerGoatStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()

    override suspend fun load() = gate.access(owner) {
        database.withTransaction { readOrImportTigerGoatEndgameProgress(database, legacy) ?: TigerGoatEndgameProgress() }
    }

    override suspend fun complete(puzzle: TigerGoatEndgamePuzzle) = update { it.complete(puzzle) }

    override suspend fun selectDaily(date: LocalDate) = update { it.selectDaily(date) }

    private suspend fun update(transform: (TigerGoatEndgameProgress) -> TigerGoatEndgameProgress) = gate.access(owner) {
        database.withTransaction {
            val current = readOrImportTigerGoatEndgameProgress(database, legacy) ?: TigerGoatEndgameProgress()
            val next = transform(current)
            if (next != current) database.tigerGoatEndgameProgressDao().save(next.toRow())
            next
        }
    }
}

private const val LEGACY_SCOPE = "tiger-goat-legacy-endgame-progress"

/** Used both by the page and by production export while holding the tiger gate and Room transaction. */
internal suspend fun readOrImportTigerGoatEndgameProgress(
    database: MocsDatabase,
    legacy: TigerGoatEndgameLegacySource?,
): TigerGoatEndgameProgress? {
    check(database.inTransaction())
    val rows = database.tigerGoatEndgameProgressDao().listAll()
    require(rows.size <= 1 && rows.all { it.slot == 0 }) { "虎羊棋残局进度存储位无效" }
    rows.singleOrNull()?.let { return TigerGoatEndgameProgressCodec.decode(it.payload) }
    if (legacy == null || database.isTigerGoatEndgameLegacySealed()) return null
    val adopted = legacy.readCommitted()?.takeIf { it.hasData }
    adopted?.let { database.tigerGoatEndgameProgressDao().save(it.toRow()) }
    database.sealTigerGoatEndgameLegacyForRestore()
    return adopted
}

/** Even an old backup with no tiger endgame record must fence off the former disk source. */
internal suspend fun MocsDatabase.sealTigerGoatEndgameLegacyForRestore() {
    check(inTransaction())
    localDataMigrationDao().insert(LocalDataMigrationEntity(LEGACY_SCOPE, 1))
    check(isTigerGoatEndgameLegacySealed())
}

private suspend fun MocsDatabase.isTigerGoatEndgameLegacySealed(): Boolean {
    val marker = localDataMigrationDao().find(LEGACY_SCOPE) ?: return false
    require(marker.handledVersion >= 1) { "虎羊棋残局进度迁移标记无效" }
    return true
}

internal fun TigerGoatEndgameProgress.toRow() = TigerGoatEndgameProgressRow(0, TigerGoatEndgameProgressCodec.encode(this))
