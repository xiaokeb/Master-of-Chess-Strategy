package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongMeld
import com.masterofchessstrategy.engine.LanzhouMahjongMeldKind
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningProgressEntity
import com.masterofchessstrategy.games.lanzhou_mahjong.data.withOwnedLanzhouDatabase
import com.masterofchessstrategy.ui.GoLocalDataCheckActivity
import com.masterofchessstrategy.ui.HOME_PROFILE_TAG
import java.io.File
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LanzhouMahjongEndgameInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()

    @Test fun dailyOpensOutsideThemePersistsBeforePlayAndSharesFirstClear() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        try {
            compose.onNodeWithText("兰州麻将").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().performClick()
            awaitTag("daily")
            click("theme_ready")
            node("random").performScrollTo().assertIsNotEnabled()
            val sql = database.openHelper.writableDatabase
            sql.execSQL("CREATE TRIGGER qa_lz_daily_failure BEFORE INSERT ON lanzhou_mahjong_endgame_progress " +
                "BEGIN SELECT RAISE(ABORT, 'owned daily test'); END")
            try {
                click("daily")
                awaitTag("daily_error")
                node("daily_date").assertDoesNotExist()
                assertTrue(dao.readBoundedRows().isEmpty())
            } finally {
                sql.execSQL("DROP TRIGGER qa_lz_daily_failure")
            }
            click("daily")
            awaitTag("daily_date")
            val selected = LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload)
            val daily = checkNotNull(selected.daily)
            assertEquals(0, selected.completed)
            assertEquals(LanzhouMahjongEndgame.DISCARD_WIN, daily.puzzle)
            node("daily_date").performScrollTo().assertTextEquals("每日挑战 · ${daily.date}")
            capture("lanzhou-endgame-daily-open")
            click("win")
            awaitTag("complete")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 1 星 · 10 分")
            capture("lanzhou-endgame-daily-win")
            val saved = dao.readBoundedRows().single().payload
            assertEquals(selected.copy(completed = 1), LanzhouMahjongEndgameProgressCodec.decode(saved))
            click("back")
            node("theme_ready").performScrollTo().assertIsSelected()
            click("daily")
            awaitTag("daily_date")
            click("win")
            awaitTag("complete")
            assertArrayEquals(saved, dao.readBoundedRows().single().payload)
            click("back")
            click("theme_all")
            node("discard-win").performScrollTo().assertTextEquals("1. 接住南家弃牌 · 已通关")
            node("seven-pairs").performScrollTo().assertIsEnabled()
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun addedKongAndReadyLockUnlockSuccessivelyThroughTileTouches() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        fun choose(index: Int) {
            node("hand_$index").performScrollTo().assertIsDisplayed().performTouchInput { click(center) }
            node("discard").performScrollTo().assertIsEnabled().performTouchInput { click(center) }
        }
        try {
            dao.save(LanzhouMahjongEndgameProgressRow(0, LanzhouMahjongEndgameProgressCodec.encode(LanzhouMahjongEndgameProgress(3))))
            compose.onNodeWithText("兰州麻将").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().performClick()
            awaitTag("added-kong")
            node("ready-win").performScrollTo().assertIsNotEnabled()
            click("added-kong")
            node("local_meld").performScrollTo().assertTextEquals("东家碰牌 4筒")
            choose(0)
            awaitTag("missed")
            assertEquals(3, LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed)
            click("replay")
            choose(9)
            awaitTag("replacement")
            node("scores").performScrollTo().assertTextEquals("东家 3 · 南家 -1 · 西家 -1 · 北家 -1")
            capture("lanzhou-endgame-added-kong")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 15 · 南家 -5 · 西家 -5 · 北家 -5")
            node("payment").performScrollTo().assertTextEquals("杠上开花，共 1 番\n胡牌收 12 分（三家各付 4 分），另计杠分 3 分")
            capture("lanzhou-endgame-added-win")
            click("back")
            node("ready-win").performScrollTo().assertIsEnabled()
            click("ready-win")
            choose(13)
            node("turn").performScrollTo().assertTextEquals("已报听，刚摸到2筒，只能原张打出")
            capture("lanzhou-endgame-ready-locked")
            choose(0)
            awaitTag("missed")
            assertEquals(4, LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed)
            click("replay")
            choose(13)
            choose(13)
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 12 · 南家 -4 · 西家 -4 · 北家 -4")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 5 星 · 50 分")
            capture("lanzhou-endgame-ready-win")
            assertEquals(5, LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed)
            click("back")
            click("concealed-kong")
            node("discard").performScrollTo().assertTextEquals("确认暗杠")
            capture("lanzhou-endgame-concealed-hand")
            choose(0)
            awaitTag("missed")
            assertEquals(5, LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed)
            click("replay")
            choose(7)
            awaitTag("replacement")
            node("local_meld").performScrollTo().assertTextEquals("东家暗杠 1筒")
            node("scores").performScrollTo().assertTextEquals("东家 6 · 南家 -2 · 西家 -2 · 北家 -2")
            capture("lanzhou-endgame-concealed-kong")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 18 · 南家 -6 · 西家 -6 · 北家 -6")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 6 星 · 60 分")
            node("payment").performScrollTo().assertTextEquals("杠上开花，共 1 番\n胡牌收 12 分（三家各付 4 分），另计杠分 6 分")
            capture("lanzhou-endgame-concealed-win")
            assertEquals(6, LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed)
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun lastTileRequiresConfirmationAndPreservesProgressOnPass() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        suspend fun completed() = LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed
        fun choose(index: Int) {
            node("hand_$index").performScrollTo().performTouchInput { click(center) }
            click("discard")
        }
        try {
            dao.save(LanzhouMahjongEndgameProgressRow(0, LanzhouMahjongEndgameProgressCodec.encode(LanzhouMahjongEndgameProgress(14))))
            compose.onNodeWithText("兰州麻将").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().performClick()
            awaitTag("theme_last-tile")
            click("theme_last-tile")
            node("last-claim").assertIsNotEnabled()
            click("random")
            node("wall").performScrollTo().assertTextEquals("牌墙余牌 4 张")
            capture("last-four")
            choose(0)
            awaitTag("missed")
            click("replay")
            choose(13)
            node("wall").performScrollTo().assertTextEquals("牌墙余牌 0 张")
            node("turn").performScrollTo().assertTextEquals("东家摸到末张七条")
            assertEquals(14, completed())
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 48 · 南家 -16 · 西家 -16 · 北家 -16")
            node("payment").performScrollTo().assertTextEquals("报听、七对、捉老鼠，共 3 番\n胡牌收 48 分（三家各付 16 分）")
            capture("last-pairs")
            click("back")
            click("last-claim")
            node("wall").performScrollTo().assertTextEquals("牌墙余牌 1 张")
            choose(13)
            node("wall").performScrollTo().assertTextEquals("牌墙余牌 0 张")
            node("win").performScrollTo().assertIsDisplayed()
            capture("last-offer")
            click("pass")
            awaitTag("missed")
            node("payment").assertDoesNotExist()
            assertEquals(15, completed())
            click("replay")
            choose(13)
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 12 · 南家 -12 · 西家 0 · 北家 0")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 16 星 · 160 分")
            node("payment").performScrollTo().assertTextEquals("报听、捉老鼠，共 2 番\n胡牌收 12 分（南家付 12 分）")
            capture("last-claim")
            assertEquals(16, completed())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun readyClaimNeedsConfirmationAndOnlySouthPays() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        suspend fun completed() = LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed
        fun choose(index: Int) {
            node("hand_$index").performScrollTo().performTouchInput { click(center) }
            click("discard")
        }
        try {
            dao.save(LanzhouMahjongEndgameProgressRow(0, LanzhouMahjongEndgameProgressCodec.encode(LanzhouMahjongEndgameProgress(9))))
            compose.onNodeWithText("兰州麻将").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().performClick()
            awaitTag("ready-claim")
            click("ready-claim")
            choose(0)
            awaitTag("missed")
            assertEquals(9, completed())
            click("replay")
            choose(13)
            node("turn").performScrollTo().assertTextEquals("东家已报听，回应南家弃牌")
            node("win").performScrollTo().assertTextEquals("胡牌")
            capture("lz-ten-offer")
            click("pass")
            awaitTag("missed")
            assertEquals(9, completed())
            click("replay")
            choose(13)
            assertEquals(9, completed())
            click("win")
            awaitTag("complete")
            compose.onNodeWithText("报听后胡牌，南家点炮").performScrollTo().assertIsDisplayed()
            node("scores").performScrollTo().assertTextEquals("东家 6 · 南家 -6 · 西家 0 · 北家 0")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 10 星 · 100 分")
            capture("lz-ten-win")
            assertEquals(10, completed())
            click("back")
            click("ready-pairs-claim")
            choose(13)
            node("turn").assertIsDisplayed().assertTextEquals("东家已报听，回应南家弃牌")
            node("pending").assertIsDisplayed()
            node("win").assertIsDisplayed()
            node("pass").assertIsDisplayed()
            // assertIsDisplayed 允许局部可见，另核对手牌区没有被视口裁切。
            val hand = node("hand").assertIsDisplayed().fetchSemanticsNode()
            assertEquals(hand.size.height.toFloat(), hand.boundsInRoot.height, 1f)
            assertEquals(hand.size.width.toFloat(), hand.boundsInRoot.width, 1f)
            capture("lz-eleven-offer")
            node("pass").performTouchInput { click(center) }
            awaitTag("missed")
            assertEquals(10, completed())
            click("replay")
            choose(13)
            assertEquals(10, completed())
            node("win").assertIsDisplayed().performTouchInput { click(center) }
            awaitTag("complete")
            compose.onNodeWithText("报听后七对胡牌，南家点炮").performScrollTo().assertIsDisplayed()
            node("scores").performScrollTo().assertTextEquals("东家 12 · 南家 -12 · 西家 0 · 北家 0")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 11 星 · 110 分")
            capture("lz-eleven-win")
            assertEquals(11, completed())
            click("back")
            click("three-sided")
            choose(13)
            node("win").assertIsDisplayed()
            capture("lz-twelve-offer")
            click("pass")
            awaitTag("missed")
            assertEquals(11, completed())
            click("replay")
            choose(13)
            click("win")
            awaitTag("complete")
            compose.onNodeWithText("听二、五、八条，南家五条点炮").performScrollTo().assertIsDisplayed()
            node("scores").performScrollTo().assertTextEquals("东家 6 · 南家 -6 · 西家 0 · 北家 0")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 12 星 · 120 分")
            fun checkWaitLayout() {
                node("next_wait").performScrollTo().assertIsDisplayed()
                val finalHand = node("hand").assertIsDisplayed().fetchSemanticsNode()
                assertEquals(finalHand.size.height.toFloat(), finalHand.boundsInRoot.height, 1f)
                assertEquals(finalHand.size.width.toFloat(), finalHand.boundsInRoot.width, 1f)
            }
            checkWaitLayout()
            capture("lz-twelve-win")
            for ((tile, groups) in listOf("二条" to "二三四条、五六七条", "八条" to "三四五条、六七八条")) {
                click("next_wait")
                choose(13)
                click("win")
                awaitTag("complete")
                compose.onNodeWithText("听二、五、八条，南家${tile}点炮").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("组成顺子：$groups").performScrollTo().assertIsDisplayed()
                node("rewards").assertTextEquals("残局奖励 12 星 · 120 分")
                checkWaitLayout()
                capture(if (tile == "二条") "lz-low" else "lz-high")
            }
            assertEquals(12, completed())
            click("back")
            click("ready-kong")
            choose(13)
            node("same").performScrollTo().assertIsDisplayed()
            capture("lz-choice")
            click("changed")
            awaitTag("missed")
            assertEquals(12, completed())
            click("replay")
            choose(13)
            click("same")
            node("scores").performScrollTo().assertTextEquals("东家 6 · 南家 -2 · 西家 -2 · 北家 -2")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 30 · 南家 -10 · 西家 -10 · 北家 -10")
            capture("lz-kong")
            click("back")
            click("keep-waits")
            choose(13)
            click("same")
            awaitTag("missed")
            node("missed").performScrollTo().assertTextEquals("原听二、三、五万，杠后只听三万。报听后不能这样杠。")
            capture("lz-changed")
            click("replay")
            choose(13)
            click("changed")
            assertEquals(13, completed())
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 6 · 南家 -6 · 西家 0 · 北家 0")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 14 星 · 140 分")
            assertEquals(14, completed())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun robKongAndReadyRobKongRequireConfirmedWins() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacyDirectory = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        suspend fun completed() = LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed
        fun choose(index: Int) {
            node("hand_$index").performScrollTo().performTouchInput { click(center) }
            node("discard").performScrollTo().assertIsEnabled().performTouchInput { click(center) }
        }
        try {
            dao.save(LanzhouMahjongEndgameProgressRow(0, LanzhouMahjongEndgameProgressCodec.encode(LanzhouMahjongEndgameProgress(6))))
            compose.onNodeWithText("兰州麻将").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().performClick()
            awaitTag("rob-kong")
            node("ready-rob-kong").performScrollTo().assertIsNotEnabled()
            click("rob-kong")
            node("turn").performScrollTo().assertTextEquals("南家申请续杠，东家回应")
            node("win").performScrollTo().assertTextEquals("抢杠胡")
            capture("lanzhou-rob-offer")
            click("pass")
            awaitTag("missed")
            assertEquals(6, completed())
            click("replay")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 3 · 南家 -3 · 西家 0 · 北家 0")
            node("payment").performScrollTo().assertTextEquals("胡牌收 3 分（南家付 3 分）")
            capture("lanzhou-rob-win")
            click("back")
            click("ready-rob-kong")
            node("turn").performScrollTo().assertTextEquals("选牌报听")
            choose(0)
            awaitTag("missed")
            assertEquals(7, completed())
            click("replay")
            choose(13)
            node("turn").performScrollTo().assertTextEquals("东家已报听，南家申请续杠")
            capture("lanzhou-ready-rob-offer")
            assertEquals(7, completed())
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 6 · 南家 -6 · 西家 0 · 北家 0")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 8 星 · 80 分")
            capture("lanzhou-ready-rob-win")
            assertEquals(8, completed())
            click("back")
            click("ready-seven-pairs")
            choose(13)
            node("turn").performScrollTo().assertTextEquals("已报听，刚摸到2筒，只能原张打出")
            capture("lz-nine-lock")
            choose(0)
            awaitTag("missed")
            assertEquals(8, completed())
            click("replay")
            choose(13)
            choose(13)
            node("turn").performScrollTo().assertTextEquals("报听后摸到等张")
            assertEquals(8, completed())
            click("win")
            awaitTag("complete")
            compose.onNodeWithText("报听后七对自摸").performScrollTo().assertIsDisplayed()
            node("scores").performScrollTo().assertTextEquals("东家 24 · 南家 -8 · 西家 -8 · 北家 -8")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 9 星 · 90 分")
            capture("lz-nine-win")
            assertEquals(9, completed())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacyDirectory.delete())
        }
    }

    @Test fun productionFirstClearRewardsSurviveRetryReplayAndReachPlayerProfile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val databaseName = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        try {
            compose.onNodeWithText("兰州麻将").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().performClick()
            awaitTag("discard-win")
            node("rewards").assertTextEquals("残局奖励 0 星 · 0 分")
            click("discard-win")

            val sql = database.openHelper.writableDatabase
            sql.execSQL("CREATE TRIGGER qa_lanzhou_reward_failure BEFORE INSERT ON lanzhou_mahjong_endgame_progress " +
                "BEGIN SELECT RAISE(ABORT, 'owned endgame test'); END")
            try {
                click("win")
                awaitTag("retry_save")
                node("rewards").performScrollTo().assertTextEquals("残局奖励 0 星 · 0 分")
                node("complete").assertDoesNotExist()
                assertTrue(dao.readBoundedRows().isEmpty())
            } finally {
                sql.execSQL("DROP TRIGGER qa_lanzhou_reward_failure")
            }
            click("retry_save")
            awaitTag("complete")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 1 星 · 10 分")
            capture("lanzhou-endgame-first-clear-reward")
            val firstClear = dao.readBoundedRows().single().payload

            click("back")
            click("theme_discard-win")
            click("random")
            click("win")
            awaitTag("complete")
            node("rewards").performScrollTo().assertTextEquals("残局奖励 1 星 · 10 分")
            assertArrayEquals(firstClear, dao.readBoundedRows().single().payload)
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())

            click("back")
            click("leave")
            compose.onNodeWithTag("lanzhou_mahjong_entry_back").performScrollTo().performClick()
            val homeScore = context.getString(R.string.profile_score, 10)
            compose.waitUntil(15_000) { compose.onAllNodesWithText(homeScore).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(homeScore).performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag(HOME_PROFILE_TAG).performScrollTo().performClick()
            val totals = context.getString(R.string.profile_total_rewards, 1, 10)
            compose.waitUntil(15_000) { compose.onAllNodesWithText(totals).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(totals).performScrollTo().assertIsDisplayed()
            capture("lanzhou-endgame-profile-reward")
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
            assertTrue(context.deleteDatabase(databaseName))
            assertTrue(legacy.delete())
        }
    }

    @Test fun productionMainlineRetainsTwoNativeWinsWithoutChangingLessonsOrMatches() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        val legacyFile = LanzhouMahjongEndgameLegacySource.file(context, database)
        val dao = database.lanzhouMahjongEndgameProgressDao()
        val repository = RoomLanzhouMahjongEndgameProgressRepository(database, dao,
            LanzhouMahjongEndgameLegacySource(legacyFile))
        val lesson = LanzhouMahjongLearningProgressEntity(0, 2, 2, 700)
        try {
            database.lanzhouMahjongLearningProgressDao().upsert(lesson)
            compose.onNodeWithText("兰州麻将").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().assertIsEnabled().performClick()
            awaitTag("discard-win")
            node("seven-pairs").performScrollTo().assertIsNotEnabled()
            node("exposed-kong").performScrollTo().assertIsNotEnabled()
            capture("lanzhou-endgame-catalog")

            click("discard-win")
            node("turn").performScrollTo().assertTextEquals("东家回应南家弃牌")
            val pending = hasAnyAncestor(hasTestTag("lanzhou_mahjong_endgame_pending"))
            compose.onNode(pending and hasText("3条")).performScrollTo().assertIsDisplayed()
            node("hand_0").assertHasNoClickAction()
            assertOnlyOpponentCounts()
            node("pending").performScrollTo()
            capture("lanzhou-endgame-public-discard")
            click("pass")
            node("missed").performScrollTo().assertIsDisplayed()
            assertEquals(0, repository.load().completed)
            click("replay")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 3 · 南家 -3 · 西家 0 · 北家 0")
            capture("lanzhou-endgame-discard-win")
            click("back")

            click("seven-pairs")
            node("turn").performScrollTo().assertTextEquals("轮到东家出牌")
            node("discard").performScrollTo().assertIsNotEnabled()
            node("hand_1").performScrollTo().performTouchInput { click() }
            node("hand_0").assertIsNotSelected()
            node("hand_1").assertIsSelected()
            node("selection").performScrollTo().assertTextEquals("已选1万")
            node("discard").assertTextEquals("打出1万")
            node("turn").assertTextEquals("轮到东家出牌")
            capture("lanzhou-endgame-tile-selected")
            click("discard")
            node("missed").performScrollTo().assertIsDisplayed()
            assertEquals(1, repository.load().completed)
            click("replay")
            node("hand_13").performScrollTo().performTouchInput { click() }
            click("discard")
            node("turn").performScrollTo().assertTextEquals("轮到东家，已摸牌")
            node("hand_13").assertHasNoClickAction()
            assertOnlyOpponentCounts()
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 12 · 南家 -4 · 西家 -4 · 北家 -4")
            capture("lanzhou-endgame-seven-pairs")
            val saved = dao.readBoundedRows().single().payload

            click("back")
            compose.onNodeWithText("返回").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().assertIsEnabled().performClick()
            awaitTag("discard-win")
            assertEquals(2, repository.load().completed)
            click("discard-win")
            click("win")
            awaitTag("complete")
            assertArrayEquals(saved, dao.readBoundedRows().single().payload)
            assertFalse(legacyFile.exists())
            assertEquals(listOf(lesson), database.lanzhouMahjongLearningProgressDao().readBoundedRows())
            assertTrue(database.gameRecordDao().listAll().isEmpty())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
            assertEquals(null, database.lanzhouMahjongAutoDao().find())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacy.delete())
            legacyFile.delete()
        }
    }

    @Test fun productionExposedKongShowsTailTileAndRecordsOnlyCompletedWin() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        val twoPuzzles = "LZEP\n1\ndiscard-win,seven-pairs\nf01b07b5\n".toByteArray()
        try {
            dao.save(LanzhouMahjongEndgameProgressRow(0, twoPuzzles))
            compose.onNodeWithText("兰州麻将").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().assertIsEnabled().performClick()
            awaitTag("exposed-kong")
            click("exposed-kong")
            val pendingFace = hasAnyAncestor(hasTestTag("lanzhou_mahjong_endgame_pending")) and hasText("4筒")
            compose.onNode(pendingFace).performScrollTo().assertIsDisplayed()
            node("win").assertDoesNotExist()
            click("pung")
            node("missed").performScrollTo().assertIsDisplayed()
            node("local_meld").performScrollTo().assertTextEquals("东家碰牌 4筒")
            node("replacement").assertDoesNotExist()
            assertArrayEquals(twoPuzzles, dao.readBoundedRows().single().payload)

            click("replay")
            click("kong")
            node("turn").performScrollTo().assertTextEquals("东家明杠后从牌墙尾补牌")
            val tailFace = hasAnyAncestor(hasTestTag("lanzhou_mahjong_endgame_replacement")) and hasText("8筒")
            compose.onNode(tailFace).performScrollTo().assertIsDisplayed()
            node("local_meld").performScrollTo().assertTextEquals("东家明杠 4筒")
            node("scores").performScrollTo().assertTextEquals("东家 3 · 南家 -1 · 西家 -1 · 北家 -1")
            assertOnlyOpponentCounts()
            assertArrayEquals(twoPuzzles, dao.readBoundedRows().single().payload)
            node("replacement").performScrollTo()
            capture("lanzhou-endgame-kong-replacement")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 15 · 南家 -5 · 西家 -5 · 北家 -5")
            capture("lanzhou-endgame-kong-win")
            val saved = dao.readBoundedRows().single().payload
            assertEquals(3, LanzhouMahjongEndgameProgressCodec.decode(saved).completed)
            assertTrue(database.lanzhouMahjongLearningProgressDao().readBoundedRows().isEmpty())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
            assertTrue(database.lanzhouMahjongSettlementDao().readReceipts().isEmpty())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacy.delete())
        }
    }

    @Test fun productionThemesKeepLockedRowsAndRandomUsesOnlyUnlockedMatches() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        val dao = database.lanzhouMahjongEndgameProgressDao()
        try {
            compose.onNodeWithText("兰州麻将").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().assertIsEnabled().performClick()
            awaitTag("theme_all")
            node("theme_all").assertIsSelected()

            click("random")
            compose.onNodeWithText("接住南家弃牌").performScrollTo().assertIsDisplayed()
            click("back")
            assertTrue(dao.readBoundedRows().isEmpty())

            click("theme_kong-draw")
            node("discard-win").assertDoesNotExist()
            node("seven-pairs").assertDoesNotExist()
            node("exposed-kong").performScrollTo().assertIsNotEnabled()
                .assertTextEquals("3. 明杠补牌 · 完成上一关后解锁")
            node("random").performScrollTo().assertIsNotEnabled()
            node("random_empty").performScrollTo().assertTextEquals("当前主题暂无已解锁关卡。")
            capture("lanzhou-endgame-theme-locked")

            click("theme_discard-win")
            node("discard-win").performScrollTo().assertTextEquals("1. 接住南家弃牌")
            node("exposed-kong").assertDoesNotExist()
            click("random")
            compose.onNodeWithText("接住南家弃牌").performScrollTo().assertIsDisplayed()
            click("win")
            awaitTag("complete")
            click("back")
            node("theme_discard-win").performScrollTo().assertIsSelected()
            node("seven-pairs").assertDoesNotExist()
            node("discard-win").performScrollTo().assertTextEquals("1. 接住南家弃牌 · 已通关")

            click("theme_seven-pairs")
            node("discard-win").assertDoesNotExist()
            node("seven-pairs").performScrollTo().assertIsEnabled().assertTextEquals("2. 七对自摸")
            node("random_empty").assertDoesNotExist()
            capture("lanzhou-endgame-theme-unlocked")
            click("random")
            compose.onNodeWithText("七对自摸").performScrollTo().assertIsDisplayed()
            click("back")
            node("theme_seven-pairs").performScrollTo().assertIsSelected()

            click("theme_all")
            node("discard-win").assertExists()
            node("seven-pairs").assertExists()
            node("exposed-kong").performScrollTo().assertIsNotEnabled()
            assertEquals(1, LanzhouMahjongEndgameProgressCodec.decode(dao.readBoundedRows().single().payload).completed)
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacy.delete())
        }
    }


    private fun node(suffix: String) = compose.onNodeWithTag("lanzhou_mahjong_endgame_$suffix")

    private fun click(suffix: String) { node(suffix).performScrollTo().assertIsEnabled().performClick() }

    private fun assertOnlyOpponentCounts() {
        val opponents = hasAnyAncestor(hasTestTag("lanzhou_mahjong_endgame_opponents"))
        compose.onAllNodes(opponents).assertCountEquals(3)
        listOf("南家", "西家", "北家").forEachIndexed { index, seat ->
            node("opponent_${index + 1}").performScrollTo().assertTextEquals("${seat}暗牌 13 张")
        }
    }

    private fun awaitTag(suffix: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag("lanzhou_mahjong_endgame_$suffix").fetchSemanticsNodes().isNotEmpty()
    }

    private fun capture(name: String) {
        val token = InstrumentationRegistry.getArguments().getString("mocsVisualToken") ?: return
        require(token.matches(Regex("qa-[a-f0-9]{32}")))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(requireNotNull(context.getExternalFilesDir(null)), "mocs-visual/$token")
        check(directory.isDirectory || directory.mkdirs())
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(directory, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }
}

