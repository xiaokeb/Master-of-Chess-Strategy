package com.masterofchessstrategy.games.competition_mahjong.challenge

import org.junit.Assert.*
import org.junit.Test
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.time.LocalDate
import java.util.zip.CRC32
import kotlin.random.Random

class CompetitionMahjongChallengeLibraryTest {
    @Test fun onlyMatchingScoredFanIdsProduceTrainingQueries() {
        for (id in 1..81) {
            val name = CompetitionMahjongChallenges.fanName(id)
            assertEquals("#$id $name", CompetitionMahjongChallenges.trainingQuery(id, name))
            assertNull(CompetitionMahjongChallenges.trainingQuery(id, CompetitionMahjongChallenges.fanName(id % 81 + 1)))
        }
        for (invalid in listOf(null, 0, 82, Int.MAX_VALUE)) {
            assertNull(CompetitionMahjongChallenges.trainingQuery(invalid, "花牌"))
        }
    }

    @Test fun pastedReviewLabelsAndFullWidthInputKeepFanIdsSeparateFromPuzzleNumbers() {
        val all = CompetitionMahjongChallengeLibrary.challenges
        fun search(text: String) = CompetitionMahjongChallenges.catalog(query = text)
        for (id in 1..81) {
            val label = CompetitionMahjongChallenges.fanName(id)
            val expected = all.filter { id in it.sourceFanIds }
            assertEquals(expected, search("#$id $label"))
            assertEquals(expected, search("　＃　$id　$label　"))
        }
        assertEquals(listOf(all[80]), search("８１"))
        assertEquals(listOf(all[0], all[25]), search("＃８１　花牌"))
        assertEquals(search("#4"), search("＃０4"))
        for (invalid in listOf("＃１ 花牌", "#81 花", "＃８２", "#81 #1", "#-1", "＃８ １", "#99999999999")) {
            assertTrue(invalid, search(invalid).isEmpty())
        }
    }

    @Test fun allFanReferencesAreSearchableIncludingExcludedPatterns() {
        val all = CompetitionMahjongChallengeLibrary.challenges
        for (fan in 1..81) {
            val expected = all.filter { fan in it.sourceFanIds }
            assertEquals(expected, CompetitionMahjongChallenges.catalog(query = "#$fan"))
            val byName = CompetitionMahjongChallenges.catalog(query = CompetitionMahjongChallenges.fanName(fan))
            assertTrue(byName.containsAll(expected))
        }
        assertEquals(listOf(12, 15, 78, 80),
            CompetitionMahjongChallenges.catalog(query = " 九莲宝灯 ").map { all.indexOf(it) + 1 })
        assertTrue(all[78] in CompetitionMahjongChallenges.catalog(query = "四归一"))
        assertEquals(listOf(all[77]), CompetitionMahjongChallenges.catalog(query = "九莲听风"))
        assertEquals(listOf(all[77]), CompetitionMahjongChallenges.catalog(query = "78"))
        assertEquals(listOf(all[83]), CompetitionMahjongChallenges.catalog(query = "84"))
        assertEquals(listOf(all[84]), CompetitionMahjongChallenges.catalog(query = "85"))
        assertEquals(listOf(all[85]), CompetitionMahjongChallenges.catalog(query = "86"))
        assertEquals(listOf(all[86]), CompetitionMahjongChallenges.catalog(query = "87"))
        for (invalid in listOf("#", "#0", "#82", "0", "88", "没有这种番")) {
            assertTrue(CompetitionMahjongChallenges.catalog(query = invalid).isEmpty())
        }
    }

    @Test fun filteredRandomHonorsFanLevelThemeAndUnlockPosition() {
        val all = CompetitionMahjongChallengeLibrary.challenges
        val progress = CompetitionMahjongChallengeProgress(all.take(77).map { it.id }.toSet())
        val source = Random(1)
        assertNull(CompetitionMahjongChallenges.random(progress, source, query = "80"))
        assertNull(CompetitionMahjongChallenges.random(progress, source, level = CompetitionMahjongChallengeLevel.EASY, query = "78"))
        assertNull(CompetitionMahjongChallenges.random(progress, source, theme = CompetitionMahjongChallengeTheme.THRESHOLD, query = "78"))
        assertEquals(all[77], CompetitionMahjongChallenges.random(progress, source, all[77].theme, all[77].level, "78"))
        assertEquals(setOf(12, 15, 78), List(50) {
            all.indexOf(checkNotNull(CompetitionMahjongChallenges.random(progress, source, query = "#4"))) + 1
        }.toSet())
    }

