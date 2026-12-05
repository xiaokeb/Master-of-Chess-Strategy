package com.masterofchessstrategy.games.lanzhou_mahjong

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongPhase
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoCheckpoint
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoControls
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoEngine
import com.masterofchessstrategy.games.lanzhou_mahjong.auto.LanzhouMahjongAutoRow
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningProgressEntity
import com.masterofchessstrategy.ui.FangqiProcessCheckActivity
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seed and inspect an isolated database on each side of the ADB-observed UI restart. */
class LanzhouMahjongAutoProcessCheckpointTest {
    @Test fun checkpointForOwnedHost() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val name = checkNotNull(args.getString(FangqiProcessCheckActivity.DATABASE_ARGUMENT))
        require(FangqiProcessCheckActivity.isOwnedDatabase(name))
        val phase = checkNotNull(args.getString("phase"))
        val scenario = checkNotNull(args.getString("scenario"))
        require(phase in setOf("seed", "inspect") && scenario in setOf("paused", "terminal"))
        val paused = scenario == "paused"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(phase == "inspect", context.getDatabasePath(name).isFile)
        val difficulty = Difficulty.MEDIUM
        val database = Room.databaseBuilder(context, MocsDatabase::class.java, name).build()
        try {
            val dao = database.lanzhouMahjongAutoDao()
            LanzhouMahjongAutoEngine.create().use { engine ->
                if (phase == "seed") {
                    val initial = LanzhouMahjongAutoEngine.initial(25L, 1, 1)
                    val history = if (paused) initial else finish(engine, initial, difficulty)
                    database.lanzhouMahjongLearningProgressDao().upsert(LanzhouMahjongLearningProgressEntity(0, 2, 10, 11))
                    dao.insert(LanzhouMahjongAutoRow.from(LanzhouMahjongAutoCheckpoint(
                        "restart-$scenario", difficulty, 7L, 3L,
                        LanzhouMahjongAutoControls(paused, 500, 2, 2), history,
                    )))
                }
                val row = checkNotNull(dao.find())
                assertEquals(paused, row.paused)
                assertEquals(2, row.seriesRound)
                assertEquals(2, row.seriesLimit)
                assertEquals(difficulty.code, row.difficultyCode)
                assertEquals(500, row.speedPermille)
                val board = engine.project(row.history)
                assertEquals(!paused, board.phase in setOf(LanzhouMahjongPhase.WON, LanzhouMahjongPhase.EXHAUSTIVE_DRAW))
                val hash = MessageDigest.getInstance("SHA-256").digest(row.history).joinToString("") {
                    (it.toInt() and 255).toString(16).padStart(2, '0')
                }
                val proof = JSONObject().put("database", name).put("scenario", scenario).put("sessionId", row.sessionId)
                    .put("revision", row.revision).put("choiceSeed", row.choiceSeed).put("difficulty", row.difficultyCode)
                    .put("paused", row.paused).put("speed", row.speedPermille).put("seriesRound", row.seriesRound)
                    .put("seriesLimit", row.seriesLimit).put("phase", board.phase.name).put("stateSha256", hash)
                    .put("actionCount", checkNotNull(LanzhouMahjongNativeHistory.actionCount(row.history)))
                val directory = File(context.filesDir, "lanzhou-auto-process-qa")
                assertTrue(directory.isDirectory || directory.mkdir())
                File(directory, "${name.removeSuffix(".db")}-$phase.json").writeText(proof.toString())
            }
        } finally {
            database.close()
        }
    }

    private fun finish(engine: LanzhouMahjongAutoEngine, initial: ByteArray, difficulty: Difficulty): ByteArray {
        var history = initial
        for (seed in 7L..1_007L) {
            val move = engine.next(history, difficulty, seed) ?: return history
            history = move.history
        }
        error("The native fixture did not finish")
    }
}
