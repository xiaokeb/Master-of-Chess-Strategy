package com.masterofchessstrategy.games.tiger_goat.data

import androidx.room.withTransaction
import com.masterofchessstrategy.data.ActiveGameEntity
import com.masterofchessstrategy.data.LoadTutorialProgressResult
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.RoomTutorialProgressRepository
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalCheckpoint
import com.masterofchessstrategy.games.tiger_goat.ai.TigerGoatFormalConfig
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Both modes use the same row. The UI holds a proposal only until the player confirms it. */
internal class TigerGoatModeChange(private val database: MocsDatabase) {
    private val gate = TigerGoatStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()
    private val dao = database.activeGameDao()
    private val tutorials = RoomTutorialProgressRepository(database.tutorialProgressDao())

    data class Selection(val savedMode: Int?, val qualified: Boolean)

    suspend fun selection(): Selection = gate.access(owner) {
        database.withTransaction { Selection(active()?.modeCode, isQualified()) }
    }

    internal class Proposal internal constructor(
        internal val owner: TigerGoatStorageEpochGate.Owner,
        private val previous: ActiveGameEntity?,
        internal val formal: TigerGoatFormalConfig?,
        internal val automatic: Boolean,
    ) {
        val replacesSavedGame: Boolean get() = previous != null
        internal fun matches(current: ActiveGameEntity?) = previous == current
    }

    suspend fun prepare(formal: TigerGoatFormalConfig?, automatic: Boolean = false): Proposal = gate.access(owner) {
        require(formal == null || !automatic)
        val row = active()
        require(row == null || canReplace(row, formal, automatic)) { "已有此模式棋局或存档无法替换" }
        requireQualification(formal != null || automatic)
        Proposal(owner, row, formal, automatic)
    }

    suspend fun start(proposal: Proposal) {
        require(proposal.owner === owner) { "请重新确认虎羊棋模式切换" }
        val archive = withContext(Dispatchers.Default) {
            NativeTigerGoatSession().use { native ->
                TigerGoatActiveArchive(UUID.randomUUID().toString(), native.serialize(), 0, System.currentTimeMillis())
            }
        }
        val formal = proposal.formal
        val newRow = when {
            proposal.automatic -> TigerGoatAutoCheckpoint(archive).toEntity()
            formal != null -> TigerGoatFormalActiveRow.to(TigerGoatFormalCheckpoint(
                archive.sessionId, 1L, formal, 0, archive.updatedAtEpochMillis, archive.engineState,
            ))
            else -> archive.toEntity()
        }
        gate.commitReplacement(owner) {
            database.withTransaction {
                val row = active()
                check(proposal.matches(row) && (row == null || canReplace(row, formal, proposal.automatic))) {
                    "虎羊棋存档已更新，请重新确认"
                }
                requireQualification(formal != null || proposal.automatic)
                dao.upsert(newRow)
            }
        }
    }

    private suspend fun active() = dao.find(GameType.TIGER_AND_GOAT.code)

    private fun canReplace(row: ActiveGameEntity, formal: TigerGoatFormalConfig?, automatic: Boolean): Boolean {
        val mode = when (row.modeCode) {
            StoredGameMode.LOCAL_TWO_PLAYER.code -> StoredGameMode.LOCAL_TWO_PLAYER
            StoredGameMode.HUMAN_VS_AI.code -> StoredGameMode.HUMAN_VS_AI
            StoredGameMode.AI_AUTO_PLAY.code -> StoredGameMode.AI_AUTO_PLAY
            else -> return false
        }
        val requested = when {
            automatic -> StoredGameMode.AI_AUTO_PLAY
            formal != null -> StoredGameMode.HUMAN_VS_AI
            else -> StoredGameMode.LOCAL_TWO_PLAYER
        }
        return mode != requested
    }

    private suspend fun requireQualification(required: Boolean) {
        check(!required || isQualified()) { "请先完成老虎吃羊棋教程" }
    }

    private suspend fun isQualified(): Boolean {
        val result = tutorials.load(GameType.TIGER_AND_GOAT)
        return result is LoadTutorialProgressResult.Loaded && result.progress.isCompleted
    }
}
