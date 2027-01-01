package com.masterofchessstrategy.games.go

import android.content.Context
import android.util.AtomicFile
import com.masterofchessstrategy.engine.BoardPosition
import com.masterofchessstrategy.engine.GoRecordEngine
import com.masterofchessstrategy.engine.NativeGoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.File
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32
import java.time.LocalDate

// v1–v3 used the publication order of the first 31 puzzles. The paths split after puzzle 6.
private const val LEGACY_SIZE = 31
private const val CHAPTER_SPLIT = 6

// Freeze the original four chapters. New hard exercises precede these master puzzles.
private val originalCatalog = GoEndgameLibrary.puzzles.take(LEGACY_SIZE)
private val originalMasters = originalCatalog.filter { it.level == GoEndgameLevel.MASTER }
private val originalPrerequisites = (originalCatalog - originalMasters.toSet()).map { it.id }

private fun oldMasterPrefix(cleared: Set<String>): Int? =
    if (cleared.containsAll(originalPrerequisites)) originalMasters.takeWhile { it.id in cleared }.size else null

/** Keep old clears and the one previously unlocked puzzle. New clears follow chapter order. */
class GoEndgameProgress(
    completedIds: Set<String> = emptySet(),
    val lastPuzzleId: String = GoEndgameLibrary.puzzles.first().id,
    val lastMode: GoEndgameChallengeMode = GoEndgameChallengeMode.MAINLINE,
    val dailyDate: LocalDate? = null,
    val dailyPuzzleId: String? = null,
    val attemptVersion: Long = 0,
    blackMoves: List<BoardPosition> = emptyList(),
    internal val legacyClears: Int = 0,
    internal val priorMasterClears: Int? = null,
) {
    val completedIds: Set<String> = java.util.Collections.unmodifiableSet(completedIds.toSet())
    val blackMoves: List<BoardPosition> = java.util.Collections.unmodifiableList(blackMoves.toList())
    internal val legacyNext = when {
        priorMasterClears != null -> originalMasters.getOrNull(priorMasterClears)?.id
        legacyClears in CHAPTER_SPLIT until LEGACY_SIZE -> originalCatalog[legacyClears].id
        else -> null
    }
    init {
        val catalog = GoEndgameLibrary.puzzles
        require(legacyClears == 0 || legacyClears in CHAPTER_SPLIT..minOf(LEGACY_SIZE, catalog.size))
        val preserved = catalog.take(legacyClears).mapTo(mutableSetOf()) { it.id }
        if (priorMasterClears != null) {
            require(priorMasterClears in 0..originalMasters.size && this.completedIds.containsAll(originalPrerequisites))
            originalMasters.take(priorMasterClears).mapTo(preserved) { it.id }
        }
        // Solving the grandfathered puzzle must not open another out-of-order one.
        legacyNext?.takeIf { it in this.completedIds }?.let { preserved.add(it) }
        val earned = this.completedIds - preserved
        val remaining = GoEndgameLibrary.mainline.filterNot { it.id in preserved }
        require(this.completedIds.containsAll(preserved) && earned == remaining.take(earned.size).map { it.id }.toSet()) {
            "残局进度不是连续关卡"
        }
        require(isUnlocked(lastPuzzleId)) { "残局返回位置尚未开放" }
        require((dailyDate == null) == (dailyPuzzleId == null)) { "每日残局字段不完整" }
        require(dailyPuzzleId == null || isUnlocked(dailyPuzzleId)) { "每日残局尚未开放" }
        require(lastMode != GoEndgameChallengeMode.DAILY || dailyPuzzleId == lastPuzzleId && dailyDate != null)
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle(lastPuzzleId))
        require(attemptVersion in 0 until Long.MAX_VALUE && (attemptVersion > 0 || this.blackMoves.isEmpty()))
        require(this.blackMoves.size < puzzle.maxBlackMoves &&
            this.blackMoves.all { it.x in 0 until puzzle.boardSize && it.y in 0 until puzzle.boardSize })
    }
    fun isUnlocked(id: String): Boolean {
        return id in completedIds || id == legacyNext || id == GoEndgameLibrary.mainline.firstOrNull { it.id !in completedIds }?.id
    }
    fun select(id: String, mode: GoEndgameChallengeMode = GoEndgameChallengeMode.MAINLINE) =
        selectAttempt(id, mode, dailyDate, dailyPuzzleId)
    fun selectDaily(date: LocalDate, id: String): GoEndgameProgress {
        require(GoEndgameChallenges.daily(this, date).id == id) { "每日残局选择已变化，请重试" }
        return selectAttempt(id, GoEndgameChallengeMode.DAILY, date, id)
    }
    fun complete(id: String): GoEndgameProgress {
        require(isUnlocked(id)) { "不能通关未开放的残局" }
        // Preserve the active selection when another instance repeats an older puzzle.
        val clearsAttempt = id == lastPuzzleId && checkNotNull(GoEndgameLibrary.puzzle(id)).maxBlackMoves > 1
        return GoEndgameProgress(completedIds + id, lastPuzzleId, lastMode, dailyDate, dailyPuzzleId,
            if (clearsAttempt) attemptVersion + 1 else attemptVersion, if (clearsAttempt) emptyList() else blackMoves, legacyClears, priorMasterClears)
    }

    private fun selectAttempt(id: String, mode: GoEndgameChallengeMode, date: LocalDate?, dailyId: String?): GoEndgameProgress {
        val puzzle = requireNotNull(GoEndgameLibrary.puzzle(id))
        val sameSelection = id == lastPuzzleId && mode == lastMode && date == dailyDate && dailyId == dailyPuzzleId
        val fenced = attemptVersion > 0 || puzzle.maxBlackMoves > 1 ||
            checkNotNull(GoEndgameLibrary.puzzle(lastPuzzleId)).maxBlackMoves > 1
        return GoEndgameProgress(completedIds, id, mode, date, dailyId,
            if (!sameSelection && fenced) attemptVersion + 1 else attemptVersion,
            if (id == lastPuzzleId) blackMoves else emptyList(), legacyClears, priorMasterClears)
    }

    /** Compare the committed attempt before verifying and applying one move, or clearing it on reset. */
    internal fun changeAttempt(
        expected: GoEndgameProgress,
        point: BoardPosition?,
        engineFactory: (Int, Int, Int) -> GoRecordEngine = { size, komi, handicap -> NativeGoEngine(size, komi, handicap) },
    ): GoEndgameProgress {
        if (lastPuzzleId != expected.lastPuzzleId || lastMode != expected.lastMode ||
            attemptVersion != expected.attemptVersion || blackMoves != expected.blackMoves
        ) throw GoEndgameAttemptChangedException()
        val puzzle = checkNotNull(GoEndgameLibrary.puzzle(lastPuzzleId))
        require(puzzle.maxBlackMoves > 1)
        if (point == null) {
            return GoEndgameProgress(completedIds, lastPuzzleId, lastMode, dailyDate, dailyPuzzleId, attemptVersion + 1, legacyClears = legacyClears, priorMasterClears = priorMasterClears)
        }
        val session = openGoEndgameAttempt(puzzle, blackMoves, engineFactory)
        val result = session.answer(point)
        require(session.acceptedBlackMoves == blackMoves.size + 1) { "未通过围棋残局应手验证" }
        return if (result.completed) complete(lastPuzzleId) else
            GoEndgameProgress(completedIds, lastPuzzleId, lastMode, dailyDate, dailyPuzzleId, attemptVersion + 1, blackMoves + point, legacyClears, priorMasterClears)
    }
}

