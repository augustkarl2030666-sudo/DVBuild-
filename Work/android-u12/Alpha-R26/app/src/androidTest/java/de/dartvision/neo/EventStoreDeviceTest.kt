package de.dartvision.neo

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Uses an isolated test DB, never the user's actual DartVision-NEO game. */
@RunWith(AndroidJUnit4::class)
class EventStoreDeviceTest {
    @Test fun restoresClosedDatabaseCopyWithDraftJournalAndPendingAction() {
        val game = DartsGame(GameSettings(GameMode.COUNT_UP, listOf("Zoë", "李")))
        val draft = SetupDraft(playerCount = 2).withName(0, "Zoë").withName(1, "李")
        val before = GameCodec.encode(game)
        val restoredName = "neo-device-restore-${UUID.randomUUID()}.db"
        val source = context.getDatabasePath(testDb)
        val restoredFile = context.getDatabasePath(restoredName)
        val expected = EventStore(context, testDb).use { store ->
            assertTrue(store.commit("s", "create", "SESSION_CREATED", game, draft))
            game.throwDart(Hit.single(20))
            EventStore.ExpectedCommit("s", "dart", "THROW", 1, before, GameCodec.encode(game), null).also {
                store.stageGameAction(it)
                assertNotNull(store.commitStagedAction(it, game))
                val db = store.writableDatabase
                val mode = db.rawQuery("PRAGMA journal_mode", null).use { row ->
                    assertTrue(row.moveToFirst())
                    row.getString(0)
                }
                db.rawQuery("PRAGMA synchronous", null).use { row ->
                    assertTrue(row.moveToFirst())
                    assertEquals(2, row.getInt(0))
                    Log.i("NeoJournalStorage", "journal_mode=$mode synchronous=${row.getInt(0)}")
                }
            }
        }
        val original = source.readBytes()
        for (suffix in listOf("-journal", "-wal", "-shm")) {
            assertEquals("Closed database must be self-contained: $suffix", 0L,
                java.io.File(source.path + suffix).length())
        }
        try {
            source.copyTo(restoredFile, overwrite = false)
            assertArrayEquals(original, restoredFile.readBytes())
            EventStore(context, restoredName).use { restored ->
                restored.readableDatabase.rawQuery("PRAGMA integrity_check", null).use { row ->
                    assertTrue(row.moveToFirst())
                    assertEquals("ok", row.getString(0))
                    assertFalse(row.moveToNext())
                }
                assertEquals(draft, restored.loadSetupDraft())
                assertEquals(expected, restored.pendingGameAction())
                assertEquals(EventStore.CommitStatus.COMMITTED, restored.settlePendingAction())
                assertNull(restored.pendingGameAction())
                val saved = checkNotNull(restored.versionedSession("s"))
                assertEquals(expected.afterPayload, GameCodec.encode(saved.game))
                assertEquals(2L, saved.revision)
                assertTrue(saved.game.undo())
                assertEquals(before, GameCodec.encode(saved.game))
                assertNotNull(restored.commitAtRevision("s", "undo", "UNDO", saved.game, saved.revision))
                assertEquals(3L, restored.eventCount("s"))
            }
            assertArrayEquals(original, source.readBytes())
            EventStore(context, testDb).use { store ->
                assertEquals(expected, store.pendingGameAction())
                assertEquals(2L, store.eventCount("s"))
            }
        } finally {
            context.deleteDatabase(restoredName)
        }
    }
    @Test fun pendingConflictSurvivesReopenAndPreventsReplacement() {
        val game = DartsGame(GameSettings(GameMode.COUNT_UP, listOf("Ada")))
        val before = GameCodec.encode(game)
        game.throwDart(Hit.single(20))
        val expected = EventStore.ExpectedCommit("s", "hit", "THROW", 1, before, GameCodec.encode(game), null)
        EventStore(context, testDb).use { store ->
            assertTrue(store.commit("s", "create", "SESSION_CREATED", GameCodec.decode(before)))
            assertNull(store.commitStagedAction(expected, game))
            store.stageGameAction(expected)
            assertNotNull(store.commitAtRevision("s", "other", "THROW", game, 1))
        }
        EventStore(context, testDb).use { reopened ->
            assertEquals(EventStore.CommitStatus.CONFLICT, reopened.settlePendingAction())
            assertEquals(expected, reopened.pendingGameAction())
            try {
                reopened.stageGameAction(expected.copy(eventId = "replacement"))
                fail("Unresolved action must not be overwritten")
            } catch (_: android.database.sqlite.SQLiteConstraintException) {
                assertEquals(expected, reopened.pendingGameAction())
                assertEquals(2L, reopened.eventCount("s"))
            }
        }
    }
    @Test fun receiptResolutionAfterReopenNeverReplaysTheAction() {
        val game = DartsGame(GameSettings(GameMode.COUNT_UP, listOf("Zoë", "李")))
        val before = GameCodec.encode(game)
        game.throwDart(Hit.single(20))
        val expected = EventStore.ExpectedCommit("s", "hit", "THROW", 1, before, GameCodec.encode(game), null)
        EventStore(context, testDb).use { store ->
            assertEquals(EventStore.CommitStatus.UNKNOWN, store.resolveCommit(expected))
            assertTrue(store.commit("s", "create", "SESSION_CREATED", GameCodec.decode(before)))
            assertEquals(EventStore.CommitStatus.ABSENT, store.resolveCommit(expected))
            assertEquals(1L, store.eventCount("s"))
            assertNotNull(store.commitAtRevision("s", "hit", "THROW", game, 1))
        }
        EventStore(context, testDb).use { reopened ->
            assertEquals(EventStore.CommitStatus.COMMITTED, reopened.resolveCommit(expected))
            assertEquals(EventStore.CommitStatus.CONFLICT, reopened.resolveCommit(expected.copy(action = "UNDO")))
            assertEquals(EventStore.CommitStatus.CONFLICT, reopened.resolveCommit(expected.copy(afterPayload = before)))
            assertEquals(EventStore.CommitStatus.CONFLICT, reopened.resolveCommit(expected.copy(turnClaim = "other")))
            assertEquals(2L, reopened.eventCount("s"))
            assertTrue(game.undo())
            assertNotNull(reopened.commitAtRevision("s", "undo", "UNDO", game, 2))
            assertEquals(EventStore.CommitStatus.CONFLICT, reopened.resolveCommit(expected))
            assertEquals(3L, reopened.eventCount("s"))
        }
    }
    @Test fun revisionCommitBindsBeforeAndAfterAndRollsBackDuplicateTurnClaim() {
        EventStore(context, testDb).use { store ->
            val game = DartsGame(GameSettings(GameMode.COUNT_UP, listOf("Zoë", "李")))
            assertTrue(store.commit("s", "create", "SESSION_CREATED", game))
            val before = GameCodec.encode(game)
            game.throwDart(Hit.single(20))
            val after = GameCodec.encode(game)
            val evidence = "a".repeat(64)
            assertEquals(2L, checkNotNull(store.commitAtRevision("s", "hit", "THROW", game, 1, evidence, "s:turn:1")).revision)
            assertNull(store.commitAtRevision("s", "stale", "THROW", game, 1))
            assertNull(store.commitAtRevision("s", "hit", "THROW", game, 2))
            store.readableDatabase.rawQuery(
                "SELECT before_revision,after_revision,before_payload,payload,evidence_sha256,turn_claim FROM commit_receipts JOIN events ON id=event_id WHERE event_id='hit'",
                null,
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals(1L, it.getLong(0))
                assertEquals(2L, it.getLong(1))
                assertEquals(before, it.getString(2))
                assertEquals(after, it.getString(3))
                assertEquals(evidence, it.getString(4))
                assertEquals("s:turn:1", it.getString(5))
            }
            assertTrue(game.undo())
            try {
                store.commitAtRevision("s", "rollback", "UNDO", game, 2, turnClaim = "s:turn:1")
                fail("Duplicate turn claim should abort the transaction")
            } catch (_: android.database.sqlite.SQLiteConstraintException) {
                assertEquals(2L, store.eventCount("s"))
                val saved = checkNotNull(store.versionedSession("s"))
                assertEquals(2L, saved.revision)
                assertEquals(after, GameCodec.encode(saved.game))
            }
        }
    }
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val testDb="neo-device-test-${UUID.randomUUID()}.db"
    @After fun cleanup(){context.deleteDatabase(testDb)}
    @Test fun savedDartAndUndoSurviveDatabaseReopen(){
        val sid=UUID.randomUUID().toString()
        val g=DartsGame(GameSettings(GameMode.X301,listOf("Kevin","Sascha"),outRule=OutRule.STRAIGHT))
        EventStore(context,testDb).use { db->
            assertTrue(db.commit(sid,"start","CREATE",g))
            g.throwDart(Hit.triple(20))
            assertTrue(db.commit(sid,"dart1","THROW",g))
            assertFalse(db.commit(sid,"dart1","THROW",g))
        }
        EventStore(context,testDb).use { db->
            val loaded=db.lastSession()
            assertNotNull(loaded)
            val restored=loaded!!.second
            assertEquals(241,restored.current.score)
            assertTrue(restored.undo())
            assertEquals(301,restored.current.score)
            assertTrue(db.commit(sid,"undo1","UNDO",restored))
        }
        EventStore(context,testDb).use{ db->
            assertEquals(301,db.lastSession()!!.second.current.score)
            assertEquals(3L,db.eventCount(sid))
        }
    }

