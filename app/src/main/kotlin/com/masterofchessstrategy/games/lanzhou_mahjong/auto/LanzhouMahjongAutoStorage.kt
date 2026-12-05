package com.masterofchessstrategy.games.lanzhou_mahjong.auto

import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongNativeHistory
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongStorageEpochGate

@Entity(tableName = "lanzhou_mahjong_auto")
data class LanzhouMahjongAutoRow(
    @PrimaryKey val slot: Int,
    val sessionId: String,
    val difficultyCode: Int,
    val choiceSeed: Long,
    val revision: Long,
    val paused: Boolean,
    val speedPermille: Int,
    val history: ByteArray,
    @ColumnInfo(defaultValue = "0") val seriesLimit: Int = 0,
    @ColumnInfo(defaultValue = "1") val seriesRound: Int = 1,
) {
    internal fun checkpoint(): LanzhouMahjongAutoCheckpoint {
        require(slot == 0 && sessionId.matches(Regex("[A-Za-z0-9_-]{1,64}")))
        requireNotNull(LanzhouMahjongNativeHistory.actionCount(history))
        return LanzhouMahjongAutoCheckpoint(sessionId, Difficulty.entries.single { it.code == difficultyCode },
            choiceSeed, revision, LanzhouMahjongAutoControls(paused, speedPermille, seriesLimit, seriesRound), history)
    }

    fun matches(other: LanzhouMahjongAutoRow): Boolean =
        copy(history = other.history) == other && history.contentEquals(other.history)

    companion object {
        internal fun from(checkpoint: LanzhouMahjongAutoCheckpoint) = LanzhouMahjongAutoRow(
            0, checkpoint.id, checkpoint.difficulty.code, checkpoint.choiceSeed, checkpoint.revision,
            checkpoint.controls.paused, checkpoint.controls.speedPermille, checkpoint.history(),
            checkpoint.controls.seriesLimit, checkpoint.controls.seriesRound,
        )
    }
}

@Dao
interface LanzhouMahjongAutoDao {
    @Query("SELECT * FROM lanzhou_mahjong_auto WHERE slot = 0") suspend fun find(): LanzhouMahjongAutoRow?
    @Insert suspend fun insert(row: LanzhouMahjongAutoRow)
    @Upsert suspend fun upsert(row: LanzhouMahjongAutoRow)
    @Query("DELETE FROM lanzhou_mahjong_auto") suspend fun deleteAll()

    companion object {
        const val CREATE_SQL = "CREATE TABLE IF NOT EXISTS lanzhou_mahjong_auto (slot INTEGER NOT NULL, " +
            "sessionId TEXT NOT NULL, difficultyCode INTEGER NOT NULL, choiceSeed INTEGER NOT NULL, revision INTEGER NOT NULL, " +
            "paused INTEGER NOT NULL, speedPermille INTEGER NOT NULL, history BLOB NOT NULL, PRIMARY KEY(slot))"
    }
}

internal class RoomLanzhouMahjongAutoStore(
    private val database: RoomDatabase,
    private val dao: LanzhouMahjongAutoDao,
) {
    private val gate = LanzhouMahjongStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()
    val epoch = gate.epoch
    val ownerEpoch = owner.epoch

    suspend fun loadOrCreate(create: () -> LanzhouMahjongAutoCheckpoint): LanzhouMahjongAutoCheckpoint = gate.access(owner) {
        database.withTransaction {
            dao.find()?.checkpoint() ?: create().also { checkpoint ->
                val row = LanzhouMahjongAutoRow.from(checkpoint)
                row.checkpoint()
                dao.insert(row)
            }
        }
    }

    suspend fun save(expected: LanzhouMahjongAutoCheckpoint, next: LanzhouMahjongAutoCheckpoint): Boolean = gate.access(owner) {
        val before = LanzhouMahjongAutoRow.from(expected)
        val after = LanzhouMahjongAutoRow.from(next)
        require(next.id == expected.id && next.difficulty == expected.difficulty && next.revision == expected.revision + 1)
        val count = checkNotNull(LanzhouMahjongNativeHistory.actionCount(before.history))
        if (before.history.contentEquals(after.history)) {
            require(before.choiceSeed == after.choiceSeed && expected.controls != next.controls)
        } else {
            val nextSeed = (before.choiceSeed + 1) and Long.MAX_VALUE
            require(after.choiceSeed == nextSeed && expected.controls == next.controls)
            require(LanzhouMahjongNativeHistory.actionCount(after.history) == count + 1 &&
                LanzhouMahjongNativeHistory.prefix(after.history, count)?.contentEquals(before.history) == true)
        }
        replace(before, after)
    }

    suspend fun startNext(expected: LanzhouMahjongAutoCheckpoint, next: LanzhouMahjongAutoCheckpoint): Boolean {
        val before = LanzhouMahjongAutoRow.from(expected)
        val after = LanzhouMahjongAutoRow.from(next)
        require(next.id != expected.id && next.revision == 0L)
        require(next.controls == expected.controls.forNextRound())
        require(LanzhouMahjongNativeHistory.actionCount(after.history) == 0)
        val finish = LanzhouMahjongAutoEngine.create().use { it.project(before.history) }
        require(finish.phase == LanzhouMahjongPhase.WON || finish.phase == LanzhouMahjongPhase.EXHAUSTIVE_DRAW)
        require(after.history[5].toInt() == finish.outcome.nextDealer)
        return gate.access(owner) { replace(before, after) }
    }

    private suspend fun replace(before: LanzhouMahjongAutoRow, after: LanzhouMahjongAutoRow): Boolean =
        database.withTransaction {
            val current = dao.find() ?: return@withTransaction false
            if (current.matches(after)) return@withTransaction true
            if (!current.matches(before)) return@withTransaction false
            dao.upsert(after)
            true
        }
}
