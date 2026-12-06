package com.masterofchessstrategy.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.masterofchessstrategy.games.go.data.GoLocalSessionEntity
import com.masterofchessstrategy.games.go.data.GoLocalSessionDao
import com.masterofchessstrategy.games.go.data.GoRecordSourceEntity
import com.masterofchessstrategy.games.go.data.GoRecordSourceDao
import com.masterofchessstrategy.games.go.data.GoProgressEntity
import com.masterofchessstrategy.games.go.data.GoProgressDao
import com.masterofchessstrategy.games.go.data.GoAiSessionEntity
import com.masterofchessstrategy.games.go.data.GoAiArchiveEntity
import com.masterofchessstrategy.games.go.data.GoAiCheckpointDao
import com.masterofchessstrategy.games.go.data.GoAiProjectionEntity
import com.masterofchessstrategy.games.go.data.GoAiProjectionDao
import com.masterofchessstrategy.games.go.data.GoRankedStartEntity
import com.masterofchessstrategy.games.go.data.GoRankedSettlementEntity
import com.masterofchessstrategy.games.go.data.GoRankedDao
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningProgressEntity
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningProgressDao
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningProgressEntity
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningProgressDao
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRankedStartEntity
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRankedSettlementEntity
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRankedDao
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoDao
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoEntity
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.createFangqiAutoTable
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.migrateFangqiAutoOpening
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.migrateFangqiAutoSeries
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoDao
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoRow
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoArchiveDao
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoArchiveRow
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.createLanzhouMahjongAutoArchiveTable
import com.masterofchessstrategy.games.lanzhou_mahjong.endgame.LanzhouMahjongEndgameProgressDao
import com.masterofchessstrategy.games.lanzhou_mahjong.endgame.LanzhouMahjongEndgameProgressRow
import com.masterofchessstrategy.games.lanzhou_mahjong.endgame.createLanzhouMahjongEndgameProgressTable
import com.masterofchessstrategy.games.competition_mahjong.match.storage.room.CompetitionMahjongFormalRoomRow
import com.masterofchessstrategy.games.competition_mahjong.match.storage.room.CompetitionMahjongFormalRoomDao
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongLearningProofRow
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongLearningProofDao
import com.masterofchessstrategy.games.competition_mahjong.auto.storage.CompetitionMahjongAutoDao
import com.masterofchessstrategy.games.competition_mahjong.auto.storage.CompetitionMahjongAutoRow
import com.masterofchessstrategy.games.competition_mahjong.challenge.CompetitionMahjongChallengeProgressDao
import com.masterofchessstrategy.games.competition_mahjong.challenge.CompetitionMahjongChallengeProgressRow
import com.masterofchessstrategy.games.lanzhou_mahjong.settlement.LanzhouMahjongFormalCreationRow
import com.masterofchessstrategy.games.lanzhou_mahjong.settlement.LanzhouMahjongSettlementDao
import com.masterofchessstrategy.games.lanzhou_mahjong.settlement.LanzhouMahjongTerminalReceiptRow
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameProgressDao
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameProgressRow
import com.masterofchessstrategy.games.tiger_goat.endgame.createTigerGoatEndgameProgressTable

@Database(
    entities = [
        ActiveGameEntity::class,
        LastSelectionEntity::class,
        AppSettingsEntity::class,
        TutorialProgressEntity::class,
        MatchOutcomeEntity::class,
        GameRecordEntity::class,
        EndgameProgressEntity::class,
        CompetitionMahjongMatchEntity::class,
        GoLocalSessionEntity::class,
        GoRecordSourceEntity::class,
        LocalDataMigrationEntity::class,
        GoProgressEntity::class,
        GoAiSessionEntity::class,
        GoAiArchiveEntity::class,
        GoAiProjectionEntity::class,
        GoRankedStartEntity::class,
        GoRankedSettlementEntity::class,
        FangqiLearningProgressEntity::class,
        LanzhouMahjongLearningProgressEntity::class,
        FangqiRankedStartEntity::class,
        FangqiRankedSettlementEntity::class,
        FangqiAutoEntity::class,
        LanzhouMahjongAutoRow::class,
        LanzhouMahjongAutoArchiveRow::class,
        CompetitionMahjongFormalRoomRow::class,
        CompetitionMahjongLearningProofRow::class,
        CompetitionMahjongAutoRow::class,
        CompetitionMahjongChallengeProgressRow::class,
        LanzhouMahjongFormalCreationRow::class,
        LanzhouMahjongTerminalReceiptRow::class,
        TigerGoatEndgameProgressRow::class,
        LanzhouMahjongEndgameProgressRow::class,
    ],
    version = 35,
    exportSchema = true,
)
internal abstract class MocsDatabase : RoomDatabase() {
    abstract fun backupStorageInventoryDao(): BackupStorageInventoryDao

