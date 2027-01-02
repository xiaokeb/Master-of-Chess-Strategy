package com.masterofchessstrategy.ui

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.filters.LargeTest
import com.masterofchessstrategy.data.GameBackupPreparationContext
import com.masterofchessstrategy.data.AppSettings
import com.masterofchessstrategy.data.RoomAppSettingsRepository
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.CompetitionMahjongMatchArchive
import com.masterofchessstrategy.data.TutorialProgressEntity
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.NativeCompetitionMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.games.competition_mahjong.CompetitionMahjongActionKind
import com.masterofchessstrategy.games.competition_mahjong.data.finishCompetitionMahjongTestHand
import com.masterofchessstrategy.games.competition_mahjong.data.CompetitionMahjongFormalBackupAdapter
import com.masterofchessstrategy.games.competition_mahjong.data.CompetitionMahjongNativeWinFixture
import com.masterofchessstrategy.games.competition_mahjong.learning.*
import com.masterofchessstrategy.games.competition_mahjong.match.CompetitionMahjongBotStrategy
import com.masterofchessstrategy.games.competition_mahjong.match.CompetitionMahjongCompetitionConfig
import com.masterofchessstrategy.games.competition_mahjong.match.CompetitionMahjongMatchCheckpoint
import com.masterofchessstrategy.games.competition_mahjong.match.CompetitionMahjongMatchCheckpointCodec
import com.masterofchessstrategy.games.competition_mahjong.match.CompetitionMahjongMatchLedger
import com.masterofchessstrategy.games.competition_mahjong.match.CompetitionMahjongMatchController
import com.masterofchessstrategy.games.competition_mahjong.match.CompetitionMahjongMatchStore
import com.masterofchessstrategy.games.competition_mahjong.match.policy.competitionMahjongProductionStrategies
import com.masterofchessstrategy.games.competition_mahjong.match.play.CompetitionMahjongMatchPlayViewModel
import com.masterofchessstrategy.games.competition_mahjong.match.storage.CompetitionMahjongFormalSnapshotCodec
import com.masterofchessstrategy.games.competition_mahjong.match.storage.room.CompetitionMahjongFormalHost
import com.masterofchessstrategy.games.competition_mahjong.match.storage.room.CompetitionMahjongFormalRoomStorage
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

/** Real navigation and Room commits, isolated from every existing user/tutorial row. */
class CompetitionMahjongNavigationIntegrationTest {
    @get:Rule val compose = createAndroidComposeRule<TigerGoatNavigationCheckActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var database: MocsDatabase
    private val runId = UUID.randomUUID().toString()
    private val cardTag = "competition_mahjong_learning_card"
    private val nextTag = "competition_mahjong_learning_next"

    @Before fun prepare() {
        database = compose.activity.ownedDatabase
        compose.waitForIdle()
    }

    @After fun cleanup() {
        val name = compose.activity.ownedDatabaseName
        compose.activityRule.scenario.close()
        runBlocking {
            com.masterofchessstrategy.settings.awaitLocalDataWriters(
                com.masterofchessstrategy.settings.LocalDataWriterRegistry.forDatabase(database).snapshot()) {}
        }
        TigerGoatNavigationCheckActivity.closeOwnedDatabase(name)
        assertTrue(instrumentation.targetContext.deleteDatabase(name))
    }
    @Test fun navigationPreservesLearningAndKeepsUnqualifiedFormalPlayLocked() {
        enterModes()
        capture("modes")
        clickReady("competition_formal_entry")
        waitForTag("competition_formal_summary")
        compose.onNodeWithTag("competition_formal_play").assertIsNotEnabled()
        capture("formal-locked")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        waitForTag(COMPETITION_MAHJONG_MODES_TAG)
        enterLearning()
        waitForCard(CompetitionMahjongLearningLibrary.chapters.first().cards.first())
        compose.onNodeWithTag(nextTag).performScrollTo().assertIsNotEnabled()
        capture("first-card")
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag(COMPETITION_MAHJONG_MODES_TAG).assertExists()
        compose.onNodeWithTag(COMPETITION_MAHJONG_MODES_BACK_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).assertExists()
        assertNull(progress())
        assertOtherGamesUntouched()
    }