    @Test fun failedSessionWriteRollsBackEventAndAllowsSameIdRetry(){
        val game=DartsGame(GameSettings(GameMode.X301,listOf("Test"),outRule=OutRule.STRAIGHT))
        EventStore(context,testDb).use { db->
            assertTrue(db.commit("session","start","CREATE",game))
            game.throwDart(Hit.triple(20))
            db.writableDatabase.execSQL("CREATE TRIGGER fail_session_insert BEFORE INSERT ON sessions BEGIN SELECT RAISE(ABORT,'test failure'); END")
            try {
                db.commit("session","dart","THROW",game)
                fail("Injected storage error must propagate")
            } catch(expected:android.database.sqlite.SQLiteException) { /* real SQLite transaction rollback */ }
            assertEquals(1L,db.eventCount("session"))
            assertEquals(301,db.lastSession()!!.second.current.score)
            db.writableDatabase.execSQL("DROP TRIGGER fail_session_insert")
            assertTrue(db.commit("session","dart","THROW",game))
        }
        EventStore(context,testDb).use { db->
            assertEquals(2L,db.eventCount("session"))
            assertEquals(241,db.lastSession()!!.second.current.score)
        }
    }

    @Test fun newerCommitWinsEvenAfterWallClockMovesBackward(){
        val game=DartsGame(GameSettings(GameMode.COUNT_UP,listOf("Test")))
        // Simulate a previous commit from a future wall-clock value without changing the device clock.
        val future=System.currentTimeMillis()+86_400_000L
        EventStore(context,testDb).use { db->
            assertTrue(db.commit("old","old-event","CREATE",game))
            db.writableDatabase.execSQL("UPDATE sessions SET modified=? WHERE id=?",arrayOf(future,"old"))
            game.throwDart(Hit.single(20))
            assertTrue(db.commit("new","new-event","THROW",game))
            assertFalse(db.commit("old","new-event","THROW",game))
            db.readableDatabase.rawQuery("SELECT modified FROM sessions WHERE id='new'",null).use {
                assertTrue(it.moveToFirst());assertEquals(future+1L,it.getLong(0))
            }
            assertEquals(1L,db.eventCount("old"));assertEquals(1L,db.eventCount("new"))
        }
        EventStore(context,testDb).use { db->
            val saved=checkNotNull(db.lastSession())
            assertEquals("new",saved.first);assertEquals(20,saved.second.current.score)
        }
    }

