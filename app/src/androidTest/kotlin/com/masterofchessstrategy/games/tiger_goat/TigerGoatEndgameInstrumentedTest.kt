package com.masterofchessstrategy.games.tiger_goat

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.R
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.game.ChineseChessSoundCue
import com.masterofchessstrategy.games.tiger_goat.endgame.RoomTigerGoatEndgameProgressRepository
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameAttempt
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameLegacySource
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameProgress
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgamePuzzle
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameRoute
import com.masterofchessstrategy.games.tiger_goat.endgame.toRow
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import com.masterofchessstrategy.ui.HOME_LANZHOU_TRADITIONAL_TAG
import com.masterofchessstrategy.ui.HOME_PROFILE_TAG
import com.masterofchessstrategy.ui.TIGER_GOAT_LOCAL_TAG
import com.masterofchessstrategy.ui.TigerGoatNavigationCheckActivity
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TigerGoatEndgameInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<TigerGoatNavigationCheckActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: MocsDatabase
    private lateinit var databaseName: String
    private lateinit var progressFile: File

    @Before fun prepare() {
        database = compose.activity.ownedDatabase
        databaseName = compose.activity.ownedDatabaseName
        progressFile = TigerGoatEndgameLegacySource.file(context, database)
    }

    @After fun cleanup() {
        compose.activityRule.scenario.close()
        runBlocking { awaitLocalDataWriters(LocalDataWriterRegistry.forDatabase(database).snapshot()) {} }
        TigerGoatNavigationCheckActivity.closeOwnedDatabase(databaseName)
        context.deleteDatabase(databaseName)
        progressFile.delete()
    }

    @Test fun onlyAcceptedMovesEmitCuesAndTheChallengeResultTakesPriority() {
        TigerGoatEndgameAttempt(TigerGoatEndgamePuzzle.TRIPLE_CAPTURE_PIVOT).use { attempt ->
            assertTrue(attempt.endChain().isEmpty())
            assertTrue(attempt.tap(-1).isEmpty())
            assertTrue(attempt.tap(2).isEmpty())
            assertTrue(attempt.tap(2).isEmpty())
            assertTrue(attempt.tap(2).isEmpty())
            assertEquals(listOf(ChineseChessSoundCue.CAPTURE), attempt.tap(12))
            assertEquals(listOf(ChineseChessSoundCue.DEFEAT), attempt.endChain())
            assertTrue(attempt.tap(22).isEmpty())
        }
        TigerGoatEndgameAttempt(TigerGoatEndgamePuzzle.TURNING_DOUBLE_CAPTURE).use { attempt ->
            assertTrue(attempt.tap(6).isEmpty())
            assertEquals(listOf(ChineseChessSoundCue.CAPTURE), attempt.tap(8))
            assertEquals(listOf(ChineseChessSoundCue.VICTORY), attempt.tap(18))
            assertTrue(attempt.endChain().isEmpty())
        }
    }

    @Test fun forcedRepliesKeepPlayerAndTigerSoundsInOrder() {
        val moves = listOf(ChineseChessSoundCue.MOVE, ChineseChessSoundCue.MOVE)
        TigerGoatEndgameAttempt(TigerGoatEndgamePuzzle.BOTTOM_EDGE).use { attempt ->
            assertEquals(moves, attempt.tap(20))
            assertEquals(listOf(ChineseChessSoundCue.VICTORY), attempt.tap(21))
            assertTrue(attempt.tap(21).isEmpty())
        }
        TigerGoatEndgameAttempt(TigerGoatEndgamePuzzle.SOUTH_BAIT).use { attempt ->
            assertTrue(attempt.tap(8).isEmpty())
            assertEquals(listOf(ChineseChessSoundCue.MOVE, ChineseChessSoundCue.CAPTURE), attempt.tap(9))
            assertTrue(attempt.tap(13).isEmpty())
            assertEquals(moves, attempt.tap(14))
            assertTrue(attempt.tap(23).isEmpty())
            assertEquals(listOf(ChineseChessSoundCue.VICTORY), attempt.tap(24))
        }
        TigerGoatEndgameAttempt(TigerGoatEndgamePuzzle.MOUNTAIN_GATE).use { attempt ->
            assertTrue(attempt.tap(0).isEmpty())
            assertEquals(listOf(ChineseChessSoundCue.DEFEAT), attempt.tap(1))
        }
    }

    @Test fun liveMuteReleasesThePuzzlePlayerAndEnablingDoesNotReplayAMove() {
        val enabled = mutableStateOf(true)
        fun audio() = ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("dumpsys audio")
        ).bufferedReader().use { it.readText() }
        val player = Regex("new player piid:(\\d+)[^\\r\\n]*package:com\\.masterofchessstrategy[^\\r\\n]*")
        fun latest() = player.findAll(audio()).lastOrNull()?.groupValues?.get(1)
        runBlocking { database.tigerGoatEndgameProgressDao().save(TigerGoatEndgameProgress(8).toRow()) }
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent { TigerGoatEndgameRoute(database, enabled.value) {} }
        }
        val level = "tiger_goat_endgame_bottom-edge"
        awaitTag(level)
        val previous = latest()
        compose.onNodeWithTag(level).performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        compose.waitUntil(5_000) { latest()?.let { it != previous } == true }
        val first = checkNotNull(latest())
        tap(20)
        compose.waitUntil(5_000) { "player piid:$first event:started" in audio() }
        compose.runOnIdle { enabled.value = false }
        compose.waitUntil(5_000) { "releasing player piid:$first" in audio() }
        tap(21)
        awaitTag("tiger_goat_endgame_completed")
        assertEquals(first, latest())
        compose.runOnIdle { enabled.value = true }
        compose.waitUntil(5_000) { latest()?.let { it != first } == true }
        val second = checkNotNull(latest())
        compose.onNodeWithText("返回关卡").assertIsDisplayed().assertIsEnabled().performClick()
        compose.waitUntil(5_000) { "releasing player piid:$second" in audio() }
        assertFalse("player piid:$second event:started" in audio())
    }

    @Test fun eachOriginalPositionHasExactlyOneNativeWinningAction() {
        val solutions = listOf(
            TigerGoatAction(TigerGoatActionKind.CAPTURE, 6, 8),
            TigerGoatAction(TigerGoatActionKind.STEP, 8, 14),
            TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, -1, 10),
            TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, -1, 14),
            TigerGoatAction(TigerGoatActionKind.STEP, 25, 10),
        )
        val oneMovePuzzles = TigerGoatEndgamePuzzle.entries.filter { it.maxActions == 1 }
        assertEquals(solutions.size, oneMovePuzzles.size)
        for ((puzzle, solution) in oneMovePuzzles.zip(solutions)) {
            val legal = puzzle.open().use { it.legalActions() }
            assertTrue(legal.size > 1)
            val winners = legal.filter { action ->
                puzzle.open().use { session ->
                    assertEquals(0, session.apply(action))
                    session.snapshot().winner == puzzle.winner
                }
            }
            assertEquals(listOf(solution), winners)
        }
    }

    @Test fun turningPuzzleHasExactlyOneNativeSameTurnWinningLine() {
        val puzzle = TigerGoatEndgamePuzzle.TURNING_DOUBLE_CAPTURE
        val expectedFirst = TigerGoatAction(TigerGoatActionKind.CAPTURE, 6, 8)
        val expectedSecond = TigerGoatAction(TigerGoatActionKind.CAPTURE, 8, 18)
        val stop = TigerGoatAction(TigerGoatActionKind.END_CHAIN)
        val initial = puzzle.open().use { session ->
            val start = session.snapshot()
            assertEquals(TigerGoatPhase.PLAY, start.phase)
            assertEquals(0, start.reserve)
            assertEquals(13, start.captured)
            session.legalActions()
        }
        assertTrue(TigerGoatAction(TigerGoatActionKind.CAPTURE, 20, 22) in initial)
        val winners = initial.flatMap { first ->
            puzzle.open().use { session ->
                assertEquals(0, session.apply(first))
                val afterFirst = session.snapshot()
                assertTrue(afterFirst.winner != TigerGoatWinner.TIGER)
                if (afterFirst.phase != TigerGoatPhase.CAPTURE_CHAIN) return@use emptyList()
                assertEquals(1, afterFirst.toMove)
                session.legalActions().mapNotNull { second ->
                    assertEquals(0, session.apply(second))
                    val afterSecond = session.snapshot()
                    assertTrue(session.undo())
                    if (second == stop) {
                        assertEquals(2, afterSecond.toMove)
                        assertEquals(TigerGoatWinner.NONE, afterSecond.winner)
                        assertEquals(afterFirst.pieces, afterSecond.pieces)
                    }
                    if (afterSecond.winner == TigerGoatWinner.TIGER) {
                        assertEquals(15, afterSecond.captured)
                        first to second
                    } else null
                }
            }
        }
        assertEquals(listOf(expectedFirst to expectedSecond), winners)
    }

    @Test fun concurrentCompletionIsIdempotentAndCorruptProgressIsPreserved() = runBlocking {
        val first = TigerGoatEndgamePuzzle.FINAL_CAPTURE
        val second = TigerGoatEndgamePuzzle.CLOSE_ESCAPE
        val repository = RoomTigerGoatEndgameProgressRepository(database, null)
        val dao = database.tigerGoatEndgameProgressDao()
        assertEquals(TigerGoatEndgameProgress(), repository.load())
        assertTrue(runCatching { repository.complete(second) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(dao.listAll().isEmpty())

        val one = async { repository.complete(first) }
        val duplicate = async { RoomTigerGoatEndgameProgressRepository(database, null).complete(first) }
        assertEquals(TigerGoatEndgameProgress(1), one.await())
        assertEquals(TigerGoatEndgameProgress(1), duplicate.await())
        assertEquals(TigerGoatEndgameProgress(2), repository.complete(second))
        val committed = dao.listAll().single().payload
        assertEquals(TigerGoatEndgameProgress(2), repository.complete(first))
        assertArrayEquals(committed, dao.listAll().single().payload)

        val corrupt = committed.copyOf().apply { this[lastIndex - 1] = 'x'.code.toByte() }
        dao.save(TigerGoatEndgameProgress(2).toRow().copy(payload = corrupt))
        assertTrue(runCatching { repository.load() }.exceptionOrNull() is IOException)
        assertTrue(runCatching { repository.complete(second) }.exceptionOrNull() is IOException)
        assertArrayEquals(corrupt, dao.listAll().single().payload)
    }

    @Test fun productionMenuWinsBothPuzzlesWithoutChangingTheActiveMatch() {
        val active = NativeTigerGoatSession().use {
            TigerGoatActiveArchive("endgame-existing-match", it.serialize(), it.snapshot().actionCount, 100L).toEntity()
        }
        runBlocking { database.activeGameDao().upsert(active) }
        val first = compose.onNodeWithTag("tiger_goat_endgame_final-capture")
        val second = compose.onNodeWithTag("tiger_goat_endgame_close-escape")
        val entry = compose.onNodeWithTag("tiger_goat_modes_endgame")
        val completion = "tiger_goat_endgame_completed"
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        entry.performScrollTo().performClick()
        awaitTag("tiger_goat_endgame_close-escape")
        second.assertIsNotEnabled()
        first.performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        tap(6)
        tap(5)
        compose.onNodeWithTag("tiger_goat_endgame_missed").performScrollTo().assertIsDisplayed()
        assertTrue(runBlocking { database.tigerGoatEndgameProgressDao().listAll().isEmpty() })
        compose.onNodeWithText("重新挑战").performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        tap(6)
        tap(8)
        awaitTag(completion)
        compose.onNodeWithTag(completion).performScrollTo().assertIsDisplayed()
        capture("tiger-endgame-first-win")
        compose.onNodeWithText("返回关卡").performClick()
        compose.onNodeWithText("返回").performClick()

        entry.performScrollTo().performClick()
        awaitTag("tiger_goat_endgame_final-capture")
        compose.onNodeWithText("简单篇 · 已通关 1/3").assertIsDisplayed()
        val committed = runBlocking { database.tigerGoatEndgameProgressDao().listAll().single().payload }
        first.performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        tap(6)
        tap(8)
        awaitTag(completion)
        assertArrayEquals(committed, runBlocking { database.tigerGoatEndgameProgressDao().listAll().single().payload })
        compose.onNodeWithText("返回关卡").performClick()
        second.performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        tap(8)
        tap(14)
        awaitTag(completion)
        compose.onNodeWithTag(completion).performScrollTo().assertIsDisplayed()
        capture("tiger-endgame-second-win")
        compose.onNodeWithText("返回关卡").performClick()
        compose.onNodeWithText("简单篇 · 已通关 2/3").assertIsDisplayed()
        runBlocking {
            assertEquals(active, database.activeGameDao().find(GameType.TIGER_AND_GOAT.code))
            assertTrue(database.gameRecordDao().listAll().isEmpty())
        }
        assertFalse(progressFile.exists())
    }

    @Test fun productionTurningPuzzleKeepsOnlyTheWinningChain() {
        val repository = RoomTigerGoatEndgameProgressRepository(database, null)
        runBlocking {
            repository.complete(TigerGoatEndgamePuzzle.FINAL_CAPTURE)
            repository.complete(TigerGoatEndgamePuzzle.CLOSE_ESCAPE)
        }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_modes_endgame").performScrollTo().performClick()
        awaitTag("tiger_goat_endgame_turning-double-capture")
        compose.onNodeWithTag("tiger_goat_endgame_turning-double-capture").performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        val missed = compose.onNodeWithTag("tiger_goat_endgame_missed")
        val completed = compose.onNodeWithTag("tiger_goat_endgame_completed")
        val restart = compose.onNodeWithText("重新挑战")

        tap(20)
        tap(22)
        missed.performScrollTo().assertIsDisplayed()
        assertEquals(TigerGoatEndgameProgress(2), runBlocking { repository.load() })
        restart.performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        tap(6)
        tap(8)
        awaitTag("tiger_goat_endgame_end_chain")
        completed.assertDoesNotExist()
        compose.onNodeWithContentDescription("空点，落点 7").assertExists()
        compose.onNodeWithContentDescription("羊，落点 13").assertExists()
        compose.onNodeWithTag("tiger_goat_endgame_end_chain").performScrollTo().assertIsDisplayed()
        capture("tiger-endgame-turning-chain")
        compose.onNodeWithTag("tiger_goat_endgame_end_chain").performClick()
        missed.performScrollTo().assertIsDisplayed()
        assertEquals(TigerGoatEndgameProgress(2), runBlocking { repository.load() })

        restart.performScrollTo().performClick()
        awaitTag("tiger_goat_board")
        tap(6)
        tap(8)
        tap(6)
        compose.onNodeWithText("此处当前不能操作").performScrollTo().assertIsDisplayed()
        assertEquals(TigerGoatEndgameProgress(2), runBlocking { repository.load() })
        tap(18)
        awaitTag("tiger_goat_endgame_completed")
        completed.performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("老虎，落点 18").assertExists()
        compose.onNodeWithContentDescription("空点，落点 13").assertExists()
        capture("tiger-endgame-turning-win")
        compose.onNodeWithText("返回关卡").performClick()
        compose.onNodeWithText("简单篇 · 已通关 3/3").assertIsDisplayed()
        assertEquals(TigerGoatEndgameProgress(3), runBlocking { repository.load() })
    }

    @Test fun chapterFilterSurvivesMainlineAndRestrictsRandomToUnlockedMatches() {
        val repository = RoomTigerGoatEndgameProgressRepository(database, null)
        runBlocking {
            repository.complete(TigerGoatEndgamePuzzle.FINAL_CAPTURE)
            repository.complete(TigerGoatEndgamePuzzle.CLOSE_ESCAPE)
        }
        fun node(suffix: String) = compose.onNodeWithTag("tiger_goat_endgame_$suffix")
        fun choose(suffix: String) { node(suffix).performScrollTo().assertIsEnabled().performClick() }
        fun solve(vararg points: Int) {
            awaitTag("tiger_goat_board")
            points.forEach(::tap)
            awaitTag("tiger_goat_endgame_completed")
            compose.onNodeWithText("返回关卡").performClick()
            awaitTag("tiger_goat_endgame_random")
        }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_modes_endgame").performScrollTo().performClick()
        awaitTag("tiger_goat_endgame_chapter_MEDIUM")
        choose("chapter_MEDIUM")
        choose("theme_GOAT_BLOCKADE")
        node("final-capture").assertDoesNotExist()
        node("triple-capture-pivot").assertDoesNotExist()
        node("place-last-exit").assertIsNotEnabled()
        node("random").assertIsNotEnabled()
        node("continue").performScrollTo().assertIsDisplayed()
        capture("chapter-locked")
        choose("continue")
        solve(6, 8, 18)
        node("chapter_MEDIUM").assertIsSelected()
        node("theme_GOAT_BLOCKADE").assertIsSelected()
        node("random").assertIsNotEnabled()
        choose("theme_TIGER_CAPTURE")
        node("turning-double-capture").assertDoesNotExist()
        node("triple-capture-pivot").performScrollTo().assertIsEnabled()
        capture("chapter-chains")
        choose("random")
        solve(2, 12, 22, 20)
        assertEquals(TigerGoatEndgameProgress(4), runBlocking { repository.load() })
        compose.onNodeWithText("中等篇 · 已通关 1/11").performScrollTo().assertIsDisplayed()
        choose("chapter_all")
        choose("theme_all")
        node("triple-capture-pivot").performScrollTo().assertIsDisplayed()
        capture("chapter-grid")
    }

    @Test fun themedRandomUsesUnlockedCatalogAndReplaysInProduction() {
        val repository = RoomTigerGoatEndgameProgressRepository(database, null)
        val tiger = compose.onNodeWithTag("tiger_goat_endgame_theme_TIGER_CAPTURE")
        val goat = compose.onNodeWithTag("tiger_goat_endgame_theme_GOAT_BLOCKADE")
        val all = compose.onNodeWithTag("tiger_goat_endgame_theme_all")
        val first = compose.onNodeWithTag("tiger_goat_endgame_final-capture")
        val second = compose.onNodeWithTag("tiger_goat_endgame_close-escape")
        val third = compose.onNodeWithTag("tiger_goat_endgame_turning-double-capture")
        val random = compose.onNodeWithTag("tiger_goat_endgame_random")

        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_modes_endgame").performScrollTo().performClick()
        awaitTag("tiger_goat_endgame_random")
        all.assertIsSelected()
        goat.performScrollTo().performClick()
        goat.assertIsSelected()
        first.assertDoesNotExist()
        third.assertDoesNotExist()
        second.performScrollTo().assertIsNotEnabled()
        random.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("当前主题暂无已解锁关卡。").performScrollTo().assertIsDisplayed()
        capture("tiger-endgame-themed-random-empty")

        tiger.performScrollTo().performClick()
        tiger.assertIsSelected()
        compose.onNodeWithText("1. 一跳制胜").assertExists()
        compose.onNodeWithText("3. 转向双跳 · 完成上一关后解锁").assertExists()
        second.assertDoesNotExist()
        third.assertIsNotEnabled()
        fun winFirstFromRandom() {
            random.performScrollTo().assertIsEnabled().performClick()
            awaitTag("tiger_goat_board")
            compose.onNodeWithText("一跳制胜").assertIsDisplayed()
            tap(6)
            tap(8)
            awaitTag("tiger_goat_endgame_completed")
            compose.onNodeWithText("返回关卡").performClick()
            tiger.assertIsSelected()
            second.assertDoesNotExist()
        }
        winFirstFromRandom()
        assertEquals(TigerGoatEndgameProgress(1), runBlocking { repository.load() })
        val firstClear = runBlocking { database.tigerGoatEndgameProgressDao().listAll().single().payload }
        winFirstFromRandom()
        assertArrayEquals(firstClear, runBlocking { database.tigerGoatEndgameProgressDao().listAll().single().payload })

        goat.performScrollTo().performClick()
        random.performScrollTo().assertIsEnabled().performClick()
        awaitTag("tiger_goat_board")
        compose.onNodeWithText("封住退路").assertIsDisplayed()
        tap(8)
        tap(14)
        awaitTag("tiger_goat_endgame_completed")
        compose.onNodeWithText("返回关卡").performClick()
        goat.assertIsSelected()
        assertEquals(TigerGoatEndgameProgress(2), runBlocking { repository.load() })
        tiger.performScrollTo().performClick()
        third.performScrollTo().assertIsEnabled()
        capture("tiger-endgame-themed-random-open")
        all.performScrollTo().performClick()
        all.assertIsSelected()
        second.assertExists()
    }

    @Test fun dailyOpensOutsideThemeAndSharesTheNativeFirstClear() {
        val repository = RoomTigerGoatEndgameProgressRepository(database, null)
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_modes_endgame").performScrollTo().performClick()
        awaitTag("tiger_goat_endgame_theme_GOAT_BLOCKADE")
        compose.onNodeWithText("残局奖励 · 0 星 / 0 积分").performScrollTo().assertIsDisplayed()
        val filter = compose.onNodeWithTag("tiger_goat_endgame_theme_GOAT_BLOCKADE")
        filter.performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_endgame_random").performScrollTo().assertIsNotEnabled()
        val today = LocalDate.now()
        compose.onNodeWithTag("tiger_goat_endgame_daily").performScrollTo().assertIsEnabled().performClick()
        awaitTag("tiger_goat_board")
        compose.onNodeWithText("一跳制胜").assertIsDisplayed()
        val opened = runBlocking { repository.load() }
        val choice = checkNotNull(opened.daily)
        assertEquals(0, opened.completed)
        assertEquals(TigerGoatEndgamePuzzle.FINAL_CAPTURE, choice.puzzle)
        assertTrue(choice.date in today..LocalDate.now())
        compose.onNodeWithText("每日挑战 · ${choice.date}").performScrollTo().assertIsDisplayed()
        capture("tiger-endgame-daily-open")

        tap(6)
        tap(8)
        awaitTag("tiger_goat_endgame_completed")
        compose.onNodeWithTag("tiger_goat_endgame_completed").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("残局奖励 · 1 星 / 10 积分").performScrollTo().assertIsDisplayed()
        capture("tiger-endgame-daily-win")
        assertEquals(opened.copy(completed = 1), runBlocking { repository.load() })
        compose.onNodeWithText("返回关卡").performClick()
        filter.assertIsSelected()
        compose.onNodeWithTag("tiger_goat_endgame_close-escape").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("简单篇 · 已通关 1/3").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("返回").performClick()
        awaitTag("tiger_goat_modes")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        awaitTag(TIGER_GOAT_LOCAL_TAG)
        compose.onNodeWithText("返回").performScrollTo().performClick()
        awaitTag(HOME_PROFILE_TAG)
        compose.onNodeWithTag(HOME_PROFILE_TAG).performScrollTo().performClick()
        val profileRewards = context.getString(R.string.profile_total_rewards, 1, 10)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(profileRewards).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(profileRewards).performScrollTo().assertIsDisplayed()
        capture("tiger-endgame-profile-reward")
    }

    private fun awaitTag(tag: String) = compose.waitUntil(10_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(point: Int) {
        val spec = TigerGoatEndgamePuzzle.FINAL_CAPTURE.open().use { it.spec }
        val board = compose.onNodeWithTag("tiger_goat_board")
        val bounds = board.fetchSemanticsNode().boundsInRoot
        val center = tigerGoatViewport(bounds.width, bounds.height, spec).centers[point]
        board.performTouchInput { click(Offset(center.x, center.y)) }
    }

    private fun capture(name: String) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        assertTrue(image.width > image.height)
        val directory = File(context.cacheDir, "tiger-goat-endgame-visual")
        check(directory.isDirectory || directory.mkdirs())
        File(directory, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
