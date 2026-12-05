package com.masterofchessstrategy.ui

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.createProductionGameBackupRepository
import com.masterofchessstrategy.endgame.ChineseChessEndgamePackParser
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLocalStorage
import com.masterofchessstrategy.games.lanzhou_mahjong.*
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoCheckpoint
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoArchive
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoControls
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoEngine
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoRow
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningProgressEntity
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.LocalDataWriterRetirement
import java.io.File
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual app NavHost, Room and Native. The debug activity owns a UUID DB and isolated legacy paths. */
class LanzhouMahjongProductionEntryInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()

    @Test fun automaticSelfDrawShowsNativePayments() = verifyAutomaticWinSettlement(
        seed = 61, winnerSeat = 1, payerSeat = null, caption = "自摸", screenshot = "auto-03-selfdraw",
        checkReplay = true,
    )

    @Test fun automaticDiscardWinShowsSevenPairsAndNativePayments() = verifyAutomaticWinSettlement(
        seed = 3141, winnerSeat = 2, payerSeat = 1, caption = "2 号席点炮 · 七对", screenshot = "auto-04-discardwin",
    )

    @Test fun automaticLastTileWinShowsReadyAndLastTileBonuses() = verifyAutomaticWinSettlement(
        seed = 315, winnerSeat = 1, payerSeat = null, caption = "自摸 · 报听胡 · 捉老鼠",
        screenshot = "auto-05-lasttile", difficulty = Difficulty.HARD,
    )

    @Test fun automaticKongWinShowsReadyAndKongDrawBonuses() = verifyAutomaticWinSettlement(
        seed = 857, winnerSeat = 1, payerSeat = null, caption = "自摸 · 报听胡 · 杠上开花",
        screenshot = "auto-06-kongwin", difficulty = Difficulty.HARD,
    )

    private fun verifyAutomaticWinSettlement(
        seed: Long,
        winnerSeat: Int,
        payerSeat: Int?,
        caption: String,
        screenshot: String,
        difficulty: Difficulty = Difficulty.EASY,
        checkReplay: Boolean = false,
    ) = withApp { f ->
        val (terminal, view) = LanzhouMahjongAutoEngine.create().use { engine ->
            var history = LanzhouMahjongAutoEngine.initial(seed, 0, 1)
            var actionSeed = 7L
            while (true) {
                check(actionSeed <= 1_007) { "Automatic round $seed did not finish" }
                val move = engine.next(history, difficulty, actionSeed++) ?: break
                history = move.history
            }
            val row = LanzhouMahjongAutoRow.from(LanzhouMahjongAutoCheckpoint(
                "auto-win", difficulty, actionSeed, 12L,
                LanzhouMahjongAutoControls(paused = true), history,
            ))
            row to engine.project(history)
        }
        assertFalse(view.outcome.falseWin)
        assertEquals(winnerSeat, view.outcome.winnerSeat)
        assertEquals(payerSeat, view.outcome.payerSeat)
        io {
            f.db.lanzhouMahjongLearningProgressDao().upsert(LanzhouMahjongLearningProgressEntity(0, 2, 10, 11))
            f.db.lanzhouMahjongAutoDao().insert(terminal)
        }
        enterMenu()
        compose.onNodeWithTag("lanzhou_mahjong_entry_auto").performScrollTo().performClick()
        val settlement = hasTestTag("lanzhou_auto_settlement")
        compose.waitUntil(15_000) { compose.onAllNodes(settlement).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(settlement).performScrollTo().assertIsDisplayed()
        compose.onNode(hasAnyAncestor(settlement) and hasText(caption)).assertIsDisplayed()
        view.netScores.forEachIndexed { seat, score ->
            val signedScore = if (score > 0) "+$score" else score.toString()
            compose.onNode(hasAnyAncestor(settlement) and hasText("${seat + 1} 号席 $signedScore")).assertIsDisplayed()
        }
        assertTrue(terminal.matches(checkNotNull(io { f.db.lanzhouMahjongAutoDao().find() })))
        capture(screenshot)
        if (checkReplay) {
            val total = checkNotNull(LanzhouMahjongNativeHistory.actionCount(terminal.history))
            val step = compose.onNodeWithTag("lanzhou_auto_replay_step")
            compose.onNodeWithTag("lanzhou_auto_replay").performScrollTo().performClick()
            step.assertTextEquals("复盘 $total / $total 步")
            compose.onNodeWithText("首步").performClick()
            step.assertTextEquals("复盘 0 / $total 步")
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("lanzhou_auto_phase").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(settlement).assertDoesNotExist()
            capture("auto-07-replay")
            compose.onNodeWithText("下一步").performClick()
            step.assertTextEquals("复盘 1 / $total 步")
            compose.onNodeWithText("终盘").performClick()
            compose.waitUntil(10_000) { compose.onAllNodes(settlement).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasAnyAncestor(settlement) and hasText(caption)).assertIsDisplayed()
            compose.onNodeWithText("返回演局终盘").performClick()
            compose.onNodeWithTag("lanzhou_auto_next").assertIsDisplayed()
            assertTrue(terminal.matches(checkNotNull(io { f.db.lanzhouMahjongAutoDao().find() })))
        }
    }

    @Test fun automaticNextRoundUsesNativeDealerAfterSaveRetry() = withApp { f ->
        var history = LanzhouMahjongAutoEngine.initial(25, 0, 1)
        var seed = 7L
        val dealer = LanzhouMahjongAutoEngine.create().use { engine ->
            while (true) {
                val move = engine.next(history, Difficulty.EASY, seed++) ?: break
                check(seed <= 1_007)
                history = move.history
            }
            engine.project(history).outcome.nextDealer
        }
        val terminal = LanzhouMahjongAutoRow.from(LanzhouMahjongAutoCheckpoint("auto-terminal", Difficulty.EASY,
            seed, 12L, LanzhouMahjongAutoControls(paused = true, speedPermille = 500), history))
        io {
            f.db.lanzhouMahjongLearningProgressDao().upsert(LanzhouMahjongLearningProgressEntity(0, 2, 10, 11))
            f.db.lanzhouMahjongAutoDao().insert(terminal)
        }
        enterMenu()
        compose.onNodeWithTag("lanzhou_mahjong_entry_auto").performScrollTo().performClick()
        val next = compose.onNodeWithTag("lanzhou_auto_next")
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("lanzhou_auto_next").fetchSemanticsNodes().isNotEmpty() }
        val archive = LanzhouMahjongAutoArchive(f.db, f.db.lanzhouMahjongAutoDao(), f.db.lanzhouMahjongAutoArchiveDao())
        compose.onNodeWithTag("lanzhou_auto_save_archive").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("已收藏本盘").fetchSemanticsNodes().isNotEmpty() }
        val savedAt = io { archive.page(0).single().savedAtEpochMillis }
        io {
            archive.save(terminal.checkpoint(), 100)
            assertEquals(savedAt, archive.page(0).single().savedAtEpochMillis)
        }
        capture("auto-01-terminal")
        compose.onNodeWithTag("lanzhou_auto_difficulty").assertTextEquals("本盘难度：简单")
        Difficulty.entries.forEach { difficulty ->
            compose.onNodeWithTag("lanzhou_auto_next_difficulty_${difficulty.code}").performScrollTo().assertIsEnabled()
        }
        compose.onNodeWithTag("lanzhou_auto_next_difficulty_${Difficulty.HARD.code}")
            .performScrollTo().performClick().assertIsSelected()
        assertTrue(terminal.matches(checkNotNull(io { f.db.lanzhouMahjongAutoDao().find() })))
        val db = f.db.openHelper.writableDatabase
        db.execSQL("CREATE TRIGGER qa_next_insert BEFORE INSERT ON lanzhou_mahjong_auto BEGIN SELECT RAISE(ABORT, 'owned test'); END")
        db.execSQL("CREATE TRIGGER qa_next_update BEFORE UPDATE ON lanzhou_mahjong_auto BEGIN SELECT RAISE(ABORT, 'owned test'); END")
        try {
            next.performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("lanzhou_auto_retry").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(terminal.matches(checkNotNull(io { f.db.lanzhouMahjongAutoDao().find() })))
        } finally {
            db.execSQL("DROP TRIGGER qa_next_insert")
            db.execSQL("DROP TRIGGER qa_next_update")
        }
        compose.onNodeWithTag("lanzhou_auto_retry").performScrollTo().performClick()
        compose.waitUntil(10_000) { io { f.db.lanzhouMahjongAutoDao().find()?.sessionId } != terminal.sessionId }
        val fresh = checkNotNull(io { f.db.lanzhouMahjongAutoDao().find() })
        assertEquals(0, LanzhouMahjongNativeHistory.actionCount(fresh.history))
        assertEquals(dealer, fresh.history[5].toInt())
        assertEquals(500, fresh.speedPermille)
        assertEquals(Difficulty.HARD.code, fresh.difficultyCode)
        assertTrue(fresh.paused)
        val backup = f.repository()
        val snapshot = io { backup.export(900L) }
        io {
            val saved = checkNotNull(archive.load(terminal.sessionId))
            assertArrayEquals(terminal.history, saved.history)
            assertEquals(savedAt, saved.savedAtEpochMillis)
            assertTrue(runCatching { archive.save(fresh.checkpoint(), 300) }.isFailure)
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("继续演局").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("lanzhou_auto_difficulty").performScrollTo().assertTextEquals("本盘难度：困难")
        capture("auto-02-next")
        compose.onNodeWithTag("lanzhou_auto_archive").performClick()
        val oldRound = compose.onNodeWithTag("lanzhou_auto_archive_open_${terminal.sessionId}")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("lanzhou_auto_archive_open_${terminal.sessionId}").fetchSemanticsNodes().isNotEmpty()
        }
        oldRound.performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("lanzhou_auto_settlement").fetchSemanticsNodes().isNotEmpty() }
        capture("auto-08-archive")
        compose.onNodeWithText("返回演局收藏").performClick()
        compose.onNodeWithText("删除", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("删除收藏").performClick()
        compose.waitUntil(10_000) { io { archive.page(0).isEmpty() } }
        io {
            backup.restore(snapshot)
            assertTrue(fresh.matches(checkNotNull(f.db.lanzhouMahjongAutoDao().find())))
            val restored = checkNotNull(f.db.lanzhouMahjongAutoArchiveDao().find(terminal.sessionId))
            assertArrayEquals(terminal.history, restored.history)
            assertEquals(savedAt, restored.savedAtEpochMillis)
        }
    }

    @Test fun automaticSeriesWaitsForReplayRestoresFromBackupAndStopsAtTheLimit() = withApp { f ->
        val difficulty = Difficulty.MEDIUM
        fun terminal(dealer: Int): Pair<ByteArray, Int> = LanzhouMahjongAutoEngine.create().use { engine ->
            var history = LanzhouMahjongAutoEngine.initial(25, dealer, 1)
            for (seed in 7L..1_007L) {
                val move = engine.next(history, difficulty, seed)
                    ?: return@use history to engine.project(history).outcome.nextDealer
                history = move.history
            }
            error("The native fixture did not finish")
        }
        val (history, nextDealer) = terminal(0)
        val first = LanzhouMahjongAutoRow.from(LanzhouMahjongAutoCheckpoint("series-first", difficulty,
            7L, 0L, LanzhouMahjongAutoControls(paused = true, speedPermille = 500), history))
        val dao = f.db.lanzhouMahjongAutoDao()
        fun row() = checkNotNull(io { dao.find() })
        io {
            f.db.lanzhouMahjongLearningProgressDao().upsert(LanzhouMahjongLearningProgressEntity(0, 2, 10, 11))
            dao.insert(first)
        }
        enterMenu()
        val open = compose.onNodeWithTag("lanzhou_mahjong_entry_auto")
        open.performScrollTo().performClick()
        compose.onNodeWithTag("lanzhou_auto_series_2").performScrollTo().performClick()
        compose.waitUntil(10_000) { row().seriesLimit == 2 }
        compose.onNodeWithTag("lanzhou_auto_pause").performScrollTo().performClick()
        compose.onNodeWithTag("lanzhou_auto_replay").performScrollTo().performClick()
        compose.onNodeWithTag("lanzhou_auto_replay_step").assertExists()
        android.os.SystemClock.sleep(3_000)
        assertEquals(first.sessionId, row().sessionId)
        assertFalse(row().paused)
        assertArrayEquals(history, row().history)
        compose.onNodeWithText("返回演局终盘").performClick()
        compose.waitUntil(15_000) { row().seriesRound == 2 }
        val second = row()
        assertNotEquals(first.sessionId, second.sessionId)
        assertEquals(difficulty.code, second.difficultyCode)
        assertEquals(nextDealer, second.history[5].toInt())
        compose.onNodeWithTag("lanzhou_auto_back").performClick()
        awaitMenu()
        val backup = f.repository()
        val snapshot = row()
        io { backup.restore(backup.export(900L)) }
        assertTrue(snapshot.matches(row()))
        val (secondHistory, _) = terminal(nextDealer)
        io { dao.upsert(snapshot.copy(paused = false, history = secondHistory)) }
        open.performScrollTo().performClick()
        compose.onNodeWithTag("lanzhou_auto_series_progress").performScrollTo().assertTextEquals("第 2 盘，共 2 盘")
        compose.onNodeWithText("已达到连续演局上限").performScrollTo().assertIsDisplayed()
        android.os.SystemClock.sleep(3_000)
        assertEquals(second.sessionId, row().sessionId)
        assertArrayEquals(secondHistory, row().history)
        capture("auto-08-series")
    }

    @Test fun automaticModeKeepsFormalPlayAndRestoresItsOwnRoomCheckpoint() = withApp { f ->
        io { f.db.lanzhouMahjongLearningProgressDao().upsert(LanzhouMahjongLearningProgressEntity(0, 2, 10, 11)) }
        enterMenu()
        compose.onNodeWithTag("lanzhou_mahjong_entry_new_easy").performScrollTo().performClick()
        awaitTable(f)
        val formal = checkNotNull(io { f.db.activeGameDao().find(3) })
        compose.onNodeWithText("返回").performScrollTo().performClick()
        awaitMenu()
        val open = compose.onNodeWithTag("lanzhou_mahjong_entry_auto")
        val toggle = compose.onNodeWithTag("lanzhou_auto_pause")
        fun auto() = io { f.db.lanzhouMahjongAutoDao().find() }
        open.performScrollTo().performClick()
        compose.waitUntil(15_000) { auto()?.paused == true }
        compose.onNodeWithTag("lanzhou_auto_speed_500").performScrollTo().performClick()
        compose.waitUntil(10_000) { auto()?.speedPermille == 500 }
        toggle.performScrollTo().performClick()
        compose.waitUntil(15_000) {
            (auto()?.let { LanzhouMahjongNativeHistory.actionCount(it.history) } ?: 0) >= 2
        }
        toggle.performScrollTo().performClick()
        compose.waitUntil(10_000) { auto()?.paused == true }
        compose.onNodeWithTag("lanzhou_auto_speed").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.75f) }
        compose.waitUntil(10_000) { auto()?.speedPermille == 1_750 }
        val paused = checkNotNull(auto())
        capture("auto-01-paused")
        compose.onNodeWithTag("lanzhou_auto_back").performClick()
        awaitMenu()
        val backup = f.repository()
        val wire = io { backup.export(900L) }
        assertTrue(wire.toString(Charsets.UTF_8).contains("\nLANZHOU_AUTO_ACTIVE|"))
        val restored = io { backup.restore(wire) }
        assertEquals(2, restored.activeSessionCount)
        awaitMenu()
        open.performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("继续演局").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(paused.matches(checkNotNull(auto())))
        assertEquals(formal, io { f.db.activeGameDao().find(3) })
    }

    @Test fun homeTenLessonsUnlockEasyAndActualGameCanSaveReturnResumeAndRecreate() = withApp { f ->
        enterMenu()
        compose.onNodeWithTag("lanzhou_mahjong_entry_new_easy").assertDoesNotExist()
        compose.onNodeWithTag("lanzhou_mahjong_entry_progress").assertTextEquals("已掌握 0/10 课")
        capture("flow-01-locked")
        compose.onNodeWithTag("lanzhou_mahjong_entry_learning").performScrollTo().performClick()
        compose.waitUntil(20_000) { f.learningOwnerOrNull()?.state?.value?.loaded == true }
        for ((index, lesson) in LanzhouMahjongLearningLibrary.lessons.withIndex()) {
            val owner = requireNotNull(f.learningOwnerOrNull())
            compose.waitUntil(20_000) { owner.state.value.lessonIndex == index && !owner.state.value.isBusy }
            compose.onNodeWithTag("lanzhou_mahjong_answer_${lesson.answerIndex}").performScrollTo().performClick()
            compose.waitUntil(20_000) { owner.state.value.let { !it.isBusy && !it.hasPendingSave && it.completedCount == index + 1 } }
            assertEquals(index + 1, io { f.db.lanzhouMahjongLearningProgressDao().readBoundedRows().single().completedCount })
            if (index != 9) compose.onNodeWithText("下一课").performScrollTo().performClick()
        }
        compose.onNodeWithTag("lanzhou_mahjong_learning_complete").performScrollTo().assertIsDisplayed()
        capture("flow-02-complete")
        val learning = requireNotNull(f.learningOwnerOrNull())
        compose.onNodeWithText("返回").performScrollTo().performClick()
        awaitMenu()
        io { learning.retirementCompletion.await() }
        compose.onNodeWithTag("lanzhou_mahjong_entry_progress").assertTextEquals("已掌握 10/10 课")
        capture("flow-03-unlocked")
        compose.onNodeWithTag("lanzhou_mahjong_entry_new_easy").performScrollTo().performClick()
        awaitTable(f)
        capture("flow-04-initial")
        val game = f.gameOwner()
        val table = requireNotNull(game.state.value.table)
        val discard = table.actions.first { it.kind == LanzhouMahjongActionKind.DISCARD }
        val index = table.view.seats[table.viewerSeat].concealedTiles.sorted().indexOf(discard.tile)
        assertTrue(index >= 0)
        val before = io { requireNotNull(f.db.activeGameDao().find(3)) }
        // Reach the outer page's action area before scrolling the nested horizontal hand row.
        compose.onNodeWithTag("lanzhou_mahjong_discard").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithTag("lanzhou_mahjong_hand_$index").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick().assertIsSelected()
        compose.onNodeWithTag("lanzhou_mahjong_discard").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        try {
            compose.waitUntil(20_000) { game.state.value.table?.let { !it.isBusy && !it.needsSave && it.view != table.view } == true }
        } catch (failure: Exception) {
            throw AssertionError("QA discard did not finish: state=${game.state.value}; " +
                "beforeActions=${before.acceptedMoveCount}; afterActions=${io { f.db.activeGameDao().find(3)?.acceptedMoveCount }}; " +
                "failures=${game.failures.map { it.toString() }}", failure)
        }
        val saved = io { requireNotNull(f.db.activeGameDao().find(3)) }
        assertTrue(saved.acceptedMoveCount > before.acceptedMoveCount)
        capture("flow-05-saved")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        awaitMenu()
        io { game.retirementCompletion.await() }
        assertEquals(saved, io { f.db.activeGameDao().find(3) })
        compose.onNodeWithTag("lanzhou_mahjong_entry_new_easy").assertDoesNotExist()
        compose.onNodeWithTag("lanzhou_mahjong_entry_resume").performScrollTo().assertTextEquals("继续简单对局")
        capture("flow-06-resume")
        compose.onNodeWithTag("lanzhou_mahjong_entry_resume").performClick()
        awaitTable(f)
        val resumed = f.gameOwner()
        assertNotSame(game, resumed)
        compose.activityRule.scenario.recreate()
        awaitTable(f)
        assertSame(resumed, f.gameOwner())
        assertEquals(saved, io { f.db.activeGameDao().find(3) })
        capture("flow-07-recreated")
        compose.onNodeWithTag("lanzhou_mahjong_restart").performScrollTo().performClick()
        compose.onNodeWithText("重开当前对局？").assertIsDisplayed()
        assertEquals(saved, io { f.db.activeGameDao().find(3) })
        capture("restart-01-confirm", includeDialog = true)
        compose.onNodeWithText("继续本局").performClick()
        assertEquals(saved, io { f.db.activeGameDao().find(3) })
        compose.onNodeWithTag("lanzhou_mahjong_restart").performClick()
        compose.onNodeWithTag("lanzhou_mahjong_restart_confirm").performClick()
        compose.waitUntil(20_000) { io {
            f.db.activeGameDao().find(3)?.let { it.sessionId != saved.sessionId } == true
        } }
        awaitTable(f)
        capture("restart-02-replaced")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        awaitMenu()
        capture("flow-08-returned")
        metadata("flow", mapOf("lessonsAnswered" to 10, "nativeDiscardSaved" to true, "sameVmAfterActivityRecreate" to true))
    }

    @Test fun invalidStoredLearningShowsRetryAndPreservesTheExactRow() = withApp { f ->
        val bad = LanzhouMahjongLearningProgressEntity(0, 99, 10, 17)
        io { f.db.lanzhouMahjongLearningProgressDao().upsert(bad) }
        enterMenu(expectError = true)
        compose.onNodeWithTag("lanzhou_mahjong_entry_new_easy").assertDoesNotExist()
        compose.onNodeWithTag("lanzhou_mahjong_entry_resume").assertDoesNotExist()
        compose.onNodeWithTag("lanzhou_mahjong_entry_error").assertTextEquals("菜单进度读取失败，请重试。原记录已保留")
        capture("invalid-01-error")
        compose.onNodeWithTag("lanzhou_mahjong_entry_refresh").performScrollTo().performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("lanzhou_mahjong_entry_error").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf(bad), io { f.db.lanzhouMahjongLearningProgressDao().readBoundedRows() })
        compose.onNodeWithTag("lanzhou_mahjong_entry_back").performScrollTo().performClick()
        compose.onNodeWithTag(HOME_SETTINGS_TAG).assertExists()
        capture("invalid-02-home")
        metadata("invalid", mapOf("invalidRowPreserved" to true))
    }

    @Test fun productionBackupRestoreReplacesMenuOwnerAndNewGameUsesTheNewEpoch() = withApp { f ->
        io { f.db.lanzhouMahjongLearningProgressDao().upsert(LanzhouMahjongLearningProgressEntity(0, 2, 10, 11)) }
        enterMenu()
        val old = f.entryOwner()
        val backup = f.repository()
        val bytes = io { backup.export(900) }
        capture("restore-01-before")
        io { backup.restore(bytes); old.retirementCompletion.await() }
        compose.waitUntil(20_000) { f.entryOwnerOrNull()?.let { it !== old && it.state.value.facts?.tutorialCompleted == true } == true }
        assertNotSame(old, f.entryOwner())
        capture("restore-02-menu")
        compose.onNodeWithTag("lanzhou_mahjong_entry_new_easy").performScrollTo().performClick()
        awaitTable(f)
        capture("restore-03-game")
        metadata("restore", mapOf("oldMenuRetired" to true, "newEpochGameCreated" to true))
    }

    private fun enterMenu(expectError: Boolean = false) {
        compose.onNodeWithText("兰州麻将").performScrollTo().assertIsEnabled().performClick()
        if (expectError) compose.waitUntil(20_000) { compose.onAllNodesWithTag("lanzhou_mahjong_entry_error").fetchSemanticsNodes().isNotEmpty() }
        else awaitMenu()
    }
    private fun awaitMenu() = compose.waitUntil(20_000) {
        compose.onAllNodesWithTag("lanzhou_mahjong_entry_progress").fetchSemanticsNodes().isNotEmpty()
    }
    private fun awaitTable(f: Fixture) = compose.waitUntil(20_000) {
        f.gameOwnerOrNull()?.state?.value?.table?.let { !it.isBusy && !it.needsSave && !it.needsAdvance && !it.blocked } == true
    }

    private fun directory(): File {
        val token = requireNotNull(InstrumentationRegistry.getArguments().getString("mocsVisualToken"))
        require(token.matches(Regex("qa-[a-f0-9]{32}")))
        return File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "mocs-visual/$token").apply { check(isDirectory || mkdirs()) }
    }
    private fun capture(name: String, includeDialog: Boolean = false) {
        require(name.matches(Regex("(?:auto|flow|invalid|restore|restart)-0[1-8]-[a-z]+")))
        compose.waitForIdle()
        val file = File(directory(), "$name.png")
        check(!file.exists())
        val bitmap = if (includeDialog) checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            else compose.onRoot().captureToImage().asAndroidBitmap()
        try { file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }
    private fun metadata(prefix: String, details: Map<String, Any>) {
        val file = File(directory(), "$prefix-metadata.json")
        check(!file.exists())
        val value = JSONObject(details).put("fontScale", compose.activity.resources.configuration.fontScale)
            .put("defaultDatabaseTouched", false).put("actualAppNavigation", true)
        file.writeText(value.toString(2))
    }

    private inner class Fixture {
        val db = compose.activity.ownedDatabase
        val writers = LocalDataWriterRegistry.forDatabase(db)
        fun entryOwnerOrNull() = writers.snapshot().filterIsInstance<LanzhouMahjongEntryViewModel>().singleOrNull { !it.state.value.retired }
        fun entryOwner() = requireNotNull(entryOwnerOrNull())
        fun learningOwnerOrNull() = writers.snapshot().filterIsInstance<LanzhouMahjongLearningViewModel>().singleOrNull { !it.state.value.retired }
        fun gameOwnerOrNull() = writers.snapshot().filterIsInstance<LanzhouMahjongGameViewModel>().singleOrNull { !it.state.value.retired && !it.retirementCompletion.isCompleted }
        fun gameOwner() = requireNotNull(gameOwnerOrNull())
        fun repository() = createProductionGameBackupRepository(db,
            ChineseChessEndgamePackParser.loadBundled(compose.activity.assets),
            GoLocalStorage(db, object : ContextWrapper(compose.activity.applicationContext) {
                override fun getApplicationContext(): Context = this
                override fun getDataDir(): File = compose.activity.ownedLegacyDirectory
                override fun getFileStreamPath(name: String): File {
                    require(name.matches(Regex("[a-z0-9-]+\\.bin")))
                    return File(compose.activity.ownedLegacyDirectory, name)
                }
            }), FangqiLocalStorage.forDatabase(db)) { bytes ->
                NativeChineseChessEngine().use { it.restore(bytes) == RestoreResult.Restored }
            }
        fun close() {
            var receipts = emptyList<Deferred<Unit>>()
            var jobs = emptyList<Job>()
            val name = compose.activity.ownedDatabaseName
            val legacy = compose.activity.ownedLegacyDirectory
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent {}
                val owners = writers.snapshot()
                jobs = owners.mapNotNull { it.viewModelScope.coroutineContext[Job] }
                receipts = owners.filterIsInstance<LocalDataWriterRetirement>().map { it.beginRetirement() }
                activity.viewModelStore.clear()
            }
            io { receipts.awaitAll(); jobs.joinAll() }
            assertTrue(writers.snapshot().isEmpty())
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(name))
            assertTrue(legacy.listFiles()!!.isEmpty())
            assertTrue(legacy.delete())
        }
    }
    private fun withApp(block: (Fixture) -> Unit) {
        val fixture = Fixture()
        try { block(fixture) } finally { fixture.close() }
    }
    private fun <T> io(operation: suspend () -> T): T = runBlocking {
        withTimeout(30_000) { withContext(Dispatchers.IO) { operation() } }
    }
}
