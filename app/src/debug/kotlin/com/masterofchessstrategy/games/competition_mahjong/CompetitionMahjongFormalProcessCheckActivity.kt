package com.masterofchessstrategy.games.competition_mahjong

import android.os.Bundle
import android.os.Process
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import androidx.room.withTransaction
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.engine.CompetitionMahjongRoundActionKind
import com.masterofchessstrategy.engine.NativeCompetitionMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.games.competition_mahjong.match.play.CompetitionMahjongFormalRoute
import com.masterofchessstrategy.games.competition_mahjong.match.play.CompetitionMahjongMatchPlayState
import com.masterofchessstrategy.games.competition_mahjong.match.play.CompetitionMahjongMatchPlayViewModel
import com.masterofchessstrategy.games.competition_mahjong.match.storage.CompetitionMahjongFormalSnapshotCodec
import com.masterofchessstrategy.games.competition_mahjong.match.storage.room.CompetitionMahjongFormalRoomStorage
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
import org.json.JSONArray
import org.json.JSONObject

/** Debug-only process for the production table. It opens only a pre-seeded QA database. */
class CompetitionMahjongFormalProcessCheckActivity : ComponentActivity() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = requireNotNull(intent.getStringExtra("owned_database"))
        val prefix = "competition-mahjong-process-qa-"
        require(name.startsWith(prefix) && name.endsWith(".db"))
        val token = name.removePrefix(prefix).removeSuffix(".db")
        require(UUID.fromString(token).toString() == token)
        check(getDatabasePath(name).exists()) { "Seed the dedicated Mahjong database before launch" }

        val database = Room.databaseBuilder(applicationContext, MocsDatabase::class.java, name).build()
        val writers = LocalDataWriterRegistry.forDatabase(database)
        val inspectDiscard = intent.getBooleanExtra("inspect_discard", false)
        val inspectFalseWin = intent.getBooleanExtra("inspect_false_win", false)
        setContent {
            MocsAppWindow {
                Box(Modifier.semantics { testTagsAsResourceId = inspectDiscard || inspectFalseWin }) {
                    CompetitionMahjongFormalRoute(database, 0, writers, ::finish)
                }
            }
        }
        val directory = File(filesDir, "competition-mahjong-process-qa")
        check(directory.isDirectory || directory.mkdir())
        val receipt = AtomicFile(File(directory, "$token.json"))
        lifecycleScope.launch {
            var observed: CompetitionMahjongMatchPlayState? = null
            while (isActive) {
                val state = writers.snapshot().filterIsInstance<CompetitionMahjongMatchPlayViewModel>().singleOrNull()?.state?.value
                if (state != null && state !== observed && state.canOperate && state.error == null) {
                    val committed = withContext(Dispatchers.IO) {
                        database.withTransaction {
                            CompetitionMahjongFormalRoomStorage.readMctxInTransaction(
                                database, database.competitionMahjongFormalRoomDao(), 0,
                            )
                        }
                    }
                    val snapshot = committed?.let { CompetitionMahjongFormalSnapshotCodec.decode(it, 0) }
                    val active = snapshot?.active
                    val usage = active?.assistance
                    if (committed != null && active != null && usage != null && active.config.matchId == state.series.matchId &&
                        active.activeHandIndex == state.series.activeHandIndex &&
                        active.ledger.completedHandCount == state.series.completedHandCount && usage == state.assistance) {
                        val record = active.engineRecord
                        val data = JSONObject().put("database", name).put("pid", Process.myPid())
                            .put("match_id", active.config.matchId).put("difficulty", active.config.botLevel)
                            .put("strategy", active.config.botStrategy.name)
                            .put("session_version", record[4].toInt()).put("round_version", record[16].toInt())
                            .put("hand_index", active.activeHandIndex).put("settled_hands", active.ledger.completedHandCount)
                            .put("phase", state.series.table?.phase?.name ?: JSONObject.NULL)
                            .put("scores", (0..3).map { active.ledger.cumulativeScores[it] }.joinToString(","))
                            .put("hints_used", usage.hintUsed).put("undos_used", usage.undoUsed)
                            .put("hints_remaining", usage.hintRemaining ?: JSONObject.NULL)
                            .put("undos_remaining", usage.undoRemaining ?: JSONObject.NULL)
                            .put("archives", snapshot.archivedSeries.size)
                            .put("checkpoint_sha256", sha256(record))
                            .put("snapshot_sha256", sha256(committed))
                        val saved = withContext(Dispatchers.IO) {
                            if (inspectDiscard || inspectFalseWin) {
                                val table = checkNotNull(state.table)
                                val hand = active.config.handConfig(active.activeHandIndex)
                                NativeCompetitionMahjongSession(hand.seed, hand.dealerSeat, hand.roundWind, hand.viewerSeat,
                                    hand.scoring).use { session ->
                                    check(session.restore(record) == RestoreResult.Restored)
                                    val native = session.snapshot()
                                    if (inspectFalseWin && native != state.series.table) return@withContext false
                                    val actions = session.legalActions()
                                    val selected = table.availableActions.firstOrNull {
                                        it.kind == CompetitionMahjongActionKind.DISCARD
                                    }?.tile?.takeIf { tile ->
                                        actions.any {
                                            it.kind == CompetitionMahjongRoundActionKind.DISCARD && it.tile == tile
                                        }
                                    }
                                    val index = selected?.let { tile -> table.seats[table.localSeat].visibleHand?.indexOf(tile) }
                                    data.put("native_phase", native.phase.name)
                                        .put("local_seat", native.viewerSeat)
                                        .put("native_pending_seat", native.pendingSeat ?: JSONObject.NULL)
                                        .put("native_pending_tile", native.pendingTile ?: JSONObject.NULL)
                                        .put("native_local_discards", JSONArray(native.seats[native.viewerSeat].discards))
                                        .put("selectable_discard_tile", selected ?: JSONObject.NULL)
                                        .put("selectable_discard_index", index?.takeIf { it >= 0 } ?: JSONObject.NULL)
                                    if (inspectFalseWin) {
                                        val falseDeclaration = native.drawnTile?.takeIf { tile ->
                                            tile in state.declarationTiles && actions.none {
                                                it.kind == CompetitionMahjongRoundActionKind.WIN && it.tile == tile
                                            }
                                        }
                                        data.put("native_round_scores", JSONArray(native.netScores))
                                            .put("native_win_disabled", JSONArray(native.seats.map { it.winDisabled }))
                                            .put("false_declaration_tile", falseDeclaration ?: JSONObject.NULL)
                                    }
                                }
                            }
                            val stream = receipt.startWrite()
                            try {
                                stream.write(data.toString().toByteArray(Charsets.UTF_8))
                                receipt.finishWrite(stream)
                            } catch (failure: Throwable) {
                                receipt.failWrite(stream)
                                throw failure
                            }
                            true
                        }
                        if (saved) observed = state
                    }
                }
                delay(250)
            }
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
}
