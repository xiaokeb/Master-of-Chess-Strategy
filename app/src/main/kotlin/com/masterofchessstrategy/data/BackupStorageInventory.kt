package com.masterofchessstrategy.data

import com.masterofchessstrategy.engine.GameType

/** Inspect actual primary keys, including unknown codes that enum-based iteration would miss. */
internal object BackupStorageInventory {
    suspend fun read(database: MocsDatabase): Set<BackupStorageSlot> = fromCodes(
        database.backupStorageInventoryDao().activeGameTypeCodes(),
        database.backupStorageInventoryDao().competitionGameTypeCodes(),
        database.backupStorageInventoryDao().goLocalGameTypeCodes(),
        database.backupStorageInventoryDao().goRecordSourceGameTypeCodes(),
        database.backupStorageInventoryDao().goProgressGameTypeCodes(),
        database.backupStorageInventoryDao().goAiSessionGameTypeCodes(),
        database.backupStorageInventoryDao().goAiArchiveGameTypeCodes(),
        database.backupStorageInventoryDao().goAiProjectionGameTypeCodes(),
        database.backupStorageInventoryDao().goRankedStartGameTypeCodes(),
        database.backupStorageInventoryDao().goRankedSettlementGameTypeCodes(),
        database.backupStorageInventoryDao().fangqiLearningGameTypeCodes(),
        database.backupStorageInventoryDao().lanzhouMahjongLearningGameTypeCodes(),
        database.backupStorageInventoryDao().fangqiRankedStartGameTypeCodes(),
        database.backupStorageInventoryDao().fangqiRankedSettlementGameTypeCodes(),
        database.backupStorageInventoryDao().fangqiRecordGameTypeCodes(),
        database.backupStorageInventoryDao().competitionFormalGameTypeCodes(),
        database.backupStorageInventoryDao().competitionLearningGameTypeCodes(),
        database.backupStorageInventoryDao().competitionAutoGameTypeCodes(),
        database.backupStorageInventoryDao().competitionChallengeGameTypeCodes(),
        database.backupStorageInventoryDao().lanzhouMahjongSettlementGameTypeCodes(),
        database.backupStorageInventoryDao().tigerGoatRecordGameTypeCodes(),
        database.backupStorageInventoryDao().fangqiAutoGameTypeCodes(),
        database.backupStorageInventoryDao().lanzhouMahjongAutoGameTypeCodes(),
        database.backupStorageInventoryDao().lanzhouMahjongAutoArchiveGameTypeCodes(),
        database.backupStorageInventoryDao().tigerGoatEndgameGameTypeCodes(),
        database.backupStorageInventoryDao().lanzhouMahjongEndgameGameTypeCodes(),
    )