class LanzhouMahjongEndgameRulesInstrumentedTest {
    @Test fun onlyConfirmedTransitionsPlayAndWinningKeepsTheEarlierKongPaymentSeparate() {
        val ready = LanzhouMahjongEndgameAttempt(LanzhouMahjongEndgame.READY_KONG)
        assertEquals(null, ready.playWithCue { winFromDraw() })
        assertEquals(null, ready.playWithCue { discardTile(-1) })
        assertEquals(ChineseChessSoundCue.MOVE, ready.playWithCue { discardTile(26) })
        assertEquals(ChineseChessSoundCue.CAPTURE, ready.playWithCue { decideKong(true) })
        assertEquals(null, ready.scoreBeforeWin)
        assertEquals(ChineseChessSoundCue.VICTORY, ready.playWithCue { winFromDraw() })
        assertEquals(6L, ready.scoreBeforeWin)
        assertEquals(30L, ready.board.netScores.first())
        assertEquals(null, ready.playWithCue { winFromDraw() })

        val keep = LanzhouMahjongEndgameAttempt(LanzhouMahjongEndgame.KEEP_WAITS)
        assertEquals(ChineseChessSoundCue.MOVE, keep.playWithCue { discardTile(26) })
        assertEquals(ChineseChessSoundCue.MOVE, keep.playWithCue { decideKong(false) })
        assertEquals(ChineseChessSoundCue.VICTORY, keep.playWithCue { claim(LanzhouMahjongActionKind.WIN) })
        assertEquals(0L, keep.scoreBeforeWin)
        val missed = LanzhouMahjongEndgameAttempt(LanzhouMahjongEndgame.LAST_CLAIM)
        assertEquals(ChineseChessSoundCue.MOVE, missed.playWithCue { discardTile(18) })
        assertEquals(ChineseChessSoundCue.DEFEAT, missed.playWithCue { claim(LanzhouMahjongActionKind.PASS) })
        assertEquals(null, missed.scoreBeforeWin)
        assertEquals(null, missed.playWithCue { claim(LanzhouMahjongActionKind.WIN) })
    }

