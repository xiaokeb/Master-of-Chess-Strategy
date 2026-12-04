package com.masterofchessstrategy.games.lanzhou_fangqi.auto

import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningSnapshot
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiSessionAdmission
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiStorageEpochGate

/** Keeps automatic play independent from the local and ranked active-game slot. */
@Entity(tableName = "fangqi_auto_active")
data class FangqiAutoEntity(
    @PrimaryKey val slot: Int,
    val sessionId: String,
    val revision: Long,
    val actionCount: Int,
    val engineState: ByteArray,
    val paused: Boolean,
    val speedPermille: Int,
    @ColumnInfo(defaultValue = "0") val openingCode: Int = 0,
) {
    internal val opening get() = FangqiAutoOpening.fromCode(openingCode)

    internal fun validate() {
        require(slot == 0 && sessionId.isNotBlank() && sessionId.length <= 64 &&
            revision in 1 until Long.MAX_VALUE && speedPermille in 500..4_000)
        require(FangqiSessionAdmission.inspectHistory(engineState) == actionCount)
        require(actionCount >= opening.actionCount)
    }
}

@Dao
interface FangqiAutoDao {
    @Query("SELECT * FROM fangqi_auto_active WHERE slot = 0")
    suspend fun active(): FangqiAutoEntity?

    @Insert
    suspend fun insert(row: FangqiAutoEntity)

    @Update
    suspend fun update(row: FangqiAutoEntity): Int

    @Query("DELETE FROM fangqi_auto_active")
    suspend fun clear()
}

internal fun createFangqiAutoTable(database: SupportSQLiteDatabase) {
    database.execSQL(
        """
        CREATE TABLE IF NOT EXISTS fangqi_auto_active (
            slot INTEGER NOT NULL PRIMARY KEY,
            sessionId TEXT NOT NULL,
            revision INTEGER NOT NULL,
            actionCount INTEGER NOT NULL,
            engineState BLOB NOT NULL,
            paused INTEGER NOT NULL,
            speedPermille INTEGER NOT NULL
        )
        """.trimIndent(),
    )
}

/** The v28 table is also installed when older databases pass through 27→28. */
internal fun migrateFangqiAutoOpening(database: SupportSQLiteDatabase) {
    database.execSQL("ALTER TABLE fangqi_auto_active ADD COLUMN openingCode INTEGER NOT NULL DEFAULT 0")
}

internal class FangqiAutoStore(private val database: MocsDatabase) {
    private val dao get() = database.fangqiAutoDao()
    private val gate = FangqiStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()
    val epoch get() = gate.epoch
    val ownerEpoch get() = owner.epoch

    suspend fun load(): FangqiAutoEntity? = gate.access(owner) { dao.active()?.also { it.validate() } }

    suspend fun create(initial: FangqiAutoEntity): FangqiAutoEntity = gate.access(owner) {
        initial.validate()
        requireInitial(initial)
        database.withTransaction {
            dao.active()?.also { it.validate() } ?: initial.also {
                check(FangqiLearningSnapshot(database.fangqiLearningProgressDao().readAll()).tutorialComplete) {
                    "完成方棋教程后才能开始自动演局"
                }
                dao.insert(initial)
            }
        }
    }

    suspend fun replaceOpening(expected: FangqiAutoEntity, next: FangqiAutoEntity) = gate.access(owner) {
        requireInitial(next)
        require(next.sessionId != expected.sessionId)
        database.withTransaction {
            val actual = checkNotNull(dao.active())
            if (!same(actual, next)) {
                check(same(actual, expected) && dao.update(next) == 1) { "方棋演局已在别处更新" }
            }
        }
    }

    private fun requireInitial(row: FangqiAutoEntity) {
        row.validate()
        require(row.revision == 1L && row.actionCount == row.opening.actionCount && row.paused)
        row.opening.requirePrefix(row)
    }

    suspend fun save(expected: FangqiAutoEntity, next: FangqiAutoEntity) = gate.access(owner) {
        next.validate()
        require(next.sessionId == expected.sessionId && next.revision == expected.revision + 1 &&
            next.openingCode == expected.openingCode)
        require(
            next.actionCount == expected.actionCount && next.engineState.contentEquals(expected.engineState) ||
                next.actionCount == expected.actionCount + 1 && next.paused == expected.paused &&
                next.speedPermille == expected.speedPermille,
        )
        database.withTransaction {
            val actual = checkNotNull(dao.active())
            if (!same(actual, next)) {
                check(same(actual, expected) && dao.update(next) == 1) { "方棋演局已在别处更新" }
            }
        }
    }

    private fun same(a: FangqiAutoEntity, b: FangqiAutoEntity): Boolean =
        a.slot == b.slot && a.sessionId == b.sessionId && a.revision == b.revision &&
            a.actionCount == b.actionCount && a.engineState.contentEquals(b.engineState) &&
            a.paused == b.paused && a.speedPermille == b.speedPermille && a.openingCode == b.openingCode
}