internal class GoEndgameAttemptChangedException : IOException("围棋残局已在另一个页面更新，请重新读取。")

/** Committed first completions supply puzzle rewards and unlocks. */
interface GoEndgameProgressRepository {
    suspend fun load(): GoEndgameProgress
    suspend fun select(id: String, mode: GoEndgameChallengeMode = GoEndgameChallengeMode.MAINLINE): GoEndgameProgress
    suspend fun selectDaily(date: LocalDate, id: String): GoEndgameProgress
    suspend fun complete(id: String): GoEndgameProgress
    /** Commits the accepted black move against the expected attempt, or resets on a null point. */
    suspend fun changeAttempt(expected: GoEndgameProgress, point: BoardPosition?): GoEndgameProgress =
        throw UnsupportedOperationException("当前存储不支持围棋残局续解")
}

internal object GoEndgameProgressCodec {
    const val MAX_BYTES = 4_096
    fun encode(progress: GoEndgameProgress): ByteArray {
        // Old backup records must still re-encode byte-for-byte until a chapter-only change.
        val unchangedLegacy = progress.legacyClears == progress.completedIds.size &&
            listOfNotNull(progress.lastPuzzleId, progress.dailyPuzzleId).all {
                it in progress.completedIds || it == progress.legacyNext
            }
        val useChapterFormat = progress.completedIds.size >= CHAPTER_SPLIT && !unchangedLegacy
        val version = when {
            useChapterFormat && !fitsOriginalChapters(progress) -> 5
            useChapterFormat -> 4
            progress.attemptVersion == 0L -> 2
            else -> 3
        }
        return encodeVersion(progress, version)
    }
    private fun fitsOriginalChapters(progress: GoEndgameProgress): Boolean {
        if (progress.priorMasterClears != oldMasterPrefix(progress.completedIds)) return false
        val ids = originalCatalog.map { it.id }.toSet()
        return progress.completedIds.all { it in ids } && progress.lastPuzzleId in ids &&
            (progress.dailyPuzzleId == null || progress.dailyPuzzleId in ids)
    }