    @Test fun lastTileHandsHaveOneReadyDiscardAndDifferentPayers() {
        for (puzzle in listOf(LanzhouMahjongEndgame.LAST_PAIRS, LanzhouMahjongEndgame.LAST_CLAIM)) {
            val pairs = puzzle == LanzhouMahjongEndgame.LAST_PAIRS
            val first = LanzhouMahjongEndgameAttempt(puzzle).board
            assertEquals(if (pairs) 4 else 1, first.wallRemaining)
            val choices = first.seats.first().concealedTiles.distinct()
            assertEquals(if (pairs) 8 else 13, choices.size)
            val winners = choices.filter { tile ->
                val attempt = LanzhouMahjongEndgameAttempt(puzzle).apply { discardTile(tile) }
                if (attempt.step == LanzhouMahjongEndgameStep.Missed) return@filter false
                assertEquals(0, attempt.board.wallRemaining)
                assertTrue(attempt.board.seats.drop(1).all { it.concealedTiles.isEmpty() })
                if (pairs) {
                    assertEquals(LanzhouMahjongEndgameStep.SelfDraw, attempt.step)
                    attempt.winFromDraw()
                } else {
                    assertEquals(7, attempt.board.pendingTile)
                    attempt.claim(LanzhouMahjongActionKind.WIN)
                }
                val outcome = attempt.board.outcome
                assertTrue(outcome.ready && outcome.lastTile && !outcome.kongDraw)
                assertEquals(pairs, outcome.sevenPairs)
                assertEquals(if (pairs) null else 1, outcome.payerSeat)
                val scores = if (pairs) listOf(48L, -16L, -16L, -16L) else listOf(12L, -12L, 0L, 0L)
                assertEquals(scores, attempt.board.netScores)
                attempt.step == LanzhouMahjongEndgameStep.Won
            }
            assertEquals(listOf(18), winners)
        }
    }

