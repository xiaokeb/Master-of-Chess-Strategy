package com.masterofchessstrategy.games.tiger_goat

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.GameBackupRegistry
import com.masterofchessstrategy.data.LocalDataBackupCodec
import com.masterofchessstrategy.data.LocalDataSnapshot
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.TigerGoatActiveArchive
import com.masterofchessstrategy.data.createProductionGameBackupRepository
import com.masterofchessstrategy.data.sealGoLegacySourcesForRestore
import com.masterofchessstrategy.endgame.ChineseChessEndgamePackParser
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.engine.games.tiger_goat.NativeTigerGoatSession
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLocalStorage
import com.masterofchessstrategy.games.tiger_goat.endgame.RoomTigerGoatEndgameProgressRepository
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatDailyEndgame
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameLegacySource
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameProgress
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgameProgressCodec
import com.masterofchessstrategy.games.tiger_goat.endgame.TigerGoatEndgamePuzzle
import com.masterofchessstrategy.games.tiger_goat.endgame.observeTigerGoatEndgameRewards
import com.masterofchessstrategy.games.tiger_goat.endgame.toRow
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Starts from published file bytes and exercises the production whole-backup factory on owned databases. */
class TigerGoatEndgameBackupInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val sourceName = "tiger-endgame-source-${UUID.randomUUID()}.db"
    private val targetName = "tiger-endgame-target-${UUID.randomUUID()}.db"
    private lateinit var source: MocsDatabase
    private lateinit var target: MocsDatabase

    @Before fun prepare() {
        source = open(sourceName)
        target = open(targetName)
        runBlocking {
            for (database in listOf(source, target)) {
                database.withTransaction { database.localDataMigrationDao().sealGoLegacySourcesForRestore() }
            }
        }
    }

    @After fun cleanup() {
        listOf(source to sourceName, target to targetName).forEach { (database, name) ->
            val path = legacyFile(database)
            database.close()
            context.deleteDatabase(name)
            for (variant in listOf(path, File(path.path + ".bak"), File(path.path + ".new"))) variant.delete()
        }
    }

    @Test fun unopenedLegacyProgressIsExportedAndRestoredWithTheActiveGameAndTutorial() = runBlocking {
        val committed = encoded(1)
        val newerUncommitted = encoded(2)
        val oldSource = legacyFile(source)
        val recovered = File(oldSource.path + ".bak").apply { writeBytes(committed) }
        val interrupted = File(oldSource.path + ".new").apply { writeBytes(newerUncommitted) }
        oldSource.writeBytes(newerUncommitted)
        val oldTarget = legacyFile(target).apply { writeBytes(newerUncommitted) }
        val original = activeRow("tiger-endgame-source")
        source.activeGameDao().upsert(original)
        TigerGoatTutorialProgress(source).complete(0)

        val export = backup(source).export(20)
        assertTrue(export.toString(Charsets.UTF_8).contains("TIGER_GOAT_ENDGAME|5|${committed.toHexString()}\n"))
        assertArrayEquals(committed, source.tigerGoatEndgameProgressDao().listAll().single().payload)
        assertArrayEquals(committed, recovered.readBytes())
        assertArrayEquals(newerUncommitted, interrupted.readBytes())
        assertArrayEquals(newerUncommitted, oldSource.readBytes())

        val obsoleteOwner = progress(target)
        backup(target).restore(export)
        assertTrue(runCatching { obsoleteOwner.complete(TigerGoatEndgamePuzzle.CLOSE_ESCAPE) }.isFailure)
        target.close()
        target = open(targetName)
        assertEquals(TigerGoatEndgameProgress(1), progress(target).load())
        assertEquals(original, target.activeGameDao().find(GameType.TIGER_AND_GOAT.code))
        assertEquals(source.tutorialProgressDao().find(5), target.tutorialProgressDao().find(5))
        assertArrayEquals(newerUncommitted, oldTarget.readBytes())
        // Other game adapters may materialize their default rows during a restore.
        assertEquals(3, tigerRecords(export).size)
        assertEquals(tigerRecords(export), tigerRecords(backup(target).export(20)))
    }

    @Test fun malformedPayloadAndInjectedRestoreFailurePreserveStoredStates() = runBlocking {
        progress(source).complete(TigerGoatEndgamePuzzle.FINAL_CAPTURE)
        val replacement = activeRow("tiger-endgame-replacement")
        source.activeGameDao().upsert(replacement)
        val old = activeRow("tiger-endgame-kept")
        target.activeGameDao().upsert(old)
        progress(target).complete(TigerGoatEndgamePuzzle.FINAL_CAPTURE)
        progress(target).complete(TigerGoatEndgamePuzzle.CLOSE_ESCAPE)
        TigerGoatTutorialProgress(target).complete(0)
        val before = backup(target).export(40)
        val valid = backup(source).export(21)
        val malformed = replaceEndgamePayload(valid, "TGEP\n1\nclose-escape\n${crc("TGEP\n1\nclose-escape\n")}\n")
        assertTrue(runCatching { backup(target).restore(malformed) }.isFailure)
        assertArrayEquals(before, backup(target).export(40))

        injectProgressWriteFailure(target)
        val failure = runCatching { backup(target).restore(valid) }.exceptionOrNull()
        assertTrue(generateSequence(failure) { it.cause }.any { it.message?.contains(FAILURE) == true })
        assertArrayEquals(before, backup(target).export(40))
        assertEquals(old, target.activeGameDao().find(GameType.TIGER_AND_GOAT.code))
    }

    @Test fun oldBackupClearsProgressAndFailedRestoreDoesNotSealAnUnreadLegacyFile() = runBlocking {
        val legacyBytes = encoded(2)
        val old = legacyFile(target).apply { writeBytes(legacyBytes) }
        progress(source).complete(TigerGoatEndgamePuzzle.FINAL_CAPTURE)
        injectProgressWriteFailure(target)
        val failure = runCatching { backup(target).restore(backup(source).export(33)) }.exceptionOrNull()
        assertTrue(generateSequence(failure) { it.cause }.any { it.message?.contains(FAILURE) == true })
        assertTrue(target.tigerGoatEndgameProgressDao().listAll().isEmpty())
        assertNull(target.localDataMigrationDao().find("tiger-goat-legacy-endgame-progress"))
        assertArrayEquals(legacyBytes, old.readBytes())

        val legacyContainer = LocalDataBackupCodec.encode(LocalDataSnapshot(12), GameBackupRegistry(emptyList()))
        assertTrue(legacyContainer.toString(Charsets.UTF_8).startsWith("MOCS-BACKUP|4\n"))
        backup(target).restore(legacyContainer)
        assertEquals(TigerGoatEndgameProgress(), progress(target).load())
        assertArrayEquals(legacyBytes, old.readBytes())
        assertFalse(backup(target).export(34).toString(Charsets.UTF_8).contains("TIGER_GOAT_ENDGAME|"))
    }

    @Test fun previousTwoPuzzleBackupUnlocksThirdAndExpandedProgressRoundTrips() = runBlocking {
        // Check a frozen two-puzzle payload and outer digest from the prior format independently of the current encoder.
        val oldProgressHex = "544745500a310a66696e616c2d636170747572652c636c6f73652d6573636170650a34636335623538390a"
        val oldBackup = ("MOCS-BACKUP|5\nCREATED|10\nTIGER_GOAT_ENDGAME|5|$oldProgressHex\n" +
            "SHA256|c7ed9c846f2595231cf2bb7eda811fe2764425b82b31b67804ad9affe5400470\n").toByteArray()
        progress(target).selectDaily(LocalDate.of(2026, 12, 6))
        backup(target).restore(oldBackup)
        val third = TigerGoatEndgamePuzzle.TURNING_DOUBLE_CAPTURE
        val prior = progress(target).load()
        assertEquals(TigerGoatEndgameProgress(2), prior)
        assertTrue(prior.isOpen(third))
        assertFalse(prior.isComplete(third))
        assertArrayEquals(oldProgressHex.hexToByteArray(), target.tigerGoatEndgameProgressDao().listAll().single().payload)

        assertEquals(TigerGoatEndgameProgress(3), progress(target).complete(third))
        val expanded = backup(target).export(11)
        backup(source).restore(expanded)
        assertEquals(TigerGoatEndgameProgress(3), progress(source).load())
        assertTrue(progress(source).load().isComplete(third))
        assertEquals(tigerRecords(expanded), tigerRecords(backup(source).export(11)))
    }

    @Test fun dailyOnlyUpgradesLegacyAndRoundTripsBeforeAnyPuzzleIsSolved() = runBlocking {
        val oldBytes = "TGEP\n1\n\n024a53e1\n".toByteArray()
        val oldFile = legacyFile(source).apply { writeBytes(oldBytes) }
        val date = LocalDate.ofEpochDay(1)
        val first = TigerGoatEndgamePuzzle.FINAL_CAPTURE
        val repository = progress(source)
        val chosen = repository.selectDaily(date)
        assertEquals(TigerGoatEndgameProgress(0, TigerGoatDailyEndgame(date, first)), chosen)
        assertEquals(1, source.localDataMigrationDao().find("tiger-goat-legacy-endgame-progress")?.handledVersion)
        assertArrayEquals(oldBytes, oldFile.readBytes())

        val file = backup(source).export(29)
        val record = tigerRecords(file).single()
        val payload = record.substringAfterLast('|').hexToByteArray()
        assertTrue(payload.toString(Charsets.UTF_8).startsWith("TGEP\n2\n\n"))
        backup(target).restore(file)
        assertEquals(chosen, progress(target).load())
        assertArrayEquals(payload, target.tigerGoatEndgameProgressDao().listAll().single().payload)

        val reopened = progress(target)
        reopened.complete(first)
        val advanced = reopened.complete(TigerGoatEndgamePuzzle.CLOSE_ESCAPE)
        val beforeSameDay = target.tigerGoatEndgameProgressDao().listAll().single().payload
        assertEquals(advanced, reopened.selectDaily(date))
        assertArrayEquals(beforeSameDay, target.tigerGoatEndgameProgressDao().listAll().single().payload)
        val nextDay = date.plusDays(1)
        val next = reopened.selectDaily(nextDay)
        assertEquals(TigerGoatDailyEndgame(nextDay, TigerGoatEndgamePuzzle.TURNING_DOUBLE_CAPTURE), next.daily)
        backup(source).restore(backup(target).export(30))
        assertEquals(next, progress(source).load())
        assertArrayEquals(oldBytes, oldFile.readBytes())
    }

    @Test fun roomV2PayloadIsRejectedAsLegacyAndInvalidDailyBackupKeepsTarget() = runBlocking {
        val date = LocalDate.of(2026, 12, 6)
        val v2 = TigerGoatEndgameProgressCodec.encode(TigerGoatEndgameProgress().selectDaily(date))
        val file = legacyFile(source).apply { writeBytes(v2) }
        assertTrue(runCatching { progress(source).load() }.exceptionOrNull() is IOException)
        assertNull(source.localDataMigrationDao().find("tiger-goat-legacy-endgame-progress"))
        assertArrayEquals(v2, file.readBytes())

        val original = progress(target).selectDaily(date)
        val exported = backup(target).export(32)
        val body = "TGEP\n2\n\n$date\nclose-escape\n"
        val invalid = replaceEndgamePayload(exported, "$body${crc(body)}\n")
        assertTrue(runCatching { backup(target).restore(invalid) }.isFailure)
        assertEquals(original, progress(target).load())
        assertArrayEquals(exported, backup(target).export(32))
    }

    @Test fun rewardObserverReadsLegacyAndTracksRestoreAndCommittedClears() = runBlocking {
        val legacyBytes = encoded(2)
        val old = legacyFile(target).apply { writeBytes(legacyBytes) }
        val dao = target.tigerGoatEndgameProgressDao()
        val changes = Channel<EndgameRewardTotals>(Channel.UNLIMITED)
        val observer = launch { observeTigerGoatEndgameRewards(context, target).collect { changes.send(it) } }
        suspend fun nextReward() = withTimeout(5_000) { changes.receive() }

        try {
            assertEquals(EndgameRewardTotals(2, 2, 20), nextReward())
            assertTrue(dao.listAll().isEmpty())
            assertNull(target.localDataMigrationDao().find("tiger-goat-legacy-endgame-progress"))

            val legacyContainer = LocalDataBackupCodec.encode(LocalDataSnapshot(12), GameBackupRegistry(emptyList()))
            backup(target).restore(legacyContainer)
            assertEquals(EndgameRewardTotals(), nextReward())
            assertArrayEquals(legacyBytes, old.readBytes())

            val repository = progress(target)
            val first = TigerGoatEndgamePuzzle.FINAL_CAPTURE
            repository.selectDaily(LocalDate.of(2026, 12, 6))
            val cleared = repository.complete(first)
            assertEquals(EndgameRewardTotals(1, 1, 10), nextReward())
            assertEquals(cleared, repository.complete(first))

            dao.save(cleared.toRow().copy(payload = byteArrayOf(1)))
            assertEquals(EndgameRewardTotals(), nextReward())
            assertArrayEquals(byteArrayOf(1), dao.listAll().single().payload)
        } finally {
            observer.cancelAndJoin()
        }
    }

    @Test fun restoredMasterAccessSurvivesAnEarlyWinAndAnotherWholeBackup() = runBlocking {
        val levels = TigerGoatEndgamePuzzle.entries
        val ids = levels.take(18).joinToString(",") { it.id }
        val body = "TGEP\n2\n$ids\n2027-01-01\neight-jumps\n"
        val legacy = (body + crc(body) + "\n").toByteArray()
        source.tigerGoatEndgameProgressDao().save(TigerGoatEndgameProgress().toRow().copy(payload = legacy))
        backup(target).restore(backup(source).export(11))
        val repository = progress(target)
        val won = repository.complete(TigerGoatEndgamePuzzle.EIGHT_JUMPS)
        assertEquals(EndgameRewardTotals(19, 19, 530), won.endgameRewards)
        assertFalse(won.isOpen(TigerGoatEndgamePuzzle.SOUTH_BAIT))
        val saved = repository.complete(TigerGoatEndgamePuzzle.MOUNTAIN_GATE)
        backup(source).restore(backup(target).export(12))
        val restored = progress(source)
        assertEquals(saved, restored.load())
        for (level in levels.slice(23..26)) restored.complete(level)
        assertEquals(TigerGoatEndgamePuzzle.SOUTH_BAIT, restored.load().next)
        assertEquals(TigerGoatEndgamePuzzle.EIGHT_JUMPS, restored.load().daily?.puzzle)
    }

    private fun crc(payload: String): String = java.util.zip.CRC32().apply {
        update(payload.toByteArray(Charsets.UTF_8))
    }.value.toString(16).padStart(8, '0')

    private fun tigerRecords(bytes: ByteArray): List<String> {
        val prefixes = listOf("TIGER_GOAT_ENDGAME|5|", "TIGER_GOAT_ACTIVE|5|", "TUTORIAL|5|")
        return bytes.toString(Charsets.UTF_8).lineSequence()
            .filter { line -> prefixes.any(line::startsWith) }.toList()
    }

    private fun replaceEndgamePayload(original: ByteArray, replacement: String): ByteArray {
        val body = original.toString(Charsets.UTF_8).lineSequence().filter { it.isNotEmpty() && !it.startsWith("SHA256|") }
            .map { if (it.startsWith("TIGER_GOAT_ENDGAME|")) "TIGER_GOAT_ENDGAME|5|${replacement.toByteArray().toHexString()}" else it }
            .joinToString("\n", postfix = "\n").toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(body).toHexString()
        return body + "SHA256|$hash\n".toByteArray()
    }

    private fun backup(database: MocsDatabase) = createProductionGameBackupRepository(
        database, ChineseChessEndgamePackParser.loadBundled(context.assets), GoLocalStorage(database, context),
        FangqiLocalStorage.forDatabase(database),
        context = context,
        validateEngineState = { bytes -> NativeChineseChessEngine().use { it.restore(bytes) == RestoreResult.Restored } },
    )

    private fun open(name: String) = Room.databaseBuilder(context, MocsDatabase::class.java, name).build()
    private fun legacyFile(database: MocsDatabase) = TigerGoatEndgameLegacySource.file(context, database)
    private fun progress(database: MocsDatabase) = RoomTigerGoatEndgameProgressRepository(database,
        TigerGoatEndgameLegacySource.from(context, database))
    private fun encoded(count: Int) = TigerGoatEndgameProgressCodec.encode(TigerGoatEndgameProgress(count))
    private fun activeRow(id: String) = NativeTigerGoatSession().use { native ->
        TigerGoatActiveArchive(id, native.serialize(), native.snapshot().actionCount, 9L).toEntity()
    }

    private fun injectProgressWriteFailure(database: MocsDatabase) {
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER abort_tiger_endgame_restore " +
            "BEFORE INSERT ON tiger_goat_endgame_progress BEGIN SELECT RAISE(ABORT, '$FAILURE'); END")
    }

    private companion object { const val FAILURE = "injected-tiger-endgame-restore-failure" }
}