    abstract fun activeGameDao(): ActiveGameDao

    abstract fun lastSelectionDao(): LastSelectionDao

    abstract fun appSettingsDao(): AppSettingsDao

    abstract fun tutorialProgressDao(): TutorialProgressDao

    abstract fun matchOutcomeDao(): MatchOutcomeDao

    abstract fun gameRecordDao(): GameRecordDao

    abstract fun endgameProgressDao(): EndgameProgressDao

    abstract fun competitionMahjongMatchDao(): CompetitionMahjongMatchDao

    abstract fun competitionMahjongFormalRoomDao(): CompetitionMahjongFormalRoomDao

    abstract fun competitionMahjongLearningProofDao(): CompetitionMahjongLearningProofDao

    abstract fun competitionMahjongAutoDao(): CompetitionMahjongAutoDao

    abstract fun competitionMahjongChallengeProgressDao(): CompetitionMahjongChallengeProgressDao

    abstract fun goLocalSessionDao(): GoLocalSessionDao

    abstract fun goRecordSourceDao(): GoRecordSourceDao

    abstract fun localDataMigrationDao(): LocalDataMigrationDao

    abstract fun goProgressDao(): GoProgressDao

    abstract fun goAiCheckpointDao(): GoAiCheckpointDao
    abstract fun goAiProjectionDao(): GoAiProjectionDao
    abstract fun goRankedDao(): GoRankedDao
    abstract fun fangqiLearningProgressDao(): FangqiLearningProgressDao
    abstract fun lanzhouMahjongLearningProgressDao(): LanzhouMahjongLearningProgressDao
    abstract fun lanzhouMahjongSettlementDao(): LanzhouMahjongSettlementDao
    abstract fun fangqiRankedDao(): FangqiRankedDao
    abstract fun fangqiAutoDao(): FangqiAutoDao
    abstract fun lanzhouMahjongAutoDao(): LanzhouMahjongAutoDao
    abstract fun lanzhouMahjongAutoArchiveDao(): LanzhouMahjongAutoArchiveDao
    abstract fun tigerGoatEndgameProgressDao(): TigerGoatEndgameProgressDao
    abstract fun lanzhouMahjongEndgameProgressDao(): LanzhouMahjongEndgameProgressDao

    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS last_game_selections (
                        gameTypeCode INTEGER NOT NULL,
                        modeCode INTEGER NOT NULL,
                        difficultyCode INTEGER,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(gameTypeCode)
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_settings (
                        id INTEGER NOT NULL,
                        defaultDifficultyCode INTEGER NOT NULL,
                        autoContinueEnabled INTEGER NOT NULL,
                        soundEnabled INTEGER NOT NULL,
                        gameDurationMinutes INTEGER,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tutorial_progress (
                        gameTypeCode INTEGER NOT NULL,
                        contentVersion INTEGER NOT NULL,
                        completedStepCount INTEGER NOT NULL,
                        isCompleted INTEGER NOT NULL,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(gameTypeCode)
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN sessionId TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS match_outcomes (
                        matchId TEXT NOT NULL,
                        gameTypeCode INTEGER NOT NULL,
                        modeCode INTEGER NOT NULL,
                        difficultyCode INTEGER NOT NULL,
                        playerIndex INTEGER NOT NULL,
                        resultCode INTEGER NOT NULL,
                        settledAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(matchId)
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN acceptedMoveCount INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN undoUseCount INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN hintUseCount INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE active_games ADD COLUMN resultOverrideCode INTEGER",
                )
                db.execSQL(
                    "UPDATE active_games SET envelopeVersion = 2 " +
                        "WHERE envelopeVersion = 1",
                )
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE active_games ADD COLUMN timeControlMinutes INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE active_games ADD COLUMN redRemainingMillis INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE active_games ADD COLUMN blackRemainingMillis INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE active_games ADD COLUMN turnStartedAtEpochMillis INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE active_games ADD COLUMN pendingDrawOfferSideCode INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN autoPlayPaused INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN autoPlaySpeedPermille INTEGER NOT NULL DEFAULT 1000",
                )
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN completedAutoGames INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE app_settings " +
                        "ADD COLUMN autoContinueGameLimit INTEGER NOT NULL DEFAULT 10",
                )
                db.execSQL(
                    "UPDATE active_games SET envelopeVersion = 3 " +
                        "WHERE envelopeVersion = 2",
                )
            }
        }

        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS game_records (
                        recordId TEXT NOT NULL,
                        gameTypeCode INTEGER NOT NULL,
                        modeCode INTEGER NOT NULL,
                        difficultyCode INTEGER,
                        resultCode INTEGER NOT NULL,
                        engineFormatVersion INTEGER NOT NULL,
                        engineState BLOB NOT NULL,
                        moveCount INTEGER NOT NULL,
                        isFavorite INTEGER NOT NULL DEFAULT 0,
                        isEndgame INTEGER NOT NULL DEFAULT 0,
                        completedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(recordId)
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE active_games " +
                        "ADD COLUMN sessionVariantId TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "UPDATE active_games SET envelopeVersion = 4 " +
                        "WHERE envelopeVersion = 3",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS endgame_progress (
                        levelId TEXT NOT NULL,
                        contentVersion INTEGER NOT NULL,
                        difficultyCode INTEGER NOT NULL,
                        bestPlayerMoves INTEGER NOT NULL,
                        starsAwarded INTEGER NOT NULL,
                        scoreAwarded INTEGER NOT NULL,
                        completedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(levelId)
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_settings " +
                        "ADD COLUMN selectedAppearanceCode INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        internal val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_settings " +
                        "ADD COLUMN highlightConditionsMask INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        internal val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Historical games always had a red-side human; preserve that identity.
                db.execSQL("ALTER TABLE app_settings ADD COLUMN aiFirstEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_games ADD COLUMN playerIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE game_records ADD COLUMN playerIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE active_games SET envelopeVersion = 5 WHERE envelopeVersion = 4")
            }
        }

        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add a separate competition row; no old table, save file or identity is rewritten.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS competition_mahjong_matches (
                        gameTypeCode INTEGER NOT NULL,
                        viewerPlayerId INTEGER NOT NULL,
                        matchId TEXT NOT NULL,
                        formatVersion INTEGER NOT NULL,
                        checkpoint BLOB NOT NULL,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(gameTypeCode)
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive only. Legacy files require real admission, not a SQL-side guess.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_local_sessions (
                        gameTypeCode INTEGER NOT NULL,
                        envelopeVersion INTEGER NOT NULL,
                        checkpoint BLOB NOT NULL,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(gameTypeCode)
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_record_sources (
                        recordId TEXT NOT NULL,
                        gameTypeCode INTEGER NOT NULL,
                        sessionId TEXT NOT NULL,
                        originCode INTEGER NOT NULL,
                        archiveRevision INTEGER NOT NULL,
                        PRIMARY KEY(recordId)
                    )
                """.trimIndent())
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_go_record_sources_sessionId_archiveRevision " +
                    "ON go_record_sources (sessionId, archiveRevision)")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS local_data_migrations (
                        scope TEXT NOT NULL,
                        handledVersion INTEGER NOT NULL,
                        PRIMARY KEY(scope)
                    )
                """.trimIndent())
            }
        }

        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_progress (
                        gameTypeCode INTEGER NOT NULL,
                        kindCode INTEGER NOT NULL,
                        formatVersion INTEGER NOT NULL,
                        contentVersion INTEGER NOT NULL,
                        payload BLOB NOT NULL,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(gameTypeCode, kindCode)
                    )
                """.trimIndent())
            }
        }

        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add empty AI tables only. Native legacy admission and permanent
                // source sealing belong in the later repository transaction.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_ai_archives (
                        recordId TEXT NOT NULL,
                        gameTypeCode INTEGER NOT NULL,
                        envelopeVersion INTEGER NOT NULL,
                        checkpoint BLOB NOT NULL,
                        originCode INTEGER NOT NULL,
                        replacedTerminalRecordId TEXT,
                        completedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(recordId),
                        FOREIGN KEY(replacedTerminalRecordId) REFERENCES go_ai_archives(recordId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_go_ai_archives_replacedTerminalRecordId " +
                    "ON go_ai_archives (replacedTerminalRecordId)")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_ai_sessions (
                        gameTypeCode INTEGER NOT NULL,
                        envelopeVersion INTEGER NOT NULL,
                        checkpoint BLOB NOT NULL,
                        originCode INTEGER NOT NULL,
                        replacedTerminalRecordId TEXT,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(gameTypeCode),
                        FOREIGN KEY(replacedTerminalRecordId) REFERENCES go_ai_archives(recordId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_go_ai_sessions_replacedTerminalRecordId " +
                    "ON go_ai_sessions (replacedTerminalRecordId)")
            }
        }

        internal val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing records stay unknown; never infer AI provenance during schema migration.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_ai_projections (
                        recordId TEXT NOT NULL,
                        projectionVersion INTEGER NOT NULL,
                        PRIMARY KEY(recordId),
                        FOREIGN KEY(recordId) REFERENCES game_records(recordId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
                        FOREIGN KEY(recordId) REFERENCES go_ai_archives(recordId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED
                    )
                """.trimIndent())
            }
        }

        internal val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Never upgrade historical AI records or outcomes into formal participation.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_ranked_starts (
                        recordId TEXT NOT NULL,
                        formatVersion INTEGER NOT NULL,
                        initialCheckpoint BLOB NOT NULL,
                        createdAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(recordId)
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS go_ranked_settlements (
                        recordId TEXT NOT NULL,
                        formatVersion INTEGER NOT NULL,
                        PRIMARY KEY(recordId),
                        FOREIGN KEY(recordId) REFERENCES go_ranked_starts(recordId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
                        FOREIGN KEY(recordId) REFERENCES go_ai_projections(recordId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
                        FOREIGN KEY(recordId) REFERENCES match_outcomes(matchId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED
                    )
                """.trimIndent())
            }
        }

        internal val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Learning keys are game-owned; never rewrite old tutorials or reward ledgers.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS fangqi_learning_progress (
                        contentKey TEXT NOT NULL,
                        contentVersion INTEGER NOT NULL,
                        completedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(contentKey)
                    )
                """.trimIndent())
            }
        }

        internal val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Generic four-step rows remain historical facts, never ten-lesson completion.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS lanzhou_mahjong_learning_progress (
                        singletonId INTEGER NOT NULL,
                        contentVersion INTEGER NOT NULL,
                        completedCount INTEGER NOT NULL,
                        updatedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(singletonId)
                    )
                """.trimIndent())
            }
        }

        internal val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Empty sources only. Legacy rows never acquire ranked provenance by migration.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS fangqi_ranked_starts (
                        sessionId TEXT NOT NULL PRIMARY KEY, formatVersion INTEGER NOT NULL,
                        startOrigin TEXT NOT NULL, gameTypeCode INTEGER NOT NULL, modeCode INTEGER NOT NULL,
                        difficultyCode INTEGER NOT NULL, humanPlayerIndex INTEGER NOT NULL,
                        rulesVersion TEXT NOT NULL, engineFormatVersion INTEGER NOT NULL,
                        initialHistory BLOB NOT NULL, startedAtEpochMillis INTEGER NOT NULL,
                        acceptedActionCount INTEGER NOT NULL, undoUseCount INTEGER NOT NULL,
                        hintUseCount INTEGER NOT NULL, creationSha256 TEXT NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS fangqi_ranked_settlements (
                        sessionId TEXT NOT NULL PRIMARY KEY, formatVersion INTEGER NOT NULL,
                        creationSha256 TEXT NOT NULL, gameTypeCode INTEGER NOT NULL, modeCode INTEGER NOT NULL,
                        difficultyCode INTEGER NOT NULL, humanPlayerIndex INTEGER NOT NULL,
                        rulesVersion TEXT NOT NULL, engineFormatVersion INTEGER NOT NULL,
                        terminalHistory BLOB NOT NULL, updatedAtEpochMillis INTEGER NOT NULL,
                        acceptedActionCount INTEGER NOT NULL, undoUseCount INTEGER NOT NULL,
                        hintUseCount INTEGER NOT NULL, resultCode INTEGER NOT NULL,
                        settledAtEpochMillis INTEGER NOT NULL, recordDeletedAtEpochMillis INTEGER DEFAULT NULL,
                        FOREIGN KEY(sessionId) REFERENCES fangqi_ranked_starts(sessionId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
                        FOREIGN KEY(sessionId) REFERENCES match_outcomes(matchId)
                            ON UPDATE NO ACTION ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED
                    )
                """.trimIndent())
            }
        }

        internal val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Preserve old MCMT sources; claiming or migrating them requires an explicit host.
                db.execSQL(CompetitionMahjongFormalRoomDao.CREATE_SQL)
            }
        }

        internal val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Shared four-step tutorial rows remain historical; they cannot create chapter receipts.
                db.execSQL("CREATE TABLE IF NOT EXISTS competition_mahjong_learning_proof (" +
                    "singletonId INTEGER NOT NULL, proof BLOB NOT NULL, PRIMARY KEY(singletonId))")
            }
        }

        internal val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CompetitionMahjongAutoDao.CREATE_SQL)
            }
        }

        internal val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CompetitionMahjongChallengeProgressDao.CREATE_SQL)
            }
        }

        internal val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS lanzhou_mahjong_formal_creations (" +
                        "sessionId TEXT NOT NULL, createdAt INTEGER NOT NULL, initialRecord BLOB NOT NULL, " +
                        "creationSha256 TEXT NOT NULL, PRIMARY KEY(sessionId))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS lanzhou_mahjong_terminal_receipts (" +
                        "sessionId TEXT NOT NULL, capturedAt INTEGER NOT NULL, terminalRecord BLOB NOT NULL, " +
                        "outcome TEXT NOT NULL, winnerSeat INTEGER, payerSeat INTEGER, " +
                        "seat0Score INTEGER NOT NULL, seat1Score INTEGER NOT NULL, " +
                        "seat2Score INTEGER NOT NULL, seat3Score INTEGER NOT NULL, PRIMARY KEY(sessionId), " +
                        "FOREIGN KEY(sessionId) REFERENCES lanzhou_mahjong_formal_creations(sessionId) " +
                        "ON UPDATE NO ACTION ON DELETE NO ACTION)",
                )
            }
        }

        internal val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lanzhou_mahjong_terminal_receipts ADD COLUMN archiveMark INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) = createFangqiAutoTable(db)
        }

        internal val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(LanzhouMahjongAutoDao.CREATE_SQL)
        }

        internal val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) = migrateFangqiAutoOpening(db)
        }

        internal val MIGRATION_30_31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) = migrateFangqiAutoSeries(db)
        }

        internal val MIGRATION_31_32 = object : Migration(31, 32) {
            override fun migrate(db: SupportSQLiteDatabase) = createLanzhouMahjongAutoArchiveTable(db)
        }

        internal val MIGRATION_32_33 = object : Migration(32, 33) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lanzhou_mahjong_auto ADD COLUMN seriesLimit INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lanzhou_mahjong_auto ADD COLUMN seriesRound INTEGER NOT NULL DEFAULT 1")
            }
        }

        internal val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) = createTigerGoatEndgameProgressTable(db)
        }

        internal val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) = createLanzhouMahjongEndgameProgressTable(db)
        }

        @Volatile
        private var instance: MocsDatabase? = null

        fun getInstance(context: Context): MocsDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MocsDatabase::class.java,
                    DATABASE_NAME,
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20,
                        MIGRATION_20_21,
                        MIGRATION_21_22,
                        MIGRATION_22_23,
                        MIGRATION_23_24,
                        MIGRATION_24_25,
                        MIGRATION_25_26,
                        MIGRATION_26_27,
                        MIGRATION_27_28,
                        MIGRATION_28_29,
                        MIGRATION_29_30,
                        MIGRATION_30_31,
                        MIGRATION_31_32,
                        MIGRATION_32_33,
                        MIGRATION_33_34,
                        MIGRATION_34_35,
                    )
                    .build()
                    .also { instance = it }
            }

        private const val DATABASE_NAME = "master-of-chess-strategy.db"
    }
}