    private fun encodeVersion(progress: GoEndgameProgress, version: Int): ByteArray {
        val ordered = GoEndgameLibrary.puzzles.map { it.id }.filter { it in progress.completedIds }
        val payload = "GEP1\n$version\n${GoEndgameLibrary.CONTENT_VERSION}\n${progress.lastPuzzleId}\n${ordered.joinToString(",")}\n" +
            "${progress.lastMode.name}\n${progress.dailyDate ?: "-"}\n${progress.dailyPuzzleId ?: "-"}\n"
        if (version == 2) return encodePayload(payload)
        val boardSize = checkNotNull(GoEndgameLibrary.puzzle(progress.lastPuzzleId)).boardSize
        val moves = progress.blackMoves.joinToString(",") { (it.y * boardSize + it.x).toString() }
        val history = when (version) {
            5 -> "${progress.legacyClears}\n${progress.priorMasterClears ?: "-"}\n"
            4 -> "${progress.legacyClears}\n"
            else -> ""
        }
        return encodePayload("$payload${progress.attemptVersion}\n$moves\n$history")
    }
    private fun encodePayload(payload: String): ByteArray {
        val crc = CRC32().apply { update(payload.toByteArray(Charsets.UTF_8)) }.value.toString(16).padStart(8, '0')
        return "$payload$crc\n".toByteArray(Charsets.UTF_8).also { require(it.size <= MAX_BYTES) }
    }
    fun decode(bytes: ByteArray): GoEndgameProgress? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        return try {
            val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
            val lines = text.split('\n')
            if (lines[0] != "GEP1") return null
            val old = lines.size == 6 && lines[1] == "1"
            val v2 = lines.size == 10 && lines[1] == "2"
            val v3 = lines.size == 12 && lines[1] == "3"
            val v4 = lines.size == 13 && lines[1] == "4"
            val v5 = lines.size == 14 && lines[1] == "5"
            if (!old && ((!v2 && !v3 && !v4 && !v5) || lines[2] != GoEndgameLibrary.CONTENT_VERSION.toString())) return null
            val crcIndex = lines.size - 2
            if (lines[crcIndex + 1].isNotEmpty() || !lines[crcIndex].matches(Regex("[0-9a-f]{8}"))) return null
            val completedText = lines[if (old) 3 else 4]
            val completed = if (completedText.isEmpty()) emptyList() else completedText.split(',')
            if (completed.size != completed.toSet().size) return null
            val attemptVersion = if (v3 || v4 || v5) lines[8].toLongOrNull() ?: return null else 0L
            val moves = if ((v3 || v4 || v5) && lines[9].isNotEmpty()) {
                val puzzle = GoEndgameLibrary.puzzle(lines[3]) ?: return null
                val coordinates = lines[9].split(',', limit = puzzle.maxBlackMoves)
                if (coordinates.size >= puzzle.maxBlackMoves) return null
                coordinates.map {
                    val index = it.toIntOrNull()?.takeIf { point -> point in 0 until puzzle.boardSize * puzzle.boardSize }
                        ?: return null
                    BoardPosition(index % puzzle.boardSize, index / puzzle.boardSize)
                }
            } else emptyList()
            val legacy = if (v4 || v5) lines[10].toIntOrNull() ?: return null else {
                if (completed != GoEndgameLibrary.puzzles.take(completed.size).map { it.id }) return null
                if (completed.size >= CHAPTER_SPLIT) completed.size else 0
            }
            if ((v4 || v5) && completed.size < CHAPTER_SPLIT) return null
            val masterPrefix = when {
                v4 -> oldMasterPrefix(completed.toSet())
                v5 && lines[11] != "-" -> lines[11].toIntOrNull() ?: return null
                else -> null
            }
            val progress = if (old) GoEndgameProgress(completed.toSet(), lines[2], legacyClears = legacy) else GoEndgameProgress(
                completed.toSet(), lines[3], GoEndgameChallengeMode.valueOf(lines[5]),
                lines[6].takeUnless { it == "-" }?.let(LocalDate::parse), lines[7].takeUnless { it == "-" }, attemptVersion, moves, legacy, masterPrefix)
            // Canonical encoding also rejects reordered IDs, stray fields and incorrect CRC.
            if (!v4 && !v5) {
                val oldNext = originalCatalog.getOrNull(completed.size)?.id
                if (listOfNotNull(progress.lastPuzzleId, progress.dailyPuzzleId).any { it !in completed && it != oldNext }) return null
            }
            val expected = if (old) encodePayload("GEP1\n1\n${progress.lastPuzzleId}\n${completed.joinToString(",")}\n")
                else if (v4 || v5) encode(progress)
                else encodeVersion(progress, if (attemptVersion == 0L) 2 else 3)
            val ordered = GoEndgameLibrary.puzzles.map { it.id }.filter { it in progress.completedIds }
            progress.takeIf { completed == ordered && expected.contentEquals(bytes) }
        } catch (_: IllegalArgumentException) { null }
        catch (_: java.time.DateTimeException) { null }
        catch (_: java.nio.charset.CharacterCodingException) { null }
    }
}

