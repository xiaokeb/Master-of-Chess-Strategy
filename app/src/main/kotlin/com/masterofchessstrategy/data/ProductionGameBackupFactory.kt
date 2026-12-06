package com.masterofchessstrategy.data

import android.content.Context
import com.masterofchessstrategy.endgame.ChineseChessEndgamePack
import com.masterofchessstrategy.games.competition_mahjong.auto.storage.CompetitionMahjongAutoBackupAdapter
import com.masterofchessstrategy.games.competition_mahjong.challenge.CompetitionMahjongChallengeBackupAdapter
import com.masterofchessstrategy.games.competition_mahjong.data.CompetitionMahjongBackupAdapter
import com.masterofchessstrategy.games.competition_mahjong.data.CompetitionMahjongFormalBackupAdapter
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongLearningBackupAdapter
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongCoordinatedBackupRepository
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongStorageEpochGate
import com.masterofchessstrategy.games.competition_mahjong.match.policy.competitionMahjongProductionStrategies
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.go.data.GoStorageEpochGate
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRankedStartBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRankedSettlementBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRecordBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiCoordinatedBackupRepository
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLocalStorage
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiStorageEpochGate
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatBackupAdapter
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatCompletedBackupAdapter
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatCoordinatedBackupRepository
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatStorageEpochGate
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameBackupAdapter
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameLegacySource
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongBackupAdapter
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoBackupAdapter
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoArchiveBackupAdapter
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongCoordinatedBackupRepository
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongStorageEpochGate
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningBackupAdapter
import com.masterofchessstrategy.games.lanzhou_mahjong.endgame.LanzhouMahjongEndgameBackupAdapter
import com.masterofchessstrategy.games.lanzhou_mahjong.endgame.LanzhouMahjongEndgameLegacySource
import com.masterofchessstrategy.games.lanzhou_mahjong.settlement.LanzhouMahjongSettlementBackupAdapter

/** The app and integration tests use the same complete adapter/gate composition. */
internal fun createProductionGameBackupRepository(
    database: MocsDatabase,
    endgamePack: ChineseChessEndgamePack,
    goStorage: GoLocalStorage,
    fangqiStorage: FangqiLocalStorage,
    context: Context? = null,
    validateEngineState: (ByteArray) -> Boolean,
): LocalDataBackupRepository {
    require(goStorage.gate === GoStorageEpochGate.forDatabase(database)) { "围棋备份门禁与数据库不匹配" }
    require(fangqiStorage.gate === FangqiStorageEpochGate.forDatabase(database)) { "方棋备份门禁与数据库不匹配" }
    val coordinated = LanzhouMahjongCoordinatedBackupRepository(
        FangqiCoordinatedBackupRepository(
            goStorage.backupRepository { goAdapters ->
                RoomLocalDataBackupRepository(
                    database, endgamePack, validateEngineState,
                    GameBackupRegistry(listOf(TigerGoatBackupAdapter(), TigerGoatCompletedBackupAdapter(),
                        TigerGoatEndgameBackupAdapter(context?.let { TigerGoatEndgameLegacySource.from(it, database) }),
                        CompetitionMahjongBackupAdapter(),
                        FangqiBackupAdapter(), FangqiAutoBackupAdapter(), FangqiLearningBackupAdapter(), FangqiRankedStartBackupAdapter(),
                        FangqiRankedSettlementBackupAdapter(), FangqiRecordBackupAdapter(), LanzhouMahjongBackupAdapter(),
                        LanzhouMahjongLearningBackupAdapter(), LanzhouMahjongSettlementBackupAdapter(),
                        LanzhouMahjongEndgameBackupAdapter(
                            BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_ENDGAME, GameType.LANZHOU_MAHJONG),
                            MocsDatabase::lanzhouMahjongEndgameProgressDao,
                            context?.let { LanzhouMahjongEndgameLegacySource.from(it, database) },
                        ),
                        LanzhouMahjongAutoBackupAdapter(
                            BackupStorageSlot(BackupStorageTable.LANZHOU_MAHJONG_AUTO, GameType.LANZHOU_MAHJONG),
                            MocsDatabase::lanzhouMahjongAutoDao,
                        ),
                        LanzhouMahjongAutoArchiveBackupAdapter(),
                        CompetitionMahjongLearningBackupAdapter(),
                        CompetitionMahjongFormalBackupAdapter(competitionMahjongProductionStrategies),
                        CompetitionMahjongAutoBackupAdapter(), CompetitionMahjongChallengeBackupAdapter()) + goAdapters),
                )
            },
            fangqiStorage.gate,
        ),
        LanzhouMahjongStorageEpochGate.forDatabase(database),
    )
    // The writer-retirement barrier stays outside: competition → tiger → Lanzhou → Fangqi → Go → Room.
    return CompetitionMahjongCoordinatedBackupRepository(
        TigerGoatCoordinatedBackupRepository(coordinated, TigerGoatStorageEpochGate.forDatabase(database)),
        CompetitionMahjongStorageEpochGate.forDatabase(database),
    )
}
