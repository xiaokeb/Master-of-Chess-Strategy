package com.masterofchessstrategy.ui

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.*
import com.masterofchessstrategy.engine.*
import com.masterofchessstrategy.games.go.*
import com.masterofchessstrategy.games.go.data.*
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.settings.LocalDataWriterRetirement
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Production NavHost, Room and locked asset/Native model. No scripted search or user DB access. */
class GoAiProductionEntryInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<GoLocalDataCheckActivity>()

    @Test fun blindStandardGameHidesColorsResumesAndRevealsTheFinishedBoard() {
        withOwnedApp(completedLessons = 10) { f ->
            f.mountApp()
            enterSetup()
            compose.onNodeWithTag("go_ai_setup_size_9").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_blind").performScrollTo()
                .assertContentDescriptionEquals("盲棋（棋子背面）").assertIsOff().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().performClick()
            awaitHumanTurn()
            val first = checkNotNull(f.active())
            assertTrue(first.config.blind)
            assertEquals(8, GoAiMatchFileCodec.encode(first)[4].toInt())
            assertEquals(1, runBlocking { f.db.goRankedDao().starts().size })
            compose.onNodeWithTag("go_intersection_0_0").performClick()
            compose.waitUntil(60_000) {
                f.active()?.let { match ->
                    NativeGoEngine(9).use { native ->
                        native.restore(match.copyBytes()) == RestoreResult.Restored &&
                            native.eventHistory().size == 2 && native.currentPlayer == PlayerId(GoPlayer.BLACK.code)
                    }
                } == true
            }
            awaitHumanTurn()
            compose.onNodeWithTag("go_intersection_0_0").assertContentDescriptionEquals("第1行第1列，棋子背面")
            compose.onAllNodes(hasContentDescription("黑子", substring = true)).assertCountEquals(0)
            compose.onAllNodes(hasContentDescription("白子", substring = true)).assertCountEquals(0)
            val saved = checkNotNull(f.active())
            f.capture("blind-live")
            returnToSetup()
            val blindSetting = compose.onNodeWithTag("go_ai_setup_blind").performScrollTo()
            if (blindSetting.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On) {
                blindSetting.performClick()
            }
            blindSetting.assertIsOff()
            compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
            awaitHumanTurn()
            val restored = checkNotNull(f.active())
            assertEquals(saved.config, restored.config)
            assertArrayEquals(saved.copyBytes(), restored.copyBytes())
            assertEquals(saved.matchId, restored.matchId)
            compose.onNodeWithTag("go_intersection_0_0").assertContentDescriptionEquals("第1行第1列，棋子背面")
            f.capture("blind-restored")
            compose.onNodeWithTag("go_ai_resign").performScrollTo().performClick()
            compose.onNodeWithTag("go_resign_confirm").performClick()
            compose.waitUntil(30_000) { runBlocking { f.db.goAiCheckpointDao().listArchives().size } == 1 }
            compose.onNodeWithTag("go_intersection_0_0").assertContentDescriptionEquals("第1行第1列，黑子")
            assertTrue(checkNotNull(f.active()).config.blind)
            f.capture("blind-finished")
        }
    }

    @Test fun unfinishedTenLessonProgressKeepsNewGameDisabledInProductionSetup() {
        withOwnedApp(completedLessons = 9) { f ->
            f.mountApp()
            enterSetup()
            compose.onNodeWithText("教程 9 / 10 课；解锁仅代表进度条件，不代表棋力已标定。")
                .performScrollTo().assertExists()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithTag("go_ai_setup_difficulty_0").performScrollTo().assertIsNotEnabled()
            assertNull(f.active())
            assertTrue(runBlocking { f.db.goRankedDao().starts().isEmpty() })
            assertTrue(f.aiOwners().isEmpty())
            f.capture("nine-lessons-locked")
        }
    }

    @Test fun actualProductionModelRepliesAndResumeKeepsOriginalConfigWhileAbandonCancelKeepsOldGame() {
        withOwnedApp(completedLessons = 10) { f ->
            f.mountApp()
            enterSetup()
            compose.onNodeWithTag("go_ai_setup_size_9").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().assertIsEnabled()
            f.capture("setup-nine-ready")
            compose.onNodeWithTag("go_ai_setup_create").performClick()
            awaitHumanTurn()
            val first = checkNotNull(f.active())
            assertEquals(GoAiMatchConfig(9), first.config)
            assertEquals(1, runBlocking { f.db.goRankedDao().starts().size })
            val firstOwner = f.aiOwners().single()
            assertFalse(firstOwner.state.value.loadingModel)
            assertEquals(first.matchId, firstOwner.state.value.match?.matchId)
            assertTrue(firstOwner.state.value.match?.immediateHumanCompletion == true)
            compose.onNodeWithTag("go_intersection_0_0").performClick()
            // This waits on the real production loader/runtime. A timeout or search error fails;
            // there is no pass-only or legal-move fallback driver in this test.
            compose.waitUntil(60_000) {
                f.active()?.let { saved ->
                    NativeGoEngine(saved.config.boardSize).use {
                        it.restore(saved.copyBytes()) == RestoreResult.Restored &&
                            it.eventHistory().size == 2 && it.currentPlayer == PlayerId(GoPlayer.BLACK.code)
                    }
                } == true
            }
            awaitHumanTurn()
            val replied = checkNotNull(f.active())
            NativeGoEngine(9).use {
                assertEquals(RestoreResult.Restored, it.restore(replied.copyBytes()))
                assertEquals(GoAction.Place(BoardPosition(0, 0)), it.eventHistory().first())
                assertEquals(2, it.eventHistory().size)
                assertEquals(GoPhase.PLAYING, it.phase)
                assertEquals(GameResult.ONGOING, it.gameResult())
            }
            f.capture("actual-nn-legal-reply")
            returnToSetup()
            assertReleased(firstOwner)
            compose.waitUntil(15_000) { f.aiOwners().isEmpty() }
            assertTrue(f.aiOwners().isEmpty())
            compose.onNodeWithText("当前对局：9路 · 简单 · 你执黑").performScrollTo().assertExists()
            f.capture("setup-after-owner-release")

            compose.onNodeWithTag("go_ai_setup_size_13").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_color_1").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
            awaitHumanTurn()
            val resumed = checkNotNull(f.active())
            assertEquals(first.matchId, resumed.matchId)
            assertEquals(first.config, resumed.config)
            assertArrayEquals(replied.copyBytes(), resumed.copyBytes())
            val resumedOwner = f.aiOwners().single()
            assertEquals(first.config, resumedOwner.state.value.match?.config)
            f.capture("resume-original-nine-black")
            compose.onNodeWithTag("go_ai_restart").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_restart_cancel").performClick()
            assertEquals(first.matchId, f.active()?.matchId)
            assertArrayEquals(resumed.copyBytes(), f.active()?.copyBytes())
            compose.onNodeWithTag("go_ai_pause").performScrollTo().assertTextEquals("暂停 AI")
            val nextPoint = NativeGoEngine(9).use { engine ->
                assertEquals(RestoreResult.Restored, engine.restore(resumed.copyBytes()))
                (80 downTo 0).map { index -> BoardPosition(index % 9, index / 9) }.first { point ->
                    engine.stoneAt(point) == GoStone.EMPTY
                }
            }
            compose.onNodeWithTag("go_intersection_${nextPoint.x}_${nextPoint.y}").performClick()
            compose.waitUntil(60_000) {
                f.active()?.let { saved ->
                    NativeGoEngine(9).use { restored ->
                        restored.restore(saved.copyBytes()) == RestoreResult.Restored &&
                            restored.eventHistory().size == 4 && restored.currentPlayer == PlayerId(GoPlayer.BLACK.code)
                    }
                } == true
            }
            awaitHumanTurn()
            val afterCancel = checkNotNull(f.active())
            assertEquals(first.matchId, afterCancel.matchId)
            NativeGoEngine(9).use {
                assertEquals(RestoreResult.Restored, it.restore(afterCancel.copyBytes()))
                assertEquals(GoAction.Place(nextPoint), it.eventHistory()[2])
            }
            f.capture("restart-cancel-real-model-reply")
            returnToSetup()
            assertReleased(resumedOwner)
            compose.waitUntil(15_000) { f.aiOwners().isEmpty() }
            assertTrue(f.aiOwners().isEmpty())

            val beforeCancel = checkNotNull(f.active())
            compose.onNodeWithTag("go_ai_setup_size_13").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_color_1").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_abandon_confirm").assertExists()
            compose.onNodeWithText("保留当前对局").performClick()
            compose.onNodeWithTag("go_ai_setup_abandon_confirm").assertDoesNotExist()
            assertArrayEquals(GoAiMatchFileCodec.encode(beforeCancel),
                GoAiMatchFileCodec.encode(checkNotNull(f.active())))
            assertEquals(1, runBlocking { f.db.goRankedDao().starts().size })
            assertTrue(runBlocking { f.db.goAiCheckpointDao().listArchives().isEmpty() })
            f.capture("abandon-cancel-preserves-current")
        }
    }

    @Test fun validButMissingMatchIdReturnsToSetupWithoutCreatingAnAiOwnerOrCheckpoint() {
        assertRejectedPlayRoute(UUID.randomUUID().toString(), "missing-active-id")
    }

    @Test fun expiredHumanAndAutomaticClocksFinalizeThroughProductionNavigation() {
        withOwnedApp(completedLessons = 10) { f ->
            f.mountApp()
            compose.onNodeWithTag(HOME_SETTINGS_TAG).performScrollTo().performClick()
            compose.onNodeWithTag("settings_game_duration_toggle").performScrollTo().assertIsOff().performClick()
            compose.waitUntil(10_000) {
                runBlocking { f.db.appSettingsDao().find()?.gameDurationMinutes } == 30
            }
            compose.onNodeWithText("返回").performScrollTo().performClick()
            enterSetup()
            compose.onNodeWithTag("go_ai_setup_size_9").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().performClick()
            awaitHumanTurn()
            compose.onNodeWithTag("go_ai_clock").assertIsDisplayed()
            val first = checkNotNull(f.active())
            assertEquals(1_800_000L, first.clock?.limitMillis)
            f.capture("go-human-clock")
            returnToSetup()
            assertTrue(f.aiOwners().none { !it.retirementCompletion.isCompleted })
            suspend fun expired() {
                val current = checkNotNull(f.storage.formalAiRepository().load())
                val clock = checkNotNull(current.clock).copy(startedAtMillis = System.currentTimeMillis() - 3_600_000L)
                f.storage.formalAiRepository().save(GoAiSavedMatch(current.matchId, current.config, current.copyBytes(), clock = clock))
            }
            runBlocking { expired() }
            fun awaitTimeout() {
                compose.waitUntil(45_000) { compose.onAllNodesWithTag("go_ai_timeout").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("go_ai_timeout").performScrollTo().assertTextEquals("黑方超时")
            }
            compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
            awaitTimeout()
            assertEquals(0L, f.active()?.clock?.blackMillis)
            returnToSetup()
            compose.onNodeWithTag("go_ai_setup_color_2").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().performClick()
            compose.waitUntil(45_000) { compose.onAllNodesWithTag("go_ai_clock").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(checkNotNull(f.active()).config.automatic)
            returnToSetup()
            runBlocking { expired() }
            compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
            awaitTimeout()
            compose.waitUntil(20_000) { runBlocking { f.db.goAiCheckpointDao().listArchives().size } == 2 }
            val automatic = checkNotNull(f.active())
            assertTrue(automatic.config.automatic)
            assertEquals(0L, automatic.clock?.blackMillis)
            NativeGoEngine(9).use {
                assertEquals(RestoreResult.Restored, it.restore(automatic.copyBytes()))
                assertEquals(listOf(GoAction.Timeout(GoPlayer.BLACK)), it.eventHistory())
            }
            f.capture("go-auto-clock-timeout")
        }
    }

    @Test fun humanResignationArchivesTheLossAndRestoresTheSameNativeResult() {
        withOwnedApp(completedLessons = 10) { f ->
            f.mountApp()
            enterSetup()
            compose.onNodeWithTag("go_ai_setup_size_9").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().performClick()
            awaitHumanTurn()
            val first = checkNotNull(f.active())
            compose.onNodeWithTag("go_ai_resign").performScrollTo().performClick()
            compose.onNodeWithTag("go_resign_confirm").performClick()
            compose.waitUntil(30_000) { runBlocking { f.db.goAiCheckpointDao().listArchives().size } == 1 }
            compose.onNodeWithTag("go_ai_resigned").performScrollTo().assertTextEquals("黑方认输")
            val saved = checkNotNull(f.active())
            assertEquals(first.matchId, saved.matchId)
            assertEquals(4, saved.copyBytes()[4].toInt())
            NativeGoEngine(9).use { native ->
                assertEquals(RestoreResult.Restored, native.restore(saved.copyBytes()))
                assertEquals(GameResult.SECOND_PLAYER_WIN, native.gameResult())
                assertNull(native.finalScore())
            }
            f.capture("go-ai-resigned")
            returnToSetup()
            compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithTag("go_ai_resigned").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(first.matchId, f.active()?.matchId)
            assertEquals(1, runBlocking { f.db.goAiCheckpointDao().listArchives().size })
        }
    }

    @Test fun invalidMatchIdReturnsToSetupWithoutCreatingAnAiOwnerOrCheckpoint() {
        // Old persisted matches need not be UUIDs. NUL is invalid under both old and new GAI.
        assertRejectedPlayRoute("invalid\u0000match-id", "invalid-id")
    }

    @Test fun activityRecreationRetainsTheSameLiveNativeOwnerAndCurrentMatch() {
        // Use the isolated debug Activity's own production content/Android-retained VMStore.
        // Reattaching a separate custom store after recreation could first restore another
        // production NavHost and accidentally open a second model; this fixture avoids that.
        withOwnedApp(completedLessons = 10, useActivityStore = true) { f ->
            enterSetup()
            compose.onNodeWithTag("go_ai_setup_size_9").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().performClick()
            awaitHumanTurn()
            val initial = checkNotNull(f.active())
            val owner = f.aiOwners().single()
            assertFalse(owner.retirementCompletion.isCompleted)
            f.capture("before-activity-recreation")

            compose.activityRule.scenario.recreate()
            awaitHumanTurn()
            assertSame(f.db, compose.activity.ownedDatabase)
            assertSame(owner, f.aiOwners().single())
            assertFalse("Activity recreation must not retire a retained VM", owner.retirementCompletion.isCompleted)
            assertFalse(owner.state.value.match!!.closed)
            val restored = checkNotNull(f.active())
            assertEquals(initial.matchId, restored.matchId)
            assertArrayEquals(GoAiMatchFileCodec.encode(initial), GoAiMatchFileCodec.encode(restored))
            compose.onNodeWithTag("go_intersection_0_0").performClick()
            compose.waitUntil(60_000) {
                f.active()?.let { saved ->
                    NativeGoEngine(9).use {
                        it.restore(saved.copyBytes()) == RestoreResult.Restored && it.eventHistory().size == 2
                    }
                } == true
            }
            awaitHumanTurn()
            assertSame(owner, f.aiOwners().single())
            assertEquals(initial.matchId, f.active()!!.matchId)
            assertEquals(1, runBlocking { f.db.goRankedDao().starts().size })
            f.capture("retained-owner-replies-after-recreation")
            returnToSetup()
            assertReleased(owner)
        }
    }

    @Test fun productionRestartThenActivityRecreationKeepsTheNewIdentityAndSameLiveOwner() {
        withOwnedApp(completedLessons = 10, useActivityStore = true) { f ->
            enterSetup()
            compose.onNodeWithTag("go_ai_setup_size_9").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_setup_create").performScrollTo().performClick()
            awaitHumanTurn()
            val first = checkNotNull(f.active())
            val owner = f.aiOwners().single()
            compose.onNodeWithTag("go_ai_restart").performScrollTo().performClick()
            compose.onNodeWithTag("go_ai_restart_confirm").performClick()
            compose.waitUntil(15_000) {
                val match = owner.state.value.match
                match != null && (match.matchId != first.matchId || match.game.error != null)
            }
            assertNull("A standard ongoing game must actually restart after confirmation",
                owner.state.value.match?.game?.error)
            val restarted = checkNotNull(f.active())
            assertNotEquals(first.matchId, restarted.matchId)
            assertEquals(first.config, restarted.config)
            assertEquals(restarted.matchId, owner.state.value.match?.matchId)
            assertEquals(2, runBlocking { f.db.goRankedDao().starts().size })
            assertSame(owner, f.aiOwners().single())
            assertFalse(owner.retirementCompletion.isCompleted)
            f.capture("restart-confirmed-new-identity")

            // Flush the ready/persisted identity callback before Android saves page state.
            compose.waitForIdle()
            compose.activityRule.scenario.recreate()
            awaitHumanTurn()
            compose.onNodeWithTag("go_ai_setup").assertDoesNotExist()
            assertSame(f.db, compose.activity.ownedDatabase)
            assertSame(owner, f.aiOwners().single())
            assertFalse(owner.retirementCompletion.isCompleted)
            assertFalse(owner.state.value.match!!.closed)
            val restored = checkNotNull(f.active())
            assertEquals(restarted.matchId, restored.matchId)
            assertArrayEquals(GoAiMatchFileCodec.encode(restarted), GoAiMatchFileCodec.encode(restored))
            compose.onNodeWithTag("go_intersection_0_0").performClick()
            compose.waitUntil(60_000) {
                f.active()?.let { saved ->
                    NativeGoEngine(9).use {
                        it.restore(saved.copyBytes()) == RestoreResult.Restored && it.eventHistory().size == 2
                    }
                } == true
            }
            awaitHumanTurn()
            assertSame(owner, f.aiOwners().single())
            assertEquals(restarted.matchId, f.active()!!.matchId)
            assertEquals(2, runBlocking { f.db.goRankedDao().starts().size })
            f.capture("recreated-new-identity-still-plays")
            returnToSetup()
            assertReleased(owner)
        }
    }

    @Test fun backgroundNotificationContinuesSlowerWithScreenOffAndStopsSameMatch() {
        check(Build.HARDWARE in setOf("ranchu", "goldfish"))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val power = context.getSystemService(PowerManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        shell("cmd appops set --uid ${context.packageName} POST_NOTIFICATION allow")
        val preferences = context.getSharedPreferences("go-auto-playback-v1", Context.MODE_PRIVATE)
        val previousSpeed = preferences.all["speed"]
        fun notification() = notifications.activeNotifications.singleOrNull {
            it.notification.channelId == GoBackgroundPlayback.CHANNEL
        }?.notification
        fun wakeHeld() = shell("dumpsys power").substringAfter("Wake Locks:").substringBefore("Suspend Blockers:")
            .contains("MasterofChessStrategy:GoBackground")
        fun wakeScreen() {
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
        }
        fun await(stage: String, condition: () -> Boolean) = runBlocking {
            try { withTimeout(35_000) { while (!condition()) delay(100) } }
            catch (timeout: TimeoutCancellationException) {
                throw AssertionError("$stage interactive=${power.isInteractive} visible=${GoBackgroundPlayback.lease.value?.visible}", timeout)
            }
        }
        try {
            withOwnedApp(completedLessons = 10, useActivityStore = true) { f ->
                val initial = NativeGoEngine(9).use { engine ->
                    GoAiSavedMatch(UUID.randomUUID().toString(), GoAiMatchConfig(9, humanPlayer = null), engine.serialize())
                }
                runBlocking { f.storage.formalAiRepository().save(initial) }
                // Use the Activity's real content so a System UI configuration change can restore it.
                enterSetup()
                compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
                fun phase(label: String) = compose.waitUntil(60_000) {
                    compose.onAllNodes(hasText(label) and hasTestTag("go_ai_phase")).fetchSemanticsNodes().isNotEmpty()
                }
                phase("AI 已暂停")
                compose.onNodeWithTag("go_ai_background").performScrollTo().assertIsNotEnabled()
                compose.onNodeWithTag("go_ai_speed").performScrollTo()
                    .performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
                compose.onNodeWithTag("go_ai_pause").performScrollTo().performClick()
                compose.waitUntil(30_000) {
                    compose.onAllNodes(hasTestTag("go_ai_background") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("go_ai_background").performScrollTo().assertIsDisplayed().performClick()
                await("service ready") { GoBackgroundPlayback.lease.value?.ready == true && notification() != null }
                compose.onNodeWithTag("go_ai_background_status").performScrollTo().assertTextEquals("后台演局已启用")
                f.capture("go-background-enabled")
                val notice = checkNotNull(notification())
                assertTrue(notice.flags and Notification.FLAG_ONGOING_EVENT != 0)
                assertEquals("停止后台演局", notice.actions.single().title.toString())
                assertEquals("围棋后台演局", notice.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
                fun savedEvents(): Int {
                    val saved = checkNotNull(f.active())
                    assertEquals(initial.matchId, saved.matchId)
                    return NativeGoEngine(9).use {
                        assertEquals(RestoreResult.Restored, it.restore(saved.copyBytes()))
                        it.eventHistory().size
                    }
                }
                try {
                    shell("input keyevent 223")
                    await("screen-off lease") { !power.isInteractive && GoBackgroundPlayback.lease.value?.visible == false && wakeHeld() }
                    val atSleep = savedEvents()
                    await("first background move") { savedEvents() > atSleep }
                    val first = savedEvents()
                    val firstAt = SystemClock.elapsedRealtime()
                    await("second background move") { savedEvents() > first }
                    val interval = SystemClock.elapsedRealtime() - firstAt
                    assertTrue("Background cadence $interval ms", interval >= GO_BACKGROUND_DELAY_MILLIS - 250)
                    wakeScreen()
                    notice.contentIntent.send()
                    await("notification returns to the same foreground match") {
                        power.isInteractive && GoBackgroundPlayback.lease.value?.visible == true && !wakeHeld()
                    }
                    shell("input keyevent 223")
                    await("second screen-off lease") {
                        !power.isInteractive && GoBackgroundPlayback.lease.value?.visible == false && wakeHeld()
                    }
                    notice.actions.single().actionIntent.send()
                    await("notification and wake lock released") { notification() == null && !wakeHeld() }
                    val stopped = savedEvents()
                    SystemClock.sleep(GO_BACKGROUND_DELAY_MILLIS + 300)
                    assertEquals(stopped, savedEvents())
                    println("Go screen-off interval ${interval}ms, saved events $atSleep to $stopped")
                } finally {
                    wakeScreen()
                    notice.contentIntent.send()
                }
                phase("AI 已暂停")
                compose.onNodeWithTag("go_ai_phase").performScrollTo().assertIsDisplayed()
                f.capture("go-background-returned")
            }
        } finally {
            wakeScreen()
            preferences.edit().apply {
                if (previousSpeed is Float) putFloat("speed", previousSpeed) else remove("speed")
            }.apply()
        }
    }

    @Test fun backgroundClockExpiresAndArchivesWhileTheScreenRemainsOff() {
        check(Build.HARDWARE in setOf("ranchu", "goldfish"))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val power = context.getSystemService(PowerManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        check(notifications.areNotificationsEnabled()) { "Grant notifications before running the timed background check" }
        val preferences = context.getSharedPreferences("go-auto-playback-v1", Context.MODE_PRIVATE)
        val previousSpeed = preferences.all["speed"]
        try {
            withOwnedApp(completedLessons = 10, useActivityStore = true) { f ->
                val clock = GoTurnClock(300_000L, 30_000L, 300_000L, GoPlayer.BLACK, System.currentTimeMillis())
                val initial = NativeGoEngine(9).use { engine ->
                    GoAiSavedMatch(UUID.randomUUID().toString(), GoAiMatchConfig(9, humanPlayer = null),
                        engine.serialize(), clock = clock)
                }
                runBlocking { f.storage.formalAiRepository().save(initial) }
                enterSetup()
                compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
                compose.waitUntil(20_000) {
                    compose.onAllNodes(hasTestTag("go_ai_phase") and hasText("AI 已暂停")).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("go_ai_speed").performScrollTo()
                    .performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
                compose.onNodeWithTag("go_ai_pause").performScrollTo().performClick()
                compose.waitUntil(15_000) {
                    compose.onAllNodes(hasTestTag("go_ai_background") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("go_ai_background").performScrollTo().assertIsDisplayed().performClick()
                fun notificationPosted() = notifications.activeNotifications.any { it.notification.channelId == GoBackgroundPlayback.CHANNEL }
                fun wakeHeld() = shell("dumpsys power").substringAfter("Wake Locks:").substringBefore("Suspend Blockers:")
                    .contains("MasterofChessStrategy:GoBackground")
                fun await(stage: String, timeoutMillis: Long, condition: () -> Boolean) = runBlocking {
                    try { withTimeout(timeoutMillis) { while (!condition()) delay(100) } }
                    catch (failure: TimeoutCancellationException) {
                        throw AssertionError("$stage interactive=${power.isInteractive} lease=${GoBackgroundPlayback.lease.value?.ready}", failure)
                    }
                }
                await("service enabled", 10_000) { GoBackgroundPlayback.lease.value?.ready == true && notificationPosted() }
                compose.onNodeWithTag("go_ai_background").assertIsDisplayed()
                compose.onNodeWithTag("go_ai_clock").assertIsDisplayed()
                f.capture("go-background-clock-enabled")
                try {
                    shell("input keyevent 223")
                    await("screen off", 10_000) {
                        !power.isInteractive && GoBackgroundPlayback.lease.value?.visible == false && wakeHeld()
                    }
                    val sleepStartedAt = SystemClock.elapsedRealtime()
                    val atSleep = checkNotNull(f.active())
                    val sleepEvents = NativeGoEngine(9).use {
                        assertEquals(RestoreResult.Restored, it.restore(atSleep.copyBytes()))
                        it.eventHistory().size
                    }
                    await("timeout archived while asleep", 95_000) {
                        check(!power.isInteractive) { "Screen turned on before timeout" }
                        runBlocking { f.db.goAiCheckpointDao().listArchives().size } == 1
                    }
                    await("background resources released", 10_000) {
                        GoBackgroundPlayback.lease.value == null && !notificationPosted() && !wakeHeld()
                    }
                    assertFalse(power.isInteractive)
                    val finished = checkNotNull(f.active())
                    assertEquals(initial.matchId, finished.matchId)
                    val finalClock = checkNotNull(finished.clock)
                    assertEquals(0L, finalClock.blackMillis)
                    assertTrue(finalClock.whiteMillis in 1 until clock.whiteMillis)
                    assertNull(finalClock.active)
                    NativeGoEngine(9).use {
                        assertEquals(RestoreResult.Restored, it.restore(finished.copyBytes()))
                        assertEquals(GameResult.SECOND_PLAYER_WIN, it.gameResult())
                        val events = it.eventHistory()
                        assertEquals(GoAction.Timeout(GoPlayer.BLACK), events.last())
                        assertTrue("Expected a saved move after screen off", events.size > sleepEvents + 1)
                        println("Go screen-off ${SystemClock.elapsedRealtime() - sleepStartedAt}ms, " +
                            "events $sleepEvents to ${events.size}, white=${finalClock.whiteMillis}ms")
                    }
                } finally {
                    shell("input keyevent 224")
                    shell("wm dismiss-keyguard")
                }
                compose.onNodeWithTag("go_ai_timeout").performScrollTo().assertIsDisplayed().assertTextEquals("黑方超时")
                compose.onNodeWithTag("go_ai_clock").assertIsDisplayed()
                f.capture("go-background-clock-timeout")
                returnToSetup()
                compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("go_ai_timeout").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(1, runBlocking { f.db.goAiCheckpointDao().listArchives().size })
                assertEquals(initial.matchId, f.active()?.matchId)
            }
        } finally {
            preferences.edit().apply {
                if (previousSpeed is Float) putFloat("speed", previousSpeed) else remove("speed")
            }.apply()
        }
    }

    @Test fun perMoveClockArchivesWhileTheHumanMatchStaysInTheBackground() {
        check(Build.HARDWARE in setOf("ranchu", "goldfish"))
        val power = InstrumentationRegistry.getInstrumentation().targetContext.getSystemService(PowerManager::class.java)
        withOwnedApp(completedLessons = 10, useActivityStore = true) { f ->
            val initial = NativeGoEngine(9).use { engine ->
                GoAiSavedMatch(UUID.randomUUID().toString(), GoAiMatchConfig(9, perMoveLimitSeconds = 30),
                    engine.serialize(), clock = GoTurnClock.start(30_000L, GoPlayer.BLACK, System.currentTimeMillis(),
                        GoClockMode.PER_MOVE))
            }
            runBlocking { f.storage.formalAiRepository().save(initial) }
            enterSetup()
            compose.onNodeWithTag("go_ai_setup_continue").performScrollTo().performClick()
            awaitHumanTurn()
            val owner = f.aiOwners().single()
            compose.onNodeWithTag("go_ai_per_move_status").performScrollTo().assertIsDisplayed()
            f.capture("go-per-move-before-screen-off")
            try {
                shell("input keyevent 223")
                runBlocking {
                    withTimeout(10_000) { while (power.isInteractive) delay(100) }
                    assertTrue(f.db.goAiCheckpointDao().listArchives().isEmpty())
                    withTimeout(40_000) {
                        while (f.db.gameRecordDao().listAll().isEmpty()) {
                            check(!power.isInteractive) { "Screen turned on before the timeout was saved" }
                            delay(100)
                        }
                    }
                    assertFalse(power.isInteractive)
                    assertEquals(1, f.db.goAiCheckpointDao().listArchives().size)
                    assertEquals(1, f.db.gameRecordDao().listAll().size)
                    assertTrue(f.db.goRankedDao().starts().isEmpty())
                    assertTrue(f.db.goRankedDao().settlements().isEmpty())
                }
                val finished = checkNotNull(f.active())
                assertEquals(initial.matchId, finished.matchId)
                val clock = checkNotNull(finished.clock)
                assertEquals(GoClockMode.PER_MOVE, clock.mode)
                assertEquals(0L, clock.blackMillis)
                assertEquals(30_000L, clock.whiteMillis)
                assertNull(clock.active)
                NativeGoEngine(9).use {
                    assertEquals(RestoreResult.Restored, it.restore(finished.copyBytes()))
                    assertEquals(GameResult.SECOND_PLAYER_WIN, it.gameResult())
                    assertEquals(listOf(GoAction.Timeout(GoPlayer.BLACK)), it.eventHistory())
                }
            } finally {
                shell("input keyevent 224")
                shell("wm dismiss-keyguard")
            }
            compose.onNodeWithTag("go_ai_timeout").performScrollTo().assertTextEquals("黑方超时")
            assertSame(owner, f.aiOwners().single())
            f.capture("go-per-move-after-screen-on")
        }
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }

    private fun assertRejectedPlayRoute(matchId: String?, picture: String) {
        withOwnedApp(completedLessons = 0) { f ->
            val returns = AtomicInteger()
            f.mount {
                val nav = rememberNavController()
                NavHost(nav, startDestination = "rejected-play") {
                    composable("rejected-play") {
                        GoAiPlayNavigationRoute(f.storage, f.writers, matchId) {
                            returns.incrementAndGet()
                            nav.navigate("returned-setup") {
                                popUpTo("rejected-play") { inclusive = true }
                            }
                        }
                    }
                    composable("returned-setup") {
                        GoAiSetupNavigationRoute(f.storage, f.writers,
                            onOpen = { error("missing match must not open play") },
                            onLearning = {}, onBack = {})
                    }
                }
            }
            awaitSetupRead()
            assertEquals(1, returns.get())
            compose.onNodeWithTag("go_ai_loading_model").assertDoesNotExist()
            assertTrue(f.aiOwners().isEmpty())
            assertNull(f.active())
            assertTrue(runBlocking { f.db.goRankedDao().starts().isEmpty() })
            assertTrue(runBlocking { f.db.goAiCheckpointDao().listArchives().isEmpty() })
            assertTrue(runBlocking { f.db.gameRecordDao().listAll().isEmpty() })
            f.capture(picture)
        }
    }

    private fun enterSetup() {
        compose.onNodeWithTag(HOME_GO_TAG).performScrollTo().performClick()
        compose.onNodeWithTag("go_navigation_ai").performScrollTo().performClick()
        awaitSetupRead()
    }

    private fun awaitSetupRead() {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("go_ai_setup").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("正在读取当前对局与解锁进度…").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun awaitHumanTurn() {
        compose.waitUntil(60_000) {
            compose.onAllNodes(hasTestTag("go_ai_phase") and hasText("轮到你行棋"))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun returnToSetup() {
        compose.onNodeWithText("返回", useUnmergedTree = false).performScrollTo().performClick()
        awaitSetupRead()
    }

    private fun assertReleased(owner: GoAiMatchViewModel) {
        assertTrue("Back navigation must wait for the captured Native owner", owner.retirementCompletion.isCompleted)
        assertFalse(owner.retirementCompletion.isCancelled)
        runBlocking { withTimeout(60_000) { owner.retirementCompletion.await() } }
    }

    private inner class Fixture(completedLessons: Int, useActivityStore: Boolean) {
        val db = compose.activity.ownedDatabase
        val writers = LocalDataWriterRegistry.forDatabase(db)
        val storage = GoLocalStorage(db, compose.activity)
        private val store = ViewModelStore()
        private val storeOwner = object : ViewModelStoreOwner { override val viewModelStore = store }
        private val mounted = mutableStateOf(true)
        private val pictures = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "go-ai-production-entry-qa/${UUID.randomUUID()}").apply { check(mkdirs()) }

        init {
            require(completedLessons in 0..10)
            // The debug Activity already owns a UUID database. Seal every legacy source before
            // our first Go factory read; neither real AI files nor preference progress is imported.
            runBlocking {
                db.localDataMigrationDao().sealGoLegacySourcesForRestore()
                RoomGoLearningProgressRepository(db).save(GoLearningProgress(
                    GoLearningLibrary.lessons.take(completedLessons).map { it.id }.toSet()))
            }
            if (!useActivityStore) {
                compose.activityRule.scenario.onActivity { it.setContent {} }
                compose.waitForIdle()
                compose.activityRule.scenario.onActivity { it.viewModelStore.clear() }
            }
        }

        fun mountApp() = mount { MasterOfChessStrategyApp(db, storage) }
        fun mount(content: @Composable () -> Unit) {
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent {
                    if (mounted.value) CompositionLocalProvider(LocalViewModelStoreOwner provides storeOwner) {
                        content()
                    }
                }
            }
        }

        fun active(): GoAiSavedMatch? = runBlocking { storage.aiRepository().load() }
        fun aiOwners(): List<GoAiMatchViewModel> = writers.snapshot().filterIsInstance<GoAiMatchViewModel>()

        fun capture(label: String) {
            compose.waitForIdle()
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            try {
                assertTrue("Production app uses its landscape window", image.width > image.height)
                File(pictures, "$label.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { image.recycle() }
        }

        fun close() {
            compose.activityRule.scenario.onActivity { activity ->
                mounted.value = false
                activity.setContent {}
            }
            compose.waitForIdle()
            var receipts = emptyList<Deferred<Unit>>()
            var jobs = emptyList<Job>()
            // Seal and clear on Main. Await all separately owned Native cleanup before DB close.
            compose.activityRule.scenario.onActivity { activity ->
                val owners = writers.snapshot()
                jobs = owners.mapNotNull { it.viewModelScope.coroutineContext[Job] }
                receipts = owners.filterIsInstance<LocalDataWriterRetirement>().map { it.beginRetirement() }
                store.clear()
                activity.viewModelStore.clear()
            }
            runBlocking { withTimeout(60_000) { receipts.awaitAll(); jobs.joinAll() } }
            assertTrue(writers.snapshot().isEmpty())
            val name = compose.activity.ownedDatabaseName
            val legacy = compose.activity.ownedLegacyDirectory
            compose.activityRule.scenario.close()
            GoLocalDataCheckActivity.closeOwnedDatabase(name)
            assertTrue(InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(name))
            assertTrue(legacy.listFiles()!!.isEmpty())
            assertTrue(legacy.delete())
        }
    }

    private fun withOwnedApp(completedLessons: Int, useActivityStore: Boolean = false, block: (Fixture) -> Unit) {
        val fixture = Fixture(completedLessons, useActivityStore)
        try { block(fixture) } finally { fixture.close() }
    }
}
