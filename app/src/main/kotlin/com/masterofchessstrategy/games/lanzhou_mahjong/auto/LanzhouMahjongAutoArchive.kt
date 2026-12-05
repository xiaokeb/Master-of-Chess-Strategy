package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongNativeHistory
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongStorageEpochGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Entity(tableName = "lanzhou_mahjong_auto_archive")
data class LanzhouMahjongAutoArchiveRow(
    @PrimaryKey val sessionId: String,
    val difficultyCode: Int,
    val savedAtEpochMillis: Long,
    val history: ByteArray,
)

@Dao
interface LanzhouMahjongAutoArchiveDao {
    @Query("SELECT * FROM lanzhou_mahjong_auto_archive WHERE sessionId = :id")
    suspend fun find(id: String): LanzhouMahjongAutoArchiveRow?

    @Insert
    suspend fun insert(row: LanzhouMahjongAutoArchiveRow)

    @Query("SELECT * FROM lanzhou_mahjong_auto_archive ORDER BY savedAtEpochMillis DESC, sessionId LIMIT :limit OFFSET :offset")
    suspend fun page(limit: Int, offset: Int): List<LanzhouMahjongAutoArchiveRow>

    @Query("DELETE FROM lanzhou_mahjong_auto_archive WHERE sessionId = :id")
    suspend fun delete(id: String): Int

    @Query("DELETE FROM lanzhou_mahjong_auto_archive")
    suspend fun deleteAll()
}

internal fun createLanzhouMahjongAutoArchiveTable(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS lanzhou_mahjong_auto_archive (" +
            "sessionId TEXT NOT NULL PRIMARY KEY, difficultyCode INTEGER NOT NULL, " +
            "savedAtEpochMillis INTEGER NOT NULL, history BLOB NOT NULL)",
    )
}

internal class LanzhouMahjongAutoArchive(
    private val database: RoomDatabase,
    private val active: LanzhouMahjongAutoDao,
    private val archives: LanzhouMahjongAutoArchiveDao,
) {
    private val gate = LanzhouMahjongStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()

    /** Only the current committed terminal can be collected, and repeating the request keeps its first timestamp. */
    suspend fun save(checkpoint: LanzhouMahjongAutoCheckpoint, savedAt: Long) {
        require(savedAt >= 0)
        val observed = LanzhouMahjongAutoRow.from(checkpoint)
        observed.checkpoint()
        withContext(Dispatchers.Default) { validateLanzhouMahjongAutoTerminal(observed.history) }
        gate.access(owner) {
            database.withTransaction {
                check(active.find()?.matches(observed) == true) { "演局已变更，请重新打开终盘" }
                val existing = archives.find(observed.sessionId)
                if (existing == null) {
                    archives.insert(LanzhouMahjongAutoArchiveRow(
                        observed.sessionId, observed.difficultyCode, savedAt, observed.history,
                    ))
                } else {
                    check(existing.difficultyCode == observed.difficultyCode &&
                        existing.history.contentEquals(observed.history)) { "演局收藏与原棋谱不一致" }
                }
            }
        }
    }

    suspend fun page(index: Int): List<LanzhouMahjongAutoArchiveRow> = gate.access(owner) {
        require(index in 0..Int.MAX_VALUE / PAGE_SIZE)
        archives.page(PAGE_SIZE, index * PAGE_SIZE)
    }

    suspend fun load(id: String): LanzhouMahjongAutoArchiveRow? = gate.access(owner) { archives.find(id) }

    suspend fun delete(id: String): Boolean = gate.access(owner) { archives.delete(id) == 1 }

    companion object { const val PAGE_SIZE = 20 }
}

internal fun validateLanzhouMahjongAutoTerminal(history: ByteArray) {
    requireNotNull(LanzhouMahjongNativeHistory.actionCount(history))
    LanzhouMahjongAutoEngine.create().use {
        val phase = it.project(history).phase
        require(phase == LanzhouMahjongPhase.WON || phase == LanzhouMahjongPhase.EXHAUSTIVE_DRAW) {
            "只有终盘可以收藏"
        }
    }
}
