package com.masterofchessstrategy.ui

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.toGameRecord
import com.masterofchessstrategy.data.sealGoLegacySourcesForRestore
import com.masterofchessstrategy.engine.*
import com.masterofchessstrategy.games.go.*
import com.masterofchessstrategy.games.go.data.*
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

/** Real Root/Room/native navigation. Activity recreation is deliberately not process-death proof. */
class GoLessonPracticeNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()
    private val database get() = compose.activity.ownedDatabase
    private val imageDirectory by lazy {
        val runId = InstrumentationRegistry.getArguments().getString("goPracticeRun")?.let { UUID.fromString(it) } ?: UUID.randomUUID()
        File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "go-lesson-practice-qa/$runId").apply { check(mkdirs() || isDirectory) }
    }

    @After fun cleanup() {
        val db = database
        val name = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        compose.activityRule.scenario.close()
        runBlocking {
            awaitLocalDataWriters(LocalDataWriterRegistry.forDatabase(db).snapshot()) { }
            GoStorageEpochGate.forDatabase(db).backup(false) { }
        }
        GoLocalDataCheckActivity.closeOwnedDatabase(name)
        assertTrue(InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(name))
        assertTrue(legacy.listFiles()!!.isEmpty())
        assertTrue(legacy.delete())
    }

    @Test fun lockedPracticeExplainsPrerequisitesAndReturnsWithoutCompletingTheLesson() {
        openLessons()
        val learning = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        val beforeLearning = runBlocking { learning.load() }
        val beforeEndgames = runBlocking { GoEndgameProgressCodec.encode(endgames.load()) }
        compose.onNodeWithTag("go_lesson_practice").performScrollTo().performClick()
        awaitTag("go_endgame_practice_locked")
        compose.onNodeWithTag("go_endgame_practice_locked").performScrollTo()
            .assertTextContains("角上一口气", substring = true)
        assertArrayEquals(beforeEndgames, runBlocking { GoEndgameProgressCodec.encode(endgames.load()) })
        capture("locked-prerequisite")
        compose.onNodeWithTag("go_endgame_required_mainline").performScrollTo().performClick()
        awaitTitle("角上一口气")
        compose.onNodeWithTag("go_intersection_0_1").performClick()
        awaitTag("go_endgame_completed")
        compose.waitUntil(15_000) { runBlocking { "corner-capture" in endgames.load().completedIds } }
        capture("prerequisite-completed")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson("寻找棋子的气")
        assertEquals(beforeLearning, runBlocking { learning.load() })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        assertNull(runBlocking { database.tutorialProgressDao().find(GameType.GO.code) })
        capture("original-lesson-returned")
    }

    private fun audio() = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("dumpsys audio"),
    ).bufferedReader().use { it.readText() }
    private val pattern = Regex("new player piid:(\\d+)[^\\r\\n]*package:com\\.masterofchessstrategy[^\\r\\n]*")
    private fun players() = pattern.findAll(audio()).map { it.groupValues[1] }.toSet()

    @Test fun mainlinePlaysOnceAndSavesSilentlyAfterGlobalMute() {
        fun open() {
            compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
            compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
            awaitTitle(GoEndgameLibrary.mainline.first().title)
        }
        val before = players()
        open()
        compose.waitUntil(5_000) { (players() - before).size == 1 }
        val player = (players() - before).single()
        compose.onNodeWithTag("go_intersection_4_4").performClick()
        compose.waitUntil(5_000) { "player piid:$player event:started" in audio() }
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        compose.waitUntil(5_000) { "releasing player piid:$player" in audio() }
        compose.onNodeWithTag(GO_MODES_BACK_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(HOME_SETTINGS_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(SETTINGS_SOUND_TAG).performScrollTo().assertIsOn().performClick()
        compose.waitUntil(5_000) { runBlocking { database.appSettingsDao().find()?.soundEnabled } == false }
        compose.onNodeWithText("返回").performScrollTo().performClick()
        val muted = players()
        open()
        compose.onNodeWithTag("go_intersection_0_1").performClick()
        awaitTag("go_endgame_completed")
        assertEquals(setOf(GoEndgameLibrary.mainline.first().id),
            runBlocking { RoomGoEndgameProgressRepository(database).load().completedIds })
        assertTrue((players() - muted).isEmpty())
        capture("muted-first-clear")
    }

    @Test fun localGamePlaysSavedMovesAndHonorsGlobalMuteAfterReentry() {
        fun open(): String {
            val before = players()
            compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
            compose.onNodeWithTag(GO_LOCAL_ENTRY_TAG).performScrollTo().performClick()
            awaitTag("go_phase")
            compose.waitUntil(5_000) { (players() - before).size == 1 }
            return (players() - before).single()
        }
        fun awaitTurn(text: String) {
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasTestTag("go_phase") and hasText(text)).fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText("正在保存对局…").fetchSemanticsNodes().isEmpty()
            }
        }
        val first = open()
        awaitTurn("黑方行棋")
        compose.onNodeWithTag("go_intersection_0_0").performClick()
        awaitTurn("白方行棋")
        compose.waitUntil(5_000) { "player piid:$first event:started" in audio() }
        capture("local-go-sound")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        compose.waitUntil(5_000) { "releasing player piid:$first" in audio() }
        compose.onNodeWithTag(GO_MODES_BACK_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(HOME_SETTINGS_TAG).performScrollTo().performClick()
        val setting = compose.onNodeWithTag(SETTINGS_SOUND_TAG)
        setting.performScrollTo().assertIsOn().performClick()
        compose.waitUntil(5_000) { runBlocking { database.appSettingsDao().find()?.soundEnabled } == false }
        setting.assertIsOff()
        compose.onNodeWithText("返回").performScrollTo().performClick()
        val second = open()
        awaitTurn("白方行棋")
        compose.onNodeWithTag("go_intersection_1_0").performClick()
        awaitTurn("黑方行棋")
        SystemClock.sleep(350)
        assertFalse("player piid:$second event:started" in audio())
        capture("local-go-muted")
    }

    @Test fun localResignationSurvivesReentryAndCreatesExactlyOneRoomRecord() {
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_LOCAL_ENTRY_TAG).performScrollTo().performClick()
        awaitTag("go_phase")
        compose.onNodeWithTag("go_intersection_0_0").performClick()
        val resign = compose.onNodeWithTag("go_resign_0")
        resign.performScrollTo().performClick()
        compose.onNodeWithText("继续对局").performClick()
        compose.onNodeWithTag("go_resigned").assertDoesNotExist()
        resign.performScrollTo().performClick()
        compose.onNodeWithTag("go_resign_confirm").performClick()
        awaitTag("go_resigned")
        compose.onNodeWithTag("go_resigned").performScrollTo().assertTextEquals("黑方认输")
        val record = checkNotNull(runBlocking { database.gameRecordDao().listAll() }.single().toGameRecord())
        assertEquals(GameResult.SECOND_PLAYER_WIN, record.result)
        assertEquals(4, record.engineFormatVersion)
        assertEquals(1, record.moveCount)
        NativeGoEngine(19).use { native ->
            assertEquals(RestoreResult.Restored, native.restore(record.engineState))
            assertEquals(GoAction.Resign(GoPlayer.BLACK), native.eventHistory().last())
            assertNull(native.finalScore())
        }
        capture("go-local-resigned")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        compose.onNodeWithTag(GO_LOCAL_ENTRY_TAG).performScrollTo().performClick()
        awaitTag("go_resigned")
        assertEquals(1, runBlocking { database.gameRecordDao().listAll().size })
    }

    @Test fun localClockUsesGlobalSettingAndEndsAnExpiredRestoredTurn() {
        runBlocking {
            database.localDataMigrationDao().sealGoLegacySourcesForRestore()
        }
        compose.onNodeWithTag(HOME_SETTINGS_TAG).performScrollTo().performClick()
        val duration = compose.onNodeWithTag("settings_game_duration_toggle")
        duration.performScrollTo().assertIsOff().performClick()
        compose.waitUntil(10_000) { runBlocking { database.appSettingsDao().find()?.gameDurationMinutes } == 30 }
        compose.onNodeWithText("返回").performScrollTo().performClick()
        fun openLocal() {
            compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
            compose.onNodeWithTag(GO_LOCAL_ENTRY_TAG).performScrollTo().performClick()
        }
        openLocal()
        awaitTag("go_clock")
        val repository = RoomGoSessionRepository(database)
        val first = checkNotNull(runBlocking { repository.load() })
        assertEquals(1_800_000L, first.clock?.limitMillis)
        compose.onNodeWithTag("go_intersection_0_0").performClick()
        compose.waitUntil(10_000) {
            runBlocking { repository.load()?.clock?.active } == GoPlayer.WHITE
        }
        val after = checkNotNull(runBlocking { repository.load() })
        capture("go-clock-running")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        awaitTag(GO_LOCAL_ENTRY_TAG)
        runBlocking {
            val expired = checkNotNull(after.clock).copy(startedAtMillis = System.currentTimeMillis() - 3_600_000L)
            repository.save(after.copy(clock = expired))
        }
        compose.onNodeWithTag(GO_LOCAL_ENTRY_TAG).performScrollTo().performClick()
        awaitTag("go_timeout")
        compose.onNodeWithTag("go_timeout").performScrollTo().assertTextEquals("白方超时")
        val record = checkNotNull(runBlocking { database.gameRecordDao().listAll() }.single().toGameRecord())
        assertEquals(GameResult.FIRST_PLAYER_WIN, record.result)
        assertEquals(5, record.engineFormatVersion)
        GoReplaySession.openSnapshot(record.engineState).use {
            assertEquals(GoAction.Timeout(GoPlayer.WHITE), it.seek(2).lastEvent)
        }
        assertEquals(0L, runBlocking { repository.load()?.clock?.whiteMillis })
        capture("go-clock-expired")
    }

    @Test fun correspondingCaptureAndActivityRecreationPreserveTheOriginalCourseEntry() {
        openLessons()
        compose.onNodeWithText("知识点目录").performScrollTo().performClick()
        compose.onNodeWithText("提走最后一口气").performScrollTo().performClick()
        awaitLesson("提走最后一口气")
        compose.waitUntil(15_000) { runBlocking {
            RoomGoLearningProgressRepository(database).load().lastLessonId == "capture"
        } }
        val before = runBlocking { RoomGoLearningProgressRepository(database).load() }
        compose.onNodeWithTag("go_lesson_practice").performScrollTo().performClick()
        awaitTitle("角上一口气")
        compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo()
            .assertTextContains("提走最后一口气", substring = true)
        capture("corresponding-capture")
        compose.activityRule.scenario.recreate()
        awaitTitle("角上一口气")
        compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo()
            .assertTextContains("提走最后一口气", substring = true)
        capture("activity-recreated")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson("提走最后一口气")
        assertEquals(before, runBlocking { RoomGoLearningProgressRepository(database).load() })
        assertTrue(runBlocking { RoomGoEndgameProgressRepository(database).load().completedIds.isEmpty() })
        capture("capture-lesson-returned")
    }

    @Test fun allLinkedExercisesUseTheActualProductionRulesAndReachTheirGoals() {
        val links = GoLearningLibrary.lessons.flatMap { GoLessonPracticeLink.forLesson(it.id) }
        assertEquals(17, links.size)
        links.forEach { link ->
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(link.puzzleId))
            val plan = GoEndgameLibrary.open(puzzle)
            val session = GoEndgameSession(plan)
            val before = session.state()
            assertFalse(before.completed)
            val moves = when (puzzle.id) {
                "corner-snapback" -> listOf(puzzle.answer, puzzle.answer)
                "shared-liberty-squeeze" -> listOf(puzzle.answer, BoardPosition(4, 4))
                "diagonal-shared-exits" -> listOf(puzzle.answer, BoardPosition(3, 3))
                "edge-four-move-chase" ->
                    listOf(puzzle.answer, BoardPosition(1, 5), BoardPosition(1, 6), BoardPosition(0, 7))
                else -> listOf(puzzle.answer)
            }
            moves.dropLast(1).forEach { move -> assertFalse(session.answer(move).completed) }
            val after = session.answer(moves.last())
            assertTrue(after.completed)
            if (link.lessonId == "suicide") {
                assertEquals(2, before.stones[0])
                assertEquals(0, after.stones[0])
            }
        }
        assertTrue(runBlocking { database.goProgressDao().listAll().isEmpty() })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
    }

    @Test fun captureLessonTeachesBentChainAndFourMoveChaseWithoutBypassingMainline() {
        val lesson = "提走最后一口气"
        val lessons = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        openLessons()
        compose.onNodeWithText("知识点目录").performScrollTo().performClick()
        compose.onNodeWithText(lesson).performScrollTo().performClick()
        awaitLesson(lesson)
        compose.waitUntil(15_000) { runBlocking { lessons.load().lastLessonId == "capture" } }
        val before = runBlocking { lessons.load() }

        val cases = listOf(
            "corner-bent-chain-capture" to listOf(BoardPosition(12, 2)),
            "shared-liberty-squeeze" to listOf(BoardPosition(3, 3), BoardPosition(4, 4)),
            "diagonal-shared-exits" to listOf(BoardPosition(4, 4), BoardPosition(3, 3)),
            "edge-four-move-chase" to listOf(
                BoardPosition(0, 3), BoardPosition(1, 5), BoardPosition(1, 6), BoardPosition(0, 7),
            ),
        )
        cases.forEach { (id, moves) ->
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            val link = compose.onNodeWithTag("go_lesson_practice_$id")
            link.performScrollTo().assertTextEquals("练习：${puzzle.title}").performClick()
            awaitTag("go_endgame_practice_locked")
            compose.onNodeWithTag("go_endgame_practice_locked").performScrollTo()
                .assertTextContains(puzzle.title, substring = true)
            assertFalse(runBlocking { id in endgames.load().completedIds })
            compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
            awaitLesson(lesson)

            val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != id }.map { it.id }.toSet()
            runBlocking { preceding.forEach { endgames.complete(it) } }
            link.performScrollTo().performClick()
            awaitTitle(puzzle.title)
            compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo().assertTextContains(lesson, substring = true)
            moves.forEachIndexed { index, point ->
                compose.onNodeWithTag("go_intersection_${point.x}_${point.y}").performClick()
                if (index < moves.lastIndex) {
                    compose.waitUntil(40_000) {
                        runBlocking { endgames.load().blackMoves == moves.take(index + 1) } &&
                            compose.onAllNodesWithTag("go_endgame_pending_save").fetchSemanticsNodes().isEmpty()
                    }
                    assertEquals(preceding, runBlocking { endgames.load().completedIds })
                }
            }
            awaitTag("go_endgame_completed")
            assertEquals(preceding + id, runBlocking { endgames.load().completedIds })
            capture("capture-lesson-$id")
            compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
            awaitLesson(lesson)
            assertEquals(before, runBlocking { lessons.load() })
        }
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
    }

    @Test fun newLibertiesAndConnectionPracticesPersistThreeFirstClearsAndReturnToTheirLessons() {
        val lessons = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        val cases = listOf(
            Triple("shared-escape", "liberties", "寻找棋子的气"),
            Triple("connection-counter-capture", "connection", "连成一个棋组"),
            Triple("repair-separated-eye", "connection", "连成一个棋组"),
        )
        openLessons()
        val legacyPrefix = GoEndgameLibrary.mainline.takeWhile { it.id != "shared-escape" }.map { it.id }.toSet()
        val firstLink = compose.onNodeWithTag("go_lesson_practice_shared-escape")
        firstLink.performScrollTo().performClick()
        awaitTag("go_endgame_practice_locked")
        compose.onNodeWithTag("go_endgame_practice_locked").performScrollTo()
            .assertTextContains("双组同时解危", substring = true)
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson("寻找棋子的气")
        runBlocking { legacyPrefix.forEach { endgames.complete(it) } }
        val beforeReward = GoEndgameLibrary.rewards(legacyPrefix)
        cases.forEachIndexed { index, (id, lessonId, lessonTitle) ->
            if (index == 1) {
                compose.onNodeWithText("知识点目录").performScrollTo().performClick()
                compose.onNodeWithText(lessonTitle).performScrollTo().performClick()
                awaitLesson(lessonTitle)
            }
            compose.waitUntil(15_000) { runBlocking { lessons.load().lastLessonId == lessonId } }
            val lessonBefore = runBlocking { lessons.load() }
            val expected = legacyPrefix + cases.take(index).map { it.first }
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            compose.onNodeWithTag("go_lesson_practice_$id").performScrollTo().performClick()
            awaitTitle(puzzle.title)
            compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo()
                .assertTextContains(lessonTitle, substring = true)
            compose.onNodeWithTag("go_intersection_6_6").performTouchInput { click(center) }
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("这手合法", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(expected, runBlocking { endgames.load().completedIds })
            compose.onNodeWithTag("go_intersection_${puzzle.answer.x}_${puzzle.answer.y}")
                .performTouchInput { click(center) }
            awaitTag("go_endgame_completed")
            assertEquals(expected + id, runBlocking { endgames.load().completedIds })
            compose.onNodeWithTag("go_endgame_rewards").performScrollTo()
                .assertTextEquals("残局奖励 ${beforeReward.stars + index + 1} 星 · ${beforeReward.score + (index + 1) * 40} 分")
            capture("go-new-tactic-$id")
            compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
            awaitLesson(lessonTitle)
            assertEquals(lessonBefore, runBlocking { lessons.load() })
        }
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
    }

    @Test fun libertiesLessonOpensThirteenLineEdgeEscapeAndKeepsTheLessonProgress() {
        val lesson = "寻找棋子的气"
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("edge-escape-link"))
        val learning = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        openLessons()
        awaitLesson(lesson)
        val prior = runBlocking { learning.load() }
        val practice = compose.onNodeWithTag("go_lesson_practice_${puzzle.id}")
        practice.performScrollTo().performClick()
        awaitTag("go_endgame_practice_locked")
        compose.onNodeWithTag("go_endgame_practice_locked").performScrollTo()
            .assertTextContains(puzzle.title, substring = true)
        capture("edge-escape-lesson-locked")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)

        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        runBlocking { preceding.forEach { endgames.complete(it) } }
        practice.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo().assertTextContains(lesson, substring = true)
        compose.onNodeWithTag("go_intersection_0_7").performClick()
        awaitTag("go_endgame_completed")
        compose.waitUntil(15_000) { runBlocking { puzzle.id in endgames.load().completedIds } }
        capture("edge-escape-lesson-completed")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)
        assertEquals(prior, runBlocking { learning.load() })
        assertEquals(preceding + puzzle.id, runBlocking { endgames.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
    }

    @Test fun koLessonOpensTheCapturePracticeAndReturnsAfterTheFirstClear() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-ko-capture"))
        val prerequisites = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val lessons = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        runBlocking { prerequisites.forEach { endgames.complete(it) } }
        openLessons()
        val lesson = "不能立即回提"
        compose.onNodeWithText("知识点目录").performScrollTo().performClick()
        compose.onNodeWithText(lesson).performScrollTo().performClick()
        awaitLesson(lesson)
        val prior = runBlocking { lessons.load() }
        val before = players()
        compose.onNodeWithTag("go_lesson_practice").performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.waitUntil(5_000) { (players() - before).size == 1 }
        val player = (players() - before).single()
        capture("ko-capture-ready")
        compose.onNodeWithTag("go_intersection_1_2").performClick()
        awaitTag("go_endgame_completed")
        compose.waitUntil(15_000) { runBlocking { puzzle.id in endgames.load().completedIds } }
        compose.waitUntil(5_000) { "player piid:$player event:started" in audio() }
        capture("ko-capture-completed")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)
        assertEquals(prior, runBlocking { lessons.load() })
        assertEquals(prerequisites + puzzle.id, runBlocking { endgames.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
    }

    @Test fun forbiddenPointLessonLinksToTheCaptureExceptionAndKeepsProgressSeparate() {
        openLessons()
        val lesson = "辨认禁着点"
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-counter-capture"))
        val lessons = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        compose.onNodeWithText("知识点目录").performScrollTo().performClick()
        compose.onNodeWithText(lesson).performScrollTo().performClick()
        awaitLesson(lesson)
        val prior = runBlocking { lessons.load() }
        val link = compose.onNodeWithTag("go_lesson_practice")
        link.performScrollTo().assertIsEnabled().performClick()
        awaitTag("go_endgame_practice_locked")
        compose.onNodeWithTag("go_endgame_practice_locked").performScrollTo()
            .assertTextContains(puzzle.title, substring = true)
        capture("counter-capture-locked")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)
        val prerequisites = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        runBlocking { prerequisites.forEach { endgames.complete(it) } }
        link.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo().assertTextContains(lesson, substring = true)
        compose.onNodeWithTag("go_intersection_0_1").performClick()
        awaitTag("go_endgame_completed")
        capture("counter-capture-solved")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)
        assertEquals(prior, runBlocking { lessons.load() })
        assertEquals(prerequisites + puzzle.id, runBlocking { endgames.load().completedIds })
        capture("forbidden-point-lesson-returned")
    }

    @Test fun advancedPracticeKeepsUnlocksAndReturnsToItsOwnLesson() {
        openLessons()
        val lessons = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        val captureId = "shared-liberty-double-capture"
        val connectionId = "join-three-groups"
        val captureLesson = "提走最后一口气"
        val connectionLesson = "连成一个棋组"
        fun selectLesson(title: String) {
            compose.onNodeWithText("知识点目录").performScrollTo().performClick()
            compose.onNodeWithText(title).performScrollTo().performClick()
            awaitLesson(title)
        }
        fun enterAdvanced(id: String) {
            compose.onNodeWithTag("go_lesson_practice_$id").performScrollTo().performClick()
        }
        selectLesson(captureLesson)
        compose.onNodeWithTag("go_lesson_practice").performScrollTo().assertTextEquals("练习：角上一口气")
        compose.onNodeWithTag("go_lesson_practice_$captureId").performScrollTo().assertTextEquals("练习：一气双提")
        capture("advanced-links")
        enterAdvanced(captureId)
        awaitTag("go_endgame_practice_locked")
        compose.onNodeWithTag("go_endgame_practice_locked").performScrollTo().assertTextContains("一气双提", substring = true)
        assertTrue(runBlocking { endgames.load().completedIds.isEmpty() })
        capture("advanced-locked")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(captureLesson)
        val beforeCapture = runBlocking { lessons.load() }
        val prerequisites = GoEndgameLibrary.mainline.takeWhile { it.id != captureId }.map { it.id }.toSet()
        runBlocking { prerequisites.forEach { endgames.complete(it) } }
        enterAdvanced(captureId)
        awaitTitle("一气双提")
        compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo().assertTextContains(captureLesson, substring = true)
        compose.onNodeWithTag("go_intersection_4_4").performClick()
        awaitTag("go_endgame_completed")
        capture("advanced-capture")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(captureLesson)
        assertEquals(beforeCapture, runBlocking { lessons.load() })

        selectLesson(connectionLesson)
        val beforeConnection = runBlocking { lessons.load() }
        compose.onNodeWithTag("go_lesson_practice").performScrollTo().assertTextEquals("练习：连接两子")
        enterAdvanced(connectionId)
        awaitTitle("一点接三组")
        compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo().assertTextContains(connectionLesson, substring = true)
        compose.onNodeWithTag("go_intersection_6_6").performClick()
        awaitTag("go_endgame_completed")
        capture("advanced-connection")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(connectionLesson)
        assertEquals(beforeConnection, runBlocking { lessons.load() })
        assertEquals(prerequisites + captureId + connectionId, runBlocking { endgames.load().completedIds })
    }

    @Test fun connectionLessonBuildsLifeByJoiningTwoOneEyeGroups() {
        openLessons()
        val lesson = "连成一个棋组"
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("link-one-eye-groups"))
        val lessons = RoomGoLearningProgressRepository(database)
        val endgames = RoomGoEndgameProgressRepository(database)
        compose.onNodeWithText("知识点目录").performScrollTo().performClick()
        compose.onNodeWithText(lesson).performScrollTo().performClick()
        awaitLesson(lesson)
        val prior = runBlocking { lessons.load() }
        val link = compose.onNodeWithTag("go_lesson_practice_${puzzle.id}")
        link.performScrollTo().assertTextEquals("练习：两组借眼").performClick()
        awaitTag("go_endgame_practice_locked")
        compose.onNodeWithTag("go_endgame_practice_locked").performScrollTo()
            .assertTextContains(puzzle.title, substring = true)
        assertTrue(runBlocking { endgames.load().completedIds.isEmpty() })
        capture("join-eyes-locked")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)

        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        runBlocking { preceding.forEach { endgames.complete(it) } }
        link.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_source_lesson").performScrollTo().assertTextContains(lesson, substring = true)
        capture("join-eyes-ready")
        compose.onNodeWithTag("go_intersection_2_0").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_intersection_0_0").assertContentDescriptionEquals("第1行第1列，空点，高亮点")
        compose.onNodeWithTag("go_intersection_4_0").assertContentDescriptionEquals("第1行第5列，空点，高亮点")
        compose.onNodeWithTag("go_endgame_completed").performScrollTo().assertIsDisplayed()
        capture("join-eyes-completed")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)
        assertEquals(prior, runBlocking { lessons.load() })
        assertEquals(preceding + puzzle.id, runBlocking { endgames.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
    }

    @Test fun twoMoveCaptureCompletesOnlyAfterBothTargetsAndPersistsProgress() {
        val puzzles = GoEndgameLibrary.mainline
        val tactical = checkNotNull(GoEndgameLibrary.puzzle("two-corners-two-moves"))
        val preceding = puzzles.takeWhile { it.id != tactical.id }.map { it.id }
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking { preceding.forEach { repository.complete(it) } }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzles.first().title)
        compose.onNodeWithTag("go_endgame_catalog").performScrollTo().performClick()
        compose.onNodeWithTag("go_endgame_puzzle_${tactical.id}").performScrollTo().performClick()
        awaitTitle(tactical.title)

        compose.onNodeWithTag("go_intersection_0_1").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("剩余 1 手", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("go_endgame_completed").assertDoesNotExist()
        assertEquals(preceding.toSet(), runBlocking { repository.load().completedIds })
        capture("tactical-first-capture")

        compose.onNodeWithTag("go_intersection_8_7").performClick()
        awaitTag("go_endgame_completed")
        val completed = preceding.toSet() + tactical.id
        assertEquals(completed, runBlocking { repository.load().completedIds })
        capture("tactical-completed")

        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(tactical.title)
        assertEquals(completed, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("tactical-reopened")
    }

    @Test fun snapbackShowsTheOpponentCaptureBeforeTheFirstClear() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-snapback"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking { preceding.forEach { repository.complete(it) } }
        val lessons = RoomGoLearningProgressRepository(database)
        val lesson = "不能立即回提"
        openLessons()
        compose.onNodeWithText("知识点目录").performScrollTo().performClick()
        compose.onNodeWithText(lesson).performScrollTo().performClick()
        awaitLesson(lesson)
        val prior = runBlocking { lessons.load() }
        compose.onNodeWithTag("go_lesson_practice_${puzzle.id}").performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_feedback").assertIsDisplayed()
        capture("snapback-ready")

        val first = compose.onNodeWithTag("go_intersection_0_0")
        first.performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("剩余 1 手", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("go_intersection_1_0").assertContentDescriptionContains("第1行第2列，白子", substring = true)
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("go_endgame_completed").assertDoesNotExist()
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        capture("snapback-defended")

        first.performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 18 星 · 500 分")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertIsDisplayed()
        capture("snapback-completed")
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitLesson(lesson)
        assertEquals(prior, runBlocking { lessons.load() })
    }

    @Test fun nineteenLineTripleCaptureAwardsOnlyTheFirstClear() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("shared-liberty-triple-capture"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_intersection_8_9").assertContentDescriptionContains("白子", substring = true)
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 18 星 · 500 分")
        capture("triple-capture-ready")

        repeat(2) { attempt ->
            compose.onNodeWithTag("go_intersection_9_9").performClick()
            awaitTag("go_endgame_completed")
            for (point in puzzle.captured) {
                compose.onNodeWithTag("go_intersection_${point.x}_${point.y}")
                    .assertContentDescriptionContains("空点", substring = true)
            }
            compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 19 星 · 540 分")
            assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
            if (attempt == 0) {
                capture("triple-capture-completed")
                compose.onNodeWithText("重置本关").performScrollTo().performClick()
                compose.waitUntil(15_000) { compose.onAllNodesWithTag("go_endgame_completed").fetchSemanticsNodes().isEmpty() }
            }
        }
    }

    @Test fun thirteenLineEdgeEscapeSavesOnlyTheFirstClear() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("edge-escape-link"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 7 星 · 100 分")
        compose.onNodeWithTag("go_intersection_2_7").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("没有完成本题目标", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        capture("edge-escape-ready")
        repeat(2) { attempt ->
            compose.onNodeWithTag("go_intersection_0_7").performClick()
            awaitTag("go_endgame_completed")
            compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextEquals(puzzle.success)
            compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 8 星 · 120 分")
            assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
            if (attempt == 0) {
                capture("edge-escape-completed")
                compose.onNodeWithText("重置本关").performScrollTo().performClick()
                compose.waitUntil(15_000) { compose.onAllNodesWithTag("go_endgame_completed").fetchSemanticsNodes().isEmpty() }
            }
        }
    }

    @Test fun thirteenLineBentChainCapturesAllThreeWhiteStones() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-bent-chain-capture"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 8 星 · 120 分")
        val hard = compose.onNodeWithTag("go_endgame_level_HARD")
        val next = checkNotNull(GoEndgameLibrary.puzzle("two-corners-two-moves"))
        compose.onNodeWithTag("go_endgame_catalog").performScrollTo().performClick()
        hard.performScrollTo().assertTextContains("未解锁", substring = true).performClick()
        compose.onNodeWithTag("go_endgame_puzzle_${next.id}").assertIsNotEnabled()
        capture("hard-locked", "go_catalog_panel")
        compose.onNodeWithText("关闭").performClick()
        capture("bent-chain-ready")
        compose.onNodeWithTag("go_intersection_12_2").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextEquals(puzzle.success)
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 9 星 · 140 分")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        capture("bent-chain-completed")
        compose.onNodeWithTag("go_endgame_catalog").performScrollTo().performClick()
        hard.performScrollTo().assertTextContains("困难 0/21")
        compose.onNodeWithTag("go_endgame_puzzle_${next.id}").assertIsEnabled()
        compose.onNodeWithTag("go_endgame_puzzle_corner-counter-capture").assertIsNotEnabled()
        capture("hard-open", "go_catalog_panel")
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithText("下一关").performScrollTo().performClick()
        awaitTitle(next.title)
        assertEquals(next.id, runBlocking { repository.load().lastPuzzleId })
    }

    @Test fun threeEnclosedExitsAwardsOnlyAfterTheThirdMoveAndKeepsThePriorPrefix() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("three-enclosed-exits"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzle.title)
        val rewards = compose.onNodeWithTag("go_endgame_rewards")
        rewards.performScrollTo().assertTextEquals("残局奖励 32 星 · 1140 分")
        for ((position, remaining) in listOf("3_4" to 2, "4_3" to 1)) {
            compose.onNodeWithTag("go_intersection_$position").performClick()
            compose.waitUntil(25_000) {
                compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("剩余 $remaining 手", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(preceding, runBlocking { repository.load().completedIds })
        }
        capture("three-enclosed-exits-before-final")
        compose.onNodeWithTag("go_intersection_5_4").performClick()
        awaitTag("go_endgame_completed")
        rewards.performScrollTo().assertTextEquals("残局奖励 33 星 · 1220 分")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("three-enclosed-exits-completed")
    }

    @Test fun threeMoveEndgameReopensAtTheCommittedReplyAndAwardsOnce() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("three-enclosed-exits"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG)
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        val points = listOf(BoardPosition(3, 4), BoardPosition(4, 3))
        points.forEachIndexed { index, point ->
            compose.onNodeWithTag("go_intersection_${point.x}_${point.y}").performClick()
            compose.waitUntil(25_000) { runBlocking { repository.load().blackMoves == points.take(index + 1) } }
            compose.waitUntil(15_000) {
                compose.onAllNodesWithTag("go_endgame_pending_save").fetchSemanticsNodes().isEmpty()
            }
        }
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextContains("剩余 1 手", substring = true)
        assertEquals(points, runBlocking { repository.load().blackMoves })
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        capture("go-endgame-attempt-resumed")
        compose.onNodeWithTag("go_intersection_5_4").performClick()
        awaitTag("go_endgame_completed")
        val saved = runBlocking { repository.load() }
        assertTrue(saved.blackMoves.isEmpty())
        assertEquals(preceding + puzzle.id, saved.completedIds)
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 33 星 · 1220 分")
        capture("go-endgame-attempt-completed")
    }

    @Test fun threeNewHardExercisesUnlockTheFirstMasterOnlyAfterBothEyes() {
        val repository = RoomGoEndgameProgressRepository(database)
        val exercises = GoEndgameLibrary.puzzles.slice(31..33)
        val master = checkNotNull(GoEndgameLibrary.puzzle("corner-liberty-race"))
        runBlocking {
            GoEndgameLibrary.mainline.take(27).forEach { repository.complete(it.id) }
            repository.select(exercises.first().id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        exercises.forEachIndexed { index, puzzle ->
            awaitTitle(puzzle.title)
            assertFalse(runBlocking { repository.load().isUnlocked(master.id) })
            compose.onNodeWithTag("go_intersection_0_8").performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasText("尝试 1 次")).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(27 + index, runBlocking { repository.load().completedIds.size })
            compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertIsDisplayed()
            capture("${puzzle.id}-retry")
            compose.onNodeWithTag("go_intersection_${puzzle.answer.x}_${puzzle.answer.y}").performClick()
            awaitTag("go_endgame_completed")
            compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextEquals(puzzle.success)
            assertEquals(index == 2, runBlocking { repository.load().isUnlocked(master.id) })
            capture("${puzzle.id}-won")
            compose.onNodeWithText("下一关").performScrollTo().performClick()
        }
        awaitTitle(master.title)
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 30 星 · 980 分")
        capture("master-after-expansion")
    }

    @Test fun distantCountercaptureShowsRefutationAndResumes() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("distant-countercapture"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG)
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_intersection_0_7").performClick()
        compose.waitUntil(40_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("第1行第9列", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(runBlocking { repository.load().blackMoves.isEmpty() })
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertIsDisplayed()
        capture("go-distant-refuted")
        compose.onNodeWithTag("go_intersection_3_0").performClick()
        compose.waitUntil(40_000) {
            runBlocking { repository.load().blackMoves == listOf(puzzle.answer) } &&
                compose.onAllNodesWithTag("go_endgame_pending_save").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextContains("剩余 1 手", substring = true)
        capture("go-distant-resumed")
        compose.onNodeWithTag("go_intersection_0_7").performClick()
        awaitTag("go_endgame_completed")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { repository.load().blackMoves.isEmpty() })
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 27 星 · 860 分")
        capture("go-distant-completed")
    }

    @Test fun diagonalPairResumesBeforeTheFinalCapture() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("diagonal-shared-exits"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG)
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_intersection_4_4").performClick()
        compose.waitUntil(40_000) {
            runBlocking { repository.load().blackMoves == listOf(puzzle.answer) } &&
                compose.onAllNodesWithTag("go_endgame_pending_save").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextContains("剩余 1 手", substring = true)
        capture("go-diagonal-resumed")
        compose.onNodeWithTag("go_intersection_3_3").performClick()
        awaitTag("go_endgame_completed")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { repository.load().blackMoves.isEmpty() })
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 26 星 · 820 分")
        capture("go-diagonal-completed")
    }

    @Test fun fourMoveEdgeChaseResumesAfterTheThirdMoveAndSavesTheFirstClear() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("edge-four-move-chase"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG)
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        val points = listOf(puzzle.answer, BoardPosition(1, 5), BoardPosition(1, 6))
        points.forEachIndexed { index, point ->
            compose.onNodeWithTag("go_intersection_${point.x}_${point.y}").performClick()
            compose.waitUntil(40_000) {
                runBlocking { repository.load().blackMoves == points.take(index + 1) } &&
                    compose.onAllNodesWithTag("go_endgame_pending_save").fetchSemanticsNodes().isEmpty()
            }
        }
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        entry.performScrollTo().performClick()
        awaitTitle(puzzle.title)
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextContains("剩余 1 手", substring = true)
        capture("go-edge-chase-resumed")
        compose.onNodeWithTag("go_intersection_0_7").performClick()
        awaitTag("go_endgame_completed")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { repository.load().blackMoves.isEmpty() })
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 34 星 · 1300 分")
        capture("go-edge-chase-completed")
    }

    @Test fun counterCaptureUnlocksDoubleConnectionAndAlternateAnswerPersists() {
        val puzzles = GoEndgameLibrary.mainline
        val escape = checkNotNull(GoEndgameLibrary.puzzle("corner-counter-capture"))
        val connection = checkNotNull(GoEndgameLibrary.puzzle("connect-between-white-groups"))
        val preceding = puzzles.takeWhile { it.id != escape.id }.map { it.id }
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(escape.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(escape.title)
        compose.onNodeWithTag("go_intersection_1_1").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("没有完成本题目标", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(preceding.toSet(), runBlocking { repository.load().completedIds })
        capture("escape-direct-extension-rejected")
        compose.onNodeWithTag("go_intersection_0_1").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_endgame_completed").performScrollTo().assertIsDisplayed()
        capture("escape-counter-capture")

        compose.onNodeWithText("下一关").performScrollTo().performClick()
        awaitTitle(connection.title)
        compose.onNodeWithTag("go_intersection_8_8").assertContentDescriptionEquals("第9行第9列，黑子，高亮点")
        compose.onNodeWithTag("go_intersection_10_8").assertContentDescriptionEquals("第9行第11列，黑子，高亮点")
        compose.onNodeWithTag("go_intersection_9_9").assertContentDescriptionEquals("第10行第10列，空点")
        compose.onNodeWithTag("go_intersection_9_9").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_endgame_completed").performScrollTo().assertIsDisplayed()
        capture("connection-alternate-answer")

        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(connection.title)
        assertEquals(preceding.toSet() + escape.id + connection.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
    }

    @Test fun threeTwoMoveChallengesFinishInSequenceAndPersistRewards() {
        val ids = listOf("sealed-interior-liberties", "edge-extension-net", "shared-liberty-squeeze")
        val secondMoves = listOf("5_4", "0_6", "4_4")
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != ids.first() }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(ids.first())
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        ids.forEachIndexed { index, id ->
            val puzzle = checkNotNull(GoEndgameLibrary.puzzle(id))
            awaitTitle(puzzle.title)
            compose.onNodeWithTag("go_intersection_${puzzle.answer.x}_${puzzle.answer.y}").performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("剩余 1 手", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(preceding + ids.take(index), runBlocking { repository.load().completedIds })
            if (id == "edge-extension-net") capture("edge-extension-defense")
            compose.onNodeWithTag("go_intersection_${secondMoves[index]}").performClick()
            awaitTag("go_endgame_completed")
            if (index < ids.lastIndex) compose.onNodeWithText("下一关").performScrollTo().performClick()
        }
        assertEquals(preceding + ids, runBlocking { repository.load().completedIds })
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 22 星 · 660 分")
        capture("two-move-challenges-complete")
    }

    @Test fun firstClearRewardsReachProfileOnceAndSurviveRecreation() {
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle("角上一口气")
        val rewards = compose.onNodeWithTag("go_endgame_rewards")
        rewards.performScrollTo().assertTextEquals("残局奖励 0 星 · 0 分")
        compose.onNodeWithTag("go_intersection_0_1").performClick()
        awaitTag("go_endgame_completed")
        rewards.performScrollTo().assertTextEquals("残局奖励 1 星 · 10 分")
        capture("go-first-clear-reward")

        compose.onNodeWithText("重置本关").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("go_endgame_completed").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("go_intersection_0_1").performClick()
        awaitTag("go_endgame_completed")
        rewards.performScrollTo().assertTextEquals("残局奖励 1 星 · 10 分")
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("go-repeat-clear-reward")

        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        awaitTag(GO_ENDGAMES_ENTRY_TAG)
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        awaitTag(HOME_PROFILE_TAG)
        compose.onNodeWithTag(HOME_PROFILE_TAG).performScrollTo().performClick()
        fun checkProfile() {
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("累计星级 1 · 累计积分 10").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("累计星级 1 · 累计积分 10").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("总胜场：0").performScrollTo().assertIsDisplayed()
        }
        checkProfile()
        compose.activityRule.scenario.recreate()
        checkProfile()
        capture("go-profile-reward")
    }

    @Test fun masterPuzzleRequiresThreeMovesAndAwardsEightyPointsOnce() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-liberty-race"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzle.title)
        val rewards = compose.onNodeWithTag("go_endgame_rewards")
        rewards.performScrollTo().assertTextEquals("残局奖励 30 星 · 980 分")
        capture("master-initial")
        for ((point, remaining) in listOf("0_1" to 2, "8_7" to 1)) {
            compose.onNodeWithTag("go_intersection_$point").performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("剩余 $remaining 手", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(preceding, runBlocking { repository.load().completedIds })
        }
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertIsDisplayed()
        capture("master-second-move")
        compose.onNodeWithTag("go_intersection_7_8").performClick()
        awaitTag("go_endgame_completed")
        rewards.performScrollTo().assertTextEquals("残局奖励 31 星 · 1060 分")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("master-first-clear")
    }

    @Test fun lifeFilterUnlocksTheSecondPuzzleAfterAValidTwoEyeSolution() {
        val first = checkNotNull(GoEndgameLibrary.puzzle("corner-separate-eyes"))
        val second = checkNotNull(GoEndgameLibrary.puzzle("link-one-eye-groups"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != first.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(first.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(first.title)
        fun openLifeFilter() {
            compose.onNodeWithTag("go_endgame_catalog").performScrollTo().performClick()
            compose.onNodeWithTag("go_endgame_filter_LIFE").performScrollTo().performClick()
        }
        val next = compose.onNodeWithTag("go_endgame_puzzle_${second.id}")
        openLifeFilter()
        next.performScrollTo().assertIsNotEnabled()
        capture("life-filter-locked", "go_catalog_panel")
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithTag("go_intersection_1_1").assertContentDescriptionEquals("第2行第2列，黑子，高亮点")
        compose.onNodeWithTag("go_intersection_0_0").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("围住两只真眼", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        compose.onNodeWithTag("go_intersection_1_0").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_intersection_0_0").assertContentDescriptionEquals("第1行第1列，空点，高亮点")
        compose.onNodeWithTag("go_intersection_2_0").assertContentDescriptionEquals("第1行第3列，空点，高亮点")
        compose.onNodeWithTag("go_endgame_completed").performScrollTo().assertIsDisplayed()
        capture("life-first-clear")
        // Reopening the catalog preserves the selected theme.
        compose.onNodeWithTag("go_endgame_catalog").performScrollTo().performClick()
        compose.onNodeWithTag("go_endgame_puzzle_${first.id}").assertIsSelected().assertTextContains("✓ 已完成", substring = true)
        next.performScrollTo().assertIsNotEnabled()
        capture("life-filter-open", "go_catalog_panel")
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        val required = GoEndgameLibrary.mainline.takeWhile { it.id != second.id }.map { it.id }.toSet()
        runBlocking { (required - preceding - first.id).forEach { repository.complete(it) } }
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(first.title)
        openLifeFilter()
        capture("life-chapter-open", "go_catalog_panel")
        next.performScrollTo().assertIsEnabled().performClick()
        awaitTitle(second.title)
        compose.onNodeWithTag("go_intersection_4_1").assertContentDescriptionEquals("第2行第5列，黑子，高亮点")
        compose.onNodeWithTag("go_intersection_2_0").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_intersection_4_0").assertContentDescriptionEquals("第1行第5列，空点，高亮点")
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 13 星 · 300 分")
        assertEquals(required + second.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("life-second-clear")
    }

    @Test fun lifeCounterCaptureWaitsForTheSecondMoveBeforeAwardingCredit() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("corner-life-counter-capture"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzle.title)
        capture("life-counter-start")
        compose.onNodeWithTag("go_intersection_1_0").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("剩余 1 手", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("go_intersection_3_0").assertContentDescriptionEquals("第1行第4列，白子，最后落点")
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertIsDisplayed()
        capture("life-counter-defense")
        compose.onNodeWithTag("go_intersection_2_0").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_intersection_3_0").assertContentDescriptionEquals("第1行第4列，空点，高亮点")
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 32 星 · 1140 分")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("life-counter-clear")
    }

    @Test fun threeMasterLifeProblemsKeepOldRewardsAndResumeTheLastDefense() {
        val repository = RoomGoEndgameProgressRepository(database)
        val additions = GoEndgameLibrary.mainline.drop(34)
        runBlocking {
            GoEndgameLibrary.mainline.take(34).forEach { repository.complete(it.id) }
            repository.select(additions.first().id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG)
        entry.performScrollTo().performClick()
        awaitTitle("提接生眼")
        compose.onNodeWithTag("go_intersection_4_2").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("围住三只真眼", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(34, runBlocking { repository.load().completedIds.size })
        capture("bridge-retry")
        fun solve(x: Int, y: Int, count: Int, label: String) {
            compose.onNodeWithTag("go_intersection_${x}_$y").performClick()
            awaitTag("go_endgame_completed")
            assertEquals(count, runBlocking { repository.load().completedIds.size })
            compose.onNodeWithTag("go_endgame_rewards").performScrollTo()
                .assertTextEquals("残局奖励 $count 星 · ${1300 + 80 * (count - 34)} 分")
            capture(label)
            if (count < 37) compose.onNodeWithText("下一关").performScrollTo().performClick()
        }
        solve(4, 1, 35, "bridge-clear")
        awaitTitle("一提三眼")
        solve(4, 4, 36, "triple-clear")
        awaitTitle("两侧护眼")
        compose.onNodeWithTag("go_intersection_1_0").performClick()
        compose.waitUntil(30_000) {
            runBlocking { repository.load().blackMoves == listOf(BoardPosition(1, 0)) } &&
                compose.onAllNodesWithTag("go_endgame_pending_save").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("go_endgame_back").performScrollTo().performClick()
        entry.performScrollTo().performClick()
        awaitTitle("两侧护眼")
        compose.onNodeWithTag("go_intersection_5_0").assertContentDescriptionEquals("第1行第6列，白子，最后落点")
        compose.onNodeWithTag("go_endgame_feedback").performScrollTo().assertTextContains("请完成三眼", substring = true)
        capture("pockets-resume")
        solve(6, 0, 37, "pockets-clear")
        for (x in listOf(0, 3, 5)) {
            compose.onNodeWithTag("go_intersection_${x}_0").assertContentDescriptionEquals("第1行第${x + 1}列，空点，高亮点")
        }
        assertTrue(runBlocking { repository.load().blackMoves.isEmpty() })
    }

    @Test fun interiorLifeHighlightsThreeEyesOnThirteenLineBoard() {
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle("interior-three-eyes"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(puzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(puzzle.title)
        capture("interior-life-start")

        compose.onNodeWithTag("go_intersection_5_5").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_feedback") and hasText("围住三只真眼", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(preceding, runBlocking { repository.load().completedIds })
        compose.onNodeWithTag("go_intersection_6_5").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_intersection_5_5").assertContentDescriptionEquals("第6行第6列，空点，高亮点")
        compose.onNodeWithTag("go_intersection_7_5").assertContentDescriptionEquals("第6行第8列，空点，高亮点")
        compose.onNodeWithTag("go_intersection_6_6").assertContentDescriptionEquals("第7行第7列，空点，高亮点")
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 14 星 · 340 分")
        assertEquals(preceding + puzzle.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("interior-life-clear")
    }

    @Test fun captureAndConnectionExercisesAdvanceTheMainlineAndSaveRewards() {
        val capturePuzzle = checkNotNull(GoEndgameLibrary.puzzle("shared-liberty-double-capture"))
        val connection = checkNotNull(GoEndgameLibrary.puzzle("join-three-groups"))
        val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != capturePuzzle.id }.map { it.id }.toSet()
        val repository = RoomGoEndgameProgressRepository(database)
        runBlocking {
            preceding.forEach { repository.complete(it) }
            repository.select(capturePuzzle.id)
        }
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitTitle(capturePuzzle.title)
        capture("double-capture-start")
        compose.onNodeWithTag("go_intersection_4_4").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_intersection_3_4").assertContentDescriptionEquals("第5行第4列，空点")
        compose.onNodeWithTag("go_intersection_5_4").assertContentDescriptionEquals("第5行第6列，空点")
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 15 星 · 380 分")
        capture("double-capture-clear")
        compose.onNodeWithText("下一关").performScrollTo().performClick()
        awaitTitle(connection.title)
        capture("three-groups-start")
        compose.onNodeWithTag("go_intersection_6_6").performClick()
        awaitTag("go_endgame_completed")
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo().assertTextEquals("残局奖励 16 星 · 420 分")
        assertEquals(preceding + capturePuzzle.id + connection.id, runBlocking { repository.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("three-groups-clear")
    }

    private fun openLessons() {
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_LEARNING_ENTRY_TAG).performScrollTo().performClick()
        awaitLesson("寻找棋子的气")
    }
    private fun awaitTag(tag: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun awaitLesson(title: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_lesson_title") and hasText(title, substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun awaitTitle(title: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("go_endgame_title") and hasText(title))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun capture(label: String, tag: String? = null) {
        compose.waitForIdle()
        val bitmap = (if (tag == null) compose.onRoot() else compose.onNodeWithTag(tag)).captureToImage().asAndroidBitmap()
        File(imageDirectory, "$label.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
