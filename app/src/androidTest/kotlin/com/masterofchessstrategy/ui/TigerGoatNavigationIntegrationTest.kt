package com.masterofchessstrategy.ui

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.data.toGameRecord
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatActionKind
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatOutcome
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatPhase
import com.masterofchessstrategy.games.tiger_goat.TigerGoatBoardSpec
import com.masterofchessstrategy.games.tiger_goat.TigerGoatEdge
import com.masterofchessstrategy.games.tiger_goat.TigerGoatPoint
import com.masterofchessstrategy.games.tiger_goat.TigerGoatRecordedRound
import com.masterofchessstrategy.games.tiger_goat.TigerGoatWinner
import com.masterofchessstrategy.games.tiger_goat.TigerGoatTutorialPractice
import com.masterofchessstrategy.games.tiger_goat.TigerGoatTutorialProgress
import com.masterofchessstrategy.games.tiger_goat.TigerGoatTutorialStep
import com.masterofchessstrategy.games.tiger_goat.tigerGoatViewport
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatBackupAdapter
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatCompletedBackupAdapter
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoCheckpoint
import com.masterofchessstrategy.games.tiger_goat.data.TigerGoatAutoOpening
import com.masterofchessstrategy.games.tiger_goat.data.completedTigerGoatRecord
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Real Home/NavHost/VM/Room/Native path; this test owns only its UUID disk database. */
class TigerGoatNavigationIntegrationTest {
    @get:Rule val compose = createAndroidComposeRule<TigerGoatNavigationCheckActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private lateinit var databaseName: String
    private lateinit var database: MocsDatabase

    @Before fun prepare() {
        database = compose.activity.ownedDatabase
        databaseName = compose.activity.ownedDatabaseName
    }
    @After fun cleanup() {
        compose.activityRule.scenario.close()
        runBlocking { awaitLocalDataWriters(LocalDataWriterRegistry.forDatabase(database).snapshot()) {} }
        TigerGoatNavigationCheckActivity.closeOwnedDatabase(databaseName)
        assertTrue(context.deleteDatabase(databaseName))
    }

    @Test fun actualMenuMoveExitReenterAndUndoKeepTheDiskCheckpoint() {
        enterFromHome()
        awaitCheckpoint(0)
        saveImage("opening")
        tapPoint(6)
        awaitCheckpoint(1)
        compose.onNodeWithText("羊放置一只，待摆 14 只").assertIsDisplayed()
        saveImage("removed")
        val checkpoint = runBlocking { database.activeGameDao().find(5)!! }
        compose.onNodeWithText("返回").performClick()
        compose.waitUntil(10_000) { LocalDataWriterRegistry.forDatabase(database).snapshot().isEmpty() }
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        chooseLocal()
        awaitCheckpoint(1)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("羊放置一只，待摆 14 只").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(checkpoint, runBlocking { database.activeGameDao().find(5)!! })
        saveImage("restored")
        checkScrollableControls("controls-restored")
        compose.onNodeWithText("悔棋").performScrollTo().performClick()
        awaitCheckpoint(0)
        compose.onNodeWithText("老虎先从中央环移去一只羊").assertIsDisplayed()
    }

