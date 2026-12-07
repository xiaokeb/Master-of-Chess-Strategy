package com.masterofchessstrategy.games.lanzhou_mahjong

import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView

internal val LanzhouMahjongPublicView.isFinished: Boolean
    get() = phase == LanzhouMahjongPhase.WON || phase == LanzhouMahjongPhase.EXHAUSTIVE_DRAW

/** A player can explicitly declare in a valid response window even when the hand cannot win. */
internal fun LanzhouMahjongPublicView.canDeclareWinWithoutValidHand(
    viewerSeat: Int,
    actions: List<LanzhouMahjongAction>,
): Boolean {
    if (actions.any { it.kind == LanzhouMahjongActionKind.WIN }) return false
    return when (phase) {
        LanzhouMahjongPhase.DISCARD -> currentSeat == viewerSeat
        LanzhouMahjongPhase.CLAIM, LanzhouMahjongPhase.ROB_KONG ->
            pendingSeat != null && pendingSeat != viewerSeat && !seats[viewerSeat].responded
        else -> false
    }
}

/** Only controlled public views enter UI state; complete native history stays in the host. */
internal data class LanzhouMahjongTableState(
    val view: LanzhouMahjongPublicView,
    val viewerSeat: Int,
    val actions: List<LanzhouMahjongAction>,
    val feedback: String? = null,
    val isBusy: Boolean = false,
    val needsSave: Boolean = false,
    val needsAdvance: Boolean = false,
    val assistance: LanzhouMahjongAssistanceUsage? = null,
    val canUndo: Boolean = false,
    val hint: LanzhouMahjongHint? = null,
    val blocked: Boolean = false,
)