    @Test fun hiddenPungsReferenceTileHogAndExcludeTwoConcealedPungs() {
        val id = CompetitionMahjongPracticePosition.HIDDEN_SETS_DISCARD_ID
        val challenge = CompetitionMahjongChallengeLibrary.challenges.single { it.id == id }
        assertEquals(setOf(33, 64, 66), challenge.sourceFanIds)
    }

    @Test fun catalogHasFourLevelsThemesAndTraceableOfficialFanIds() {
        val values = CompetitionMahjongChallengeLibrary.challenges
        assertEquals(87, values.size)
        assertEquals(values.size, values.map { it.id }.toSet().size)
        CompetitionMahjongChallengeLevel.entries.forEach { level ->
            assertEquals(if (level == CompetitionMahjongChallengeLevel.MASTER) 78 else 3, values.count { it.level == level })
        }
        CompetitionMahjongChallengeTheme.entries.forEach { theme ->
            assertTrue(values.any { it.theme == theme })
        }
        values.forEach { challenge ->
            assertTrue(challenge.sourceFanIds.all { it in 1..81 })
            when {
                CompetitionMahjongPracticePosition.isFalseWinReview(challenge.id) ->
                    assertEquals("3.11.6", challenge.sourceRuleSection)
                challenge.id == CompetitionMahjongPracticePosition.PUNG_PRIORITY_ID ->
                    assertEquals("3.6.7", challenge.sourceRuleSection)
                challenge.id == CompetitionMahjongPracticePosition.WIN_PRIORITY_ID ->
                    assertEquals("3.7.1", challenge.sourceRuleSection)
                challenge.id == CompetitionMahjongPracticePosition.CLOSEST_WIN_ID ->
                    assertEquals("3.7.2（4）", challenge.sourceRuleSection)
                else -> assertTrue(challenge.sourceFanIds.isNotEmpty())
            }
            val expected = if (CompetitionMahjongPracticePosition.isDiscardTraining(challenge.id) ||
                CompetitionMahjongPracticePosition.isResponseTraining(challenge.id) ||
                CompetitionMahjongPracticePosition.isKongDrawTraining(challenge.id)) 0 else 1
            assertEquals(expected, challenge.choices.count { it.id == challenge.correctChoiceId })
        }
    }