    @Test fun qualifiedFormalNavigationSavesARealMoveAndReopensTheSameMatch() {
        runBlocking {
            val store = RoomCompetitionMahjongLearningProofStore(database, database.competitionMahjongLearningProofDao())
            for (chapter in CompetitionMahjongLearningProofCatalog.chapterIds) {
                store.confirm(CompetitionMahjongLearningProofRequest(UUID.randomUUID().toString(), chapter,
                    CompetitionMahjongLearningProofCatalog.cardIds(chapter), 1))
            }
        }
        enterModes()
        clickReady("competition_formal_entry")
        waitForTag("competition_formal_summary")
        capture("formal-unlocked")
        clickReady("competition_formal_statistics")
        waitForTag("competition_mahjong_statistics_empty")
        capture("formal-statistics")
        compose.onNodeWithText("返回").performScrollTo().performClick()
        clickReady("competition_formal_history")
        waitForTag("competition_mahjong_history_empty")
        capture("formal-history")
        compose.onNodeWithText("返回").performScrollTo().performClick()

        clickReady("competition_formal_play")
        waitForTag("competition_mahjong_action_bar")
        val owner = LocalDataWriterRegistry.forDatabase(database).snapshot()
            .filterIsInstance<CompetitionMahjongMatchPlayViewModel>().single()
        compose.waitUntil(15_000) { owner.state.value.canOperate }
        compose.onNodeWithText("设置").assertIsDisplayed().performClick()
        clickReady("competition_mahjong_match_pause")
        compose.waitUntil(15_000) { owner.state.value.let { it.paused && it.canOperate } }
        compose.onNodeWithText("返回牌桌").performClick()
        val start = checkNotNull(activeMatch())
        assertEquals(CompetitionMahjongBotStrategy.POSITION_SEEDED_WMO_KONGS, start.config.botStrategy)
        assertEquals(3, start.engineRecord[4].toInt())
        assertEquals(3, start.engineRecord[16].toInt())
        val discard = hasText("出 ", substring = true) and hasClickAction() and isEnabled()
        compose.waitUntil(10_000) { compose.onAllNodes(discard).fetchSemanticsNodes().isNotEmpty() }
        val screen = compose.activity.resources.configuration
        if (screen.screenWidthDp >= 600 && screen.screenHeightDp < 360) {
            val summary = compose.onNodeWithTag("competition_mahjong_match_summary").getUnclippedBoundsInRoot()
            val table = compose.onNodeWithTag("competition_mahjong_table").getUnclippedBoundsInRoot()
            assertTrue(summary.right <= table.left)
        }
        capture("formal-table-entry")
        compose.onNodeWithTag("competition_mahjong_local_tiles").performScrollTo().assertIsDisplayed()
        capture("formal-table")
        compose.onNodeWithTag("competition_mahjong_action_bar").performScrollTo()
        capture("formal-actions")
        val table = checkNotNull(owner.state.value.table)
        val chosen = checkNotNull(table.availableActions.first { it.kind == CompetitionMahjongActionKind.DISCARD }.tile)
        val tileIndex = checkNotNull(table.seats[table.localSeat].visibleHand).indexOf(chosen)
        assertTrue(tileIndex >= 0)
        val selectedTile = compose.onNodeWithTag("competition_mahjong_hand_tile_$tileIndex")
        val confirm = compose.onNodeWithTag("competition_mahjong_confirm_discard")
        compose.onNodeWithTag("competition_mahjong_local_tiles").performScrollTo()
        selectedTile.performScrollTo().performClick().assertIsSelected()
        assertArrayEquals(start.engineRecord, activeMatch()?.engineRecord)
        selectedTile.performClick()
        confirm.assertDoesNotExist()
        assertArrayEquals(start.engineRecord, activeMatch()?.engineRecord)
        selectedTile.performClick()
        confirm.assertIsDisplayed()
        capture("formal-hand-discard")

        val sqlite = database.openHelper.writableDatabase
        sqlite.execSQL("CREATE TRIGGER fail_hand_discard BEFORE UPDATE OF mctx ON competition_mahjong_formal " +
            "WHEN NEW.viewerPlayerId = 0 BEGIN SELECT RAISE(ABORT, 'QA discard save'); END")
        try {
            confirm.performClick()
            compose.waitUntil(15_000) { owner.state.value.let { !it.busy && it.series.needsSave } }
            assertArrayEquals(start.engineRecord, activeMatch()?.engineRecord)
            confirm.assertDoesNotExist()
        } finally {
            sqlite.execSQL("DROP TRIGGER fail_hand_discard")
        }
        clickReady("competition_mahjong_match_retry")
        compose.waitUntil(15_000) { owner.state.value.canOperate }
        val saved = checkNotNull(activeMatch())
        assertFalse(saved.engineRecord.contentEquals(start.engineRecord))
        val hand = saved.config.handConfig(saved.activeHandIndex)
        NativeCompetitionMahjongSession(hand.seed, hand.dealerSeat, hand.roundWind, hand.viewerSeat, hand.scoring).use {
            assertEquals(RestoreResult.Restored, it.restore(saved.engineRecord))
            val frame = it.snapshot()
            assertEquals(chosen, frame.pendingTile ?: frame.seats[table.localSeat].discards.lastOrNull())
        }
        compose.onNodeWithText("返回").assertIsDisplayed().performClick()
        waitForTag("competition_formal_summary")
        clickReady("competition_formal_play")
        waitForTag("competition_mahjong_table")
        assertEquals(start.config.matchId, activeMatch()?.config?.matchId)
        assertEquals(start.config.botStrategy, activeMatch()?.config?.botStrategy)
        assertArrayEquals(saved.engineRecord, activeMatch()?.engineRecord)
        capture("formal-resumed")
        assertOtherGamesUntouched()
    }

