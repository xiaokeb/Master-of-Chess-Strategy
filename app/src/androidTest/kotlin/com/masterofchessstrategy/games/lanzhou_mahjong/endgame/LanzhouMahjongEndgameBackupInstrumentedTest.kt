package com.masterofchessstrategy.games.lanzhou_mahjong.endgame

import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.createProductionGameBackupRepository
import com.masterofchessstrategy.data.sealGoLegacySourcesForRestore
import com.masterofchessstrategy.endgame.ChineseChessEndgamePackParser
import com.masterofchessstrategy.engine.ActionResult
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.LanzhouMahjongAction
import com.masterofchessstrategy.engine.LanzhouMahjongActionKind
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import com.masterofchessstrategy.engine.NativeLanzhouMahjongSession
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLocalStorage
import com.masterofchessstrategy.games.lanzhou_mahjong.LanzhouMahjongSessionRecord
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongLearningProgressEntity
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongOwnedDatabaseFixture
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongStorageEpochGate
import com.masterofchessstrategy.games.lanzhou_mahjong.data.LanzhouMahjongStoredSession
import com.masterofchessstrategy.games.lanzhou_mahjong.settlement.RoomLanzhouMahjongSettlement
import com.masterofchessstrategy.games.lanzhou_mahjong.settlement.sameEvidence
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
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