    @Test fun priorFifteenQuestionPrefixAndRewardsStayStableWhileNewRulesUnlockInOrder() {
        val values = CompetitionMahjongChallengeLibrary.challenges
        val oldIds = listOf("seven-plus-flowers", "last-wall-self-draw", "edge-wait", "four-identical-chows",
            "exact-eight", "concealed-self-draw", "seven-pairs-exclusion", "seven-honors-unconnected",
            "robbing-fourth", "four-wind-pungs", "four-kongs", "nine-gates", "live-seven-pairs",
            "discard-for-seven-pairs", "live-nine-gates-exclusion")
        assertEquals(oldIds, values.take(15).map { it.id })
        var progress = CompetitionMahjongChallengeProgress(oldIds.toSet(), oldIds.last())
        assertEquals(oldIds.toSet(), checkNotNull(CompetitionMahjongChallengeProgressCodec.decode(
            CompetitionMahjongChallengeProgressCodec.encode(progress))).completedIds)
        assertEquals(EndgameRewardTotals(15, 15, 690), competitionChallengeRewards(progress.completedIds))
        val green = values[15]
        val terminals = values[16]
        assertTrue(progress.isUnlocked(green.id))
        assertFalse(progress.isUnlocked(terminals.id))
        val session = CompetitionMahjongChallengeSession(green)
        assertFalse(session.answer("b").completed)
        assertTrue(session.answer("a").completed)
        progress = progress.complete(green.id)
        assertTrue(progress.isUnlocked(terminals.id))
        assertEquals(EndgameRewardTotals(16, 16, 770), competitionChallengeRewards(progress.completedIds))
        val terminalSession = CompetitionMahjongChallengeSession(terminals)
        assertFalse(terminalSession.answer("b").completed)
        assertTrue(terminalSession.answer("c").completed)
        progress = progress.complete(terminals.id)
        assertEquals(progress.completedIds, progress.complete(terminals.id).completedIds)
        assertEquals(values.take(17).map { it.id }.toSet(), progress.completedIds)
        assertEquals(EndgameRewardTotals(17, 17, 850), competitionChallengeRewards(progress.completedIds))
        val orphans = values[17]
        assertEquals(CompetitionMahjongPracticePosition.ORPHANS_DISCARD_ID, orphans.id)
        assertTrue(progress.isUnlocked(orphans.id))
        val restored = checkNotNull(CompetitionMahjongChallengeProgressCodec.decode(
            CompetitionMahjongChallengeProgressCodec.encode(progress)))
        assertEquals(progress.completedIds, restored.completedIds)
        progress = restored.complete(orphans.id)
        assertEquals(EndgameRewardTotals(18, 18, 930), competitionChallengeRewards(progress.completedIds))
        assertEquals(values.take(18).map { it.id }.toSet(), progress.completedIds)
        for ((id, points) in listOf(CompetitionMahjongPracticePosition.PURE_STRAIGHT_DISCARD_ID to 1010,
            CompetitionMahjongPracticePosition.MIXED_TRIPLE_CHOW_DISCARD_ID to 1090,
            CompetitionMahjongPracticePosition.FOUR_CONCEALED_CLAIM_ID to 1170,
            CompetitionMahjongPracticePosition.WRONG_TILE_ID to 1250,
            CompetitionMahjongPracticePosition.NOT_READY_ID to 1330,
            CompetitionMahjongPracticePosition.ROB_KONG_ID to 1410,
            CompetitionMahjongPracticePosition.TRIPLE_PUNG_DISCARD_ID to 1490,
            CompetitionMahjongPracticePosition.FLOWER_REPLACEMENT_ID to 1570,
            CompetitionMahjongPracticePosition.LAST_WALL_CLAIM_ID to 1650,
            CompetitionMahjongPracticePosition.LAST_WALL_SELF_DRAW_ID to 1730,
            CompetitionMahjongPracticePosition.CONCEALED_KONG_DRAW_ID to 1810,
            CompetitionMahjongPracticePosition.EXPOSED_KONG_DRAW_ID to 1890,
            CompetitionMahjongPracticePosition.ADDED_KONG_DRAW_ID to 1970,
            CompetitionMahjongPracticePosition.BELOW_MINIMUM_ID to 2050,
            CompetitionMahjongPracticePosition.FULL_FLUSH_DISCARD_ID to 2130,
            CompetitionMahjongPracticePosition.MIXED_STRAIGHT_DISCARD_ID to 2210,
            CompetitionMahjongPracticePosition.REVERSIBLE_DISCARD_ID to 2290,
            CompetitionMahjongPracticePosition.ALL_TYPES_DISCARD_ID to 2370,
            CompetitionMahjongPracticePosition.PUNG_PRIORITY_ID to 2450,
            CompetitionMahjongPracticePosition.WIN_PRIORITY_ID to 2530,
            CompetitionMahjongPracticePosition.CLOSEST_WIN_ID to 2610,
            CompetitionMahjongPracticePosition.SHIFTED_PAIRS_DISCARD_ID to 2690,
            CompetitionMahjongPracticePosition.GREATER_HONORS_DISCARD_ID to 2770,
            CompetitionMahjongPracticePosition.DOUBLE_DRAGON_DISCARD_ID to 2850,
            CompetitionMahjongPracticePosition.ALL_BIG_DISCARD_ID to 2930,
            CompetitionMahjongPracticePosition.ALL_MIDDLE_DISCARD_ID to 3010,
            CompetitionMahjongPracticePosition.ALL_SMALL_DISCARD_ID to 3090,
            CompetitionMahjongPracticePosition.ALL_FIVES_DISCARD_ID to 3170,
            CompetitionMahjongPracticePosition.UPPER_FOUR_DISCARD_ID to 3250,
            CompetitionMahjongPracticePosition.LOWER_FOUR_DISCARD_ID to 3330,
            CompetitionMahjongPracticePosition.LITTLE_DRAGONS_DISCARD_ID to 3410,
            CompetitionMahjongPracticePosition.BIG_DRAGONS_DISCARD_ID to 3490,
            CompetitionMahjongPracticePosition.LITTLE_WINDS_DISCARD_ID to 3570,
            CompetitionMahjongPracticePosition.MIXED_SHIFT_DISCARD_ID to 3650,
            CompetitionMahjongPracticePosition.PURE_SHIFT_DISCARD_ID to 3730,
            CompetitionMahjongPracticePosition.FOUR_SHIFT_DISCARD_ID to 3810,
            CompetitionMahjongPracticePosition.MIXED_PUNGS_DISCARD_ID to 3890,
            CompetitionMahjongPracticePosition.PURE_PUNGS_DISCARD_ID to 3970,
            CompetitionMahjongPracticePosition.FOUR_PUNGS_DISCARD_ID to 4050,
            CompetitionMahjongPracticePosition.HONOR_SETS_DISCARD_ID to 4130,
            CompetitionMahjongPracticePosition.OUTSIDE_SETS_DISCARD_ID to 4210,
            CompetitionMahjongPracticePosition.EVEN_SETS_DISCARD_ID to 4290,
            CompetitionMahjongPracticePosition.HIDDEN_SETS_DISCARD_ID to 4370,
            CompetitionMahjongPracticePosition.TWIN_DRAGON_DISCARD_ID to 4450,
            CompetitionMahjongPracticePosition.KNITTED_DRAGON_DISCARD_ID to 4530,
            CompetitionMahjongPracticePosition.DOUBLE_HIDDEN_DISCARD_ID to 4610,
            CompetitionMahjongPracticePosition.MATCHING_CHOW_DISCARD_ID to 4690,
            CompetitionMahjongPracticePosition.DOUBLE_KONG_ID to 4770,
            CompetitionMahjongPracticePosition.CHICKEN_ID to 4850,
            CompetitionMahjongPracticePosition.MELDED_ID to 4930,
            CompetitionMahjongPracticePosition.EDGE_CLAIM_ID to 5010,
            CompetitionMahjongPracticePosition.CLOSED_CLAIM_ID to 5090,
            CompetitionMahjongPracticePosition.PAIR_CLAIM_ID to 5170,
            CompetitionMahjongPracticePosition.MULTI_EDGE_ID to 5250,
            CompetitionMahjongPracticePosition.MULTI_MIDDLE_ID to 5330,
            CompetitionMahjongPracticePosition.MULTI_PAIR_ID to 5410,
            CompetitionMahjongPracticePosition.BIG_WINDS_DISCARD_ID to 5490,
            CompetitionMahjongPracticePosition.GREEN_DISCARD_ID to 5570,
            CompetitionMahjongPracticePosition.TERMINALS_DISCARD_ID to 5650,
            CompetitionMahjongPracticePosition.GATES_FIVE_DISCARD_ID to 5730,
            CompetitionMahjongPracticePosition.FOUR_CHOWS_DISCARD_ID to 5810,
            CompetitionMahjongPracticePosition.GATES_ONE_DISCARD_ID to 5890,
            CompetitionMahjongPracticePosition.LESSER_HONORS_DISCARD_ID to 5970,
            CompetitionMahjongPracticePosition.THREE_WINDS_DISCARD_ID to 6050,
            CompetitionMahjongPracticePosition.TWO_DRAGONS_DISCARD_ID to 6130,
            CompetitionMahjongPracticePosition.TRIPLE_KONG_ID to 6210,
            CompetitionMahjongPracticePosition.FOUR_KONG_ID to 6290,
            CompetitionMahjongPracticePosition.MIXED_TRIPLE_KONG_ID to 6370,
            CompetitionMahjongPracticePosition.MIXED_FOUR_KONG_ID to 6450)) {
            assertTrue(progress.isUnlocked(id))
            progress = progress.complete(id)
            assertEquals(EndgameRewardTotals(progress.completedIds.size, progress.completedIds.size, points),
                competitionChallengeRewards(progress.completedIds))
        }
    }

