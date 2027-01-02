package com.masterofchessstrategy.games.tiger_goat

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.games.tiger_goat.endgame.RoomTigerGoatEndgameProgressRepository
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgamePuzzle
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import com.masterofchessstrategy.ui.HOME_LANZHOU_TRADITIONAL_TAG
import com.masterofchessstrategy.ui.TIGER_GOAT_LOCAL_TAG
import com.masterofchessstrategy.ui.TigerGoatNavigationCheckActivity
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TigerGoatIntermediateEndgamePlayInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<TigerGoatNavigationCheckActivity>()

    @Test fun officialChaptersUnlockNativeChainsAndGoatBlockades() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val databaseName = compose.activity.ownedDatabaseName
        val repository = RoomTigerGoatEndgameProgressRepository(database, null)
        val spec = TigerGoatEndgamePuzzle.FINAL_CAPTURE.open().use { it.spec }
        val third = compose.onNodeWithTag("tiger_goat_endgame_turning-double-capture")
        val fourth = compose.onNodeWithTag("tiger_goat_endgame_triple-capture-pivot")
        val fifth = compose.onNodeWithTag("tiger_goat_endgame_quadruple-capture-sweep")
        val completion = "tiger_goat_endgame_completed"
        fun begin(listEntry: SemanticsNodeInteraction) {
            listEntry.performScrollTo().assertIsEnabled().performClick()
            awaitTag("tiger_goat_board")
        }
        fun play(vararg points: Int) {
            for (point in points) {
                val board = compose.onNodeWithTag("tiger_goat_board")
                val bounds = board.fetchSemanticsNode().boundsInRoot
                val center = tigerGoatViewport(bounds.width, bounds.height, spec).centers[point]
                board.performTouchInput { click(Offset(center.x, center.y)) }
            }
        }
        fun capture(name: String) {
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            assertTrue(image.width > image.height)
            val directory = File(context.cacheDir, "tiger-goat-endgame-visual")
            check(directory.isDirectory || directory.mkdirs())
            File(directory, "$name.png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        try {
            runBlocking {
                repository.complete(TigerGoatEndgamePuzzle.FINAL_CAPTURE)
                repository.complete(TigerGoatEndgamePuzzle.CLOSE_ESCAPE)
            }
            compose.onNodeWithTag(HOME_LANZHOU_TRADITIONAL_TAG).performScrollTo().performClick()
            compose.onNodeWithTag(TIGER_GOAT_LOCAL_TAG).performScrollTo().performClick()
            compose.onNodeWithTag("tiger_goat_modes_endgame").performScrollTo().performClick()
            awaitTag("tiger_goat_endgame_triple-capture-pivot")
            compose.onNodeWithText("中等篇 · 已通关 0/11").performScrollTo().assertIsDisplayed()
            fourth.performScrollTo().assertIsNotEnabled()
            fifth.performScrollTo().assertIsNotEnabled()

            begin(third)
            play(6, 8, 18)
            awaitTag(completion)
            compose.onNodeWithText("返回关卡").performClick()
            begin(fourth)
            play(2, 12)
            compose.onNodeWithTag(completion).assertDoesNotExist()
            compose.onNodeWithTag("tiger_goat_endgame_end_chain").performScrollTo().performClick()
            awaitTag("tiger_goat_endgame_missed")
            assertEquals(3, runBlocking { repository.load() }.completed)
            compose.onNodeWithText("重新挑战").performScrollTo().performClick()
            awaitTag("tiger_goat_board")
            play(2, 12, 22, 20)
            awaitTag(completion)
            assertEquals(4, runBlocking { repository.load() }.completed)
            capture("tiger-endgame-medium-triple")

            compose.onNodeWithText("返回关卡").performClick()
            begin(fifth)
            play(23, 13, 3, 1)
            compose.onNodeWithTag(completion).assertDoesNotExist()
            play(11)
            awaitTag(completion)
            assertEquals(5, runBlocking { repository.load() }.completed)
            capture("tiger-endgame-medium-quadruple")
            compose.onNodeWithText("返回关卡").performClick()
            compose.onNodeWithText("中等篇 · 已通关 2/11").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("残局奖励 · 5 星 / 70 积分").performScrollTo().assertIsDisplayed()
            capture("tiger-endgame-medium-catalog")

            compose.onNodeWithTag("tiger_goat_endgame_theme_GOAT_BLOCKADE").performScrollTo().performClick()
            val levels = listOf("place-last-exit", "place-shared-exit", "mountain-diagonal")
            val wrong = listOf(intArrayOf(1), intArrayOf(0), intArrayOf(25, 26))
            val winning = listOf(intArrayOf(10), intArrayOf(14), intArrayOf(25, 10))
            val prompts = listOf("羊放置一只，待摆 9 只", "羊放置一只，待摆 10 只", "羊沿线走一步")
            levels.forEachIndexed { index, id ->
                if (index < levels.lastIndex) {
                    compose.onNodeWithTag("tiger_goat_endgame_${levels[index + 1]}")
                        .performScrollTo().assertIsNotEnabled()
                }
                val entry = compose.onNodeWithTag("tiger_goat_endgame_$id")
                begin(entry)
                compose.onNodeWithText(prompts[index]).performScrollTo().assertIsDisplayed()
                capture("tiger-$id-open")
                play(*wrong[index])
                awaitTag("tiger_goat_endgame_missed")
                assertEquals(5 + index, runBlocking { repository.load() }.completed)
                compose.onNodeWithText("重新挑战").performScrollTo().performClick()
                awaitTag("tiger_goat_board")
                play(*winning[index])
                awaitTag(completion)
                val reward = "残局奖励 · ${6 + index} 星 / ${90 + index * 20} 积分"
                compose.onNodeWithText(reward).performScrollTo().assertIsDisplayed()
                capture("tiger-$id-won")
                assertEquals(6 + index, runBlocking { repository.load() }.completed)
                compose.onNodeWithText("返回关卡").performClick()
            }
            compose.onNodeWithText("中等篇 · 已通关 5/11").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("残局奖励 · 8 星 / 130 积分").performScrollTo().assertIsDisplayed()
            val pairs = listOf("bottom-edge", "corner-trap", "south-trap")
            val firstMoves = listOf(20, 2, 15)
            val secondMoves = listOf(21, 9, 16)
            pairs.forEachIndexed { index, id ->
                begin(compose.onNodeWithTag("tiger_goat_endgame_$id"))
                play(listOf(1, 0, 0)[index])
                awaitTag("tiger_goat_endgame_missed")
                compose.onNodeWithText("重新挑战").performScrollTo().performClick()
                awaitTag("tiger_goat_board")
                play(firstMoves[index])
                compose.onNodeWithText("虎已应手，请摆第二只羊。").performScrollTo().assertIsDisplayed()
                capture("tiger-$id-reply")
                assertEquals(8 + index, runBlocking { repository.load() }.completed)
                play(secondMoves[index])
                awaitTag(completion)
                capture("tiger-$id-won")
                assertEquals(9 + index, runBlocking { repository.load() }.completed)
                compose.onNodeWithText("返回关卡").performClick()
            }
            compose.onNodeWithText("残局奖励 · 11 星 / 190 积分").performScrollTo().assertIsDisplayed()
            begin(compose.onNodeWithTag("tiger_goat_endgame_left-escape"))
            play(32, 33)
            awaitTag("tiger_goat_endgame_missed")
            compose.onNodeWithText("重新挑战").performScrollTo().performClick()
            awaitTag("tiger_goat_board")
            play(21, 20)
            compose.onNodeWithText("虎已应手，请移羊封住退路。").performScrollTo().assertIsDisplayed()
            capture("tiger-left-escape-reply")
            assertEquals(11, runBlocking { repository.load() }.completed)
            play(11, 10)
            awaitTag(completion)
            capture("tiger-left-escape-won")
            val leftClear = runBlocking { repository.load() }
            compose.onNodeWithText("换练右路").performScrollTo().performClick()
            awaitTag("tiger_goat_board")
            compose.onNodeWithText("截住右路").assertIsDisplayed()
            play(8, 3)
            awaitTag("tiger_goat_endgame_missed")
            compose.onNodeWithText("重新挑战").performScrollTo().performClick()
            awaitTag("tiger_goat_board")
            play(23, 24)
            compose.onNodeWithText("虎已应手，请移羊封住退路。").performScrollTo().assertIsDisplayed()
            capture("tiger-mirror-reply")
            play(13, 14)
            awaitTag(completion)
            compose.onNodeWithText("再练左路").performScrollTo().assertIsDisplayed()
            capture("tiger-mirror-won")
            assertEquals(leftClear, runBlocking { repository.load() })
            compose.onNodeWithText("再练左路").performClick()
            awaitTag("tiger_goat_board")
            compose.onNodeWithText("截住左路").assertIsDisplayed()
            assertEquals(12, runBlocking { repository.load() }.completed)
            compose.onNodeWithText("返回关卡").performClick()
            compose.onNodeWithText("残局奖励 · 12 星 / 210 积分").performScrollTo().assertIsDisplayed()
            begin(compose.onNodeWithTag("tiger_goat_endgame_right-corner"))
            play(8, 14)
            awaitTag("tiger_goat_endgame_missed")
            compose.onNodeWithText("重新挑战").performScrollTo().performClick()
            awaitTag("tiger_goat_board")
            play(13, 14)
            compose.onNodeWithText("虎已应手，请移羊封住退路。").performScrollTo().assertIsDisplayed()
            capture("tiger-right-corner-reply")
            assertEquals(12, runBlocking { repository.load() }.completed)
            play(8, 9)
            awaitTag(completion)
            capture("tiger-right-corner-won")
            assertEquals(13, runBlocking { repository.load() }.completed)
            compose.onNodeWithText("返回关卡").performClick()
            compose.onNodeWithText("残局奖励 · 13 星 / 230 积分").performScrollTo().assertIsDisplayed()
            begin(compose.onNodeWithTag("tiger_goat_endgame_double-retreat"))
            // 第一次退虎后若第二步放出两条虎路，不能自动代选。
            play(23, 24, 8, 14)
            awaitTag("tiger_goat_endgame_missed")
            assertEquals(13, runBlocking { repository.load() }.completed)
            compose.onNodeWithText("重新挑战").performScrollTo().performClick()
            awaitTag("tiger_goat_board")
            play(23, 24)
            compose.onNodeWithText("虎已退一步，请再逼退一次。").performScrollTo().assertIsDisplayed()
            capture("tiger-double-retreat-first")
            play(13, 14)
            compose.onNodeWithText("虎已应手，请移羊封住退路。").performScrollTo().assertIsDisplayed()
            capture("tiger-double-retreat-second")
            assertEquals(13, runBlocking { repository.load() }.completed)
            play(8, 9)
            awaitTag(completion)
            assertEquals(14, runBlocking { repository.load() }.completed)
            capture("tiger-double-retreat-won")
            compose.onNodeWithText("返回关卡").performClick()
            compose.onNodeWithText("残局奖励 · 14 星 / 250 积分").performScrollTo().assertIsDisplayed()
            fun choose(suffix: String) {
                compose.onNodeWithTag("tiger_goat_endgame_$suffix").performScrollTo().assertIsEnabled().performClick()
            }
            choose("chapter_HARD")
            choose("theme_GOAT_BLOCKADE")
            compose.onNodeWithTag("tiger_goat_endgame_mountain-gate").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithTag("tiger_goat_endgame_random").assertIsNotEnabled()
            choose("theme_TIGER_CAPTURE")
            compose.onNodeWithTag("tiger_goat_endgame_mountain-drop").performScrollTo().assertIsNotEnabled()
            capture("hard-grid")
            for ((index, scenario) in advancedChains.withIndex()) {
                val (level, points) = scenario
                if (index == 3) {
                    choose("chapter_MASTER")
                    val firstMaster = compose.onNodeWithTag("tiger_goat_endgame_seven-jumps")
                    firstMaster.performScrollTo().assertIsNotEnabled()
                    choose("chapter_HARD")
                    choose("theme_GOAT_BLOCKADE")
                    compose.onNodeWithText("继续主线 · 困难篇 · 横封山门").performScrollTo().assertIsDisplayed()
                    capture("four-grid")
                    for ((offset, puzzle) in hardBlockades.withIndex()) {
                        begin(compose.onNodeWithTag("tiger_goat_endgame_${puzzle.level.id}"))
                        if (offset == 0) {
                            play(0, 1)
                            awaitTag("tiger_goat_endgame_missed")
                            assertEquals(17, runBlocking { repository.load() }.completed)
                            compose.onNodeWithText("重新挑战").performScrollTo().performClick()
                            awaitTag("tiger_goat_board")
                        }
                        val steps = puzzle.line.filterIndexed { i, _ -> i % 2 == 0 }
                        steps.forEachIndexed { turn, move ->
                            play(move.from, move.to)
                            if (turn < steps.lastIndex) {
                                compose.onNodeWithText("只留唯一虎步，羊方还可走 ${3 - turn} 步。")
                                    .performScrollTo().assertIsDisplayed()
                                assertEquals(17 + offset, runBlocking { repository.load() }.completed)
                                if (turn == 0) capture(puzzle.level.id)
                            }
                        }
                        awaitTag(completion)
                        assertEquals(18 + offset, runBlocking { repository.load() }.completed)
                        compose.onNodeWithText("返回关卡").performClick()
                    }
                    compose.onNodeWithText("残局奖励 · 23 星 / 610 积分").performScrollTo().assertIsDisplayed()
                    choose("chapter_MASTER")
                    choose("theme_TIGER_CAPTURE")
                    firstMaster.performScrollTo().assertIsEnabled()
                    compose.onNodeWithText("继续主线 · 大师篇 · 两次转折").performScrollTo().assertIsDisplayed()
                    capture("four-master")
                }
                begin(compose.onNodeWithTag("tiger_goat_endgame_${level.id}"))
                if (index == 0) {
                    play(3, 13)
                    choose("end_chain")
                    awaitTag("tiger_goat_endgame_missed")
                    assertEquals(14, runBlocking { repository.load() }.completed)
                    compose.onNodeWithText("重新挑战").performScrollTo().performClick()
                    awaitTag("tiger_goat_board")
                }
                play(*points.dropLast(1).toIntArray())
                compose.onNodeWithText("再跳吃 1 只羊即可通关").performScrollTo().assertIsDisplayed()
                assertEquals(14 + index + (if (index >= 3) hardBlockades.size else 0), runBlocking { repository.load() }.completed)
                if (index == 2 || index == 4) capture(level.id)
                play(points.last())
                awaitTag(completion)
                assertEquals(15 + index + (if (index >= 3) hardBlockades.size else 0), runBlocking { repository.load() }.completed)
                compose.onNodeWithText("返回关卡").performClick()
            }
            compose.onNodeWithText("残局奖励 · 25 星 / 770 积分").performScrollTo().assertIsDisplayed()
            capture("master-grid")
            choose("theme_GOAT_BLOCKADE")
            compose.onNodeWithTag("tiger_goat_endgame_north-bait").performScrollTo().assertIsNotEnabled()
            capture("bait-grid")
            for ((index, puzzle) in baitCases.withIndex()) {
                begin(compose.onNodeWithTag("tiger_goat_endgame_${puzzle.level.id}"))
                if (index == 0) {
                    play(0, 1)
                    awaitTag("tiger_goat_endgame_missed")
                    assertEquals(25, runBlocking { repository.load() }.completed)
                    compose.onNodeWithText("重新挑战").performScrollTo().performClick()
                    awaitTag("tiger_goat_board")
                }
                val steps = puzzle.line.filterIndexed { offset, _ -> offset % 2 == 0 }
                steps.forEachIndexed { turn, move ->
                    play(move.from, move.to)
                    if (turn == 0) {
                        compose.onNodeWithText("虎已跳吃一只羊，羊方还可走 ${steps.size - 1} 步。")
                            .performScrollTo().assertIsDisplayed()
                        capture(puzzle.level.id)
                    }
                    if (turn < steps.lastIndex) assertEquals(25 + index, runBlocking { repository.load() }.completed)
                }
                awaitTag(completion)
                assertEquals(26 + index, runBlocking { repository.load() }.completed)
                compose.onNodeWithText("返回关卡").performClick()
            }
            compose.onNodeWithText("残局奖励 · 28 星 / 1010 积分").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("tiger_goat_endgame_continue").assertDoesNotExist()
            capture("bait-complete")
        } finally {
            compose.activityRule.scenario.close()
            runBlocking { awaitLocalDataWriters(LocalDataWriterRegistry.forDatabase(database).snapshot()) {} }
            TigerGoatNavigationCheckActivity.closeOwnedDatabase(databaseName)
            context.deleteDatabase(databaseName)
        }
    }

    private fun awaitTag(tag: String) = compose.waitUntil(10_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
}
