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
