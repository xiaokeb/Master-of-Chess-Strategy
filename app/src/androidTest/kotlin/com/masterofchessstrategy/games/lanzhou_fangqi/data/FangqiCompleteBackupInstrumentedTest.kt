package com.masterofchessstrategy.games.lanzhou_fangqi.data

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.masterofchessstrategy.data.*
import com.masterofchessstrategy.endgame.ChineseChessEndgamePackParser
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiAction
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.FangqiPoint
import com.masterofchessstrategy.engine.games.lanzhou_fangqi.NativeLanzhouFangqiSession
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiStoredMode
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiStoredSession
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoEntity
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoBackupAdapter
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoOpening
import com.masterofchessstrategy.games.lanzhou_fangqi.auto.FangqiAutoStore
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Actual production factory, container, Native admission and Room transactions; no user database. */
class FangqiCompleteBackupInstrumentedTest {
    @Test fun automaticSeriesRetainsItsOpeningAndLimitThroughWholeBackup() = withOwnedDatabase { f ->
        val row = FangqiAutoEntity(0, "series-backup", 8L, 2, f.snapshot(2).engineState,
            true, 1_750, FangqiAutoOpening.EDGE.code, seriesLimit = 5, seriesRound = 2)
        f.db.fangqiAutoDao().insert(row)
        val adapter = FangqiAutoBackupAdapter()
        val record = adapter.read(f.db).single()
        val wrongRound = GameBackupRecord(record.kind, record.fields.dropLast(1) + "6")
        assertTrue(runCatching { adapter.prepareRestore(wrongRound) }.exceptionOrNull() is IllegalArgumentException)
        val backup = f.repository.export(905)
        f.db.fangqiAutoDao().clear()
        f.repository.restore(backup)
        val restored = checkNotNull(f.db.fangqiAutoDao().active())
        assertEquals(row.sessionId, restored.sessionId)
        assertEquals(5, restored.seriesLimit)
        assertEquals(2, restored.seriesRound)
        assertEquals(row.openingCode, restored.openingCode)
        assertEquals(1_750, restored.speedPermille)
        assertArrayEquals(row.engineState, restored.engineState)
    }

    @Test fun specifiedOpeningRoundTripsAndRejectsAnotherLegalPrefix() = withOwnedDatabase { f ->
        val row = FangqiAutoEntity(0, "edge-opening-backup", 1L, 2, f.snapshot(2).engineState,
            true, 1_000, FangqiAutoOpening.EDGE.code)
        f.db.fangqiAutoDao().insert(row)
        val adapter = FangqiAutoBackupAdapter()
        val record = adapter.read(f.db).single()
        assertEquals(FangqiAutoOpening.EDGE.code.toString(), record.fields.last())
        val wrong = GameBackupRecord(record.kind, record.fields.dropLast(1) + FangqiAutoOpening.CENTER.code.toString())
        assertTrue(runCatching { adapter.prepareRestore(wrong) }.exceptionOrNull() is IllegalArgumentException)

        val backup = f.repository.export(904)
        f.db.fangqiAutoDao().clear()
        f.repository.restore(backup)
        val restored = checkNotNull(f.db.fangqiAutoDao().active())
        assertEquals(row.openingCode, restored.openingCode)
        assertEquals(row.sessionId, restored.sessionId)
        assertArrayEquals(row.engineState, restored.engineState)
    }

    @Test fun automaticAndLocalSlotsRoundTripTogetherAndOldBackupClearsBoth() = withOwnedDatabase { f ->
        RoomFangqiSessionStore(f.db).save(f.snapshot(1))
        val local = f.row()
        val prior = FangqiAutoEntity(0, "automatic-backup", 4L, 2, f.snapshot(2).engineState, true, 500)
        f.db.fangqiAutoDao().insert(prior)
        val owner = FangqiAutoStore(f.db)
        val wire = f.repository.export(899L)
        assertTrue(wire.toString(Charsets.UTF_8).contains("\nFANGQI_AUTO|4|4|1|500|"))
        val adapter = FangqiAutoBackupAdapter()
        val canonical = adapter.read(f.db).single()
        adapter.prepareRestore(GameBackupRecord(canonical.kind, canonical.fields.drop(1)))
        owner.save(prior, prior.copy(revision = 5L, paused = false, speedPermille = 4_000))
        f.repository.restore(wire)
        val restored = checkNotNull(f.db.fangqiAutoDao().active())
        assertEquals(prior.sessionId, restored.sessionId)
        assertEquals(prior.revision, restored.revision)
        assertEquals(prior.actionCount, restored.actionCount)
        assertEquals(prior.paused, restored.paused)
        assertEquals(prior.speedPermille, restored.speedPermille)
        assertArrayEquals(prior.engineState, restored.engineState)
        assertEquals(local, f.row())
        assertTrue(runCatching { owner.load() }.exceptionOrNull() is IOException)

        val old = LocalDataBackupCodec.encode(LocalDataSnapshot(901L), GameBackupRegistry(emptyList()))
        f.repository.restore(old)
        assertNull(f.db.fangqiAutoDao().active())
        assertNull(f.row())
    }

