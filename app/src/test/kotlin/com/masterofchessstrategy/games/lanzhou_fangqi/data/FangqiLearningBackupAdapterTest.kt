package com.masterofchessstrategy.games.lanzhou_fangqi.data

import com.masterofchessstrategy.data.BackupStorageInventory
import com.masterofchessstrategy.data.BackupStorageSlot
import com.masterofchessstrategy.data.BackupStorageTable
import com.masterofchessstrategy.data.GameBackupRecord
import com.masterofchessstrategy.data.GameBackupRegistry
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.progress.EndgameRewardTotals
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FangqiLearningBackupAdapterTest {
    private val adapter = FangqiLearningBackupAdapter()
    private fun row(key: String, time: Long = 10) = FangqiLearningProgressEntity(key, 1, time)
    private fun record(rows: List<FangqiLearningProgressEntity>) = adapter.encode(FangqiLearningSnapshot(rows))

    @Test fun allContentKeysRoundTripWithStableOrderAndFirstTimes() {
        val rows = FangqiLearningCatalog.keys.reversed().mapIndexed { index, key -> row(key, index.toLong()) }
        val encoded = record(rows)
        adapter.validate(encoded, 5)
        val decoded = adapter.decode(encoded)
        assertEquals(rows.sortedBy { it.contentKey }, decoded.rows)
        assertTrue(decoded.tutorialComplete)
        assertEquals(5, decoded.completedPractices.size)
        assertEquals(FangqiLearningCatalog.endgameIds.toSet(), decoded.completedEndgames)
        assertEquals("2", encoded.fields[1])
        assertEquals(3 + rows.size, encoded.fields.size)
        assertEquals(encoded, adapter.encode(decoded))
    }

    @Test fun thirteenClearsUnlockFourCapturesWithoutChangingEarlierRewards() {
        val ids = FangqiLearningCatalog.endgameIds.take(13)
        val saved = record(ids.map { row(FangqiLearningCatalog.endgameKey(it)) })
        val restored = adapter.decode(saved)
        assertEquals(saved, adapter.encode(restored))
        assertEquals(EndgameRewardTotals(13, 13, 130), restored.endgameRewards)
        assertEquals("lfq-endgame-quad-pair", restored.dailySelection(LocalDate.ofEpochDay(13)).puzzleId)
    }

    @Test fun twelveClearBackupPreservesTodaysChoiceAndRotatesToTheNewPairTomorrow() {
        // Fixed version-2 fields from the twelve-puzzle catalog, independent of today's encoder.
        val saved = GameBackupRecord("FANGQI_LEARNING", listOf(
            "4", "2", "13",
            "daily:lfq-endgame-seal-01,1,2073600000",
            "endgame:lfq-endgame-capture-block-01,1,10",
            "endgame:lfq-endgame-double-pair-01,1,10",
            "endgame:lfq-endgame-double-square-01,1,10",
            "endgame:lfq-endgame-history-corner,1,10",
            "endgame:lfq-endgame-rebuild-center,1,10",
            "endgame:lfq-endgame-rebuild-corner,1,10",
            "endgame:lfq-endgame-rebuild-edge,1,10",
            "endgame:lfq-endgame-reform-01,1,10",
            "endgame:lfq-endgame-repetition-block-01,1,10",
            "endgame:lfq-endgame-seal-01,1,10",
            "endgame:lfq-endgame-triple-seal-01,1,10",
            "endgame:lfq-endgame-wide-pair-01,1,10",
        ))
        val date = LocalDate.ofEpochDay(24)
        val restored = adapter.decode(saved)
        assertEquals(saved, adapter.encode(restored))
        assertEquals(EndgameRewardTotals(12, 12, 120), restored.endgameRewards)
        assertEquals("lfq-endgame-seal-01", restored.dailySelection(date).puzzleId)
        assertEquals("lfq-endgame-history-pair", restored.dailySelection(date.plusDays(1)).puzzleId)
    }

    @Test fun eightClearsKeepTheirDailyChoiceAndUnlockOnlyTheFirstRebuild() {
        val ids = FangqiLearningCatalog.endgameIds
        val prior = ids.take(8).map { row(FangqiLearningCatalog.endgameKey(it)) }
        val choice = FangqiDailyEndgame(LocalDate.ofEpochDay(7), "lfq-endgame-triple-seal-01")
        val saved = record(prior + FangqiLearningCatalog.dailyRow(choice))
        val recovered = adapter.decode(saved)
        assertEquals(choice, recovered.dailyEndgame)
        assertEquals(EndgameRewardTotals(8, 8, 80), recovered.endgameRewards)
        assertEquals(saved, adapter.encode(recovered))
        val ninth = row(FangqiLearningCatalog.endgameKey("lfq-endgame-rebuild-corner"))
        assertEquals(9, adapter.decode(record(prior + ninth)).completedEndgames.size)
        ids.drop(9).forEach { locked ->
            assertThrows(IOException::class.java) { record(prior + row(FangqiLearningCatalog.endgameKey(locked))) }
        }
    }

    @Test fun previousFiveEndgamesKeepTheirDailyChoiceAndOnlyUnlockTheSixth() {
        val ids = FangqiLearningCatalog.endgameIds
        val old = ids.take(5).map { row(FangqiLearningCatalog.endgameKey(it)) }
        val date = LocalDate.of(2026, 12, 25)
        val choice = FangqiDailyEndgame(date, "lfq-endgame-repetition-block-01")
        val saved = record(old + FangqiLearningCatalog.dailyRow(choice))
        val restored = adapter.decode(saved)
        assertEquals(choice, restored.dailyEndgame)
        assertEquals(EndgameRewardTotals(5, 5, 50), restored.endgameRewards)
        assertEquals(saved, adapter.encode(restored))
        assertEquals(6, adapter.decode(record(old + row(FangqiLearningCatalog.endgameKey(ids[5])))).completedEndgames.size)
        ids.drop(6).forEach { locked ->
            assertThrows(IOException::class.java) { record(old + row(FangqiLearningCatalog.endgameKey(locked))) }
        }
    }

    @Test fun establishedFourEndgameBackupStillLoadsAndEndgameProgressCannotSkipTheFirstPuzzle() {
        val old = FangqiLearningCatalog.keys.filterNot { it.startsWith("endgame:") }.map { row(it) }
        val decoded = adapter.decode(record(old))
        assertEquals(11, decoded.rows.size)
        assertTrue(decoded.completedEndgames.isEmpty())
        assertNull(decoded.dailyEndgame)
        assertTrue(decoded.tutorialComplete)
        val oldFour = FangqiLearningCatalog.endgameIds.take(4)
        val established = old + oldFour.map {
            row(FangqiLearningCatalog.endgameKey(it))
        }
        val establishedWire = record(established)
        assertEquals(18, establishedWire.fields.size)
        assertEquals(oldFour.toSet(), adapter.decode(establishedWire).completedEndgames)
        val oldDaily = FangqiDailyEndgame(LocalDate.of(2026, 12, 6), oldFour.last())
        val oldDailyWire = record(established + FangqiLearningCatalog.dailyRow(oldDaily))
        assertEquals(19, oldDailyWire.fields.size)
        assertEquals(oldDaily, adapter.decode(oldDailyWire).dailyEndgame)
        assertEquals(oldDailyWire, adapter.encode(adapter.decode(oldDailyWire)))
        assertThrows(IOException::class.java) {
            record(old + row(FangqiLearningCatalog.endgameKey(FangqiLearningCatalog.endgameIds.last())))
        }
    }

    @Test fun onlyCommittedEndgameRowsContributeFirstClearRewardsAfterRestore() {
        val date = LocalDate.of(2026, 12, 7)
        val first = FangqiLearningCatalog.endgameIds.first()
        val choice = FangqiLearningCatalog.dailyRow(FangqiDailyEndgame(date, first))
        val otherRows = listOf(row("lesson:opening"), row("practice:lfq-practice-square-01"), choice)
        assertEquals(EndgameRewardTotals(), adapter.decode(record(otherRows)).endgameRewards)
        val completion = row(FangqiLearningCatalog.endgameKey(first), time = 114)
        val recovered = adapter.decode(record(otherRows + completion))
        assertEquals(EndgameRewardTotals(completedCount = 1, stars = 1, score = 10), recovered.endgameRewards)
        assertEquals(completion, recovered.rows.single { it.contentKey == completion.contentKey })
        assertEquals(recovered.endgameRewards, adapter.decode(adapter.encode(recovered)).endgameRewards)
    }

    @Test fun dailyChoiceRoundTripsWithAllProgressAndRejectsInvalidLabelsOrLockedPuzzles() {
        val date = LocalDate.of(2026, 12, 6)
        val first = FangqiLearningCatalog.endgameIds.first()
        val second = FangqiLearningCatalog.endgameIds[1]
        val choice = FangqiDailyEndgame(date, FangqiLearningCatalog.endgameIds.last())
        val label = FangqiLearningCatalog.dailyRow(choice)
        val completed = FangqiLearningCatalog.keys.map { row(it) }
        val encoded = record(completed + label)
        assertEquals("2", encoded.fields[1])
        assertEquals(3 + completed.size + 1, encoded.fields.size)
        assertEquals(choice, adapter.decode(encoded).dailyEndgame)
        assertEquals(encoded, adapter.encode(adapter.decode(encoded)))
        assertThrows(IOException::class.java) { record(listOf(label)) }
        assertThrows(IOException::class.java) {
            record(listOf(FangqiLearningCatalog.dailyRow(FangqiDailyEndgame(date, first)).copy(completedAtEpochMillis = 1)))
        }
        assertThrows(IOException::class.java) {
            record(listOf(row(FangqiLearningCatalog.endgameKey(first)),
                FangqiLearningCatalog.dailyRow(FangqiDailyEndgame(date, second)),
                FangqiLearningCatalog.dailyRow(FangqiDailyEndgame(date, first))))
        }
    }

    @Test fun legacyRowsKeepTheirWireVersionAndNewPracticeUsesTheExtendedVersion() {
        val old = row("practice:lfq-practice-square-01")
        val added = row("practice:lfq-practice-triple-01", 42)
        val legacy = record(listOf(old))
        assertEquals(listOf("4", "1", "1", old.contentKey, "1", "10"), legacy.fields)
        assertEquals(listOf(old), adapter.decode(legacy).rows)
        val extended = record(listOf(added))
        assertEquals(listOf("4", "2", "1", "${added.contentKey},1,42"), extended.fields)
        assertEquals(listOf(added), adapter.decode(extended).rows)
        assertThrows(IllegalArgumentException::class.java) {
            adapter.decode(GameBackupRecord(legacy.kind, listOf("4", "2", "1", "${old.contentKey},1,10")))
        }
    }

    @Test fun emptyStorageEmitsNoRecordAndIncompatibleRowsArePreserved() = runBlocking {
        val dao = MemoryDao()
        assertTrue(adapter.read(dao).isEmpty())
        dao.rows += row("lesson:unknown")
        try { adapter.read(dao); fail("invalid row must not be filtered") } catch (_: IOException) { }
        assertEquals(listOf(row("lesson:unknown")), dao.rows)
        assertEquals(0, dao.clears)
    }

    @Test fun preparedCollectionOwnsInputAndOnlyInsertsWithoutClearing() = runBlocking {
        val fields = record(listOf(row("lesson:opening"))).fields.toMutableList()
        val input = GameBackupRecord(FangqiLearningBackupAdapter.KIND, fields)
        val prepared = adapter.prepareRestore(input)
        fields[3] = "lesson:unknown"
        val dao = MemoryDao()
        prepared.write(dao)
        assertEquals(listOf(row("lesson:opening")), dao.rows)
        assertEquals(0, dao.clears)
        assertEquals(FangqiLearningBackupAdapter.SLOT, prepared.storageSlot)
    }

    @Test fun foreignGameAndUnknownWireOrContentVersionsAreRejected() {
        val valid = record(listOf(row("lesson:opening")))
        for ((index, value) in listOf(0 to "0", 1 to "2", 4 to "2")) {
            val fields = valid.fields.toMutableList().also { it[index] = value }
            assertThrows(Exception::class.java) { adapter.decode(GameBackupRecord(valid.kind, fields)) }
        }
        assertThrows(IllegalArgumentException::class.java) { adapter.validate(valid, 4) }
        assertThrows(IllegalArgumentException::class.java) { adapter.validate(valid, 6) }
    }

    @Test fun duplicateUnsortedUnknownAndExcessContentCannotBeImported() {
        val valid = record(listOf(row("lesson:opening"), row("lesson:step")))
        val duplicate = valid.fields.toMutableList().also { it[6] = it[3] }
        val unsorted = valid.fields.take(3) + valid.fields.drop(6) + valid.fields.subList(3, 6)
        val unknown = valid.fields.toMutableList().also { it[3] = "practice:foreign" }
        val tooMany = valid.fields.toMutableList().also { it[2] = (FangqiLearningCatalog.MAX_ROWS + 1).toString() }
        for (fields in listOf(duplicate, unsorted, unknown, tooMany)) {
            assertThrows(Exception::class.java) { adapter.decode(GameBackupRecord(valid.kind, fields)) }
        }
    }

    @Test fun malformedNumbersAndTruncatedOrEmptyCollectionsAreRejected() {
        val valid = record(listOf(row("lesson:opening")))
        for ((index, value) in listOf(2 to "0", 2 to "01", 4 to "01", 5 to "-1", 5 to "+1",
            5 to "9223372036854775808", 5 to "1.0")) {
            val fields = valid.fields.toMutableList().also { it[index] = value }
            assertThrows(Exception::class.java) { adapter.decode(GameBackupRecord(valid.kind, fields)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            adapter.decode(GameBackupRecord(valid.kind, valid.fields.dropLast(1)))
        }
    }

    @Test fun newInventoryRequiresItsAdapterAndRejectsForeignGameCodes() {
        val slots = BackupStorageInventory.fromCodes(emptyList(), emptyList(), fangqiLearningCodes = listOf(4, 4))
        assertEquals(setOf(FangqiLearningBackupAdapter.SLOT), slots)
        assertThrows(IllegalArgumentException::class.java) { GameBackupRegistry(emptyList()).requireSupportedSlots(slots) }
        GameBackupRegistry(listOf(adapter)).requireSupportedSlots(slots)
        assertThrows(IllegalArgumentException::class.java) {
            BackupStorageSlot(BackupStorageTable.FANGQI_LEARNING, GameType.GO)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupStorageInventory.fromCodes(emptyList(), emptyList(), fangqiLearningCodes = listOf(999))
        }
    }

    @Test fun registryRejectsDuplicateCompleteCollectionsBeforeAnyRestoreWrite() {
        val valid = record(listOf(row("lesson:opening")))
        val registry = GameBackupRegistry(listOf(adapter))
        assertThrows(IllegalArgumentException::class.java) { registry.prepareRestore(listOf(valid, valid), 5) }
    }

    /** Explicit in-memory DAO; SQLite/transaction behavior belongs to device integration. */
    private class MemoryDao : FangqiLearningProgressDao {
        val rows = mutableListOf<FangqiLearningProgressEntity>()
        var clears = 0
        override suspend fun readAll() = rows.toList()
        override fun observeAll() = flowOf(rows.toList())
        override suspend fun insert(row: FangqiLearningProgressEntity) {
            check(rows.none { it.contentKey == row.contentKey })
            rows += row
        }
        override suspend fun delete(key: String): Int = if (rows.removeAll { it.contentKey == key }) 1 else 0
        override suspend fun clearAll() { clears++; rows.clear() }
    }
}
