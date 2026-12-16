package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LanzhouMahjongEndgameProgressCodecTest {
    @Test fun publishedFilePayloadsStayByteIdentical() {
        val formats = listOf(
            "LZEP\n1\n\nab1d8471\n",
            "LZEP\n1\ndiscard-win\ne4c05f6a\n",
            "LZEP\n1\ndiscard-win,seven-pairs\nf01b07b5\n",
            "LZEP\n1\ndiscard-win,seven-pairs,exposed-kong\n16d0c79b\n",
        )
        for ((count, original) in formats.withIndex()) {
            val bytes = original.toByteArray()
            val progress = LanzhouMahjongEndgameProgressCodec.decode(bytes)
            assertEquals(count, progress.completed)
            assertEquals(EndgameRewardTotals(count, count, count * 10), progress.rewards)
            assertArrayEquals(bytes, LanzhouMahjongEndgameProgressCodec.encode(progress))
        }
    }

    @Test fun skippedPrefixValidCrcBadCrcAndTrailingBytesAreRejected() {
        val invalid = listOf(
            "LZEP\n1\nseven-pairs\n55490506\n".toByteArray(),
            "LZEP\n1\ndiscard-win\n00000000\n".toByteArray(),
            "LZEP\n1\ndiscard-win\ne4c05f6a\n\n".toByteArray(),
            "LZEP\n2\ndiscard-win\ne4c05f6a\n".toByteArray(),
            byteArrayOf(), ByteArray(LanzhouMahjongEndgameProgressCodec.MAX_BYTES + 1),
        )
        for (bytes in invalid) assertThrows(IOException::class.java) { LanzhouMahjongEndgameProgressCodec.decode(bytes) }
    }
}
