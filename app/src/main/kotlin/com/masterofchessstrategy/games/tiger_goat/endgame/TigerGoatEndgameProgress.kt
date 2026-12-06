package com.masterofchessstrategy.games.tiger_goat.endgame

import android.content.Context
import com.masterofchessstrategy.data.MocsDatabase
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlinx.coroutines.Dispatchers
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

internal object TigerGoatEndgameProgressCodec {
    const val MAX_BYTES = 1_024

    fun decode(bytes: ByteArray): TigerGoatEndgameProgress {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) throw IOException("虎羊棋残局进度大小无效")
        val ids = bytes.toString(Charsets.UTF_8).lineSequence().drop(2).firstOrNull().orEmpty()
        val count = if (ids.isEmpty()) 0 else ids.count { it == ',' } + 1
        if (count > TigerGoatEndgamePuzzle.entries.size) throw IOException("虎羊棋残局进度无效")
        val progress = TigerGoatEndgameProgress(count)
        if (!encode(progress).contentEquals(bytes)) throw IOException("虎羊棋残局进度损坏或版本不兼容")
        return progress
    }

    fun encode(progress: TigerGoatEndgameProgress): ByteArray {
        val ids = TigerGoatEndgamePuzzle.entries.take(progress.completed).joinToString(",") { it.id }
        val payload = "TGEP\n1\n$ids\n"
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
        TigerGoatEndgameProgressCodec.decode(bytes)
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
