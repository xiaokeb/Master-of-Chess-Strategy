package com.masterofchessstrategy.games.tiger_goat.data

import androidx.room.withTransaction
import com.masterofchessstrategy.data.ActiveGameEntity
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class TigerGoatAutoCheckpoint(
    val archive: TigerGoatActiveArchive,
    val revision: Long = 1L,
    val paused: Boolean = true,
    val speed: Int = 1_000,
) {
    init {
        require(revision > 0 && speed in 500..4_000)
    }

    fun archiveWith(bytes: ByteArray, actionCount: Int) = TigerGoatActiveArchive(
        archive.sessionId, bytes, actionCount, System.currentTimeMillis(),
    )

    fun toEntity() = archive.toEntity().copy(
        modeCode = StoredGameMode.AI_AUTO_PLAY.code,
        difficultyCode = Difficulty.EASY.code,
        sessionVariantId = "$VARIANT$revision",
        autoPlayPaused = paused,
        autoPlaySpeedPermille = speed,
    )

    companion object {
        private const val VARIANT = "tiger-goat-auto-v1:"

        fun from(row: ActiveGameEntity): TigerGoatAutoCheckpoint {
            require(row.modeCode == StoredGameMode.AI_AUTO_PLAY.code && row.difficultyCode == Difficulty.EASY.code)
            val revision = row.sessionVariantId.removePrefix(VARIANT).toLong()
            require(row.sessionVariantId == "$VARIANT$revision")
            val archive = TigerGoatActiveArchive.fromEntity(row.copy(
                modeCode = StoredGameMode.LOCAL_TWO_PLAYER.code, difficultyCode = null,
                sessionVariantId = "", autoPlayPaused = false, autoPlaySpeedPermille = 1_000,
            ))
            return TigerGoatAutoCheckpoint(archive, revision, row.autoPlayPaused, row.autoPlaySpeedPermille)
        }
    }
}

/** The mode picker commits the initial row before opening this owner. */
internal class TigerGoatAutoSessionStore(private val database: MocsDatabase) {
    private val gate = TigerGoatStorageEpochGate.forDatabase(database)
    private val owner = gate.captureOwner()
    private val dao = database.activeGameDao()
    private var observed: ActiveGameEntity? = null

    suspend fun load(): TigerGoatAutoCheckpoint = gate.access(owner) {
        val row = checkNotNull(dao.find(GameType.TIGER_AND_GOAT.code))
        val checkpoint = TigerGoatAutoCheckpoint.from(row)
        withContext(Dispatchers.Default) { tigerGoatFormalOutcome(checkpoint.archive) }
        observed = row
        checkpoint
    }

    suspend fun save(checkpoint: TigerGoatAutoCheckpoint) = gate.access(owner) {
        val previous = checkNotNull(observed)
        val next = checkpoint.toEntity()
        val saved = TigerGoatAutoCheckpoint.from(previous)
        check(checkpoint.archive.sessionId == saved.archive.sessionId && checkpoint.revision == saved.revision + 1)
        database.withTransaction {
            val current = dao.find(GameType.TIGER_AND_GOAT.code)
            check(current == previous || current == next) { "虎羊棋存档已更新，请重新打开" }
            if (current != next) dao.upsert(next)
        }
        observed = next
    }
}
