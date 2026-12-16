package com.masterofchessstrategy.games.competition_mahjong.data

import android.app.UiAutomation
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test

class CompetitionMahjongFalseWinRecoveryInstrumentedTest {
    @Test fun verifyFalseWinOnEitherSideOfProcessDeath() {
        val arguments = InstrumentationRegistry.getArguments()
        val token = arguments.getString("mahjong_process_token")
        assumeNotNull(token)
        require(UUID.fromString(token).toString() == token)
        val resume = arguments.getString("mahjong_process_reopen") == "true"
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val automation = instrumentation.uiAutomation
        val database = "competition-mahjong-process-qa-$token.db"
        val receipt = File(context.filesDir, "competition-mahjong-process-qa/$token.json")
        val evidence = File(requireNotNull(context.getExternalFilesDir(null)), "mahjong-false-win-recovery-$token")
        check(evidence.isDirectory || evidence.mkdir())
        val beforeKill = if (resume) JSONObject(File(evidence, "penalty.json").readText()) else null

        val launch = automation.executeShellCommand(
            "am start -W -n $PACKAGE/.games.competition_mahjong.CompetitionMahjongFormalProcessCheckActivity " +
                "--es owned_database $database --ez inspect_false_win true",
        )
        val status = ParcelFileDescriptor.AutoCloseInputStream(launch).bufferedReader().use { it.readText() }
        check(status.lineSequence().any { it.trim() == "Status: ok" }) { status }
        click(automation, "开始或继续赛事")
        val table = awaitReceipt(receipt) {
            it.getString("database") == database && (beforeKill == null || it.getInt("pid") != beforeKill.getInt("pid"))
        }
        assertEquals("POSITION_SEEDED_WMO_KONGS", table.getString("strategy"))
        assertEquals(3, table.getInt("round_version"))
        assertEquals(1, table.getInt("difficulty"))
        assertEquals("DISCARD", table.getString("native_phase"))
        if (beforeKill == null) {
            assertEquals(List(4) { 0 }, table.roundScores())
            assertTrue(!table.isNull("false_declaration_tile"))
            save(automation, evidence, "initial", table)
            click(automation, DECLARE)
            click(automation, "确认报和")
            val penalty = awaitReceipt(receipt) { it.getString("checkpoint_sha256") != table.getString("checkpoint_sha256") }
            assertSameMatch(table, penalty)
            assertEquals(table.getInt("pid"), penalty.getInt("pid"))
            assertEquals("DISCARD", penalty.getString("native_phase"))
            val local = penalty.getInt("local_seat")
            val scores = penalty.roundScores()
            assertTrue(scores[local] in setOf(-30, -60))
            assertEquals(List(4) { if (it == local) scores[local] else -scores[local] / 3 }, scores)
            assertStopWin(penalty)
            awaitNode(automation, DECLARE) { !it.isEnabled }
            awaitNode(automation, "competition_mahjong_feedback", scrollTable = true) {
                it.isVisibleToUser && it.text?.contains("本盘停和") == true
            }
            save(automation, evidence, "penalty", penalty)
            val pid = penalty.getInt("pid")
            File(evidence, "waiting-for-kill").writeText(pid.toString())
            awaitProcessDeath(automation, pid)
        } else {
            assertNotEquals(beforeKill.getInt("pid"), table.getInt("pid"))
            for (key in beforeKill.keys()) {
                if (key != "pid") assertEquals(key, beforeKill.get(key).toString(), table.get(key).toString())
            }
            assertStopWin(table)
            awaitNode(automation, DECLARE) { !it.isEnabled }
            awaitNode(automation, table.roundScores()[table.getInt("local_seat")].toString(), scrollTable = true) {
                it.isVisibleToUser
            }
            save(automation, evidence, "restored", table)
            val index = table.getInt("selectable_discard_index")
            click(automation, "competition_mahjong_hand_tile_$index", scrollTable = true)
            click(automation, "competition_mahjong_confirm_discard", scrollTable = true)
            val resumed = awaitReceipt(receipt) { it.getString("checkpoint_sha256") != table.getString("checkpoint_sha256") }
            assertSameMatch(table, resumed)
            val previousDiscards = table.getJSONArray("native_local_discards")
            val discards = resumed.getJSONArray("native_local_discards")
            assertEquals(previousDiscards.length() + 1, discards.length())
            assertEquals(table.getInt("selectable_discard_tile"), discards.getInt(discards.length() - 1))
            assertStopWin(resumed)
            save(automation, evidence, "continued", resumed)
        }
    }