    @Test fun versionedCommitRejectsStaleWriterAndDuplicateEvenAfterUndo(){
        val initial=DartsGame(GameSettings(GameMode.X301,listOf("Test"),outRule=OutRule.STRAIGHT))
        EventStore(context,testDb).use { a->
            assertTrue(a.commit("s","start","CREATE",initial))
            EventStore(context,testDb).use { b->
                val first=checkNotNull(a.versionedSession("s"))
                val stale=checkNotNull(b.versionedSession("s"))
                first.game.throwDart(Hit.triple(20))
                val r=checkNotNull(a.commitIfCurrent("s","dart","THROW",first.game,first.modified))
                assertTrue(r>first.modified)
                stale.game.throwDart(Hit.single(1))
                assertNull(b.commitIfCurrent("s","stale","THROW",stale.game,stale.modified))
                assertNull(b.commitIfCurrent("s","dart","THROW",stale.game,r))
                assertNull(b.commitIfCurrent("absent","missing","THROW",stale.game,r))
                assertEquals(241,checkNotNull(b.versionedSession("s")).game.current.score)
                assertTrue(first.game.undo())
                val undo=checkNotNull(a.commitIfCurrent("s","undo","UNDO",first.game,r))
                assertTrue(undo>r)
                assertNull(b.commitIfCurrent("s","stale2","THROW",stale.game,stale.modified))
                assertEquals(3L,a.eventCount("s"))
                assertEquals(301,checkNotNull(b.versionedSession("s")).game.current.score)
            }
        }
    }

