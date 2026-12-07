package com.masterofchessstrategy.games.lanzhou_mahjong

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongMeld
import com.masterofchessstrategy.engine.LanzhouMahjongMeldKind
import com.masterofchessstrategy.engine.LanzhouMahjongOutcomeView
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.engine.LanzhouMahjongSeatView
import com.masterofchessstrategy.engine.NativeLanzhouMahjongSession
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanzhouMahjongTableScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun separateWinDeclarationAppearsOnlyAtTheViewersUnansweredWindowWithoutALegalWin() {
        val win = LanzhouMahjongAction(LanzhouMahjongActionKind.WIN)
        val discard = LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 0)
        val pass = LanzhouMahjongAction(LanzhouMahjongActionKind.PASS)
        var view by mutableStateOf(tableView())
        var actions by mutableStateOf(listOf(discard, win))
        composeRule.setContent {
            MaterialTheme {
                LanzhouMahjongTableScreen(view, 0, actions, null, onAction = {}, onBack = {}, onRestart = {}, onDeclareWin = {})
            }
        }
        val declaration = composeRule.onNodeWithTag("lanzhou_mahjong_declare_win")
        composeRule.onNodeWithTag("lanzhou_mahjong_action_${win.kind.code}_${win.tile}").assertExists()
        declaration.assertDoesNotExist()
        composeRule.runOnIdle { actions = listOf(discard) }
        declaration.performScrollTo().assertIsEnabled()

        composeRule.runOnIdle { view = view.copy(currentSeat = 1); actions = emptyList() }
        declaration.assertDoesNotExist()
        for (phase in listOf(LanzhouMahjongPhase.CLAIM, LanzhouMahjongPhase.ROB_KONG)) {
            composeRule.runOnIdle {
                view = tableView().copy(phase = phase, currentSeat = 1, pendingTile = 5, pendingSeat = 1)
                actions = listOf(pass)
            }
            declaration.performScrollTo().assertIsEnabled()
            composeRule.runOnIdle {
                view = view.copy(seats = view.seats.map { if (it.seat == 0) it.copy(responded = true) else it })
                actions = emptyList()
            }
            declaration.assertDoesNotExist()
            composeRule.runOnIdle { view = tableView().copy(phase = phase, pendingTile = 5, pendingSeat = 0) }
            declaration.assertDoesNotExist()
        }
        composeRule.runOnIdle { view = tableView().copy(phase = LanzhouMahjongPhase.DRAW) }
        declaration.assertDoesNotExist()
    }

    @Test
    fun selectedHandReturnsOnlyItsSuppliedLegalDiscard() {
        val discardFirst = LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 0)
        val discardSecond = LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 1)
        val readyFirst = LanzhouMahjongAction(LanzhouMahjongActionKind.READY_DISCARD, 0)
        val received = mutableListOf<LanzhouMahjongAction>()
        showTable(actions = listOf(discardFirst, discardSecond, readyFirst), onAction = { received += it })

        composeRule.onNodeWithTag("lanzhou_mahjong_discard")
            .performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_0").performClick().assertIsSelected()
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_1").assertIsNotSelected()
        composeRule.onNodeWithText("已选 1万").assertExists()
        composeRule.runOnIdle { assertEquals(0, received.size) }

        composeRule.onNodeWithTag("lanzhou_mahjong_discard").performClick()
        composeRule.runOnIdle {
            assertEquals(1, received.size)
            assertSame(discardFirst, received.single())
        }
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_0").assertIsNotSelected()
        composeRule.onNodeWithTag("lanzhou_mahjong_discard").assertIsNotEnabled()

        composeRule.onNodeWithTag("lanzhou_mahjong_hand_2").performClick().assertIsSelected()
        composeRule.onNodeWithTag("lanzhou_mahjong_ready_discard").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_discard").assertIsEnabled().performClick()
        composeRule.runOnIdle {
            assertEquals(2, received.size)
            assertSame(discardSecond, received.last())
        }
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_4").assertIsNotEnabled()
    }

    @Test
    fun readyDiscardReturnsTheSuppliedActionForTheSelectedTile() {
        val ready = LanzhouMahjongAction(LanzhouMahjongActionKind.READY_DISCARD, 0)
        val received = mutableListOf<LanzhouMahjongAction>()
        showTable(actions = listOf(ready), onAction = { received += it })

        composeRule.onNodeWithTag("lanzhou_mahjong_ready_discard")
            .performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_0").performClick()
        composeRule.onNodeWithTag("lanzhou_mahjong_discard").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_ready_discard").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertSame(ready, received.single()) }
    }

    @Test
    fun failedSaveBlocksActionsNavigationRestartAndOpponentAdvanceUntilRetry() {
        var needsSave by mutableStateOf(false)
        var needsAdvance by mutableStateOf(false)
        var saves = 0
        var advances = 0
        var actions = 0
        val legal = listOf(
            LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 0),
            LanzhouMahjongAction(LanzhouMahjongActionKind.READY_DISCARD, 0),
            LanzhouMahjongAction(LanzhouMahjongActionKind.WIN),
        )
        composeRule.setContent {
            MaterialTheme {
                LanzhouMahjongTableScreen(
                    view = tableView(), viewerSeat = 0, actions = legal, feedback = null,
                    onAction = { actions++ }, onBack = {}, onRestart = {},
                    needsSave = needsSave, needsAdvance = needsAdvance,
                    onRetrySave = { saves++ }, onRetryAdvance = { advances++ },
                )
            }
        }
        composeRule.onNodeWithTag("lanzhou_mahjong_discard").performScrollTo()
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_0").performClick()
        composeRule.runOnIdle {
            needsSave = true
            needsAdvance = true
        }

        composeRule.onNodeWithTag("lanzhou_mahjong_hand_0").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_discard").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_ready_discard").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_action_8_255").assertIsNotEnabled()
        composeRule.onNodeWithText("返回").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("重开").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_retry_advance")
            .performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_retry_save")
            .performScrollTo().assertIsEnabled().performClick()
        composeRule.runOnIdle {
            assertEquals(1, saves)
            assertEquals(0, advances)
            assertEquals(0, actions)
        }
    }

    @Test
    fun busyRoundDisablesHandActionsRestartAndBothRetryButtons() {
        showTable(
            actions = listOf(
                LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 0),
                LanzhouMahjongAction(LanzhouMahjongActionKind.WIN),
            ),
            isBusy = true, needsSave = true, needsAdvance = true,
        )

        composeRule.onNodeWithTag("lanzhou_mahjong_busy").assertExists()
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_0").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_discard").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_action_8_255").assertIsNotEnabled()
        composeRule.onNodeWithText("重开").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_retry_save").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_retry_advance").assertIsNotEnabled()
    }

    @Test
    fun nativeFalseWinShowsAllFourDeltasAndNextDealerAtTheTop() {
        val view = NativeLanzhouMahjongSession(5, 0, 1, 0).use { session ->
            assertEquals(ActionResult.Accepted, session.apply(LanzhouMahjongAction(LanzhouMahjongActionKind.WIN)))
            session.snapshot()
        }
        showTable(view = view)
        val inside = hasAnyAncestor(hasTestTag("lanzhou_mahjong_settlement"))
        composeRule.onNodeWithTag("lanzhou_mahjong_result").assertIsDisplayed().assertTextEquals("我 炸胡")
        composeRule.onNode(inside and hasText("下盘庄家 · 我")).assertIsDisplayed()
        listOf("我 -72", "2号位 +24", "3号位 +24", "4号位 +24").forEach { score ->
            composeRule.onNode(inside and hasText(score)).assertIsDisplayed()
        }
        composeRule.onNodeWithTag("lanzhou_mahjong_restart").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("行牌", substring = true).assertDoesNotExist()
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        File(cache, "lanzhou-mahjong-settlement-qa.png").outputStream().use {
            check(composeRule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test
    fun finishedRoundStartsNextHandOnlyAfterSave() {
        var saving by mutableStateOf(true)
        var restarts = 0
        val finished = tableView().copy(phase = LanzhouMahjongPhase.EXHAUSTIVE_DRAW)
        composeRule.setContent {
            MaterialTheme {
                LanzhouMahjongTableScreen(
                    view = finished, viewerSeat = 0, actions = emptyList(), feedback = null,
                    onAction = {}, onBack = {}, onRestart = { restarts++ }, needsSave = saving,
                    assistance = LanzhouMahjongAssistanceUsage(Difficulty.EASY), canUndo = true,
                )
            }
        }
        composeRule.onNodeWithTag("lanzhou_mahjong_result").assertTextEquals("黄庄")
        composeRule.onNodeWithText("下一盘").assertIsNotEnabled()
        composeRule.runOnIdle { assertEquals(0, restarts); saving = false }
        composeRule.onNodeWithTag("lanzhou_mahjong_undo").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_hint").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("下一盘").performScrollTo()
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        File(cache, "lanzhou-mahjong-finality-qa.png").outputStream().use {
            check(composeRule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        composeRule.onNodeWithText("下一盘").assertIsEnabled().performClick()
        composeRule.onNodeWithText("重开当前对局？").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, restarts) }
    }

    @Test
    fun processingRoundBlocksLeavingUntilCompleted() {
        var busy by mutableStateOf(true)
        var exits = 0
        composeRule.setContent {
            MaterialTheme {
                LanzhouMahjongTableScreen(view = tableView(), viewerSeat = 0,
                    actions = emptyList(), feedback = null, onAction = {},
                    onBack = { exits++ }, onRestart = {}, isBusy = busy)
            }
        }
        composeRule.onNodeWithText("返回").assertIsNotEnabled()
        composeRule.runOnIdle { busy = false }
        composeRule.onNodeWithText("返回").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    fun opponentAdvanceFailureAllowsRetryWhileBlockingLocalActions() {
        var advances = 0
        showTable(
            actions = listOf(LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 0)),
            needsAdvance = true, onRetryAdvance = { advances++ },
        )

        composeRule.onNodeWithTag("lanzhou_mahjong_hand_0").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_discard").assertIsNotEnabled()
        composeRule.onNodeWithText("对手操作暂停，请重试").assertExists()
        composeRule.onNodeWithTag("lanzhou_mahjong_retry_advance")
            .performScrollTo().assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(1, advances) }
    }

    @Test
    fun opponentConcealedKongSentinelRendersWithoutExposingTiles() {
        val view = tableView()
        val seats = view.seats.toMutableList()
        // Even an overfilled input view must not make an opponent's hand face up.
        seats[1] = seats[1].copy(
            melds = listOf(LanzhouMahjongMeld(LanzhouMahjongMeldKind.CONCEALED_KONG, -1, 1)),
            concealedTiles = List(10) { 26 },
        )
        showTable(view = view.copy(seats = seats))

        composeRule.onNodeWithTag(LANZHOU_MAHJONG_TABLE_TAG).assertExists()
        composeRule.onNodeWithText("碰杠 暗杠").assertExists()
        composeRule.onNodeWithText("9筒", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_13").assertExists()
        composeRule.onNodeWithTag("lanzhou_mahjong_hand_14").assertDoesNotExist()
    }

    @Test
    fun assistanceCallbacksDoNotApplySuggestedActionsAndShowRemainingCounts() {
        var hints = 0
        var undos = 0
        var actions = 0
        val legal = LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 0)
        composeRule.setContent {
            MaterialTheme {
                LanzhouMahjongTableScreen(tableView(), 0, listOf(legal), null,
                    onAction = { actions++ }, onBack = {}, onRestart = {},
                    assistance = LanzhouMahjongAssistanceUsage(Difficulty.MEDIUM, 1, 2),
                    canUndo = true, onHint = { hints++ }, onUndo = { undos++ },
                    hint = LanzhouMahjongHint(listOf(legal), "建议保留对子", listOf(4)))
            }
        }
        composeRule.onNodeWithText("悔棋 · 余2").performScrollTo().performClick()
        composeRule.onNodeWithText("提示 · 余1").performScrollTo().performClick()
        composeRule.onNodeWithTag("lanzhou_mahjong_hint_result").performScrollTo().assertExists()
        composeRule.onNodeWithText("等张：5万").assertExists()
        composeRule.runOnIdle {
            assertEquals(1, hints)
            assertEquals(1, undos)
            assertEquals(0, actions)
        }
    }

    @Test
    fun assistanceButtonsBlockExhaustedQuotasSavingAndBusyWork() {
        var usage by mutableStateOf(LanzhouMahjongAssistanceUsage(Difficulty.HARD, 1, 1))
        var saving by mutableStateOf(false)
        var busy by mutableStateOf(false)
        composeRule.setContent {
            MaterialTheme {
                LanzhouMahjongTableScreen(tableView(), 0,
                    listOf(LanzhouMahjongAction(LanzhouMahjongActionKind.DISCARD, 0)), null,
                    onAction = {}, onBack = {}, onRestart = {},
                    assistance = usage, canUndo = true, needsSave = saving, isBusy = busy)
            }
        }
        composeRule.onNodeWithTag("lanzhou_mahjong_undo").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_hint").assertIsNotEnabled()
        composeRule.runOnIdle {
            usage = LanzhouMahjongAssistanceUsage(Difficulty.MEDIUM)
            saving = true
        }
        composeRule.onNodeWithTag("lanzhou_mahjong_undo").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_hint").assertIsNotEnabled()
        composeRule.runOnIdle { saving = false; busy = true }
        composeRule.onNodeWithTag("lanzhou_mahjong_undo").assertIsNotEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_hint").assertIsNotEnabled()
        composeRule.runOnIdle { busy = false }
        composeRule.onNodeWithTag("lanzhou_mahjong_undo").assertIsEnabled()
        composeRule.onNodeWithTag("lanzhou_mahjong_hint").assertIsEnabled()
    }

    private fun showTable(
        view: LanzhouMahjongPublicView = tableView(),
        actions: List<LanzhouMahjongAction> = emptyList(),
        onAction: (LanzhouMahjongAction) -> Unit = {},
        isBusy: Boolean = false,
        needsSave: Boolean = false,
        needsAdvance: Boolean = false,
        onRetryAdvance: () -> Unit = {},
    ) {
        composeRule.setContent {
            MaterialTheme {
                LanzhouMahjongTableScreen(
                    view = view, viewerSeat = 0, actions = actions, feedback = null,
                    onAction = onAction, onBack = {}, onRestart = {},
                    isBusy = isBusy, needsSave = needsSave, needsAdvance = needsAdvance,
                    onRetryAdvance = onRetryAdvance,
                )
            }
        }
    }

    private fun tableView(): LanzhouMahjongPublicView {
        val hand = listOf(0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 8, 8)
        return LanzhouMahjongPublicView(
            phase = LanzhouMahjongPhase.DISCARD, currentSeat = 0, dealerSeat = 0,
            wallRemaining = 55, pendingTile = null, pendingSeat = null,
            outcome = LanzhouMahjongOutcomeView(
                winnerSeat = null, payerSeat = null, nextDealer = 0,
                falseWin = false, sevenPairs = false, ready = false, kongDraw = false,
                lastTile = false,
            ),
            seats = List(4) { seat ->
                LanzhouMahjongSeatView(
                    seat = seat, concealedCount = if (seat == 0) hand.size else 13,
                    ready = false, responded = false, melds = emptyList(), discards = emptyList(),
                    concealedTiles = if (seat == 0) hand else emptyList(),
                )
            },
            netScores = List(4) { 0L },
        )
    }
}
