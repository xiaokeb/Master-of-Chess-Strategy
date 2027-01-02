package com.masterofchessstrategy.games.go.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.BoardPosition
import com.masterofchessstrategy.engine.GoAction
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.GoPlayer
import com.masterofchessstrategy.engine.NativeGoEngine
import com.masterofchessstrategy.games.go.GoAiMatchConfig
import com.masterofchessstrategy.games.go.GoAiDifficulty
import com.masterofchessstrategy.games.go.GoAiMatchFileCodec
import com.masterofchessstrategy.games.go.GoAiSavedMatch
import com.masterofchessstrategy.games.go.GoAiOpening
import com.masterofchessstrategy.games.go.GoClockMode
import com.masterofchessstrategy.games.go.GoEndgameProgress
import com.masterofchessstrategy.games.go.GoLearningLibrary
import com.masterofchessstrategy.games.go.GoLearningProgress
import com.masterofchessstrategy.games.go.GoTurnClock
import com.masterofchessstrategy.games.go.GoStreakProgress
import com.masterofchessstrategy.games.go.GoAssessmentProgress
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Persists an owned source for the ADB process driver. The same method can run as a standalone test. */
class GoFormalProcessCheckpointInstrumentedTest {
    @Test fun seed() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val externalToken = args.getString("go_process_token")
        val token = externalToken ?: UUID.randomUUID().toString()
        val mode = args.getString("go_process_case") ?: "standard"
        require(UUID.fromString(token).toString() == token)
        require(mode in setOf("standard", "opening", "continuation", "long19", "resignation",
            "timed-human", "timed-auto", "per-move-human", "assessment-playing", "assessment-final",
            "custom-playing", "custom-final", "streak-playing", "streak-final", "blind-playing", "blind-scoring",
            "blind-long19", "continuation-reserved", "continuation-projected"))
        val name = "go-formal-process-qa-$token.db"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(!context.getDatabasePath(name).exists())
        val matchId = UUID.nameUUIDFromBytes("$token:$mode".toByteArray(Charsets.UTF_8)).toString()
        val db = Room.databaseBuilder(context, MocsDatabase::class.java, name).build()
        try {
            val bundle = GoCompleteStorageBundle(db, GoLocalLegacySource { null },
                GoLearningLegacySource { GoLearningProgress() }, GoEndgameLegacySource { GoEndgameProgress() },
                GoAiLegacySource { null })
            if (mode.startsWith("assessment-")) {
                seedAssessment(bundle, matchId, terminal = mode == "assessment-final")
                assertEquals(0, db.goRankedDao().starts().size)
                assertEquals(0, db.goRankedDao().settlements().size)
                println("GO_PROCESS_FIXTURE $name $matchId $mode")
                return@runBlocking
            }
            if (mode.startsWith("custom-")) {
                seedCustomSetup(bundle, matchId, terminal = mode == "custom-final")
                assertEquals(0, db.goRankedDao().starts().size)
                assertEquals(0, db.goRankedDao().settlements().size)
                println("GO_PROCESS_FIXTURE $name $matchId $mode")
                return@runBlocking
            }
            if (mode.startsWith("streak-")) {
                seedStreak(bundle, matchId, terminal = mode == "streak-final")
                assertEquals(0, db.goRankedDao().starts().size)
                assertEquals(0, db.goRankedDao().settlements().size)
                println("GO_PROCESS_FIXTURE $name $matchId $mode")
                return@runBlocking
            }
            val longGame = mode == "long19" || mode == "blind-long19"
            val perMove = mode == "per-move-human"
            val timed = mode == "timed-human" || mode == "timed-auto" || perMove
            val interruptedHandoff = mode == "continuation-reserved" || mode == "continuation-projected"
            val automatic = longGame || mode == "continuation" || interruptedHandoff || mode == "timed-auto"
            val blind = mode.startsWith("blind-")
            val ranked = mode == "standard" || mode == "resignation" || (blind && !automatic)
            val size = when {
                interruptedHandoff -> (args.getString("go_handoff_size") ?: "9").toInt().also {
                    require(it in setOf(9, 13, 19))
                }
                longGame -> 19
                else -> 9
            }
            val config = GoAiMatchConfig(size,
                humanPlayer = if (automatic) null else GoPlayer.BLACK,
                blind = blind,
                perMoveLimitSeconds = 30.takeIf { perMove })
            val repository = bundle.formalAiRepository()
            val saved = NativeGoEngine(config.boardSize).use { native ->
                if (timed) {
                    // Persist a real near-term deadline. The process driver waits while the owner is absent.
                    val now = System.currentTimeMillis()
                    val clock = if (perMove) GoTurnClock.start(30_000L, GoPlayer.BLACK, now - 8_000L, GoClockMode.PER_MOVE)
                        else GoTurnClock.start(300_000L, GoPlayer.BLACK, now - 250_000L)
                    return@use GoAiSavedMatch(matchId, config, native.serialize(), clock = clock)
                }
                if (longGame) return@use GoAiSavedMatch(matchId, config, native.serialize(),
                    autoContinueEnabled = true, autoContinueMaxGames = 2, autoContinueGameNumber = 2)
                if (ranked) {
                    RoomGoLearningProgressRepository(db).save(GoLearningProgress(GoLearningLibrary.lessons.map { it.id }.toSet()))
                    bundle.rankedMatchCreator().create(GoAiSavedMatch(matchId, config, native.serialize()))
                }
                assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(BoardPosition(0, 0))))
                assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(BoardPosition(1, 0))))
                val opening = native.serialize().takeIf { !ranked }
                if (mode == "continuation" || interruptedHandoff || mode == "blind-scoring") {
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.Pass))
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.Pass))
                    if (blind) assertEquals(ActionResult.Accepted, native.apply(GoAction.ToggleDeadGroup(
                        BoardPosition(1, 0), GoPlayer.BLACK)))
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.ConfirmScore(
                        GoPlayer.BLACK, native.scoringState().proposalRevision)))
                    if (interruptedHandoff) {
                        assertEquals(ActionResult.Accepted, native.apply(GoAction.ConfirmScore(
                            GoPlayer.WHITE, native.scoringState().proposalRevision)))
                    }
                } else if (mode == "opening") {
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(BoardPosition(2, 0))))
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(BoardPosition(3, 0))))
                } else if (mode == "resignation") {
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.Resign(GoPlayer.BLACK)))
                }
                GoAiSavedMatch(matchId, config, native.serialize(), openingBytes = opening,
                    completionReserved = mode == "resignation" || interruptedHandoff,
                    autoContinueEnabled = automatic, autoContinueMaxGames = if (automatic) 3 else 1,
                    autoContinueGameNumber = if (automatic) 2 else 1)
            }
            repository.save(saved)
            assertArrayEquals(GoAiMatchFileCodec.encode(saved), GoAiMatchFileCodec.encode(checkNotNull(repository.load())))
            assertEquals(if (ranked) 1 else 0, db.goRankedDao().starts().size)
            if (mode == "resignation" || mode == "continuation-projected") {
                bundle.completedMatchSink().storeCompleted(saved)
                assertEquals(1, db.gameRecordDao().listAll().size)
            }
            if (interruptedHandoff) {
                verifyInterruptedHandoff(db, saved, projected = mode == "continuation-projected")
            }
            println("GO_PROCESS_FIXTURE $name $matchId $mode")
        } finally {
            db.close()
            if (externalToken == null) check(context.deleteDatabase(name))
        }
        Unit
    }

    private suspend fun verifyInterruptedHandoff(db: MocsDatabase, saved: GoAiSavedMatch, projected: Boolean) {
        val archive = db.goAiCheckpointDao().listArchives().single()
        assertArrayEquals(GoAiMatchFileCodec.encode(saved), archive.checkpoint)
        val expectedIds = if (projected) listOf(archive.recordId) else emptyList()
        val records = db.gameRecordDao().listAll()
        assertEquals(expectedIds, records.map { it.recordId })
        if (projected) assertEquals(archive.completedAtEpochMillis, records.single().completedAtEpochMillis)
        assertEquals(expectedIds, db.goAiProjectionDao().listAll().map { it.recordId })
        assertEquals(0, db.goRankedDao().settlements().size)
    }

    private suspend fun seedStreak(bundle: GoCompleteStorageBundle, matchId: String, terminal: Boolean) {
        val repository = bundle.formalAiRepository()
        val last = if (terminal) 3 else 4
        var config = GoAiMatchConfig(9, difficulty = GoAiDifficulty.SIMPLE, streak = GoStreakProgress())
        for (round in 1..last) {
            val id = if (round == last) matchId else UUID.nameUUIDFromBytes("$matchId:$round".toByteArray(Charsets.UTF_8)).toString()
            NativeGoEngine(9).use { native ->
                repository.save(GoAiSavedMatch(id, config, native.serialize()))
                if (round != last || terminal) {
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(BoardPosition(4, 4))))
                    repeat(2) { assertEquals(ActionResult.Accepted, native.apply(GoAction.Pass)) }
                    val proposal = native.scoringState().proposalRevision
                    for (side in GoPlayer.entries) {
                        assertEquals(ActionResult.Accepted, native.apply(GoAction.ConfirmScore(side, proposal)))
                    }
                    assertEquals(GameResult.FIRST_PLAYER_WIN, native.gameResult())
                    val finished = GoAiSavedMatch(id, config, native.serialize(), completionReserved = true)
                    repository.save(finished)
                    bundle.completedMatchSink().storeCompleted(finished)
                }
            }
            if (round != last) {
                val (difficulty, progress) = checkNotNull(config.streak).after(GameResult.FIRST_PLAYER_WIN, config.difficulty)
                config = config.copy(difficulty = difficulty, streak = progress)
            }
        }
        assertEquals(matchId, repository.load()?.matchId)
    }

    private suspend fun seedCustomSetup(bundle: GoCompleteStorageBundle, matchId: String, terminal: Boolean) {
        val opening = GoAiOpening.fromSgf("(;FF[4]GM[1]SZ[13]AB[aa]AW[mm]PL[W])")
        val config = opening.config(GoPlayer.WHITE)
        val repository = bundle.formalAiRepository()
        opening.createEngine().use { native ->
            val original = opening.copyBytes()
            repository.save(GoAiSavedMatch(matchId, config, native.serialize(), openingBytes = original))
            for (point in listOf(BoardPosition(1, 1), BoardPosition(2, 2))) {
                assertEquals(ActionResult.Accepted, native.apply(GoAction.Place(point)))
            }
            if (terminal) assertEquals(ActionResult.Accepted, native.apply(GoAction.Resign(GoPlayer.WHITE)))
            val saved = GoAiSavedMatch(matchId, config, native.serialize(), completionReserved = terminal,
                openingBytes = original)
            repository.save(saved)
            if (terminal) bundle.completedMatchSink().storeCompleted(saved)
            assertArrayEquals(GoAiMatchFileCodec.encode(saved), GoAiMatchFileCodec.encode(checkNotNull(repository.load())))
        }
    }

    private suspend fun seedAssessment(bundle: GoCompleteStorageBundle, matchId: String, terminal: Boolean) {
        val repository = bundle.formalAiRepository()
        val last = if (terminal) 5 else 3
        var config = GoAiMatchConfig(9, difficulty = GoAiDifficulty.MEDIUM, assessment = GoAssessmentProgress())
        for (round in 1..last) {
            val id = if (round == last) matchId else UUID.nameUUIDFromBytes("$matchId:$round".toByteArray()).toString()
            NativeGoEngine(9).use { native ->
                repository.save(GoAiSavedMatch(id, config, native.serialize()))
                if (round != last || terminal) {
                    assertEquals(ActionResult.Accepted, native.apply(GoAction.Resign(GoPlayer.BLACK)))
                    assertEquals(GameResult.SECOND_PLAYER_WIN, native.gameResult())
                    val finished = GoAiSavedMatch(id, config, native.serialize(), completionReserved = true)
                    repository.save(finished)
                    bundle.completedMatchSink().storeCompleted(finished)
                }
            }
            if (round != last) {
                val (difficulty, progress) = checkNotNull(config.assessment?.next(GameResult.SECOND_PLAYER_WIN, config.difficulty))
                config = config.copy(difficulty = difficulty, assessment = progress)
            }
        }
        assertEquals(matchId, repository.load()?.matchId)
    }
}