    @Test fun readyPairsClaimHasOneWinningDiscard() {
        val puzzle = LanzhouMahjongEndgame.READY_PAIRS_CLAIM
        val choices = LanzhouMahjongEndgameAttempt(puzzle).board.seats.first().concealedTiles.distinct()
        assertEquals(8, choices.size)
        val winners = choices.filter { tile ->
            val attempt = LanzhouMahjongEndgameAttempt(puzzle).apply { discardTile(tile) }
            if (attempt.step == LanzhouMahjongEndgameStep.Missed) return@filter false
            assertEquals(13, attempt.board.pendingTile)
            assertTrue(attempt.board.seats.drop(1).all { it.concealedTiles.isEmpty() })
            attempt.claim(LanzhouMahjongActionKind.WIN)
            assertTrue(attempt.board.outcome.ready && attempt.board.outcome.sevenPairs)
            assertEquals(1, attempt.board.outcome.payerSeat)
            assertEquals(listOf(12L, -12L, 0L, 0L), attempt.board.netScores)
            attempt.step == LanzhouMahjongEndgameStep.Won
        }
        assertEquals(listOf(26), winners)
    }

    @Test fun nativeReadyClaimHasOneDiscardAndNoSelfDraw() {
        verifyReadyClaim(LanzhouMahjongEndgame.READY_CLAIM)
        for (wait in ThreeSidedWait.entries) {
            verifyReadyClaim(LanzhouMahjongEndgame.THREE_SIDED, wait)
        }
    }