    @Test fun formalTableHonorsSoundSettingAndReleasesPlayerOnExit() {
        runBlocking {
            val lessons = RoomCompetitionMahjongLearningProofStore(database, database.competitionMahjongLearningProofDao())
            for (chapter in CompetitionMahjongLearningProofCatalog.chapterIds) {
                lessons.confirm(CompetitionMahjongLearningProofRequest(UUID.randomUUID().toString(), chapter,
                    CompetitionMahjongLearningProofCatalog.cardIds(chapter), 1))
            }
            RoomAppSettingsRepository(database.appSettingsDao()).save(AppSettings.DEFAULT.copy(soundEnabled = true))
        }
        fun audio() = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("dumpsys audio"))
            .bufferedReader().use { it.readText() }
        // Android audio dumps identify the same player by package or by process UID/PID.
        val ownerPattern = "(?:package:com\\.masterofchessstrategy|uid/pid:${Process.myUid()}/${Process.myPid()})"
        val playerPattern = Regex("new player piid:(\\d+)[^\\r\\n]*$ownerPattern\\b")
        fun started(playerId: String) = Regex("player piid:$playerId (?:event|state):started\\b").containsMatchIn(audio())
        val baseline = playerPattern.findAll(audio()).map { it.groupValues[1] }.toSet()
        enterModes()
        clickReady("competition_formal_entry")
        clickReady("competition_formal_play")
        val discard = hasText("出 ", substring = true) and hasClickAction() and isEnabled()
        compose.waitUntil(10_000) { compose.onAllNodes(discard).fetchSemanticsNodes().isNotEmpty() }
        val first = checkNotNull(activeMatch())
        var player: String? = null
        compose.waitUntil(5_000) {
            player = playerPattern.findAll(audio()).map { it.groupValues[1] }.firstOrNull { it !in baseline }
            player != null
        }
        val id = checkNotNull(player)
        compose.onNodeWithTag("competition_mahjong_action_bar").performScrollTo()
        compose.onAllNodes(discard).onFirst().performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.waitUntil(10_000) { activeMatch()?.engineRecord?.contentEquals(first.engineRecord) == false }
        compose.waitUntil(5_000) { started(id) }
        capture("formal-audio-table")
        val owner = LocalDataWriterRegistry.forDatabase(database).snapshot()
            .filterIsInstance<CompetitionMahjongMatchPlayViewModel>().single()
        compose.waitUntil(20_000) { owner.state.value.canOperate }
        compose.onNodeWithText("返回").assertIsDisplayed().performClick()
        waitForTag("competition_formal_summary")
        compose.waitUntil(5_000) { "releasing player piid:$id" in audio() }
        compose.onNodeWithText("返回").performScrollTo().performClick()
        compose.onNodeWithTag(COMPETITION_MAHJONG_MODES_BACK_TAG).performScrollTo().performClick()
        clickReady(HOME_SETTINGS_TAG)
        val mute = compose.onNodeWithTag(SETTINGS_SOUND_TAG)
        mute.performScrollTo().assertIsOn().performClick()
        compose.waitUntil(5_000) {
            (runBlocking { database.appSettingsDao().find()?.soundEnabled }) == false
        }
        mute.assertIsOff()
        compose.onNodeWithText("返回").performScrollTo().performClick()
        val beforeReopen = playerPattern.findAll(audio()).map { it.groupValues[1] }.toSet()
        enterModes()
        clickReady("competition_formal_entry")
        clickReady("competition_formal_play")
        waitForTag("competition_mahjong_table")
        var reopened: String? = null
        compose.waitUntil(5_000) {
            reopened = playerPattern.findAll(audio()).map { it.groupValues[1] }.firstOrNull { it !in beforeReopen }
            reopened != null
        }
        assertEquals(first.config.matchId, activeMatch()?.config?.matchId)
        assertFalse(started(checkNotNull(reopened)))
        // A saved discard may reopen at a claim prompt. Start at the dealer's
        // first turn to exercise the same action under the new sound setting.
        compose.onNodeWithText("设置").assertIsDisplayed().performClick()
        waitForTag("competition_mahjong_match_settings")
        compose.onNodeWithTag("competition_mahjong_match_confirm_new").assertIsDisplayed().assertIsEnabled()
            .performTouchInput { click() }
        compose.waitUntil(15_000) { activeMatch()?.config?.matchId?.let { it != first.config.matchId } == true }
        val beforeMutedMove = checkNotNull(activeMatch())
        compose.waitUntil(10_000) { compose.onAllNodes(discard).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("competition_mahjong_action_bar").performScrollTo()
        compose.onAllNodes(discard).onFirst().performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.waitUntil(10_000) { activeMatch()?.engineRecord?.contentEquals(beforeMutedMove.engineRecord) == false }
        SystemClock.sleep(350)
        assertFalse(started(checkNotNull(reopened)))
        capture("formal-audio-reopened")
    }

