package com.masterofchessstrategy.games.lanzhou_fangqi.endgame

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.R
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiAction
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiPoint
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiRejection
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSide
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.NativeLanzhouFangqiSession
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningCatalog
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLearningProgressEntity
import com.masterofchessstrategy.games.lanzhou_fangqi.data.RoomFangqiLearningStore
import com.masterofchessstrategy.games.lanzhou_mahjong.data.withOwnedLanzhouDatabase
import com.masterofchessstrategy.ui.GoLocalDataCheckActivity
import com.masterofchessstrategy.ui.HOME_LANZHOU_TRADITIONAL_TAG
import com.masterofchessstrategy.ui.HOME_PROFILE_TAG
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private data class RebuildCase(
    val id: String, val first: FangqiAction.Move, val reply: FangqiAction.Move,
    val wrong: FangqiAction.Move, val choices: Int,
)

private fun step(x: Int, y: Int, tx: Int, ty: Int) = FangqiAction.Move(FangqiPoint(x, y), FangqiPoint(tx, ty))

private val rebuilds = listOf(
    RebuildCase("lfq-endgame-rebuild-corner", step(5, 1, 4, 1), step(4, 0, 3, 0), step(5, 1, 5, 2), 3),
    RebuildCase("lfq-endgame-rebuild-edge", step(6, 4, 6, 5), step(6, 6, 5, 6), step(4, 2, 3, 2), 14),
    RebuildCase("lfq-endgame-rebuild-center", step(0, 3, 0, 2), step(0, 1, 1, 1), step(3, 3, 4, 3), 11),
)

private data class CombinationCase(
    val id: String,
    val from: FangqiPoint,
    val to: FangqiPoint,
    val targets: List<FangqiPoint>,
    val decoy: FangqiPoint,
)

private val combinations = listOf(
    CombinationCase(
        "lfq-endgame-wide-pair-01", FangqiPoint(0, 6), FangqiPoint(1, 6),
        listOf(FangqiPoint(5, 6)), FangqiPoint(0, 0),
    ),
    CombinationCase(
        "lfq-endgame-double-pair-01", FangqiPoint(4, 2), FangqiPoint(5, 2),
        listOf(FangqiPoint(1, 1), FangqiPoint(3, 1)), FangqiPoint(6, 0),
    ),
    CombinationCase(
        "lfq-endgame-triple-seal-01", FangqiPoint(4, 4), FangqiPoint(4, 5),
        listOf(FangqiPoint(1, 0), FangqiPoint(1, 2), FangqiPoint(1, 3)), FangqiPoint(0, 6),
    ),
)

