package com.masterofchessstrategy.games.lanzhou_fangqi.endgame

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiAction
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiPoint
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.RoomFangqiLearningStore
import com.masterofchessstrategy.games.lanzhou_mahjong.data.withOwnedLanzhouDatabase
import com.masterofchessstrategy.ui.GoLocalDataCheckActivity
import com.masterofchessstrategy.ui.HOME_LANZHOU_TRADITIONAL_TAG
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FangqiEndgameInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()

    @Test fun productionDailyKeepsTheFirstPuzzleAfterClearAndReentry() = runBlocking {
        val database = compose.activity.ownedDatabase
        val databaseName = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        try {
            val dao = database.fangqiLearningProgressDao()
            val store = RoomFangqiLearningStore(database, dao)
            compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
            val entry = compose.onNodeWithTag("lanzhou_fangqi_endgame")
            entry.performScrollTo().performClick()
            awaitText("已通关 0 / 3")
            val daily = compose.onNodeWithTag("fangqi_endgame_daily")
            daily.performScrollTo().performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithTag("fangqi_endgame_daily_date").fetchSemanticsNodes().isNotEmpty()
            }
            val choice = checkNotNull(store.load().dailyEndgame)
            assertEquals(LocalDate.now(), choice.date)
            assertEquals("lfq-endgame-seal-01", choice.puzzleId)
            awaitText("每日挑战 · ${choice.date}")
            capture("fangqi-endgame-daily-start")
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            val firstRows = dao.readAll()
            assertEquals(2, firstRows.size)
            capture("fangqi-endgame-daily-clear")
            compose.onNodeWithTag("fangqi_endgame_back").performScrollTo().performClick()
            awaitText("已通关 1 / 3")
            compose.onNodeWithTag("fangqi_endgame_leave").performScrollTo().performClick()
            entry.performScrollTo().performClick()
            daily.performScrollTo().performClick()
            awaitText("封锁两枚黑子")
            awaitText("每日挑战 · ${choice.date}")
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            assertEquals(firstRows, dao.readAll())
            assertTrue(database.gameRecordDao().listAll().isEmpty())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
            assertTrue(context.deleteDatabase(databaseName))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun productionMainlineUnlocksWithNativeWinsAndKeepsFirstCompletionAfterReopen() = runBlocking {
        val database = compose.activity.ownedDatabase
        val databaseName = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        try {
            val dao = database.fangqiLearningProgressDao()
            val sql = database.openHelper.writableDatabase
            compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
            val entry = compose.onNodeWithTag("lanzhou_fangqi_endgame")
            entry.performScrollTo().performClick()
            awaitText("已通关 0 / 3")
            val first = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-seal-01")
            val second = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-reform-01")
            val third = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-capture-block-01")
            val captureTheme = compose.onNodeWithTag("fangqi_endgame_theme_choose_capture")
            val allThemes = compose.onNodeWithTag("fangqi_endgame_theme_all")
            val random = compose.onNodeWithTag("fangqi_endgame_random")
            captureTheme.performScrollTo().performClick()
            third.performScrollTo().assertIsNotEnabled()
            first.assertDoesNotExist()
            random.performScrollTo().assertIsNotEnabled()
            allThemes.performScrollTo().performClick()
            second.assertIsNotEnabled()
            first.performScrollTo().performClick()
            tap(4, 4)
            tap(4, 3)
            awaitText("本回合未能获胜，请重试")
            assertTrue(dao.readAll().isEmpty())
            compose.onNodeWithTag("fangqi_endgame_restart").performScrollTo().performClick()
            sql.execSQL("CREATE TRIGGER qa_fangqi_endgame_failure BEFORE INSERT ON fangqi_learning_progress " +
                "BEGIN SELECT RAISE(ABORT, 'owned test'); END")
            try {
                tap(0, 3)
                tap(0, 2)
                awaitText("通关进度保存失败")
                assertTrue(dao.readAll().isEmpty())
            } finally {
                sql.execSQL("DROP TRIGGER qa_fangqi_endgame_failure")
            }
            compose.onNodeWithTag("fangqi_endgame_retry_save").performScrollTo().performClick()
            awaitText("本题已通关")
            val original = dao.readAll().single()
            compose.onNodeWithTag("fangqi_endgame_back").performScrollTo().performClick()
            second.assertIsEnabled().performScrollTo().performClick()
            tap(1, 1)
            tap(1, 0)
            awaitText("红方待吃 1 子")
            capture("fangqi-endgame-form-square")
            tap(5, 4)
            awaitText("本题已通关")
            capture("fangqi-endgame-captured")
            compose.onNodeWithTag("fangqi_endgame_back").performScrollTo().performClick()

            captureTheme.performScrollTo().performClick()
            third.performScrollTo().assertIsEnabled()
            random.performScrollTo().assertIsEnabled().performClick()
            awaitText("吃子兼封路")
            tap(3, 4)
            tap(3, 3)
            awaitText("红方待吃 1 子")
            tap(6, 6)
            awaitText("本回合未能获胜，请重试")
            assertEquals(2, dao.readAll().size)
            compose.onNodeWithTag("fangqi_endgame_restart").performScrollTo().performClick()
            tap(3, 4)
            tap(3, 3)
            awaitText("红方待吃 1 子")
            capture("fangqi-endgame-choose-capture")
            tap(4, 2)
            awaitText("本题已通关")
            capture("fangqi-endgame-capture-block-win")
            compose.onNodeWithTag("fangqi_endgame_back").performScrollTo().performClick()
            first.assertDoesNotExist()
            awaitText("已通关 3 / 3")
            compose.onNodeWithTag("fangqi_endgame_leave").performScrollTo().performClick()
            entry.performScrollTo().performClick()
            awaitText("已通关 3 / 3")
            allThemes.performScrollTo().performClick()
            first.performScrollTo().performClick()
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            val rows = dao.readAll()
            assertEquals(3, rows.size)
            assertEquals(original, rows.single { it.contentKey == original.contentKey })
            assertTrue(database.gameRecordDao().listAll().isEmpty())
            val adapter = FangqiLearningBackupAdapter()
            val snapshot = adapter.decode(adapter.read(database).single())
            assertEquals(rows, snapshot.rows)
            assertFalse(snapshot.tutorialComplete)
            assertTrue(snapshot.completedPractices.isEmpty())
        } finally {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
            assertTrue(context.deleteDatabase(databaseName))
            assertTrue(legacyDirectory.delete())
        }
    }

    private fun tap(x: Int, y: Int) = compose.onNodeWithTag("lanzhou_fangqi_point_${x}_$y").performClick()

    private fun awaitText(text: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun capture(name: String) {
        val token = InstrumentationRegistry.getArguments().getString("mocsVisualToken") ?: return
        require(token.matches(Regex("qa-[a-f0-9]{32}")))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(requireNotNull(context.getExternalFilesDir(null)), "mocs-visual/$token")
        check(folder.isDirectory || folder.mkdirs())
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(folder, "$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }
}

class FangqiEndgameAdmissionInstrumentedTest {
    @Test fun nativeExhaustionFindsExactlyOneWinningMovePerSeedAndRejectsSwappedOrSkippedCompletions() =
        withOwnedLanzhouDatabase { fixture ->
            val (seal, reform, captureBlock) = FangqiEndgameContent.puzzles
            val (sealingLine, sealingHistory) = winningLine(seal)
            val (reformingLine, reformingHistory) = winningLine(reform)
            val (captureBlockLine, captureBlockHistory) = winningLine(captureBlock)
            assertEquals(listOf(FangqiAction.Move(FangqiPoint(0, 3), FangqiPoint(0, 2))), sealingLine)
            assertEquals(listOf(FangqiAction.Move(FangqiPoint(1, 1), FangqiPoint(1, 0)),
                FangqiAction.Capture(FangqiPoint(5, 4))), reformingLine)
            assertEquals(listOf(FangqiAction.Move(FangqiPoint(3, 4), FangqiPoint(3, 3)),
                FangqiAction.Capture(FangqiPoint(4, 2))), captureBlockLine)
            val store = RoomFangqiLearningStore(fixture.db, fixture.db.fangqiLearningProgressDao())
            assertTrue(runCatching { store.completeEndgame(reform.id, reformingHistory) }.exceptionOrNull() is IOException)
            assertTrue(runCatching {
                store.completeEndgame(captureBlock.id, captureBlockHistory)
            }.exceptionOrNull() is IOException)
            assertTrue(runCatching { store.completeEndgame(seal.id, reformingHistory) }.exceptionOrNull() is IOException)
            val seed = seal.open().use { it.serialize() }
            assertTrue(runCatching { store.completeEndgame(seal.id, seed) }.exceptionOrNull() is IOException)
            assertTrue(store.load().rows.isEmpty())
            val first = store.completeEndgame(seal.id, sealingHistory).rows.single()
            assertEquals(first, store.completeEndgame(seal.id, sealingHistory).rows.single())
            assertEquals(setOf(seal.id, reform.id), store.completeEndgame(reform.id, reformingHistory).completedEndgames)
            assertEquals(setOf(seal.id, reform.id, captureBlock.id),
                store.completeEndgame(captureBlock.id, captureBlockHistory).completedEndgames)
        }

    private fun winningLine(puzzle: FangqiEndgame): Pair<List<FangqiAction>, ByteArray> = puzzle.open().use { session ->
        val before = session.serialize()
        session.legalActions().filterIsInstance<FangqiAction.Move>().flatMap { move ->
            assertTrue(session.restore(before))
            assertTrue(session.apply(move).accepted)
            when (session.snapshot().result) {
                GameResult.FIRST_PLAYER_WIN -> listOf(listOf(move) to session.serialize())
                GameResult.SECOND_PLAYER_WIN, GameResult.DRAW -> emptyList()
                GameResult.ONGOING -> {
                    // The three seeds allow at most one capture per move. Explore each legal target.
                    assertTrue(session.snapshot().pendingCaptures <= 1)
                    val afterMove = session.serialize()
                    session.legalActions().filterIsInstance<FangqiAction.Capture>().mapNotNull { capture ->
                        assertTrue(session.restore(afterMove))
                        assertTrue(session.apply(capture).accepted)
                        if (session.snapshot().result == GameResult.FIRST_PLAYER_WIN) {
                            listOf(move, capture) to session.serialize()
                        } else null
                    }
                }
            }
        }.single()
    }
}