    @LargeTest
    @Test fun restoredNativeWinsCanStartAllThreeHigherTiersFromTableSettings() {
        runBlocking {
            val records = CompetitionMahjongNativeWinFixture.records(45)
            val formal = CompetitionMahjongFormalBackupAdapter(competitionMahjongProductionStrategies)
                .prepareContainer(records, GameBackupPreparationContext())
            val learning = CompetitionMahjongLearningBackupAdapter()
                .prepareRestore(records.single { it.kind == CompetitionMahjongLearningBackupAdapter.KIND })
            database.withTransaction {
                learning.write(database)
                formal.write(database)
            }
        }
        enterModes()
        clickReady("competition_formal_entry")
        clickReady("competition_formal_play")
        waitForTag("competition_mahjong_table")
        for ((level, expectedAllowance) in listOf(1 to 3, 2 to 1, 3 to 0)) {
            val before = checkNotNull(activeMatch()).config.matchId
            compose.onNodeWithText("设置").assertIsDisplayed().assertIsEnabled().performClick()
            waitForTag("competition_mahjong_match_settings")
            clickReady("competition_mahjong_match_level_$level")
            capture("growth-level-$level")
            val confirm = "competition_mahjong_match_confirm_new"
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasTestTag(confirm) and isEnabled()).fetchSemanticsNodes().size == 1
            }
            // AlertDialog keeps its buttons outside the scrollable settings body.
            compose.onNodeWithTag(confirm).assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
            compose.waitUntil(15_000) { activeMatch()?.config?.let { it.matchId != before && it.botLevel == level } == true }
            waitForTag("competition_mahjong_table")
            val start = checkNotNull(activeMatch())
            assertEquals(expectedAllowance, start.assistance?.undoRemaining)
            assertEquals(expectedAllowance, start.assistance?.hintRemaining)
            val owner = LocalDataWriterRegistry.forDatabase(database).snapshot()
                .filterIsInstance<CompetitionMahjongMatchPlayViewModel>().single()
            compose.waitUntil(15_000) {
                owner.state.value.let { it.series.matchId == start.config.matchId && !it.busy && it.canOperate }
            }
            val table = checkNotNull(owner.state.value.table)
            val tile = checkNotNull(table.availableActions.first { it.kind == CompetitionMahjongActionKind.DISCARD }.tile)
            val tileIndex = checkNotNull(table.seats[table.localSeat].visibleHand).indexOf(tile)
            assertTrue(tileIndex >= 0)
            compose.onNodeWithTag("competition_mahjong_hand_tile_$tileIndex")
                .performScrollTo().performClick().assertIsSelected()
            assertArrayEquals(start.engineRecord, activeMatch()?.engineRecord)
            compose.onNodeWithTag("competition_mahjong_confirm_discard").assertIsDisplayed().performClick()
            try {
                compose.waitUntil(15_000) {
                    activeMatch()?.let { it.config == start.config && !it.engineRecord.contentEquals(start.engineRecord) } == true
                }
            } catch (failure: ComposeTimeoutException) {
                capture("growth-discard-failed-$level")
                throw AssertionError("Difficulty $level did not save a discard. UI error: ${owner.state.value.error}", failure)
            }
        }
        val master = checkNotNull(activeMatch())
        assertEquals(0, master.assistance?.undoRemaining)
        assertEquals(0, master.assistance?.hintRemaining)
        capture("growth-master-table")
        compose.onNodeWithText("返回").assertIsDisplayed().performClick()
        waitForTag("competition_formal_summary")
        clickReady("competition_formal_play")
        waitForTag("competition_mahjong_table")
        val reopened = checkNotNull(activeMatch())
        assertEquals(master.config.matchId, reopened.config.matchId)
        assertEquals(3, reopened.config.botLevel)
    }

    @Test fun legacyArchiveCanBeCancelledThenConfirmedWithoutDeletingOldMatch() {
        val config = CompetitionMahjongCompetitionConfig(UUID.randomUUID().toString(), 321, botLevel = 0)
        val checkpoint = NativeCompetitionMahjongSession(config.seed, 0, 0, 0).use {
            CompetitionMahjongMatchCheckpoint(config, CompetitionMahjongMatchLedger.empty(), 0, it.serialize())
        }
        val bytes = CompetitionMahjongMatchCheckpointCodec.encode(checkpoint)
        runBlocking {
            database.competitionMahjongMatchDao().upsert(CompetitionMahjongMatchArchive(0, config.matchId, 1, bytes).toEntity())
        }
        enterModes()
        clickReady("competition_formal_entry")
        waitForTag("competition_formal_legacy_archive")
        capture("legacy-archive-offer", useSystemScreenshot = true)
        compose.onNodeWithText("取消").performClick()
        waitForTag(COMPETITION_MAHJONG_MODES_TAG)
        assertTrue(runBlocking { database.withTransaction { database.competitionMahjongFormalRoomDao().listViewerIds() } }.isEmpty())

        clickReady("competition_formal_entry")
        waitForTag("competition_formal_legacy_archive")
        compose.onNodeWithText("保留旧档").performClick()
        waitForTag("competition_formal_summary")
        compose.onNodeWithTag("competition_formal_play").assertIsNotEnabled()
        capture("legacy-archive-confirmed")
        assertNull(activeMatch())
        assertArrayEquals(bytes, runBlocking { database.competitionMahjongMatchDao().find(2) }!!.checkpoint)
    }

    @Test fun completedSeriesHistoryCanBeViewedFavoritedAndDeletedThroughProductionNavigation() {
        val matchId = runBlocking { createCompletedSeries() }
        enterModes()
        clickReady("competition_formal_entry")
        waitForTag("competition_formal_summary")
        clickReady("competition_formal_history")
        waitForTag("competition_mahjong_history_$matchId")
        compose.onNodeWithText("查看").performScrollTo().performClick()
        waitForTag("competition_mahjong_history_detail")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("这份成绩单没有可用的逐盘回放。").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("competition_mahjong_history_replay_15").assertDoesNotExist()
        compose.onNodeWithTag("competition_mahjong_history_hand_15").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("玩家1 0分", substring = true) and
            hasAnyAncestor(hasTestTag("competition_mahjong_history_hand_15"))).assertIsDisplayed()
        capture("formal-history-last-hand")
        compose.onNodeWithText("收藏").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("取消收藏") and isEnabled()).fetchSemanticsNodes().size == 1 }
        capture("formal-history-favorite")
        compose.onNodeWithText("删除").performScrollTo().performClick()
        waitForTag("competition_mahjong_history_confirm_delete")
        compose.onNodeWithText("取消").performClick()
        waitForTag("competition_mahjong_history_detail")
        compose.onNodeWithText("删除").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_history_confirm_delete").performClick()
        waitForTag("competition_mahjong_history_empty")
        assertNotNull(activeMatch())
        compose.onNodeWithText("返回").performScrollTo().performClick()
        clickReady("competition_formal_statistics")
        waitForTag("competition_mahjong_statistics_series_$matchId")
        compose.onNodeWithTag("competition_mahjong_statistics_series_$matchId").performScrollTo().assertIsDisplayed()
        capture("formal-statistics-after-history-delete")
    }

    @Test fun completedFormalSeriesReplaysSelectedHandInReadOnlySeatView() {
        val matchId = runBlocking { createCompletedSeries(CompetitionMahjongBotStrategy.POSITION_SEEDED_WMO_KONGS) }
        val before = runBlocking { storedFormalSeriesBytes() }
        enterModes()
        clickReady("competition_formal_entry")
        waitForTag("competition_formal_summary")
        clickReady("competition_formal_history")
        waitForTag("competition_mahjong_history_$matchId")
        compose.onNodeWithText("查看").performScrollTo().performClick()
        waitForTag("competition_mahjong_history_replay_15")
        clickReady("competition_mahjong_history_replay_15")
        val step = compose.onNodeWithTag("competition_formal_replay_step")
        val play = compose.onNodeWithTag("competition_formal_replay_play")
        waitForTag("competition_formal_replay_step")
        step.assertTextContains("第 0 /", substring = true)
        compose.onNodeWithText("第16盘 · 本席复盘").assertExists()
        capture("formal-replay-opening", replayVisual = true)
        clickReady("competition_formal_replay_next")
        step.assertTextContains("第 1 /", substring = true)
        clickReady("competition_formal_replay_previous")
        step.assertTextContains("第 0 /", substring = true)
        compose.onNodeWithTag("competition_formal_replay_speed_4000").performScrollTo().performClick().assertIsSelected()
        play.performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("competition_formal_replay_step") and
                !hasText("第 0 /", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        clickReady("competition_formal_replay_end")
        play.performScrollTo().assertIsNotEnabled().assertTextEquals("播放")
        waitForTag("competition_mahjong_result")
        compose.onNodeWithTag("competition_mahjong_result").performScrollTo().assertIsDisplayed()
        capture("formal-replay-terminal", replayVisual = true)
        val end = step.fetchSemanticsNode().config[SemanticsProperties.Text]
        val tag = "competition_mahjong_challenge_"
        clickReady("competition_mahjong_fan_training_58")
        waitForTag(tag + "search")
        compose.onNodeWithTag(tag + "search").assertTextContains("#58 和绝张")
        compose.onNodeWithTag(tag + "filtered_random").assertIsNotEnabled()
        compose.onNodeWithText("关闭").performClick()
        assertEquals(end, step.fetchSemanticsNode().config[SemanticsProperties.Text])
        clickReady("competition_mahjong_fan_training_81")
        waitForTag(tag + "search")
        compose.onNodeWithTag(tag + "search").assertTextContains("#81 花牌")
        compose.onNodeWithTag(tag + "filtered_progress").assertTextContains("0/2", substring = true)
        capture("fan-filter", useSystemScreenshot = true, replayVisual = true)
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(tag + "filtered_random") and isEnabled()).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithTag(tag + "filtered_random").assertIsDisplayed().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(tag + "mode") and hasText("随机挑战", substring = true))
                .fetchSemanticsNodes().size == 1
        }
        clickReady(tag + "choice_b")
        waitForTag(tag + "completed")
        compose.onNodeWithTag(tag + "source").performScrollTo().assertTextContains("#81 花牌", substring = true)
        capture("fan-training", useSystemScreenshot = true, replayVisual = true)
        clickReady(tag + "back")
        waitForTag("competition_formal_replay_step")
        assertEquals(end, step.fetchSemanticsNode().config[SemanticsProperties.Text])
        compose.onNodeWithTag("competition_mahjong_fan_training_81").performScrollTo().assertIsDisplayed()
        capture("fan-return", replayVisual = true)
        clickReady("competition_formal_replay_back")
        waitForTag("competition_mahjong_history_detail")
        assertArrayEquals(before, runBlocking { storedFormalSeriesBytes() })
    }

    @Test fun savedFormalSettlementOpensFanTrainingAndKeepsItsNextHand() {
        runBlocking {
            createCompletedSeries(CompetitionMahjongBotStrategy.POSITION_SEEDED_WMO_KONGS, stopAtFlowerWin = true)
        }
        val before = runBlocking { storedFormalSeriesBytes() }
        val hand = checkNotNull(activeMatch()).activeHandIndex
        enterModes()
        clickReady("competition_formal_entry")
        clickReady("competition_formal_play")
        waitForTag("competition_mahjong_result")
        val flower = "competition_mahjong_fan_training_81"
        compose.onNodeWithTag(flower).performScrollTo().assertIsDisplayed()
        capture("settlement", replayVisual = true)
        clickReady(flower)
        waitForTag("competition_mahjong_challenge_search")
        compose.onNodeWithTag("competition_mahjong_challenge_search").assertTextContains("#81 花牌")
        capture("settlement-filter", useSystemScreenshot = true, replayVisual = true)
        compose.onNodeWithText("关闭").performClick()
        waitForTag(flower)
        assertArrayEquals(before, runBlocking { storedFormalSeriesBytes() })
        clickReady("competition_mahjong_match_next")
        compose.waitUntil(20_000) { activeMatch()?.activeHandIndex == hand + 1 }
    }

    private suspend fun storedFormalSeriesBytes(): ByteArray = database.withTransaction {
        checkNotNull(CompetitionMahjongFormalRoomStorage.readMctxInTransaction(
            database, database.competitionMahjongFormalRoomDao(), 0))
    }

    private suspend fun createCompletedSeries(
        strategy: CompetitionMahjongBotStrategy = CompetitionMahjongBotStrategy.LEGACY_BATCH,
        stopAtFlowerWin: Boolean = false,
    ): String {
        val learning = RoomCompetitionMahjongLearningProofStore(database, database.competitionMahjongLearningProofDao())
        for (chapter in CompetitionMahjongLearningProofCatalog.chapterIds) {
            learning.confirm(CompetitionMahjongLearningProofRequest(UUID.randomUUID().toString(), chapter,
                CompetitionMahjongLearningProofCatalog.cardIds(chapter), 1))
        }
        val config = CompetitionMahjongCompetitionConfig(UUID.randomUUID().toString(), 20261009, botLevel = 0,
            botStrategy = strategy)
        val host = CompetitionMahjongFormalHost(database, 0)
        val session = (host.open() as CompetitionMahjongFormalHost.Entry.Ready).session
        val usage = session.policy.freshUsage(config.botLevel)
        val store = object : CompetitionMahjongMatchStore {
            override suspend fun load(viewerPlayerId: Int) = session.match.load(viewerPlayerId)
            override suspend fun save(checkpoint: CompetitionMahjongMatchCheckpoint) =
                session.match.save(checkpoint.withAssistance(usage))
        }
        val controller = CompetitionMahjongMatchController(config, store)
        try {
            assertTrue(controller.open())
            for (index in 0 until 16) {
                finishCompetitionMahjongTestHand(controller, index)
                if (stopAtFlowerWin && index < 15 &&
                    controller.state.value.table?.winningFan?.entries?.any { it.id == 81 } == true) return config.matchId
                if (index < 15) assertTrue(controller.nextHand(index))
            }
            check(!stopAtFlowerWin) { "Expected a flower win before the last hand" }
            assertEquals(config.matchId, session.history.load(0).entries.single().matchId)
            return config.matchId
        } finally {
            controller.close()
            host.close()
        }
    }

    @Test fun allTwentyNineStepsCommitFourChaptersBeforeCompletionCallback() {
        enterModes(); enterLearning()
        val chapters = CompetitionMahjongLearningLibrary.chapters
        assertEquals(29, chapters.sumOf { it.cards.size })
        chapters.forEachIndexed { index, chapter ->
            chapter.cards.forEach(::solveAndAdvance)
            compose.waitUntil(15_000) { progress()?.completedChapterCount == index + 1 }
            assertEquals(index == chapters.lastIndex, progress()?.isCompleted)
        }
        compose.onNodeWithTag("competition_mahjong_learning_complete").assertIsEnabled()
        compose.waitUntil(5_000) {
            val chip = compose.onNodeWithTag("competition_mahjong_learning_chapter_3").getUnclippedBoundsInRoot()
            val row = compose.onNodeWithTag("competition_mahjong_learning_chapters").getUnclippedBoundsInRoot()
            chip.left >= row.left && chip.right <= row.right
        }
        capture("committed")
        compose.onNodeWithTag("competition_mahjong_learning_complete").performClick()
        compose.onNodeWithTag(COMPETITION_MAHJONG_MODES_TAG).assertExists()
        val saved = checkNotNull(progress())
        assertTrue(saved.isCompleted)
        enterLearning()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("competition_mahjong_learning_complete")).fetchSemanticsNodes().isNotEmpty()
        }
        assertArrayEquals(CompetitionMahjongLearningProofCodec.encode(saved),CompetitionMahjongLearningProofCodec.encode(checkNotNull(progress())))
        assertOtherGamesUntouched()
    }

    @Test fun sqlSaveFailureWithholdsCompletionAndRetryCommitsOnlyPassedChapter() {
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER reject_mahjong_lesson BEFORE INSERT ON competition_mahjong_learning_proof " +
                "BEGIN SELECT RAISE(ABORT, 'injected lesson save failure'); END",
        )
        enterModes(); enterLearning()
        CompetitionMahjongLearningLibrary.chapters.first().cards.forEach(::solveAndAdvance)
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("competition_mahjong_learning_retry")).fetchSemanticsNodes().isNotEmpty()
        }
        assertNull(progress())
        compose.onNodeWithTag("competition_mahjong_learning_complete").assertDoesNotExist()
        // Include the recovery action in the evidence, not only its error message.
        compose.onNodeWithTag("competition_mahjong_learning_retry").performScrollTo().assertIsDisplayed()
        capture("save-failed")
        database.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_mahjong_lesson")
        compose.onNodeWithTag("competition_mahjong_learning_retry").performScrollTo().performClick()
        compose.waitUntil(15_000) { progress()?.completedChapterCount == 1 }
        assertFalse(checkNotNull(progress()).isCompleted)
        assertOtherGamesUntouched()
    }

    @Test fun oldSharedCompletedRowKeepsHistoryButStartsTheDedicatedCourseAtZero() = runBlocking {
        val legacy = TutorialProgressEntity(GameType.STANDARD_MAHJONG.code,1,4,true,7L)
        database.tutorialProgressDao().upsert(legacy)
        enterModes(); enterLearning()
        waitForCard(CompetitionMahjongLearningLibrary.chapters.first().cards.first())
        compose.onNodeWithTag("competition_mahjong_learning_complete").assertDoesNotExist()
        assertNull(progress())
        assertEquals(legacy,database.tutorialProgressDao().find(GameType.STANDARD_MAHJONG.code))
        capture("legacy-does-not-unlock")
        assertOtherGamesUntouched()
    }

    @Test fun dedicatedConfirmedProofReopensFinalChapterWithoutChangingReceipts() = runBlocking {
        // QA precondition only; actual29-card interaction is exercised by the full-course test.
        val store = RoomCompetitionMahjongLearningProofStore(database,database.competitionMahjongLearningProofDao())
        CompetitionMahjongLearningProofCatalog.chapterIds.forEachIndexed { index,chapter ->
            store.confirm(CompetitionMahjongLearningProofRequest(UUID.randomUUID().toString(),chapter,
                CompetitionMahjongLearningProofCatalog.cardIds(chapter),100L+index))
        }
        val saved = CompetitionMahjongLearningProofCodec.encode(checkNotNull(progress()))
        enterModes(); enterLearning()
        waitForCard(CompetitionMahjongLearningLibrary.chapters.last().cards.first())
        compose.onNodeWithTag("competition_mahjong_learning_complete").assertIsEnabled()
        capture("completed-reopen")
        compose.onNodeWithTag("competition_mahjong_learning_complete").performClick()
        compose.onNodeWithTag(COMPETITION_MAHJONG_MODES_TAG).assertExists()
        assertArrayEquals(saved,CompetitionMahjongLearningProofCodec.encode(checkNotNull(progress())))
        assertOtherGamesUntouched()
    }
    private fun enterModes() {
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(COMPETITION_MAHJONG_MODES_TAG).assertExists()
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(15_000) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size == 1 }
    }

    private fun activeMatch() = runBlocking {
        database.withTransaction {
            val bytes = CompetitionMahjongFormalRoomStorage.readMctxInTransaction(
                database, database.competitionMahjongFormalRoomDao(), 0,
            )
            bytes?.let { CompetitionMahjongFormalSnapshotCodec.decode(it, 0)?.active }
        }
    }

    private fun enterLearning() {
        compose.onNodeWithTag(COMPETITION_MAHJONG_LEARNING_ENTRY_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_learning").assertExists()
    }

    private fun waitForCard(card: MahjongLessonCard) {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag(cardTag) and hasText(card.title)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun solveAndAdvance(card: MahjongLessonCard) {
        waitForCard(card)
        when (val task = card.task) {
            MahjongLessonTask.Reading -> clickReady("competition_mahjong_learning_read")
            is MahjongLessonTask.Choice -> {
                val tag = "competition_mahjong_learning_option_${task.correctIndex}"
                clickReady(tag)
                compose.waitUntil(10_000) {
                    compose.onAllNodes(hasTestTag(tag) and isSelected()).fetchSemanticsNodes().isNotEmpty()
                }
                clickReady("competition_mahjong_learning_submit")
            }
            is MahjongLessonTask.Tiles -> {
                // A tile's nearest scroller is horizontal; expose its row vertically first.
                compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange) and
                    hasAnyDescendant(hasTestTag("competition_mahjong_learning_tile_0")))
                    .performScrollTo()
                task.acceptedSelections.first().forEach { index ->
                    val tag = "competition_mahjong_learning_tile_$index"
                    clickReady(tag)
                    compose.waitUntil(10_000) {
                        compose.onAllNodes(hasTestTag(tag) and isSelected()).fetchSemanticsNodes().isNotEmpty()
                    }
                }
                clickReady("competition_mahjong_learning_submit")
            }
        }
        compose.waitUntil(10_000) {
            val nodes = compose.onAllNodes(hasTestTag(nextTag)).fetchSemanticsNodes()
            nodes.size == 1 && !nodes.single().config.contains(SemanticsProperties.Disabled)
        }
        compose.onNodeWithTag(nextTag).performScrollTo().performClick()
    }

    private fun clickReady(tag: String) {
        // IO-backed actions can publish a selection/card before their finally block enables input.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithTag(tag).performScrollTo().assertIsEnabled().performClick()
    }

    private fun progress(): CompetitionMahjongLearningProof? = runBlocking {
        database.competitionMahjongLearningProofDao().readBoundedPayload(8,4096)?.let(CompetitionMahjongLearningProofCodec::decode)
    }
    private fun assertOtherGamesUntouched() = runBlocking {
        GameType.entries.filter { it != GameType.STANDARD_MAHJONG }.forEach {
            assertNull(database.tutorialProgressDao().find(it.code))
        }
        assertTrue(database.gameRecordDao().listAll().isEmpty())
        assertTrue(database.matchOutcomeDao().listAll().isEmpty())
    }

    private fun capture(name: String, useSystemScreenshot: Boolean = false, replayVisual: Boolean = false) {
        compose.waitForIdle()
        val token = InstrumentationRegistry.getArguments().getString("mocsVisualToken")
            ?.takeIf { it.matches(Regex("qa-[a-f0-9]{32}")) }
        val folder = if (replayVisual && token != null) "mocs-visual/$token" else "competition-navigation-qa/$runId"
        val directory = File(instrumentation.targetContext.getExternalFilesDir(null), folder)
        assertTrue(directory.isDirectory || directory.mkdirs())
        val bitmap = if (useSystemScreenshot) checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            else compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            assertTrue("Production Activity must render landscape", bitmap.width > bitmap.height)
            File(directory, "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { bitmap.recycle() }
    }
}
