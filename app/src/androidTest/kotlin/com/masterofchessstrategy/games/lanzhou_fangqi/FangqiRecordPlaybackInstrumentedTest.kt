package com.masterofchessstrategy.games.lanzhou_fangqi

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiRankedRoomFixtures
import com.masterofchessstrategy.ui.GoLocalDataCheckActivity
import com.masterofchessstrategy.ui.HOME_RECORDS_TAG
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FangqiRecordPlaybackInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()

    @Test fun formalRecordPlaysAtSelectedRateAndPausesUntilResumedExplicitly() {
        val activity = compose.activity
        val database = activity.ownedDatabase
        val databaseName = activity.ownedDatabaseName
        val legacyDirectory = activity.ownedLegacyDirectory
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val id = "fangqi-timed-replay"
        try {
            val (repository, receipt) = runBlocking {
                val (repository, initial) = FangqiRankedRoomFixtures.start(database, id)
                val terminal = FangqiRankedRoomFixtures.terminal(initial, redWin = false)
                repository.checkpoint(initial, terminal)
                repository to repository.firstTerminal(terminal, 30)
            }
            val original = runBlocking { checkNotNull(database.gameRecordDao().find(id)) }
            compose.onNodeWithTag(HOME_RECORDS_TAG).performScrollTo().performClick()
            compose.onNodeWithTag("record_game_4").performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("回放").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("回放").performClick()

            val playTag = "fangqi_record_play"
            val play = compose.onNodeWithTag(playTag)
            val step = compose.onNodeWithTag("fangqi_record_step")
            val slow = compose.onNodeWithTag("fangqi_record_speed_500")
            val fast = compose.onNodeWithTag("fangqi_record_speed_4000")
            val previous = compose.onNodeWithText("上一步")
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasTestTag(playTag) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("fangqi_record_speed_1000").performScrollTo().assertIsSelected()
            slow.performScrollTo().performClick().assertIsSelected()
            play.performScrollTo().performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("1 / 53 步").fetchSemanticsNodes().isNotEmpty()
            }
            play.performScrollTo().assertTextEquals("暂停播放").performClick()
            step.assertTextEquals("1 / 53 步")
            compose.onNodeWithTag("lanzhou_fangqi_board").assertIsDisplayed()
            capture("fangqi-record-playback-paused")

            play.performClick()
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            SystemClock.sleep(2_100)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            play.performScrollTo().assertTextEquals("播放棋谱")
            step.assertTextEquals("1 / 53 步")

            play.performClick()
            previous.performScrollTo().performClick()
            play.performScrollTo().assertTextEquals("播放棋谱")
            step.assertTextEquals("0 / 53 步")
            compose.onNodeWithText("终局").performScrollTo().performClick()
            repeat(2) { previous.performScrollTo().performClick() }
            step.assertTextEquals("51 / 53 步")
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasTestTag(playTag) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            fast.performScrollTo().performClick().assertIsSelected()
            play.performScrollTo().performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("终局：黑方获胜").fetchSemanticsNodes().isNotEmpty()
            }
            step.assertTextEquals("53 / 53 步")
            play.performScrollTo().assertTextEquals("播放棋谱").assertIsNotEnabled()
            compose.onNodeWithTag("lanzhou_fangqi_board").assertIsDisplayed()
            capture("fangqi-record-playback-terminal")
            runBlocking {
                assertEquals(original, database.gameRecordDao().find(id))
                assertEquals(receipt, repository.load().settlements.getValue(id).receipt)
            }
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
            assertTrue(targetContext.deleteDatabase(databaseName))
            assertTrue(legacyDirectory.delete())
        }
    }

    private fun capture(name: String) {
        val token = InstrumentationRegistry.getArguments().getString("mocsVisualToken") ?: return
        require(token.matches(Regex("qa-[a-f0-9]{32}")))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(requireNotNull(context.getExternalFilesDir(null)), "mocs-visual/$token")
        check(folder.isDirectory || folder.mkdirs())
        val screenshot = compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(folder, "$name.png").outputStream().use { check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            screenshot.recycle()
        }
    }
}
