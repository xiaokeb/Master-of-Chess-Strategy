package com.masterofchessstrategy.games.tiger_goat.endgame

import android.content.Context
import android.util.AtomicFile
import com.masterofchessstrategy.data.MocsDatabase
import java.io.DataInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class TigerGoatEndgameProgress(val completed: Int = 0) {
    init { require(completed in 0..TigerGoatEndgamePuzzle.entries.size) }

    fun isOpen(puzzle: TigerGoatEndgamePuzzle) = puzzle.ordinal <= completed
    fun isComplete(puzzle: TigerGoatEndgamePuzzle) = puzzle.ordinal < completed

    fun complete(puzzle: TigerGoatEndgamePuzzle): TigerGoatEndgameProgress {
        require(isOpen(puzzle))
        return if (isComplete(puzzle)) this else TigerGoatEndgameProgress(completed + 1)
    }
}

internal interface TigerGoatEndgameProgressRepository {
    suspend fun load(): TigerGoatEndgameProgress
    suspend fun complete(puzzle: TigerGoatEndgamePuzzle): TigerGoatEndgameProgress
}

internal class TigerGoatEndgameFileRepository(private val file: File) : TigerGoatEndgameProgressRepository {
    private val atomic = AtomicFile(file)

    override suspend fun load() = withContext(Dispatchers.IO) { storageLock.withLock { read() } }

    override suspend fun complete(puzzle: TigerGoatEndgamePuzzle) = withContext(Dispatchers.IO) {
        storageLock.withLock {
            val current = read()
            val next = current.complete(puzzle)
            if (next != current) {
                val encoded = encode(next)
                val output = atomic.startWrite()
                try {
                    output.write(encoded)
                } catch (failure: Exception) {
                    atomic.failWrite(output)
                    throw failure
                }
                atomic.finishWrite(output)
                if (read() != next) throw IOException("虎羊棋残局进度写入校验失败")
            }
            next
        }
    }

    private fun read(): TigerGoatEndgameProgress {
        val bytes = try {
            atomic.openRead().use { input ->
                val size = input.channel.size()
                if (size !in 1..MAX_PROGRESS_BYTES) throw IOException("虎羊棋残局进度文件大小无效")
                ByteArray(size.toInt()).also { DataInputStream(input).readFully(it) }
            }
        } catch (failure: FileNotFoundException) {
            if (file.exists() || File(file.path + ".bak").exists()) throw failure
            return TigerGoatEndgameProgress()
        }
        val ids = bytes.toString(Charsets.UTF_8).lineSequence().drop(2).firstOrNull().orEmpty()
        val count = if (ids.isEmpty()) 0 else ids.count { it == ',' } + 1
        if (count > TigerGoatEndgamePuzzle.entries.size) throw IOException("虎羊棋残局进度无效")
        val progress = TigerGoatEndgameProgress(count)
        if (!encode(progress).contentEquals(bytes)) throw IOException("虎羊棋残局进度损坏或版本不兼容")
        return progress
    }

    private fun encode(progress: TigerGoatEndgameProgress): ByteArray {
        val ids = TigerGoatEndgamePuzzle.entries.take(progress.completed).joinToString(",") { it.id }
        val payload = "TGEP\n1\n$ids\n"
        val crc = CRC32().apply { update(payload.toByteArray(Charsets.UTF_8)) }.value
        return "$payload${crc.toString(16).padStart(8, '0')}\n".toByteArray(Charsets.UTF_8)
    }

    companion object {
        private const val MAX_PROGRESS_BYTES = 1_024L
        private val storageLock = Mutex()

        fun file(context: Context, database: MocsDatabase): File {
            val name = requireNotNull(database.openHelper.databaseName)
            val namespace = MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8)).toHexString()
            return context.getFileStreamPath("tiger-goat-endgame-$namespace.bin")
        }
    }
}