    @Test fun versionedCommitRollbackDoesNotConsumeRevisionOrId(){
        val game=DartsGame(GameSettings(GameMode.X301,listOf("Test"),outRule=OutRule.STRAIGHT))
        EventStore(context,testDb).use { db->
            assertTrue(db.commit("s","start","CREATE",game))
            val original=checkNotNull(db.versionedSession("s"))
            game.throwDart(Hit.single(20))
            db.writableDatabase.execSQL("CREATE TRIGGER fail_cas BEFORE INSERT ON sessions BEGIN SELECT RAISE(ABORT,'test failure'); END")
            try {
                db.commitIfCurrent("s","dart","THROW",game,original.modified)
                fail("Injected storage error must propagate")
            } catch(expected:android.database.sqlite.SQLiteException) { }
            assertEquals(original.modified,checkNotNull(db.versionedSession("s")).modified)
            assertEquals(1L,db.eventCount("s"))
            db.writableDatabase.execSQL("DROP TRIGGER fail_cas")
            assertNotNull(db.commitIfCurrent("s","dart","THROW",game,original.modified))
            assertEquals(2L,db.eventCount("s"))
        }
    }

    @Test fun allSeventeenModesRoundTripIncludingUndoHistory(){
        GameMode.entries.forEach { mode->
            val sid=mode.name
            val game=DartsGame(GameSettings(mode,listOf("A","B"),outRule=OutRule.STRAIGHT))
            game.throwDart(Hit.single(20))
            game.throwDart(Hit.MISS)
            val expected=game.snapshot()
            val history=game.persistedUndoHistory()
            EventStore(context,testDb).use { assertTrue(it.commit(sid,sid,"SAVE",game)) }
            EventStore(context,testDb).use { db->
                val restored=db.lastSession()!!.second
                assertEquals(mode,restored.settings.mode)
                assertEquals(expected,restored.snapshot())
                assertEquals(history,restored.persistedUndoHistory())
                assertTrue(restored.undo())
                assertEquals(1,restored.darts)
            }
        }
    }
}
