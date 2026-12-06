package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningProgressEntity
import com.masterofchessstrategy.ui.GoLocalDataCheckActivity
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LanzhouMahjongEndgameInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()

    @Test fun productionMainlineRetainsTwoNativeWinsWithoutChangingLessonsOrMatches() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = compose.activity.ownedDatabase
        val name = compose.activity.ownedDatabaseName
        val legacy = compose.activity.ownedLegacyDirectory
        val repository = LanzhouMahjongEndgameProgressFile.open(context, database)
        val lesson = LanzhouMahjongLearningProgressEntity(0, 2, 2, 700)
        try {
            database.lanzhouMahjongLearningProgressDao().upsert(lesson)
            compose.onNodeWithText("兰州麻将").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().assertIsEnabled().performClick()
            awaitTag("discard-win")
            node("seven-pairs").performScrollTo().assertIsNotEnabled()
            capture("lanzhou-endgame-catalog")

            click("discard-win")
            compose.onNodeWithText("南家打出3条").performScrollTo().assertIsDisplayed()
            click("pass")
            node("missed").performScrollTo().assertIsDisplayed()
            assertEquals(0, repository.load().completed)
            click("replay")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 3 · 南家 -3 · 西家 0 · 北家 0")
            capture("lanzhou-endgame-discard-win")
            click("back")

            click("seven-pairs")
            node("discard").performScrollTo().assertIsNotEnabled()
            click("tile_0")
            click("discard")
            node("missed").performScrollTo().assertIsDisplayed()
            assertEquals(1, repository.load().completed)
            click("replay")
            click("tile_18")
            click("discard")
            click("win")
            awaitTag("complete")
            node("scores").performScrollTo().assertTextEquals("东家 12 · 南家 -4 · 西家 -4 · 北家 -4")
            capture("lanzhou-endgame-seven-pairs")
            val saved = repository.file.readBytes()

            click("back")
            compose.onNodeWithText("返回").performScrollTo().performClick()
            compose.onNodeWithTag("lanzhou_mahjong_entry_endgame").performScrollTo().assertIsEnabled().performClick()
            awaitTag("discard-win")
            assertEquals(2, repository.load().completed)
            click("discard-win")
            click("win")
            awaitTag("complete")
            assertArrayEquals(saved, repository.file.readBytes())
            assertEquals(listOf(lesson), database.lanzhouMahjongLearningProgressDao().readBoundedRows())
            assertTrue(database.gameRecordDao().listAll().isEmpty())
            assertTrue(database.matchOutcomeDao().listAll().isEmpty())
            assertEquals(null, database.lanzhouMahjongAutoDao().find())
        } finally {
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(context.deleteDatabase(name))
            assertTrue(legacy.delete())
            repository.file.delete()
        }
    }

    private fun node(suffix: String) = compose.onNodeWithTag("lanzhou_mahjong_endgame_$suffix")

    private fun click(suffix: String) { node(suffix).performScrollTo().assertIsEnabled().performClick() }

    private fun awaitTag(suffix: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag("lanzhou_mahjong_endgame_$suffix").fetchSemanticsNodes().isNotEmpty()
    }

    private fun capture(name: String) {
        val token = InstrumentationRegistry.getArguments().getString("mocsVisualToken") ?: return
        require(token.matches(Regex("qa-[a-f0-9]{32}")))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(requireNotNull(context.getExternalFilesDir(null)), "mocs-visual/$token")
        check(directory.isDirectory || directory.mkdirs())
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(directory, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }
}

class LanzhouMahjongEndgameRulesInstrumentedTest {
    @Test fun nativeChecksEveryDistinctSevenPairsDiscardAndBothDiscardClaimChoices() {
        val first = LanzhouMahjongEndgame.DISCARD_WIN
        assertEquals(LanzhouMahjongEndgameStep.Missed, LanzhouMahjongEndgameAttempt(first).apply { claim(false) }.step)
        val claimed = LanzhouMahjongEndgameAttempt(first).apply { claim(true) }
        assertEquals(LanzhouMahjongEndgameStep.Won, claimed.step)
        assertEquals(listOf(3L, -3L, 0L, 0L), claimed.board.netScores)

        val second = LanzhouMahjongEndgame.SEVEN_PAIRS
        val discards = LanzhouMahjongEndgameAttempt(second).board.seats.first().concealedTiles.distinct()
        val winners = discards.filter { tile ->
            val result = LanzhouMahjongEndgameAttempt(second).apply { discardTile(tile); winFromDraw() }
            if (result.step != LanzhouMahjongEndgameStep.Won) false else {
                assertTrue(result.board.outcome.sevenPairs)
                assertEquals(listOf(12L, -4L, -4L, -4L), result.board.netScores)
                true
            }
        }
        assertEquals(listOf(18), winners)
    }

    @Test fun concurrentFirstCompletionIsIdempotentAndCorruptDataSurvives() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "lanzhou-endgame-qa-${UUID.randomUUID()}.bin")
        val repository = LanzhouMahjongEndgameProgressFile(file)
        val (first, second) = LanzhouMahjongEndgame.entries
        try {
            assertEquals(0, repository.load().completed)
            assertTrue(runCatching { repository.complete(second) }.exceptionOrNull() is IllegalArgumentException)
            val one = async { repository.complete(first) }
            val duplicate = async { LanzhouMahjongEndgameProgressFile(file).complete(first) }
            assertEquals(1, one.await().completed)
            assertEquals(1, duplicate.await().completed)
            assertEquals(2, repository.complete(second).completed)
            val bytes = file.readBytes()
            assertEquals(2, repository.complete(first).completed)
            assertArrayEquals(bytes, file.readBytes())
            val damaged = bytes.copyOf().apply { this[lastIndex] = 0 }
            file.writeBytes(damaged)
            assertTrue(runCatching { repository.load() }.exceptionOrNull() is IOException)
            assertTrue(runCatching { repository.complete(second) }.exceptionOrNull() is IOException)
            assertArrayEquals(damaged, file.readBytes())
        } finally {
            file.delete()
        }
    }
}
