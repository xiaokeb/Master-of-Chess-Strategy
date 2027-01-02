package com.masterofchessstrategy.games.competition_mahjong.challenge

import com.masterofchessstrategy.engine.CompetitionMahjongAction
import com.masterofchessstrategy.engine.CompetitionMahjongFanView
import com.masterofchessstrategy.engine.CompetitionMahjongMeldKind
import com.masterofchessstrategy.engine.CompetitionMahjongPublicView
import com.masterofchessstrategy.engine.CompetitionMahjongRoundActionKind
import com.masterofchessstrategy.engine.CompetitionMahjongRoundPhase
import com.masterofchessstrategy.engine.CompetitionMahjongScoring
import com.masterofchessstrategy.engine.NativeCompetitionMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

/** Verifies a fixed local-seat puzzle and returns its visible hand. */
internal object CompetitionMahjongPracticePosition {
    const val PUZZLE_ID = "live-seven-pairs"
    const val DISCARD_PUZZLE_ID = "discard-for-seven-pairs"
    const val ORPHANS_DISCARD_ID = "discard-for-thirteen-orphans"
    const val PURE_STRAIGHT_DISCARD_ID = "discard-for-pure-straight"
    const val MIXED_TRIPLE_CHOW_DISCARD_ID = "discard-for-mixed-triple-chow"
    const val FULL_FLUSH_DISCARD_ID = "discard-for-full-flush"
    const val MIXED_STRAIGHT_DISCARD_ID = "discard-for-mixed-straight"
    const val REVERSIBLE_DISCARD_ID = "discard-for-reversible-tiles"
    const val ALL_TYPES_DISCARD_ID = "discard-for-all-types"
    const val TRIPLE_PUNG_DISCARD_ID = "discard-for-triple-pung"
    const val FLOWER_REPLACEMENT_ID = "self-draw-after-two-flowers"
    const val FOUR_CONCEALED_CLAIM_ID = "claim-four-concealed-pungs"
    const val WRONG_TILE_ID = "false-win-wrong-tile"
    const val NOT_READY_ID = "false-win-not-ready"
    const val BELOW_MINIMUM_ID = "false-win-below-eight"
    const val ROB_KONG_ID = "respond-to-an-added-kong"
    const val ROB_KONG_TILE = 31
    const val ROB_KONG_PAYER = 1
    private const val ROB_KONG_VIEWER = 2
    const val LAST_WALL_CLAIM_ID = "claim-final-wall-discard"
    const val LAST_WALL_SELF_DRAW_ID = "live-final-wall-self-draw"
    const val LAST_WALL_TILE = 27
    const val LAST_WALL_PAYER = 3
    const val CHICKEN_ID = "open-hand-no-other-fan"
    const val MELDED_ID = "four-open-sets-claim"
    const val EDGE_CLAIM_ID = "open-claim-edge"
    const val CLOSED_CLAIM_ID = "open-claim-middle"
    const val PAIR_CLAIM_ID = "open-claim-pair"

    const val MULTI_EDGE_ID = "open-claim-multi-edge"
    const val MULTI_MIDDLE_ID = "open-claim-multi-middle"
    const val MULTI_PAIR_ID = "open-claim-multi-pair"

    // 多面听没有独听番，单独使用选项标识，避免混入正式番种编号。
    enum class WaitKind(val key: String, val label: String, val fan: Int?) {
        EDGE("77", "边张", 77), MIDDLE("78", "嵌张", 78), PAIR("79", "单钓", 79),
        MULTIPLE("multi", "多面听", null),
    }

    fun waitKind(id: String): WaitKind? = when (id) {
        EDGE_CLAIM_ID -> WaitKind.EDGE
        CLOSED_CLAIM_ID -> WaitKind.MIDDLE
        PAIR_CLAIM_ID -> WaitKind.PAIR
        MULTI_EDGE_ID, MULTI_MIDDLE_ID, MULTI_PAIR_ID -> WaitKind.MULTIPLE
        else -> null
    }

    fun openClaimTile(id: String): Int? = when (id) {
        CHICKEN_ID -> 23
        MELDED_ID -> 28
        EDGE_CLAIM_ID, MULTI_EDGE_ID -> 6
        CLOSED_CLAIM_ID, MULTI_MIDDLE_ID -> 7
        PAIR_CLAIM_ID -> 27
        MULTI_PAIR_ID -> 8
        else -> null
    }
    const val MIXED_TRIPLE_KONG_ID = "mixed-triple-kong-draw"
    const val MIXED_FOUR_KONG_ID = "mixed-four-kong-draw"
    const val TRIPLE_KONG_ID = "triple-concealed-kong-draw"
    const val FOUR_KONG_ID = "four-concealed-kong-draw"
    const val DOUBLE_KONG_ID = "double-concealed-kong-draw"
    const val CONCEALED_KONG_DRAW_ID = "self-draw-after-concealed-kong"
    const val EXPOSED_KONG_DRAW_ID = "self-draw-after-exposed-kong"
    const val ADDED_KONG_DRAW_ID = "self-draw-after-added-kong"
    const val PUNG_PRIORITY_ID = "pung-outranks-chow"
    const val PUNG_PRIORITY_TILE = 1
    const val WIN_PRIORITY_ID = "win-outranks-pung"
    const val WIN_PRIORITY_TILE = 27
    const val WIN_PRIORITY_PAYER = 0
    const val CLOSEST_WIN_ID = "closest-winning-seat"
    const val SHIFTED_PAIRS_DISCARD_ID = "discard-for-shifted-pairs"
    const val GREATER_HONORS_DISCARD_ID = "discard-for-greater-honors"
    const val DOUBLE_DRAGON_DISCARD_ID = "discard-for-three-suit-double-dragon"
    const val ALL_BIG_DISCARD_ID = "discard-for-all-big"
    const val ALL_MIDDLE_DISCARD_ID = "discard-for-all-middle"
    const val ALL_SMALL_DISCARD_ID = "discard-for-all-small"
    const val ALL_FIVES_DISCARD_ID = "discard-for-all-fives"
    const val UPPER_FOUR_DISCARD_ID = "discard-for-upper-four"
    const val LOWER_FOUR_DISCARD_ID = "discard-for-lower-four"
    const val LITTLE_DRAGONS_DISCARD_ID = "discard-for-little-dragons"
    const val BIG_DRAGONS_DISCARD_ID = "discard-for-big-dragons"
    const val MIXED_SHIFT_DISCARD_ID = "discard-for-mixed-shift"
    const val PURE_SHIFT_DISCARD_ID = "discard-for-pure-shift"
    const val FOUR_SHIFT_DISCARD_ID = "discard-for-four-shift"
    const val MIXED_PUNGS_DISCARD_ID = "discard-for-mixed-pungs"
    const val PURE_PUNGS_DISCARD_ID = "discard-for-pure-pungs"
    const val FOUR_PUNGS_DISCARD_ID = "discard-for-four-pungs"
    const val HONOR_SETS_DISCARD_ID = "discard-for-honor-sets"
    const val OUTSIDE_SETS_DISCARD_ID = "discard-for-outside-sets"
    const val EVEN_SETS_DISCARD_ID = "discard-for-even-sets"
    const val HIDDEN_SETS_DISCARD_ID = "discard-for-hidden-sets"
    const val TWIN_DRAGON_DISCARD_ID = "discard-for-twin-dragon"
    const val KNITTED_DRAGON_DISCARD_ID = "discard-for-knitted-dragon"
    const val DOUBLE_HIDDEN_DISCARD_ID = "discard-for-double-hidden"
    const val MATCHING_CHOW_DISCARD_ID = "discard-for-matching-chow"
    const val LITTLE_WINDS_DISCARD_ID = "discard-for-little-winds"
    const val BIG_WINDS_DISCARD_ID = "discard-for-big-winds"
    const val GREEN_DISCARD_ID = "discard-for-green"
    const val TERMINALS_DISCARD_ID = "discard-for-terminals"
    const val GATES_FIVE_DISCARD_ID = "discard-for-gates-five"
    const val FOUR_CHOWS_DISCARD_ID = "discard-for-four-chows"
    const val GATES_ONE_DISCARD_ID = "discard-for-gates-one"
    const val LESSER_HONORS_DISCARD_ID = "discard-for-lesser-honors"
    const val THREE_WINDS_DISCARD_ID = "discard-for-three-winds"
    const val TWO_DRAGONS_DISCARD_ID = "discard-for-two-dragons"
    private const val KONG_TILE = 1
    const val NINE_GATES_PUZZLE_ID = "live-nine-gates-exclusion"
    const val ALL_GREEN_PUZZLE_ID = "live-all-green-half-flush"
    const val TERMINALS_PUZZLE_ID = "live-terminals-double-pungs"
    private val dealerHand = listOf(0, 0, 2, 2, 5, 5, 12, 12, 19, 19, 23, 23, 27, 27)
    private const val SEVEN_PAIRS = 19
    private const val THIRTEEN_ORPHANS = 7
    private const val FOUR_CONCEALED_PUNGS = 12
    private const val FULL_FLUSH = 22
    private const val PURE_STRAIGHT = 28
    private const val MIXED_TRIPLE_CHOW = 41
    private const val NINE_GATES = 4
    private const val FULLY_CONCEALED_SELF_DRAW = 56
    private const val TERMINAL_OR_HONOR_PUNG = 73
    private const val ONE_VOIDED_SUIT = 75
    private const val NO_HONORS = 76