    fun fromCodes(
        activeCodes: List<Int>, competitionCodes: List<Int>,
        goLocalCodes: List<Int> = emptyList(), goRecordSourceCodes: List<Int> = emptyList(),
        goProgressCodes: List<Int> = emptyList(),
        goAiSessionCodes: List<Int> = emptyList(), goAiArchiveCodes: List<Int> = emptyList(),
        goAiProjectionCodes: List<Int> = emptyList(),
        goRankedStartCodes: List<Int> = emptyList(), goRankedSettlementCodes: List<Int> = emptyList(),
        fangqiLearningCodes: List<Int> = emptyList(),
        lanzhouMahjongLearningCodes: List<Int> = emptyList(),
        fangqiRankedStartCodes: List<Int> = emptyList(), fangqiRankedSettlementCodes: List<Int> = emptyList(),
        fangqiRecordCodes: List<Int> = emptyList(),
        competitionFormalCodes: List<Int> = emptyList(),
        competitionLearningCodes: List<Int> = emptyList(),
        competitionAutoCodes: List<Int> = emptyList(),
        competitionChallengeCodes: List<Int> = emptyList(),
        lanzhouMahjongSettlementCodes: List<Int> = emptyList(),
        tigerGoatRecordCodes: List<Int> = emptyList(),
        fangqiAutoCodes: List<Int> = emptyList(),
        lanzhouMahjongAutoCodes: List<Int> = emptyList(),
        lanzhouMahjongAutoArchiveCodes: List<Int> = emptyList(),
        tigerGoatEndgameCodes: List<Int> = emptyList(),
        lanzhouMahjongEndgameCodes: List<Int> = emptyList(),
    ): Set<BackupStorageSlot> {
        require(activeCodes.distinct().size == activeCodes.size && competitionCodes.distinct().size == competitionCodes.size &&
            goLocalCodes.distinct().size == goLocalCodes.size &&
            goAiSessionCodes.distinct().size == goAiSessionCodes.size && fangqiAutoCodes.size <= 1 &&
            lanzhouMahjongAutoCodes.size <= 1 && tigerGoatEndgameCodes.size <= 1 && lanzhouMahjongEndgameCodes.size <= 1)
        fun gameType(code: Int) = requireNotNull(GameType.entries.firstOrNull { it.code == code }) { "Unknown stored game code" }
        return activeCodes.map { BackupStorageSlot(BackupStorageTable.ACTIVE_GAME, gameType(it)) }.toSet() +
            competitionCodes.map { BackupStorageSlot(BackupStorageTable.COMPETITION_MATCH, gameType(it)) } +
            goLocalCodes.map { BackupStorageSlot(BackupStorageTable.GO_LOCAL_SESSION, gameType(it)) } +
            goRecordSourceCodes.map { BackupStorageSlot(BackupStorageTable.GO_RECORD_SOURCE, gameType(it)) } +
            goProgressCodes.map { BackupStorageSlot(BackupStorageTable.GO_PROGRESS, gameType(it)) } +
            goAiSessionCodes.map { BackupStorageSlot(BackupStorageTable.GO_AI_SESSION, gameType(it)) } +
            goAiArchiveCodes.map { BackupStorageSlot(BackupStorageTable.GO_AI_ARCHIVE, gameType(it)) } +
            goAiProjectionCodes.map { BackupStorageSlot(BackupStorageTable.GO_AI_PROJECTION, gameType(it)) } +
            goRankedStartCodes.map { BackupStorageSlot(BackupStorageTable.GO_RANKED_START, gameType(it)) } +
            goRankedSettlementCodes.map { BackupStorageSlot(BackupStorageTable.GO_RANKED_SETTLEMENT, gameType(it)) } +
            fangqiLearningCodes.map { BackupStorageSlot(BackupStorageTable.FANGQI_LEARNING, gameType(it)) } +
            lanzhouMahjongLearningCodes.map { BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_LEARNING, gameType(it)) } +
            fangqiRankedStartCodes.map { BackupStorageSlot(BackupStorageTable.FANGQI_RANKED_START, gameType(it)) } +
            fangqiRankedSettlementCodes.map { BackupStorageSlot(BackupStorageTable.FANGQI_RANKED_SETTLEMENT, gameType(it)) } +
            fangqiRecordCodes.map { BackupStorageSlot(BackupStorageTable.FANGQI_RECORD, gameType(it)) } +
            competitionFormalCodes.map { BackupStorageSlot(BackupStorageTable.COMPETITION_FORMAL, gameType(it)) } +
            competitionLearningCodes.map { BackupStorageSlot(BackupStorageTable.COMPETITION_LEARNING, gameType(it)) } +
            competitionAutoCodes.map { BackupStorageSlot(BackupStorageTable.COMPETITION_AUTO, gameType(it)) } +
            competitionChallengeCodes.map { BackupStorageSlot(BackupStorageTable.COMPETITION_CHALLENGE, gameType(it)) } +
            lanzhouMahjongSettlementCodes.map { BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_SETTLEMENT, gameType(it)) } +
            tigerGoatRecordCodes.map { BackupStorageSlot(BackupStorageTable.TIGER_GOAT_RECORD, gameType(it)) } +
            fangqiAutoCodes.map { BackupStorageSlot(BackupStorageTable.FANGQI_AUTO, gameType(it)) } +
            lanzhouMahjongAutoCodes.map { BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_AUTO, gameType(it)) } +
            lanzhouMahjongAutoArchiveCodes.map { BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_AUTO_ARCHIVE, gameType(it)) } +
            tigerGoatEndgameCodes.map { BackupStorageSlot(BackupStorageTable.TIGER_GOAT_ENDGAME, gameType(it)) } +
            lanzhouMahjongEndgameCodes.map { BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_ENDGAME, gameType(it)) }
    }
}
