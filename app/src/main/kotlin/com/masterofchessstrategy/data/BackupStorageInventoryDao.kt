package com.masterofchessstrategy.data

import androidx.room.Dao
import androidx.room.Query

/** Inventory all actual row owners without decoding or silently filtering unsupported games. */
@Dao
internal interface BackupStorageInventoryDao {
    // Include every actual key, including damaged or foreign singleton rows.
    @Query("SELECT 2 FROM competition_mahjong_learning_proof ORDER BY singletonId")
    suspend fun competitionLearningGameTypeCodes(): List<Int>

    @Query("SELECT 2 FROM competition_mahjong_auto ORDER BY viewerPlayerId, recordKey")
    suspend fun competitionAutoGameTypeCodes(): List<Int>

    @Query("SELECT 2 FROM competition_mahjong_challenge_progress ORDER BY singletonId LIMIT 1")
    suspend fun competitionChallengeGameTypeCodes(): List<Int>

    // Claim rows count even before migration (mctx=null) or if their metadata is damaged.
    @Query("SELECT 2 FROM competition_mahjong_formal ORDER BY viewerPlayerId")
    suspend fun competitionFormalGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM game_records WHERE gameTypeCode = 4 ORDER BY recordId")
    suspend fun fangqiRecordGameTypeCodes(): List<Int>

    @Query("SELECT DISTINCT gameTypeCode FROM game_records WHERE gameTypeCode = 5")
    suspend fun tigerGoatRecordGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM fangqi_ranked_starts ORDER BY sessionId")
    suspend fun fangqiRankedStartGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM fangqi_ranked_settlements ORDER BY sessionId")
    suspend fun fangqiRankedSettlementGameTypeCodes(): List<Int>

    @Query("SELECT CASE WHEN slot = 0 THEN 4 ELSE -1 END FROM fangqi_auto_active ORDER BY slot")
    suspend fun fangqiAutoGameTypeCodes(): List<Int>

    @Query("SELECT CASE WHEN slot = 0 THEN 3 ELSE -1 END FROM lanzhou_mahjong_auto ORDER BY slot")
    suspend fun lanzhouMahjongAutoGameTypeCodes(): List<Int>

    @Query("SELECT CASE WHEN slot = 0 THEN 5 ELSE -1 END FROM tiger_goat_endgame_progress ORDER BY slot LIMIT 2")
    suspend fun tigerGoatEndgameGameTypeCodes(): List<Int>

    @Query("SELECT CASE WHEN slot = 0 THEN 3 ELSE -1 END FROM lanzhou_mahjong_endgame_progress ORDER BY slot LIMIT 2")
    suspend fun lanzhouMahjongEndgameGameTypeCodes(): List<Int>

    @Query("SELECT 3 WHERE EXISTS (SELECT 1 FROM lanzhou_mahjong_auto_archive)")
    suspend fun lanzhouMahjongAutoArchiveGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM active_games ORDER BY gameTypeCode")
    suspend fun activeGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM competition_mahjong_matches ORDER BY gameTypeCode")
    suspend fun competitionGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM go_local_sessions ORDER BY gameTypeCode")
    suspend fun goLocalGameTypeCodes(): List<Int>

    // Code 1 is Go's stable persisted/JNI code. Standalone pre-transaction Go records count too.
    @Query("SELECT gameTypeCode FROM go_record_sources UNION ALL " +
        "SELECT gameTypeCode FROM game_records WHERE gameTypeCode = 1 ORDER BY gameTypeCode")
    suspend fun goRecordSourceGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM go_progress ORDER BY gameTypeCode,kindCode")
    suspend fun goProgressGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM go_ai_sessions ORDER BY gameTypeCode")
    suspend fun goAiSessionGameTypeCodes(): List<Int>

    @Query("SELECT gameTypeCode FROM go_ai_archives ORDER BY gameTypeCode,recordId")
    suspend fun goAiArchiveGameTypeCodes(): List<Int>

    @Query("SELECT 1 FROM go_ai_projections ORDER BY recordId")
    suspend fun goAiProjectionGameTypeCodes(): List<Int>

    @Query("SELECT 1 FROM go_ranked_starts ORDER BY recordId")
    suspend fun goRankedStartGameTypeCodes(): List<Int>

    @Query("SELECT 1 FROM go_ranked_settlements ORDER BY recordId")
    suspend fun goRankedSettlementGameTypeCodes(): List<Int>

    // Code 4 is Fangqi's persisted game code; the table stores dedicated content keys.
    @Query("SELECT 4 FROM fangqi_learning_progress ORDER BY contentKey")
    suspend fun fangqiLearningGameTypeCodes(): List<Int>

    @Query("SELECT 3 FROM lanzhou_mahjong_learning_progress ORDER BY singletonId")
    suspend fun lanzhouMahjongLearningGameTypeCodes(): List<Int>

    @Query("SELECT 3 WHERE EXISTS(SELECT 1 FROM lanzhou_mahjong_formal_creations) " +
        "OR EXISTS(SELECT 1 FROM lanzhou_mahjong_terminal_receipts)")
    suspend fun lanzhouMahjongSettlementGameTypeCodes(): List<Int>
}