    private data class ExpectedFan(val id: Int, val points: Int, val count: Int = 1)

    private data class DiscardExercise(
        val openingHand: List<Int>,
        val draws: List<Int>,
        val scoring: CompetitionMahjongScoring,
        val fanId: Int,
        val patternPoints: Int,
        val fromDiscard: Boolean = false,
        val replacements: List<Int> = emptyList(),
        val excludedFans: Set<Int> = emptySet(),
        val additionalFans: List<ExpectedFan> = emptyList(),
    )

    private val discards = mapOf(
        DISCARD_PUZZLE_ID to DiscardExercise(dealerHand.dropLast(1) + 31, listOf(14, 15, 16, 27),
            CompetitionMahjongScoring.LEGACY, SEVEN_PAIRS, 24),
        ORPHANS_DISCARD_ID to DiscardExercise(
            listOf(0, 8, 9, 17, 18, 26, 27, 28, 29, 30, 31, 32, 33, 4), listOf(14, 15, 16, 33),
            CompetitionMahjongScoring.WMO_2021, THIRTEEN_ORPHANS, 88),
        PURE_STRAIGHT_DISCARD_ID to DiscardExercise(
            (0..8).toList() + listOf(9, 10, 11, 22, 32), listOf(14, 15, 16, 22),
            CompetitionMahjongScoring.WMO_2021, PURE_STRAIGHT, 16),
        MIXED_TRIPLE_CHOW_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 9, 10, 11, 18, 19, 20, 24, 25, 26, 27, 31), listOf(14, 15, 16, 27),
            CompetitionMahjongScoring.WMO_2021, MIXED_TRIPLE_CHOW, 8),
        FULL_FLUSH_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 2, 3, 4, 4, 5, 6, 6, 7, 8, 8, 31), listOf(14, 15, 16, 8),
            CompetitionMahjongScoring.WMO_2021, FULL_FLUSH, 24),
        MIXED_STRAIGHT_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 12, 13, 14, 24, 25, 26, 31, 31, 31, 28, 29), listOf(3, 16, 22, 28),
            CompetitionMahjongScoring.WMO_2021, 39, 8),
        REVERSIBLE_DISCARD_ID to DiscardExercise(
            listOf(18, 19, 20, 18, 19, 20, 13, 13, 13, 33, 33, 33, 17, 0), listOf(4, 16, 22, 17),
            CompetitionMahjongScoring.WMO_2021, 40, 8),
        ALL_TYPES_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 12, 13, 14, 21, 22, 23, 27, 27, 27, 31, 29), listOf(3, 16, 24, 31),
            CompetitionMahjongScoring.WMO_2021, 52, 6, additionalFans = listOf(ExpectedFan(FULLY_CONCEALED_SELF_DRAW, 4))),
        FOUR_CONCEALED_CLAIM_ID to DiscardExercise(
            listOf(0, 0, 0, 3, 3, 3, 12, 12, 12, 25, 25, 25, 27, 31), listOf(27),
            CompetitionMahjongScoring.WMO_2021, FOUR_CONCEALED_PUNGS, 64, fromDiscard = true),
        TRIPLE_PUNG_DISCARD_ID to DiscardExercise(
            listOf(4, 4, 4, 6, 7, 8, 13, 13, 13, 22, 22, 22, 28, 31), listOf(14, 15, 16, 28),
            CompetitionMahjongScoring.WMO_2021_KONGS, 32, 16),
        FLOWER_REPLACEMENT_ID to DiscardExercise(
            listOf(0, 1, 2, 9, 10, 11, 18, 19, 20, 24, 25, 26, 27, 31), listOf(14, 15, 16, 34),
            CompetitionMahjongScoring.WMO_2021_KONGS, MIXED_TRIPLE_CHOW, 8, replacements = listOf(35, 27)),
        SHIFTED_PAIRS_DISCARD_ID to DiscardExercise(
            listOf(19, 19, 20, 20, 21, 21, 22, 22, 23, 23, 24, 24, 25, 31), listOf(14, 15, 16, 25),
            CompetitionMahjongScoring.WMO_2021_KONGS, 6, 88, excludedFans = setOf(19, 22, 62, 75, 76, 79)),
        GREATER_HONORS_DISCARD_ID to DiscardExercise(
            listOf(1, 4, 7, 11, 14, 17, 18, 27, 28, 29, 30, 31, 32, 2), listOf(3, 16, 24, 33),
            CompetitionMahjongScoring.WMO_2021_KONGS, 20, 24, excludedFans = setOf(34, 52, 62, 79)),
        DOUBLE_DRAGON_DISCARD_ID to DiscardExercise(
            listOf(9, 10, 11, 15, 16, 17, 18, 19, 20, 24, 25, 26, 4, 31), listOf(3, 13, 21, 4),
            CompetitionMahjongScoring.WMO_2021_KONGS, 29, 16, excludedFans = setOf(63, 70, 72, 76)),
        // 三题各留一张跨花色单张作将。多余牌也用序数牌，避免只靠辨认字牌作答。
        ALL_BIG_DISCARD_ID to DiscardExercise(
            listOf(4, 6, 6, 7, 7, 8, 8, 15, 15, 15, 17, 17, 17, 25), listOf(0, 1, 2, 25),
            CompetitionMahjongScoring.WMO_2021_KONGS, 25, 24, excludedFans = setOf(36, NO_HONORS)),
        ALL_MIDDLE_DISCARD_ID to DiscardExercise(
            listOf(4, 9, 12, 12, 13, 13, 14, 14, 21, 21, 21, 23, 23, 23), listOf(6, 7, 8, 4),
            CompetitionMahjongScoring.WMO_2021_KONGS, 26, 24, excludedFans = setOf(68, NO_HONORS)),
        ALL_SMALL_DISCARD_ID to DiscardExercise(
            listOf(0, 0, 0, 2, 2, 2, 10, 18, 18, 19, 19, 20, 20, 24), listOf(6, 7, 8, 10),
            CompetitionMahjongScoring.WMO_2021_KONGS, 27, 24, excludedFans = setOf(37, NO_HONORS)),
        // 四张五万分属顺子与刻子。后两题分别保留六和四，避免被全大、全小取代。
        ALL_FIVES_DISCARD_ID to DiscardExercise(
            listOf(0, 2, 3, 4, 4, 4, 4, 12, 13, 13, 14, 22, 23, 24), listOf(6, 7, 8, 13),
            CompetitionMahjongScoring.WMO_2021_KONGS, 31, 16, excludedFans = setOf(68)),
        UPPER_FOUR_DISCARD_ID to DiscardExercise(
            listOf(5, 6, 7, 8, 8, 8, 9, 14, 15, 16, 23, 24, 24, 25), listOf(0, 1, 2, 24),
            CompetitionMahjongScoring.WMO_2021_KONGS, 36, 12, excludedFans = setOf(NO_HONORS)),
        LOWER_FOUR_DISCARD_ID to DiscardExercise(
            listOf(1, 2, 2, 3, 9, 9, 9, 10, 11, 12, 19, 20, 21, 26), listOf(6, 7, 8, 2),
            CompetitionMahjongScoring.WMO_2021_KONGS, 37, 12, excludedFans = setOf(NO_HONORS)),
        // 小三元和小四喜缺的字牌用作将牌，大三元则保留三副箭刻。
        LITTLE_DRAGONS_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 9, 10, 11, 26, 31, 31, 31, 32, 32, 32, 33), listOf(23, 24, 25, 33),
            CompetitionMahjongScoring.WMO_2021_KONGS, 10, 64, excludedFans = setOf(54, 59)),
        BIG_DRAGONS_DISCARD_ID to DiscardExercise(
            listOf(0, 13, 18, 19, 20, 31, 31, 31, 32, 32, 32, 33, 33, 33), listOf(26, 25, 24, 13),
            CompetitionMahjongScoring.WMO_2021_KONGS, 2, 88, excludedFans = setOf(54, 59)),
        BIG_WINDS_DISCARD_ID to DiscardExercise(
            listOf(13, 26, 27, 27, 27, 28, 28, 28, 29, 29, 29, 30, 30, 30), listOf(6, 7, 8, 13),
            CompetitionMahjongScoring.WMO_2021_KONGS, 1, 88, excludedFans = setOf(38, 49, 60, 61, 73)),
        GREEN_DISCARD_ID to DiscardExercise(
            listOf(10, 10, 11, 12, 14, 14, 14, 16, 16, 16, 27, 32, 32, 32), listOf(6, 7, 8, 10),
            CompetitionMahjongScoring.WMO_2021_KONGS, 3, 88, excludedFans = setOf(75),
            additionalFans = listOf(ExpectedFan(50, 6))),
        TERMINALS_DISCARD_ID to DiscardExercise(
            listOf(0, 0, 0, 8, 8, 8, 9, 9, 9, 17, 17, 17, 18, 31), listOf(4, 5, 6, 18),
            CompetitionMahjongScoring.WMO_2021_KONGS, 8, 64, excludedFans = setOf(49, 55, 73, 76),
            additionalFans = listOf(ExpectedFan(65, 2, count = 2))),
        GATES_FIVE_DISCARD_ID to DiscardExercise(
            listOf(0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 8, 8, 27), listOf(11, 12, 13, 4),
            CompetitionMahjongScoring.WMO_2021_KONGS, 4, 88, excludedFans = setOf(22, 73),
            additionalFans = listOf(ExpectedFan(56, 4), ExpectedFan(66, 2))),
        FOUR_CHOWS_DISCARD_ID to DiscardExercise(
            listOf(10, 10, 10, 10, 11, 11, 11, 11, 12, 12, 12, 12, 27, 31), listOf(4, 5, 6, 31),
            CompetitionMahjongScoring.WMO_2021_KONGS, 14, 48, excludedFans = setOf(23, 69, 64)),
        GATES_ONE_DISCARD_ID to DiscardExercise(
            listOf(0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 8, 8, 31), listOf(20, 21, 22, 0),
            CompetitionMahjongScoring.WMO_2021_KONGS, 4, 88, excludedFans = setOf(22, 73),
            additionalFans = listOf(ExpectedFan(28, 16), ExpectedFan(64, 2))),
        LESSER_HONORS_DISCARD_ID to DiscardExercise(
            listOf(1, 4, 7, 11, 14, 17, 18, 21, 27, 28, 29, 30, 31, 2), listOf(3, 16, 24, 33),
            CompetitionMahjongScoring.WMO_2021_KONGS, 34, 12, excludedFans = setOf(20, 52)),
        THREE_WINDS_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 17, 22, 27, 27, 27, 28, 28, 28, 29, 29, 29), listOf(5, 6, 7, 22),
            CompetitionMahjongScoring.WMO_2021_KONGS, 38, 12, excludedFans = setOf(9)),
        TWO_DRAGONS_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 13, 24, 25, 26, 27, 31, 31, 31, 32, 32, 32), listOf(5, 6, 7, 13),
            CompetitionMahjongScoring.WMO_2021_KONGS, 54, 6, excludedFans = setOf(59, 10)),
        LITTLE_WINDS_DISCARD_ID to DiscardExercise(
            listOf(9, 10, 11, 17, 27, 27, 27, 28, 28, 28, 29, 29, 29, 30), listOf(26, 25, 24, 30),
            CompetitionMahjongScoring.WMO_2021_KONGS, 9, 64, excludedFans = setOf(38)),
        MIXED_SHIFT_DISCARD_ID to DiscardExercise(
            listOf(1, 2, 3, 11, 12, 13, 21, 22, 23, 26, 27, 31, 31, 31), listOf(6, 7, 8, 27),
            CompetitionMahjongScoring.WMO_2021_KONGS, 51, 6, additionalFans = listOf(ExpectedFan(59, 2))),
        PURE_SHIFT_DISCARD_ID to DiscardExercise(
            listOf(1, 2, 2, 3, 3, 3, 4, 4, 5, 25, 27, 31, 31, 31), listOf(6, 7, 8, 25),
            CompetitionMahjongScoring.WMO_2021_KONGS, 30, 16),
        FOUR_SHIFT_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 5, 14, 33), listOf(6, 7, 8, 14),
            CompetitionMahjongScoring.WMO_2021_KONGS, 16, 32, excludedFans = setOf(30, 71, 72)),
        MIXED_PUNGS_DISCARD_ID to DiscardExercise(
            listOf(1, 1, 1, 11, 11, 11, 13, 14, 15, 21, 21, 21, 27, 33), listOf(6, 7, 8, 27),
            CompetitionMahjongScoring.WMO_2021_KONGS, 42, 8),
        PURE_PUNGS_DISCARD_ID to DiscardExercise(
            listOf(1, 1, 1, 2, 2, 2, 3, 3, 3, 13, 14, 15, 24, 27), listOf(6, 7, 8, 24),
            CompetitionMahjongScoring.WMO_2021_KONGS, 24, 24, excludedFans = setOf(23)),
        FOUR_PUNGS_DISCARD_ID to DiscardExercise(
            listOf(1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 14, 31), listOf(6, 7, 8, 14),
            CompetitionMahjongScoring.WMO_2021_KONGS, 15, 48, excludedFans = setOf(23, 24, 49)),
        HONOR_SETS_DISCARD_ID to DiscardExercise(
            listOf(22, 27, 28, 28, 28, 29, 29, 29, 31, 31, 31, 32, 32, 32), listOf(6, 7, 8, 27),
            CompetitionMahjongScoring.WMO_2021_KONGS, 11, 64, excludedFans = setOf(49, 55, 73)),
        OUTSIDE_SETS_DISCARD_ID to DiscardExercise(
            listOf(0, 0, 0, 13, 17, 17, 17, 26, 27, 27, 27, 31, 31, 31), listOf(6, 7, 8, 26),
            CompetitionMahjongScoring.WMO_2021_KONGS, 18, 32, excludedFans = setOf(49, 55, 73)),
        EVEN_SETS_DISCARD_ID to DiscardExercise(
            listOf(1, 1, 1, 12, 12, 12, 14, 23, 23, 23, 25, 25, 25, 27), listOf(6, 7, 8, 14),
            CompetitionMahjongScoring.WMO_2021_KONGS, 21, 24, excludedFans = setOf(49, 68, 76)),
        HIDDEN_SETS_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 1, 1, 1, 2, 13, 13, 13, 25, 25, 25, 27, 33), listOf(6, 7, 8, 27),
            CompetitionMahjongScoring.WMO_2021_KONGS, 33, 16, excludedFans = setOf(66),
            additionalFans = listOf(ExpectedFan(64, 2))),
        TWIN_DRAGON_DISCARD_ID to DiscardExercise(
            listOf(9, 9, 10, 10, 11, 11, 13, 15, 15, 16, 16, 17, 17, 27), listOf(4, 5, 8, 13),
            CompetitionMahjongScoring.WMO_2021_KONGS, 13, 64, excludedFans = setOf(19, 22, 63, 69, 72, 76)),
        KNITTED_DRAGON_DISCARD_ID to DiscardExercise(
            listOf(0, 3, 6, 10, 13, 16, 20, 23, 26, 27, 27, 27, 31, 33), listOf(4, 5, 8, 31),
            CompetitionMahjongScoring.WMO_2021_KONGS, 35, 12),
        DOUBLE_HIDDEN_DISCARD_ID to DiscardExercise(
            listOf(0, 1, 2, 12, 13, 14, 26, 27, 31, 31, 31, 32, 32, 32), listOf(4, 5, 8, 27),
            CompetitionMahjongScoring.WMO_2021_KONGS, 66, 2),
        MATCHING_CHOW_DISCARD_ID to DiscardExercise(
            listOf(1, 1, 2, 2, 3, 3, 12, 13, 14, 27, 31, 31, 31, 33), listOf(4, 5, 8, 27),
            CompetitionMahjongScoring.WMO_2021_KONGS, 69, 1),
    )

    fun isDiscardTraining(id: String): Boolean = id in discards
    fun isResponseTraining(id: String): Boolean =
        id == ROB_KONG_ID || id == LAST_WALL_CLAIM_ID || id == LAST_WALL_SELF_DRAW_ID ||
            id == WIN_PRIORITY_ID || id == CLOSEST_WIN_ID || openClaimTile(id) != null

    fun startsWithExposedKong(id: String) =
        id == EXPOSED_KONG_DRAW_ID || id == MIXED_TRIPLE_KONG_ID || id == MIXED_FOUR_KONG_ID

    // Each replacement completes the next concealed kong, then East completes the pair.
    fun kongSequence(id: String): List<Int> = when (id) {
        CONCEALED_KONG_DRAW_ID -> listOf(KONG_TILE)
        DOUBLE_KONG_ID -> listOf(KONG_TILE, 13)
        TRIPLE_KONG_ID, MIXED_TRIPLE_KONG_ID -> listOf(KONG_TILE, 13, 24)
        FOUR_KONG_ID, MIXED_FOUR_KONG_ID -> listOf(KONG_TILE, 13, 24, 6)
        else -> emptyList()
    }

    fun isKongDrawTraining(id: String) =
        kongSequence(id).isNotEmpty() || id == EXPOSED_KONG_DRAW_ID || id == ADDED_KONG_DRAW_ID

    /** South responds to East's discard before West's competing pung is resolved. */
    fun pungPriority(decision: CompetitionMahjongRoundActionKind? = null): List<Int> {
        val south = 1
        val west = 2
        val tile = PUNG_PRIORITY_TILE
        val hand = listOf(0, 2, 4, 7, 9, 13, 15, 18, 20, 23, 27, 28, 31)
        val southSlots = (4..7).toList() + (20..23) + (36..39) + 50
        val scoring = CompetitionMahjongScoring.WMO_2021_KONGS
        val wall = roundOpening(southSlots.zip(hand) + listOf(49 to tile, 8 to tile, 9 to tile), scoring)
        val journal = TrainingJournal().apply {
            event(CompetitionMahjongRoundActionKind.DISCARD, 0, tile)
            event(CompetitionMahjongRoundActionKind.PASS, 3, tile)
        }
        return NativeCompetitionMahjongSession(0, viewerSeat = south, scoring = scoring).use { session ->
            val opening = withJournal(wall, journal.bytes(), south)
            check(session.restore(opening) == RestoreResult.Restored)
            val initial = session.snapshot()
            val chow = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.CHOW, tile, sequenceStart = 0)
            val pass = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.PASS, tile)
            check(initial.phase == CompetitionMahjongRoundPhase.CLAIM && initial.pendingSeat == 0 &&
                initial.pendingTile == tile && initial.seats[south].concealedTiles.sorted() == hand &&
                initial.seats.filter { it.seat != south }.all { it.concealedTiles.isEmpty() } &&
                session.legalActions().toSet() == setOf(chow, pass))
            if (decision == null) return@use hand
            require(decision == chow.kind || decision == pass.kind)
            check(session.apply(if (decision == chow.kind) chow else pass).accepted)
            val pending = session.snapshot()
            check(pending.phase == CompetitionMahjongRoundPhase.CLAIM && pending.seats[south].melds.isEmpty())
            val response = TrainingJournal().apply { event(CompetitionMahjongRoundActionKind.PUNG, west, tile) }
            val recorded = session.serialize()
            check(session.restore(withJournal(recorded.copyOfRange(12, recorded.size - 4), response.bytes(), south)) ==
                RestoreResult.Restored)
            val result = session.snapshot()
            val meld = result.seats[west].melds.single()
            check(result.phase == CompetitionMahjongRoundPhase.DISCARD && result.currentSeat == west &&
                result.winnerSeat == null && result.netScores.all { it == 0 } && result.wallRemaining == initial.wallRemaining &&
                result.seats[0].discards.isEmpty() && meld.kind == CompetitionMahjongMeldKind.PUNG &&
                meld.tile == tile && meld.fromSeat == 0 && result.seats[south].melds.isEmpty() &&
                result.seats[south].concealedTiles.sorted() == hand &&
                result.seats.filter { it.seat != south }.all { it.concealedTiles.isEmpty() })
            hand
        }
    }

    /** West has already claimed the discard for pung when the local South seat responds. */
    fun winPriority(decision: CompetitionMahjongRoundActionKind? = null): WinningTurn {
        val south = 1
        val west = 2
        val tile = WIN_PRIORITY_TILE
        val hand = dealerHand.dropLast(1)
        val southSlots = (4..7).toList() + (20..23) + (36..39) + 50
        val scoring = CompetitionMahjongScoring.WMO_2021_KONGS
        val fixed = southSlots.zip(hand) + listOf(49 to tile, 8 to tile, 9 to tile)
        val journal = TrainingJournal().apply {
            event(CompetitionMahjongRoundActionKind.DISCARD, WIN_PRIORITY_PAYER, tile)
            event(CompetitionMahjongRoundActionKind.PUNG, west, tile)
            event(CompetitionMahjongRoundActionKind.PASS, 3, tile)
        }
        return NativeCompetitionMahjongSession(0, viewerSeat = south, scoring = scoring).use { session ->
            check(session.restore(withJournal(roundOpening(fixed, scoring), journal.bytes(), south)) == RestoreResult.Restored)
            val opening = session.snapshot()
            val win = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.WIN, tile)
            val pass = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.PASS, tile)
            check(opening.phase == CompetitionMahjongRoundPhase.CLAIM && opening.viewerSeat == south &&
                opening.pendingSeat == WIN_PRIORITY_PAYER && opening.pendingTile == tile &&
                opening.seats[west].melds.isEmpty() && opening.seats[south].concealedTiles.sorted() == hand &&
                opening.seats.filter { it.seat != south }.all { it.concealedTiles.isEmpty() } &&
                session.legalActions().toSet() == setOf(win, pass))
            val turn = WinningTurn(hand, tile, WIN_PRIORITY_PAYER)
            if (decision == null) return@use turn
            require(decision == win.kind || decision == pass.kind)
            val admission = session.apply(if (decision == win.kind) win else pass)
            check(admission.accepted && !admission.falseWin)
            val result = session.snapshot()
            check(result.wallRemaining == opening.wallRemaining && result.seats[WIN_PRIORITY_PAYER].discards.isEmpty() &&
                result.seats.filter { it.seat != south }.all { it.concealedTiles.isEmpty() })
            if (decision == pass.kind) {
                val meld = result.seats[west].melds.single()
                check(result.phase == CompetitionMahjongRoundPhase.DISCARD && result.currentSeat == west &&
                    result.winnerSeat == null && result.netScores.all { it == 0 } &&
                    meld.kind == CompetitionMahjongMeldKind.PUNG && meld.fromSeat == WIN_PRIORITY_PAYER && meld.tile == tile)
                turn
            } else {
                val fan = result.winningFan
                val debit = fan.totalFan + 8
                check(result.phase == CompetitionMahjongRoundPhase.WON && result.winnerSeat == south &&
                    result.payerSeat == WIN_PRIORITY_PAYER && result.winningTile == tile && result.seats[west].melds.isEmpty() &&
                    fan.qualifies && fan.entries.any { it.id == SEVEN_PAIRS && it.points == 24 } &&
                    result.netScores == listOf(-debit, debit + 16, -8, -8))
                turn.copy(totalFan = fan.totalFan, netScores = result.netScores)
            }
        }
    }

    /** West has already declared a legal win on East's discard when South responds. */
    fun closestWin(decision: CompetitionMahjongRoundActionKind? = null): WinningTurn {
        val east = 0
        val south = 1
        val west = 2
        val tile = WIN_PRIORITY_TILE
        val hand = dealerHand.dropLast(1)
        val westHand = listOf(3, 3, 4, 4, 6, 6, 11, 11, 16, 16, 21, 21, tile)
        val southSlots = (4..7).toList() + (20..23) + (36..39) + 50
        val westSlots = (8..11).toList() + (24..27) + (40..43) + 51
        val scoring = CompetitionMahjongScoring.WMO_2021_KONGS
        val fixed = southSlots.zip(hand) + westSlots.zip(westHand) + (49 to tile)
        val journal = TrainingJournal().apply {
            event(CompetitionMahjongRoundActionKind.DISCARD, east, tile)
            event(CompetitionMahjongRoundActionKind.WIN, west, tile)
            event(CompetitionMahjongRoundActionKind.PASS, 3, tile)
        }
        return NativeCompetitionMahjongSession(0, viewerSeat = south, scoring = scoring).use { session ->
            check(session.restore(withJournal(roundOpening(fixed, scoring), journal.bytes(), south)) == RestoreResult.Restored)
            val opening = session.snapshot()
            val win = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.WIN, tile)
            val pass = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.PASS, tile)
            check(opening.phase == CompetitionMahjongRoundPhase.CLAIM && opening.viewerSeat == south &&
                opening.pendingSeat == east && opening.pendingTile == tile &&
                opening.netScores.all { it == 0 } &&
                opening.seats[south].concealedTiles.sorted() == hand &&
                opening.seats.filter { it.seat != south }.all { it.concealedTiles.isEmpty() } &&
                session.legalActions().toSet() == setOf(win, pass))
            val turn = WinningTurn(hand, tile, east)
            if (decision == null) return@use turn
            require(decision == win.kind || decision == pass.kind)
            val admission = session.apply(if (decision == win.kind) win else pass)
            check(admission.accepted && !admission.falseWin)
            val expectedWinner = if (decision == win.kind) south else west
            val result = session.snapshot()
            val fan = result.winningFan
            check(result.phase == CompetitionMahjongRoundPhase.WON && result.winnerSeat == expectedWinner &&
                result.payerSeat == east && result.winningTile == tile && result.wallRemaining == opening.wallRemaining &&
                result.seats[east].discards.isEmpty() &&
                result.seats.filter { it.seat != south }.all { it.concealedTiles.isEmpty() } &&
                fan.qualifies && fan.entries.any { it.id == SEVEN_PAIRS && it.points == 24 })
            val scores = MutableList(4) { -8 }
            scores[east] -= fan.totalFan
            scores[expectedWinner] = fan.totalFan + 24
            check(result.netScores == scores)
            turn.copy(totalFan = fan.totalFan, netScores = result.netScores)
        }
    }

    /** Replays the same wall for the opening, the declared kong and the final settlement. */
    fun kongDraw(id: String, declare: Boolean = false, settle: Boolean = false, holdForResponses: Boolean = false,
        stopAfter: Int? = null): WinningTurn {
        require(isKongDrawTraining(id))
        val chain = kongSequence(id)
        require(stopAfter == null || (declare && !settle && stopAfter in 1 until chain.size))
        val exposed = startsWithExposedKong(id)
        val added = id == ADDED_KONG_DRAW_ID
        require(!holdForResponses || (added && declare && !settle))
        val viewer = if (exposed || added) 1 else 0
        val tiles = when (chain.size) {
            4 -> chain.drop(1).flatMap { tile -> List(3) { tile } } + 27
            3 -> listOf(9, 10, 11, 13, 13, 13, 24, 24, 24, 27)
            2 -> listOf(9, 10, 11, 13, 13, 13, 21, 22, 23, 27)
            else -> listOf(9, 10, 11, 21, 22, 23, 25, 25, 25, 27)
        }
        // Declaration order differs from tile order for the fourth kong (7万 after 7筒).
        val hand = (List(if (added) 1 else if (exposed) 3 else 4) { KONG_TILE } + tiles).sorted()
        val scoring = CompetitionMahjongScoring.WMO_2021_KONGS
        val opening = if (exposed) {
            val southSlots = (4..7).toList() + (20..23) + (36..39) + 50
            val tail = (chain.drop(1) + 27).mapIndexed { index, tile -> 143 - index to tile }
            val wall = roundOpening(southSlots.zip(hand) + (49 to KONG_TILE) + tail, scoring)
            val journal = TrainingJournal().apply {
                event(CompetitionMahjongRoundActionKind.DISCARD, 0, KONG_TILE)
                event(CompetitionMahjongRoundActionKind.PASS, 2, KONG_TILE)
                event(CompetitionMahjongRoundActionKind.PASS, 3, KONG_TILE)
            }
            withJournal(wall, journal.bytes(), viewer)
        } else if (added) addedKongOpening(tiles, scoring)
        else dealerOpening(hand, scoring = scoring, replacements = chain.drop(1) + 27)
        return NativeCompetitionMahjongSession(0, viewerSeat = viewer, scoring = scoring).use { session ->
            check(session.restore(opening) == RestoreResult.Restored)
            val initial = session.snapshot()
            val kind = when {
                added -> CompetitionMahjongRoundActionKind.ADDED_KONG
                exposed -> CompetitionMahjongRoundActionKind.EXPOSED_KONG
                else -> CompetitionMahjongRoundActionKind.CONCEALED_KONG
            }
            val kong = CompetitionMahjongAction(kind, KONG_TILE)
            if (exposed) {
                check(initial.phase == CompetitionMahjongRoundPhase.CLAIM && initial.pendingSeat == 0 &&
                    initial.pendingTile == KONG_TILE)
            } else check(initial.phase == CompetitionMahjongRoundPhase.DISCARD && initial.currentSeat == viewer)
            check(initial.seats[viewer].concealedTiles.sorted() == hand && kong in session.legalActions())
            if (!declare) return@use WinningTurn(hand, 27, null)

            check(session.apply(kong).accepted)
            if (added) {
                val pending = session.snapshot()
                val pung = initial.seats[viewer].melds.single()
                check(pung.kind == CompetitionMahjongMeldKind.PUNG && pung.tile == KONG_TILE && pung.fromSeat == 0)
                check(pending.phase == CompetitionMahjongRoundPhase.ROB_KONG && pending.pendingSeat == viewer &&
                    pending.pendingTile == KONG_TILE && pending.wallRemaining == initial.wallRemaining &&
                    pending.seats[viewer].melds.single() == pung && pending.drawnTile == null && session.legalActions().isEmpty())
                if (holdForResponses) return@use WinningTurn(hand, KONG_TILE, null)
                check(session.advanceBots(0, 0, 3) == 3)
            }
            for (index in 1 until chain.size) {
                val middle = session.snapshot()
                val seat = middle.seats[viewer]
                val tile = chain[index]
                val next = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.CONCEALED_KONG, tile)
                check(middle.drawnTile == tile && middle.wallRemaining == initial.wallRemaining - index &&
                    seat.melds.map { it.tile } == chain.take(index) && seat.concealedTiles.count { it == tile } == 4 &&
                    next in session.legalActions())
                if (stopAfter == index) return@use WinningTurn(seat.concealedTiles.sorted(), tile, null)
                check(session.apply(next).accepted)
            }
            val frame = session.snapshot()
            val local = frame.seats[viewer]
            val kongCount = chain.size.coerceAtLeast(1)
            check(local.melds.size == kongCount)
            if (chain.isNotEmpty()) {
                check(local.melds.map { it.tile } == chain)
                // Only the first kong may use East's discard. The rest belong to the viewer.
                check(local.melds.drop(1).all {
                    it.kind == CompetitionMahjongMeldKind.KONG && it.fromSeat == viewer && !it.addedKong
                })
            }
            val meld = local.melds.first()
            val win = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.WIN, 27)
            check(frame.phase == CompetitionMahjongRoundPhase.DISCARD && frame.currentSeat == viewer &&
                frame.drawnTile == 27 && frame.wallRemaining == initial.wallRemaining - kongCount &&
                meld.kind == CompetitionMahjongMeldKind.KONG && meld.tile == KONG_TILE &&
                meld.fromSeat == 0 && meld.addedKong == added && local.flowers.isEmpty() &&
                frame.seats.filter { it.seat != viewer }.all { it.concealedTiles.isEmpty() } && win in session.legalActions())
            val turn = WinningTurn(local.concealedTiles.sorted(), 27, null)
            if (!settle) return@use turn

            val applied = session.apply(win)
            val result = session.snapshot()
            val fan = result.winningFan
            val payment = 8 + fan.totalFan
            if (kongCount >= 3) {
                val target = if (kongCount == 4) 5 else 17
                val points = if (kongCount == 4) 88 else 32
                check(fan.entries.any { it.id == target && it.points == points && it.count == 1 })
                // WMO 2021 multi-kong scoring uses the number of concealed sets.
                val concealedCount = if (exposed) kongCount - 1 else kongCount
                val (bonus, bonusPoints) = when (concealedCount) {
                    2 -> 48 to 8
                    3 -> 33 to 16
                    else -> 12 to 64
                }
                check(fan.entries.any { it.id == bonus && it.points == bonusPoints && it.count == 1 })
                check(fan.entries.none {
                    (it.id in setOf(12, 33, 48, 57, 66, 67, 74) && it.id != bonus) ||
                        (kongCount == 4 && it.id == 17)
                })
            } else if (kongCount == 2) {
                check(fan.entries.any { it.id == 48 && it.points == 8 && it.count == 1 })
                check(fan.entries.none { it.id in setOf(66, 67, 74) })
            } else if (!added && !exposed) {
                check(fan.entries.any { it.id == 67 && it.points == 2 && it.count == 1 })
            }
            check(applied.accepted && !applied.falseWin && result.phase == CompetitionMahjongRoundPhase.WON &&
                result.winnerSeat == viewer && result.payerSeat == null && result.winningTile == 27 && fan.qualifies &&
                fan.entries.any { it.id == 46 && it.points == 8 && it.count == 1 } &&
                (kongCount > 1 || !(exposed || added) || fan.entries.any { it.id == 74 && it.points == 1 && it.count == 1 }) &&
                fan.entries.none { it.id == 44 || it.id == 80 || it.id == 81 } &&
                result.netScores == List(4) { if (it == viewer) 3 * payment else -payment })
            turn.copy(totalFan = fan.totalFan, netScores = result.netScores, qualifyingFan = fan.fanWithoutFlowers)
        }
    }

    private fun addedKongOpening(tiles: List<Int>, scoring: CompetitionMahjongScoring): ByteArray {
        val southSlots = (4..7).toList() + (20..23) + (36..39) + 50
        val draws = listOf(14, 15, 16)
        val hand = List(2) { KONG_TILE } + tiles + 31
        val wall = roundOpening(southSlots.zip(hand) + listOf(49 to KONG_TILE, 143 to 27) +
            (53..56).zip(draws + KONG_TILE), scoring)
        val journal = TrainingJournal().apply {
            event(CompetitionMahjongRoundActionKind.DISCARD, 0, KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PUNG, 1, KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PASS, 2, KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PASS, 3, KONG_TILE)
            event(CompetitionMahjongRoundActionKind.DISCARD, 1, 31)
            passAfter(1, 31)
            for ((seat, tile) in listOf(2, 3, 0).zip(draws)) {
                event(CompetitionMahjongRoundActionKind.DRAW, seat)
                event(CompetitionMahjongRoundActionKind.DISCARD, seat, tile)
                passAfter(seat, tile)
            }
            event(CompetitionMahjongRoundActionKind.DRAW, 1)
        }
        return withJournal(wall, journal.bytes(), viewer = 1)
    }

    private data class FalseWinExercise(val opening: List<Int>, val discard: Int, val payment: Int)

    private val falseWins = mapOf(
        WRONG_TILE_ID to FalseWinExercise(dealerHand.dropLast(1) + 31, 31, 10),
        NOT_READY_ID to FalseWinExercise(listOf(0, 2, 4, 6, 8, 9, 11, 13, 15, 17, 18, 20, 22, 31), 31, 20),
        // Four closed sequences plus a single South wait. The opponent's South completes a three-fan hand.
        BELOW_MINIMUM_ID to FalseWinExercise(
            listOf(0, 1, 2, 1, 2, 3, 13, 14, 15, 24, 25, 26, 28, 31), 31, 10,
        ),
    )

    fun isFalseWinReview(id: String): Boolean = id in falseWins

    /** A public added-Kong window with a fixed viewer and independently verified win/pass outcomes. */
    fun robKong(decision: CompetitionMahjongRoundActionKind? = null): WinningTurn {
        val hand = listOf(0, 8, 8, 9, 17, 18, 26, 27, 28, 29, 30, 32, 33)
        val slots = (8..11).toList() + (24..27).toList() + (40..43).toList() + 51
        val draws = listOf(21, 22, 23)
        val fixed = listOf(0 to ROB_KONG_TILE, 4 to ROB_KONG_TILE, 5 to ROB_KONG_TILE, 6 to 32) +
            slots.zip(hand) + (53..56).toList().zip(draws + ROB_KONG_TILE)
        val score = CompetitionMahjongScoring.WMO_2021
        val journal = TrainingJournal().apply {
            event(CompetitionMahjongRoundActionKind.DISCARD, 0, ROB_KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PUNG, ROB_KONG_PAYER, ROB_KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PASS, ROB_KONG_VIEWER, ROB_KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PASS, 3, ROB_KONG_TILE)
            event(CompetitionMahjongRoundActionKind.DISCARD, ROB_KONG_PAYER, 32)
            passAfter(ROB_KONG_PAYER, 32)
            for ((seat, tile) in listOf(2, 3, 0).zip(draws)) {
                event(CompetitionMahjongRoundActionKind.DRAW, seat)
                event(CompetitionMahjongRoundActionKind.DISCARD, seat, tile)
                passAfter(seat, tile)
            }
            event(CompetitionMahjongRoundActionKind.DRAW, ROB_KONG_PAYER)
            event(CompetitionMahjongRoundActionKind.ADDED_KONG, ROB_KONG_PAYER, ROB_KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PASS, 0, ROB_KONG_TILE)
            event(CompetitionMahjongRoundActionKind.PASS, 3, ROB_KONG_TILE)
        }
        return NativeCompetitionMahjongSession(0, viewerSeat = ROB_KONG_VIEWER, scoring = score).use { session ->
            check(session.restore(withJournal(roundOpening(fixed, score), journal.bytes(), ROB_KONG_VIEWER)) ==
                RestoreResult.Restored)
            val frame = session.snapshot()
            val publicPung = frame.seats[ROB_KONG_PAYER].melds.single()
            check(frame.phase == CompetitionMahjongRoundPhase.ROB_KONG && frame.pendingTile == ROB_KONG_TILE &&
                frame.pendingSeat == ROB_KONG_PAYER && publicPung.kind == CompetitionMahjongMeldKind.PUNG &&
                publicPung.tile == ROB_KONG_TILE && frame.drawnTile == null &&
                frame.seats[ROB_KONG_VIEWER].concealedTiles.sorted() == hand &&
                frame.seats.filter { it.seat != ROB_KONG_VIEWER }.all { it.concealedTiles.isEmpty() })
            val option = WinningTurn(hand, ROB_KONG_TILE, ROB_KONG_PAYER)
            if (decision == null) return@use option
            require(decision == CompetitionMahjongRoundActionKind.WIN || decision == CompetitionMahjongRoundActionKind.PASS)
            val action = CompetitionMahjongAction(decision, ROB_KONG_TILE)
            check(action in session.legalActions())
            val applied = session.apply(action)
            check(applied.accepted && !applied.falseWin)
            val result = session.snapshot()
            val meld = result.seats[ROB_KONG_PAYER].melds.single()
            if (decision == CompetitionMahjongRoundActionKind.PASS) {
                check(result.phase == CompetitionMahjongRoundPhase.DISCARD && result.currentSeat == ROB_KONG_PAYER &&
                    result.winnerSeat == null && meld.kind == CompetitionMahjongMeldKind.KONG && meld.addedKong &&
                    result.wallRemaining < frame.wallRemaining && result.netScores.all { it == 0 })
                option
            } else {
                check(result.phase == CompetitionMahjongRoundPhase.WON && result.winnerSeat == ROB_KONG_VIEWER &&
                    result.payerSeat == ROB_KONG_PAYER && result.winningTile == ROB_KONG_TILE &&
                    result.wallRemaining == frame.wallRemaining && meld == publicPung && result.winningFan.qualifies &&
                    result.winningFan.entries.any { it.id == 47 && it.points == 8 } &&
                    result.winningFan.entries.none { it.id == 58 })
                option.copy(totalFan = result.winningFan.totalFan, netScores = result.netScores)
            }
        }
    }

    /** 南家吃一万，随后按题面逐轮碰牌。末次东家弃牌只待南家决定。 */
    fun openClaim(id: String, decision: CompetitionMahjongRoundActionKind? = null): WinningTurn {
        val tile = requireNotNull(openClaimTile(id))
        val melded = id == MELDED_ID
        val offers = if (melded) listOf(0, 13, 25, 31) else listOf(0)
        val drops = if (melded) listOf(3, 4, 5, 7) else listOf(3)
        // 只替换将牌，再抽走东家弃牌。九万既可作将也可组成顺子。
        val wait = waitKind(id)
        val remaining = when {
            melded -> listOf(28)
            wait != null -> {
                val pair = if (wait == WaitKind.MULTIPLE) 8 else 27
                (listOf(6, 7, 8, 9, 10, 11, 18, 19, 20) + listOf(pair, pair) - tile).sorted()
            }
            else -> listOf(6, 6, 6, 12, 13, 14, 24, 25, 30, 30)
        }
        val hand = listOf(1, 2) + offers.drop(1).flatMap { listOf(it, it) } + remaining + drops
        val slots = (4..7).toList() + (20..23) + (36..39) + 50
        val fixed = slots.zip(hand).toMutableList()
        fixed.add(49 to 0)
        val journal = TrainingJournal().apply {
            for ((index, offer) in offers.withIndex()) {
                event(CompetitionMahjongRoundActionKind.DISCARD, 0, offer)
                event(if (index == 0) CompetitionMahjongRoundActionKind.CHOW else CompetitionMahjongRoundActionKind.PUNG,
                    1, offer)
                event(CompetitionMahjongRoundActionKind.PASS, 2, offer)
                event(CompetitionMahjongRoundActionKind.PASS, 3, offer)
                event(CompetitionMahjongRoundActionKind.DISCARD, 1, drops[index])
                passAfter(1, drops[index])
                val slot = 53 + 3 * index
                for (seat in 2..3) {
                    val drawn = if (seat == 2) 15 else 16
                    fixed.add(slot + seat - 2 to drawn)
                    event(CompetitionMahjongRoundActionKind.DRAW, seat)
                    event(CompetitionMahjongRoundActionKind.DISCARD, seat, drawn)
                    passAfter(seat, drawn)
                }
                fixed.add(slot + 2 to (offers.getOrNull(index + 1) ?: tile))
                event(CompetitionMahjongRoundActionKind.DRAW, 0)
            }
            event(CompetitionMahjongRoundActionKind.DISCARD, 0, tile)
            event(CompetitionMahjongRoundActionKind.PASS, 2, tile)
            event(CompetitionMahjongRoundActionKind.PASS, 3, tile)
        }
        val scoring = CompetitionMahjongScoring.WMO_2021_KONGS
        return NativeCompetitionMahjongSession(0, viewerSeat = 1, scoring = scoring).use { session ->
            val opening = withJournal(roundOpening(fixed, scoring), journal.bytes(), 1)
            check(session.restore(opening) == RestoreResult.Restored)
            val frame = session.snapshot()
            val south = frame.seats[1]
            check(frame.pendingSeat == 0 && frame.pendingTile == tile && south.concealedTiles.sorted() == remaining)
            check(south.melds.map { it.tile } == offers && south.melds.all { it.fromSeat == 0 })
            val turn = WinningTurn(remaining, tile, 0)
            val win = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.WIN, tile)
            val pass = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.PASS, tile)
            check(win in session.legalActions() && pass in session.legalActions())
            if (decision == null) return@use turn
            require(decision == win.kind || decision == pass.kind)
            val applied = session.apply(if (decision == win.kind) win else pass)
            check(applied.accepted && !applied.falseWin)
            val result = session.snapshot()
            if (decision == pass.kind) {
                check(result.winnerSeat == null && result.netScores.all { it == 0 } && result.currentSeat == 1)
                return@use turn
            }
            val fan = result.winningFan
            check(result.phase == CompetitionMahjongRoundPhase.WON && result.winnerSeat == 1 &&
                result.payerSeat == 0 && result.winningTile == tile && fan.qualifies)
            if (melded) {
                check(fan.totalFan == 14 && fan.entries.any { it.id == 53 && it.points == 6 } &&
                    fan.entries.any { it.id == 52 && it.points == 6 } &&
                    fan.entries.any { it.id == 59 && it.points == 2 } && fan.entries.none { it.id == 79 })
            } else if (wait != null) {
                val points = fan.entries.associate { it.id to it.points }
                val expected = mapOf(41 to 8, 55 to 4, 72 to 1) +
                    (wait.fan?.let { it to 1 } ?: (63 to 2))
                check(fan.totalFan == expected.values.sum() && points == expected) { "听牌计番不符 $points" }
            } else {
                check(fan.totalFan == 8 && fan.entries.single().id == 43)
            }
            check(result.netScores == listOf(-8 - fan.totalFan, 24 + fan.totalFan, -8, -8))
            turn.copy(totalFan = fan.totalFan, netScores = result.netScores)
        }
    }

    fun lastWallClaim(decision: CompetitionMahjongRoundActionKind? = null) = lastWall(false, decision)

    fun lastWallSelfDraw(decision: CompetitionMahjongRoundActionKind? = null) = lastWall(true, decision)

    /** Replays the full wall and stops at the final draw or discard, before the local decision. */
    private fun lastWall(selfDraw: Boolean, decision: CompetitionMahjongRoundActionKind?): WinningTurn {
        val hand = (0..8).toList() + listOf(18, 19, 20, LAST_WALL_TILE)
        val viewer = if (selfDraw) LAST_WALL_PAYER else 0
        val payer = LAST_WALL_PAYER.takeUnless { selfDraw }
        val dealSlots = (0 until 12).map { index -> index / 4 * 16 + 4 * viewer + index % 4 } +
            if (viewer == 0) 48 else 49 + viewer
        val wall = fixedWall(dealSlots.zip(hand) + (53..60).zip(34..41) + (135 to LAST_WALL_TILE))
        val draws = (143 downTo 136).map { wall[it] } + (61..135).map { wall[it] }
        val journal = TrainingJournal().apply {
            event(CompetitionMahjongRoundActionKind.DISCARD, 0, wall[49])
            passAfter(0, wall[49])
            draws.forEachIndexed { index, tile ->
                val seat = (index + 1) % 4
                event(CompetitionMahjongRoundActionKind.DRAW, seat)
                if (index == draws.lastIndex && selfDraw) return@forEachIndexed
                event(CompetitionMahjongRoundActionKind.DISCARD, seat, tile)
                if (index == draws.lastIndex) {
                    check(seat == LAST_WALL_PAYER && tile == LAST_WALL_TILE)
                    for (other in 1..2) event(CompetitionMahjongRoundActionKind.PASS, other, tile)
                } else passAfter(seat, tile)
            }
        }
        val scoring = CompetitionMahjongScoring.WMO_2021_KONGS
        val opening = roundOpening(wall, scoring)
        return NativeCompetitionMahjongSession(0, viewerSeat = viewer, scoring = scoring).use { session ->
            check(session.restore(withJournal(opening, journal.bytes(), viewer)) == RestoreResult.Restored)
            val frame = session.snapshot()
            val local = frame.seats.single { it.seat == frame.viewerSeat }
            if (selfDraw) {
                check(frame.phase == CompetitionMahjongRoundPhase.DISCARD && frame.currentSeat == viewer &&
                    frame.drawnTile == LAST_WALL_TILE && local.concealedTiles.sorted() == hand + LAST_WALL_TILE)
            } else {
                check(frame.phase == CompetitionMahjongRoundPhase.CLAIM && frame.pendingSeat == payer &&
                    frame.pendingTile == LAST_WALL_TILE && local.concealedTiles.sorted() == hand)
            }
            check(frame.wallRemaining == 0 && local.flowers.size == 2 &&
                frame.seats.filter { it.seat != frame.viewerSeat }.all { it.concealedTiles.isEmpty() })
            val option = WinningTurn(hand, LAST_WALL_TILE, payer, flowers = local.flowers)
            if (decision == null) return@use option
            require(decision == CompetitionMahjongRoundActionKind.WIN || decision == CompetitionMahjongRoundActionKind.PASS)
            if (selfDraw && decision == CompetitionMahjongRoundActionKind.PASS) {
                // Choosing to discard the final draw lets the other three seats pass in this fixture.
                journal.event(CompetitionMahjongRoundActionKind.DISCARD, viewer, LAST_WALL_TILE)
                journal.passAfter(viewer, LAST_WALL_TILE)
                check(session.restore(withJournal(opening, journal.bytes(), viewer)) == RestoreResult.Restored)
            } else {
                val action = CompetitionMahjongAction(decision, LAST_WALL_TILE)
                check(action in session.legalActions())
                val applied = session.apply(action)
                check(applied.accepted && !applied.falseWin)
            }
            val result = session.snapshot()
            if (decision == CompetitionMahjongRoundActionKind.PASS) {
                check(result.phase == CompetitionMahjongRoundPhase.EXHAUSTIVE_DRAW &&
                    result.winnerSeat == null && result.netScores.all { it == 0 })
                option
            } else {
                val fan = result.winningFan
                val payment = 8 + fan.totalFan
                val expected = if (selfDraw) listOf(-payment, -payment, -payment, 3 * payment)
                    else listOf(payment + 16, -8, -8, -payment)
                val fanId = if (selfDraw) 44 else 45
                val otherLastTileFanId = if (selfDraw) 45 else 44
                check(result.phase == CompetitionMahjongRoundPhase.WON && result.winnerSeat == frame.viewerSeat &&
                    result.payerSeat == payer && result.winningTile == LAST_WALL_TILE && fan.qualifies &&
                    fan.entries.any { it.id == fanId && it.points == 8 && it.count == 1 } &&
                    fan.entries.none { it.id == otherLastTileFanId || it.id == 80 } &&
                    fan.totalFan == fan.fanWithoutFlowers + local.flowers.size &&
                    result.netScores == expected)
                option.copy(totalFan = fan.totalFan, netScores = result.netScores, qualifyingFan = fan.fanWithoutFlowers)
            }
        }
    }

    /** Verify the actual rejected claim on a disposable round before showing the teaching hand. */
    fun verifyFalseWin(id: String): List<Int> {
        val exercise = falseWins.getValue(id)
        return NativeCompetitionMahjongSession(0, scoring = CompetitionMahjongScoring.WMO_2021).use { session ->
            check(session.restore(dealerOpening(exercise.opening, listOf(28), CompetitionMahjongScoring.WMO_2021)) ==
                RestoreResult.Restored)
            val claim = replayDiscard(session, exercise.discard, listOf(28), payer = 1)
            check(claim.phase == CompetitionMahjongRoundPhase.CLAIM && claim.pendingSeat == 1 && claim.pendingTile == 28)
            val hand = claim.seats.first().concealedTiles.sorted()
            check(hand == exercise.opening.toMutableList().apply { remove(exercise.discard) }.sorted())
            check(claim.seats.drop(1).all { it.concealedTiles.isEmpty() })
            check(session.legalActions().none { it.kind == CompetitionMahjongRoundActionKind.WIN })
            val win = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.WIN, 28)
            val decision = session.apply(win)
            val result = session.snapshot()
            check(decision.accepted && decision.falseWin && result.winnerSeat == null &&
                result.seats.first().winDisabled && result.netScores == listOf(
                    -3 * exercise.payment, exercise.payment, exercise.payment, exercise.payment))
            hand
        }
    }

    fun verifySevenPairs(): List<Int> = verifyDealerWin(dealerHand, CompetitionMahjongScoring.LEGACY) { fan ->
        fan.entries.any { it.id == SEVEN_PAIRS && it.points == 24 }
    }

    fun verifyNineGates(): List<Int> {
        // The dealer's fourteenth tile is the extra five; keep the wall order before sorting the display hand.
        val hand = listOf(0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 8, 8, 4)
        return verifyDealerWin(hand, CompetitionMahjongScoring.WMO_2021) { fan ->
            fan.entries.any { it.id == NINE_GATES && it.points == 88 } &&
                fan.entries.any { it.id == FULLY_CONCEALED_SELF_DRAW && it.points == 4 } &&
                fan.entries.none { it.id == TERMINAL_OR_HONOR_PUNG }
        }
    }

    fun verifyAllGreen(): List<Int> = verifyDealerWin(
        listOf(10, 11, 12, 14, 14, 14, 16, 16, 16, 32, 32, 32, 11, 11),
        CompetitionMahjongScoring.WMO_2021,
    ) { fan ->
        exactFan(fan, mapOf(3 to (88 to 1), 33 to (16 to 1), 50 to (6 to 1),
            56 to (4 to 1), 59 to (2 to 1), 78 to (1 to 1)), 117)
    }

    fun verifyTerminals(): List<Int> = verifyDealerWin(
        listOf(0, 0, 0, 8, 8, 8, 9, 9, 9, 17, 17, 17, 18, 18),
        CompetitionMahjongScoring.WMO_2021,
    ) { fan ->
        exactFan(fan, mapOf(8 to (64 to 1), 12 to (64 to 1), 56 to (4 to 1),
            65 to (2 to 2), 79 to (1 to 1)), 137)
    }

    /** Full fan sets also reject accidentally included low fans and wrong multiplicities. */
    private fun exactFan(fan: CompetitionMahjongFanView, entries: Map<Int, Pair<Int, Int>>, total: Int) =
        fan.errorCode == 0 && fan.structureValid && fan.fanWithoutFlowers == total && fan.totalFan == total &&
            fan.entries.size == entries.size && fan.entries.associate { it.id to (it.points to it.count) } == entries

    private fun verifyDealerWin(
        openingHand: List<Int>,
        scoring: CompetitionMahjongScoring,
        verifyFan: (CompetitionMahjongFanView) -> Boolean,
    ): List<Int> = NativeCompetitionMahjongSession(0, scoring = scoring).use { session ->
        check(session.restore(dealerOpening(openingHand, scoring = scoring)) == RestoreResult.Restored) {
            "训练牌局无法通过 Native 恢复"
        }
        val initial = session.snapshot()
        val hand = initial.seats.single { it.seat == initial.viewerSeat }.concealedTiles.sorted()
        check(initial.phase == CompetitionMahjongRoundPhase.DISCARD && initial.currentSeat == initial.viewerSeat) {
            "训练牌局未停在本机出牌阶段"
        }
        check(hand == openingHand.sorted() && initial.seats.filter { it.seat != initial.viewerSeat }.all { it.concealedTiles.isEmpty() }) {
            "训练牌局的本机手牌或隐私视图不一致"
        }
        val win = checkNotNull(session.legalActions().singleOrNull { it.kind == CompetitionMahjongRoundActionKind.WIN }) {
            "训练牌局没有合法和牌动作"
        }
        val result = session.apply(win)
        check(result.accepted && !result.falseWin) { "训练牌局和牌动作被拒绝" }
        val settled = session.snapshot()
        check(settled.phase == CompetitionMahjongRoundPhase.WON && settled.payerSeat == null &&
            settled.winnerSeat == initial.viewerSeat && settled.winningFan.qualifies &&
            verifyFan(settled.winningFan)) { "训练牌局的结算与题面不一致" }
        hand
    }

    fun discardOpeningHand(id: String = DISCARD_PUZZLE_ID): List<Int> {
        val puzzle = discards.getValue(id)
        return NativeCompetitionMahjongSession(0, scoring = puzzle.scoring).use { session ->
            check(session.restore(dealerOpening(puzzle.openingHand, puzzle.draws, puzzle.scoring, puzzle.replacements)) ==
                RestoreResult.Restored)
            val frame = session.snapshot()
            check(frame.phase == CompetitionMahjongRoundPhase.DISCARD && frame.currentSeat == 0 && frame.viewerSeat == 0)
            check(frame.seats.drop(1).all { it.concealedTiles.isEmpty() })
            frame.seats.first().concealedTiles.sorted().also { check(it == puzzle.openingHand.sorted()) }
        }
    }

    data class WinningTurn(
        val hand: List<Int>,
        val tile: Int,
        val payerSeat: Int?,
        val totalFan: Int? = null,
        val netScores: List<Int> = emptyList(),
        val flowers: List<Int> = emptyList(),
        val qualifyingFan: Int? = null,
    )

    /** Replays the fixed teaching line through the local draw or an opponent's pending discard. */
    fun playDiscard(tile: Int, id: String, settle: Boolean = false): WinningTurn? {
        val puzzle = discards.getValue(id)
        val nextDraws = puzzle.draws
        return NativeCompetitionMahjongSession(0, scoring = puzzle.scoring).use { session ->
            check(session.restore(dealerOpening(puzzle.openingHand, nextDraws, puzzle.scoring, puzzle.replacements)) ==
                RestoreResult.Restored)
            val payer = nextDraws.size.takeIf { puzzle.fromDiscard }
            val frame = replayDiscard(session, tile, nextDraws, payer)
            val winningTile = puzzle.replacements.lastOrNull() ?: nextDraws.last()
            if (payer == null) check(frame.currentSeat == 0 && frame.drawnTile == winningTile)
            else check(frame.phase == CompetitionMahjongRoundPhase.CLAIM && frame.pendingSeat == payer &&
                frame.pendingTile == winningTile && frame.drawnTile == null)
            val win = session.legalActions().singleOrNull { it.kind == CompetitionMahjongRoundActionKind.WIN } ?: return@use null
            val hand = frame.seats.first().concealedTiles.sorted()
            val flowers = if (puzzle.replacements.isEmpty()) emptyList() else frame.seats.first().flowers.also {
                check(it == listOf(nextDraws.last()) + puzzle.replacements.dropLast(1))
            }
            if (!settle) return@use WinningTurn(hand, winningTile, payer, flowers = flowers)
            val accepted = session.apply(win)
            val result = session.snapshot()
            check(accepted.accepted && !accepted.falseWin && result.phase == CompetitionMahjongRoundPhase.WON &&
                result.winnerSeat == 0 && result.payerSeat == payer && result.winningTile == winningTile &&
                result.winningFan.qualifies &&
                result.winningFan.entries.any { it.id == puzzle.fanId && it.points == puzzle.patternPoints })
            check(result.winningFan.entries.none { it.id in puzzle.excludedFans })
            // 单组分值和组数分别核对，例如两组双同刻各计 2 番。
            puzzle.additionalFans.forEach { (fanId, points, count) ->
                check(result.winningFan.entries.any { it.id == fanId && it.points == points && it.count == count })
            }
            if (id == TRIPLE_PUNG_DISCARD_ID) {
                check(result.winningFan.entries.none { it.id == 65 })
            }
            if (id == FULL_FLUSH_DISCARD_ID) {
                check(result.winningFan.entries.none { it.id == ONE_VOIDED_SUIT || it.id == NO_HONORS })
            }
            if (id == REVERSIBLE_DISCARD_ID) {
                check(result.winningFan.entries.none { it.id == 75 })
            }
            if (flowers.isNotEmpty()) {
                val fan = result.winningFan
                check(fan.fanWithoutFlowers >= 8 && fan.totalFan == fan.fanWithoutFlowers + flowers.size &&
                    fan.entries.any { it.id == 81 && it.points == 1 && it.count == flowers.size } &&
                    fan.entries.none { it.id == 46 })
            }
            WinningTurn(hand, winningTile, payer, result.winningFan.totalFan, result.netScores, flowers,
                result.winningFan.fanWithoutFlowers)
        }
    }

    private fun replayDiscard(
        session: NativeCompetitionMahjongSession, tile: Int, nextDraws: List<Int>, payer: Int?,
    ): CompetitionMahjongPublicView {
        val action = CompetitionMahjongAction(CompetitionMahjongRoundActionKind.DISCARD, tile)
        require(action in session.legalActions())
        check(session.apply(action).accepted)
        val opening = session.serialize()
        val journal = TrainingJournal().apply {
            passAfter(0, tile)
            for (seat in 1..(payer ?: nextDraws.lastIndex)) {
                val discarded = nextDraws[seat - 1]
                event(CompetitionMahjongRoundActionKind.DRAW, seat)
                event(CompetitionMahjongRoundActionKind.DISCARD, seat, discarded)
                if (seat == payer) {
                    for (other in 1..3) if (other != payer) event(CompetitionMahjongRoundActionKind.PASS, other, discarded)
                } else passAfter(seat, discarded)
            }
            if (payer == null) event(CompetitionMahjongRoundActionKind.DRAW, 0)
        }
        val round = opening.copyOfRange(12, opening.size - 4)
        check(session.restore(withJournal(round, journal.bytes())) == RestoreResult.Restored)
        return session.snapshot()
    }

    private class TrainingJournal {
        private val events = mutableListOf<Byte>()
        fun event(kind: CompetitionMahjongRoundActionKind, seat: Int, value: Int = 0) {
            events.addAll(listOf(kind.code.toByte(), seat.toByte(), value.toByte(), 0))
        }
        fun passAfter(discarder: Int, tile: Int) {
            for (offset in 1..3) event(CompetitionMahjongRoundActionKind.PASS, (discarder + offset) % 4, tile)
        }
        fun bytes() = events.toByteArray()
    }

    /** Native verifies the complete physical wall before dealing. */
    private fun dealerOpening(
        hand: List<Int>,
        draws: List<Int> = emptyList(),
        scoring: CompetitionMahjongScoring = CompetitionMahjongScoring.LEGACY,
        replacements: List<Int> = emptyList(),
    ): ByteArray {
        val dealerSlots = listOf(0, 1, 2, 3, 16, 17, 18, 19, 32, 33, 34, 35, 48, 49)
        val fixed = dealerSlots.zip(hand) + draws.mapIndexed { index, tile -> 53 + index to tile } +
            replacements.mapIndexed { index, tile -> 143 - index to tile }
        return withJournal(roundOpening(fixed, scoring), byteArrayOf())
    }

    private fun roundOpening(fixed: List<Pair<Int, Int>>, scoring: CompetitionMahjongScoring): ByteArray =
        roundOpening(fixedWall(fixed), scoring)

    private fun fixedWall(fixed: List<Pair<Int, Int>>): IntArray {
        val wall = IntArray(144) { -1 }
        val remaining = (0..41).flatMap { tile -> List(if (tile < 34) 4 else 1) { tile } }.toMutableList()
        fixed.forEach { (slot, tile) ->
            check(wall[slot] == -1)
            check(remaining.remove(tile))
            wall[slot] = tile
        }
        val rest = remaining.iterator()
        for (slot in wall.indices) if (wall[slot] < 0) wall[slot] = rest.next()
        check(!rest.hasNext())
        return wall
    }

    private fun roundOpening(wall: IntArray, scoring: CompetitionMahjongScoring): ByteArray {
        val round = ByteBuffer.allocate(151).order(ByteOrder.LITTLE_ENDIAN)
        round.put("MOCM".toByteArray(Charsets.US_ASCII)).put(byteArrayOf(scoring.recordVersion.toByte(), 0, 0))
        wall.forEach { round.put(it.toByte()) }
        return round.array()
    }

    private fun withJournal(previous: ByteArray, suffix: ByteArray, viewer: Int = 0): ByteArray {
        val previousEvents = if (previous.size == 151) byteArrayOf() else previous.copyOfRange(155, previous.size - 4)
        val events = previousEvents + suffix
        check(events.size % 4 == 0)
        val round = ByteBuffer.allocate(159 + events.size).order(ByteOrder.LITTLE_ENDIAN)
        round.put(previous, 0, 151).putInt(events.size / 4).put(events)
        var hash = 2166136261u
        for (index in 0 until round.position()) hash = (hash xor round.array()[index].toUByte().toUInt()) * 16777619u
        round.putInt(hash.toInt())

        // The viewer-bound MCMS envelope is the public Native restore entry point.
        val record = ByteBuffer.allocate(round.capacity() + 16).order(ByteOrder.LITTLE_ENDIAN)
        record.put("MCMS".toByteArray(Charsets.US_ASCII)).put(byteArrayOf(previous[4], viewer.toByte(), 0, 0))
            .putInt(round.capacity()).put(round.array())
        val crc = CRC32().apply { update(record.array(), 0, record.position()) }.value.toInt()
        return record.putInt(crc).array()
    }
}