    private fun verifyReadyClaim(puzzle: LanzhouMahjongEndgame, wait: ThreeSidedWait = ThreeSidedWait.MIDDLE) {
        val tiles = LanzhouMahjongEndgameAttempt(puzzle, wait).board.seats.first().concealedTiles.distinct()
        assertEquals(13, tiles.size)
        val claims = tiles.filter { tile ->
            val attempt = LanzhouMahjongEndgameAttempt(puzzle, wait).apply { discardTile(tile) }
            if (attempt.step == LanzhouMahjongEndgameStep.Missed) return@filter false
            assertEquals(LanzhouMahjongEndgameStep.Claim, attempt.step)
            val board = attempt.board
            assertTrue(board.seats.first().ready)
            assertTrue(board.seats.drop(1).all { it.concealedTiles.isEmpty() })
            assertEquals(wait.tile, board.pendingTile)
            assertEquals(1, board.pendingSeat)
            attempt.winFromDraw()
            attempt.claim(LanzhouMahjongActionKind.PUNG)
            assertEquals(board, attempt.board)
            attempt.claim(LanzhouMahjongActionKind.WIN)
            assertEquals(LanzhouMahjongEndgameStep.Won, attempt.step)
            assertEquals(1, attempt.board.outcome.payerSeat)
            assertEquals(listOf(6L, -6L, 0L, 0L), attempt.board.netScores)
            true
        }
        assertEquals(listOf(26), claims)
    }

