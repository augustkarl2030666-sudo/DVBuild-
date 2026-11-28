package de.dartvision.neo

import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.DartsGame
import de.dartvision.neo.domain.GameMode
import de.dartvision.neo.domain.GameSettings
import de.dartvision.neo.domain.Hit
import de.dartvision.neo.domain.SetupDraft
import de.dartvision.neo.domain.SetupStep
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit emulator-only fault injection into an isolated test database. */
@RunWith(AndroidJUnit4::class)
class JournalProcessBoundaryTest {
    @Test fun exerciseCommitBoundary() {
        val options = InstrumentationRegistry.getArguments()
        val phase = options.getString("neoJournalPhase")
        assumeTrue("Explicit process-boundary harness required", phase != null)
        check(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val run = checkNotNull(options.getString("neoJournalRun")).also {
            require(it.matches(Regex("[a-f0-9]{32}")))
        }
        val game = DartsGame(GameSettings(GameMode.COUNT_UP, listOf("Ada", "Zoë")))
        val before = GameCodec.encode(game)
        game.throwDart(Hit.single(20))
        val after = GameCodec.encode(game)
        val useActivity = options.getString("neoJournalUi") == "yes"
        val fixtureDraft = if (options.getString("neoJournalDraft") == "yes") {
            require(useActivity)
            SetupDraft().withVisibleNames(listOf("Zoë", "Łukasz")).at(SetupStep.NAMES)
        } else null
        val session = if (useActivity) run else "session"
        val expected = EventStore.ExpectedCommit(session, "$session-dart", "THROW", 1, before, after, null)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = if (useActivity) "neo_games.db" else "neo-test-journal-boundary-$run.db"
        EventStore(context, database).use { store ->
            when (phase) {
                "kill-before", "kill-after" -> {
                    assertTrue(store.commit(session, "$session-create", "SESSION_CREATED", GameCodec.decode(before)))
                    fixtureDraft?.let(store::saveSetupDraft)
                    store.stageGameAction(expected)
                    if (phase == "kill-before") store.writableDatabase.beginTransaction()
                    assertNotNull(store.commitStagedAction(expected, game))
                    Log.i("NeoJournalBoundary", "$run $phase pid=${Process.myPid()}")
                    Process.killProcess(Process.myPid())
                    error("Process kill returned without termination")
                }
                "check-before", "check-after" -> {
                    val committed = phase == "check-after"
                    assertEquals(expected, store.pendingGameAction())
                    val savedDraft = store.loadSetupDraft()
                    fixtureDraft?.let { assertEquals(it, savedDraft) }
                    if (useActivity) {
                        verifyActivityRecovery(committed, savedDraft)
                    } else {
                        assertEquals(if (committed) EventStore.CommitStatus.COMMITTED else EventStore.CommitStatus.ABSENT,
                            store.settlePendingAction())
                    }
                    assertNull(store.pendingGameAction())
                    assertNull(store.settlePendingAction())
                    assertEquals(savedDraft, store.loadSetupDraft())
                    val saved = checkNotNull(store.versionedSession(session))
                    assertEquals(if (committed) 2L else 1L, saved.revision)
                    assertEquals(if (committed) after else before, GameCodec.encode(saved.game))
                    assertEquals(if (committed) 2L else 1L, store.eventCount(session))
                    if (committed) {
                        assertTrue(saved.game.undo())
                        assertEquals(before, GameCodec.encode(saved.game))
                    }
                    Log.i("NeoJournalBoundary", "$run $phase pid=${Process.myPid()}")
                }
                else -> error("Unexpected phase")
            }
        }
    }

    private fun verifyActivityRecovery(committed: Boolean, draft: SetupDraft) {
        val i = InstrumentationRegistry.getInstrumentation()
        val activity = i.startActivitySync(Intent(i.targetContext, NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        fun views(view: View): List<View> = listOf(view) +
            if (view is ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()
        try {
            if (!committed) {
                var accepted = false
                val deadline = SystemClock.uptimeMillis() + 15_000
                while (!accepted && SystemClock.uptimeMillis() < deadline) {
                    val root = i.uiAutomation.rootInActiveWindow
                    val message = root?.findAccessibilityNodeInfosByText("Die beim Abbruch ausstehende Spielaktion wurde nicht gespeichert.")
                    val button = root?.findAccessibilityNodeInfosByText("Verstanden")?.firstOrNull()
                    accepted = !message.isNullOrEmpty() && button?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                    if (!accepted) SystemClock.sleep(100)
                }
                assertTrue("Interrupted action notification was shown and dismissed", accepted)
            }
            if (draft.inProgress) {
                val title = when (draft.step) {
                    SetupStep.COUNT -> "Wie viele Spieler machen mit?"
                    SetupStep.NAMES -> "Spielernamen eintragen – keine Personenerkennung"
                    SetupStep.MODES -> "Spielart auswählen – danach die Kamera aufstellen"
                }
                UiTestWait.until(i, "restored setup draft") {
                    val visible = views(activity.window.decorView)
                    visible.filterIsInstance<TextView>().any { it.text.toString() == title } &&
                        (draft.step != SetupStep.NAMES ||
                            visible.filterIsInstance<EditText>().map { it.text.toString() } == draft.rawNames.take(draft.playerCount))
                }
                return
            }
            val resume = "SPIEL FORTSETZEN"
            UiTestWait.until(i, "resume saved game") {
                views(activity.window.decorView).filterIsInstance<TextView>().any { it.text.toString() == resume && it.isEnabled }
            }
            i.runOnMainSync {
                assertTrue(views(activity.window.decorView).filterIsInstance<TextView>().single { it.text.toString() == resume }.performClick())
            }
            val darts = if (committed) 1 else 0
            val score = if (committed) "20" else "0"
            UiTestWait.until(i, "recovered game in UI") {
                val labels = views(activity.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }
                labels.any { it.startsWith("Count-Up · 8 Runden · Runde 1 · Dart $darts/3") } && score in labels
            }
        } finally {
            i.runOnMainSync { activity.finish() }
        }
    }
}
