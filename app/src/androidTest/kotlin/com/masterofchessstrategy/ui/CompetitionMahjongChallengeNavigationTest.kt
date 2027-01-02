package com.masterofchessstrategy.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.engine.CompetitionMahjongRoundActionKind
import com.masterofchessstrategy.games.competition_mahjong.challenge.CompetitionMahjongChallengeLibrary
import com.masterofchessstrategy.games.competition_mahjong.challenge.CompetitionMahjongPracticePosition
import com.masterofchessstrategy.games.competition_mahjong.challenge.RoomCompetitionMahjongChallengeProgress
import com.masterofchessstrategy.games.competition_mahjong.competitionMahjongTileName
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CompetitionMahjongChallengeNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()
    private val database get() = compose.activity.ownedDatabase
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val images by lazy {
        val token = InstrumentationRegistry.getArguments().getString("mocsVisualToken")
        val path = if (token == null) "competition-challenge-navigation-qa/${UUID.randomUUID()}" else {
            require(token.matches(Regex("qa-[a-f0-9]{32}")))
            "mocs-visual/$token"
        }
        File(context.getExternalFilesDir(null), path).apply { check(isDirectory || mkdirs()) }
    }

    @After fun cleanup() {
        val db = database
        val name = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        compose.activityRule.scenario.close()
        runBlocking { awaitLocalDataWriters(LocalDataWriterRegistry.forDatabase(db).snapshot()) {} }
        GoLocalDataCheckActivity.closeOwnedDatabase(name)
        assertTrue(context.deleteDatabase(name))
        assertTrue(legacy.listFiles()!!.isEmpty() && legacy.delete())
    }

    @Test fun landscapeKeyboardKeepsSearchResultsAccessible() {
        val hardware = context.resources.configuration.keyboard != android.content.res.Configuration.KEYBOARD_NOKEYS
        org.junit.Assume.assumeTrue("需要系统允许显示软键盘", !hardware ||
            android.provider.Settings.Secure.getInt(context.contentResolver, "show_ime_with_hard_keyboard", 0) == 1)
        val tag = "competition_mahjong_challenge_"
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor(tag + "title")
        compose.onNodeWithTag(tag + "catalog").performScrollTo().performClick()
        val field = compose.onNodeWithTag(tag + "search")
        val hide = tag + "hide_keyboard"
        val first = compose.onNodeWithTag(tag + "item_" + CompetitionMahjongChallengeLibrary.challenges.first().id)
        field.performClick()
        waitFor(hide)
        field.performTextInput("1")
        first.assertIsDisplayed().assertIsEnabled()
        // 仅题卡边缘露出时 assertIsDisplayed 也可通过，另核对完整题名。
        val title = "1. " + CompetitionMahjongChallengeLibrary.challenges.first().title
        val label = compose.onNodeWithText(title, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        assertEquals(label.size.height.toFloat(), label.boundsInRoot.height, 1f)
        capture("keyboard-open", system = true)
        field.performImeAction()
        waitFor(tag + "filtered_progress")
        field.assertIsNotFocused().assertTextContains("1")
        compose.onNodeWithTag(tag + "filtered_progress").assertTextContains("0/1", substring = true)
        capture("keyboard-search", system = true)
        field.performClick()
        waitFor(hide)
        field.performTextReplacement("＃８１　花牌")
        first.assertIsDisplayed().assertIsEnabled()
        capture("keyboard-fan", system = true)
        compose.onNodeWithTag(hide).performClick()
        waitFor(tag + "filtered_progress")
        compose.onNodeWithTag(tag + "filtered_progress").assertTextContains("0/2", substring = true)
        first.assertIsDisplayed().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(tag + "catalog_dialog").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag(tag + "title").assertIsDisplayed()
    }

    @Test fun fanSearchFiltersRandomAndRevealsReferencesAfterSolving() {
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val tag = "competition_mahjong_challenge_"
        val all = CompetitionMahjongChallengeLibrary.challenges
        fun openCatalog() = compose.onNodeWithTag(tag + "catalog").performScrollTo().performClick()
        fun search(text: String) {
            val field = compose.onNodeWithTag(tag + "search")
            field.performTextReplacement(text)
            field.performImeAction()
            waitFor(tag + "filtered_progress")
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor(tag + "title")
        openCatalog()
        val random = compose.onNodeWithTag(tag + "filtered_random")
        search("九莲宝灯")
        compose.onNodeWithTag(tag + "filtered_progress").assertTextContains("0/4", substring = true)
        compose.onNodeWithTag(tag + "item_" + all[77].id).assertIsNotEnabled()
        random.assertIsNotEnabled()
        capture("locked-fan", catalog = true)
        search("999")
        compose.onNodeWithText("没有匹配的题目").assertExists()
        random.assertIsNotEnabled()
        compose.onNodeWithTag(tag + "clear").performClick()
        compose.onNodeWithTag(tag + "item_" + all.first().id).assertIsSelected()
        capture("reset-grid", catalog = true)
        search("８１")
        compose.onNodeWithTag(tag + "item_" + all[80].id).assertIsNotEnabled()
        random.assertIsNotEnabled()
        search("＃８１ 九莲宝灯")
        compose.onNodeWithTag(tag + "filtered_progress").assertTextContains("0/0", substring = true)
        random.assertIsNotEnabled()
        search("＃８１　花牌")
        random.assertIsEnabled().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag(tag + "mode") and hasText("随机挑战", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(all.first().id, runBlocking { store.load().lastChallengeId })
        compose.onNodeWithTag(tag + "choice_b").performScrollTo().performClick()
        waitFor(tag + "completed")
        compose.onNodeWithTag(tag + "source").performScrollTo().assertTextContains("#81 花牌", substring = true)
        capture("fan-review")
        openCatalog()
        compose.onNodeWithTag(tag + "filtered_progress").assertTextContains("1/2", substring = true)
        search("2")
        compose.onNodeWithTag(tag + "item_" + all[1].id).performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag(tag + "title") and hasText(all[1].title)).fetchSemanticsNodes().isNotEmpty()
        }
        val selected = runBlocking { store.load() }
        assertEquals(all[1].id, selected.lastChallengeId)
        assertEquals("主题练习", selected.lastMode.label)
        assertEquals(setOf(all.first().id), selected.completedIds)
    }

    @Test fun wrongAnswerKeepsNextLockedAndFirstClearReachesProfile() {
        val store = RoomCompetitionMahjongChallengeProgress(database)
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_title")
        val rewards = compose.onNodeWithTag("competition_mahjong_challenge_rewards")
        rewards.performScrollTo().assertTextEquals("训练奖励 0 星 · 0 分")
        compose.onNodeWithTag("competition_mahjong_challenge_choice_a").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_challenge_next").assertDoesNotExist()
        assertTrue(runBlocking { store.load().completedIds.isEmpty() })
        capture("challenge-rejected")

        compose.onNodeWithTag("competition_mahjong_challenge_choice_b").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        rewards.performScrollTo().assertTextEquals("训练奖励 1 星 · 10 分")
        capture("challenge-reward")
        compose.onNodeWithTag("competition_mahjong_challenge_next").performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("competition_mahjong_challenge_title") and hasText("最后一张自摸"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.activityRule.scenario.recreate()
        waitFor("competition_mahjong_challenge_title")
        assertEquals("last-wall-self-draw", runBlocking { store.load().lastChallengeId })
        assertEquals(setOf("seven-plus-flowers"), runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })

        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor(COMPETITION_MAHJONG_MODES_TAG)
        compose.onNodeWithTag(COMPETITION_MAHJONG_MODES_BACK_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(HOME_PROFILE_TAG).performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("累计星级 1 · 累计积分 10").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("累计星级 1 · 累计积分 10").performScrollTo().assertIsDisplayed()
        capture("challenge-profile")
    }

    private fun waitFor(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun failedCatalogWriteRetriesTheSameQuestionInRoom() {
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val first = CompetitionMahjongChallengeLibrary.challenges.first()
        val next = CompetitionMahjongChallengeLibrary.challenges[1]
        val saved = runBlocking { store.complete(first.id) }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag("competition_challenge_entry")
        entry.performScrollTo().performClick()
        val titleTag = "competition_mahjong_challenge_title"
        val title = compose.onNodeWithTag(titleTag)
        waitFor(titleTag)
        title.assertTextEquals(first.title)
        val db = database.openHelper.writableDatabase
        db.execSQL("CREATE TRIGGER qa_reject_choice_insert BEFORE INSERT ON competition_mahjong_challenge_progress " +
            "BEGIN SELECT RAISE(ABORT, 'owned QA write'); END")
        db.execSQL("CREATE TRIGGER qa_reject_choice_update BEFORE UPDATE ON competition_mahjong_challenge_progress " +
            "BEGIN SELECT RAISE(ABORT, 'owned QA write'); END")
        val retryTag = "competition_mahjong_challenge_retry"
        try {
            compose.onNodeWithTag("competition_mahjong_challenge_catalog").performScrollTo().performClick()
            compose.onNodeWithTag("competition_mahjong_challenge_item_${next.id}").performScrollTo().performClick()
            waitFor(retryTag)
            title.performScrollTo().assertTextEquals(first.title)
            val retained = runBlocking { store.load() }
            assertEquals(saved.completedIds, retained.completedIds)
            assertEquals(saved.lastChallengeId, retained.lastChallengeId)
            assertEquals(saved.lastMode, retained.lastMode)
            capture("catalog-write-failed")
        } finally {
            db.execSQL("DROP TRIGGER qa_reject_choice_insert")
            db.execSQL("DROP TRIGGER qa_reject_choice_update")
        }
        compose.onNodeWithTag(retryTag).performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag(titleTag) and hasText(next.title)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(next.id, runBlocking { store.load().lastChallengeId })
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor(COMPETITION_MAHJONG_MODES_TAG)
        entry.performScrollTo().performClick()
        waitFor(titleTag)
        title.performScrollTo().assertTextEquals(next.title)
        capture("catalog-write-retried")
    }

    @Test fun nativeSevenPairsShowsOnlyTheLocalHandAndAwardsFirstClear() {
        assertEquals(14, CompetitionMahjongPracticePosition.verifySevenPairs().size)
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val puzzleId = CompetitionMahjongPracticePosition.PUZZLE_ID
        val prerequisites = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != puzzleId }.map { it.id }
        runBlocking {
            prerequisites.forEach { store.complete(it) }
            store.select(puzzleId)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithTag("competition_mahjong_challenge_hand").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithContentDescription("东", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithContentDescription("牌背", useUnmergedTree = true).assertCountEquals(0)
        capture("native-local-hand")
        compose.onNodeWithTag("competition_mahjong_challenge_choice_b").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_challenge_completed").assertDoesNotExist()
        assertEquals(prerequisites.toSet(), runBlocking { store.load().completedIds })
        capture("native-wrong-fan")
        compose.onNodeWithTag("competition_mahjong_challenge_choice_a").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("七对计 24 番", substring = true)
        assertEquals(prerequisites.toSet() + puzzleId, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("native-verified-fan")
    }

    @Test fun pungPriorityPassKeepsRoomProgressAndChowCompletesTheTraining() {
        val id = CompetitionMahjongPracticePosition.PUNG_PRIORITY_ID
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val preceding = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        runBlocking {
            preceding.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag("competition_challenge_entry")
        entry.performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithText("东家弃牌 2万").performScrollTo().assertIsDisplayed()
        val pass = compose.onNodeWithTag("competition_mahjong_challenge_choice_b").performScrollTo()
        pass.assertIsEnabled()
        capture("competition-mahjong-pung-choices")
        pass.performClick()
        val feedback = compose.onNodeWithTag("competition_mahjong_challenge_feedback")
        waitFor("competition_mahjong_challenge_feedback")
        feedback.performScrollTo().assertTextContains("西家碰二万并接手出牌", substring = true)
        assertEquals(preceding, runBlocking { store.load().completedIds })
        compose.onNodeWithTag("competition_mahjong_challenge_choice_a").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        feedback.performScrollTo().assertTextContains("由西家接手出牌", substring = true)
        val rewards = compose.onNodeWithTag("competition_mahjong_challenge_rewards")
        rewards.performScrollTo().assertTextEquals("训练奖励 37 星 · 2450 分")
        capture("competition-mahjong-pung-result")
        assertEquals(preceding + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor(COMPETITION_MAHJONG_MODES_TAG)
        entry.performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        rewards.performScrollTo().assertTextEquals("训练奖励 37 星 · 2450 分")
    }

    @Test fun winPriorityPassLetsWestPungThenLocalWinSettlesAndSavesOnce() {
        val id = CompetitionMahjongPracticePosition.WIN_PRIORITY_ID
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val preceding = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        val passed = CompetitionMahjongPracticePosition.winPriority(CompetitionMahjongRoundActionKind.PASS)
        val won = CompetitionMahjongPracticePosition.winPriority(CompetitionMahjongRoundActionKind.WIN)
        assertNull(passed.totalFan)
        assertEquals(won.hand, passed.hand)
        assertEquals(13, won.hand.size)
        val fan = checkNotNull(won.totalFan)
        assertEquals(listOf(-(8 + fan), 24 + fan, -8, -8), won.netScores)
        runBlocking {
            preceding.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag("competition_challenge_entry")
        entry.performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithText("东家弃牌 东").performScrollTo().assertIsDisplayed()
        capture("competition-mahjong-win-priority-opening")
        compose.onNodeWithTag("competition_mahjong_challenge_pass_discard").performScrollTo().performClick()
        val feedback = "西家碰东风并接手出牌"
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText(feedback, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(preceding, runBlocking { store.load().completedIds })
        capture("competition-mahjong-win-priority-pass")

        compose.onNodeWithTag("competition_mahjong_challenge_confirm_win").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("西家的碰牌没有成立", substring = true)
        compose.onNodeWithText("本盘总番 $fan").performScrollTo().assertIsDisplayed()
        val settlement = hasAnyAncestor(hasTestTag("competition_mahjong_challenge_settlement"))
        val seats = listOf("东 ${-(8 + fan)}", "南 +${24 + fan}", "西 -8", "北 -8")
        seats.forEach { seat ->
            compose.onNode(settlement and hasText(seat)).performScrollTo().assertIsDisplayed()
        }
        capture("competition-mahjong-win-priority-settlement")
        assertEquals(preceding + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        val rewards = compose.onNodeWithTag("competition_mahjong_challenge_rewards")
        rewards.performScrollTo().assertTextEquals("训练奖励 38 星 · 2530 分")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor(COMPETITION_MAHJONG_MODES_TAG)
        entry.performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        rewards.performScrollTo().assertTextEquals("训练奖励 38 星 · 2530 分")
    }

    @Test fun discardTrainingReplaysEveryChoiceAndSavesOnlyAfterConfirmedWin() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.DISCARD_PUZZLE_ID, wrong = 27, correct = 31, draw = "东",
        resultText = "七对计 24 番", rewardText = "14 星 · 610 分",
    )

    @Test fun closestWinningSeatOverridesAnEarlierClaimAndSavesOnlyTheLocalWin() {
        val id = CompetitionMahjongPracticePosition.CLOSEST_WIN_ID
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val preceding = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        val passed = CompetitionMahjongPracticePosition.closestWin(CompetitionMahjongRoundActionKind.PASS)
        val won = CompetitionMahjongPracticePosition.closestWin(CompetitionMahjongRoundActionKind.WIN)
        assertEquals(won.hand, passed.hand)
        assertEquals(13, won.hand.size)
        val passFan = checkNotNull(passed.totalFan)
        val winFan = checkNotNull(won.totalFan)
        assertEquals(listOf(-(8 + passFan), -8, 24 + passFan, -8), passed.netScores)
        assertEquals(listOf(-(8 + winFan), 24 + winFan, -8, -8), won.netScores)
        runBlocking {
            preceding.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        val entry = compose.onNodeWithTag("competition_challenge_entry")
        entry.performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithText("东家弃牌 东").performScrollTo().assertIsDisplayed()
        val settlement = hasAnyAncestor(hasTestTag("competition_mahjong_challenge_settlement"))
        val feedback = compose.onNodeWithTag("competition_mahjong_challenge_feedback")
        compose.onNodeWithTag("competition_mahjong_challenge_pass_discard").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_settlement")
        feedback.performScrollTo().assertTextContains("西家以七对点和", substring = true)
        compose.onNode(settlement and hasText("西 +${24 + passFan}")).performScrollTo().assertIsDisplayed()
        compose.onNode(settlement and hasText("南 -8")).performScrollTo().assertIsDisplayed()
        assertEquals(preceding, runBlocking { store.load().completedIds })
        capture("competition-mahjong-closest-win-passed")

        compose.onNodeWithTag("competition_mahjong_challenge_confirm_win").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        feedback.performScrollTo().assertTextContains("南家得分", substring = true)
        listOf("东 ${-(8 + winFan)}", "南 +${24 + winFan}", "西 -8", "北 -8").forEach { seat ->
            compose.onNode(settlement and hasText(seat)).performScrollTo().assertIsDisplayed()
        }
        capture("competition-mahjong-closest-win-settlement")
        assertEquals(preceding + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        val rewards = compose.onNodeWithTag("competition_mahjong_challenge_rewards")
        rewards.performScrollTo().assertTextEquals("训练奖励 39 星 · 2610 分")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor(COMPETITION_MAHJONG_MODES_TAG)
        entry.performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        rewards.performScrollTo().assertTextEquals("训练奖励 39 星 · 2610 分")
    }

    @Test fun orphansTrainingRequiresUniqueDiscardAndConfirmsNativeWin() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.ORPHANS_DISCARD_ID, wrong = 0, correct = 4, draw = "白",
        resultText = "十三幺计 88 番", rewardText = "18 星 · 930 分",
    )

    @Test fun wrongTileWhileReadyPaysTenPerOpponent() = verifyFalseWinReview(
        CompetitionMahjongPracticePosition.WRONG_TILE_ID, answer = "a", wrong = "b", points = 10, rewards = "22 星 · 1250 分",
    )

    @Test fun falseDeclarationBeforeTenpaiPaysTwentyPerOpponent() = verifyFalseWinReview(
        CompetitionMahjongPracticePosition.NOT_READY_ID, answer = "b", wrong = "a", points = 20, rewards = "23 星 · 1330 分",
    )

    @Test fun completeHandBelowEightFanPaysTenPerOpponent() = verifyFalseWinReview(
        CompetitionMahjongPracticePosition.BELOW_MINIMUM_ID, answer = "a", wrong = "c", points = 10, rewards = "32 星 · 2050 分",
        expectedExplanation = "门前清 2 番加单钓将 1 番，共 3 番",
    )

    private fun verifyFalseWinReview(
        id: String, answer: String, wrong: String, points: Int, rewards: String, expectedExplanation: String? = null,
    ) {
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val preceding = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        runBlocking {
            preceding.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithText("规则索引：竞赛规则第 3.11.6 节").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_choice_$wrong").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("先核对是否听牌", substring = true)
        assertEquals(preceding, runBlocking { store.load().completedIds })
        capture("false-win-rejected")

        compose.onNodeWithTag("competition_mahjong_challenge_choice_$answer").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 $rewards")
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("三家各得 $points 分", substring = true)
        expectedExplanation?.let {
            compose.onNodeWithTag("competition_mahjong_challenge_feedback").assertTextContains(it, substring = true)
        }
        assertEquals(preceding + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("false-win-explained")
    }

    @Test fun addedKongCanBePassedOrRobbedWithNativeSettlement() {
        val id = CompetitionMahjongPracticePosition.ROB_KONG_ID
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val preceding = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        runBlocking {
            preceding.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithText("南家加杠 中").performScrollTo().assertIsDisplayed()
        capture("robbing-window")

        compose.onNodeWithTag("competition_mahjong_challenge_pass_kong").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("南家完成加杠并补牌", substring = true)
        assertEquals(preceding, runBlocking { store.load().completedIds })
        capture("robbing-pass")

        compose.onNodeWithTag("competition_mahjong_challenge_confirm_win").performScrollTo()
            .assertTextEquals("抢杠和").performClick()
        waitFor("competition_mahjong_challenge_completed")
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("抢杠和计 8 番，和绝张不叠加", substring = true)
        val settlement = CompetitionMahjongPracticePosition.robKong(CompetitionMahjongRoundActionKind.WIN)
        val fan = checkNotNull(settlement.totalFan)
        assertEquals(listOf(-8, -8 - fan, 24 + fan, -8), settlement.netScores)
        compose.onNodeWithTag("competition_mahjong_challenge_settlement").performScrollTo()
        for (label in listOf("本盘总番 $fan", "东 -8", "南 ${-8 - fan}", "西 +${24 + fan}", "北 -8")) {
            compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("competition_mahjong_challenge_settlement")))
                .assertIsDisplayed()
        }
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 24 星 · 1410 分")
        assertEquals(preceding + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("robbing-settled")
    }

    @Test fun concealedPungsTrainingClaimsTheDiscardAndShowsAsymmetricPayment() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.FOUR_CONCEALED_CLAIM_ID, wrong = 0, correct = 31, draw = "东",
        resultText = "四暗刻计 64 番", rewardText = "21 星 · 1170 分", claim = true,
    )

    private fun verifyDiscardExercise(
        puzzleId: String, wrong: Int, correct: Int, draw: String, resultText: String, rewardText: String, claim: Boolean = false,
        expectedFlowers: List<Int> = emptyList(), evidencePrefix: String = "discard",
    ) {
        val hand = CompetitionMahjongPracticePosition.discardOpeningHand(puzzleId)
        assertEquals(14, hand.size)
        if (puzzleId == CompetitionMahjongPracticePosition.HIDDEN_SETS_DISCARD_ID) {
            assertEquals(4, hand.count { it == 1 })
        }
        val winningDiscards = hand.distinct().filter { CompetitionMahjongPracticePosition.playDiscard(it, puzzleId) != null }
        assertEquals(listOf(correct), winningDiscards)
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val prerequisites = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != puzzleId }.map { it.id }.toSet()
        runBlocking {
            prerequisites.forEach { store.complete(it) }
            store.select(puzzleId)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithTag("competition_mahjong_challenge_discard_$wrong").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("无法和牌", substring = true)
        assertEquals(prerequisites, runBlocking { store.load().completedIds })
        capture("$evidencePrefix-rejected")

        compose.onNodeWithTag("competition_mahjong_challenge_discard_$correct").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_confirm_win")
        compose.onNodeWithText(if (claim) "南家弃牌 $draw" else "本次摸牌 $draw").performScrollTo().assertIsDisplayed()
        if (expectedFlowers.isNotEmpty()) {
            compose.onNodeWithTag("competition_mahjong_challenge_flowers").performScrollTo()
                .assertTextEquals("补花 春、夏")
        }
        compose.onNodeWithTag("competition_mahjong_challenge_confirm_win").assertTextEquals(if (claim) "点和" else "自摸")
        compose.onNodeWithTag("competition_mahjong_challenge_settlement").assertDoesNotExist()
        assertEquals(prerequisites, runBlocking { store.load().completedIds })
        capture("$evidencePrefix-next-draw")

        compose.onNodeWithTag("competition_mahjong_challenge_confirm_win").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains(resultText, substring = true)
        assertEquals(prerequisites + puzzleId, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 $rewardText")
        if (claim) {
            val result = checkNotNull(CompetitionMahjongPracticePosition.playDiscard(correct, puzzleId, settle = true))
            val fan = checkNotNull(result.totalFan)
            assertEquals(1, result.payerSeat)
            assertEquals(13, result.hand.size)
            assertTrue(fan >= 64)
            assertEquals(listOf(24 + fan, -8 - fan, -8, -8), result.netScores)
            compose.onNodeWithTag("competition_mahjong_challenge_settlement").performScrollTo()
            for (label in listOf("本盘总番 $fan", "东 +${24 + fan}", "南 ${-8 - fan}", "西 -8", "北 -8")) {
                compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("competition_mahjong_challenge_settlement")))
                    .assertIsDisplayed()
            }
        }
        if (expectedFlowers.isNotEmpty()) {
            val result = checkNotNull(CompetitionMahjongPracticePosition.playDiscard(correct, puzzleId, settle = true))
            assertEquals(expectedFlowers, result.flowers)
            assertNull(result.payerSeat)
            val qualifying = checkNotNull(result.qualifyingFan)
            val fan = checkNotNull(result.totalFan)
            assertEquals(qualifying + 2, fan)
            val each = 8 + fan
            assertEquals(listOf(3 * each, -each, -each, -each), result.netScores)
            val settlement = compose.onNodeWithTag("competition_mahjong_challenge_settlement")
            settlement.performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("计入起和 $qualifying 番 · 花牌 2 分").assertExists()
            for (label in listOf("本盘总番 $fan", "东 +${3 * each}", "南 -$each", "西 -$each", "北 -$each")) {
                compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("competition_mahjong_challenge_settlement"))).assertExists()
            }
            InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                putInt("flower_training_qualifying", qualifying)
                putInt("flower_training_total", fan)
                putInt("flower_training_each_pays", each)
            })
        }
        if (!claim && expectedFlowers.isEmpty()) {
            val result = checkNotNull(CompetitionMahjongPracticePosition.playDiscard(correct, puzzleId, settle = true))
            val fan = checkNotNull(result.totalFan)
            assertNull(result.payerSeat)
            val each = 8 + fan
            assertEquals(listOf(3 * each, -each, -each, -each), result.netScores)
            val settlement = compose.onNodeWithTag("competition_mahjong_challenge_settlement")
            settlement.performScrollTo().assertIsDisplayed()
            for (label in listOf("本盘总番 $fan", "东 +${3 * each}", "南 -$each", "西 -$each", "北 -$each")) {
                compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("competition_mahjong_challenge_settlement")))
                    .assertExists()
            }
        }
        // 无需再次滚动题面即可对照最终手牌和结算。
        val finalHand = compose.onNodeWithTag("competition_mahjong_challenge_hand").assertIsDisplayed().fetchSemanticsNode()
        assertEquals(finalHand.size.height.toFloat(), finalHand.boundsInRoot.height, 1f)
        assertEquals(finalHand.size.width.toFloat(), finalHand.boundsInRoot.width, 1f)
        capture("$evidencePrefix-win")
    }

    @Test fun pureStraightTrainingConfirmsItsNativeFan() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.PURE_STRAIGHT_DISCARD_ID, wrong = 0, correct = 32, draw = "5筒",
        resultText = "清龙计 16 番", rewardText = "19 星 · 1010 分",
    )

    @Test fun mixedTripleChowTrainingConfirmsItsNativeFan() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.MIXED_TRIPLE_CHOW_DISCARD_ID, wrong = 0, correct = 31, draw = "东",
        resultText = "三色三同顺计 8 番", rewardText = "20 星 · 1090 分",
    )

    @Test fun fullFlushTrainingExcludesNoHonorsAndOneVoidedSuit() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.FULL_FLUSH_DISCARD_ID, wrong = 0, correct = 31, draw = "9万",
        resultText = "清一色计 24 番", rewardText = "33 星 · 2130 分",
    )

    @Test fun mixedStraightTrainingSettlesTheThreeSuitStraight() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.MIXED_STRAIGHT_DISCARD_ID, wrong = 0, correct = 29, draw = "南",
        resultText = "花龙计 8 番", rewardText = "34 星 · 2210 分",
    )

    @Test fun reversibleTilesTrainingExcludesOneVoidedSuit() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.REVERSIBLE_DISCARD_ID, wrong = 33, correct = 0, draw = "9条",
        resultText = "缺一门不重复计", rewardText = "35 星 · 2290 分",
    )

    @Test fun allTypesTrainingReachesEightFanWithConcealedSelfDraw() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.ALL_TYPES_DISCARD_ID, wrong = 0, correct = 29, draw = "中",
        resultText = "五门齐 6 番，不求人 4 番", rewardText = "36 星 · 2370 分",
    )

    @Test fun shiftedPairsTrainingUsesSevenConsecutivePairs() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.SHIFTED_PAIRS_DISCARD_ID, wrong = 19, correct = 31, draw = "8筒",
        resultText = "连七对计 88 番", rewardText = "40 星 · 2690 分", evidencePrefix = "shifted-pairs",
    )

    @Test fun greaterHonorsTrainingCompletesAllSevenHonors() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.GREATER_HONORS_DISCARD_ID, wrong = 1, correct = 2, draw = "白",
        resultText = "七星不靠计 24 番", rewardText = "41 星 · 2770 分", evidencePrefix = "greater-honors",
    )

    @Test fun threeSuitDoubleDragonTrainingSettlesTwoTerminalSequencePairs() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.DOUBLE_DRAGON_DISCARD_ID, wrong = 9, correct = 31, draw = "5万",
        resultText = "三色双龙会计 16 番", rewardText = "42 星 · 2850 分", evidencePrefix = "double-dragon",
    )

    @Test fun allBigTrainingKeepsOnlyHighRanks() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.ALL_BIG_DISCARD_ID, wrong = 25, correct = 4, draw = "8筒",
        resultText = "全大计 24 番", rewardText = "43 星 · 2930 分", evidencePrefix = "all-big",
    )

    @Test fun allMiddleTrainingKeepsOnlyMiddleRanks() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.ALL_MIDDLE_DISCARD_ID, wrong = 4, correct = 9, draw = "5万",
        resultText = "全中计 24 番", rewardText = "44 星 · 3010 分", evidencePrefix = "all-middle",
    )

    @Test fun allSmallTrainingKeepsOnlyLowRanks() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.ALL_SMALL_DISCARD_ID, wrong = 10, correct = 24, draw = "2条",
        resultText = "全小计 24 番", rewardText = "45 星 · 3090 分", evidencePrefix = "all-small",
    )

    @Test fun allFivesTrainingKeepsFiveInEverySet() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.ALL_FIVES_DISCARD_ID, wrong = 13, correct = 0, draw = "5条",
        resultText = "全带五计 16 番", rewardText = "46 星 · 3170 分", evidencePrefix = "all-fives",
    )

    @Test fun upperFourTrainingKeepsSixThroughNine() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.UPPER_FOUR_DISCARD_ID, wrong = 24, correct = 9, draw = "7筒",
        resultText = "大于五计 12 番", rewardText = "47 星 · 3250 分", evidencePrefix = "upper-four",
    )

    @Test fun lowerFourTrainingKeepsOneThroughFour() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.LOWER_FOUR_DISCARD_ID, wrong = 2, correct = 26, draw = "3万",
        resultText = "小于五计 12 番", rewardText = "48 星 · 3330 分", evidencePrefix = "lower-four",
    )

    @Test fun littleDragonsKeepDragonPair() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.LITTLE_DRAGONS_DISCARD_ID, wrong = 33, correct = 26, draw = "白",
        resultText = "小三元计 64 番", rewardText = "49 星 · 3410 分", evidencePrefix = "little-dragons",
    )

    @Test fun bigDragonsKeepThreePungs() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.BIG_DRAGONS_DISCARD_ID, wrong = 13, correct = 0, draw = "5条",
        resultText = "大三元计 88 番", rewardText = "50 星 · 3490 分", evidencePrefix = "big-dragons",
    )

    @Test fun mixedShiftKeepsSteppedChows() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.MIXED_SHIFT_DISCARD_ID, wrong = 27, correct = 26, draw = "东",
        resultText = "三色三步高计 6 番", rewardText = "52 星 · 3650 分", evidencePrefix = "mixed-shift",
    )

    @Test fun pureShiftKeepsSteppedChows() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.PURE_SHIFT_DISCARD_ID, wrong = 25, correct = 27, draw = "8筒",
        resultText = "一色三步高计 16 番", rewardText = "53 星 · 3730 分", evidencePrefix = "pure-shift",
    )

    @Test fun fourShiftKeepsSteppedChows() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.FOUR_SHIFT_DISCARD_ID, wrong = 14, correct = 33, draw = "6条",
        resultText = "一色四步高计 32 番", rewardText = "54 星 · 3810 分", evidencePrefix = "four-shift",
    )

    @Test fun mixedPungsKeepConsecutiveRanks() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.MIXED_PUNGS_DISCARD_ID, wrong = 27, correct = 33, draw = "东",
        resultText = "三色三节高计 8 番", rewardText = "55 星 · 3890 分", evidencePrefix = "mixed-pungs",
    )

    @Test fun purePungsKeepConsecutiveRanks() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.PURE_PUNGS_DISCARD_ID, wrong = 24, correct = 27, draw = "7筒",
        resultText = "一色三节高计 24 番", rewardText = "56 星 · 3970 分", evidencePrefix = "pure-pungs",
    )

    @Test fun fourPungsKeepConsecutiveRanks() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.FOUR_PUNGS_DISCARD_ID, wrong = 14, correct = 31, draw = "6条",
        resultText = "一色四节高计 48 番", rewardText = "57 星 · 4050 分", evidencePrefix = "four-pungs",
    )

    @Test fun honorSetsSettleWithExclusions() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.HONOR_SETS_DISCARD_ID, wrong = 27, correct = 22, draw = "东",
        resultText = "字一色计 64 番", rewardText = "58 星 · 4130 分", evidencePrefix = "honor-sets",
    )

    @Test fun outsideSetsSettleWithExclusions() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.OUTSIDE_SETS_DISCARD_ID, wrong = 26, correct = 13, draw = "9筒",
        resultText = "混幺九计 32 番", rewardText = "59 星 · 4210 分", evidencePrefix = "outside-sets",
    )

    @Test fun evenSetsSettleWithExclusions() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.EVEN_SETS_DISCARD_ID, wrong = 14, correct = 27, draw = "6条",
        resultText = "全双刻计 24 番", rewardText = "60 星 · 4290 分", evidencePrefix = "even-sets",
    )

    @Test fun hiddenSetsSettleWithExclusions() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.HIDDEN_SETS_DISCARD_ID, wrong = 27, correct = 33, draw = "东",
        resultText = "三暗刻计 16 番，不另计双暗刻。四张二万分作一刻和一顺，四归一计 2 番", rewardText = "61 星 · 4370 分", evidencePrefix = "hidden-sets",
    )

    @Test fun twinTrainingChecksPattern() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.TWIN_DRAGON_DISCARD_ID, wrong = 13, correct = 27, draw = "5条",
        resultText = "一色双龙会计 64 番", rewardText = "62 星 · 4450 分", evidencePrefix = "twin-dragon",
    )

    @Test fun knittedTrainingChecksPattern() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.KNITTED_DRAGON_DISCARD_ID, wrong = 31, correct = 33, draw = "中",
        resultText = "组合龙计 12 番", rewardText = "63 星 · 4530 分", evidencePrefix = "knitted-dragon",
    )

    @Test fun doubleTrainingChecksPattern() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.DOUBLE_HIDDEN_DISCARD_ID, wrong = 27, correct = 26, draw = "东",
        resultText = "双暗刻计 2 番", rewardText = "64 星 · 4610 分", evidencePrefix = "double-hidden",
    )

    @Test fun matchingTrainingChecksPattern() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.MATCHING_CHOW_DISCARD_ID, wrong = 27, correct = 33, draw = "东",
        resultText = "一般高计 1 番", rewardText = "65 星 · 4690 分", evidencePrefix = "matching-chow",
    )

    @Test fun bigWindsExcludeLowerWindFans() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.BIG_WINDS_DISCARD_ID, wrong = 13, correct = 26, draw = "5条",
        resultText = "大四喜计 88 番", rewardText = "75 星 · 5490 分", evidencePrefix = "big-winds",
    )

    @Test fun greenWithDragonIncludesHalfFlush() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.GREEN_DISCARD_ID, wrong = 10, correct = 27, draw = "2条",
        resultText = "绿一色计 88 番", rewardText = "76 星 · 5570 分", evidencePrefix = "green",
    )

    @Test fun terminalsIncludeTwoDoublePungs() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.TERMINALS_DISCARD_ID, wrong = 18, correct = 31, draw = "1筒",
        resultText = "清幺九计 64 番", rewardText = "77 星 · 5650 分", evidencePrefix = "terminals",
    )

    @Test fun nineGatesDrawFive() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.GATES_FIVE_DISCARD_ID, wrong = 4, correct = 27, draw = "5万",
        resultText = "九莲宝灯计 88 番", rewardText = "78 星 · 5730 分", evidencePrefix = "gates-five",
    )

    @Test fun fourChowsAreNotTileHogs() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.FOUR_CHOWS_DISCARD_ID, wrong = 31, correct = 27, draw = "中",
        resultText = "一色四同顺计 48 番", rewardText = "79 星 · 5810 分", evidencePrefix = "four-chows",
    )

    @Test fun nineGatesDrawOne() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.GATES_ONE_DISCARD_ID, wrong = 0, correct = 31, draw = "1万",
        resultText = "九莲宝灯计 88 番", rewardText = "80 星 · 5890 分", evidencePrefix = "gates-one",
    )

    @Test fun sixHonorsDoNotMakeSeven() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.LESSER_HONORS_DISCARD_ID, wrong = 1, correct = 2, draw = "白",
        resultText = "全不靠计 12 番", rewardText = "81 星 · 5970 分", evidencePrefix = "lesser-honors",
    )

    @Test fun windPungsWithSuitedPair() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.THREE_WINDS_DISCARD_ID, wrong = 22, correct = 17, draw = "5筒",
        resultText = "三风刻计 12 番", rewardText = "82 星 · 6050 分", evidencePrefix = "three-winds",
    )

    @Test fun dragonPungsWithSuitedPair() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.TWO_DRAGONS_DISCARD_ID, wrong = 13, correct = 27, draw = "5条",
        resultText = "双箭刻计 6 番", rewardText = "83 星 · 6130 分", evidencePrefix = "two-dragons",
    )

    @Test fun littleWindsKeepWindPair() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.LITTLE_WINDS_DISCARD_ID, wrong = 30, correct = 17, draw = "北",
        resultText = "小四喜计 64 番", rewardText = "51 星 · 3570 分", evidencePrefix = "little-winds",
    )

    @Test fun triplePungTrainingExcludesDoublePungsUnderCurrentScoring() {
        val id = CompetitionMahjongPracticePosition.TRIPLE_PUNG_DISCARD_ID
        val win = checkNotNull(CompetitionMahjongPracticePosition.playDiscard(31, id, settle = true))
        assertEquals(37, win.totalFan)
        assertEquals(listOf(135, -45, -45, -45), win.netScores)
        verifyDiscardExercise(id, wrong = 4, correct = 31, draw = "南",
            resultText = "三同刻计 16 番", rewardText = "25 星 · 1490 分")
    }

    @Test fun flowerReplacementTrainingShowsTheTwoFlowersAndSettlement() = verifyDiscardExercise(
        CompetitionMahjongPracticePosition.FLOWER_REPLACEMENT_ID, wrong = 0, correct = 31, draw = "东",
        resultText = "不计入起和", rewardText = "26 星 · 1570 分", expectedFlowers = listOf(34, 35),
    )

    @Test fun chickenHandWinsWithOnlyEightFan() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.CHICKEN_ID, "chicken", "无番和计 8 番", "67 星 · 4850 分")

    @Test fun meldedHandCombinesAllTypesAndDragonPung() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.MELDED_ID, "melded", "全求人计 6 番，五门齐计 6 番", "68 星 · 4930 分")

    @Test fun edgeClaimRequiresSeven() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.EDGE_CLAIM_ID, "edge", "边张计 1 番", "69 星 · 5010 分", "77", "7万")

    @Test fun middleClaimRequiresEight() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.CLOSED_CLAIM_ID, "middle", "嵌张计 1 番", "70 星 · 5090 分", "78", "8万")

    @Test fun pairClaimRequiresEast() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.PAIR_CLAIM_ID, "pair", "单钓计 1 番", "71 星 · 5170 分", "79", "东")

    @Test fun multipleWaitExcludesEdge() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.MULTI_EDGE_ID, "multi-edge", "不计边张", "72 星 · 5250 分", "multi", "7万")

    @Test fun multipleWaitExcludesMiddle() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.MULTI_MIDDLE_ID, "multi-middle", "不计嵌张", "73 星 · 5330 分", "multi", "8万")

    @Test fun multipleWaitExcludesPair() =
        verifyOpenClaim(CompetitionMahjongPracticePosition.MULTI_PAIR_ID, "multi-pair", "不计单钓", "74 星 · 5410 分", "multi", "9万")

    private fun verifyOpenClaim(id: String, label: String, explanation: String, reward: String,
                                waitChoice: String? = null, offered: String = if (label == "chicken") "6筒" else "南") {
        val result = CompetitionMahjongPracticePosition.openClaim(id, CompetitionMahjongRoundActionKind.WIN)
        val fan = checkNotNull(result.totalFan)
        assertEquals(listOf(-8 - fan, 24 + fan, -8, -8), result.netScores)
        val before = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        val store = RoomCompetitionMahjongChallengeProgress(database)
        runBlocking {
            before.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        val offer = "东家弃牌 $offered"
        compose.onNodeWithText(offer, substring = true).performScrollTo().assertIsDisplayed()
        capture("$label-open")
        compose.onNodeWithTag("competition_mahjong_challenge_pass_discard").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("轮到南家摸牌", substring = true)
        assertEquals(before, runBlocking { store.load().completedIds })
        capture("$label-pass")
        if (waitChoice != null) {
            assertEquals(if (waitChoice == "multi") 15 else 14, fan)
            val wrong = when (label) {
                "multi-edge" -> "77"
                "multi-middle" -> "78"
                "multi-pair" -> "79"
                else -> "multi"
            }
            compose.onNodeWithTag("competition_mahjong_challenge_wait_$wrong").performScrollTo().performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("听法不对", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(before, runBlocking { store.load().completedIds })
            compose.onNodeWithTag("competition_mahjong_challenge_wait_$waitChoice").performScrollTo().performClick()
        } else compose.onNodeWithTag("competition_mahjong_challenge_confirm_win").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains(explanation, substring = true)
        compose.onNodeWithText("本盘总番 $fan").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 $reward")
        assertEquals(before + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        val next = compose.onNodeWithTag("competition_mahjong_challenge_next")
        if (waitChoice != null && label != "multi-pair") {
            val button = next.assertIsDisplayed().fetchSemanticsNode()
            assertEquals(button.size.height.toFloat(), button.boundsInRoot.height, 1f)
        }
        capture("$label-win")
        if (label == "multi-edge" || label == "multi-middle") {
            next.performClick()
            val title = if (label == "multi-edge") "七万与三张九万" else "七八万与一对九万"
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasTestTag("competition_mahjong_challenge_title") and hasText(title))
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test fun lastWallClaimShowsExhaustiveDrawOrNativeSettlementAndAwardsOnce() {
        val id = CompetitionMahjongPracticePosition.LAST_WALL_CLAIM_ID
        val before = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        val store = RoomCompetitionMahjongChallengeProgress(database)
        runBlocking {
            before.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithTag("competition_mahjong_challenge_flowers").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_pass_discard").performScrollTo().assertIsDisplayed()
        capture("last-wall-pending")

        compose.onNodeWithTag("competition_mahjong_challenge_pass_discard").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("competition_mahjong_challenge_feedback") and
                hasText("本盘流局，四家均为 0 分", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("本盘流局，四家均为 0 分", substring = true)
        assertEquals(before, runBlocking { store.load().completedIds })
        capture("last-wall-pass")

        compose.onNodeWithTag("competition_mahjong_challenge_confirm_win").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        val result = CompetitionMahjongPracticePosition.lastWallClaim(CompetitionMahjongRoundActionKind.WIN)
        val fan = checkNotNull(result.totalFan)
        assertEquals(checkNotNull(result.qualifyingFan) + 2, fan)
        assertEquals(listOf(24 + fan, -8, -8, -8 - fan), result.netScores)
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putInt("last_wall_total_fan", fan)
            putInt("last_wall_qualifying_fan", checkNotNull(result.qualifyingFan))
        })
        compose.onNodeWithTag("competition_mahjong_challenge_settlement").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("本盘总番 $fan").assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("海底捞月计 8 番", substring = true)
        assertEquals(before + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 27 星 · 1650 分")
        capture("last-wall-settlement")
    }

    @Test fun finalDrawSelfWinSettlesAllThreeOpponentsAndDiscardDrawsTheRound() {
        val id = CompetitionMahjongPracticePosition.LAST_WALL_SELF_DRAW_ID
        val before = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        val store = RoomCompetitionMahjongChallengeProgress(database)
        runBlocking {
            before.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithText("本次摸牌 东").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_flowers").performScrollTo().assertIsDisplayed()
        capture("last-wall-self-draw-ready")

        compose.onNodeWithTag("competition_mahjong_challenge_discard_final_draw").performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("competition_mahjong_challenge_feedback") and
                hasText("打出东风后三家均过，本盘流局", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(before, runBlocking { store.load().completedIds })
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo().assertIsDisplayed()
        capture("last-wall-self-draw-discard")

        val win = compose.onNodeWithTag("competition_mahjong_challenge_confirm_win")
        win.performScrollTo().assertTextEquals("自摸").performClick()
        waitFor("competition_mahjong_challenge_completed")
        val result = CompetitionMahjongPracticePosition.lastWallSelfDraw(CompetitionMahjongRoundActionKind.WIN)
        val fan = checkNotNull(result.totalFan)
        val payment = 8 + fan
        assertNull(result.payerSeat)
        assertEquals(checkNotNull(result.qualifyingFan) + 2, fan)
        assertEquals(listOf(-payment, -payment, -payment, 3 * payment), result.netScores)
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putInt("last_wall_self_draw_total_fan", fan)
            putInt("last_wall_self_draw_qualifying_fan", checkNotNull(result.qualifyingFan))
        })
        compose.onNodeWithTag("competition_mahjong_challenge_settlement").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("本盘总番 $fan").assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("妙手回春计 8 番", substring = true)
        assertEquals(before + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 28 星 · 1730 分")
        capture("last-wall-self-draw-settlement")
    }

    @Test fun concealedKongDrawProducesReplacementWinAndAwardsOnlyOnSettlement() {
        verifyKongReplacement(CompetitionMahjongPracticePosition.CONCEALED_KONG_DRAW_ID, exposed = false)
    }

    @Test fun exposedKongUsesTheDiscardAndAwardsOnlyOnSelfDraw() {
        verifyKongReplacement(CompetitionMahjongPracticePosition.EXPOSED_KONG_DRAW_ID, exposed = true)
    }

    @Test fun addedKongWaitsForAllThreeResponsesBeforeDrawingTheReplacement() {
        val id = CompetitionMahjongPracticePosition.ADDED_KONG_DRAW_ID
        val prior = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        val store = RoomCompetitionMahjongChallengeProgress(database)
        runBlocking {
            prior.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        val declare = compose.onNodeWithTag("competition_mahjong_challenge_declare_kong")
        val win = compose.onNodeWithTag("competition_mahjong_challenge_confirm_win")
        val meld = compose.onNodeWithTag("competition_mahjong_challenge_kong_meld")
        declare.performScrollTo().assertTextEquals("加杠 2万").performClick()
        waitFor("competition_mahjong_challenge_kong_pending")
        compose.onNodeWithText("原碰 2万 · 来自东家").performScrollTo().assertIsDisplayed()
        win.assertDoesNotExist()
        meld.assertDoesNotExist()
        compose.onNodeWithText("本次摸牌 东").assertDoesNotExist()
        assertEquals(prior, runBlocking { store.load().completedIds })
        capture("added-kong-pending")

        declare.performScrollTo().assertTextEquals("查看三家回应").performClick()
        waitFor("competition_mahjong_challenge_kong_meld")
        meld.performScrollTo().assertTextEquals("已加杠 2万 · 原碰来自东家")
        compose.onNodeWithText("本次摸牌 东").performScrollTo().assertIsDisplayed()
        assertEquals(prior, runBlocking { store.load().completedIds })
        capture("added-kong-replacement")

        win.performScrollTo().assertTextEquals("自摸").performClick()
        waitFor("competition_mahjong_challenge_completed")
        val result = CompetitionMahjongPracticePosition.kongDraw(id, declare = true, settle = true)
        val fan = checkNotNull(result.totalFan)
        val payment = 8 + fan
        assertEquals(listOf(-payment, 3 * payment, -payment, -payment), result.netScores)
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putInt("added_kong_replacement_total_fan", fan)
        })
        compose.onNodeWithTag("competition_mahjong_challenge_settlement").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("本盘总番 $fan").assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 31 星 · 1970 分")
        assertEquals(prior + id, runBlocking { store.load().completedIds })
        capture("added-kong-settlement")
    }

    @Test fun doubleKongWaitsForBothDeclarationsBeforeWinning() {
        verifyKongReplacement(CompetitionMahjongPracticePosition.DOUBLE_KONG_ID, exposed = false)
    }

    @Test fun tripleKongRequiresThreeDeclarations() {
        verifyKongReplacement(CompetitionMahjongPracticePosition.TRIPLE_KONG_ID, exposed = false)
    }

    @Test fun fourKongsRequireFourDeclarations() {
        verifyKongReplacement(CompetitionMahjongPracticePosition.FOUR_KONG_ID, exposed = false)
    }

    @Test fun mixedTripleKongSwitchesFromClaimToConcealedKongs() {
        verifyKongReplacement(CompetitionMahjongPracticePosition.MIXED_TRIPLE_KONG_ID, exposed = true)
    }

    @Test fun mixedFourKongsKeepTheDiscardSourceThroughSettlement() {
        verifyKongReplacement(CompetitionMahjongPracticePosition.MIXED_FOUR_KONG_ID, exposed = true)
    }

    private fun verifyKongReplacement(id: String, exposed: Boolean) {
        val labels = when (id) {
            CompetitionMahjongPracticePosition.DOUBLE_KONG_ID -> listOf("2万", "5条")
            CompetitionMahjongPracticePosition.MIXED_TRIPLE_KONG_ID,
            CompetitionMahjongPracticePosition.TRIPLE_KONG_ID -> listOf("2万", "5条", "7筒")
            CompetitionMahjongPracticePosition.MIXED_FOUR_KONG_ID,
            CompetitionMahjongPracticePosition.FOUR_KONG_ID -> listOf("2万", "5条", "7筒", "7万")
            else -> listOf("2万")
        }
        val before = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }.toSet()
        // Fail at the native opening check instead of timing out waiting for an absent hand.
        val opening = CompetitionMahjongPracticePosition.kongDraw(id)
        assertEquals(if (exposed) 13 else 14, opening.hand.size)
        assertEquals(opening.hand.sorted(), opening.hand)
        val caption = if (exposed) "直明杠" else "暗杠"
        val evidence = when (labels.size) {
            4 -> if (exposed) "mixed-four" else "four-kong"
            3 -> if (exposed) "mixed-three" else "triple-kong"
            2 -> "double-kong"
            else -> if (exposed) "exposed-kong" else "concealed-kong"
        }
        val store = RoomCompetitionMahjongChallengeProgress(database)
        runBlocking {
            before.forEach { store.complete(it) }
            store.select(id)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        val confirm = compose.onNodeWithTag("competition_mahjong_challenge_confirm_win")
        confirm.assertDoesNotExist()
        val kong = compose.onNodeWithTag("competition_mahjong_challenge_declare_kong")
        kong.performScrollTo().assertTextEquals("$caption 2万")
        if (exposed) compose.onNodeWithText("东家弃牌 2万").performScrollTo().assertIsDisplayed()
        capture("$evidence-start")

        fun declared(count: Int): String {
            if (!exposed) return "已暗杠 " + labels.take(count).joinToString("、")
            val first = "已直明杠 2万 · 来自东家"
            return if (count == 1) first else first + " · 暗杠 " + labels.subList(1, count).joinToString("、")
        }
        kong.performClick()
        for (step in 1 until labels.size) {
            val message = declared(step) + " · 补牌 " + labels[step]
            compose.waitUntil(10_000) { compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
            confirm.assertDoesNotExist()
            assertEquals(before, runBlocking { store.load().completedIds })
            compose.onNodeWithText(message).performScrollTo().assertIsDisplayed()
            kong.performScrollTo().assertTextEquals("暗杠 ${labels[step]}")
            capture(if (step == 1) "$evidence-first" else "$evidence-$step")
            kong.performClick()
        }
        waitFor("competition_mahjong_challenge_kong_meld")
        compose.onNodeWithTag("competition_mahjong_challenge_kong_meld").performScrollTo()
            .assertTextEquals(declared(labels.size))
        compose.onNodeWithText("本次摸牌 东").performScrollTo().assertIsDisplayed()
        assertEquals(before, runBlocking { store.load().completedIds })
        capture("$evidence-replacement")

        confirm.performScrollTo().assertTextEquals("自摸").performClick()
        waitFor("competition_mahjong_challenge_completed")
        val result = CompetitionMahjongPracticePosition.kongDraw(id, declare = true, settle = true)
        val fan = checkNotNull(result.totalFan)
        val payment = 8 + fan
        val winner = if (exposed) 1 else 0
        assertEquals(List(4) { if (it == winner) 3 * payment else -payment }, result.netScores)
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putInt(if (exposed) "exposed_kong_replacement_total_fan" else "kong_replacement_total_fan", fan)
        })
        compose.onNodeWithTag("competition_mahjong_challenge_settlement").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("本盘总番 $fan").assertIsDisplayed()
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("杠上开花计 8 番", substring = true)
        assertEquals(before + id, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals(when (labels.size) {
                4 -> if (exposed) "训练奖励 87 星 · 6450 分" else "训练奖励 85 星 · 6290 分"
                3 -> if (exposed) "训练奖励 86 星 · 6370 分" else "训练奖励 84 星 · 6210 分"
                2 -> "训练奖励 66 星 · 4770 分"
                else -> if (exposed) "训练奖励 30 星 · 1890 分" else "训练奖励 29 星 · 1810 分"
            })
        capture("$evidence-settlement")
    }

    @Test fun nativeNineGatesTeachesWmoExclusionAndSavesOneReward() {
        val hand = CompetitionMahjongPracticePosition.verifyNineGates()
        assertEquals(listOf(0, 0, 0, 1, 2, 3, 4, 4, 5, 6, 7, 8, 8, 8), hand)
        val store = RoomCompetitionMahjongChallengeProgress(database)
        val puzzle = CompetitionMahjongPracticePosition.NINE_GATES_PUZZLE_ID
        val before = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != puzzle }.map { it.id }.toSet()
        runBlocking {
            before.forEach { store.complete(it) }
            store.select(puzzle)
        }
        compose.onNodeWithTag(HOME_COMPETITION_MAHJONG_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("competition_challenge_entry").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_hand")
        compose.onNodeWithTag("competition_mahjong_challenge_hand").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithContentDescription(competitionMahjongTileName(0), useUnmergedTree = true).assertCountEquals(3)
        compose.onAllNodesWithContentDescription("牌背", useUnmergedTree = true).assertCountEquals(0)
        capture("nine-gates-hand")

        compose.onNodeWithTag("competition_mahjong_challenge_choice_c").performScrollTo().performClick()
        compose.onNodeWithTag("competition_mahjong_challenge_completed").assertDoesNotExist()
        assertEquals(before, runBlocking { store.load().completedIds })

        compose.onNodeWithTag("competition_mahjong_challenge_choice_b").performScrollTo().performClick()
        waitFor("competition_mahjong_challenge_completed")
        compose.onNodeWithTag("competition_mahjong_challenge_feedback").performScrollTo()
            .assertTextContains("可以加计不求人 4 番", substring = true)
        compose.onNodeWithTag("competition_mahjong_challenge_rewards").performScrollTo()
            .assertTextEquals("训练奖励 15 星 · 690 分")
        assertEquals(before + puzzle, runBlocking { store.load().completedIds })
        assertTrue(runBlocking { database.matchOutcomeDao().listAll().isEmpty() })
        capture("nine-gates-scoring")
    }

    private fun capture(name: String, catalog: Boolean = false, system: Boolean = false) {
        compose.waitForIdle()
        val bitmap = if (system) {
            checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        } else {
            val node = if (catalog) compose.onNodeWithTag("competition_mahjong_challenge_catalog_dialog") else compose.onRoot()
            node.captureToImage().asAndroidBitmap()
        }
        File(images, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
