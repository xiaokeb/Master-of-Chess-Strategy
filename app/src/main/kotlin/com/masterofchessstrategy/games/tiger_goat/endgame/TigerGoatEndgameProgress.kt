package com.masterofchessstrategy.games.tiger_goat.endgame

import android.content.Context
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.zip.CRC32
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class TigerGoatDailyEndgame(val date: LocalDate, val puzzle: TigerGoatEndgamePuzzle)

private const val OLD_MASTER_GATE = 17
private const val OLD_MASTER_COUNT = 5
// TGEP 3 的前 22 关之后直接进入大师篇。新增困难题不能顶替已有的大师胜场。
private const val V3_MASTER_GATE = 22
private val mainline get() = TigerGoatEndgameChallenges.mainline
private val masters get() = TigerGoatEndgameChallenges.masters

internal data class TigerGoatEndgameProgress(
    val completed: Int = 0,
    val daily: TigerGoatDailyEndgame? = null,
    // 旧版已完成的大师题数量。只保留升级当时可进入的下一题，补齐困难篇后归并。
    val inheritedMasters: Int? = null,
    val playedRetained: Boolean = false,
) {
    private val carried = (inheritedMasters ?: 0) + if (playedRetained) 1 else 0
    private val prefix = completed - carried
    val next get() = mainline.getOrNull(prefix)

    init {
        require(completed in 0..mainline.size)
        if (inheritedMasters != null) {
            require(inheritedMasters in 0..OLD_MASTER_COUNT && carried <= OLD_MASTER_COUNT)
            require(prefix in OLD_MASTER_GATE until mainline.size - masters.size)
        } else require(!playedRetained)
        require(daily == null || isOpen(daily.puzzle))
    }

    val hasData get() = completed > 0 || daily != null
    val endgameRewards get() = EndgameRewardTotals(
        completedCount = completed,
        stars = completed,
        score = mainline.filter(::isComplete).sumOf { it.chapter.firstClearScore },
    )

    fun isOpen(puzzle: TigerGoatEndgamePuzzle) = isComplete(puzzle) || puzzle == next ||
        (inheritedMasters != null && !playedRetained && puzzle == masters.getOrNull(inheritedMasters))

    fun isComplete(puzzle: TigerGoatEndgamePuzzle) = mainline.indexOf(puzzle) < prefix ||
        (carried > 0 && masters.indexOf(puzzle) in 0 until carried)

    fun complete(puzzle: TigerGoatEndgamePuzzle): TigerGoatEndgameProgress {
        require(isOpen(puzzle))
        if (isComplete(puzzle)) return this
        if (puzzle != next) return copy(completed = completed + 1, playedRetained = true)
        if (inheritedMasters != null && prefix + 1 == mainline.size - masters.size) {
            return TigerGoatEndgameProgress(completed + 1, daily)
        }
        return copy(completed = completed + 1)
    }

    fun selectDaily(date: LocalDate): TigerGoatEndgameProgress {
        if (daily?.date == date) return this
        val unlocked = mainline.filter(::isOpen)
        return copy(daily = TigerGoatDailyEndgame(date, unlocked[date.toEpochDay().mod(unlocked.size)]))
    }
}

internal interface TigerGoatEndgameProgressRepository {
    suspend fun load(): TigerGoatEndgameProgress
    suspend fun complete(puzzle: TigerGoatEndgamePuzzle): TigerGoatEndgameProgress
    suspend fun selectDaily(date: LocalDate): TigerGoatEndgameProgress
}

internal object TigerGoatEndgameProgressCodec {
    const val MAX_BYTES = 1_024

