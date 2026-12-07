package com.masterofchessstrategy.games.lanzhou_fangqi.data

import com.masterofchessstrategy.games.lanzhou_fangqi.LanzhouFangqiLearningContent
import com.masterofchessstrategy.games.lanzhou_fangqi.endgame.FangqiEndgameContent
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.IOException
import java.time.LocalDate
import java.util.Collections

/** Version 1 keeps stable keys for lessons, practices and the endgame mainline. */
internal object FangqiLearningCatalog {
    const val CONTENT_VERSION = 1
    const val MAX_ROWS = 16
    const val READ_LIMIT = MAX_ROWS + 1
    private const val DAILY_PREFIX = "daily:"
    private const val MILLISECONDS_PER_DAY = 86_400_000L
    private val expectedLessons = setOf("opening", "step", "square", "capture", "history", "finish")
    private val legacyPractices = setOf(
        "lfq-practice-square-01", "lfq-practice-double-01", "lfq-practice-block-01",
    )
    private val expectedPractices = legacyPractices + setOf("lfq-practice-interior-01", "lfq-practice-triple-01")
    val legacyKeys: Set<String> = Collections.unmodifiableSet(
        (expectedLessons.map { "lesson:$it" } + legacyPractices.map { "practice:$it" }).toSet(),
    )
    val lessonIds: Set<String> = Collections.unmodifiableSet(
        LanzhouFangqiLearningContent.lessons.map { it.id }.toSet(),
    )
    val practiceIds: Set<String> = Collections.unmodifiableSet(
        LanzhouFangqiLearningContent.practices.map { it.id }.toSet(),
    )
    val endgameIds: List<String> = Collections.unmodifiableList(FangqiEndgameContent.puzzles.map { it.id })
    val keys: Set<String> = Collections.unmodifiableSet(
        (lessonIds.map { "lesson:$it" } + practiceIds.map { "practice:$it" } +
            endgameIds.map { "endgame:$it" }).toSet(),
    )

    init {
        check(lessonIds == expectedLessons && LanzhouFangqiLearningContent.lessons.size == 6)
        check(practiceIds == expectedPractices && LanzhouFangqiLearningContent.practices.size == expectedPractices.size)
        check(keys.size + 1 == MAX_ROWS)
    }

    fun lessonKey(id: String): String {
        require(id in lessonIds) { "未知方棋课程" }
        return "lesson:$id"
    }

    fun practiceKey(id: String): String {
        require(id in practiceIds) { "未知方棋练习" }
        return "practice:$id"
    }

    fun endgameKey(id: String): String {
        require(id in endgameIds) { "未知方棋残局" }
        return "endgame:$id"
    }

    fun validate(row: FangqiLearningProgressEntity) {
        if (row.contentVersion != CONTENT_VERSION || row.completedAtEpochMillis < 0 ||
            (row.contentKey !in keys && dailyChoice(row) == null)) {
            throw IOException("方棋学习记录不兼容，原记录已保留")
        }
    }

    /** The UTC midnight value labels the selected local date and never counts as a first clear. */
    fun dailyRow(choice: FangqiDailyEndgame): FangqiLearningProgressEntity =
        FangqiLearningProgressEntity("$DAILY_PREFIX${choice.puzzleId}", CONTENT_VERSION,
            Math.multiplyExact(choice.date.toEpochDay(), MILLISECONDS_PER_DAY))

    fun dailyChoice(row: FangqiLearningProgressEntity): FangqiDailyEndgame? {
        if (!row.contentKey.startsWith(DAILY_PREFIX)) return null
        val puzzleId = row.contentKey.removePrefix(DAILY_PREFIX)
        val stamp = row.completedAtEpochMillis
        if (puzzleId !in endgameIds || stamp < 0 || stamp % MILLISECONDS_PER_DAY != 0L) return null
        return FangqiDailyEndgame(LocalDate.ofEpochDay(stamp / MILLISECONDS_PER_DAY), puzzleId)
    }
}

internal data class FangqiDailyEndgame(val date: LocalDate, val puzzleId: String)

/** A bounded, immutable projection of actual rows, not an implicit completion/reward writer. */
internal class FangqiLearningSnapshot(rows: List<FangqiLearningProgressEntity>) {
    val rows: List<FangqiLearningProgressEntity>
    val completedLessons: Set<String>
    val completedPractices: Set<String>
    val completedEndgames: Set<String>
    val endgameRewards: EndgameRewardTotals
    val dailyEndgame: FangqiDailyEndgame?
    val tutorialComplete: Boolean

    init {
        val owned = rows.toList()
        if (owned.size > FangqiLearningCatalog.MAX_ROWS || owned.map { it.contentKey }.toSet().size != owned.size) {
            throw IOException("方棋学习记录数量或主键重复，原记录已保留")
        }
        owned.forEach(FangqiLearningCatalog::validate)
        this.rows = Collections.unmodifiableList(owned.sortedBy { it.contentKey })
        completedLessons = Collections.unmodifiableSet(owned.filter { it.contentKey.startsWith("lesson:") }
            .map { it.contentKey.removePrefix("lesson:") }.toSet())
        completedPractices = Collections.unmodifiableSet(owned.filter { it.contentKey.startsWith("practice:") }
            .map { it.contentKey.removePrefix("practice:") }.toSet())
        completedEndgames = Collections.unmodifiableSet(owned.filter { it.contentKey.startsWith("endgame:") }
            .map { it.contentKey.removePrefix("endgame:") }.toSet())
        if (completedEndgames != FangqiLearningCatalog.endgameIds.take(completedEndgames.size).toSet()) {
            throw IOException("方棋残局进度跳关，原记录已保留")
        }
        val daily = owned.mapNotNull(FangqiLearningCatalog::dailyChoice)
        if (daily.size > 1 || daily.any { it.puzzleId !in unlockedEndgameIds() }) {
            throw IOException("方棋每日残局重复或尚未开放，原记录已保留")
        }
        dailyEndgame = daily.singleOrNull()
        // Every released mainline puzzle is in the simple tier.
        val clears = completedEndgames.size
        endgameRewards = EndgameRewardTotals(completedCount = clears, stars = clears, score = clears * 10)
        tutorialComplete = completedLessons == FangqiLearningCatalog.lessonIds
    }

    fun dailySelection(date: LocalDate): FangqiDailyEndgame {
        dailyEndgame?.takeIf { it.date == date }?.let { return it }
        val unlocked = unlockedEndgameIds()
        return FangqiDailyEndgame(date, unlocked[date.toEpochDay().mod(unlocked.size)])
    }

    private fun unlockedEndgameIds() = FangqiLearningCatalog.endgameIds.take(completedEndgames.size + 1)
}

internal interface FangqiLearningStore {
    suspend fun load(): FangqiLearningSnapshot
    suspend fun acknowledgeLesson(id: String): FangqiLearningSnapshot
    suspend fun completePractice(id: String, completeHistory: ByteArray): FangqiLearningSnapshot
}