/** Real whole-backup factory, Native formal result and UUID-owned files/databases. */
class LanzhouMahjongEndgameBackupInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var source: LanzhouMahjongOwnedDatabaseFixture
    private lateinit var target: LanzhouMahjongOwnedDatabaseFixture

    @Before fun prepare() {
        source = LanzhouMahjongOwnedDatabaseFixture()
        target = LanzhouMahjongOwnedDatabaseFixture()
        runBlocking {
            for (fixture in listOf(source, target)) {
                fixture.db.withTransaction { fixture.db.localDataMigrationDao().sealGoLegacySourcesForRestore() }
            }
        }
    }

    @After fun cleanup() {
        for (fixture in listOf(source, target)) {
            val file = legacyFile(fixture.db)
            fixture.close()
            for (owned in listOf(file, File(file.path + ".bak"), File(file.path + ".new"))) owned.delete()
        }
    }

    @Test fun dailySelectionAloneSurvivesWholeBackupAndOldProgressRemainsCompatible() = runBlocking {
        val repository = progress(source.db)
        val day = LocalDate.of(2026, 12, 25)
        val selection = repository.selectDaily(day)
        assertEquals(0, selection.completed)
        assertEquals(EndgameRewardTotals(), selection.rewards)
        assertEquals(LanzhouMahjongEndgame.DISCARD_WIN, selection.daily?.puzzle)
        val dailyBackup = backup(source.db).export(100)
        backup(target.db).restore(dailyBackup)
        target.reopen()
        assertEquals(selection, progress(target.db).load())
        assertEquals(selection, progress(target.db).selectDaily(day))

        val completed = repository.complete(LanzhouMahjongEndgame.DISCARD_WIN)
        assertEquals(completed, repository.selectDaily(day))
        backup(target.db).restore(backup(source.db).export(101))
        assertEquals(completed, progress(target.db).load())

        val old = legacyFile(target.db)
        old.writeBytes(encode(2))
        // The prior whole-backup format has no daily selection; restore it without reviving the legacy file.
        source.db.lanzhouMahjongEndgameProgressDao().save(LanzhouMahjongEndgameProgressRow(0, encode(1)))
        backup(target.db).restore(backup(source.db).export(102))
        val prior = progress(target.db).load()
        assertEquals(1, prior.completed)
        assertNull(prior.daily)
        assertArrayEquals(encode(1), target.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().single().payload)
        assertArrayEquals(encode(2), old.readBytes())
    }

    @Test fun rewardObservationFollowsCommittedLegacyImportAndWholeBackupRestore() = runBlocking {
        val rewards = Channel<EndgameRewardTotals>(Channel.UNLIMITED)
        val observer = launch { observeLanzhouMahjongEndgameRewards(target.db).collect { rewards.send(it) } }
        suspend fun next() = withTimeout(5_000) { rewards.receive() }
        val empty = EndgameRewardTotals()
        val one = EndgameRewardTotals(1, 1, 10)
        try {
            assertEquals(empty, next())
            val old = legacyFile(target.db).apply { writeBytes(encode(1)) }
            val migrated = progress(target.db).load()
            assertEquals(one, migrated.rewards)
            assertEquals(one, next())
            val emptyBackup = backup(source.db).export(610)
            val targetBackup = backup(target.db)
            val completedBackup = targetBackup.export(611)
            targetBackup.restore(emptyBackup)
            assertEquals(empty, next())
            assertEquals(empty, progress(target.db).load().rewards)
            assertArrayEquals(encode(1), old.readBytes())

            targetBackup.restore(completedBackup)
            assertEquals(one, next())
            val reopened = progress(target.db)
            assertEquals(migrated, reopened.complete(LanzhouMahjongEndgame.DISCARD_WIN))
            assertArrayEquals(encode(1), target.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().single().payload)
        } finally {
            observer.cancel()
        }
    }

    @Test fun unopenedLegacyProgressExportsOnlyCommittedBytesAndRestoresWithFormalData() = runBlocking {
        val original = legacyFile(source.db).apply { writeBytes(encode(2)) }
        val committed = File(original.path + ".bak").apply { writeBytes(encode(1)) }
        val unfinished = File(original.path + ".new").apply { writeBytes(encode(2)) }
        val old = legacyFile(target.db).apply { writeBytes(encode(2)) }
        val lesson = seedLesson(source.db, 4)
        val session = seedFormalScores(source)
        val obsolete = progress(target.db)

        val exported = backup(source.db).export(100)
        assertTrue(lanzhouRecords(exported).contains("LANZHOU_MAHJONG_ENDGAME|3|${encode(1).toHexString()}"))
        assertArrayEquals(encode(1), source.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().single().payload)
        assertEquals(1, source.db.localDataMigrationDao().find(LANZHOU_MAHJONG_ENDGAME_LEGACY_SCOPE)?.handledVersion)
        assertArrayEquals(encode(2), original.readBytes())
        assertArrayEquals(encode(1), committed.readBytes())
        assertArrayEquals(encode(2), unfinished.readBytes())

        backup(target.db).restore(exported)
        assertTrue(runCatching { obsolete.complete(LanzhouMahjongEndgame.SEVEN_PAIRS) }.exceptionOrNull() is IOException)
        target.reopen()
        assertEquals(1, progress(target.db).load().completed)
        assertEquals(listOf(lesson), target.db.lanzhouMahjongLearningProgressDao().readBoundedRows())
        assertEquals(source.row(), target.row())
        val receipt = checkNotNull(source.db.lanzhouMahjongSettlementDao().receipt(session))
        assertTrue(receipt.sameEvidence(checkNotNull(target.db.lanzhouMahjongSettlementDao().receipt(session))))
        assertArrayEquals(encode(2), old.readBytes())
        assertEquals(lanzhouRecords(exported), lanzhouRecords(backup(target.db).export(100)))
    }

    @Test fun skippedOrDamagedProgressAndWriteFailurePreserveExistingScoresTutorialAndUnsealedFile() = runBlocking {
        progress(source.db).complete(LanzhouMahjongEndgame.DISCARD_WIN)
        seedLesson(source.db, 7)
        val valid = backup(source.db).export(200)
        val originalFile = legacyFile(target.db).apply { writeBytes(encode(2)) }
        val lesson = seedLesson(target.db, 2)
        val session = seedFormalScores(target)
        val active = target.row()
        val original = checkNotNull(target.db.lanzhouMahjongSettlementDao().receipt(session))

        suspend fun assertUnchanged() {
            assertEquals(active, target.row())
            assertTrue(original.sameEvidence(checkNotNull(target.db.lanzhouMahjongSettlementDao().receipt(session))))
            assertEquals(listOf(lesson), target.db.lanzhouMahjongLearningProgressDao().readBoundedRows())
            assertTrue(target.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().isEmpty())
            assertNull(target.db.localDataMigrationDao().find(LANZHOU_MAHJONG_ENDGAME_LEGACY_SCOPE))
            assertArrayEquals(encode(2), originalFile.readBytes())
        }

        val skipped = "LZEP\n1\nseven-pairs\n55490506\n".toByteArray() // Correct CRC, invalid prefix.
        val damaged = encode(1).apply { this[lastIndex - 1] = '0'.code.toByte() }
        for (payload in listOf(skipped, damaged)) {
            assertTrue(runCatching { backup(target.db).restore(replaceEndgamePayload(valid, payload)) }.isFailure)
            assertUnchanged()
        }

        val sql = target.db.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER qa_lanzhou_endgame_reject BEFORE INSERT ON lanzhou_mahjong_endgame_progress " +
            "BEGIN SELECT RAISE(ABORT, 'owned endgame restore write failure'); END")
        try {
            val failure = runCatching { backup(target.db).restore(valid) }.exceptionOrNull()
            assertTrue(generateSequence(failure) { it.cause }.any { it.message?.contains("owned endgame restore write failure") == true })
            assertUnchanged()
        } finally {
            sql.execSQL("DROP TRIGGER qa_lanzhou_endgame_reject")
        }
    }

    @Test fun v4AndV5BackupsWithoutAnEndgameRecordKeepTheOldSourceSealed() = runBlocking {
        val old = legacyFile(target.db).apply { writeBytes(encode(2)) }
        val lesson = LanzhouMahjongLearningProgressEntity(0, 2, 3, 77)
        // Frozen bytes use the existing v4 and pre-endgame v5 record formats, with independent digests.
        val priorV5 = ("MOCS-BACKUP|5\nCREATED|300\nLANZHOU_MAHJONG_LEARNING|3|1|2|3|77\n" +
            "SHA256|5a4d3bbd39a7f5e6c78596097e18ab07cc0064f206e38fcdd65cf76ae8a0429e\n").toByteArray()
        backup(target.db).restore(priorV5)
        assertEquals(0, progress(target.db).load().completed)
        assertEquals(listOf(lesson), target.db.lanzhouMahjongLearningProgressDao().readBoundedRows())
        assertArrayEquals(encode(2), old.readBytes())

        assertEquals(1, progress(target.db).complete(LanzhouMahjongEndgame.DISCARD_WIN).completed)
        val priorV4 = ("MOCS-BACKUP|4\nCREATED|12\n" +
            "SHA256|8880d72535e0f5b36dda219b703fedfdf42f932d4da73c1f1b23008bbae65fe6\n").toByteArray()
        backup(target.db).restore(priorV4)
        assertEquals(0, progress(target.db).load().completed)
        assertEquals(1, target.db.localDataMigrationDao().find(LANZHOU_MAHJONG_ENDGAME_LEGACY_SCOPE)?.handledVersion)
        assertTrue(target.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().isEmpty())
        assertArrayEquals(encode(2), old.readBytes())
        assertFalse(lanzhouRecords(backup(target.db).export(301)).any { it.startsWith("LANZHOU_MAHJONG_ENDGAME|") })
    }

    @Test fun corruptCommittedLegacyProgressIsPreservedAndNotSealed() = runBlocking {
        val old = legacyFile(source.db).apply { writeBytes(encode(2)) }
        val corrupted = File(old.path + ".bak").apply { writeText("damaged") }
        assertTrue(runCatching { progress(source.db).load() }.exceptionOrNull() is IOException)
        assertTrue(runCatching { backup(source.db).export(400) }.isFailure)
        assertTrue(source.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().isEmpty())
        assertNull(source.db.localDataMigrationDao().find(LANZHOU_MAHJONG_ENDGAME_LEGACY_SCOPE))
        assertEquals("damaged", corrupted.readText())
        assertArrayEquals(encode(2), old.readBytes())
    }

    @Test fun sixthDailySurvivesWholeBackupWithoutAwardingASecondClear() = runBlocking {
        val repository = progress(source.db)
        source.db.lanzhouMahjongEndgameProgressDao().save(LanzhouMahjongEndgameProgressRow(0, encode(5)))
        val sixth = LanzhouMahjongEndgame.CONCEALED_KONG
        val day = LocalDate.ofEpochDay(5)
        assertEquals(sixth, repository.selectDaily(day).daily?.puzzle)
        val cleared = repository.complete(sixth)
        assertEquals(EndgameRewardTotals(6, 6, 60), cleared.rewards)

        backup(target.db).restore(backup(source.db).export(703))
        target.reopen()
        val restored = progress(target.db)
        assertEquals(cleared, restored.load())
        assertEquals(cleared, restored.complete(sixth))
        assertEquals(cleared, restored.selectDaily(day))
        val seventh = LanzhouMahjongEndgame.ROB_KONG
        val eighth = LanzhouMahjongEndgame.READY_ROB_KONG
        assertTrue(cleared.isOpen(seventh))
        assertFalse(cleared.isOpen(eighth))
        restored.complete(seventh)
        assertEquals(eighth, restored.selectDaily(day.plusDays(2)).daily?.puzzle)
        val finished = restored.complete(eighth)
        backup(source.db).restore(backup(target.db).export(704))
        source.reopen()
        assertEquals(finished, progress(source.db).load())
        assertEquals(EndgameRewardTotals(8, 8, 80), finished.rewards)
        val ninth = LanzhouMahjongEndgame.READY_SEVEN_PAIRS
        val upgraded = progress(source.db)
        assertEquals(ninth, upgraded.selectDaily(day.plusDays(3)).daily?.puzzle)
        val all = upgraded.complete(ninth)
        backup(target.db).restore(backup(source.db).export(705))
        target.reopen()
        assertEquals(all, progress(target.db).load())
        assertEquals(EndgameRewardTotals(9, 9, 90), progress(target.db).complete(ninth).rewards)
        val tenth = LanzhouMahjongEndgame.READY_CLAIM
        assertEquals(tenth, upgraded.selectDaily(day.plusDays(4)).daily?.puzzle)
        val finishedTen = upgraded.complete(tenth)
        backup(target.db).restore(backup(source.db).export(706))
        target.reopen()
        assertEquals(finishedTen, progress(target.db).load())
        assertEquals(EndgameRewardTotals(10, 10, 100), progress(target.db).complete(tenth).rewards)
        val eleventh = LanzhouMahjongEndgame.READY_PAIRS_CLAIM
        assertEquals(eleventh, upgraded.selectDaily(day.plusDays(5)).daily?.puzzle)
        val finishedEleven = upgraded.complete(eleventh)
        backup(target.db).restore(backup(source.db).export(707))
        target.reopen()
        assertEquals(finishedEleven, progress(target.db).load())
        assertEquals(EndgameRewardTotals(11, 11, 110), progress(target.db).complete(eleventh).rewards)
        val twelfth = LanzhouMahjongEndgame.THREE_SIDED
        assertEquals(twelfth, upgraded.selectDaily(day.plusDays(6)).daily?.puzzle)
        val finishedTwelve = upgraded.complete(twelfth)
        backup(target.db).restore(backup(source.db).export(708))
        target.reopen()
        assertEquals(finishedTwelve, progress(target.db).load())
        assertEquals(EndgameRewardTotals(12, 12, 120), progress(target.db).complete(twelfth).rewards)
    }

    @Test fun publishedTwoPuzzleBackupUnlocksTheThirdAndExpandedProgressRoundTrips() = runBlocking {
        val priorHex = "4c5a45500a310a646973636172642d77696e2c736576656e2d70616972730a66303162303762350a"
        val priorBackup = ("MOCS-BACKUP|5\nCREATED|701\nLANZHOU_MAHJONG_ENDGAME|3|$priorHex\n" +
            "SHA256|779fcda0ed451f14072973f2fc09b30c02f6423eedf2a218d04030aefbe315c0\n").toByteArray()
        backup(target.db).restore(priorBackup)
        val third = LanzhouMahjongEndgame.EXPOSED_KONG
        val repository = progress(target.db)
        val restored = repository.load()
        assertTrue(restored.isOpen(third))
        assertFalse(restored.isComplete(third))
        assertArrayEquals(priorHex.hexToByteArray(), target.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().single().payload)

        assertEquals(3, repository.complete(third).completed)
        val extended = backup(target.db).export(702)
        backup(source.db).restore(extended)
        assertTrue(progress(source.db).load().isComplete(third))
        assertArrayEquals(encode(3), source.db.lanzhouMahjongEndgameProgressDao().readBoundedRows().single().payload)
        assertEquals(lanzhouRecords(extended), lanzhouRecords(backup(source.db).export(702)))
    }

    private suspend fun seedLesson(database: MocsDatabase, count: Int) =
        LanzhouMahjongLearningProgressEntity(0, 2, count, 77).also { database.lanzhouMahjongLearningProgressDao().upsert(it) }

    private suspend fun seedFormalScores(fixture: LanzhouMahjongOwnedDatabaseFixture): String {
        val database = fixture.db
        val gate = LanzhouMahjongStorageEpochGate.forDatabase(database)
        val writer = RoomLanzhouMahjongSettlement(database, gate.captureOwner())
        return NativeLanzhouMahjongSession(5, 0, 1, 0).use { session ->
            fun snapshot(at: Long) = LanzhouMahjongStoredSession(
                LanzhouMahjongSessionRecord(Difficulty.EASY, 0, 5, 0, 1, 5, session.serialize()), at,
            )
            val active = writer.create(fixture.row(), snapshot(100)) {}
            assertEquals(ActionResult.Accepted, session.apply(LanzhouMahjongAction(LanzhouMahjongActionKind.WIN)))
            writer.complete(active, snapshot(200))
            active.sessionId
        }
    }

    private fun backup(database: MocsDatabase) = createProductionGameBackupRepository(
        database, ChineseChessEndgamePackParser.loadBundled(context.assets), GoLocalStorage(database, context),
        FangqiLocalStorage.forDatabase(database), context = context,
        validateEngineState = { bytes -> NativeChineseChessEngine().use { it.restore(bytes) == RestoreResult.Restored } },
    )

    private fun progress(database: MocsDatabase) = RoomLanzhouMahjongEndgameProgressRepository(
        database, database.lanzhouMahjongEndgameProgressDao(), LanzhouMahjongEndgameLegacySource.from(context, database),
    )

    private fun legacyFile(database: MocsDatabase) = LanzhouMahjongEndgameLegacySource.file(context, database)

    private fun encode(count: Int) = LanzhouMahjongEndgameProgressCodec.encode(LanzhouMahjongEndgameProgress(count))

    private fun lanzhouRecords(bytes: ByteArray) = bytes.toString(Charsets.UTF_8).lineSequence()
        .filter { it.startsWith("LANZHOU_MAHJONG_") || it.startsWith("LANZHOU_AUTO_") }.toList()

    private fun replaceEndgamePayload(original: ByteArray, replacement: ByteArray): ByteArray {
        val body = original.toString(Charsets.UTF_8).lineSequence().filter { it.isNotEmpty() && !it.startsWith("SHA256|") }
            .map { if (it.startsWith("LANZHOU_MAHJONG_ENDGAME|")) "LANZHOU_MAHJONG_ENDGAME|3|${replacement.toHexString()}" else it }
            .joinToString("\n", postfix = "\n").toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(body).toHexString()
        return body + "SHA256|$hash\n".toByteArray()
    }
}