private val quadPair = CombinationCase(
    "lfq-endgame-quad-pair", FangqiPoint(2, 1), FangqiPoint(1, 1),
    listOf(FangqiPoint(6, 0), FangqiPoint(6, 3), FangqiPoint(3, 6), FangqiPoint(6, 6)), FangqiPoint(0, 0),
)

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
            awaitText("已通关 0 / 14")
            val daily = compose.onNodeWithTag("fangqi_endgame_daily")
            daily.performScrollTo().performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithTag("fangqi_endgame_daily_date").fetchSemanticsNodes().isNotEmpty()
            }
            val choice = checkNotNull(store.load().dailyEndgame)
            assertEquals(LocalDate.now(), choice.date)
            assertEquals("lfq-endgame-seal-01", choice.puzzleId)
            awaitText("每日挑战 · ${choice.date}")
            awaitText("残局奖励 0 星 · 0 分")
            capture("fangqi-endgame-daily-start")
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            awaitText("残局奖励 1 星 · 10 分")
            val firstRows = dao.readAll()
            assertEquals(2, firstRows.size)
            capture("fangqi-endgame-daily-clear")
            compose.onNodeWithTag("fangqi_endgame_back").performScrollTo().performClick()
            awaitText("已通关 1 / 14")
            compose.onNodeWithTag("fangqi_endgame_leave").performScrollTo().performClick()
            entry.performScrollTo().performClick()
            daily.performScrollTo().performClick()
            awaitText("封锁两枚黑子")
            awaitText("每日挑战 · ${choice.date}")
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            awaitText("残局奖励 1 星 · 10 分")
            val back = compose.onNodeWithTag("fangqi_endgame_back")
            back.performScrollTo().performClick()
            val first = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-seal-01")
            first.performScrollTo().performClick()
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            awaitText("残局奖励 1 星 · 10 分")
            back.performScrollTo().performClick()
            compose.onNodeWithTag("fangqi_endgame_theme_blockade").performScrollTo().performClick()
            first.performScrollTo().performClick()
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            awaitText("残局奖励 1 星 · 10 分")
            back.performScrollTo().performClick()
            compose.onNodeWithTag("fangqi_endgame_random").performScrollTo().performClick()
            awaitText("封锁两枚黑子")
            tap(0, 3)
            tap(0, 2)
            awaitText("本题已通关")
            awaitText("残局奖励 1 星 · 10 分")
            compose.onNodeWithTag("fangqi_endgame_rewards").performScrollTo()
            capture("fangqi-endgame-first-clear-reward")
            assertEquals(firstRows, dao.readAll())
            assertTrue(database.gameRecordDao().listAll().isEmpty())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
            back.performScrollTo().performClick()
            compose.onNodeWithTag("fangqi_endgame_leave").performScrollTo().performClick()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            awaitText(context.getString(R.string.profile_score, 10))
            compose.onNodeWithTag(HOME_PROFILE_TAG).performScrollTo().performClick()
            val profileRewards = context.getString(R.string.profile_total_rewards, 1, 10)
            awaitText(profileRewards)
            compose.onNodeWithText(profileRewards).performScrollTo()
            capture("fangqi-endgame-profile-reward")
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
            awaitText("已通关 0 / 14")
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
                awaitText("残局奖励 0 星 · 0 分")
                assertTrue(dao.readAll().isEmpty())
            } finally {
                sql.execSQL("DROP TRIGGER qa_fangqi_endgame_failure")
            }
            compose.onNodeWithTag("fangqi_endgame_retry_save").performScrollTo().performClick()
            awaitText("本题已通关")
            awaitText("残局奖励 1 星 · 10 分")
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
            awaitText("已通关 3 / 14")
            compose.onNodeWithTag("fangqi_endgame_leave").performScrollTo().performClick()
            entry.performScrollTo().performClick()
            awaitText("已通关 3 / 14")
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

    @Test fun productionDoubleSquareUnlocksAndRequiresTwoDecisiveCaptures() = runBlocking {
        val database = compose.activity.ownedDatabase
        val databaseName = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        try {
            val dao = database.fangqiLearningProgressDao()
            FangqiEndgameContent.puzzles.take(2).forEachIndexed { index, puzzle ->
                dao.insert(FangqiLearningProgressEntity(FangqiLearningCatalog.endgameKey(puzzle.id),
                    FangqiLearningCatalog.CONTENT_VERSION, index.toLong()))
            }
            compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_fangqi_endgame").performScrollTo().performClick()
            awaitText("已通关 2 / 14")
            val third = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-capture-block-01")
            val fourth = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-double-square-01")
            val back = compose.onNodeWithTag("fangqi_endgame_back")
            fourth.performScrollTo().assertIsNotEnabled()
            third.performScrollTo().performClick()
            tap(3, 4)
            tap(3, 3)
            tap(4, 2)
            awaitText("本题已通关")
            back.performScrollTo().performClick()
            fourth.performScrollTo().assertIsEnabled().performClick()
            tap(3, 4)
            tap(3, 3)
            awaitText("红方待吃 2 子")
            capture("fangqi-endgame-double-square-two")
            tap(6, 6)
            awaitText("红方待吃 1 子")
            tap(0, 5)
            awaitText("本回合未能获胜，请重试")
            assertEquals(3, dao.readAll().size)

            compose.onNodeWithTag("fangqi_endgame_restart").performScrollTo().performClick()
            tap(3, 4)
            tap(3, 3)
            tap(0, 5)
            awaitText("红方待吃 1 子")
            assertEquals(3, dao.readAll().size)
            capture("fangqi-endgame-double-square-one")
            tap(5, 0)
            awaitText("本题已通关")
            assertEquals(4, dao.readAll().size)
            capture("fangqi-endgame-double-square-win")
            back.performScrollTo().performClick()
            awaitText("已通关 4 / 14")
        } finally {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
            assertTrue(context.deleteDatabase(databaseName))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun productionHistoryPuzzleRejectsRepeatedMoveThenSavesTheBlockade() = runBlocking {
        val database = compose.activity.ownedDatabase
        val databaseName = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        try {
            val dao = database.fangqiLearningProgressDao()
            FangqiEndgameContent.puzzles.take(3).forEachIndexed { index, puzzle ->
                dao.insert(FangqiLearningProgressEntity(FangqiLearningCatalog.endgameKey(puzzle.id),
                    FangqiLearningCatalog.CONTENT_VERSION, index.toLong()))
            }
            compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_fangqi_endgame").performScrollTo().performClick()
            awaitText("已通关 3 / 14")
            val fourth = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-double-square-01")
            val fifth = compose.onNodeWithTag("fangqi_endgame_lfq-endgame-repetition-block-01")
            val back = compose.onNodeWithTag("fangqi_endgame_back")
            fifth.performScrollTo().assertIsNotEnabled()
            fourth.performScrollTo().performClick()
            touchPoint(3, 4)
            touchPoint(3, 3)
            touchPoint(0, 5)
            touchPoint(5, 0)
            awaitText("本题已通关")
            back.performScrollTo().performClick()
            fifth.performScrollTo().assertIsEnabled().performClick()

            awaitText("禁重封三子")
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val status = compose.onNodeWithTag("fangqi_endgame_status")
            val source = compose.onNodeWithTag("lanzhou_fangqi_point_6_3")
            val repeated = compose.onNodeWithTag("lanzhou_fangqi_point_5_3")
            val winning = compose.onNodeWithTag("lanzhou_fangqi_point_6_4")
            source.assertContentDescriptionEquals(context.getString(R.string.lanzhou_fangqi_point_label,
                7, 4, context.getString(R.string.lanzhou_fangqi_red_piece)))
            status.assertTextEquals("红方行棋")
            touchPoint(6, 3)
            source.assertIsSelected()
            repeated.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, ""))
            winning.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                context.getString(R.string.lanzhou_fangqi_legal_target)))
            touchPoint(5, 3)
            status.assertTextEquals("这一步会重复本题已出现的局面")
            source.assertIsSelected()
            assertEquals(4, dao.readAll().size)
            status.performScrollTo()
            capture("fangqi-endgame-repetition-rejected")
            touchPoint(6, 4)
            awaitText("本题已通关")
            awaitText("残局奖励 5 星 · 50 分")
            compose.onNodeWithTag("fangqi_endgame_rewards").performScrollTo()
            capture("fangqi-endgame-repetition-win")
            val rows = dao.readAll()
            assertEquals(5, rows.size)
            val adapter = FangqiLearningBackupAdapter()
            assertEquals(rows, adapter.decode(adapter.read(database).single()).rows)
            back.performScrollTo().performClick()
            awaitText("已通关 5 / 14")
        } finally {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
            assertTrue(context.deleteDatabase(databaseName))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun combinedBlockadesRequireExactCapturesBeforeAward() = runBlocking {
        val database = compose.activity.ownedDatabase
        val databaseName = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        try {
            val dao = database.fangqiLearningProgressDao()
            FangqiEndgameContent.puzzles.take(5).forEachIndexed { index, puzzle ->
                dao.insert(FangqiLearningProgressEntity(FangqiLearningCatalog.endgameKey(puzzle.id),
                    FangqiLearningCatalog.CONTENT_VERSION, index.toLong()))
            }
            compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_fangqi_endgame").performScrollTo().performClick()
            awaitText("已通关 5 / 14")
            val back = compose.onNodeWithTag("fangqi_endgame_back")
            val status = compose.onNodeWithTag("fangqi_endgame_status")
            fun touch(point: FangqiPoint) = touchPoint(point.x, point.y)
            suspend fun playCombination(level: Int, case: CombinationCase) {
                compose.onNodeWithTag("fangqi_endgame_${case.id}").performScrollTo().assertIsEnabled().performClick()
                touch(case.from)
                touch(case.to)
                awaitText("红方待吃 ${case.targets.size} 子")
                status.performScrollTo()
                capture("fangqi-combo-$level-pending")
                // 吃掉应留下的黑子，即使吃满本回合额度也不能计为完成。
                touch(case.decoy)
                case.targets.drop(1).forEach(::touch)
                awaitText("本回合未能获胜，请重试")
                assertEquals(level - 1, dao.readAll().size)
                compose.onNodeWithTag("fangqi_endgame_restart").performScrollTo().performClick()
                touch(case.from)
                touch(case.to)
                case.targets.forEachIndexed { taken, point ->
                    awaitText("红方待吃 ${case.targets.size - taken} 子")
                    assertEquals(level - 1, dao.readAll().size)
                    touch(point)
                }
                awaitText("本题已通关")
                awaitText("残局奖励 $level 星 · ${level * 10} 分")
                compose.onNodeWithTag("fangqi_endgame_rewards").performScrollTo()
                capture("fangqi-combo-$level-won")
                back.performScrollTo().performClick()
                awaitText("已通关 $level / 14")
            }
            combinations.forEachIndexed { index, case ->
                combinations.getOrNull(index + 1)?.let { next ->
                    compose.onNodeWithTag("fangqi_endgame_${next.id}").performScrollTo().assertIsNotEnabled()
                }
                playCombination(index + 6, case)
            }
            rebuilds.forEachIndexed { index, case ->
                val level = index + 9
                compose.onNodeWithTag("fangqi_endgame_${case.id}").performScrollTo().assertIsEnabled().performClick()
                touch(case.wrong.from)
                touch(case.wrong.to)
                awaitText("黑方仍有多种走法，请重试")
                compose.onNodeWithTag("fangqi_endgame_restart").performScrollTo().performClick()
                touch(case.first.from)
                touch(case.first.to)
                awaitText("黑方已应手，请回位成方")
                status.performScrollTo()
                capture("fangqi-rebuild-$level-reply")
                touch(case.first.to)
                touch(case.first.from)
                awaitText("红方待吃 1 子")
                assertEquals(level - 1, dao.readAll().size)
                touch(case.reply.to)
                awaitText("本题已通关")
                awaitText("残局奖励 $level 星 · ${level * 10} 分")
                compose.onNodeWithTag("fangqi_endgame_rewards").performScrollTo()
                capture("fangqi-rebuild-$level-won")
                back.performScrollTo().performClick()
                awaitText("已通关 $level / 14")
            }
            compose.onNodeWithTag("fangqi_endgame_lfq-endgame-history-corner").performScrollTo().performClick()
            touch(FangqiPoint(1, 1))
            touch(FangqiPoint(1, 0))
            awaitText("这一步会重复本题已出现的局面")
            compose.onNodeWithTag("fangqi_endgame_restart").performScrollTo().performClick()
            touch(FangqiPoint(1, 1))
            touch(FangqiPoint(0, 1))
            awaitText("黑方已应手，请封住退路")
            assertEquals(11, dao.readAll().size)
            status.performScrollTo()
            capture("fangqi-corner-reply")
            touch(FangqiPoint(0, 1))
            touch(FangqiPoint(1, 1))
            awaitText("本题已通关")
            awaitText("残局奖励 12 星 · 120 分")
            compose.onNodeWithTag("fangqi_endgame_rewards").performScrollTo()
            capture("fangqi-corner-won")
            back.performScrollTo().performClick()
            awaitText("已通关 12 / 14")
            compose.onNodeWithTag("fangqi_endgame_lfq-endgame-history-pair").performScrollTo().performClick()
            touch(FangqiPoint(3, 1))
            touch(FangqiPoint(2, 1))
            awaitText("黑方已应手，请封住退路")
            assertEquals(12, dao.readAll().size)
            status.performScrollTo()
            capture("fangqi-duo-reply")
            touch(FangqiPoint(2, 1))
            touch(FangqiPoint(3, 1))
            awaitText("本题已通关")
            awaitText("残局奖励 13 星 · 130 分")
            compose.onNodeWithTag("fangqi_endgame_rewards").performScrollTo()
            capture("fangqi-duo-won")
            back.performScrollTo().performClick()
            awaitText("已通关 13 / 14")
            playCombination(14, quadPair)
            val adapter = FangqiLearningBackupAdapter()
            val rows = dao.readAll()
            assertEquals(14, rows.size)
            assertEquals(rows, adapter.decode(adapter.read(database).single()).rows)
        } finally {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
            assertTrue(context.deleteDatabase(databaseName))
            assertTrue(legacyDirectory.delete())
        }
    }

    private fun tap(x: Int, y: Int) = compose.onNodeWithTag("lanzhou_fangqi_point_${x}_$y").performClick()

    private fun touchPoint(x: Int, y: Int) {
        compose.onNodeWithTag("lanzhou_fangqi_point_${x}_$y").performTouchInput { click(center) }
    }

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

    @Test fun nativeDoubleSquareAcceptsBothWinningOrdersAndRejectsEarlyOrWrongClear() =
        withOwnedLanzhouDatabase { fixture ->
            val puzzles = FangqiEndgameContent.puzzles.take(4)
            val new = puzzles.last()
            val move = FangqiAction.Move(FangqiPoint(3, 4), FangqiPoint(3, 3))
            val mobileLeft = FangqiAction.Capture(FangqiPoint(0, 5))
            val mobileTop = FangqiAction.Capture(FangqiPoint(5, 0))
            val blocked = FangqiAction.Capture(FangqiPoint(6, 6))
            val solved = winningLines(new).toMap()
            val forward = listOf(move, mobileLeft, mobileTop)
            val reverse = listOf(move, mobileTop, mobileLeft)
            assertEquals(setOf(forward, reverse), solved.keys)
            val store = RoomFangqiLearningStore(fixture.db, fixture.db.fangqiLearningProgressDao())
            assertTrue(runCatching { store.completeEndgame(new.id, solved.getValue(forward)) }.exceptionOrNull() is IOException)
            puzzles.dropLast(1).forEach { earlier ->
                store.completeEndgame(earlier.id, winningLine(earlier).second)
            }
            new.open().use { session ->
                assertTrue(session.apply(move).accepted)
                assertEquals(2, session.snapshot().pendingCaptures)
                assertTrue(session.apply(blocked).accepted)
                assertEquals(1, session.snapshot().pendingCaptures)
                assertTrue(runCatching { store.completeEndgame(new.id, session.serialize()) }.exceptionOrNull() is IOException)
                assertTrue(session.apply(mobileLeft).accepted)
                assertEquals(0, session.snapshot().pendingCaptures)
                assertEquals(GameResult.ONGOING, session.snapshot().result)
                assertTrue(runCatching { store.completeEndgame(new.id, session.serialize()) }.exceptionOrNull() is IOException)
            }
            assertEquals(3, store.load().completedEndgames.size)
            val completed = store.completeEndgame(new.id, solved.getValue(forward))
            assertEquals(puzzles.map { it.id }.toSet(), completed.completedEndgames)
            assertEquals(completed.rows, store.completeEndgame(new.id, solved.getValue(reverse)).rows)
        }

    @Test fun combinedBlockadesHaveExactlyTheAuthoredWinningSets() =
        withOwnedLanzhouDatabase { fixture ->
            val store = RoomFangqiLearningStore(fixture.db, fixture.db.fangqiLearningProgressDao())
            val puzzles = FangqiEndgameContent.puzzles
            assertEquals(combinations.map { it.id }, puzzles.drop(5).take(3).map { it.id })
            puzzles.take(5).forEach { earlier ->
                store.completeEndgame(earlier.id, winningLines(earlier).first().second)
            }
            combinations.forEachIndexed { index, case ->
                val puzzle = FangqiEndgameContent.requirePuzzle(case.id)
                val move = FangqiAction.Move(case.from, case.to)
                val solutions = winningLines(puzzle).toMap()
                // 每种吃子排列均应成立，不能出现第二个首着或不同的获胜吃子集合。
                val expectedOrders = (1..case.targets.size).fold(1) { n, i -> n * i }
                assertEquals(expectedOrders, solutions.size)
                puzzle.open().use { session ->
                    assertTrue(session.apply(move).accepted)
                    assertEquals(case.targets.size, session.snapshot().pendingCaptures)
                    assertTrue(runCatching {
                        store.completeEndgame(case.id, session.serialize())
                    }.exceptionOrNull() is IOException)
                }
                assertEquals(index + 5, store.load().completedEndgames.size)
                val expected = case.targets.map { FangqiAction.Capture(it) }.toSet()
                solutions.forEach { (line, history) ->
                    assertEquals(move, line.first())
                    assertEquals(case.targets.size + 1, line.size)
                    assertEquals(expected, line.drop(1).toSet())
                    puzzle.requireWin(history)
                }
                val first = store.completeEndgame(case.id, solutions.values.first())
                assertEquals(index + 6, first.completedEndgames.size)
                solutions.values.forEach { history ->
                    assertEquals(first.rows, store.completeEndgame(case.id, history).rows)
                }
            }
        }

    @Test fun endgameSoundsFollowAcceptedActionsIncludingForcedReplyAndFinalCapture() {
        val cues = mutableListOf<ChineseChessSoundCue>()
        FangqiEndgameContent.requirePuzzle(quadPair.id).open().use { session ->
            val turn = FangqiEndgameTurn(session, false)
            fun tap(point: FangqiPoint) = turn.tap(point) { cues += it }
            tap(quadPair.to)
            tap(quadPair.from)
            assertTrue(cues.isEmpty())
            tap(quadPair.to)
            tap(quadPair.to) // A red stone cannot be captured.
            assertEquals(listOf(ChineseChessSoundCue.MOVE), cues)
            quadPair.targets.forEach(::tap)
            tap(quadPair.from)
            assertEquals(listOf(ChineseChessSoundCue.MOVE) +
                List(3) { ChineseChessSoundCue.CAPTURE } + ChineseChessSoundCue.VICTORY, cues)
        }
        cues.clear()
        FangqiEndgameContent.requirePuzzle("lfq-endgame-rebuild-corner").open().use { session ->
            val turn = FangqiEndgameTurn(session, true)
            turn.tap(FangqiPoint(5, 1)) { cues += it }
            turn.tap(FangqiPoint(4, 1)) { cues += it }
            assertTrue(turn.replied)
            assertEquals(listOf(ChineseChessSoundCue.MOVE, ChineseChessSoundCue.MOVE), cues)
        }
    }

    @Test fun fourSquaresAllowEveryOrderOfExactlyFourTargets() {
        val puzzle = FangqiEndgameContent.requirePuzzle(quadPair.id)
        val move = FangqiAction.Move(quadPair.from, quadPair.to)
        puzzle.open().use { session ->
            assertEquals(33, session.legalActions().size)
            assertTrue(session.apply(move).accepted)
            quadPair.targets.forEachIndexed { taken, target ->
                assertEquals(4 - taken, session.snapshot().pendingCaptures)
                assertTrue(runCatching { puzzle.requireWin(session.serialize()) }.exceptionOrNull() is IOException)
                assertTrue(session.apply(FangqiAction.Capture(target)).accepted)
            }
        }
        val solutions = winningLines(puzzle).toMap()
        assertEquals(24, solutions.size)
        val expected = quadPair.targets.map { FangqiAction.Capture(it) }.toSet()
        solutions.forEach { (line, history) ->
            assertEquals(move, line.first())
            assertEquals(5, line.size)
            assertEquals(expected, line.drop(1).toSet())
            puzzle.requireWin(history)
        }
    }

    @Test fun rebuildingRequiresForcedBlackReplyAndAnActualCapture() {
        assertEquals(rebuilds.map { it.id }, FangqiEndgameContent.puzzles.drop(8).take(3).map { it.id })
        for (case in rebuilds) {
            val puzzle = FangqiEndgameContent.requirePuzzle(case.id)
            puzzle.open().use { session ->
                val start = session.serialize()
                val choices = session.legalActions()
                assertEquals(case.choices, choices.size)
                val forced = choices.filter { first ->
                    assertTrue(session.restore(start))
                    assertTrue(session.apply(first).accepted)
                    assertEquals(GameResult.ONGOING, session.snapshot().result)
                    assertEquals(FangqiSide.BLACK, session.snapshot().currentPlayer)
                    session.legalActions().size == 1
                }
                assertEquals(listOf(case.first), forced)
                for (first in listOf(case.first, case.wrong)) {
                    assertTrue(session.restore(start))
                    assertTrue(session.apply(first).accepted)
                    assertTrue(case.reply in session.legalActions())
                    assertTrue(session.apply(case.reply).accepted)
                    val back = FangqiAction.Move(first.to, first.from)
                    assertTrue(session.apply(back).accepted)
                    assertEquals(1, session.snapshot().pendingCaptures)
                    assertTrue(runCatching { puzzle.requireWin(session.serialize()) }.exceptionOrNull() is IOException)
                    assertTrue(session.apply(FangqiAction.Capture(case.reply.to)).accepted)
                    assertEquals(GameResult.FIRST_PLAYER_WIN, session.snapshot().result)
                    val history = session.serialize()
                    if (first == case.first) puzzle.requireWin(history)
                    else assertTrue(runCatching { puzzle.requireWin(history) }.exceptionOrNull() is IOException)
                    assertTrue(runCatching { FangqiEndgameContent.puzzles.first().requireWin(history) }
                        .exceptionOrNull() is IOException)
                }
            }
        }
    }

    private fun winningLine(puzzle: FangqiEndgame) = winningLines(puzzle).single()

    private fun winningLines(puzzle: FangqiEndgame): List<Pair<List<FangqiAction>, ByteArray>> = puzzle.open().use { session ->
        val before = session.serialize()
        session.legalActions().filterIsInstance<FangqiAction.Move>().flatMap { move ->
            assertTrue(session.restore(before))
            assertTrue(session.apply(move).accepted)
            finishingCaptures(session, listOf(move))
        }
    }

    @Test fun cornerBlockadeRequiresHistoryAndOnlyOneBlackReply() {
        verifyBlockade("corner", step(1, 1, 1, 0), step(1, 1, 0, 1), step(0, 0, 1, 0), 7, 12)
        verifyBlockade("pair", step(1, 0, 1, 1), step(3, 1, 2, 1), step(2, 0, 3, 0), 9, 17)
    }

    private fun verifyBlockade(
        suffix: String, banned: FangqiAction.Move, winning: FangqiAction.Move,
        forced: FangqiAction.Move, choiceCount: Int, branchCount: Int,
    ) {
        val puzzle = FangqiEndgameContent.requirePuzzle("lfq-endgame-history-$suffix")
        puzzle.open().use { session ->
            val start = session.serialize()
            assertEquals(FangqiRejection.REPEATED_POSITION, session.apply(banned).rejection)
            assertTrue(start.contentEquals(session.serialize()))
            val choices = session.legalActions()
            assertEquals(choiceCount, choices.size)
            var branches = 0
            val forcedWins = choices.filter { first ->
                assertTrue(session.restore(start))
                assertTrue(session.apply(first).accepted)
                assertEquals(GameResult.ONGOING, session.snapshot().result)
                val afterFirst = session.serialize()
                val replies = session.legalActions()
                assertTrue(replies.isNotEmpty())
                val results = replies.map { reply ->
                    branches++
                    assertTrue(session.restore(afterFirst))
                    assertTrue(session.apply(reply).accepted)
                    val afterReply = session.serialize()
                    val wins = session.legalActions().filter winning@{ last ->
                        assertTrue(session.restore(afterReply))
                        assertTrue(session.apply(last).accepted)
                        if (session.snapshot().result != GameResult.FIRST_PLAYER_WIN) return@winning false
                        if (replies.size == 1) {
                            assertEquals(forced, reply)
                            assertEquals(FangqiAction.Move(winning.to, winning.from), last)
                            puzzle.requireWin(session.serialize())
                            // 去掉历史，黑方可以退回，终局随之消失。
                            NativeLanzhouFangqiSession.fromPosition(session.snapshot().board, FangqiSide.BLACK).use {
                                assertEquals(listOf(FangqiAction.Move(forced.to, forced.from)), it.legalActions())
                            }
                        } else {
                            assertTrue(runCatching { puzzle.requireWin(session.serialize()) }.exceptionOrNull() is IOException)
                        }
                        true
                    }
                    wins.isNotEmpty()
                }
                results.all { it }
            }
            assertEquals(branchCount, branches)
            assertEquals(listOf(winning), forcedWins)
        }
    }

    @Test fun nativeHistoryPuzzleRejectsRepetitionAndRequiresTheAuthoredHistoryForAWin() {
        val puzzle = FangqiEndgameContent.requirePuzzle("lfq-endgame-repetition-block-01")
        val repeated = FangqiAction.Move(FangqiPoint(6, 3), FangqiPoint(5, 3))
        val seal = FangqiAction.Move(FangqiPoint(6, 3), FangqiPoint(6, 4))
        puzzle.open().use { session ->
            val before = session.serialize()
            val position = session.snapshot()
            assertFalse(repeated in session.legalActions())
            assertEquals(FangqiRejection.REPEATED_POSITION, session.apply(repeated).rejection)
            assertTrue(before.contentEquals(session.serialize()))
            assertEquals(position, session.snapshot())
            assertEquals(listOf(seal), winningLine(puzzle).first)
            assertTrue(session.apply(seal).accepted)
            assertEquals(GameResult.FIRST_PLAYER_WIN, session.snapshot().result)
            assertEquals(3, session.snapshot().board.count { it == FangqiSide.BLACK.pieceCode })
            puzzle.requireWin(session.serialize())

            NativeLanzhouFangqiSession.fromPosition(position.board, FangqiSide.RED).use { fromBoardOnly ->
                assertTrue(repeated in fromBoardOnly.legalActions())
                assertTrue(fromBoardOnly.apply(seal).accepted)
                assertEquals(GameResult.FIRST_PLAYER_WIN, fromBoardOnly.snapshot().result)
                assertTrue(runCatching { puzzle.requireWin(fromBoardOnly.serialize()) }.exceptionOrNull() is IOException)
            }
        }
    }

    private fun finishingCaptures(
        session: NativeLanzhouFangqiSession,
        line: List<FangqiAction>,
    ): List<Pair<List<FangqiAction>, ByteArray>> {
        val snapshot = session.snapshot()
        if (snapshot.result == GameResult.FIRST_PLAYER_WIN) return listOf(line to session.serialize())
        if (snapshot.pendingCaptures == 0) return emptyList()
        assertTrue(snapshot.pendingCaptures <= 4)
        val before = session.serialize()
        return session.legalActions().filterIsInstance<FangqiAction.Capture>().flatMap { capture ->
            assertTrue(session.restore(before))
            assertTrue(session.apply(capture).accepted)
            finishingCaptures(session, line + capture)
        }
    }
}
