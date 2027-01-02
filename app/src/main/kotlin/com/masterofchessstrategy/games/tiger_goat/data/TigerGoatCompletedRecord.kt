package com.masterofchessstrategy.games.tiger_goat.data

import com.masterofchessstrategy.data.GameRecord
import com.masterofchessstrategy.data.GameRecordEntity
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatOutcome

/** The first 47 bytes contain the envelope and starting position; the action count follows. */
private const val SEED_END = 47
private const val FORMAT_OFFSET = 4

/** A legal replay must also start from the standard board to qualify for formal history. */
internal fun tigerGoatFormalOutcome(archive: TigerGoatActiveArchive): TigerGoatOutcome =
    NativeTigerGoatSession().use { session ->
        val standard = session.serialize()
        val state = archive.engineState
        require((0 until SEED_END).all { it == FORMAT_OFFSET || state[it] == standard[it] }) {
            "Tiger-goat formal history must start from the standard board"
        }
        require(session.restore(state)) { "Native rejected the tiger-goat formal history" }
        session.snapshot().also { require(it.actionCount == archive.actionCount) }.outcome
    }

internal fun requireCompletedTigerGoatRecord(record: GameRecord) {
    require(record.gameType == GameType.TIGER_AND_GOAT &&
        record.mode in setOf(StoredGameMode.HUMAN_VS_AI, StoredGameMode.AI_AUTO_PLAY) &&
        record.difficulty != null && (record.mode == StoredGameMode.HUMAN_VS_AI || record.difficulty == Difficulty.EASY) &&
        record.playerIndex in 0..1 && !record.isEndgame)
    val archive = TigerGoatActiveArchive(
        record.recordId, record.engineState, record.moveCount, record.completedAtEpochMillis,
    )
    require(archive.engineFormatVersion == record.engineFormatVersion)
    val result = when (tigerGoatFormalOutcome(archive)) {
        TigerGoatOutcome.TIGER_WINS -> GameResult.FIRST_PLAYER_WIN
        TigerGoatOutcome.GOAT_WINS -> GameResult.SECOND_PLAYER_WIN
        TigerGoatOutcome.ONGOING -> null
    }
    require(record.result == result) { "Tiger-goat record result does not match the formal history" }
}

/** Converts the outcome of the exact checkpoint already admitted by Native in this save. */
internal fun completedTigerGoatRecord(
    archive: TigerGoatActiveArchive,
    playerIndex: Int,
    outcome: TigerGoatOutcome,
    mode: StoredGameMode = StoredGameMode.HUMAN_VS_AI,
    difficulty: Difficulty = Difficulty.EASY,
): GameRecordEntity? {
    require(mode == StoredGameMode.HUMAN_VS_AI || difficulty == Difficulty.EASY)
    val resultCode = when (outcome) {
        TigerGoatOutcome.TIGER_WINS -> 1
        TigerGoatOutcome.GOAT_WINS -> 2
        TigerGoatOutcome.ONGOING -> return null
    }
    return GameRecordEntity(
        recordId = archive.sessionId,
        gameTypeCode = GameType.TIGER_AND_GOAT.code,
        modeCode = mode.code,
        difficultyCode = difficulty.code,
        resultCode = resultCode,
        engineFormatVersion = archive.engineFormatVersion,
        engineState = archive.engineState,
        moveCount = archive.actionCount,
        completedAtEpochMillis = archive.updatedAtEpochMillis,
        playerIndex = playerIndex,
    )
}