    @Test fun localSoundWaitsForTheDiskWriteAndHonorsTheSetting() {
        fun audio() = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("dumpsys audio"))
            .bufferedReader().use { it.readText() }
        val owner = "(?:package:com\\.masterofchessstrategy|uid/pid:${Process.myUid()}/${Process.myPid()})"
        val newPlayer = Regex("new player piid:(\\d+)[^\\r\\n]*$owner\\b")
        fun players() = newPlayer.findAll(audio()).map { it.groupValues[1] }.toSet()
        fun started(id: String) = Regex("player piid:$id (?:event|state):started\\b").containsMatchIn(audio())
        fun setSound(enabled: Boolean) {
            compose.onNodeWithTag(HOME_SETTINGS_TAG).performScrollTo().performClick()
            val setting = compose.onNodeWithTag(SETTINGS_SOUND_TAG).performScrollTo()
            if ((runBlocking { database.appSettingsDao().find()?.soundEnabled } ?: true) != enabled) setting.performClick()
            if (enabled) setting.assertIsOn() else setting.assertIsOff()
            compose.onNodeWithText("返回").performScrollTo().performClick()
        }
        setSound(true)
        val before = players()
        enterFromHome()
        awaitCheckpoint(0)
        compose.waitUntil(5_000) { (players() - before).isNotEmpty() }
        val active = (players() - before).single()
        val sql = database.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER fail_tiger_sound BEFORE INSERT ON active_games WHEN NEW.gameTypeCode = 5 " +
            "BEGIN SELECT RAISE(ABORT, 'QA tiger sound'); END")
        try {
            tapPoint(6)
            compose.waitUntil(10_000) { compose.onAllNodesWithText("重试保存").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(0, runBlocking { database.activeGameDao().find(5)?.acceptedMoveCount })
            assertFalse(started(active))
        } finally { sql.execSQL("DROP TRIGGER fail_tiger_sound") }
        compose.onNodeWithText("重试保存").performClick()
        awaitCheckpoint(1)
        compose.waitUntil(5_000) { started(active) }
        saveImage("sound-committed")
        compose.onNodeWithText("返回").performClick()
        compose.waitUntil(5_000) { "releasing player piid:$active" in audio() }
        compose.onNodeWithText("返回").performScrollTo().performClick()
        setSound(false)
        val beforeMuted = players()
        enterFromHome()
        awaitCheckpoint(1)
        compose.waitUntil(5_000) { (players() - beforeMuted).isNotEmpty() }
        val muted = (players() - beforeMuted).single()
        compose.onNodeWithText("悔棋").performScrollTo().performClick()
        awaitCheckpoint(0)
        tapPoint(6)
        awaitCheckpoint(1)
        assertFalse(started(muted))
    }

    @Test fun formalModeRequiresTutorialConfirmsReplacementAndResumesTheRealAiTurn() {
        enterFromHome()
        awaitCheckpoint(0)
        tapPoint(6)
        awaitCheckpoint(1)
        val local = runBlocking { database.activeGameDao().find(5)!! }
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        val start = compose.onNodeWithTag("tiger_goat_start_formal_1")
        start.performScrollTo().assertIsNotEnabled()
        saveImage("formal-locked")
        compose.onNodeWithTag("tiger_goat_modes_tutorial").performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_tutorial").assertExists()
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        compose.onNodeWithText("返回模式选择").performClick()
        start.performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("取消").performClick()
        assertEquals(local, runBlocking { database.activeGameDao().find(5) })
        start.performScrollTo().performClick()
        saveImage("formal-confirm", system = true)
        compose.onNodeWithText("确认替换").performClick()
        awaitFormalBoard()
        awaitCheckpoint(0)
        tapPoint(6)
        awaitCheckpoint(2)
        val formal = runBlocking { database.activeGameDao().find(5)!! }
        assertNotEquals(local.sessionId, formal.sessionId)
        assertEquals(1, formal.modeCode)
        saveImage("formal-ai-reply")
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_resume_formal").performScrollTo().performClick()
        awaitFormalBoard()
        awaitCheckpoint(2)
        assertEquals(formal, runBlocking { database.activeGameDao().find(5) })
        compose.onNodeWithText("悔棋").performScrollTo().performClick()
        awaitCheckpoint(0)
        compose.onNodeWithText("老虎先从中央环移去一只羊").assertIsDisplayed()
    }

    @Test fun automaticModePlaysBothSidesAndRestoresPausedSpeedFromDisk() {
        fun saved() = runBlocking { database.activeGameDao().find(5) }
        fun openModes() {
            compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        }
        val choose = compose.onNodeWithTag("tiger_goat_choose_auto")
        val pause = compose.onNodeWithTag("tiger_goat_auto_pause")
        val halfSpeed = compose.onNodeWithTag("tiger_goat_auto_speed_500")
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        openModes()
        choose.performScrollTo().assertIsEnabled().performClick()
        awaitCheckpoint(0)
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("tiger_goat_auto_pause").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(StoredGameMode.AI_AUTO_PLAY.code, saved()!!.modeCode)
        assertTrue(saved()!!.autoPlayPaused)

        halfSpeed.performScrollTo().performClick()
        compose.waitUntil(10_000) { saved()?.autoPlaySpeedPermille == 500 }
        pause.performScrollTo().performClick()
        compose.waitUntil(15_000) { (saved()?.acceptedMoveCount ?: 0) >= 2 }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("tiger_goat_auto_pause") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        pause.performScrollTo().performClick()
        compose.waitUntil(10_000) { saved()?.autoPlayPaused == true }
        compose.onNodeWithTag("tiger_goat_auto_speed").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.75f) }
        compose.waitUntil(10_000) { saved()?.autoPlaySpeedPermille == 1_750 }
        val paused = checkNotNull(saved())
        saveImage("auto-paused")
        compose.onNodeWithTag("tiger_goat_auto_back").performClick()

        openModes()
        choose.performScrollTo().assertTextEquals("继续自动演局").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("继续演局").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(paused, saved())
        pause.performScrollTo().performClick()
        compose.waitUntil(10_000) { (saved()?.acceptedMoveCount ?: 0) > paused.acceptedMoveCount }
        assertEquals(paused.sessionId, saved()!!.sessionId)
    }

    @Test fun automaticReplayShowsEachJumpInTheSameTigerTurn() {
        val opening = TigerGoatAutoOpening.RING_RETURN
        val checkpoint = NativeTigerGoatSession().use { native ->
            opening.applyTo(native)
            assertEquals(2, native.snapshot().actionCount)
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.CAPTURE, 10, 12)))
            val first = native.snapshot()
            assertEquals(3, first.actionCount)
            assertEquals(2, first.captured)
            assertEquals(TigerGoatPhase.CAPTURE_CHAIN, first.phase)
            assertEquals(setOf(10, 12), first.visited)
            assertEquals(1, first.side)
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.CAPTURE, 12, 2)))
            val second = native.snapshot()
            assertEquals(4, second.actionCount)
            assertEquals(3, second.captured)
            assertEquals(TigerGoatPhase.PLAY, second.phase)
            assertTrue(second.visited.isEmpty())
            assertEquals(2, second.side)
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.RESIGN)))
            TigerGoatAutoCheckpoint(
                TigerGoatActiveArchive("auto-replay-capture-chain", native.serialize(), native.snapshot().actionCount, 100L),
                opening = opening,
            )
        }
        val terminal = checkpoint.toEntity()
        runBlocking {
            for (step in 0..3) TigerGoatTutorialProgress(database).complete(step)
            database.activeGameDao().upsert(terminal)
        }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_choose_auto").performScrollTo().performClick()
        awaitRecordNode(hasTestTag("tiger_goat_auto_open_replay"))
        compose.onNodeWithTag("tiger_goat_auto_open_replay").performScrollTo().performClick()
        val replayStep = compose.onNodeWithTag("tiger_goat_record_step")
        val next = compose.onNodeWithText("下一步")
        replayStep.performScrollTo().assertTextEquals("0 / 5 步")
        repeat(2) { next.performScrollTo().performClick() }
        awaitRecordNode(hasContentDescription("老虎，落点 10"))
        replayStep.assertTextEquals("2 / 5 步")
        next.performScrollTo().performClick()
        awaitRecordNode(hasContentDescription("老虎，落点 12"))
        replayStep.assertTextEquals("3 / 5 步")
        compose.onNodeWithContentDescription("空点，落点 11").assertExists()
        compose.onNodeWithContentDescription("羊，落点 7").assertExists()
        compose.onNodeWithText("老虎可继续跳吃，也可结束本回合").assertExists()
        saveImage("auto-replay-chain-first")
        next.performScrollTo().performClick()
        awaitRecordNode(hasContentDescription("老虎，落点 2"))
        replayStep.assertTextEquals("4 / 5 步")
        compose.onNodeWithContentDescription("空点，落点 7").assertExists()
        compose.onNodeWithContentDescription("空点，落点 12").assertExists()
        compose.onNodeWithText("羊放置一只，待摆 13 只").assertExists()
        saveImage("auto-replay-chain-second")
        next.performScrollTo().performClick()
        replayStep.assertTextEquals("5 / 5 步")
        awaitRecordNode(hasText("老虎获胜"))
        compose.onNodeWithText("返回演局").performScrollTo().performClick()
        runBlocking {
            assertEquals(terminal, database.activeGameDao().find(GameType.TIGER_AND_GOAT.code))
            assertTrue(database.gameRecordDao().listAll().isEmpty())
        }
    }

    @Test fun automaticReplayShowsVoluntaryStopAsItsOwnReversibleStep() {
        val opening = TigerGoatAutoOpening.RING_RETURN
        val terminal = NativeTigerGoatSession().use { native ->
            opening.applyTo(native)
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.CAPTURE, 10, 12)))
            val chain = native.snapshot()
            val secondJump = TigerGoatAction(TigerGoatActionKind.CAPTURE, 12, 2)
            assertTrue(secondJump in native.legalActions())
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.END_CHAIN)))
            val stopped = native.snapshot()
            assertEquals(chain.board, stopped.board)
            assertEquals(chain.captured, stopped.captured)
            assertEquals(chain.actionCount + 1, stopped.actionCount)
            assertEquals(TigerGoatPhase.PLAY, stopped.phase)
            assertEquals(2, stopped.side)
            assertTrue(stopped.visited.isEmpty())
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.RESIGN)))
            val archive = TigerGoatActiveArchive(
                "auto-replay-voluntary-stop", native.serialize(), native.snapshot().actionCount, 100L,
            )
            TigerGoatAutoCheckpoint(archive, opening = opening).toEntity()
        }
        runBlocking {
            repeat(4) { TigerGoatTutorialProgress(database).complete(it) }
            database.activeGameDao().upsert(terminal)
        }

        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_choose_auto").performScrollTo().performClick()
        awaitRecordNode(hasTestTag("tiger_goat_auto_open_replay"))
        val open = compose.onNodeWithTag("tiger_goat_auto_open_replay")
        open.performScrollTo().performClick()
        val step = compose.onNodeWithTag("tiger_goat_record_step")
        val previous = compose.onNodeWithText("上一步")
        val next = compose.onNodeWithText("下一步")
        val tigerTurn = "老虎可继续跳吃，也可结束本回合"
        val goatTurn = "羊放置一只，待摆 13 只"

        fun assertFrame(index: Int, turn: String) {
            awaitRecordNode(hasText(turn))
            step.assertTextEquals("$index / 5 步")
            compose.onNodeWithContentDescription("老虎，落点 12").assertExists()
            compose.onNodeWithContentDescription("空点，落点 11").assertExists()
            compose.onNodeWithContentDescription("羊，落点 7").assertExists()
            compose.onNodeWithText(turn).performScrollTo().assertIsDisplayed()
        }

        repeat(3) { next.performScrollTo().performClick() }
        assertFrame(3, tigerTurn)
        next.performScrollTo().performClick()
        assertFrame(4, goatTurn)
        saveImage("auto-replay-voluntary-stop")
        previous.performScrollTo().performClick()
        assertFrame(3, tigerTurn)
        saveImage("auto-replay-voluntary-stop-rewind")
        compose.onNodeWithText("终局").performScrollTo().performClick()
        awaitRecordNode(hasText("老虎获胜"))
        step.assertTextEquals("5 / 5 步")

        compose.onNodeWithText("返回演局").performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_auto_game").assertIsDisplayed()
        compose.onNodeWithText("已走 5 步 · 已吃 2 只羊").performScrollTo().assertIsDisplayed()
        open.performScrollTo().performClick()
        step.performScrollTo().assertTextEquals("0 / 5 步")
        previous.assertIsNotEnabled()
        runBlocking {
            assertEquals(terminal, database.activeGameDao().find(GameType.TIGER_AND_GOAT.code))
            assertTrue(database.gameRecordDao().listAll().isEmpty())
        }
    }

    @Test fun formalRecordPlaysAtDifferentRatesAndPausesBeforeChangingSteps() {
        val record = NativeTigerGoatSession().use { native ->
            TigerGoatAutoOpening.RING_RETURN.applyTo(native)
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.CAPTURE, 10, 12)))
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.CAPTURE, 12, 2)))
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.RESIGN)))
            val finished = native.snapshot()
            val archive = TigerGoatActiveArchive("timed-tiger-replay", native.serialize(), finished.actionCount, 100L)
            checkNotNull(completedTigerGoatRecord(archive, 0, finished.outcome))
        }
        runBlocking { assertTrue(database.gameRecordDao().insert(record) != -1L) }
        compose.onNodeWithTag(HOME_RECORDS_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("record_game_5").performClick()
        compose.onNodeWithText("回放").assertIsEnabled().performClick()
        awaitRecordNode(hasTestTag("tiger_goat_record_play"))
        val play = compose.onNodeWithTag("tiger_goat_record_play")
        val step = compose.onNodeWithTag("tiger_goat_record_step")
        val next = compose.onNodeWithText("下一步")
        val slow = compose.onNodeWithTag("tiger_goat_record_speed_500")
        val fast = compose.onNodeWithTag("tiger_goat_record_speed_4000")

        repeat(2) { next.performScrollTo().performClick() }
        awaitRecordNode(hasContentDescription("老虎，落点 10") and hasAnyAncestor(hasTestTag("tiger_goat_board")))
        slow.performScrollTo().performClick().assertIsSelected()
        play.performScrollTo().assertIsEnabled().performClick()
        awaitRecordNode(hasText("老虎可继续跳吃，也可结束本回合"))
        play.performScrollTo().assertTextEquals("暂停播放").performClick()
        step.assertTextEquals("3 / 5 步")
        compose.onNodeWithContentDescription("老虎，落点 12").assertExists()
        saveImage("record-playback-paused")
        SystemClock.sleep(2_100)
        step.assertTextEquals("3 / 5 步")

        play.performScrollTo().performClick()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        SystemClock.sleep(2_100)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        play.performScrollTo().assertTextEquals("播放棋谱")
        step.assertTextEquals("3 / 5 步")

        play.performClick()
        compose.onNodeWithText("上一步").performScrollTo().performClick()
        play.performScrollTo().assertTextEquals("播放棋谱")
        step.assertTextEquals("2 / 5 步")
        fast.performScrollTo().performClick().assertIsSelected()
        awaitRecordNode(hasTestTag("tiger_goat_record_play") and isEnabled())
        play.performScrollTo().performClick()
        awaitRecordNode(hasText("老虎获胜"))
        step.assertTextEquals("5 / 5 步")
        play.performScrollTo().assertTextEquals("播放棋谱").assertIsNotEnabled()
        saveImage("record-playback-terminal")
        assertEquals(record, runBlocking { database.gameRecordDao().find(record.recordId) })
    }

    private fun awaitRecordNode(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun automaticSeriesReturnsToTheSameOpeningAndStopsAtItsLimit() {
        val opening = TigerGoatAutoOpening.RING_RETURN
        val (initialBytes, terminal) = NativeTigerGoatSession().use { native ->
            opening.applyTo(native)
            val initial = native.serialize()
            assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.RESIGN)))
            val archive = TigerGoatActiveArchive("series-terminal", native.serialize(), native.snapshot().actionCount, 100L)
            initial to TigerGoatAutoCheckpoint(archive, paused = false, speed = 500, opening = opening, roundLimit = 2)
        }
        fun row() = runBlocking { database.activeGameDao().find(5)!! }
        runBlocking {
            for (step in 0..3) TigerGoatTutorialProgress(database).complete(step)
            database.activeGameDao().upsert(terminal.toEntity())
        }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        fun open() {
            compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
            compose.onNodeWithTag("tiger_goat_choose_auto").performScrollTo().performClick()
        }
        open()
        compose.waitUntil(15_000) { row().sessionId != terminal.archive.sessionId }
        val next = TigerGoatAutoCheckpoint.from(row())
        assertEquals(1, next.completedRounds)
        assertEquals(500, next.speed)
        assertEquals(opening, next.opening)
        assertArrayEquals(initialBytes, next.archive.engineState)
        compose.onNodeWithTag("tiger_goat_auto_back").performClick()
        val last = terminal.copy(completedRounds = 1).toEntity()
        runBlocking { database.activeGameDao().upsert(last) }
        open()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("tiger_goat_auto_next").fetchSemanticsNodes().isNotEmpty()
        }
        saveImage("auto-series-limit")
        compose.onNodeWithTag("tiger_goat_auto_open_replay").performScrollTo().performClick()
        val replayStep = compose.onNodeWithTag("tiger_goat_record_step")
        replayStep.performScrollTo().assertTextEquals("0 / ${last.acceptedMoveCount} 步")
        compose.onNodeWithText("下一步").performScrollTo().performClick()
        replayStep.assertTextEquals("1 / ${last.acceptedMoveCount} 步")
        compose.onNodeWithText("终局").performScrollTo().performClick()
        replayStep.assertTextEquals("${last.acceptedMoveCount} / ${last.acceptedMoveCount} 步")
        saveImage("auto-series-replay")
        compose.onNodeWithText("返回演局").performScrollTo().performClick()
        assertEquals(last, row())
        assertTrue(runBlocking { database.gameRecordDao().listAll().isEmpty() })
        val highlight = compose.onNodeWithTag("tiger_goat_auto_highlight")
        highlight.performScrollTo().performClick()
        compose.waitUntil(10_000) {
            runBlocking { database.gameRecordDao().find(last.sessionId)?.isFavorite } == true
        }
        highlight.performScrollTo().performClick()
        compose.onNodeWithText("已保存到棋谱收藏").performScrollTo().assertIsDisplayed()
        saveImage("auto-series-highlight")
        runBlocking {
            val saved = database.gameRecordDao().listAll().single()
            assertEquals(StoredGameMode.AI_AUTO_PLAY.code, saved.modeCode)
            assertArrayEquals(last.engineState, saved.engineState)
            val adapter = TigerGoatCompletedBackupAdapter()
            val archived = adapter.prepareRestore(adapter.read(database).single())
            val activeAdapter = TigerGoatBackupAdapter()
            val active = activeAdapter.prepareRestore(activeAdapter.read(database).single())
            adapter.validatePreparedSnapshot(listOf(active, archived))
            val replay = TigerGoatRecordedRound.open(checkNotNull(saved.toGameRecord()))
            assertEquals(saved.moveCount, replay.stepCount)
            val winner = if (saved.resultCode == 1) TigerGoatWinner.TIGER else TigerGoatWinner.GOAT
            assertEquals(winner, replay.frame(replay.stepCount).second.winner)
        }
        compose.onNodeWithTag("tiger_goat_auto_next").performScrollTo().performClick()
        compose.waitUntil(10_000) { row().sessionId != last.sessionId }
        val reset = TigerGoatAutoCheckpoint.from(row())
        assertEquals(0, reset.completedRounds)
        assertTrue(reset.paused)
        assertArrayEquals(initialBytes, reset.archive.engineState)
    }

    @Test fun specifiedAutomaticOpeningSurvivesResumeAndBackupRejectsAnotherPrefix() {
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_auto_opening_1").performScrollTo().performClick()
        awaitCheckpoint(2)
        compose.onNodeWithText("中央还位").assertIsDisplayed()
        val initial = runBlocking { database.activeGameDao().find(5)!! }
        NativeTigerGoatSession().use {
            assertEquals(0, it.apply(TigerGoatAction(TigerGoatActionKind.REMOVE_GOAT, from = 6)))
            assertEquals(0, it.apply(TigerGoatAction(TigerGoatActionKind.PLACE_GOAT, to = 6)))
            assertArrayEquals(it.serialize(), initial.engineState)
        }
        saveImage("auto-specified-opening")
        val pause = compose.onNodeWithTag("tiger_goat_auto_pause")
        pause.performScrollTo().performClick()
        compose.waitUntil(15_000) { runBlocking { database.activeGameDao().find(5)!!.acceptedMoveCount > 2 } }
        compose.onNodeWithTag("tiger_goat_auto_back").performClick()
        val saved = runBlocking { database.activeGameDao().find(5)!! }
        val adapter = TigerGoatBackupAdapter()
        val record = runBlocking { adapter.read(database).single() }
        val prepared = adapter.prepareRestore(record)
        assertEquals(saved.sessionId, prepared.sessionId)
        val changed = record.fields.toMutableList().apply { set(lastIndex, "2") }
        val rejected = runCatching { adapter.prepareRestore(GameBackupRecord(record.kind, changed)) }
        assertTrue(rejected.exceptionOrNull() is IllegalArgumentException)

        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_auto_opening_2").performScrollTo().performClick()
        compose.onNodeWithText("取消").performClick()
        assertEquals(saved, runBlocking { database.activeGameDao().find(5) })
        compose.onNodeWithTag("tiger_goat_choose_auto").performScrollTo().performClick()
        compose.onNodeWithText("中央还位").assertIsDisplayed()
    }

    @Test fun goatSideStartsWithAnAiOpeningRemoval() {
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_start_formal_2").performScrollTo().performClick()
        awaitFormalBoard()
        awaitCheckpoint(1)
        compose.onNodeWithText("正式人机 · 简单 · 执羊").assertIsDisplayed()
        compose.onNodeWithText("羊放置一只，待摆 14 只").assertIsDisplayed()
        val row = runBlocking { database.activeGameDao().find(5)!! }
        assertEquals(1, row.playerIndex)
        assertEquals(1, row.modeCode)
    }

    @Test fun damagedFormalCheckpointIsReplacedOnlyAfterRecoveryConfirmation() {
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_start_formal_1").performScrollTo().performClick()
        awaitFormalBoard()
        awaitCheckpoint(0)
        compose.onNodeWithText("返回").performClick()
        val damaged = runBlocking {
            val previous = checkNotNull(database.activeGameDao().find(5))
            val corrupted = previous.engineState.copyOf().apply {
                this[lastIndex] = (last().toInt() xor 1).toByte()
            }
            previous.copy(engineState = corrupted).also { database.activeGameDao().upsert(it) }
        }
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_resume_formal").performScrollTo().performClick()
        val restart = compose.onNodeWithTag("tiger_goat_recovery_restart")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("tiger_goat_recovery_restart").fetchSemanticsNodes().isNotEmpty()
        }
        restart.performClick()
        compose.onNodeWithText("覆盖损坏存档并重开？").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        assertEquals(damaged, runBlocking { database.activeGameDao().find(5) })
        restart.performClick()
        compose.onNodeWithTag("tiger_goat_recovery_confirm").performClick()
        awaitFormalBoard()
        val recovered = runBlocking { checkNotNull(database.activeGameDao().find(5)) }
        assertNotEquals(damaged.sessionId, recovered.sessionId)
        assertEquals(damaged.playerIndex, recovered.playerIndex)
        assertEquals(0, recovered.acceptedMoveCount)
        NativeTigerGoatSession().use { assertTrue(it.restore(recovered.engineState)) }
        saveImage("formal-recovery-restarted")
    }

    @Test fun mediumUnlockHintUndoAndResumeUseTheSameAllowances() {
        val token = InstrumentationRegistry.getArguments().getString("tgTierRun")?.let { java.util.UUID.fromString(it) }
            ?: java.util.UUID.randomUUID()
        fun capture(name: String) {
            saveImage(name)
            val target = File(context.getExternalFilesDir(null), "tg-tier-qa/$token")
            check(target.isDirectory || target.mkdirs())
            File(context.cacheDir, "tiger-goat-navigation-visual/$name.png").copyTo(File(target, "$name.png"))
        }
        runBlocking {
            for (step in 0..3) TigerGoatTutorialProgress(database).complete(step)
            NativeTigerGoatSession().use { native ->
                assertEquals(0, native.apply(TigerGoatAction(TigerGoatActionKind.RESIGN)))
                repeat(10) {
                    val archive = TigerGoatActiveArchive("easy-win-$it", native.serialize(), 1, 100)
                    database.gameRecordDao().insert(checkNotNull(completedTigerGoatRecord(archive, 1, TigerGoatOutcome.GOAT_WINS)))
                }
            }
        }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        val start = compose.onNodeWithTag("tiger_goat_start_formal_1")
        compose.onNodeWithTag("tiger_goat_tier_HARD").performScrollTo().performClick()
        start.performScrollTo().assertIsNotEnabled()
        capture("locked")
        compose.onNodeWithTag("tiger_goat_tier_MEDIUM").performScrollTo().performClick()
        start.performScrollTo().assertIsEnabled()
        capture("unlocked")
        start.performClick()
        awaitFormalBoard()
        compose.onNodeWithTag("tiger_goat_hint").performScrollTo().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasContentDescription("建议落点", substring = true)).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText("提示（剩余 2 次）").performScrollTo().assertIsDisplayed()
        capture("hint")
        tapPoint(6)
        awaitCheckpoint(2)
        compose.onNodeWithTag("tiger_goat_undo").performScrollTo().performClick()
        awaitCheckpoint(0)
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_resume_formal").performScrollTo().performClick()
        awaitFormalBoard()
        compose.onNodeWithText("提示（剩余 2 次）").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("悔棋（剩余 2 次）").performScrollTo().assertIsDisplayed()
        capture("resumed")

        // Simulate a restored history without the wins that unlocked this saved tier.
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).assertExists()
        val before = runBlocking {
            val row = checkNotNull(database.activeGameDao().find(5))
            database.gameRecordDao().deleteAll()
            row
        }
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_resume_formal").performScrollTo().performClick()
        val message = "正式胜场不足，请返回模式选择查看解锁条件"
        compose.waitUntil(10_000) { compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithTag("tiger_goat_recovery_restart").assertDoesNotExist()
        capture("wins-required")
        val after = runBlocking { checkNotNull(database.activeGameDao().find(5)) }
        assertArrayEquals(before.engineState, after.engineState)
        assertEquals(before.acceptedMoveCount, after.acceptedMoveCount)
    }

    @Test fun formalHintHighlightsALegalOpeningRemovalWithoutChangingTheCheckpoint() {
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_start_formal_1").performScrollTo().performClick()
        awaitFormalBoard()
        awaitCheckpoint(0)
        val before = runBlocking { checkNotNull(database.activeGameDao().find(5)) }
        assertNull(runBlocking { database.gameRecordDao().find(before.sessionId) })

        compose.onNodeWithTag("tiger_goat_hint").performScrollTo().assertIsEnabled().performClick()
        val suggestedPoint = hasContentDescription("建议落点", substring = true)
        compose.waitUntil(15_000) { compose.onAllNodes(suggestedPoint).fetchSemanticsNodes().size == 1 }
        val description = compose.onNode(suggestedPoint).fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].single()
        val point = checkNotNull(Regex("""羊，落点 (\d+)，建议落点""").matchEntire(description)).groupValues[1].toInt()
        compose.onNodeWithTag("tiger_goat_hint_status").performScrollTo()
            .assertTextEquals("建议移除落点 $point 的羊")
        assertEquals(before, runBlocking { database.activeGameDao().find(5) })
        saveImage("formal-opening-hint")

        tapPoint(point)
        awaitCheckpoint(2)
        compose.onNode(suggestedPoint).assertDoesNotExist()
        val after = runBlocking { checkNotNull(database.activeGameDao().find(5)) }
        assertEquals(before.sessionId, after.sessionId)
        NativeTigerGoatSession().use { rules ->
            assertTrue(rules.restore(before.engineState))
            val removal = rules.legalActions().single { it.kind == TigerGoatActionKind.REMOVE_GOAT && it.from == point }
            assertEquals(0, rules.apply(removal))
            assertTrue(rules.legalActions().any { reply ->
                assertEquals(0, rules.apply(reply))
                val matches = rules.serialize().contentEquals(after.engineState)
                assertTrue(rules.undo())
                matches
            })
        }
    }

    @Test fun formalResignationPersistsTheTerminalResultAndKeepsUndoDisabled() {
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_start_formal_1").performScrollTo().performClick()
        awaitFormalBoard()
        awaitCheckpoint(0)
        val before = runBlocking { checkNotNull(database.activeGameDao().find(5)) }

        val next = compose.onNodeWithTag("tiger_goat_next_game")
        next.assertDoesNotExist()
        val resign = compose.onNodeWithTag("tiger_goat_resign")
        resign.performScrollTo().performClick()
        compose.onNodeWithText("确认后本局判对方获胜，终局不可悔棋。").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        assertEquals(before, runBlocking { database.activeGameDao().find(5) })
        assertNull(runBlocking { database.gameRecordDao().find(before.sessionId) })

        resign.performClick()
        compose.onNodeWithTag("tiger_goat_resign_confirm").performClick()
        awaitCheckpoint(1)
        val ended = runBlocking { checkNotNull(database.activeGameDao().find(5)) }
        assertEquals(before.sessionId, ended.sessionId)
        val record = runBlocking { checkNotNull(database.gameRecordDao().find(ended.sessionId)) }
        assertEquals(GameType.TIGER_AND_GOAT.code, record.gameTypeCode)
        assertEquals(StoredGameMode.HUMAN_VS_AI.code, record.modeCode)
        assertEquals(Difficulty.EASY.code, record.difficultyCode)
        assertEquals(0, record.playerIndex)
        assertEquals(ended.acceptedMoveCount, record.moveCount)
        assertEquals(ended.updatedAtEpochMillis, record.completedAtEpochMillis)
        assertArrayEquals(ended.engineState, record.engineState)
        runBlocking {
            val decoded = checkNotNull(record.toGameRecord())
            assertEquals(GameResult.SECOND_PLAYER_WIN, decoded.result)
            val replay = TigerGoatRecordedRound.open(decoded)
            assertEquals("老虎先从中央环移去一只羊", replay.frame(0).second.message())
            assertEquals("羊获胜", replay.frame(1).second.message())
            assertEquals(1, database.gameRecordDao().setFavorite(ended.sessionId, true))
        }
        NativeTigerGoatSession().use { rules ->
            assertTrue(rules.restore(before.engineState))
            assertEquals(0, rules.apply(TigerGoatAction(TigerGoatActionKind.RESIGN)))
            assertEquals(TigerGoatOutcome.GOAT_WINS, rules.snapshot().outcome)
            assertArrayEquals(ended.engineState, rules.serialize())
        }
        compose.onNodeWithText("羊获胜").performScrollTo().assertIsDisplayed()
        saveImage("formal-resignation")
        compose.onNodeWithText("悔棋").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_resume_formal").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("羊获胜").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("羊获胜").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("悔棋").performScrollTo().assertIsNotEnabled()
        assertEquals(ended, runBlocking { database.activeGameDao().find(5) })
        assertEquals(record.copy(isFavorite = true), runBlocking { database.gameRecordDao().find(ended.sessionId) })

        val sql = database.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER reject_tiger_next BEFORE INSERT ON active_games WHEN NEW.gameTypeCode = 5 " +
            "BEGIN SELECT RAISE(ABORT, 'injected next-game write failure'); END")
        try {
            next.performScrollTo().assertIsEnabled()
            saveImage("formal-next-game-ready")
            next.performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("重试保存").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(ended, runBlocking { database.activeGameDao().find(5) })
            assertEquals(record.copy(isFavorite = true), runBlocking { database.gameRecordDao().find(ended.sessionId) })
        } finally {
            sql.execSQL("DROP TRIGGER reject_tiger_next")
        }
        compose.onNodeWithText("重试保存").performClick()
        awaitCheckpoint(0)
        awaitFormalBoard()
        val fresh = runBlocking { checkNotNull(database.activeGameDao().find(5)) }
        assertNotEquals(ended.sessionId, fresh.sessionId)
        assertEquals(before.difficultyCode, fresh.difficultyCode)
        assertEquals(before.playerIndex, fresh.playerIndex)
        assertArrayEquals(before.engineState, fresh.engineState)
        assertEquals(record.copy(isFavorite = true), runBlocking { database.gameRecordDao().find(ended.sessionId) })
        next.assertDoesNotExist()
        saveImage("formal-next-game-started")

        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithText("返回").performScrollTo().performClick()
        compose.onNodeWithTag(HOME_RECORDS_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("record_game_5").performClick()
        compose.onNodeWithText("回放").assertIsEnabled().performClick()
        compose.onNodeWithTag("tiger_goat_record_detail").assertIsDisplayed()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("老虎先从中央环移去一只羊").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("1 / 1 步").assertDoesNotExist()
        compose.onNodeWithText("下一步").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("羊获胜").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("1 / 1 步").assertIsDisplayed()
        saveImage("formal-record-final")
        compose.onNodeWithText("上一步").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("0 / 1 步").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun activityRecreationPreservesTheSameNativeHistoryAndDiskRow() {
        enterFromHome()
        awaitCheckpoint(0)
        tapPoint(6)
        awaitCheckpoint(1)
        val checkpoint = runBlocking { database.activeGameDao().find(5)!! }
        compose.activityRule.scenario.recreate()
        assertSame(database, compose.activity.ownedDatabase)
        assertEquals(databaseName, compose.activity.ownedDatabaseName)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("tiger_goat_board").fetchSemanticsNodes().isNotEmpty()
        }
        awaitCheckpoint(1)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("羊放置一只，待摆 14 只").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(checkpoint, runBlocking { database.activeGameDao().find(5)!! })
        saveImage("recreated")
        checkScrollableControls("controls-recreated")
    }

    @Test fun tutorialPracticeAndQuizPersistWithoutChangingTheActiveGame() {
        enterFromHome()
        awaitCheckpoint(0)
        val active = runBlocking { database.activeGameDao().find(5) }
        fun step(label: String) = compose.waitUntil(10_000) {
            compose.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("tiger_goat_open_tutorial").performScrollTo().performClick()
        step("1 / 4 · 开局移羊")
        saveImage("tutorial-opening")
        tapPoint(6)
        step("2 / 4 · 摆放待摆羊")
        compose.activityRule.scenario.recreate()
        step("2 / 4 · 摆放待摆羊")
        tapPoint(0)
        step("3 / 4 · 老虎沿线走棋")
        val (from, to) = TigerGoatTutorialPractice(TigerGoatTutorialStep.MOVE).use { practice ->
            val source = practice.state().legalDestinations.first()
            assertFalse(practice.tap(source))
            source to practice.state().legalDestinations.first()
        }
        tapPoint(from)
        tapPoint(to)
        step("4 / 4 · 复核连跳规则")
        compose.onNodeWithText("必须继续跳吃").performScrollTo().performClick()
        assertEquals(3, runBlocking { database.tutorialProgressDao().find(5)?.completedStepCount })
        saveImage("tutorial-quiz")
        compose.onNodeWithTag("tiger_goat_quiz_correct").performScrollTo().performClick()
        step("教程已完成")
        assertTrue(runBlocking { database.tutorialProgressDao().find(5)?.isCompleted == true })
        saveImage("tutorial-completed")
        compose.onNodeWithText("返回对局").performClick()
        awaitCheckpoint(0)
        assertEquals(active, runBlocking { database.activeGameDao().find(5) })
    }

    @Test fun completedTutorialOffersNativeTurningCaptureAndVoluntaryStop() {
        runBlocking { for (step in 0..3) TigerGoatTutorialProgress(database).complete(step) }
        enterFromHome()
        awaitCheckpoint(0)
        val active = runBlocking { database.activeGameDao().find(5) }
        val tutorial = runBlocking { database.tutorialProgressDao().find(5) }
        compose.onNodeWithTag("tiger_goat_open_tutorial").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("tiger_goat_tutorial_complete").fetchSemanticsNodes().isNotEmpty()
        }
        val complete = compose.onNodeWithTag("tiger_goat_capture_practice_complete")
        val turn = compose.onNodeWithTag("tiger_goat_capture_practice_turn")
        compose.onNodeWithTag("tiger_goat_capture_exercise_continue").performScrollTo().performClick()
        compose.onNodeWithTag("tiger_goat_capture_practice_end_chain").assertDoesNotExist()
        tapPoint(10)
        tapPoint(12)
        turn.assertTextEquals("老虎可继续跳吃，也可结束本回合")
        compose.onNodeWithContentDescription("空点，落点 11").assertExists()
        compose.onNodeWithContentDescription("羊，落点 7").assertExists()
        complete.assertDoesNotExist()
        saveImage("tutorial-capture-chain")
        tapPoint(2)
        complete.performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("老虎，落点 2").assertExists()
        compose.onNodeWithContentDescription("空点，落点 7").assertExists()
        turn.assertTextEquals("羊放置一只，待摆 13 只")

        compose.onNodeWithText("返回教程").performClick()
        compose.onNodeWithTag("tiger_goat_capture_exercise_stop").performScrollTo().performClick()
        turn.assertTextEquals("老虎可继续跳吃，也可结束本回合")
        tapPoint(2)
        compose.onNodeWithTag("tiger_goat_capture_practice_retry").performScrollTo().assertIsDisplayed()
        complete.assertDoesNotExist()
        compose.onNodeWithText("重新练习").performScrollTo().performClick()
        compose.onNodeWithContentDescription("羊，落点 7").assertExists()
        compose.onNodeWithTag("tiger_goat_capture_practice_end_chain").performScrollTo().performClick()
        complete.performScrollTo().assertIsDisplayed()
        turn.assertTextEquals("羊放置一只，待摆 13 只")
        compose.onNodeWithContentDescription("老虎，落点 12").assertExists()
        compose.onNodeWithContentDescription("空点，落点 11").assertExists()
        compose.onNodeWithContentDescription("羊，落点 7").assertExists()
        saveImage("tutorial-capture-stopped")

        compose.onNodeWithText("返回教程").performClick()
        compose.onNodeWithText("返回对局").performClick()
        awaitCheckpoint(0)
        assertEquals(active, runBlocking { database.activeGameDao().find(5) })
        assertEquals(tutorial, runBlocking { database.tutorialProgressDao().find(5) })
    }

    private fun enterFromHome() {
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
        chooseLocal()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("tiger_goat_board").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun chooseLocal() {
        compose.onNodeWithTag("tiger_goat_choose_local").performScrollTo().performClick()
    }

    private fun awaitFormalBoard() {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("tiger_goat_formal_board").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodes(hasText("认输") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitCheckpoint(count: Int) {
        compose.waitUntil(10_000) {
            runBlocking { database.activeGameDao().find(5)?.acceptedMoveCount == count }
        }
        compose.waitForIdle()
    }

    private fun tapPoint(point: Int) {
        val geometry = NativeTigerGoatSession().use { it.geometry }
        val spec = TigerGoatBoardSpec(
            geometry.points.mapIndexed { index, it -> TigerGoatPoint(index, it.x, it.y) },
            geometry.edges.map { TigerGoatEdge(it.from, it.to) },
        )
        val board = compose.onNodeWithTag("tiger_goat_board")
        val bounds = board.fetchSemanticsNode().boundsInRoot
        val center = tigerGoatViewport(bounds.width, bounds.height, spec).centers[point]
        board.performTouchInput { click(Offset(center.x, center.y)) }
    }

    private fun checkScrollableControls(name: String) {
        compose.onNodeWithText("认输").performScrollTo().assertIsDisplayed().assertIsEnabled()
        saveImage(name)
    }

    private fun saveImage(name: String, system: Boolean = false) {
        val image = if (system) checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            else compose.onRoot().captureToImage().asAndroidBitmap()
        assertTrue("The production layout must be tested in landscape", image.width > image.height)
        val directory = File(context.cacheDir, "tiger-goat-navigation-visual")
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create the visual test cache" }
        File(directory, "$name.png").outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