class GoEndgameFileRepository internal constructor(
    private val file: File,
) : GoEndgameProgressRepository {
    constructor(context: Context) : this(context.applicationContext.getFileStreamPath("go-endgame-progress-v1.bin"))
    private val atomic = AtomicFile(file)
    private val lock = locks.computeIfAbsent(file.canonicalPath) { Mutex() }

    override suspend fun load(): GoEndgameProgress = withContext(Dispatchers.IO) {
        lock.withLock { read() }
    }
    override suspend fun select(id: String, mode: GoEndgameChallengeMode): GoEndgameProgress = update { it.select(id, mode) }
    override suspend fun selectDaily(date: LocalDate, id: String): GoEndgameProgress = update { it.selectDaily(date, id) }
    override suspend fun complete(id: String): GoEndgameProgress = update { it.complete(id) }
    override suspend fun changeAttempt(expected: GoEndgameProgress, point: BoardPosition?) =
        update { it.changeAttempt(expected, point) }

    private suspend fun update(transform: (GoEndgameProgress) -> GoEndgameProgress): GoEndgameProgress =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val next = transform(read())
                val bytes = GoEndgameProgressCodec.encode(next)
                val output = atomic.startWrite()
                var finished = false
                try {
                    output.write(bytes)
                    atomic.finishWrite(output)
                    finished = true
                    if (!readBytes().contentEquals(bytes)) throw IOException("围棋残局进度写入校验失败。")
                } catch (failure: Exception) {
                    if (!finished) try { atomic.failWrite(output) } catch (rollback: Exception) { failure.addSuppressed(rollback) }
                    throw failure
                }
                next
            }
        }

    private fun read(): GoEndgameProgress {
        val bytes = try { readBytes() } catch (error: FileNotFoundException) {
            if (file.exists() || File(file.path + ".bak").exists()) throw error
            return GoEndgameProgress()
        }
        return GoEndgameProgressCodec.decode(bytes) ?: throw IOException("围棋残局进度无效或版本不兼容，原数据已保留。")
    }

    private fun readBytes() = atomic.openRead().use { it.readBytesBounded() }
    private fun java.io.InputStream.readBytesBounded(): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(512)
        while (true) {
            val count = read(buffer, 0, minOf(buffer.size, GoEndgameProgressCodec.MAX_BYTES + 1 - output.size()))
            if (count < 0) break
            if (count == 0) {
                val next = read()
                if (next < 0) break
                output.write(next)
            } else output.write(buffer, 0, count)
            if (output.size() > GoEndgameProgressCodec.MAX_BYTES) throw IOException("围棋残局进度超过容量限制。")
        }
        return output.toByteArray()
    }
    private companion object { val locks = ConcurrentHashMap<String, Mutex>() }
}