    fun decode(bytes: ByteArray): TigerGoatEndgameProgress {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) throw IOException("虎羊棋残局进度大小无效")
        val lines = bytes.toString(Charsets.UTF_8).split('\n')
        val version = lines.getOrNull(1)
        val extended = version == "3" || version == "4"
        val daily = when (version) {
            "1" -> null
            "2", "3", "4" -> {
                if (lines.size != (if (extended) 9 else 7)) throw IOException("虎羊棋每日挑战字段无效")
                if (extended && lines[3].isEmpty() && lines[4].isEmpty()) null else {
                    val puzzle = TigerGoatEndgamePuzzle.entries.firstOrNull { it.id == lines[4] }
                        ?: throw IOException("虎羊棋每日挑战关卡无效")
                    val date = try {
                        LocalDate.parse(lines[3])
                    } catch (failure: DateTimeParseException) {
                        throw IOException("虎羊棋每日挑战日期无效", failure)
                    }
                    TigerGoatDailyEndgame(date, puzzle)
                }
            }
            else -> throw IOException("虎羊棋残局进度版本不兼容")
        }
        val ids = lines.getOrNull(2).orEmpty()
        val count = if (ids.isEmpty()) 0 else ids.count { it == ',' } + 1
        if (count > TigerGoatEndgamePuzzle.entries.size) throw IOException("虎羊棋残局进度无效")
        val progress = try {
            if (version == "3" && lines[5] == "-" && count >= V3_MASTER_GATE) {
                TigerGoatEndgameProgress(count, daily, inheritedMasters = count - V3_MASTER_GATE)
            } else if (extended) {
                val inherited = if (lines[5] == "-") null else lines[5].toInt()
                TigerGoatEndgameProgress(count, daily, inherited, lines[6] == "1")
            } else {
                val inherited = (count - OLD_MASTER_GATE).takeIf { it >= 0 }
                TigerGoatEndgameProgress(count, daily, inherited)
            }
        } catch (invalid: IllegalArgumentException) {
            throw IOException("虎羊棋章节进度无效", invalid)
        }
        if (!extended && daily != null && (daily.puzzle.ordinal > count ||
                daily.puzzle.ordinal >= OLD_MASTER_GATE + OLD_MASTER_COUNT)) throw IOException("虎羊棋每日挑战关卡尚未开放")
        if (!encode(progress).contentEquals(bytes)) throw IOException("虎羊棋残局进度损坏或版本不兼容")
        return progress
    }

    fun encode(progress: TigerGoatEndgameProgress): ByteArray {
        val ids = mainline.filter(progress::isComplete).joinToString(",") { it.id }
        val daily = progress.daily
        val inherited = progress.inheritedMasters
        val oldFormat = progress.completed < OLD_MASTER_GATE || (inherited != null && !progress.playedRetained &&
            progress.completed == OLD_MASTER_GATE + inherited &&
            (daily == null || daily.puzzle.ordinal < OLD_MASTER_GATE + OLD_MASTER_COUNT))
        // 仍可用旧格式精确表示时保持原字节，便于导入时校验完整性。
        val prefix = progress.completed - (inherited ?: 0) - (if (progress.playedRetained) 1 else 0)
        val legacyGate = prefix == V3_MASTER_GATE && inherited != null && !progress.playedRetained &&
            daily?.puzzle != TigerGoatEndgamePuzzle.NORTH_CHASE
        val version = if (prefix < V3_MASTER_GATE || legacyGate) 3 else 4
        val retained = if (legacyGate) null else inherited
        val payload = when {
            !oldFormat -> "TGEP\n$version\n$ids\n${daily?.date ?: ""}\n${daily?.puzzle?.id.orEmpty()}\n" +
                "${retained ?: "-"}\n${if (progress.playedRetained) 1 else 0}\n"
            daily == null -> "TGEP\n1\n$ids\n"
            else -> "TGEP\n2\n$ids\n${daily.date}\n${daily.puzzle.id}\n"
        }
        val crc = CRC32().apply { update(payload.toByteArray(Charsets.UTF_8)) }.value
        return "$payload${crc.toString(16).padStart(8, '0')}\n".toByteArray(Charsets.UTF_8)
    }
}

/** Migration reads the last committed AtomicFile generation without modifying either file. */
internal class TigerGoatEndgameLegacySource(private val file: File) {
    suspend fun readCommitted(): TigerGoatEndgameProgress? = withContext(Dispatchers.IO) {
        val backup = File(file.path + ".bak")
        val committed = if (backup.exists()) backup else file
        val bytes = try {
            FileInputStream(committed).use { input ->
                val size = input.channel.size()
                if (size !in 1..TigerGoatEndgameProgressCodec.MAX_BYTES.toLong()) {
                    throw IOException("虎羊棋旧残局进度文件大小无效")
                }
                ByteArray(size.toInt()).also { DataInputStream(input).readFully(it) }
            }
        } catch (failure: FileNotFoundException) {
            if (committed.exists()) throw failure
            return@withContext null
        }
        TigerGoatEndgameProgressCodec.decode(bytes).also {
            if (!bytes.toString(Charsets.UTF_8).startsWith("TGEP\n1\n")) throw IOException("虎羊棋旧残局进度版本不兼容")
        }
    }

    companion object {
        fun from(context: Context, database: MocsDatabase) = TigerGoatEndgameLegacySource(file(context, database))

        fun file(context: Context, database: MocsDatabase): File {
            val name = requireNotNull(database.openHelper.databaseName)
            val namespace = MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8)).toHexString()
            return context.getFileStreamPath("tiger-goat-endgame-$namespace.bin")
        }
    }
}
