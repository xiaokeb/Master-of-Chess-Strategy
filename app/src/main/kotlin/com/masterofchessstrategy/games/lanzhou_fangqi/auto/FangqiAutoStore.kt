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
import com.masterofchessstrategy.data.GameRecord
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.toGameRecordEntity
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.NativeLanzhouFangqiSession
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningSnapshot
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiSessionAdmission
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiStorageEpochGate
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiRankedHistory
import com.masterofchessstrategy.games.lanzhou_fangqi.NativeFangqiRankedReplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    @ColumnInfo(defaultValue = "0") val seriesLimit: Int = 0,
    @ColumnInfo(defaultValue = "1") val seriesRound: Int = 1,
) {
    internal val opening get() = FangqiAutoOpening.fromCode(openingCode)
    internal val canContinueSeries get() = !paused && seriesRound < seriesLimit

    internal fun validate() {
        require(slot == 0 && sessionId.isNotBlank() && sessionId.length <= 64 &&
            revision in 1 until Long.MAX_VALUE && speedPermille in 500..4_000)
        require(FangqiSessionAdmission.inspectHistory(engineState) == actionCount)
        require(actionCount >= opening.actionCount)
        require(seriesLimit == 0 && seriesRound == 1 || seriesLimit in 2..20 && seriesRound in 1..seriesLimit)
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

internal fun migrateFangqiAutoSeries(database: SupportSQLiteDatabase) {
    database.execSQL("ALTER TABLE fangqi_auto_active ADD COLUMN seriesLimit INTEGER NOT NULL DEFAULT 0")
    database.execSQL("ALTER TABLE fangqi_auto_active ADD COLUMN seriesRound INTEGER NOT NULL DEFAULT 1")
}

internal class FangqiAutoStore(private val database: MocsDatabase) {
    private val dao get() = database.fangqiAutoDao()
    private val gate = FangqiStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()
    val epoch get() = gate.epoch
    val ownerEpoch get() = owner.epoch

    suspend fun load(): FangqiAutoEntity? = gate.access(owner) { dao.active()?.also { it.validate() } }

    suspend fun create(initial: FangqiAutoEntity): FangqiAutoEntity = gate.access(owner) {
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
        replaceActive(expected, next)
    }

    suspend fun startNext(expected: FangqiAutoEntity, next: FangqiAutoEntity) = gate.access(owner) {
        next.validate()
        require(expected.canContinueSeries && next.openingCode == expected.openingCode &&
            next.seriesLimit == expected.seriesLimit && next.seriesRound == expected.seriesRound + 1 &&
            next.speedPermille == expected.speedPermille && !next.paused && next.revision == 1L &&
            next.actionCount == next.opening.actionCount)
        NativeLanzhouFangqiSession().use {
            next.opening.applyTo(it)
            require(it.serialize().contentEquals(next.engineState))
            require(it.restore(expected.engineState) && it.snapshot().result != GameResult.ONGOING)
        }
        replaceActive(expected, next)
    }

    private suspend fun replaceActive(expected: FangqiAutoEntity, next: FangqiAutoEntity) {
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
        require(row.revision == 1L && row.actionCount == row.opening.actionCount && row.paused && row.seriesRound == 1)
        row.opening.requirePrefix(row)
    }

    suspend fun save(expected: FangqiAutoEntity, next: FangqiAutoEntity) = gate.access(owner) {
        next.validate()
        require(next.sessionId == expected.sessionId && next.revision == expected.revision + 1 &&
            next.openingCode == expected.openingCode)
        require(
            next.actionCount == expected.actionCount && next.engineState.contentEquals(expected.engineState) ||
                next.actionCount == expected.actionCount + 1 && next.paused == expected.paused &&
                next.speedPermille == expected.speedPermille && next.seriesLimit == expected.seriesLimit &&
                next.seriesRound == expected.seriesRound,
        )
        database.withTransaction {
            val actual = checkNotNull(dao.active())
            if (!same(actual, next)) {
                check(same(actual, expected) && dao.update(next) == 1) { "方棋演局已在别处更新" }
            }
        }
    }

    suspend fun saveHighlight(expected: FangqiAutoEntity) = gate.access(owner) {
        val terminal = withContext(Dispatchers.Default) {
            expected.validate()
            expected.opening.requirePrefix(expected)
            NativeFangqiRankedReplay().replay(FangqiRankedHistory(expected.engineState))
        }
        check(terminal.result != GameResult.ONGOING && terminal.pendingCaptures == 0)
        val record = GameRecord(
            expected.sessionId, GameType.LANZHOU_SQUARE_CHESS, StoredGameMode.AI_AUTO_PLAY,
            Difficulty.EASY, terminal.result, terminal.canonicalHistory.bytes, expected.actionCount,
            isFavorite = true, completedAtEpochMillis = System.currentTimeMillis(), engineFormatVersion = 1,
        ).toGameRecordEntity()
        database.withTransaction {
            check(same(checkNotNull(dao.active()), expected)) { "方棋演局已在别处更新" }
            val records = database.gameRecordDao()
            val prior = records.find(record.recordId)
            if (prior == null) {
                check(records.insert(record) != -1L)
            } else {
                check(prior.modeCode == record.modeCode && prior.gameTypeCode == record.gameTypeCode &&
                    prior.moveCount == record.moveCount && prior.resultCode == record.resultCode &&
                    prior.engineState.contentEquals(record.engineState))
                check(records.setFavorite(record.recordId, true) == 1)
            }
        }
    }

    private fun same(a: FangqiAutoEntity, b: FangqiAutoEntity): Boolean =
        a.slot == b.slot && a.sessionId == b.sessionId && a.revision == b.revision &&
            a.actionCount == b.actionCount && a.engineState.contentEquals(b.engineState) &&
            a.paused == b.paused && a.speedPermille == b.speedPermille && a.openingCode == b.openingCode &&
            a.seriesLimit == b.seriesLimit && a.seriesRound == b.seriesRound
}
