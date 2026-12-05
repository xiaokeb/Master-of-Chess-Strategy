package com.masterofchessstrategy.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.engine.ChineseChessNaturalLimitReview
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import com.masterofchessstrategy.game.ChineseChessFeedback
import com.masterofchessstrategy.game.ChineseChessGameViewModel
import com.masterofchessstrategy.game.ChineseChessGameUiState
import com.masterofchessstrategy.game.preparedNaturalLimitGame
import com.masterofchessstrategy.ui.theme.MocsAppWindow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChineseChessNaturalLimitScreenTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before fun enterLandscape() {
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        composeRule.waitUntil(15_000) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    }

    @Test
    fun claimRequiresConfirmationAndShowsReviewedCount() {
        var claims = 0
        composeRule.setContent {
            MocsAppWindow {
                ChineseChessGameScreen(
                    state = ChineseChessGameUiState(
                        naturalLimitReview = ChineseChessNaturalLimitReview(
                            noCapturePlies = 122,
                            recordedPlies = 122,
                            claimantChecks = 11,
                            effectivePlies = 120,
                            completeRecord = true,
                            eligible = true,
                        ),
                        canClaimNaturalLimit = true,
                    ),
                    onSquareTap = {}, onUndo = {}, onHint = {}, onResign = {},
                    onRestart = {}, onBack = {}, onNaturalLimitClaim = { claims++ },
                )
            }
        }

        val claimButton = composeRule.onNodeWithTag(NATURAL_LIMIT_BUTTON_TAG)
        claimButton.performScrollTo().assertIsEnabled().performClick()
        composeRule.onNodeWithText("当前可计 120 / 120 个半回合。").assertIsDisplayed()
        screenshot("mocs-natural-limit-dialog.png")
        composeRule.onNodeWithText("取消").assertIsDisplayed().performClick()
        assertEquals(0, claims)

        claimButton.performScrollTo().performClick()
        composeRule.onNodeWithText("确认申请").assertIsDisplayed().performClick()
        assertEquals(1, claims)
    }

    @Test
    fun incompleteRecordCannotOpenClaimConfirmation() {
        composeRule.setContent {
            MocsAppWindow {
                ChineseChessGameScreen(
                    state = ChineseChessGameUiState(
                        naturalLimitReview = ChineseChessNaturalLimitReview(
                            noCapturePlies = 120,
                            recordedPlies = 1,
                            claimantChecks = 0,
                            effectivePlies = 120,
                            completeRecord = false,
                            eligible = false,
                        ),
                    ),
                    onSquareTap = {}, onUndo = {}, onHint = {}, onResign = {},
                    onRestart = {}, onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag(NATURAL_LIMIT_BUTTON_TAG)
            .performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("申请自然限着审核？").assertDoesNotExist()
    }

    @Test
    fun nativeLongGameClaimSettlesDrawInRealViewModelAndScreen() {
        preparedNaturalLimitGame().use { engine ->
            val game = ChineseChessGameViewModel(engineFactory = { engine })
            assertEquals(120, game.uiState.naturalLimitReview?.effectivePlies)
            assertEquals(true, game.uiState.canClaimNaturalLimit)
            composeRule.setContent {
                MocsAppWindow {
                    ChineseChessGameScreen(
                        state = game.uiState,
                        onSquareTap = game::onSquareTap,
                        onUndo = game::undo,
                        onHint = game::requestHint,
                        onResign = game::resign,
                        onRestart = game::restart,
                        onBack = {},
                        onNaturalLimitClaim = game::claimNaturalLimit,
                    )
                }
            }
            composeRule.onNodeWithTag(NATURAL_LIMIT_BUTTON_TAG)
                .performScrollTo().assertIsEnabled().performClick()
            composeRule.onNodeWithText("确认申请").assertIsDisplayed().performClick()
            composeRule.runOnIdle { assertEquals(GameResult.DRAW, game.uiState.result) }
            composeRule.onNodeWithText("自然限着申请审核属实，本局判和。")
                .performScrollTo().assertExists()
            composeRule.onNodeWithText("棋局已经结束，请重开。")
                .performScrollTo().assertExists()
            composeRule.onNodeWithTag(NATURAL_LIMIT_BUTTON_TAG)
                .performScrollTo().assertIsNotEnabled()
            screenshot("mocs-natural-limit-draw.png")
        }
    }

    @Test
    fun nativeFalseClaimsDeductClockAndSecondClaimLoses() {
        var now = 1_000L
        NativeChineseChessEngine().use { engine ->
            val game = ChineseChessGameViewModel(
                nowEpochMillis = { now },
                initialTimeControlMinutes = 10,
                clockTickIntervalMillis = null,
                engineFactory = { engine },
            )
            assertEquals(true, game.uiState.canClaimNaturalLimit)
            now += 10_000L
            game.claimNaturalLimit()
            assertEquals(290_000L, game.uiState.redRemainingMillis)
            assertEquals(GameResult.ONGOING, game.uiState.result)
            assertEquals(ChineseChessFeedback.NATURAL_LIMIT_FALSE_CLAIM, game.uiState.feedback)

            game.claimNaturalLimit()
            assertEquals(GameResult.SECOND_PLAYER_WIN, game.uiState.result)
            assertEquals(ChineseChessFeedback.NATURAL_LIMIT_SECOND_FALSE_CLAIM, game.uiState.feedback)
            assertEquals(GameResult.SECOND_PLAYER_WIN, engine.gameResult())
        }
    }

    private fun screenshot(name: String) {
        composeRule.waitForIdle()
        ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(
                "screencap -p /data/local/tmp/$name",
            ),
        ).use { it.readBytes() }
    }
}
