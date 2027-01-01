package com.masterofchessstrategy.ui

import android.content.Intent
import android.graphics.Bitmap
import android.os.Process
import android.util.AtomicFile
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.engine.BoardPosition
import com.masterofchessstrategy.games.go.GoEndgameLibrary
import com.masterofchessstrategy.games.go.data.GoStorageEpochGate
import com.masterofchessstrategy.games.go.data.RoomGoEndgameProgressRepository
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test

/** Invoked in two separate instrumentations by the process restart runner. */
class GoEndgameProcessRestartTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun argument(name: String) = InstrumentationRegistry.getArguments().getString(name)
    private val token by lazy { UUID.fromString(checkNotNull(argument("goEndgameRestartToken"))).toString() }
    private val databaseName get() = "go-local-ui-$token.db"
    private val marker get() = AtomicFile(File(context.filesDir, "go-endgame-restart-$token.pid"))
    private val puzzle = checkNotNull(GoEndgameLibrary.puzzle("three-enclosed-exits"))
    private val preceding = GoEndgameLibrary.mainline.takeWhile { it.id != puzzle.id }.map { it.id }.toSet()
    private val partial = listOf(BoardPosition(3, 4), BoardPosition(4, 3))

    @Test fun saveAndWaitForProcessDeath() {
        assumeNotNull(argument("goEndgameRestartToken"))
        check(!context.getDatabasePath(databaseName).exists())
        open().use { scenario ->
            val repository = RoomGoEndgameProgressRepository(ownedDatabase(scenario))
            runBlocking {
                preceding.forEach { repository.complete(it) }
                repository.select(puzzle.id)
            }
            enterEndgame()
            partial.forEachIndexed { index, point ->
                compose.onNodeWithTag("go_intersection_${point.x}_${point.y}").performClick()
                compose.waitUntil(20_000) {
                    runBlocking { repository.load().blackMoves == partial.take(index + 1) } &&
                        compose.onAllNodesWithTag("go_endgame_pending_save").fetchSemanticsNodes().isEmpty()
                }
            }
            val file = marker
            val output = file.startWrite()
            try {
                output.write(Process.myPid().toString().toByteArray(Charsets.US_ASCII))
                file.finishWrite(output)
            } catch (error: Exception) {
                file.failWrite(output)
                throw error
            }
            CountDownLatch(1).await(75, TimeUnit.SECONDS)
            error("Host did not kill the checkpoint owner")
        }
    }

    @Test fun reopenCheckpointAfterProcessDeath() {
        assumeNotNull(argument("goEndgameRestartToken"))
        val previous = marker.readFully().toString(Charsets.US_ASCII).toInt()
        assertNotEquals(previous, Process.myPid())
        assertTrue(context.getDatabasePath(databaseName).isFile)
        lateinit var database: MocsDatabase
        open().use { scenario ->
            database = ownedDatabase(scenario)
            val repository = RoomGoEndgameProgressRepository(database)
            assertEquals(partial, runBlocking { repository.load().blackMoves })
            enterEndgame()
            awaitText("go_endgame_feedback", "剩余 1 手")
            compose.onNodeWithTag("go_intersection_5_4").performClick()
            awaitText("go_endgame_completed", "本关完成")
            val saved = runBlocking { repository.load() }
            assertTrue(saved.blackMoves.isEmpty())
            if (argument("goChapterUpgrade") == "31-to-34") {
                verifyChapterUpgrade(repository)
            } else {
                assertEquals(preceding + puzzle.id, saved.completedIds)
                awaitText("go_endgame_rewards", "33 星 · 1220 分")
            }
        }
        runBlocking {
            awaitLocalDataWriters(LocalDataWriterRegistry.forDatabase(database).snapshot()) { }
            GoStorageEpochGate.forDatabase(database).backup(false) { }
        }
        GoLocalDataCheckActivity.closeOwnedDatabase(databaseName)
        assertTrue(context.deleteDatabase(databaseName))
        marker.delete()
        File(context.cacheDir, "go-local-ui-$token-legacy").delete()
    }

    // The old APK staged this master puzzle before the three new hard exercises existed.
    private fun verifyChapterUpgrade(repository: RoomGoEndgameProgressRepository) {
        val added = listOf("split-countercapture", "four-arm-link", "corner-eye-capture")
        val lastMaster = "edge-four-move-chase"
        val oldClears = preceding - added.toSet() + puzzle.id
        val restored = runBlocking { repository.load() }
        assertEquals(oldClears, restored.completedIds)
        assertTrue(!restored.isUnlocked(lastMaster))
        awaitText("go_endgame_rewards", "30 星 · 1100 分")
        capture("preserved-master")

        added.forEachIndexed { index, id ->
            val next = checkNotNull(GoEndgameLibrary.puzzle(id))
            compose.onNodeWithText("下一关").performScrollTo().performClick()
            awaitText("go_endgame_title", next.title)
            compose.onNodeWithTag("go_intersection_${next.answer.x}_${next.answer.y}").performClick()
            awaitText("go_endgame_completed", "本关完成")
            val updated = runBlocking { repository.load() }
            assertEquals(oldClears + added.take(index + 1), updated.completedIds)
            assertEquals(index == added.lastIndex, updated.isUnlocked(lastMaster))
        }
        compose.onNodeWithText("下一关").performScrollTo().performClick()
        awaitText("go_endgame_title", checkNotNull(GoEndgameLibrary.puzzle(lastMaster)).title)
        awaitText("go_endgame_rewards", "33 星 · 1220 分")
        assertEquals(lastMaster, runBlocking { repository.load().lastPuzzleId })
        capture("next-master")
    }

    private fun capture(label: String) {
        compose.onNodeWithTag("go_endgame_rewards").performScrollTo()
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(context.getExternalFilesDir(null), "$token-$label.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun open(): ActivityScenario<GoLocalDataCheckActivity> =
        ActivityScenario.launch(Intent(context, GoLocalDataCheckActivity::class.java)
            .putExtra(GoLocalDataCheckActivity.OWNED_DATABASE, databaseName))

    private fun ownedDatabase(scenario: ActivityScenario<GoLocalDataCheckActivity>): MocsDatabase {
        lateinit var database: MocsDatabase
        scenario.onActivity { activity -> database = activity.ownedDatabase }
        return database
    }

    private fun enterEndgame() {
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GO_ENDGAMES_ENTRY_TAG).performScrollTo().performClick()
        awaitText("go_endgame_title", puzzle.title)
    }

    private fun awaitText(tag: String, text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag(tag) and hasText(text, substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }
}
