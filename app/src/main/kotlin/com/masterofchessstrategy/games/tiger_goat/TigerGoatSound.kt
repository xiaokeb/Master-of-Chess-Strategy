package com.masterofchessstrategy.games.tiger_goat

import com.masterofchessstrategy.game.ChineseChessSoundCue

/** The opening removal counts toward captured sheep but uses the opening move cue. */
internal fun tigerGoatSound(before: TigerGoatSnapshot, after: TigerGoatSnapshot, humanSide: Int? = null): ChineseChessSoundCue? = when {
    before.winner == TigerGoatWinner.NONE && after.winner != TigerGoatWinner.NONE -> {
        val winner = if (after.winner == TigerGoatWinner.TIGER) 1 else 2
        if (humanSide == null || humanSide == winner) ChineseChessSoundCue.VICTORY else ChineseChessSoundCue.DEFEAT
    }
    before.phase != TigerGoatPhase.OPENING_REMOVAL && after.captured > before.captured -> ChineseChessSoundCue.CAPTURE
    after.pieces != before.pieces -> ChineseChessSoundCue.MOVE
    else -> null
}