    @Test fun robbingStopsTheKongPaymentAndTailDraw() {
        val ready = LanzhouMahjongEndgame.READY_ROB_KONG
        val choices = LanzhouMahjongEndgameAttempt(ready).board.seats.first().concealedTiles.distinct()
        assertEquals(listOf(18), choices.filter { tile ->
            val attempt = LanzhouMahjongEndgameAttempt(ready)
            attempt.discardTile(tile)
            attempt.step == LanzhouMahjongEndgameStep.Claim
        })
        for (declared in listOf(false, true)) {
            fun open() = if (declared) LanzhouMahjongEndgameAttempt(ready).apply { discardTile(18) }
                else LanzhouMahjongEndgameAttempt(LanzhouMahjongEndgame.ROB_KONG)
            val attempt = open()
            val offered = attempt.board
            assertEquals(LanzhouMahjongPhase.ROB_KONG, offered.phase)
            assertEquals(1, offered.pendingSeat)
            assertEquals(12, offered.pendingTile)
            assertTrue(offered.seats.drop(1).all { it.concealedTiles.isEmpty() })
            assertEquals(LanzhouMahjongMeld(LanzhouMahjongMeldKind.PUNG, 12, 0), offered.seats[1].melds.single())
            assertEquals(setOf(LanzhouMahjongActionKind.WIN, LanzhouMahjongActionKind.PASS), attempt.claimActions.toSet())
            attempt.claim(LanzhouMahjongActionKind.EXPOSED_KONG)
            assertEquals(offered, attempt.board)
            attempt.claim(LanzhouMahjongActionKind.WIN)
            val won = attempt.board
            assertEquals(LanzhouMahjongEndgameStep.Won, attempt.step)
            assertEquals(declared, won.outcome.ready)
            assertFalse(won.outcome.kongDraw)
            assertEquals(1, won.outcome.payerSeat)
            assertEquals(offered.wallRemaining, won.wallRemaining)
            assertEquals(offered.seats[1].melds, won.seats[1].melds)
            val payment = if (declared) 6L else 3L
            assertEquals(listOf(payment, -payment, 0L, 0L), won.netScores)
            val passed = open().apply { claim(LanzhouMahjongActionKind.PASS) }
            assertEquals(LanzhouMahjongEndgameStep.Missed, passed.step)
            assertEquals(LanzhouMahjongMeldKind.EXPOSED_KONG, passed.board.seats[1].melds.single().kind)
            assertEquals(offered.wallRemaining - 1, passed.board.wallRemaining)
            assertEquals(listOf(-1L, 3L, -1L, -1L), passed.board.netScores)
        }
    }

