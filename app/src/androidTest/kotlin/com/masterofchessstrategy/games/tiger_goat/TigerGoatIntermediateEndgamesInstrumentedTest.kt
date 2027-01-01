package com.masterofchessstrategy.games.tiger_goat

import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatAction
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatActionKind.CAPTURE
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatOutcome
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatPhase
import com.masterofchessstrategy.engine.games.tiger_goat.TigerGoatSession
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatIntermediateEndgameSeed
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgamePuzzle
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

    @Test fun advancedChainsReplayFromOpeningAndHaveOneWinningLine() {
        for ((level, points, replay) in advancedChains) {
            NativeTigerGoatSession().use { session ->
                val opening = session.snapshot()
                assertTrue(level.id, session.restore(replay.hexToByteArray()))
                val reached = session.snapshot()
                repeat(reached.actionCount) { assertTrue(session.undo()) }
                assertEquals(opening, session.snapshot())
                assertTrue(session.restore(level.open().use { it.serialize() }))
                val initial = session.snapshot()
                assertEquals(level.id, reached.copy(actionCount = 0), initial)
                assertEquals(level.maxActions + 7, initial.board.count { it == 2 })
                val solution = points.zipWithNext { a, b -> TigerGoatAction(CAPTURE, a, b) }
                assertEquals(level.maxActions, solution.size)
                // 同回合枚举包括走步、提前结束和所有短于目标的胜法。
                assertEquals(level.id, listOf(solution), winningLines(session, level.maxActions))
                assertEquals(initial, session.snapshot())
                var fork = false
                solution.forEach { action ->
                    if (session.legalActions().count { it.kind == CAPTURE } > 1) fork = true
                    assertEquals(0, session.apply(action))
                }
                assertTrue(level.id, fork)
                assertEquals(TigerGoatOutcome.TIGER_WINS, session.snapshot().outcome)
                assertEquals(7, session.snapshot().board.count { it == 2 })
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


internal data class ChainCase(val level: TigerGoatEndgamePuzzle, val points: List<Int>, val replay: String)

// 标准开局到各题的合法前序，仅供仪器测试重放。
internal val advancedChains = listOf(
    ChainCase(TigerGoatEndgamePuzzle.TWIN_FORK, listOf(3, 13, 23, 21, 11, 1),
        "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000000000" +
            "00008b000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c030c" +
            "0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e0901ff" +
            "1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b022320021b0a020e" +
            "0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100020e130218" +
            "1202130e021218020e0902181302090e020403020e0902131202090402171802040902202102090e02060a020e" +
            "09020f1402090e021a1d02232002000102202302191a020e2002121302201f020c0b021f2002111202201f020d" +
            "0c02232002010002200e022120020e09020a19031f2102121602090e021312020e0d020001030d1704ffff0207" +
            "0602212002140f02201f02080d021712020308021217020c12021f2002100c03171502221f02200e021a0a0215" +
            "16020a10021615020207020e09021f22021514020d0e03140a04ffff021016030a0004ffff021d1a030002021a" +
            "1d020203020b1003091304ffff02191a7eb29b69"),
    ChainCase(TigerGoatEndgamePuzzle.MOUNTAIN_DROP, listOf(35, 14, 24, 22, 12, 10),
        "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000000000" +
            "000081000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c030c" +
            "0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e0901ff" +
            "1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b022320021b0a020e" +
            "0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100020e130218" +
            "1202130e021218020e0902181302090e020403020e0902221f022322020f1402090e02100b030e230203040223" +
            "20022423032224020d12022021020b1002212002100b02242302130e022322021a0a03200d04ffff02191a030d" +
            "0304ffff02060102030802171803080604ffff020408020607021216022223020006030709021a1902090e0214" +
            "15020e1302161702232402020702130e020600020e0d020102020d0802191c03080604ffff021813020607020a" +
            "06020708020001022423021f0e020803020e20020304020600020403020c10a1011d0d"),
    ChainCase(TigerGoatEndgamePuzzle.SIX_JUMPS, listOf(22, 20, 10, 0, 2, 12, 14),
        "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000000000" +
            "000075000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c030c" +
            "0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e0901ff" +
            "1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b022320021b0a020e" +
            "0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100020e130218" +
            "1202130e021218020e0902181302090e020403020e09020c0b03230e04ffff02070c030e1804ffff020f140318" +
            "16021a1b030907021112021617020c1102070c02121603171502030402151602190a030c0e021112020e0d0212" +
            "13021615022421020d12020403021217021b1e021712021e1b021516021b1a02121702130e021615020a190215" +
            "16020e0d02161502060702151602020602161502100f02151002141502101102000102111602030843b7c1e8"),
    ChainCase(TigerGoatEndgamePuzzle.SEVEN_JUMPS, listOf(14, 4, 2, 0, 10, 12, 22, 24),
        "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000000000" +
            "00008a000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c030c" +
            "0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e0901ff" +
            "1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b022320021b0a020e" +
            "0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100020e130218" +
            "1202130e021218020e0902181302090e020403020e0902202102090e02221f030e1804ffff021a1b0218130211" +
            "1203131102191a021116021014031618021f2003230e021415021817020804020e20020408021718020f100220" +
            "1f020304021817022423021716020001021611021b0a021112020a0b021f20021a1b0212130204090213180221" +
            "0e02201f020203021f20021014021813020c1202131802121602181702010002201f021610021716020e20031f" +
            "2102060202161702080c021712021b1a021213022324021318020206021817020601021718020c110218130200" +
            "06022120020d1202130e021217375f6ef5"),
    ChainCase(TigerGoatEndgamePuzzle.EIGHT_JUMPS, listOf(12, 14, 24, 22, 20, 10, 0, 2, 4),
        "4d4f4354020100010e000000000000000202020001020002010002020200000000000000000000000000000000" +
            "00005c000008ff01ff18020e0901ff16020a1a01ff08021a1901ff0202191a01ff19021a0a01ff01030a0c030c" +
            "0e01ff04020e2001ff1f02090e01ff23020e1301ff1e02200e01ff17020e0901ff0f02090e01ff22020e0901ff" +
            "1b02130e021b0a020e1302232402090e020a05020e2002110c02202302161502130e021e1b022320021b0a020e" +
            "0d021516022023021f20020d0e020c0d020e1302120c02130e021611020e09020a1a02090e020100020e130218" +
            "1202130e021218020e0902181302090e020403020e0902201f020904021f0e022320020e0902201f0200010304" +
            "0e04ffff022223020e0902101502090402080903040e04ffff020708020e0902111203090704ffff0212160307" +
            "1102161202110c020208543b747d"),
)
