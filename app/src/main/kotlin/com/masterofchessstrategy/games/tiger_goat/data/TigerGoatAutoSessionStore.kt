package com.masterofchessstrategy.games.tiger_goat.data

import androidx.room.withTransaction
import com.masterofchessstrategy.data.ActiveGameEntity
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.data.toGameRecord
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatOutcome
import com.masterofchessstrategy.games.tiger_goat.TigerGoatRecordedRound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class TigerGoatAutoCheckpoint(
    val archive: TigerGoatActiveArchive,
    val revision: Long = 1L,
    val paused: Boolean = true,
    val speed: Int = 1_000,
    val opening: TigerGoatAutoOpening = TigerGoatAutoOpening.STANDARD,
    val roundLimit: Int = 0,
    val completedRounds: Int = 0,
) {
    init {
        require(revision > 0 && speed in 500..4_000)
        require((roundLimit == 0 || roundLimit in 2..MAX_ROUND_LIMIT) && completedRounds in 0 until MAX_ROUND_LIMIT)
    }

    fun archiveWith(bytes: ByteArray, actionCount: Int) = TigerGoatActiveArchive(
        archive.sessionId, bytes, actionCount, System.currentTimeMillis(),
    )

    fun toEntity() = archive.toEntity().copy(
        modeCode = StoredGameMode.AI_AUTO_PLAY.code,
        difficultyCode = Difficulty.EASY.code,
        sessionVariantId = variantId(revision, opening, roundLimit),
        autoPlayPaused = paused,
        autoPlaySpeedPermille = speed,
        completedAutoGames = completedRounds,
    )

    companion object {
        private const val VARIANT = "tiger-goat-auto-v1:"
        const val MAX_ROUND_LIMIT = 20

        private fun variantId(revision: Long, opening: TigerGoatAutoOpening, roundLimit: Int): String = when {
            roundLimit > 0 -> "$VARIANT$revision:${opening.code}:$roundLimit"
            opening != TigerGoatAutoOpening.STANDARD -> "$VARIANT$revision:${opening.code}"
            else -> "$VARIANT$revision"
        }

        fun from(row: ActiveGameEntity): TigerGoatAutoCheckpoint {
            require(row.modeCode == StoredGameMode.AI_AUTO_PLAY.code && row.difficultyCode == Difficulty.EASY.code)
            val fields = row.sessionVariantId.removePrefix(VARIANT).split(':', limit = 3)
            val revision = fields[0].toLong()
            val opening = fields.getOrNull(1)?.let { TigerGoatAutoOpening.fromCode(it.toInt()) }
                ?: TigerGoatAutoOpening.STANDARD
            val roundLimit = fields.getOrNull(2)?.toInt() ?: 0
            require(row.sessionVariantId == variantId(revision, opening, roundLimit))
            val archive = TigerGoatActiveArchive.fromEntity(row.copy(
                modeCode = StoredGameMode.LOCAL_TWO_PLAYER.code, difficultyCode = null,
                sessionVariantId = "", autoPlayPaused = false, autoPlaySpeedPermille = 1_000,
                completedAutoGames = 0,
            ))
            return TigerGoatAutoCheckpoint(archive, revision, row.autoPlayPaused, row.autoPlaySpeedPermille, opening,
                roundLimit, row.completedAutoGames)
        }
    }

    fun validateHistory() {
        tigerGoatFormalOutcome(archive)
        opening.verifyPrefix(archive.engineState, archive.actionCount)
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
        withContext(Dispatchers.Default) { checkpoint.validateHistory() }
        observed = row
        checkpoint
    }

    suspend fun save(checkpoint: TigerGoatAutoCheckpoint) = gate.access(owner) {
        val previous = checkNotNull(observed)
        val next = checkpoint.toEntity()
        val saved = TigerGoatAutoCheckpoint.from(previous)
        check(checkpoint.revision == saved.revision + 1 && checkpoint.opening == saved.opening)
        if (checkpoint.archive.sessionId == saved.archive.sessionId) {
            check(checkpoint.completedRounds == saved.completedRounds)
        } else {
            val manual = checkpoint.completedRounds == 0 && checkpoint.paused
            val automatic = saved.roundLimit > saved.completedRounds + 1 && !saved.paused &&
                !checkpoint.paused && checkpoint.completedRounds == saved.completedRounds + 1
            check((manual || automatic) && checkpoint.speed == saved.speed && checkpoint.roundLimit == saved.roundLimit)
            withContext(Dispatchers.Default) {
                check(tigerGoatFormalOutcome(saved.archive) != TigerGoatOutcome.ONGOING)
                val origin = checkpoint.opening.initialArchive(checkpoint.archive.sessionId)
                check(checkpoint.archive.actionCount == origin.actionCount &&
                    checkpoint.archive.engineState.contentEquals(origin.engineState))
            }
        }
        database.withTransaction {
            val current = dao.find(GameType.TIGER_AND_GOAT.code)
            check(current == previous || current == next) { "虎羊棋存档已更新，请重新打开" }
            if (current != next) dao.upsert(next)
        }
        observed = next
    }

    suspend fun readCompletedRound() = gate.access(owner) {
        val row = checkNotNull(observed)
        check(dao.find(GameType.TIGER_AND_GOAT.code) == row)
        val archive = TigerGoatAutoCheckpoint.from(row).archive
        val outcome = withContext(Dispatchers.Default) { tigerGoatFormalOutcome(archive) }
        val record = checkNotNull(completedTigerGoatRecord(archive, 0, outcome, StoredGameMode.AI_AUTO_PLAY))
        TigerGoatRecordedRound.open(checkNotNull(record.toGameRecord()))
    }

    suspend fun saveHighlight() = gate.access(owner) {
        val row = checkNotNull(observed)
        val archive = TigerGoatAutoCheckpoint.from(row).archive
        val outcome = withContext(Dispatchers.Default) { tigerGoatFormalOutcome(archive) }
        val record = checkNotNull(completedTigerGoatRecord(archive, 0, outcome, StoredGameMode.AI_AUTO_PLAY))
        database.withTransaction {
            check(dao.find(GameType.TIGER_AND_GOAT.code) == row)
            val records = database.gameRecordDao()
            val saved = records.find(record.recordId)
            if (saved == null) {
                check(records.insert(record.copy(isFavorite = true)) != -1L)
            } else {
                check(saved.modeCode == record.modeCode && saved.engineState.contentEquals(record.engineState))
                check(records.setFavorite(record.recordId, true) == 1)
            }
        }
    }
}