    @Test fun lockedKongChoicesRequireTheOnlyReadyDiscardAndPreserveTheHandOnError() {
        for (puzzle in listOf(LanzhouMahjongEndgame.READY_KONG, LanzhouMahjongEndgame.KEEP_WAITS)) {
            for (tile in LanzhouMahjongEndgameAttempt(puzzle).board.seats.first().concealedTiles.distinct()) {
                val attempt = LanzhouMahjongEndgameAttempt(puzzle)
                attempt.discardTile(tile)
                if (tile != 26) {
                    assertEquals(LanzhouMahjongEndgameStep.Missed, attempt.step)
                    continue
                }
                assertEquals(LanzhouMahjongEndgameStep.CheckKong, attempt.step)
                val drawn = attempt.board
                assertEquals(4, drawn.seats.first().concealedTiles.count { it == 0 })
                attempt.decideKong(puzzle == LanzhouMahjongEndgame.KEEP_WAITS)
                assertEquals(LanzhouMahjongEndgameStep.Missed, attempt.step)
                assertEquals(drawn, attempt.board)
            }
        }
    }

    @Test fun onlyOneConcealedKongDrawsTheWinningTailTile() {
        val puzzle = LanzhouMahjongEndgame.CONCEALED_KONG
        val tiles = LanzhouMahjongEndgameAttempt(puzzle).board.seats.first().concealedTiles.distinct()
        assertEquals(11, tiles.size)
        for (tile in tiles) {
            val attempt = LanzhouMahjongEndgameAttempt(puzzle)
            assertEquals(LanzhouMahjongEndgameStep.ConcealedKong, attempt.step)
            attempt.discardTile(tile)
            if (tile != 18) {
                attempt.winFromDraw()
                assertEquals(LanzhouMahjongEndgameStep.Missed, attempt.step)
                continue
            }
            assertEquals(LanzhouMahjongEndgameStep.SelfDraw, attempt.step)
            assertEquals(6, attempt.replacementTile)
            assertEquals(listOf(LanzhouMahjongMeld(LanzhouMahjongMeldKind.CONCEALED_KONG, 18, 0)),
                attempt.board.seats.first().melds)
            assertEquals(listOf(6L, -2L, -2L, -2L), attempt.board.netScores)
            attempt.winFromDraw()
            assertEquals(LanzhouMahjongEndgameStep.Won, attempt.step)
            assertTrue(attempt.board.outcome.kongDraw)
            assertEquals(listOf(18L, -6L, -6L, -6L), attempt.board.netScores)
        }
    }

    @Test fun nativeAddedKongAndReadyDiscardBranchesHonorOwnershipAndLock() {
        val added = LanzhouMahjongEndgame.ADDED_KONG
        val start = LanzhouMahjongEndgameAttempt(added)
        assertEquals(LanzhouMahjongEndgameStep.AddedKong, start.step)
        assertEquals(listOf(LanzhouMahjongMeld(LanzhouMahjongMeldKind.PUNG, 21, 1)), start.board.seats.first().melds)
        val tiles = start.board.seats.first().concealedTiles.distinct()
        val winners = tiles.filter { tile ->
            val attempt = LanzhouMahjongEndgameAttempt(added).apply { discardTile(tile) }
            if (attempt.step != LanzhouMahjongEndgameStep.SelfDraw) false else {
                assertEquals(25, attempt.replacementTile)
                assertEquals(listOf(3L, -1L, -1L, -1L), attempt.board.netScores)
                assertEquals(listOf(LanzhouMahjongMeld(LanzhouMahjongMeldKind.EXPOSED_KONG, 21, 1)), attempt.board.seats.first().melds)
                attempt.winFromDraw()
                assertEquals(LanzhouMahjongEndgameStep.Won, attempt.step)
                assertTrue(attempt.board.outcome.kongDraw)
                assertEquals(listOf(15L, -5L, -5L, -5L), attempt.board.netScores)
                true
            }
        }
        assertEquals(listOf(21), winners)

        val ready = LanzhouMahjongEndgame.READY_WIN
        val choices = LanzhouMahjongEndgameAttempt(ready).board.seats.first().concealedTiles.distinct()
        val winningReadyDiscards = choices.filter { tile ->
            val attempt = LanzhouMahjongEndgameAttempt(ready).apply { discardTile(tile) }
            if (attempt.step != LanzhouMahjongEndgameStep.ReadyDiscard) false else {
                assertTrue(attempt.board.seats.first().ready)
                attempt.discardTile(19)
                if (attempt.step != LanzhouMahjongEndgameStep.SelfDraw) false else {
                    attempt.winFromDraw()
                    assertTrue(attempt.board.outcome.ready)
                    assertEquals(listOf(12L, -4L, -4L, -4L), attempt.board.netScores)
                    true
                }
            }
        }
        assertEquals(listOf(18), winningReadyDiscards)
        val denied = LanzhouMahjongEndgameAttempt(ready).apply { discardTile(18) }
        val before = denied.board
        denied.discardTile(0)
        assertEquals(LanzhouMahjongEndgameStep.Missed, denied.step)
        assertEquals(before, denied.board)
    }
    @Test
    fun nativeReadySevenPairsChecksEveryDiscard() {
        val ready = LanzhouMahjongEndgame.READY_SEVEN_PAIRS
        val choices = LanzhouMahjongEndgameAttempt(ready).board.seats.first().concealedTiles.distinct()
        assertEquals(8, choices.size)
        val winningReadyDiscards = choices.filter { tile ->
            val attempt = LanzhouMahjongEndgameAttempt(ready).apply { discardTile(tile) }
            if (attempt.step != LanzhouMahjongEndgameStep.ReadyDiscard) false else {
                assertTrue(attempt.board.seats.first().ready)
                attempt.discardTile(19)
                if (attempt.step != LanzhouMahjongEndgameStep.SelfDraw) false else {
                    assertTrue(attempt.board.seats.drop(1).all { it.concealedTiles.isEmpty() })
                attempt.winFromDraw()
                assertEquals(LanzhouMahjongEndgameStep.Won, attempt.step)
                    assertTrue(attempt.board.outcome.ready)
                    assertTrue(attempt.board.outcome.sevenPairs)
                    assertEquals(listOf(24L, -8L, -8L, -8L), attempt.board.netScores)
                    true
                }
            }
        }
        assertEquals(listOf(18), winningReadyDiscards)
        val denied = LanzhouMahjongEndgameAttempt(ready).apply { discardTile(18) }
        val before = denied.board
        denied.discardTile(0)
        assertEquals(LanzhouMahjongEndgameStep.Missed, denied.step)
        assertEquals(before, denied.board)
    }

