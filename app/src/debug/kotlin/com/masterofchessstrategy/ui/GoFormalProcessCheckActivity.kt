package com.masterofchessstrategy.ui

import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.Process
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import androidx.room.withTransaction
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.games.go.GoAiMatchFileCodec
import com.masterofchessstrategy.games.go.GoAiMatchViewModel
import com.masterofchessstrategy.games.go.GoAiMatchUiState
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.ui.theme.MocsAppWindow
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Debug-only process boundary for the production Go play route and an explicitly seeded QA database. */
class GoFormalProcessCheckActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = requireNotNull(intent.getStringExtra("owned_database"))
        val matchId = requireNotNull(intent.getStringExtra("match_id"))
        val inspectContinuation = intent.getBooleanExtra("inspect_continuation", false)
        val inspectTerminal = intent.getBooleanExtra("inspect_terminal", false)
        require(!inspectTerminal || inspectContinuation)
        require(name.matches(Regex("go-formal-process-qa-[0-9a-f-]{36}\\.db")))
        val token = name.removePrefix("go-formal-process-qa-").removeSuffix(".db")
        require(UUID.fromString(token).toString() == token)
        require(UUID.fromString(matchId).toString() == matchId)
        check(getDatabasePath(name).exists()) { "Seed the dedicated Go database before starting the process" }
        val db = Room.databaseBuilder(applicationContext, MocsDatabase::class.java, name).build()
        val legacy = File(cacheDir, name.removeSuffix(".db") + "-legacy")
        check(legacy.isDirectory || legacy.mkdir())
        val context = object : ContextWrapper(applicationContext) {
            override fun getApplicationContext(): Context = this
            override fun getDataDir(): File = legacy
            override fun getFileStreamPath(name: String): File {
                require(name.matches(Regex("[a-z0-9-]+\\.bin")))
                return File(legacy, name)
            }
        }
        val storage = GoLocalStorage(db, context)
        val directory = File(filesDir, "go-formal-process-qa")
        check(directory.isDirectory || directory.mkdir())
        val proof = AtomicFile(File(directory, name.removeSuffix(".db") + ".json"))
        if (inspectTerminal) {
            lifecycleScope.launch(Dispatchers.IO) {
                val saved = checkNotNull(storage.formalAiRepository().load())
                check(saved.matchId == matchId && saved.completionReserved && saved.autoContinueEnabled)
                val value = db.withTransaction {
                    JSONObject().put("database", name).put("pid", Process.myPid())
                        .put("match_id", saved.matchId).put("phase", "ARCHIVED_TERMINAL")
                        .put("series_game", saved.autoContinueGameNumber).put("series_limit", saved.autoContinueMaxGames)
                        .put("board_size", saved.config.boardSize)
                        .put("opening_sha256", sha256(checkNotNull(saved.copyOpeningBytes())))
                        .also { addArchiveReceipt(db, it, inspectContinuation = true) }
                }
                writeProof(proof, value.toString())
            }
            return
        }
        val writers = LocalDataWriterRegistry.forDatabase(db)
        setContent { MocsAppWindow { GoAiPlayNavigationRoute(storage, writers, matchId, onBack = ::finish) } }
        lifecycleScope.launch {
            val repository = storage.formalAiRepository()
            var last: String? = null
            var inspected: GoAiMatchUiState? = null
            while (isActive) {
                val view = writers.snapshot().filterIsInstance<GoAiMatchViewModel>().singleOrNull()?.state?.value
                val match = view?.match
                if (view != null && !view.loadingModel && match != null && match !== inspected && !match.closed &&
                    !match.game.saving && !match.thinking && match.game.error == null) {
                    val saved = withContext(Dispatchers.IO) { repository.load() }
                    if (saved != null && saved.matchId == match.matchId && saved.config == match.config &&
                        saved.undoUsed == match.undoUsed && saved.hintUsed == match.hintUsed) {
                        val value = JSONObject().put("database", name).put("pid", Process.myPid())
                            .put("match_id", saved.matchId).put("phase", match.game.phase.name)
                            .put("result", match.game.result.name)
                            .put("human_player", saved.config.humanPlayer?.name ?: JSONObject.NULL)
                            .put("current_player", match.game.currentPlayer.name)
                            .put("board_size", match.game.boardSize)
                            .put("board_sha256", sha256(match.game.stones.map(Int::toByte).toByteArray()))
                            .put("blind", saved.config.blind)
                            .put("dead_count", match.game.deadStoneIndices.size)
                            .put("resigned_by", match.game.resignedBy?.name ?: JSONObject.NULL)
                            .put("timed_out_by", match.game.timedOutBy?.name ?: JSONObject.NULL)
                            .put("clock_limit", saved.clock?.limitMillis ?: JSONObject.NULL)
                            .put("clock_mode", saved.clock?.mode?.name ?: JSONObject.NULL)
                            .put("clock_started_at", saved.clock?.startedAtMillis ?: JSONObject.NULL)
                            .put("clock_active", saved.clock?.active?.name ?: JSONObject.NULL)
                            .put("black_millis", saved.clock?.blackMillis ?: JSONObject.NULL)
                            .put("white_millis", saved.clock?.whiteMillis ?: JSONObject.NULL)
                            .put("event_count", match.eventCount).put("opening_event_count", match.openingEventCount)
                            .put("checkpoint_sha256", sha256(GoAiMatchFileCodec.encode(saved)))
                            .put("opening_sha256", saved.copyOpeningBytes()?.let(::sha256) ?: JSONObject.NULL)
                            .put("undo_remaining", saved.config.difficulty.undoLimit - saved.undoUsed)
                            .put("hint_remaining", saved.config.difficulty.hintLimit - saved.hintUsed)
                            .put("automatic", saved.config.automatic).put("automatic_used", saved.automaticUsed)
                            .put("auto_continue", saved.autoContinueEnabled).put("series_game", saved.autoContinueGameNumber)
                            .put("series_limit", saved.autoContinueMaxGames).put("completion_stored", match.completionStored)
                            .put("assessment_rounds", match.assessmentResult?.completedGames
                                ?: saved.config.assessment?.completedGames ?: JSONObject.NULL)
                            .put("assessment_rating", match.assessmentResult?.rating ?: saved.config.assessment?.rating ?: JSONObject.NULL)
                            .put("assessment_finished", match.assessmentResult?.isFinished ?: false)
                            .put("black_confirmed", match.game.blackConfirmed).put("white_confirmed", match.game.whiteConfirmed)
                            .put("difficulty", saved.config.difficulty.name)
                            .put("streak_current", (match.streakResult?.second ?: saved.config.streak)?.current ?: JSONObject.NULL)
                            .put("streak_best", (match.streakResult?.second ?: saved.config.streak)?.best ?: JSONObject.NULL)
                            .put("streak_next_difficulty", match.streakResult?.first?.name ?: JSONObject.NULL)
                        withContext(Dispatchers.IO) {
                            db.withTransaction {
                                addArchiveReceipt(db, value, inspectContinuation)
                                if (inspectContinuation) value.put("paused", match.paused)
                            }
                        }
                        val encoded = value.toString()
                        if (encoded != last) {
                            withContext(Dispatchers.IO) { writeProof(proof, encoded) }
                            last = encoded
                        }
                        inspected = match
                    }
                }
                delay(250)
            }
        }
    }

    private suspend fun addArchiveReceipt(db: MocsDatabase, value: JSONObject, inspectContinuation: Boolean) {
        val archives = db.goAiCheckpointDao().listArchives()
        val records = db.gameRecordDao().listAll()
        value.put("archive_count", archives.size).put("record_count", records.size)
        if (inspectContinuation) {
            val archive = archives.singleOrNull()
            val record = records.singleOrNull()
            val projections = db.goAiProjectionDao().listAll()
            value.put("first_archive_id", archive?.recordId ?: JSONObject.NULL)
                .put("first_archive_time", archive?.completedAtEpochMillis ?: JSONObject.NULL)
                .put("first_record_id", record?.recordId ?: JSONObject.NULL)
                .put("first_record_time", record?.completedAtEpochMillis ?: JSONObject.NULL)
                .put("first_projection_id", projections.singleOrNull()?.recordId ?: JSONObject.NULL)
                .put("projection_count", projections.size)
                .put("ranked_settlement_count", db.goRankedDao().settlements().size)
        }
    }

    private fun writeProof(proof: AtomicFile, value: String) {
        val stream = proof.startWrite()
        try {
            stream.write(value.toByteArray(Charsets.UTF_8))
            proof.finishWrite(stream)
        } catch (failure: Throwable) {
            proof.failWrite(stream)
            throw failure
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
}
