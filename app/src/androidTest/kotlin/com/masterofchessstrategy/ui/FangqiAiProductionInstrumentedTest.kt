package com.masterofchessstrategy.ui

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.R
import com.masterofchessstrategy.data.*
import com.masterofchessstrategy.engine.*
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiAction
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiPoint
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiSide
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.NativeLanzhouFangqiSession
import com.masterofchessstrategy.endgame.ChineseChessEndgamePackParser
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.lanzhou_fangqi.*
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoEntity
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoOpening
import com.masterofchessstrategy.games.lanzhou_fangqi.data.*
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.LocalDataWriterRetirement
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual production NavHost, gestures, Native and Room; only the activity's UUID test DB is changed. */
class FangqiAiProductionInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()
    private val pictureRun = UUID.randomUUID().toString()

    @Test fun standardAutomaticReplayShowsBothCapturesAndResumesTheSeries() = withApp { f ->
        // The project-authored standard game forms two squares on step 3 and captures on steps 4 and 5.
        val terminal = InstrumentationRegistry.getInstrumentation().context.assets
            .open("games/lanzhou_fangqi/ranked/standard-red-win.mocs-lfq").use { it.readBytes() }
        val actionCount = FangqiSessionAdmission.inspectHistory(terminal)
        assertEquals(50, actionCount)
        val first = FangqiPoint(2, 0)
        val second = FangqiPoint(2, 2)
        val row = FangqiAutoEntity(0, "two-square-replay", 51L, actionCount, terminal,
            paused = true, speedPermille = 500, seriesLimit = 2)
        fun automatic() = runBlocking { f.db.fangqiAutoDao().active() }
        runBlocking {
            FangqiRankedRoomFixtures.start(f.db, "ranked-alongside-double-capture")
            f.db.fangqiAutoDao().insert(row)
        }
        val ranked = f.active()
        enterEntry()
        compose.onNodeWithTag("fangqi_auto_open").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("fangqi_auto_open_replay").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("fangqi_auto_open_replay").performScrollTo().performClick()

        fun verifyFrame(step: Int, status: String, firstPiece: Int, secondPiece: Int) {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(status).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("fangqi_record_step").assertTextEquals("$step / $actionCount 步")
            listOf(first to firstPiece, second to secondPiece).forEach { (point, piece) ->
                val label = compose.activity.getString(
                    R.string.lanzhou_fangqi_point_label, point.x + 1, point.y + 1, compose.activity.getString(piece),
                )
                compose.onNodeWithTag("lanzhou_fangqi_point_${point.x}_${point.y}").assertContentDescriptionEquals(label)
            }
        }
        val black = R.string.lanzhou_fangqi_black_piece
        val empty = R.string.lanzhou_fangqi_empty_point
        val next = compose.onNodeWithText("下一步")
        val previous = compose.onNodeWithText("上一步")
        verifyFrame(0, "红方 行棋", black, empty)
        next.performScrollTo().performClick()
        next.performScrollTo().performClick()
        verifyFrame(2, "红方 行棋", black, black)
        next.performScrollTo().performClick()
        verifyFrame(3, "红方 待吃 2 子", black, black)
        next.performScrollTo().performClick()
        verifyFrame(4, "红方 待吃 1 子", empty, black)
        capture("automatic-standard-two-capture")
        next.performScrollTo().performClick()
        verifyFrame(5, "黑方 行棋", empty, empty)
        previous.performScrollTo().performClick()
        verifyFrame(4, "红方 待吃 1 子", empty, black)
        compose.onNodeWithText("终局").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("终局：红方获胜").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("fangqi_record_step").assertTextEquals("$actionCount / $actionCount 步")

        compose.onNodeWithText("返回演局").performScrollTo().performClick()
        compose.onNodeWithTag("fangqi_auto_count").assertTextEquals("已走 $actionCount 步")
        compose.onNodeWithText("续局已暂停").assertExists()
        val saved = checkNotNull(automatic())
        assertTrue(saved.paused)
        assertEquals(row.sessionId, saved.sessionId)
        assertEquals(row.revision, saved.revision)
        assertArrayEquals(terminal, saved.engineState)

        compose.onNodeWithTag("fangqi_auto_pause").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(10_000) { automatic()?.seriesRound == 2 }
        val continued = checkNotNull(automatic())
        assertNotEquals(row.sessionId, continued.sessionId)
        assertEquals(2, continued.seriesLimit)
        assertEquals(row.openingCode, continued.openingCode)
        assertNull(runBlocking { f.db.gameRecordDao().find(row.sessionId) })
        assertEquals(ranked, f.active())
    }

    @Test fun automaticSeriesRetriesTheSameSelectedOpeningAndStopsAtTheLimit() = withApp { f ->
        val (_, _) = runBlocking { FangqiRankedRoomFixtures.start(f.db, "ranked-alongside-series") }
        val ranked = f.active()
        val opening = FangqiAutoOpening.CENTER
        val (initial, finished) = NativeLanzhouFangqiSession().use {
            opening.applyTo(it)
            val start = it.serialize()
            assertTrue(it.resign().accepted)
            start to it.serialize()
        }
        val count = FangqiSessionAdmission.inspectHistory(finished)
        val first = FangqiAutoEntity(0, "series-first", 9L, count, finished,
            paused = false, speedPermille = 500, openingCode = opening.code)
        fun activeSeries() = runBlocking { f.db.fangqiAutoDao().active() }
        runBlocking { f.db.fangqiAutoDao().insert(first) }
        val db = f.db.openHelper.writableDatabase
        db.execSQL("CREATE TRIGGER qa_auto_next BEFORE UPDATE ON fangqi_auto_active " +
            "WHEN NEW.sessionId <> OLD.sessionId BEGIN SELECT RAISE(ABORT, 'owned test'); END")
        try {
            enterEntry()
            compose.onNodeWithTag("fangqi_auto_open").performScrollTo().performClick()
            val enable = compose.onNodeWithTag("fangqi_auto_series_enable")
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("fangqi_auto_series_enable").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("自动续局已关闭").assertExists()
            enable.performScrollTo().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("下一局保存失败，请重试").fetchSemanticsNodes().isNotEmpty()
            }
            val retained = checkNotNull(activeSeries())
            assertEquals(first.sessionId, retained.sessionId)
            assertArrayEquals(finished, retained.engineState)
            assertEquals(1, retained.seriesRound)
        } finally {
            db.execSQL("DROP TRIGGER qa_auto_next")
        }
        compose.onNodeWithTag("fangqi_auto_retry").performScrollTo().performClick()
        compose.waitUntil(10_000) { activeSeries()?.seriesRound == 2 }
        val second = checkNotNull(activeSeries())
        assertNotEquals(first.sessionId, second.sessionId)
        assertArrayEquals(initial, second.engineState)
        assertEquals(opening.code, second.openingCode)
        assertEquals(500, second.speedPermille)
        assertEquals(2, second.seriesLimit)
        assertEquals(ranked, f.active())
        compose.onNodeWithTag("fangqi_auto_series_progress").performScrollTo().assertTextEquals("第 2 局，共 2 局")
        compose.onNodeWithTag("fangqi_auto_back").performClick()
        awaitEntry()
        compose.onNodeWithTag("fangqi_ai_back").performClick()
        runBlocking {
            val current = checkNotNull(f.db.fangqiAutoDao().active())
            f.db.fangqiAutoDao().update(current.copy(actionCount = count, engineState = finished))
        }
        compose.onNodeWithTag(LANZHOU_FANGQI_AI_TAG).performScrollTo().performClick()
        awaitEntry()
        compose.onNodeWithTag("fangqi_auto_open").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("已达到连续演局上限").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(second.sessionId, activeSeries()?.sessionId)
        compose.onNodeWithTag("fangqi_auto_open_replay").performScrollTo().performClick()
        compose.onNodeWithTag("fangqi_auto_replay").assertExists()
        val replayStep = compose.onNodeWithTag("fangqi_record_step")
        replayStep.assertTextEquals("0 / $count 步")
        compose.onNodeWithText("终局").performScrollTo().performClick()
        replayStep.assertTextEquals("$count / $count 步")
        compose.onNodeWithText("上一步").performScrollTo().performClick()
        replayStep.assertTextEquals("${count - 1} / $count 步")
        capture("automatic-replay")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("fangqi_auto_open_replay").assertExists()
        assertArrayEquals(finished, activeSeries()?.engineState)
        assertNull(runBlocking { f.db.gameRecordDao().find(second.sessionId) })
        val highlight = compose.onNodeWithTag("fangqi_auto_highlight")
        highlight.performScrollTo().performClick()
        compose.waitUntil(10_000) {
            runBlocking { f.db.gameRecordDao().find(second.sessionId)?.isFavorite } == true
        }
        compose.onNodeWithText("已保存到棋谱收藏").performScrollTo().assertIsDisplayed()
        capture("automatic-series")
        highlight.performScrollTo().performClick()
        compose.waitForIdle()
        runBlocking {
            val row = f.db.gameRecordDao().listAll().single()
            assertEquals(StoredGameMode.AI_AUTO_PLAY.code, row.modeCode)
            assertArrayEquals(finished, row.engineState)
            val record = checkNotNull(row.toGameRecord())
            val replay = com.masterofchessstrategy.games.lanzhou_fangqi.FangqiRecordedRound.open(record)
            assertEquals(record.result, replay.frame(replay.stepCount).result)
            val adapter = com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRecordBackupAdapter()
            assertTrue(adapter.prepareRestore(adapter.read(f.db).single()).record.isFavorite)
        }
        assertEquals(ranked, f.active())
    }

    @Test fun automaticModeKeepsRankedGameAndRestoresItsOwnPausedCheckpoint() = withApp { f ->
        runBlocking { FangqiRankedRoomFixtures.start(f.db, "ranked-alongside-auto") }
        val ranked = f.active()
        fun automatic() = runBlocking { f.db.fangqiAutoDao().active() }
        val open = compose.onNodeWithTag("fangqi_auto_open")
        val toggle = compose.onNodeWithTag("fangqi_auto_pause")
        enterEntry()
        open.performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("fangqi_auto_opening_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("fangqi_auto_opening_1").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            automatic()?.paused == true &&
                compose.onAllNodesWithTag("fangqi_auto_opening_name").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(2, automatic()?.actionCount)
        assertEquals(1, automatic()?.openingCode)
        val chosen = checkNotNull(automatic())
        compose.onNodeWithTag("fangqi_auto_opening_name").assertTextEquals("中路对进")
        compose.onNodeWithTag("fangqi_auto_change_opening").performScrollTo().performClick()
        compose.onNodeWithTag("fangqi_auto_opening_2").performScrollTo().performClick()
        compose.onNodeWithText("取消").performClick()
        assertEquals(chosen.sessionId, automatic()?.sessionId)
        assertArrayEquals(chosen.engineState, automatic()?.engineState)
        assertEquals(1, automatic()?.openingCode)
        val speed = compose.onNodeWithTag("fangqi_auto_speed")
        speed.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.waitUntil(10_000) { automatic()?.speedPermille == 500 }
        toggle.performScrollTo().performClick()
        compose.waitUntil(15_000) { (automatic()?.actionCount ?: 0) >= 4 }
        toggle.performScrollTo().performClick()
        compose.waitUntil(10_000) { automatic()?.paused == true }
        speed.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(1.75f) }
        compose.waitUntil(10_000) { automatic()?.speedPermille == 1_750 }
        val paused = checkNotNull(automatic())
        capture("automatic-paused")
        compose.onNodeWithTag("fangqi_auto_back").performClick()
        awaitEntry()
        compose.onNodeWithTag("fangqi_ai_back").performClick()
        compose.onNodeWithTag(LANZHOU_FANGQI_AI_TAG).performScrollTo().performClick()
        awaitEntry()
        open.performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("继续演局").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(paused.sessionId, automatic()?.sessionId)
        assertEquals(paused.actionCount, automatic()?.actionCount)
        assertEquals(paused.openingCode, automatic()?.openingCode)
        assertEquals(1_750, automatic()?.speedPermille)
        compose.onNodeWithText("演局速度 1.75×").performScrollTo().assertIsDisplayed()
        assertArrayEquals(paused.engineState, automatic()?.engineState)
        assertEquals(ranked, f.active())
        toggle.performScrollTo().performClick()
        compose.waitUntil(10_000) { (automatic()?.actionCount ?: 0) > paused.actionCount }
        assertEquals(ranked, f.active())
    }

    @Test fun formalMovesHonorSoundSettingsAndReleaseThePlayerOnExit() = withApp { f ->
        runBlocking { FangqiRankedRoomFixtures.start(f.db, "formal-audio-ui") }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun audio() = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("dumpsys audio"))
            .bufferedReader().use { it.readText() }
        val ownerPattern = "(?:package:com\\.masterofchessstrategy|uid/pid:${Process.myUid()}/${Process.myPid()})"
        val pattern = Regex("new player piid:(\\d+)[^\\r\\n]*$ownerPattern\\b")
        fun players() = pattern.findAll(audio()).map { it.groupValues[1] }.toSet()
        fun awaitPlayer(previous: Set<String>): String {
            var opened: String? = null
            compose.waitUntil(5_000) { opened = (players() - previous).firstOrNull(); opened != null }
            return checkNotNull(opened)
        }
        fun started(id: String) = Regex("player piid:$id (?:event|state):started\\b").containsMatchIn(audio())
        fun move() {
            val count = f.active()!!.acceptedMoveCount
            val move = compose.runOnIdle {
                f.game().state.value.session!!.legalActions().filterIsInstance<FangqiAction.Move>().first()
            }
            point(move.from.x, move.from.y)
            point(move.to.x, move.to.y)
            compose.waitUntil(15_000) { f.active()!!.acceptedMoveCount > count }
        }
        val before = players()
        enterEntry()
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        val audible = awaitPlayer(before)
        move()
        compose.waitUntil(5_000) { started(audible) }
        awaitHumanTurn(f)
        capture("formal-sound-enabled")
        backFromGame()
        awaitEntry()
        compose.waitUntil(5_000) { "releasing player piid:$audible" in audio() }
        compose.onNodeWithTag("fangqi_ai_back").performClick()
        compose.onNodeWithText("返回").performScrollTo().performClick()
        compose.onNodeWithTag(HOME_SETTINGS_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(SETTINGS_SOUND_TAG).performScrollTo().assertIsOn().performClick()
        compose.waitUntil(5_000) { runBlocking { f.db.appSettingsDao().find()?.soundEnabled } == false }
        compose.onNodeWithText("返回").performScrollTo().performClick()
        val beforeMuted = players()
        enterEntry()
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        val muted = awaitPlayer(beforeMuted)
        move()
        SystemClock.sleep(400)
        assertFalse(started(muted))
        capture("formal-sound-muted")
        backFromGame()
        awaitEntry()
        compose.waitUntil(5_000) { "releasing player piid:$muted" in audio() }
    }

    @Test fun formalResignationCancelsSafelyAndRetriesTheSameTerminalRecord() = withApp { f ->
        val (_, initial) = runBlocking { FangqiRankedRoomFixtures.start(f.db, "formal-resign-ui") }
        enterEntry()
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        val resign = compose.onNodeWithTag("lanzhou_fangqi_resign")
        resign.performScrollTo().assertIsEnabled().performClick()
        capture("formal-resign-confirmation", system = true)
        compose.onNodeWithText("继续对局").performClick()
        assertEquals(0, f.active()!!.acceptedMoveCount)
        assertArrayEquals(initial.engineState, f.active()!!.engineState)

        f.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER qa_resign BEFORE INSERT ON fangqi_ranked_settlements BEGIN SELECT RAISE(ABORT, 'owned resignation failure'); END")
        try {
            resign.performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_fangqi_resign_confirm").performClick()
            compose.waitUntil(15_000) { f.game().state.value.interaction!!.state.value.saveFailed }
            assertEquals(1, f.active()!!.acceptedMoveCount)
            assertNull(runBlocking { f.db.matchOutcomeDao().find(initial.sessionId) })
            assertNull(runBlocking { f.db.gameRecordDao().find(initial.sessionId) })
        } finally { f.db.openHelper.writableDatabase.execSQL("DROP TRIGGER qa_resign") }
        val committedBytes = f.active()!!.engineState
        assertTrue(committedBytes.toString(Charsets.US_ASCII).endsWith("|1|r,1,0,0"))
        compose.onNodeWithTag("lanzhou_fangqi_retry_save").performScrollTo().performClick()
        compose.waitUntil(15_000) { runBlocking { f.db.fangqiRankedDao().findSettlement(initial.sessionId) } != null &&
            !f.game().state.value.retrySave }
        val result = runBlocking { f.db.matchOutcomeDao().find(initial.sessionId) }!!
        val record = runBlocking { f.db.gameRecordDao().find(initial.sessionId) }!!
        assertEquals(2, result.resultCode)
        assertEquals(2, record.resultCode)
        assertEquals(1, record.moveCount)
        assertArrayEquals(committedBytes, record.engineState)
        resign.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("lanzhou_fangqi_undo").performScrollTo().assertIsNotEnabled()
        capture("formal-resign-saved")
        backFromGame()
        compose.waitUntil(15_000) { f.entry().state.value.facts?.settledActive == true }
        assertEquals(0, f.entry().state.value.facts!!.eligibility.condition(Difficulty.MEDIUM).qualifyingWins)

        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        val next = compose.onNodeWithTag("fangqi_next_game").assertIsDisplayed()
        capture("formal-rematch-available")
        f.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER qa_next BEFORE INSERT ON fangqi_ranked_starts BEGIN SELECT RAISE(ABORT, 'owned next game failure'); END")
        try {
            next.assertIsEnabled().performClick()
            compose.waitUntil(15_000) { f.game().state.value.error != null }
            compose.onNodeWithText("下一局创建失败，请重试").assertIsDisplayed()
            assertEquals(initial.sessionId, f.active()!!.sessionId)
            assertArrayEquals(committedBytes, f.active()!!.engineState)
        } finally { f.db.openHelper.writableDatabase.execSQL("DROP TRIGGER qa_next") }

        val oldGame = f.game()
        next.assertIsEnabled().performClick()
        compose.waitUntil(15_000) { oldGame.retirementCompletion.isCompleted }
        awaitGame(f)
        val rematch = f.active()!!
        assertNotEquals(initial.sessionId, rematch.sessionId)
        assertEquals(initial.difficulty?.code, rematch.difficultyCode)
        assertArrayEquals(initial.engineState, rematch.engineState)
        assertEquals(0, rematch.acceptedMoveCount)
        assertEquals(0, rematch.undoUseCount)
        assertEquals(0, rematch.hintUseCount)
        assertEquals(GameResult.ONGOING, f.game().state.value.interaction!!.state.value.snapshot.result)
        assertArrayEquals(record.engineState, runBlocking { f.db.gameRecordDao().find(initial.sessionId) }!!.engineState)
        assertEquals(result, runBlocking { f.db.matchOutcomeDao().find(initial.sessionId) })
        compose.onNodeWithTag("fangqi_next_game").assertDoesNotExist()
        capture("formal-rematch-started")
        backFromGame()
        compose.waitUntil(15_000) { f.entry().state.value.facts?.active?.sessionId == rematch.sessionId }
    }

    @Test fun formalHintPersistsOnlyItsUsageAndHighlightsAPlayableMove() = withApp { f ->
        val (_, initial) = runBlocking { FangqiRankedRoomFixtures.start(f.db, "formal-hint-ui") }
        enterEntry()
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        val native = f.game().state.value.session!!
        val before = compose.runOnIdle { native.snapshot() }
        compose.onNodeWithTag("lanzhou_fangqi_hint").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(15_000) { f.game().state.value.interaction!!.state.value.hint != null }
        val move = f.game().state.value.interaction!!.state.value.hint as FangqiAction.Move
        compose.runOnIdle {
            assertEquals(before, native.snapshot())
            assertTrue(move in native.legalActions())
        }
        val saved = f.active()!!
        assertEquals(1, saved.hintUseCount)
        assertEquals(0, saved.acceptedMoveCount)
        assertArrayEquals(initial.engineState, saved.engineState)
        compose.onNodeWithTag("lanzhou_fangqi_hint_result").performScrollTo().assertIsDisplayed()
        for (target in listOf(move.from, move.to)) {
            compose.onNodeWithTag("lanzhou_fangqi_point_${target.x}_${target.y}")
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "提示位置"))
        }
        capture("formal-hint-saved-before-move")
        point(move.from.x, move.from.y)
        point(move.to.x, move.to.y)
        awaitHumanTurn(f)
        assertTrue(f.active()!!.acceptedMoveCount >= 2)
        assertEquals(1, f.active()!!.hintUseCount)
        compose.onNodeWithTag("lanzhou_fangqi_hint_result").assertDoesNotExist()
        capture("formal-hint-manually-played")
    }

    @Test fun realSixLessonGateCreatesFormalEasyAndKeepsActualAiTurnAcrossRecreationAndReentry() = withApp { f ->
        enterEntry()
        compose.onNodeWithTag("fangqi_ai_difficulty_0").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("fangqi_ai_create").performScrollTo().assertIsNotEnabled()
        assertTrue(runBlocking { f.db.fangqiRankedDao().readStarts().isEmpty() })
        capture("tutorial-locked")
        compose.onNodeWithTag("fangqi_ai_learning").performScrollTo().performClick()
        for (lesson in LanzhouFangqiLearningContent.lessons) {
            compose.onNodeWithTag("fangqi_learning_ack_${lesson.id}").performScrollTo().performClick()
            compose.waitUntil(15_000) { runBlocking { f.db.fangqiLearningProgressDao().readAll() }.any {
                it.contentKey == "lesson:${lesson.id}"
            } }
        }
        compose.onNodeWithTag("fangqi_learning_back").performScrollTo().performClick()
        compose.waitUntil(15_000) { f.entry().state.value.facts?.eligibility?.condition(Difficulty.EASY)?.isUnlocked == true }
        compose.onNodeWithTag("fangqi_ai_difficulty_1").performScrollTo().assertIsNotEnabled()
        chooseEasyAndCreate()
        awaitGame(f)
        val first = f.game()
        val initial = f.active()!!
        assertEquals(1, runBlocking { f.db.fangqiRankedDao().readStarts().size })
        assertEquals(1, initial.modeCode)
        compose.onNodeWithTag("lanzhou_fangqi_restart").performScrollTo().assertIsNotEnabled()
        point(0, 5); point(0, 4)
        awaitHumanTurn(f)
        val saved = f.active()!!
        assertEquals(initial.sessionId, saved.sessionId)
        assertTrue(saved.acceptedMoveCount >= 2)
        capture("formal-real-ai-turn-saved")
        compose.activityRule.scenario.recreate()
        awaitGame(f)
        assertSame(first, f.game())
        assertEquals(saved, f.active())
        capture("formal-owner-after-recreation")
        backFromGame()
        awaitEntry()
        compose.onNodeWithTag("fangqi_ai_create").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        assertNotSame(first, f.game())
        assertEquals(saved, f.active())
        capture("formal-reopened-from-room")
    }

    // 使用合法红胜棋谱生成独立开局和结算凭据，只验证解锁路径与操作限制。
    private fun unlockThrough(f: Fixture, target: Difficulty) {
        runBlocking {
            for (key in FangqiLearningCatalog.keys) f.db.fangqiLearningProgressDao()
                .insert(FangqiLearningProgressEntity(key, 1, 1))
            val repository = RoomFangqiRankedRepository(f.db)
            var previous: FangqiStoredSession? = null
            for ((difficulty, count) in listOf(Difficulty.EASY to 10, Difficulty.MEDIUM to 15, Difficulty.HARD to 20)) {
                if (difficulty == target) break
                repeat(count) { index ->
                    val initial = repository.create(FangqiRankedRoomFixtures.creation("qa-${difficulty.code}-$index", difficulty), previous)
                    val terminal = FangqiRankedRoomFixtures.terminal(initial)
                    repository.checkpoint(initial, terminal)
                    repository.firstTerminal(terminal, 30)
                    previous = terminal
                }
            }
        }
    }

    @Test fun mediumKeepsThreeIndependentAllowancesAcrossReentry() = checkAllowances(Difficulty.MEDIUM, 3)

    @Test fun hardKeepsOneIndependentAllowanceAcrossReentry() = checkAllowances(Difficulty.HARD, 1)

    private fun checkAllowances(difficulty: Difficulty, limit: Int) = withApp { f ->
        unlockThrough(f, difficulty)
        enterEntry()
        compose.onNodeWithTag("fangqi_ai_difficulty_${difficulty.code}").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("fangqi_ai_create").performScrollTo().assertIsEnabled().performClick()
        awaitGame(f)
        val initial = checkNotNull(f.active())
        assertEquals(difficulty, f.game().state.value.difficulty)
        val undo = compose.onNodeWithTag("lanzhou_fangqi_undo")
        val hint = compose.onNodeWithTag("lanzhou_fangqi_hint")
        fun checkCounts(hints: Int, undos: Int) {
            hint.performScrollTo().assertTextEquals("提示（剩余 $hints 次）")
            undo.performScrollTo().assertTextEquals("悔棋（剩余 $undos 次）")
            val saved = checkNotNull(f.active())
            assertEquals(initial.sessionId, saved.sessionId)
            assertEquals(limit - hints, saved.hintUseCount)
            assertEquals(limit - undos, saved.undoUseCount)
        }
        repeat(limit) { used ->
            val remaining = limit - used
            checkCounts(remaining, remaining)
            undo.assertIsNotEnabled()
            hint.performScrollTo().assertIsEnabled().performClick()
            compose.waitUntil(15_000) { f.game().state.value.interaction!!.state.value.hint != null }
            checkCounts(remaining - 1, remaining)
            assertArrayEquals(initial.engineState, f.active()!!.engineState)
            point(0, 5)
            point(0, 4)
            awaitHumanTurn(f)
            undo.performScrollTo().assertIsEnabled()
            if (used == 0) capture("tier-${difficulty.code}-reply")
            undo.performClick()
            compose.waitUntil(15_000) { f.active()?.let { it.acceptedMoveCount == 0 && it.undoUseCount == used + 1 } == true }
            checkCounts(remaining - 1, remaining - 1)
            assertArrayEquals(initial.engineState, f.active()!!.engineState)
            if (used == 0) {
                backFromGame()
                awaitEntry()
                compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
                awaitGame(f)
                checkCounts(remaining - 1, remaining - 1)
            }
        }
        // 再走一回合，确保按钮禁用源于额度耗尽，而非开局无历史可退。
        point(0, 5)
        point(0, 4)
        awaitHumanTurn(f)
        checkCounts(0, 0)
        hint.assertIsNotEnabled()
        undo.assertIsNotEnabled()
        assertTrue(f.game().state.value.interaction!!.state.value.snapshot.canUndo)
        capture("tier-${difficulty.code}-spent")
    }

    @Test fun realSourceLadderUnlocksAllTiersAndMasterUsesNoUndo() = withApp { f ->
        unlockThrough(f, Difficulty.MASTER)
        enterEntry()
        for (difficulty in Difficulty.entries) compose.onNodeWithTag("fangqi_ai_difficulty_${difficulty.code}")
            .performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("fangqi_ai_difficulty_3").performScrollTo().performClick()
        capture("all-tiers-unlocked-by-real-source-receipts")
        compose.onNodeWithTag("fangqi_ai_create").performScrollTo().assertIsEnabled().performClick()
        awaitGame(f)
        assertEquals(Difficulty.MASTER, f.game().state.value.difficulty)
        point(0, 5); point(0, 4)
        awaitHumanTurn(f)
        compose.onNodeWithTag("lanzhou_fangqi_undo").performScrollTo().assertIsNotEnabled()
        assertEquals(0, f.active()!!.undoUseCount)
        assertEquals(46, runBlocking { f.db.fangqiRankedDao().readStarts().size })
        assertEquals(45, runBlocking { f.db.fangqiRankedDao().readSettlements().size })
        capture("master-real-ai-turn-no-undo")
    }

    @Test fun recreationAndRefreshDuringFailedRealCreationKeepTheSameRetryRequestUsable() = withApp { f ->
        runBlocking {
            for (key in FangqiLearningCatalog.keys) f.db.fangqiLearningProgressDao()
                .insert(FangqiLearningProgressEntity(key, 1, 1))
        }
        enterEntry()
        val originalOwner = f.entry()
        f.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER qa_fq_entry_create BEFORE INSERT ON fangqi_ranked_starts BEGIN SELECT RAISE(ABORT, 'owned entry UI fault'); END")
        val release = CompletableDeferred<Unit>(); val entered = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val blocker = scope.launch { f.db.withTransaction { entered.complete(Unit); release.await() } }
        try {
            runBlocking { withTimeout(15_000) { entered.await() } }
            chooseEasyAndCreate()
            compose.waitUntil(15_000) { originalOwner.state.value.creating }
            compose.activityRule.scenario.recreate()
            assertSame(originalOwner, f.entry())
            compose.runOnIdle { originalOwner.reload() }
        } finally {
            release.complete(Unit)
            runBlocking { withTimeout(15_000) { blocker.join() } }
            scope.cancel()
        }
        try {
            compose.waitUntil(15_000) { originalOwner.state.value.let { !it.loading && !it.creating && it.pendingCreation && it.facts != null } }
            val failedAt = System.currentTimeMillis()
            assertTrue(runBlocking { f.db.fangqiRankedDao().readStarts().isEmpty() })
            compose.onNodeWithTag("fangqi_ai_retry_create").performScrollTo().assertIsEnabled()
            capture("creation-failed-after-recreation-can-retry")
            f.db.openHelper.writableDatabase.execSQL("DROP TRIGGER qa_fq_entry_create")
            compose.onNodeWithTag("fangqi_ai_retry_create").performScrollTo().performClick()
            awaitGame(f)
            val start = runBlocking { f.db.fangqiRankedDao().readStarts().single() }
            assertEquals(start.sessionId, f.active()!!.sessionId)
            assertTrue("Creation retains its first request time", start.startedAtEpochMillis <= failedAt)
            assertEquals(0, f.active()!!.acceptedMoveCount)
            capture("same-creation-request-confirmed-after-retry")
        } finally { f.db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS qa_fq_entry_create") }
    }

    @Test fun unfinishedOrdinaryMatchResumesWithoutFormalUpgradeOrReplacement() = withApp { f ->
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(LANZHOU_FANGQI_LOCAL_TAG).performScrollTo().performClick()
        awaitGame(f)
        point(0, 5); point(0, 4)
        compose.waitUntil(15_000) { f.active()?.acceptedMoveCount == 1 }
        val saved = f.active()!!
        backFromGame()
        compose.onNodeWithTag(LANZHOU_FANGQI_AI_TAG).performScrollTo().performClick()
        awaitEntry()
        compose.onNodeWithTag("fangqi_ai_create").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        assertEquals(FangqiStoredMode.LOCAL_TWO_PLAYER, f.game().state.value.mode)
        assertEquals(saved, f.active())
        assertTrue(runBlocking { f.db.fangqiRankedDao().readStarts().isEmpty() })
        capture("ordinary-resume-no-formal-upgrade")
    }

    @Test fun realFinalCaptureWaitsForFirstSettlementAndExplicitNextCreationKeepsOldProvenance() = withApp { f ->
        val initial = runBlocking { FangqiRankedRoomFixtures.start(f.db, "terminal-ui").second }
        val terminal = FangqiRankedRoomFixtures.terminal(initial)
        val parts = terminal.engineState.toString(Charsets.US_ASCII).split('|', limit = 6)
        val prefix = (parts.take(4).joinToString("|") + "|49|" + parts[5].split(';').take(49).joinToString(";"))
            .toByteArray(Charsets.US_ASCII)
        runBlocking { RoomFangqiRankedRepository(f.db).checkpoint(initial,
            FangqiStoredSession(initial.mode, initial.difficulty, prefix, initial.sessionId, 19, 49)) }
        enterEntry()
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        assertEquals(1, f.game().state.value.interaction!!.state.value.snapshot.pendingCaptures)
        f.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER qa_terminal_ui BEFORE INSERT ON fangqi_ranked_settlements BEGIN SELECT RAISE(ABORT, 'owned terminal UI fault'); END")
        try {
            point(5, 0)
            compose.waitUntil(15_000) { f.game().state.value.interaction!!.state.value.saveFailed }
            assertEquals(50, f.active()!!.acceptedMoveCount)
            assertArrayEquals(terminal.engineState, f.active()!!.engineState)
            assertNull(runBlocking { f.db.fangqiRankedDao().findSettlement(initial.sessionId) })
            assertNull(runBlocking { f.db.matchOutcomeDao().find(initial.sessionId) })
            assertNull(runBlocking { f.db.gameRecordDao().find(initial.sessionId) })
            capture("terminal-confirmation-failed")
        } finally { f.db.openHelper.writableDatabase.execSQL("DROP TRIGGER qa_terminal_ui") }
        compose.onNodeWithTag("lanzhou_fangqi_retry_save").performScrollTo().performClick()
        compose.waitUntil(15_000) { runBlocking { f.db.fangqiRankedDao().findSettlement(initial.sessionId) } != null &&
            !f.game().state.value.retrySave }
        val receipt = runBlocking { f.db.fangqiRankedDao().findSettlement(initial.sessionId) }!!
        val record = runBlocking { f.db.gameRecordDao().find(initial.sessionId) }!!
        assertArrayEquals(terminal.engineState, record.engineState)
        assertEquals(50, record.moveCount)
        compose.onNodeWithTag("lanzhou_fangqi_undo").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("lanzhou_fangqi_restart").performScrollTo().assertIsNotEnabled()
        capture("terminal-confirmed-once")
        backFromGame()
        compose.waitUntil(15_000) { f.entry().state.value.facts?.settledActive == true }
        assertEquals(1, f.entry().state.value.facts!!.eligibility.condition(Difficulty.MEDIUM).qualifyingWins)
        chooseEasyAndCreate()
        awaitGame(f)
        assertNotEquals(initial.sessionId, f.active()!!.sessionId)
        assertEquals(0, f.active()!!.acceptedMoveCount)
        assertEquals(2, runBlocking { f.db.fangqiRankedDao().readStarts().size })
        assertEquals(receipt, runBlocking { f.db.fangqiRankedDao().findSettlement(initial.sessionId) })
        assertEquals(record, runBlocking { f.db.gameRecordDao().find(initial.sessionId) })
        capture("next-formal-game-preserves-first-result")
    }

    @Test fun completeBackupReplacementRetiresFormalNativeAndFreshOwnerLoadsRestoredCheckpoint() = withApp { f ->
        runBlocking { FangqiRankedRoomFixtures.start(f.db, "restore-formal") }
        enterEntry()
        val backup = runBlocking { f.repository().export(100) }
        compose.onNodeWithTag("fangqi_ai_resume").performScrollTo().performClick()
        awaitGame(f)
        val old = f.game(); val oldNative = old.state.value.session!!
        point(0, 5); point(0, 4)
        awaitHumanTurn(f)
        assertTrue(f.active()!!.acceptedMoveCount >= 2)
        runBlocking { f.repository().restore(backup); withTimeout(15_000) { old.retirementCompletion.await() } }
        compose.waitUntil(15_000) { runCatching { f.game() !== old && !f.game().state.value.loading &&
            f.game().state.value.interaction != null }.getOrDefault(false) }
        assertTrue(runCatching { oldNative.snapshot() }.isFailure)
        assertEquals("restore-formal", f.active()!!.sessionId)
        assertEquals(0, f.active()!!.acceptedMoveCount)
        assertArrayEquals(FangqiRankedLedger.standardInitialHistory().bytes, f.active()!!.engineState)
        assertNull(runBlocking { f.db.fangqiRankedDao().findSettlement("restore-formal") })
        capture("backup-restored-fresh-formal-owner")
    }

    private fun enterEntry() {
        compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(LANZHOU_FANGQI_AI_TAG).performScrollTo().performClick()
        awaitEntry()
    }
    private fun awaitEntry() = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag("fangqi_ai_difficulty_0").fetchSemanticsNodes().isNotEmpty() &&
            compose.onAllNodesWithTag("fangqi_ai_loading").fetchSemanticsNodes().isEmpty() &&
            compose.onAllNodesWithTag("fangqi_ai_opening").fetchSemanticsNodes().isEmpty()
    }
    private fun chooseEasyAndCreate() {
        compose.onNodeWithTag("fangqi_ai_difficulty_0").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("fangqi_ai_create").performScrollTo().assertIsEnabled().performClick()
    }
    private fun awaitGame(f: Fixture) = compose.waitUntil(15_000) {
        runCatching { !f.game().state.value.loading && f.game().state.value.interaction != null }.getOrDefault(false)
    }
    private fun awaitHumanTurn(f: Fixture) = compose.waitUntil(15_000) {
        val ui = f.game().state.value.interaction!!.state.value
        !ui.aiThinking && !ui.savePending && !ui.saveFailed && ui.snapshot.currentPlayer == FangqiSide.RED &&
            ui.snapshot.pendingCaptures == 0 && (f.active()?.acceptedMoveCount ?: 0) >= 2
    }
    private fun point(x: Int, y: Int) = compose.onNodeWithTag("lanzhou_fangqi_point_${x}_$y").assertIsDisplayed().performClick()
    private fun backFromGame() = compose.onNodeWithTag("lanzhou_fangqi_back").performScrollTo().performClick()
    private fun capture(label: String, system: Boolean = false) {
        val directory = File(compose.activity.getExternalFilesDir(null), "fangqi-ai-production-qa/$pictureRun")
            .apply { check(isDirectory || mkdirs()) }
        val bitmap = if (system) checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            else compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            assertTrue(bitmap.width > bitmap.height)
            File(directory, "$label.png").outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { bitmap.recycle() }
    }

    private inner class Fixture {
        val db = compose.activity.ownedDatabase
        private val writers = LocalDataWriterRegistry.forDatabase(db)
        fun active() = runBlocking { db.activeGameDao().find(4) }
        fun game() = writers.snapshot().filterIsInstance<FangqiGameViewModel>()
            .single { !it.state.value.retired && !it.retirementCompletion.isCompleted }
        fun entry() = writers.snapshot().filterIsInstance<FangqiAiEntryViewModel>()
            .single { !it.state.value.retired && !it.retirementCompletion.isCompleted }
        fun repository() = createProductionGameBackupRepository(db,
            ChineseChessEndgamePackParser.loadBundled(compose.activity.assets),
            GoLocalStorage(db, object : android.content.ContextWrapper(compose.activity.applicationContext) {
                override fun getApplicationContext(): android.content.Context = this
                override fun getDataDir(): File = compose.activity.ownedLegacyDirectory
                override fun getFileStreamPath(name: String): File {
                    require(name.matches(Regex("[a-z0-9-]+\\.bin")))
                    return File(compose.activity.ownedLegacyDirectory, name)
                }
            }), FangqiLocalStorage.forDatabase(db)) { bytes ->
            NativeChineseChessEngine().use { it.restore(bytes) == RestoreResult.Restored }
        }
        fun close() {
            var receipts = emptyList<Deferred<Unit>>(); var jobs = emptyList<Job>()
            val name = compose.activity.ownedDatabaseName; val legacy = compose.activity.ownedLegacyDirectory
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent { }
                val owners = writers.snapshot()
                jobs = owners.mapNotNull { it.viewModelScope.coroutineContext[Job] }
                receipts = owners.filterIsInstance<LocalDataWriterRetirement>().map { it.beginRetirement() }
                activity.viewModelStore.clear()
            }
            runBlocking { withTimeout(30_000) { receipts.awaitAll(); jobs.joinAll() } }
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(name))
            assertTrue(legacy.listFiles()!!.isEmpty()); assertTrue(legacy.delete())
        }
    }
    private fun withApp(block: (Fixture) -> Unit) {
        val f = Fixture()
        try { block(f) } finally { f.close() }
    }
}
