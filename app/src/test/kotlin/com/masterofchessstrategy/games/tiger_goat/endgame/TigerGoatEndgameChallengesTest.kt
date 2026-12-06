package com.masterofchessstrategy.games.tiger_goat.endgame

import org.junit.Assert.assertEquals
import org.junit.Test

class TigerGoatEndgameChallengesTest {
    private val first = TigerGoatEndgamePuzzle.FINAL_CAPTURE
    private val second = TigerGoatEndgamePuzzle.CLOSE_ESCAPE
    private val third = TigerGoatEndgamePuzzle.TURNING_DOUBLE_CAPTURE

    @Test fun catalogsKeepMainlineOrderAndMembership() {
        assertEquals(listOf(first, second, third), TigerGoatEndgameChallenges.catalog(null))
        val tiger = TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.TIGER_CAPTURE)
        assertEquals(listOf(first, third), tiger)
        assertEquals(listOf(1, 3), tiger.map { it.ordinal + 1 })
        assertEquals(listOf(second), TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.GOAT_BLOCKADE))
    }

    @Test fun randomPoolIntersectsThemeAndUnlocksWithoutDroppingCompletedPuzzles() {
        val all = TigerGoatEndgameChallenges.catalog(null)
        val tiger = TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.TIGER_CAPTURE)
        val goat = TigerGoatEndgameChallenges.catalog(TigerGoatEndgameTheme.GOAT_BLOCKADE)
        assertEquals(listOf(first), TigerGoatEndgameChallenges.randomPool(all, TigerGoatEndgameProgress()))
        assertEquals(emptyList<TigerGoatEndgamePuzzle>(), TigerGoatEndgameChallenges.randomPool(goat, TigerGoatEndgameProgress()))
        assertEquals(listOf(first), TigerGoatEndgameChallenges.randomPool(tiger, TigerGoatEndgameProgress(1)))
        assertEquals(listOf(second), TigerGoatEndgameChallenges.randomPool(goat, TigerGoatEndgameProgress(1)))
        assertEquals(listOf(first, third), TigerGoatEndgameChallenges.randomPool(tiger, TigerGoatEndgameProgress(2)))
        assertEquals(listOf(first, second, third), TigerGoatEndgameChallenges.randomPool(all, TigerGoatEndgameProgress(3)))
    }
}
