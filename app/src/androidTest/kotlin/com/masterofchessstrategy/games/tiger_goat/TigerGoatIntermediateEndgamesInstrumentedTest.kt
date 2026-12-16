package com.masterofchessstrategy.games.tiger_goat

import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatActionKind.CAPTURE
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatOutcome
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatPhase
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatSession
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatIntermediateEndgameSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TigerGoatIntermediateEndgamesInstrumentedTest {
    @Test fun bothSeedsAreReachableFromTheStandardOpening() {
        for (proof in proofs) {
            NativeTigerGoatSession().use { session ->
                val standardOpening = session.snapshot()
                assertTrue(proof.seed.id, session.restore(proof.openingReplay.hexToByteArray()))
                val reached = session.snapshot()
                assertTrue(reached.actionCount > 0)
                repeat(reached.actionCount) { assertTrue(session.undo()) }
                assertEquals(proof.seed.id, standardOpening, session.snapshot())
                assertTrue(proof.seed.id, session.restore(proof.seed.seed.hexToByteArray()))
                assertEquals(proof.seed.id, reached.copy(actionCount = 0), session.snapshot())
            }
        }
    }

    @Test fun allNativeBranchesHaveExactlyOneWinningLinePerSeed() {
        for (proof in proofs) {
            NativeTigerGoatSession().use { session ->
                assertTrue(proof.seed.id, session.restore(proof.seed.seed.hexToByteArray()))
                val start = session.snapshot()
                assertEquals(TigerGoatPhase.PLAY, start.phase)
                assertEquals(TigerGoatOutcome.ONGOING, start.outcome)
                assertEquals(1, start.side)
                assertEquals(0, start.reserve)
                assertEquals(0, start.actionCount)
                assertEquals(proof.seed.maxActions + 7, start.board.count { it == 2 })
                assertTrue(session.legalActions().count { it.kind == CAPTURE } > 1)

                val solutions = winningLines(session, proof.seed.maxActions)
                assertEquals(proof.seed.id, listOf(proof.solution), solutions)
                assertEquals(start, session.snapshot())
                assertTrue(winningLines(session, proof.seed.maxActions - 1).isEmpty())

                var branchedMidChain = false
                for (action in proof.solution) {
                    if (session.snapshot().phase == TigerGoatPhase.CAPTURE_CHAIN) {
                        branchedMidChain = branchedMidChain || session.legalActions().count { it.kind == CAPTURE } > 1
                    }
                    assertEquals(0, session.apply(action))
                }
                assertTrue(branchedMidChain)
                val win = session.snapshot()
                assertEquals(TigerGoatOutcome.TIGER_WINS, win.outcome)
                assertEquals(7, win.board.count { it == 2 })
            }
        }
    }

    private fun winningLines(session: TigerGoatSession, remaining: Int): List<List<TigerGoatAction>> {
        val state = session.snapshot()
        if (state.outcome == TigerGoatOutcome.TIGER_WINS) return listOf(emptyList())
        if (remaining == 0 || state.side != 1 || state.outcome != TigerGoatOutcome.ONGOING) return emptyList()
        return session.legalActions().flatMap { action ->
            assertEquals(0, session.apply(action))
            try {
                winningLines(session, remaining - 1).map { listOf(action) + it }
            } finally {
                assertTrue(session.undo())
            }
        }
    }

    private data class Proof(
        val seed: TigerGoatIntermediateEndgameSeed,
        val openingReplay: String,
        val solution: List<TigerGoatAction>,
    )

    private val proofs = listOf(
        Proof(
            TigerGoatIntermediateEndgameSeed.TRIPLE_CAPTURE,
            "4d4f4354020100010e00000000000000020202000102000201000202020000000000000000000000" +
                "000000000000004700000bff01ff02030e0c030c1601ff1a02161501ff0c03150b030b0103010303" +
                "030d030d1701ff2202171801ff11030a1d01ff0f021d1e01ff1c02181301ff0d02130e01ff20020e" +
                "1301ff0602130e01ff14020e1301ff0e02131201ff1303121001ff12021e1d021318021d1a021211" +
                "021a0a02181202101502060b021510020706020a05020f0a02100f020600020506020a1b02060702" +
                "221f020f10021b0a031006021c1902060502141503050f020001020706022023020f10021f200206" +
                "0702190a02100b020a10020b06020e1f020702020c076e32b3c4",
            listOf(TigerGoatAction(CAPTURE, 2, 12), TigerGoatAction(CAPTURE, 12, 22), TigerGoatAction(CAPTURE, 22, 20)),
        ),
        Proof(
            TigerGoatIntermediateEndgameSeed.QUADRUPLE_CAPTURE,
            "4d4f4354020100010e00000000000000020202000102000201000202020000000000000000000000" +
                "000000000000002400000dff01ff23030a0c030c1601ff1702161501ff0c03150b030b0d030d0301" +
                "ff22020e0d01ff1e020d0c01ff0d030c0201ff0502030401ff0e02020301ff0b02030201ff110202" +
                "0101ff1b02010001ff0203000a030a0c030c1603161801ff1f02040901ff1c021817020d08133774" +
                "af",
            listOf(TigerGoatAction(CAPTURE, 23, 13), TigerGoatAction(CAPTURE, 13, 3),
                TigerGoatAction(CAPTURE, 3, 1), TigerGoatAction(CAPTURE, 1, 11)),
        ),
    )
}
