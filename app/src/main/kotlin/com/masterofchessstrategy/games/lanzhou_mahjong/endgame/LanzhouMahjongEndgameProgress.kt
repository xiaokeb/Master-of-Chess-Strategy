package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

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

internal data class LanzhouMahjongEndgameProgress(val completed: Int = 0) {
    init { require(completed in 0..LanzhouMahjongEndgame.entries.size) }

    fun isOpen(puzzle: LanzhouMahjongEndgame) = puzzle.ordinal <= completed
    fun isComplete(puzzle: LanzhouMahjongEndgame) = puzzle.ordinal < completed
}

internal class LanzhouMahjongEndgameProgressFile(internal val file: File) {
    private val atomic = AtomicFile(file)

    suspend fun load() = withContext(Dispatchers.IO) { lock.withLock { read() } }

    suspend fun complete(puzzle: LanzhouMahjongEndgame): LanzhouMahjongEndgameProgress = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = read()
            require(current.isOpen(puzzle))
            if (current.isComplete(puzzle)) return@withLock current
            val updated = LanzhouMahjongEndgameProgress(current.completed + 1)
            val output = atomic.startWrite()
            try {
                output.write(encode(updated))
                atomic.finishWrite(output)
            } catch (failure: Exception) {
                atomic.failWrite(output)
                throw failure
            }
            if (read() != updated) throw IOException("残局通关进度写入校验失败")
            updated
        }
    }

    private fun read(): LanzhouMahjongEndgameProgress {
        val bytes = try {
            atomic.openRead().use { input ->
                val size = input.channel.size()
                if (size !in 1..1_024L) throw IOException("残局进度文件大小无效")
                ByteArray(size.toInt()).also { DataInputStream(input).readFully(it) }
            }
        } catch (failure: FileNotFoundException) {
            if (file.exists() || File(file.path + ".bak").exists()) throw failure
            return LanzhouMahjongEndgameProgress()
        }
        // Accept canonical prefixes only, including the original IDs and checksum.
        return (0..LanzhouMahjongEndgame.entries.size).asSequence().map(::LanzhouMahjongEndgameProgress)
            .firstOrNull { encode(it).contentEquals(bytes) } ?: throw IOException("残局进度损坏或版本不兼容")
    }

    private fun encode(progress: LanzhouMahjongEndgameProgress): ByteArray {
        val ids = LanzhouMahjongEndgame.entries.take(progress.completed).joinToString(",") { it.id }
        val body = "LZEP\n1\n$ids\n"
        val crc = CRC32().apply { update(body.toByteArray(Charsets.UTF_8)) }.value
        return "$body${crc.toString(16).padStart(8, '0')}\n".toByteArray(Charsets.UTF_8)
    }

    companion object {
        private val lock = Mutex()

        fun open(context: Context, database: MocsDatabase): LanzhouMahjongEndgameProgressFile {
            val name = requireNotNull(database.openHelper.databaseName)
            val namespace = MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8)).toHexString()
            return LanzhouMahjongEndgameProgressFile(context.getFileStreamPath("lanzhou-mahjong-endgame-$namespace.bin"))
        }
    }
}