    @Test fun existingEightyFiveClearsUnlockOnlyTheFirstMixedKong() {
        val old = CompetitionMahjongChallengeLibrary.challenges.take(85).map { it.id }
        val codec = CompetitionMahjongChallengeProgressCodec
        val restored = checkNotNull(codec.decode(codec.encode(CompetitionMahjongChallengeProgress(old.toSet(), old.last()))))
        assertEquals(EndgameRewardTotals(85, 85, 6290), competitionChallengeRewards(restored.completedIds))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.MIXED_TRIPLE_KONG_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.MIXED_FOUR_KONG_ID))
    }

    @Test fun existingEightyThreeClearsUnlockOnlyTripleKong() {
        val old = CompetitionMahjongChallengeLibrary.challenges.take(83).map { it.id }
        val codec = CompetitionMahjongChallengeProgressCodec
        val restored = checkNotNull(codec.decode(codec.encode(CompetitionMahjongChallengeProgress(old.toSet(), old.last()))))
        assertEquals(EndgameRewardTotals(83, 83, 6130), competitionChallengeRewards(restored.completedIds))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.TRIPLE_KONG_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.FOUR_KONG_ID))
    }

    @Test fun existingEightyClearsUnlockOnlyTheNextHonorsPuzzle() {
        val old = CompetitionMahjongChallengeLibrary.challenges.take(80).map { it.id }
        val codec = CompetitionMahjongChallengeProgressCodec
        val restored = checkNotNull(codec.decode(codec.encode(CompetitionMahjongChallengeProgress(old.toSet(), old.last()))))
        assertEquals(EndgameRewardTotals(80, 80, 5890), competitionChallengeRewards(restored.completedIds))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.LESSER_HONORS_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.THREE_WINDS_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.TWO_DRAGONS_DISCARD_ID))
    }

    @Test fun highFanProgressResumesAtNineGatesWithExistingRewards() {
        val old = CompetitionMahjongChallengeLibrary.challenges.take(77).map { it.id }
        val codec = CompetitionMahjongChallengeProgressCodec
        val restored = checkNotNull(codec.decode(codec.encode(CompetitionMahjongChallengeProgress(old.toSet(), old.last()))))
        assertEquals(CompetitionMahjongPracticePosition.TERMINALS_DISCARD_ID, restored.lastChallengeId)
        assertEquals(EndgameRewardTotals(77, 77, 5650), competitionChallengeRewards(restored.completedIds))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.GATES_FIVE_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.FOUR_CHOWS_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.GATES_ONE_DISCARD_ID))
    }

    @Test fun seventyFourClearsPreserveRewardsAndUnlockOnlyBigWinds() {
        val old = CompetitionMahjongChallengeLibrary.challenges.take(74).map { it.id }
        val codec = CompetitionMahjongChallengeProgressCodec
        val progress = checkNotNull(codec.decode(codec.encode(CompetitionMahjongChallengeProgress(old.toSet(), old.last()))))
        assertEquals(CompetitionMahjongPracticePosition.MULTI_PAIR_ID, progress.lastChallengeId)
        assertEquals(EndgameRewardTotals(74, 74, 5410), competitionChallengeRewards(progress.completedIds))
        assertTrue(progress.isUnlocked(CompetitionMahjongPracticePosition.BIG_WINDS_DISCARD_ID))
        assertFalse(progress.isUnlocked(CompetitionMahjongPracticePosition.GREEN_DISCARD_ID))
        assertFalse(progress.isUnlocked(CompetitionMahjongPracticePosition.TERMINALS_DISCARD_ID))
    }

    @Test fun fortyTwoClearsUnlockOnlyTheFirstRankExercise() {
        val old = CompetitionMahjongChallengeLibrary.challenges.take(42).map { it.id }
        assertEquals(CompetitionMahjongPracticePosition.DOUBLE_DRAGON_DISCARD_ID, old.last())
        val bytes = CompetitionMahjongChallengeProgressCodec.encode(CompetitionMahjongChallengeProgress(old.toSet(), old.last()))
        val restored = checkNotNull(CompetitionMahjongChallengeProgressCodec.decode(bytes))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.ALL_BIG_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.ALL_MIDDLE_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.ALL_SMALL_DISCARD_ID))
        assertEquals(EndgameRewardTotals(42, 42, 2850), competitionChallengeRewards(restored.completedIds))
        assertArrayEquals(bytes, CompetitionMahjongChallengeProgressCodec.encode(restored))
    }

    @Test fun allOfficialFanNumbersAreReferencedAcrossTheCatalog() {
        val references = CompetitionMahjongChallengeLibrary.challenges.flatMap { it.sourceFanIds }
        assertEquals((1..81).toSet(), references.toSet())
    }

    @Test fun waitClassificationRequiresTheRightAnswerBeforeSettlement() {
        val library = CompetitionMahjongChallengeLibrary.challenges
        val codec = CompetitionMahjongChallengeProgressCodec
        val old = CompetitionMahjongChallengeProgress(library.take(68).map { it.id }.toSet())
        var progress = checkNotNull(codec.decode(codec.encode(old)))
        val answers = listOf("77", "78", "79", "multi", "multi", "multi")
        for ((index, expected) in answers.withIndex()) {
            val challenge = library[68 + index]
            assertTrue(progress.isUnlocked(challenge.id))
            library.drop(69 + index).forEach { assertFalse(progress.isUnlocked(it.id)) }
            val session = CompetitionMahjongChallengeSession(challenge)
            assertThrows(IllegalArgumentException::class.java) { session.confirmWin() }
            for (choice in answers.distinct().filter { it != expected }) {
                val wrong = session.answer(choice)
                assertFalse(wrong.completed)
                assertNull(wrong.roundFan)
                assertTrue(wrong.feedback.orEmpty().contains("听法不对"))
            }
            progress = progress.complete(challenge.id)
            if (index == 2) {
                progress = checkNotNull(codec.decode(codec.encode(progress)))
                assertEquals(EndgameRewardTotals(71, 71, 5170), competitionChallengeRewards(progress.completedIds))
            }
        }
        assertEquals(EndgameRewardTotals(74, 74, 5410), competitionChallengeRewards(progress.completedIds))
    }

    @Test fun savedDailyChoiceSurvivesOpenClaimExpansionAndUnlocksInOrder() {
        // fc476077 的 66 题旧档。扩容后若重新抽题，同一天会选中第 67 题。
        val ids = CompetitionMahjongChallengeLibrary.challenges.take(66).map { it.id }
        val selected = "discard-for-three-suit-double-dragon"
        val date = LocalDate.of(2026, 2, 16)
        val bytes = "MCPZ1\n1\n1\n$selected\n${ids.joinToString(",")}\nDAILY\n$date\n$selected\n23467107\n".toByteArray()
        val codec = CompetitionMahjongChallengeProgressCodec
        val saved = checkNotNull(codec.decode(bytes))
        assertArrayEquals(bytes, codec.encode(saved))
        val chicken = CompetitionMahjongPracticePosition.CHICKEN_ID
        val melded = CompetitionMahjongPracticePosition.MELDED_ID
        val unpinned = CompetitionMahjongChallengeProgress(ids.toSet())
        assertEquals(chicken, CompetitionMahjongChallenges.daily(unpinned, date).id)
        assertEquals(selected, CompetitionMahjongChallenges.daily(saved, date).id)
        assertEquals(EndgameRewardTotals(66, 66, 4770), competitionChallengeRewards(saved.completedIds))
        assertTrue(saved.isUnlocked(chicken))
        assertFalse(saved.isUnlocked(melded))
        val advanced = saved.complete(chicken)
        assertTrue(advanced.isUnlocked(melded))
        val full = advanced.complete(melded)
        val restored = checkNotNull(codec.decode(codec.encode(full)))
        assertEquals(selected, CompetitionMahjongChallenges.daily(restored, date).id)
        assertEquals(EndgameRewardTotals(68, 68, 4930), competitionChallengeRewards(restored.completedIds))
    }

    @Test fun honorsSaveUnlocksOnlyMixedShift() {
        // 校验值取自第 51 题发布版，固定旧主线顺序。
        val old = CompetitionMahjongChallengeLibrary.challenges.take(51).map { it.id }
        val last = CompetitionMahjongPracticePosition.LITTLE_WINDS_DISCARD_ID
        val bytes = "MCPZ1\n1\n1\n$last\n${old.joinToString(",")}\nMAINLINE\n-\n-\ndba02af6\n".toByteArray()
        val restored = checkNotNull(CompetitionMahjongChallengeProgressCodec.decode(bytes))
        assertEquals(last, restored.lastChallengeId)
        assertEquals(EndgameRewardTotals(51, 51, 3570), competitionChallengeRewards(restored.completedIds))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.MIXED_SHIFT_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.PURE_SHIFT_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.FOUR_SHIFT_DISCARD_ID))
        assertArrayEquals(bytes, CompetitionMahjongChallengeProgressCodec.encode(restored))
    }

    @Test fun fivesSaveUnlocksOnlyFirstHonorExercise() {
        // 校验值取自第 48 题发布版，固定旧主线顺序。
        val old = CompetitionMahjongChallengeLibrary.challenges.take(48).map { it.id }
        val last = CompetitionMahjongPracticePosition.LOWER_FOUR_DISCARD_ID
        val bytes = "MCPZ1\n1\n1\n$last\n${old.joinToString(",")}\nMAINLINE\n-\n-\n1b6b8a86\n".toByteArray()
        val restored = checkNotNull(CompetitionMahjongChallengeProgressCodec.decode(bytes))
        assertEquals(last, restored.lastChallengeId)
        assertEquals(EndgameRewardTotals(48, 48, 3330), competitionChallengeRewards(restored.completedIds))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.LITTLE_DRAGONS_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.BIG_DRAGONS_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.LITTLE_WINDS_DISCARD_ID))
        assertArrayEquals(bytes, CompetitionMahjongChallengeProgressCodec.encode(restored))
    }

    @Test fun rankSetSaveKeepsItsRewardsAndUnlocksOnlyAllFives() {
        // 固定旧版 45 题主线存档的校验值，避免编解码同时变动掩盖旧题顺序变化。
        val old = CompetitionMahjongChallengeLibrary.challenges.take(45).map { it.id }
        val last = CompetitionMahjongPracticePosition.ALL_SMALL_DISCARD_ID
        val bytes = "MCPZ1\n1\n1\n$last\n${old.joinToString(",")}\nMAINLINE\n-\n-\n022ea4f6\n".toByteArray()
        val restored = checkNotNull(CompetitionMahjongChallengeProgressCodec.decode(bytes))
        assertEquals(last, restored.lastChallengeId)
        assertEquals(EndgameRewardTotals(45, 45, 3090), competitionChallengeRewards(restored.completedIds))
        assertTrue(restored.isUnlocked(CompetitionMahjongPracticePosition.ALL_FIVES_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.UPPER_FOUR_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.LOWER_FOUR_DISCARD_ID))
        assertArrayEquals(bytes, CompetitionMahjongChallengeProgressCodec.encode(restored))
    }

    @Test fun previousFinalPuzzleStillYieldsOnlyItsOriginalRewardAfterTheNewAppend() {
        val id = CompetitionMahjongPracticePosition.SHIFTED_PAIRS_DISCARD_ID
        val old = CompetitionMahjongChallengeLibrary.challenges.takeWhile { it.id != id }.map { it.id }
        assertEquals(39, old.size)
        assertEquals(CompetitionMahjongPracticePosition.CLOSEST_WIN_ID, old.last())
        val saved = CompetitionMahjongChallengeProgress(old.toSet(), old.last())
        val bytes = CompetitionMahjongChallengeProgressCodec.encode(saved)
        val restored = checkNotNull(CompetitionMahjongChallengeProgressCodec.decode(bytes))
        assertEquals(saved.completedIds, restored.completedIds)
        assertEquals(old.last(), restored.lastChallengeId)
        assertTrue(restored.isUnlocked(id))
        assertEquals(EndgameRewardTotals(39, 39, 2610), competitionChallengeRewards(restored.completedIds))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.GREATER_HONORS_DISCARD_ID))
        assertFalse(restored.isUnlocked(CompetitionMahjongPracticePosition.DOUBLE_DRAGON_DISCARD_ID))
        assertArrayEquals(bytes, CompetitionMahjongChallengeProgressCodec.encode(restored))
    }

    @Test fun sessionKeepsQuestionStableAcrossWrongAnswerAndLocksAfterCorrectAnswer() {
        val challenge = CompetitionMahjongChallengeLibrary.challenge("last-wall-self-draw")!!
        val session = CompetitionMahjongChallengeSession(challenge)
        val wrong = session.answer("b")
        assertFalse(wrong.completed)
        assertEquals(1, wrong.attempts)
        assertSame(challenge, wrong.challenge)

        val correct = session.answer("a")
        assertTrue(correct.completed)
        assertEquals(2, correct.attempts)
        assertTrue(correct.feedback.contains("妙手回春"))
        assertEquals(correct, session.answer("b"))
        assertEquals(0, session.reset().attempts)
    }

    @Test fun mainlineProgressUnlocksExactlyOneNextQuestionAndRejectsGaps() {
        val values = CompetitionMahjongChallengeLibrary.challenges
        var progress = CompetitionMahjongChallengeProgress()
        assertTrue(progress.isUnlocked(values[0].id))
        assertFalse(progress.isUnlocked(values[1].id))
        assertThrows(IllegalArgumentException::class.java) { progress.complete(values[1].id) }

        progress = progress.complete(values[0].id)
        assertTrue(progress.isUnlocked(values[1].id))
        assertFalse(progress.isUnlocked(values[2].id))
        val selected = progress.select(values[1].id, CompetitionMahjongChallengeMode.THEME)
        assertEquals(values[1].id, selected.lastChallengeId)
        assertEquals(CompetitionMahjongChallengeMode.THEME, selected.lastMode)
        assertThrows(IllegalArgumentException::class.java) {
            CompetitionMahjongChallengeProgress(setOf(values[1].id))
        }
    }

    @Test fun progressCodecRoundTripsCanonicalStateAndRejectsDamageOrReordering() {
        val values = CompetitionMahjongChallengeLibrary.challenges
        val base = CompetitionMahjongChallengeProgress().complete(values[0].id)
            .select(values[1].id, CompetitionMahjongChallengeMode.RANDOM)
        val bytes = CompetitionMahjongChallengeProgressCodec.encode(base)
        val decoded = CompetitionMahjongChallengeProgressCodec.decode(bytes)!!
        assertEquals(base.completedIds, decoded.completedIds)
        assertEquals(base.lastChallengeId, decoded.lastChallengeId)
        assertEquals(base.lastMode, decoded.lastMode)

        assertNull(CompetitionMahjongChallengeProgressCodec.decode(bytes.copyOf().also {
            it[it.lastIndex - 2] = (it[it.lastIndex - 2].toInt() xor 1).toByte()
        }))
        assertNull(CompetitionMahjongChallengeProgressCodec.decode(ByteArray(
            CompetitionMahjongChallengeProgressCodec.MAX_BYTES + 1)))

        val text = bytes.toString(Charsets.UTF_8).replace("\n${values[0].id}\n", "\n${values[1].id},${values[0].id}\n")
        assertNull(CompetitionMahjongChallengeProgressCodec.decode(withFixedCrc(text)))
    }

    @Test fun dailyIsStableAndRandomNeverReturnsLockedContent() {
        val values = CompetitionMahjongChallengeLibrary.challenges
        var progress = CompetitionMahjongChallengeProgress()
        repeat(5) { progress = progress.complete(values[it].id) }
        val date = LocalDate.of(2026, 10, 15)
        val daily = CompetitionMahjongChallenges.daily(progress, date)
        assertTrue(progress.isUnlocked(daily.id))
        val fixed = progress.selectDaily(date, daily.id)
        assertEquals(daily.id, CompetitionMahjongChallenges.daily(fixed, date).id)

        repeat(50) {
            val challenge = CompetitionMahjongChallenges.random(progress, Random(it))!!
            assertTrue(progress.isUnlocked(challenge.id))
        }
        assertNull(CompetitionMahjongChallenges.random(progress,
            level = CompetitionMahjongChallengeLevel.MASTER))
    }

    private fun withFixedCrc(text: String): ByteArray {
        val lines = text.split('\n').toMutableList()
        val payload = lines.take(8).joinToString("\n", postfix = "\n")
        lines[8] = CRC32().apply { update(payload.toByteArray(Charsets.UTF_8)) }
            .value.toString(16).padStart(8, '0')
        return lines.joinToString("\n").toByteArray(Charsets.UTF_8)
    }
}
