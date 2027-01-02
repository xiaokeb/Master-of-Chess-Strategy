package com.masterofchessstrategy.ui

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.engine.GoAction
import com.masterofchessstrategy.engine.GoPlayer
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.engine.NativeGoEngine
import com.masterofchessstrategy.games.go.GoAiMatchConfig
import com.masterofchessstrategy.games.go.GoLearningLibrary
import com.masterofchessstrategy.games.go.GoLearningProgress
import com.masterofchessstrategy.games.go.GoOpeningStudyLibrary
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.go.data.GoStorageEpochGate
import com.masterofchessstrategy.games.go.data.RoomGoLearningProgressRepository
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class GoOpeningStudyNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()
    private val database get() = compose.activity.ownedDatabase
    private val line = checkNotNull(GoOpeningStudyLibrary.line("9-corners-center"))
    private val images by lazy {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val token = InstrumentationRegistry.getArguments().getString("goStudyRun")?.let(UUID::fromString) ?: UUID.randomUUID()
        File(context.getExternalFilesDir(null), "go-opening-study-qa/$token").apply { check(mkdirs() || isDirectory) }
    }

    @After fun cleanup() {
        val db = database
        val name = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        compose.activityRule.scenario.close()
        runBlocking {
            awaitLocalDataWriters(LocalDataWriterRegistry.forDatabase(db).snapshot()) {}
            GoStorageEpochGate.forDatabase(db).backup(false) {}
        }
        GoLocalDataCheckActivity.closeOwnedDatabase(name)
        assertTrue(InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(name))
        assertTrue(legacy.listFiles()!!.isEmpty())
        assertTrue(legacy.delete())
    }

    @Test fun openingSoundsOnlyOnForwardStepsAndRespectsGlobalMute() {
        fun audio() = ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("dumpsys audio")
        ).bufferedReader().use { it.readText() }
        val pattern = Regex("new player piid:(\\d+)[^\\r\\n]*package:com\\.masterofchessstrategy[^\\r\\n]*")
        fun players() = pattern.findAll(audio()).map { it.groupValues[1] }.toSet()
        fun next() {
            compose.onNodeWithText("下一步").performScrollTo().performClick()
            awaitEvent("事件 1 / 6")
        }
        val before = players()
        openStudy()
        openEndpoint()
        compose.waitUntil(5_000) { (players() - before).size == 1 }
        val player = (players() - before).single()
        compose.onNodeWithText("首步").performScrollTo().performClick()
        awaitEvent("事件 0 / 6")
        assertFalse("player piid:$player event:started" in audio())
        next()
        compose.waitUntil(5_000) { "player piid:$player event:started" in audio() }
        capture("audible-step")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        compose.waitUntil(5_000) { "releasing player piid:$player" in audio() }
        compose.onNodeWithText("返回").performScrollTo().performClick()
        compose.onNodeWithTag(GO_MODES_BACK_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(HOME_SETTINGS_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(SETTINGS_SOUND_TAG).performScrollTo().assertIsOn().performClick()
        compose.waitUntil(5_000) { runBlocking { database.appSettingsDao().find()?.soundEnabled } == false }
        compose.onNodeWithText("返回").performScrollTo().performClick()
        val muted = players()
        openStudy()
        compose.onNodeWithTag("go_opening_line_${line.id}").performScrollTo().performClick()
        awaitEvent("事件 0 / 6")
        next()
        assertTrue((players() - muted).isEmpty())
        capture("muted-step")
    }

    @Test fun openingRemainsReadableBeforeTutorialAndCannotStartAi() {
        openStudy()
        compose.onNodeWithText("完成十课教程后开放简单难度的自动续弈。").performScrollTo().assertIsDisplayed()
        capture("catalog")
        openEndpoint()
        compose.onNodeWithTag("go_opening_start_auto").performScrollTo().assertIsNotEnabled()
        capture("locked-endpoint")
        assertNull(runBlocking { storage().aiEntryRepository().load().active })
    }

    @Test fun confirmedReplacementPreservesExactOpeningThenRealKataGoMakesAnUnrankedMove() {
        val storage = storage()
        val old = runBlocking {
            RoomGoLearningProgressRepository(database).save(GoLearningProgress(GoLearningLibrary.lessons.map { it.id }.toSet()))
            storage.aiEntryRepository().create(GoAiMatchConfig(9), expectedActive = null)
        }
        openStudy()
        openEndpoint()
        compose.onNodeWithTag("go_opening_start_auto").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("取消").performClick()
        assertEquals(old.matchId, runBlocking { storage.aiEntryRepository().load().active?.matchId })
        compose.onNodeWithTag("go_opening_start_auto").performScrollTo().performClick()
        compose.onNodeWithTag("go_opening_confirm_replacement").assertIsEnabled().performClick()
        compose.waitUntil(60_000) { compose.onAllNodesWithTag("go_ai_pause").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("go_ai_pause").performScrollTo().assertIsEnabled().performClick()

        val expected = line.steps.map { GoAction.Place(it.point) }
        compose.waitUntil(90_000) {
            val active = runBlocking { storage.formalAiRepository().load() } ?: return@waitUntil false
            if (active.matchId == old.matchId) return@waitUntil false
            NativeGoEngine(9, 15, 0).use {
                it.restore(active.copyBytes())
                it.eventHistory().size > expected.size
            }
        }
        val active = checkNotNull(runBlocking { storage.formalAiRepository().load() })
        assertTrue(active.config.automatic)
        assertArrayEquals(GoOpeningStudyLibrary.open(line).opening.copyBytes(), active.copyOpeningBytes())
        val history = NativeGoEngine(9, 15, 0).use {
            it.restore(active.copyBytes())
            it.eventHistory()
        }
        assertEquals(expected, history.take(expected.size))
        assertEquals(1, runBlocking { database.goRankedDao().starts().size })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        compose.onNodeWithText("指定开局训练局", substring = true).performScrollTo().assertIsDisplayed()
        capture("katago-training")
    }

    @Test fun switchingFromTheEndReturnsToTheSharedPositionThenPlaysTheSelectedBranch() {
        val start = "19-star-approach"
        val branch = "19-star-side-switch"
        val store = storage()
        openStudy()
        compose.onNodeWithTag("go_opening_line_$start").performScrollTo().performClick()
        awaitEvent("事件 0 / 8")
        compose.onNodeWithTag("go_opening_branch_$branch").assertDoesNotExist()
        compose.onNodeWithText("末步").performScrollTo().performClick()
        awaitEvent("事件 8 / 8")
        compose.onNodeWithTag("go_opening_branch_$branch").performScrollTo()
            .assertTextContains("第 4 手后改走", substring = true)
        capture("opening-branch-choice")
        compose.onNodeWithTag("go_opening_branch_$branch").performClick()
        awaitEvent("事件 4 / 6")
        compose.onNodeWithTag("go_intersection_3_3").assertContentDescriptionEquals("第4行第4列，黑子")
        compose.onNodeWithTag("go_intersection_15_15").assertContentDescriptionEquals("第16行第16列，白子")
        compose.onNodeWithTag("go_intersection_5_3").assertContentDescriptionEquals("第4行第6列，空点")
        capture("opening-shared-position")
        compose.activityRule.scenario.recreate()
        awaitEvent("事件 4 / 6")
        compose.onNodeWithText("下一步").performScrollTo().performClick()
        awaitEvent("事件 5 / 6")
        compose.onNodeWithTag("go_intersection_3_5").assertContentDescriptionEquals("第6行第4列，黑子，最后落点")
        compose.onNodeWithTag("go_opening_explanation").performScrollTo().assertTextContains("沿左边展开", substring = true)
        capture("opening-branch-move")
        assertNull(runBlocking { store.aiEntryRepository().load().active })
    }

    @Test fun cancellingTrainingRestartKeepsKataGoRunningAndConfirmRestoresTheExactOpening() {
        val store = storage()
        val repo = store.formalAiRepository()
        val opening = GoOpeningStudyLibrary.open(line).opening.copyBytes()
        val prefix = line.steps.map { GoAction.Place(it.point) }
        fun active() = runBlocking { checkNotNull(repo.load()) }
        fun events(bytes: ByteArray) = NativeGoEngine(line.boardSize, 15, 0).use { engine ->
            assertEquals(RestoreResult.Restored, engine.restore(bytes))
            engine.eventHistory()
        }
        fun awaitControl(label: String) = compose.waitUntil(60_000) {
            compose.onAllNodes(hasText(label) and hasTestTag("go_ai_pause") and isEnabled())
                .fetchSemanticsNodes().isNotEmpty()
        }
        val pause = compose.onNodeWithTag("go_ai_pause")
        val restart = compose.onNodeWithTag("go_ai_restart")
        runBlocking {
            RoomGoLearningProgressRepository(database).save(GoLearningProgress(GoLearningLibrary.lessons.map { it.id }.toSet()))
        }
        openStudy()
        openEndpoint()
        compose.onNodeWithTag("go_opening_start_auto").performScrollTo().assertIsEnabled().performClick()
        awaitControl("继续思考")
        val initial = active()
        assertTrue(initial.config.automatic)
        assertArrayEquals(opening, initial.copyOpeningBytes())
        assertEquals(prefix, events(initial.copyBytes()))

        pause.performScrollTo().performClick()
        awaitControl("暂停 AI")
        restart.performScrollTo().performClick()
        compose.onNodeWithTag("go_ai_restart_dialog").assertExists()
        compose.onNodeWithTag("go_ai_restart_cancel").performClick()
        awaitControl("暂停 AI")
        val cancelled = active()
        assertEquals(initial.matchId, cancelled.matchId)
        assertArrayEquals(opening, cancelled.copyOpeningBytes())
        val throughCancel = events(cancelled.copyBytes())
        compose.waitUntil(90_000) { events(active().copyBytes()).size > throughCancel.size }
        pause.performScrollTo().performClick()
        awaitControl("继续思考")
        val continued = active()
        assertEquals(initial.matchId, continued.matchId)
        assertArrayEquals(opening, continued.copyOpeningBytes())
        assertEquals(prefix, events(continued.copyBytes()).take(prefix.size))
        assertEquals(throughCancel, events(continued.copyBytes()).take(throughCancel.size))
        capture("opening-restart-cancel-katago")

        restart.performScrollTo().performClick()
        compose.onNodeWithTag("go_ai_restart_confirm").assertIsEnabled().performClick()
        compose.waitUntil(30_000) { active().matchId != initial.matchId }
        awaitControl("继续思考")
        val restarted = active()
        assertEquals(initial.config, restarted.config)
        assertArrayEquals(opening, restarted.copyOpeningBytes())
        assertEquals(prefix, events(restarted.copyBytes()))
        assertTrue(runBlocking { database.goRankedDao().starts().isEmpty() })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("opening-restart-confirmed")
    }

    @Test fun thirteenLineBranchHandsTheWhiteTurnAndExactPrefixToRealKataGo() = verifyBranchContinuation(
        "13-balanced-corners", "13-left-side-choice", GoPlayer.WHITE, "3_6",
        "第7行第4列，黑子，最后落点", "轮到白",
    )

    @Test fun nineLineBranchHandsTheBlackTurnAndExactPrefixToRealKataGo() = verifyBranchContinuation(
        "9-corners-center", "9-left-side-link", GoPlayer.BLACK, "3_4",
        "第5行第4列，白子，最后落点", "白从中央靠向左边",
    )

    @Test fun upperSidePressureRetainsFiveSharedMovesAndStartsRealKataGo() = verifyBranchContinuation(
        "13-balanced-corners", "13-upper-side-pressure", GoPlayer.BLACK, "8_4",
        "第5行第9列，白子，最后落点", "白从中央一侧靠近右上黑子",
        sharedMoves = 5,
    )

    @Test fun invasionTurnsAlongTopAndHandsWhiteToKataGo() = verifyBranchContinuation(
        "19-invasion-block-top", "19-invasion-block-left", GoPlayer.WHITE, "4_3",
        "第4行第5列，黑子，最后落点", "黑补在星位右侧", sharedMoves = 2,
    )

    @Test fun invasionTurnsAlongLeftAndHandsWhiteToKataGo() = verifyBranchContinuation(
        "19-invasion-block-left", "19-invasion-block-top", GoPlayer.WHITE, "3_4",
        "第5行第4列，黑子，最后落点", "黑补在星位下方", sharedMoves = 2,
    )

    private fun verifyBranchContinuation(
        primaryId: String,
        branchId: String,
        nextPlayer: GoPlayer,
        lastIntersection: String,
        lastDescription: String,
        lastExplanation: String,
        sharedMoves: Int = 4,
    ) {
        val branch = checkNotNull(GoOpeningStudyLibrary.line(branchId))
        val primary = checkNotNull(GoOpeningStudyLibrary.line(primaryId))
        val endpoint = GoOpeningStudyLibrary.open(branch).opening
        assertEquals(nextPlayer, endpoint.currentPlayer)
        val store = storage()
        runBlocking {
            RoomGoLearningProgressRepository(database).save(GoLearningProgress(GoLearningLibrary.lessons.map { it.id }.toSet()))
        }
        openStudy()
        compose.onNodeWithTag("go_opening_line_$primaryId").performScrollTo().performClick()
        awaitEvent("事件 0 / ${primary.steps.size}")
        compose.onNodeWithText("末步").performScrollTo().performClick()
        awaitEvent("事件 ${primary.steps.size} / ${primary.steps.size}")
        val move = branch.steps[sharedMoves].point
        compose.onNodeWithTag("go_opening_branch_${branch.id}").performScrollTo()
            .assertTextContains("第${move.y + 1}行第${move.x + 1}列", substring = true).performClick()
        awaitEvent("事件 $sharedMoves / ${branch.steps.size}")
        compose.onNodeWithTag("go_opening_start_auto").performScrollTo().assertIsNotEnabled()
        capture("${branch.boardSize}-shared-position")
        for (event in (sharedMoves + 1)..branch.steps.size) {
            compose.onNodeWithText("下一步").performScrollTo().performClick()
            awaitEvent("事件 $event / ${branch.steps.size}")
            if (event == sharedMoves + 1) {
                compose.onNodeWithTag("go_intersection_${move.x}_${move.y}")
                    .assertContentDescriptionContains("最后落点", substring = true)
                capture("${branch.boardSize}-first-change")
            }
        }
        compose.onNodeWithTag("go_intersection_$lastIntersection").assertContentDescriptionEquals(lastDescription)
        compose.onNodeWithTag("go_opening_explanation").performScrollTo().assertTextContains(lastExplanation, substring = true)
        capture("${branch.boardSize}-branch-endpoint")
        compose.onNodeWithTag("go_opening_start_auto").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(60_000) { compose.onAllNodesWithTag("go_ai_pause").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("go_ai_pause").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(90_000) {
            val saved = runBlocking { store.formalAiRepository().load() } ?: return@waitUntil false
            NativeGoEngine(branch.boardSize, 15, 0).use {
                it.restore(saved.copyBytes()) == RestoreResult.Restored && it.eventHistory().size > branch.steps.size
            }
        }
        val saved = checkNotNull(runBlocking { store.formalAiRepository().load() })
        assertTrue(saved.config.automatic)
        assertArrayEquals(endpoint.copyBytes(), saved.copyOpeningBytes())
        NativeGoEngine(branch.boardSize, 15, 0).use {
            assertEquals(RestoreResult.Restored, it.restore(saved.copyBytes()))
            assertEquals(branch.steps.map { step -> GoAction.Place(step.point) }, it.eventHistory().take(branch.steps.size))
        }
        assertTrue(runBlocking { database.goRankedDao().starts().isEmpty() })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("${branch.boardSize}-branch-katago")
    }

    private fun awaitEvent(label: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun storage(): GoLocalStorage {
        val activity = compose.activity
        val directory = activity.ownedLegacyDirectory
        val isolated = object : ContextWrapper(activity.applicationContext) {
            override fun getApplicationContext(): Context = this
            override fun getDataDir(): File = directory
            override fun getFileStreamPath(name: String): File {
                require(name.matches(Regex("[a-z0-9-]+\\.bin")))
                return File(directory, name)
            }
        }
        return GoLocalStorage(database, isolated)
    }

    private fun openStudy() {
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("go_navigation_opening_study").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("go_opening_line_${line.id}").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openEndpoint() {
        compose.onNodeWithTag("go_opening_line_${line.id}").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("末步").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("go_opening_start_auto").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("末步").performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("事件 6 / 6", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(images, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
