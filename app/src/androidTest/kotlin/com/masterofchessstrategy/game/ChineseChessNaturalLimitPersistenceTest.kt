package com.masterofchessstrategy.game

import android.os.SystemClock
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.RoomCompletedGameSessionRepository
import com.masterofchessstrategy.endgame.ChineseChessEndgamePackParser
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Real JNI claim, transactional Room failure/retry, then a new database and ViewModel. */
@RunWith(AndroidJUnit4::class)
class ChineseChessNaturalLimitPersistenceTest {
    @Test fun reviewedDrawSurvivesFailedWriteRetryAndDatabaseReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "natural-limit-${UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, MocsDatabase::class.java, dbName).build()
        var firstEngine: NativeChineseChessEngine? = null
        var restoredEngine: NativeChineseChessEngine? = null
        try {
            val pack = ChineseChessEndgamePackParser.loadBundled(context.assets)
            val engine = preparedNaturalLimitGame().also { firstEngine = it }
            val game = ChineseChessGameViewModel(
                sessionRepository = RoomCompletedGameSessionRepository(database, pack),
                engineFactory = { engine },
            )
            await { !game.uiState.isRestoring && !game.uiState.isPersisting }
            assertTrue(game.uiState.canClaimNaturalLimit)
            val before = requireNotNull(database.activeGameDao().find(GameType.CHINESE_CHESS.code))
            database.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_natural_limit BEFORE INSERT ON active_games " +
                    "BEGIN SELECT RAISE(ABORT, 'injected natural-limit write failure'); END",
            )

            game.claimNaturalLimit()
            await { game.uiState.hasUncommittedResult && !game.uiState.isPersisting }
            assertEquals(GameResult.DRAW, game.uiState.result)
            assertEquals(before, database.activeGameDao().find(GameType.CHINESE_CHESS.code))
            assertTrue(database.gameRecordDao().listAll().isEmpty())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())

            database.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_natural_limit")
            game.retryTerminalSave()
            await { !game.uiState.isPersisting && !game.uiState.hasUncommittedResult }
            val saved = requireNotNull(database.activeGameDao().find(GameType.CHINESE_CHESS.code))
            assertEquals(3, saved.resultOverrideCode)
            assertEquals(1, database.gameRecordDao().listAll().size)
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
            database.close()

            database = Room.databaseBuilder(context, MocsDatabase::class.java, dbName).build()
            restoredEngine = NativeChineseChessEngine()
            val restored = ChineseChessGameViewModel(
                sessionRepository = RoomCompletedGameSessionRepository(database, pack),
                engineFactory = { requireNotNull(restoredEngine) },
            )
            await { !restored.uiState.isRestoring && !restored.uiState.isPersisting }
            assertEquals(GameResult.DRAW, restored.uiState.result)
            assertFalse(restored.uiState.canClaimNaturalLimit)
            assertEquals(saved.sessionId, database.gameRecordDao().listAll().single().recordId)
            assertEquals(1, database.gameRecordDao().listAll().size)
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            firstEngine?.close()
            restoredEngine?.close()
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test fun firstFalseClaimPenaltyAndSecondClaimLossSurviveDatabaseReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "natural-limit-false-${UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, MocsDatabase::class.java, dbName).build()
        val pack = ChineseChessEndgamePackParser.loadBundled(context.assets)
        var now = 1_000L
        var firstEngine: NativeChineseChessEngine? = null
        var restoredEngine: NativeChineseChessEngine? = null
        try {
            firstEngine = NativeChineseChessEngine()
            val game = ChineseChessGameViewModel(
                sessionRepository = RoomCompletedGameSessionRepository(database, pack),
                nowEpochMillis = { now },
                initialTimeControlMinutes = 10,
                clockTickIntervalMillis = null,
                engineFactory = { requireNotNull(firstEngine) },
            )
            await { !game.uiState.isRestoring && !game.uiState.isPersisting }
            assertTrue(game.uiState.canClaimNaturalLimit)
            now += 10_000L
            game.claimNaturalLimit()
            await { !game.uiState.isPersisting }
            assertEquals(GameResult.ONGOING, game.uiState.result)
            assertEquals(290_000L, game.uiState.redRemainingMillis)
            assertTrue(database.gameRecordDao().listAll().isEmpty())
            firstEngine.close()
            firstEngine = null
            database.close()

            database = Room.databaseBuilder(context, MocsDatabase::class.java, dbName).build()
            restoredEngine = NativeChineseChessEngine()
            val restored = ChineseChessGameViewModel(
                sessionRepository = RoomCompletedGameSessionRepository(database, pack),
                nowEpochMillis = { now },
                initialTimeControlMinutes = 10,
                clockTickIntervalMillis = null,
                engineFactory = { requireNotNull(restoredEngine) },
            )
            await { !restored.uiState.isRestoring && !restored.uiState.isPersisting }
            assertEquals(GameResult.ONGOING, restored.uiState.result)
            assertEquals(290_000L, restored.uiState.redRemainingMillis)
            assertTrue(restored.uiState.canClaimNaturalLimit)
            restored.claimNaturalLimit()
            await { !restored.uiState.isPersisting && restored.uiState.result == GameResult.SECOND_PLAYER_WIN }
            assertEquals(2, database.activeGameDao().find(GameType.CHINESE_CHESS.code)?.resultOverrideCode)
            assertEquals(1, database.gameRecordDao().listAll().size)
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            firstEngine?.close()
            restoredEngine?.close()
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000L
        while (!condition() && SystemClock.uptimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            SystemClock.sleep(50L)
        }
        assertTrue("Timed out waiting for Room/ViewModel operation", condition())
    }
}