    @Test fun completeExportRestoreKeepsEveryActiveFieldAndRetiresTheOldStore() = withOwnedDatabase { f ->
        val store = RoomFangqiSessionStore(f.db)
        val saved = f.snapshot(1)
        store.save(saved)
        val original = f.row()
        val bytes = f.repository.export(900L)
        assertTrue(bytes.toString(Charsets.UTF_8).contains("\nFANGQI_ACTIVE|4|5|1|0|-|"))
        store.save(f.snapshot(2))
        assertNotEquals(original, f.row())
        f.repository.restore(bytes)
        assertEquals(original, f.row())
        assertTrue(runCatching { store.save(saved) }.exceptionOrNull() is IOException)
        val restored = checkNotNull(RoomFangqiSessionStore(f.db).load())
        assertEquals(saved.sessionId, restored.sessionId)
        assertEquals(saved.undoUseCount, restored.undoUseCount)
        assertEquals(saved.hintUseCount, restored.hintUseCount)
        assertArrayEquals(saved.engineState, restored.engineState)
    }

    @Test fun oldBackupWithoutFangqiClearsItsSlotAndRejectsTheOldOwner() = withOwnedDatabase { f ->
        val store = RoomFangqiSessionStore(f.db)
        val saved = f.snapshot(1)
        store.save(saved)
        val old = LocalDataBackupCodec.encode(LocalDataSnapshot(901L), GameBackupRegistry(emptyList()))
        assertTrue(old.toString(Charsets.UTF_8).startsWith("MOCS-BACKUP|4\n"))
        f.repository.restore(old)
        assertNull(f.row())
        assertTrue(runCatching { store.save(saved) }.exceptionOrNull() is IOException)
        assertNull(RoomFangqiSessionStore(f.db).load())
    }

    @Test fun checksummedButIllegalNativeHistoryIsRejectedBeforeClearingExistingData() = withOwnedDatabase { f ->
        val saved = f.snapshot(1)
        RoomFangqiSessionStore(f.db).save(saved)
        val original = f.row()
        val adapter = FangqiBackupAdapter()
        val good = adapter.encode(saved)
        val parts = saved.engineState.toString(Charsets.US_ASCII).split('|', limit = 6).toMutableList()
        parts[4] = "1"
        parts[5] = "m,1,0,1" // Red cannot move the black piece on the standard top rank.
        val fields = good.fields.toMutableList()
        fields[10] = parts.joinToString("|").toByteArray(Charsets.US_ASCII).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        val bad = GameBackupRecord(FangqiBackupAdapter.KIND, fields)
        adapter.validate(bad, 5) // Envelope is valid; only real Native replay can reject this.
        val wire = LocalDataBackupCodec.encode(LocalDataSnapshot(902L, gameExtensions = listOf(bad)),
            GameBackupRegistry(listOf(adapter)))
        val error = runCatching { f.repository.restore(wire) }.exceptionOrNull()
        assertTrue("Expected actual Native history rejection, got $error", error is IOException)
        assertEquals(original, f.row())
    }

    @Test fun failureDuringPreparedWriteRollsBackTheRealClearingTransaction() = withOwnedDatabase { f ->
        val store = RoomFangqiSessionStore(f.db)
        store.save(f.snapshot(1))
        val bytes = f.repository.export(903L)
        store.save(f.snapshot(2))
        val retained = f.row()
        f.db.openHelper.writableDatabase.execSQL("""
            CREATE TRIGGER fangqi_restore_test_failure BEFORE INSERT ON active_games
            WHEN NEW.gameTypeCode = 4 BEGIN SELECT RAISE(ABORT, 'owned Fangqi restore fault'); END
        """.trimIndent())
        try {
            val failure = runCatching { f.repository.restore(bytes) }.exceptionOrNull()
            assertNotNull("Restore must expose the actual SQLite write failure", failure)
            assertTrue(failure is android.database.sqlite.SQLiteException)
            assertEquals(retained, f.row())
        } finally {
            f.db.openHelper.writableDatabase.execSQL("DROP TRIGGER fangqi_restore_test_failure")
        }
    }

    private class Fixture {
        private val context = InstrumentationRegistry.getInstrumentation().targetContext
        private val directory = File(context.cacheDir, "fangqi-backup-${UUID.randomUUID()}").apply { check(mkdir()) }
        val db = Room.inMemoryDatabaseBuilder(context, MocsDatabase::class.java).build()
        private val isolated = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
            override fun getDataDir(): File = directory
            override fun getFileStreamPath(name: String): File {
                require(name.matches(Regex("[a-z0-9-]+\\.bin")))
                return File(directory, name)
            }
        }
        val repository = createProductionGameBackupRepository(db,
            ChineseChessEndgamePackParser.loadBundled(context.assets),
            GoLocalStorage(db, isolated), FangqiLocalStorage.forDatabase(db)) { bytes ->
            NativeChineseChessEngine().use { it.restore(bytes) == RestoreResult.Restored }
        }
        suspend fun row() = db.activeGameDao().find(4)
        fun snapshot(actions: Int): FangqiStoredSession = NativeLanzhouFangqiSession().use { native ->
            if (actions >= 1) assertTrue(native.apply(FangqiAction.Move(FangqiPoint(0, 5), FangqiPoint(0, 4))).accepted)
            if (actions >= 2) assertTrue(native.apply(FangqiAction.Move(FangqiPoint(0, 1), FangqiPoint(0, 2))).accepted)
            FangqiStoredSession(FangqiStoredMode.LOCAL_TWO_PLAYER, null, native.serialize(),
                UUID.randomUUID().toString(), 100L + actions, actions, 7, 9)
        }
        fun close() {
            db.close()
            assertTrue("Isolated legacy source was unexpectedly written", directory.listFiles()!!.isEmpty())
            assertTrue(directory.delete())
        }
    }

    private fun withOwnedDatabase(block: suspend (Fixture) -> Unit) = runBlocking {
        val fixture = Fixture()
        try { block(fixture) } finally { fixture.close() }
    }
}
