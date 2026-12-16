package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import android.content.Context
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class LanzhouMahjongEndgameProgress(val completed: Int = 0) {
    init { require(completed in 0..LanzhouMahjongEndgame.entries.size) }

    // All published Lanzhou Mahjong endgames are in the simple tier.
    val rewards get() = EndgameRewardTotals(completedCount = completed, stars = completed, score = completed * 10)

    fun isOpen(puzzle: LanzhouMahjongEndgame) = puzzle.ordinal <= completed
    fun isComplete(puzzle: LanzhouMahjongEndgame) = puzzle.ordinal < completed

    fun complete(puzzle: LanzhouMahjongEndgame): LanzhouMahjongEndgameProgress {
        require(isOpen(puzzle))
        return if (isComplete(puzzle)) this else LanzhouMahjongEndgameProgress(completed + 1)
    }
}

internal interface LanzhouMahjongEndgameProgressRepository {
    suspend fun load(): LanzhouMahjongEndgameProgress
    suspend fun complete(puzzle: LanzhouMahjongEndgame): LanzhouMahjongEndgameProgress
}

internal object LanzhouMahjongEndgameProgressCodec {
    const val MAX_BYTES = 1_024

    fun encode(progress: LanzhouMahjongEndgameProgress): ByteArray {
        val ids = LanzhouMahjongEndgame.entries.take(progress.completed).joinToString(",") { it.id }
        val body = "LZEP\n1\n$ids\n"
        val crc = CRC32().apply { update(body.toByteArray(Charsets.UTF_8)) }.value
        return "$body${crc.toString(16).padStart(8, '0')}\n".toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): LanzhouMahjongEndgameProgress {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) throw IOException("兰州麻将残局进度文件大小无效")
        val ids = bytes.toString(Charsets.UTF_8).lineSequence().drop(2).firstOrNull().orEmpty()
        val count = if (ids.isEmpty()) 0 else ids.count { it == ',' } + 1
        if (count > LanzhouMahjongEndgame.entries.size) throw IOException("兰州麻将残局进度超出关卡范围")
        val progress = LanzhouMahjongEndgameProgress(count)
        if (!encode(progress).contentEquals(bytes)) throw IOException("残局进度损坏或版本不兼容")
        return progress
    }
}

/** Reads the committed generation of the published AtomicFile without renaming or removing any file. */
internal class LanzhouMahjongEndgameLegacySource(private val file: File) {
    suspend fun readCommitted(): LanzhouMahjongEndgameProgress? = withContext(Dispatchers.IO) {
        val backup = File(file.path + ".bak")
        val committed = if (backup.exists()) backup else file
        val bytes = try {
            FileInputStream(committed).use { readLanzhouMahjongProgressBytes(it) }
        } catch (failure: FileNotFoundException) {
            if (committed.exists()) throw failure
            return@withContext null
        }
        LanzhouMahjongEndgameProgressCodec.decode(bytes)
    }

    companion object {
        fun from(context: Context, database: MocsDatabase) = LanzhouMahjongEndgameLegacySource(file(context, database))

        fun file(context: Context, database: MocsDatabase): File {
            val name = requireNotNull(database.openHelper.databaseName)
            val namespace = MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8)).toHexString()
            return context.getFileStreamPath("lanzhou-mahjong-endgame-$namespace.bin")
        }
    }
}

private fun readLanzhouMahjongProgressBytes(input: FileInputStream): ByteArray {
    val size = input.channel.size()
    if (size !in 1..LanzhouMahjongEndgameProgressCodec.MAX_BYTES.toLong()) {
        throw IOException("兰州麻将残局进度文件大小无效")
    }
    return ByteArray(size.toInt()).also { DataInputStream(input).readFully(it) }
}
