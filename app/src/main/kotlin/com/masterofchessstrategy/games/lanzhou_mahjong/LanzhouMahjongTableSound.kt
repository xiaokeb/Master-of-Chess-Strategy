package com.masterofchessstrategy.games.lanzhou_mahjong

import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.engine.LanzhouMahjongPublicView
import com.masterofchessstrategy.game.ChineseChessSoundCue

/** The host calls this only for a newly acknowledged terminal checkpoint. */
internal fun lanzhouMahjongResultSound(
    view: LanzhouMahjongPublicView,
    viewerSeat: Int,
): ChineseChessSoundCue = when {
    view.phase == LanzhouMahjongPhase.EXHAUSTIVE_DRAW -> ChineseChessSoundCue.DRAW
    view.outcome.winnerSeat == viewerSeat && !view.outcome.falseWin -> ChineseChessSoundCue.VICTORY
    else -> ChineseChessSoundCue.DEFEAT
}

internal fun lanzhouMahjongActionSound(kind: LanzhouMahjongActionKind): ChineseChessSoundCue? = when (kind) {
    LanzhouMahjongActionKind.DISCARD, LanzhouMahjongActionKind.READY_DISCARD -> ChineseChessSoundCue.MOVE
    LanzhouMahjongActionKind.PUNG, LanzhouMahjongActionKind.EXPOSED_KONG,
    LanzhouMahjongActionKind.CONCEALED_KONG, LanzhouMahjongActionKind.ADDED_KONG -> ChineseChessSoundCue.CAPTURE
    else -> null
}