    @Test fun nativeChecksEveryDistinctSevenPairsDiscardAndBothDiscardClaimChoices() {
        val first = LanzhouMahjongEndgame.DISCARD_WIN
        val passed = LanzhouMahjongEndgameAttempt(first).apply { claim(LanzhouMahjongActionKind.PASS) }
        assertEquals(LanzhouMahjongEndgameStep.Missed, passed.step)
        val claimed = LanzhouMahjongEndgameAttempt(first).apply { claim(LanzhouMahjongActionKind.WIN) }
        assertEquals(LanzhouMahjongEndgameStep.Won, claimed.step)
        assertEquals(listOf(3L, -3L, 0L, 0L), claimed.board.netScores)
        assertTrue(claimed.board.seats.drop(1).all { it.concealedTiles.isEmpty() })

        val second = LanzhouMahjongEndgame.SEVEN_PAIRS
        val discards = LanzhouMahjongEndgameAttempt(second).board.seats.first().concealedTiles.distinct()
        val winners = discards.filter { tile ->
            val result = LanzhouMahjongEndgameAttempt(second).apply { discardTile(tile); winFromDraw() }
            if (result.step != LanzhouMahjongEndgameStep.Won) false else {
                assertTrue(result.board.outcome.sevenPairs)
                assertEquals(listOf(12L, -4L, -4L, -4L), result.board.netScores)
                assertTrue(result.board.seats.drop(1).all { it.concealedTiles.isEmpty() })
                true
            }
        }
        assertEquals(listOf(18), winners)
    }

    @Test fun nativeKongKeepsSupplementAndPaymentsDistinctFromLegalPungOrPass() {
        val puzzle = LanzhouMahjongEndgame.EXPOSED_KONG
        val kong = LanzhouMahjongEndgameAttempt(puzzle)
        assertEquals(21, kong.board.pendingTile)
        val wallSize = kong.board.wallRemaining
        assertEquals(setOf(LanzhouMahjongActionKind.EXPOSED_KONG, LanzhouMahjongActionKind.PUNG, LanzhouMahjongActionKind.PASS),
            kong.claimActions.toSet())

        for (action in listOf(LanzhouMahjongActionKind.PASS, LanzhouMahjongActionKind.PUNG)) {
            val missed = LanzhouMahjongEndgameAttempt(puzzle).apply { claim(action) }
            assertEquals(LanzhouMahjongEndgameStep.Missed, missed.step)
            assertEquals(wallSize, missed.board.wallRemaining)
            assertEquals(null, missed.replacementTile)
            assertEquals(List(4) { 0L }, missed.board.netScores)
            val expected = if (action == LanzhouMahjongActionKind.PUNG) listOf(LanzhouMahjongMeld(LanzhouMahjongMeldKind.PUNG, 21, 1))
                else emptyList()
            assertEquals(expected, missed.board.seats.first().melds)
        }

        kong.claim(LanzhouMahjongActionKind.EXPOSED_KONG)
        assertEquals(LanzhouMahjongEndgameStep.SelfDraw, kong.step)
        assertEquals(25, kong.replacementTile)
        assertEquals(wallSize - 1, kong.board.wallRemaining)
        assertEquals(listOf(LanzhouMahjongMeld(LanzhouMahjongMeldKind.EXPOSED_KONG, 21, 1)), kong.board.seats.first().melds)
        assertEquals(2, kong.board.seats.first().concealedTiles.count { it == 25 })
        assertEquals(listOf(3L, -1L, -1L, -1L), kong.board.netScores)
        assertTrue(kong.board.seats.drop(1).all { it.concealedTiles.isEmpty() })
        kong.winFromDraw()
        assertEquals(LanzhouMahjongEndgameStep.Won, kong.step)
        assertTrue(kong.board.outcome.kongDraw)
        assertEquals(null, kong.board.outcome.payerSeat)
        assertEquals(listOf(15L, -5L, -5L, -5L), kong.board.netScores)
        assertTrue(kong.board.seats.drop(1).all { it.concealedTiles.isEmpty() })
    }

    @Test fun concurrentFirstCompletionIsIdempotentAndCorruptRoomDataSurvives() = withOwnedLanzhouDatabase { fixture ->
        val database = fixture.db
        val dao = database.lanzhouMahjongEndgameProgressDao()
        val repository = RoomLanzhouMahjongEndgameProgressRepository(database, dao, legacy = null)
        val (first, second) = LanzhouMahjongEndgame.entries
        assertEquals(0, repository.load().completed)
        assertTrue(runCatching { repository.complete(second) }.exceptionOrNull() is IllegalArgumentException)
        coroutineScope {
            val one = async { repository.complete(first) }
            val duplicate = async { RoomLanzhouMahjongEndgameProgressRepository(database, dao, legacy = null).complete(first) }
            assertEquals(1, one.await().completed)
            assertEquals(1, duplicate.await().completed)
        }
        assertEquals(2, repository.complete(second).completed)
        val committed = dao.readBoundedRows().single()
        assertEquals(2, repository.complete(first).completed)
        assertArrayEquals(committed.payload, dao.readBoundedRows().single().payload)
        val damaged = committed.payload.copyOf().apply { this[lastIndex] = 0 }
        dao.save(committed.copy(payload = damaged))
        assertTrue(runCatching { repository.load() }.exceptionOrNull() is IOException)
        assertTrue(runCatching { repository.complete(second) }.exceptionOrNull() is IOException)
        assertArrayEquals(damaged, dao.readBoundedRows().single().payload)
    }
}