    private fun assertSameMatch(first: JSONObject, next: JSONObject) {
        for (field in listOf(
            "database", "match_id", "hand_index", "settled_hands", "archives", "scores",
            "difficulty", "strategy", "session_version", "round_version", "local_seat", "hints_used", "undos_used",
        )) {
            assertEquals(field, first.get(field), next.get(field))
        }
    }

    private fun assertStopWin(receipt: JSONObject) {
        val local = receipt.getInt("local_seat")
        val disabled = receipt.getJSONArray("native_win_disabled")
        assertEquals(List(4) { it == local }, List(disabled.length(), disabled::getBoolean))
        assertTrue(receipt.isNull("false_declaration_tile"))
    }

    private fun JSONObject.roundScores(): List<Int> =
        getJSONArray("native_round_scores").let { List(it.length(), it::getInt) }

    private fun awaitReceipt(file: File, ready: (JSONObject) -> Boolean): JSONObject {
        val deadline = SystemClock.elapsedRealtime() + 45_000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (file.isFile) {
                val parsed = JSONObject(file.readText())
                if (ready(parsed)) return parsed
            }
            SystemClock.sleep(200)
        }
        error("No committed false-win recovery receipt at ${file.name}")
    }

    private fun awaitProcessDeath(automation: UiAutomation, pid: Int) {
        val deadline = SystemClock.elapsedRealtime() + 45_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val result = automation.executeShellCommand("pidof $PACKAGE:competition_mahjong_formal_qa")
            val live = ParcelFileDescriptor.AutoCloseInputStream(result).bufferedReader().use { it.readText().trim() }
            if (live.isEmpty()) return
            check(live == pid.toString()) { "Unexpected Mahjong process $live" }
            SystemClock.sleep(200)
        }
        error("The original Mahjong process stayed alive")
    }

    private fun click(automation: UiAutomation, target: String, scrollTable: Boolean = false) {
        awaitNode(automation, target, scrollTable) { node ->
            node.isVisibleToUser && node.isEnabled &&
                generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
                    ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun awaitNode(
        automation: UiAutomation,
        target: String,
        scrollTable: Boolean = false,
        ready: (AccessibilityNodeInfo) -> Boolean,
    ) {
        val deadline = SystemClock.elapsedRealtime() + 20_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString() == PACKAGE) {
                val nodes = descendants(root).toList()
                if (nodes.any { (it.viewIdResourceName == target || it.text?.toString() == target) && ready(it) }) return
                if (scrollTable) nodes.firstOrNull {
                    it.isVisibleToUser && it.isScrollable && generateSequence(it) { node -> node.parent }.any { node ->
                        node.viewIdResourceName == "competition_mahjong_table"
                    }
                }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            }
            SystemClock.sleep(200)
        }
        error("Cannot verify active control $target")
    }

    private fun save(automation: UiAutomation, path: File, key: String, evidence: JSONObject) {
        File(path, "$key.json").writeText(evidence.toString())
        val image = checkNotNull(automation.takeScreenshot())
        try {
            File(path, "$key.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
    }

    private fun descendants(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        for (index in 0 until node.childCount) node.getChild(index)?.let { yieldAll(descendants(it)) }
    }

    private companion object {
        const val PACKAGE = "com.masterofchessstrategy"
        const val DECLARE = "competition_mahjong_match_declare"
    }
}
