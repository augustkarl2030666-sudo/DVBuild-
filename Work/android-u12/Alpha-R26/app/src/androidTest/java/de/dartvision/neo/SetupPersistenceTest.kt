package de.dartvision.neo

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Real SQLite and Android JSON, isolated databases only. Legacy DDL is frozen from ced79d8. */
@RunWith(AndroidJUnit4::class)
class SetupPersistenceTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val testDb="neo-draft-test-${UUID.randomUUID()}.db"
    @After fun cleanup(){context.deleteDatabase(testDb)}
    private fun game()=DartsGame(GameSettings(GameMode.COUNT_UP,listOf("Zoë","李"))).apply{throwDart(Hit.single(20))}
    private fun pending()=SetupDraft(playerCount=8).withName(0,"  Zoë  ").withName(1,"").withName(7,"李").at(SetupStep.NAMES)
    private fun payload(db:SQLiteDatabase,table:String,id:String)=db.rawQuery("SELECT payload FROM $table WHERE id=?",arrayOf(id)).use{it.moveToFirst();it.getString(0)}
    private fun legacy(version:Int=1,collision:Boolean=false):String {
        val encoded=GameCodec.encode(game())
        context.openOrCreateDatabase(testDb,0,null).use{db->
            db.execSQL("CREATE TABLE sessions (id TEXT PRIMARY KEY NOT NULL, payload TEXT NOT NULL, modified INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE events (id TEXT PRIMARY KEY NOT NULL, session_id TEXT NOT NULL, action TEXT NOT NULL, payload TEXT NOT NULL, created INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX events_by_session ON events(session_id,created)")
            db.insertOrThrow("sessions",null,ContentValues().apply{put("id","old");put("payload",encoded);put("modified",1234567L)})
            db.insertOrThrow("events",null,ContentValues().apply{put("id","old-event");put("session_id","old");put("action","THROW");put("payload",encoded);put("created",1234567L)})
            if(collision){db.execSQL("CREATE TABLE setup_drafts (marker TEXT NOT NULL)");db.execSQL("INSERT INTO setup_drafts VALUES ('keep')")}
            if(version==2){
                db.execSQL("CREATE TABLE setup_drafts (id INTEGER PRIMARY KEY CHECK(id=1), payload TEXT NOT NULL)")
                db.execSQL("INSERT INTO setup_drafts VALUES (1,?)", arrayOf(SetupDraftCodec.encode(pending())))
            }
            db.version=version
        }
        return encoded
    }

    @Test fun schemaTwoPreservesDraftAndGameWhileAddingReceiptSchema(){
        val original=legacy(version=2)
        EventStore(context,testDb).use{store->
            val db=store.readableDatabase
            assertEquals(4,db.version)
            assertEquals(original,payload(db,"sessions","old"))
            assertEquals(original,payload(db,"events","old-event"))
            assertEquals(SetupDraftCodec.encode(pending()),payload(db,"setup_drafts","1"))
            db.rawQuery("SELECT revision,modified FROM sessions WHERE id='old'",null).use{
                assertTrue(it.moveToFirst())
                assertEquals(0L,it.getLong(0))
                assertEquals(1234567L,it.getLong(1))
            }
            db.rawQuery("SELECT COUNT(*) FROM commit_receipts",null).use{
                assertTrue(it.moveToFirst())
                assertEquals(0,it.getInt(0))
            }
            val restored=store.lastSession()!!.second
            assertTrue(restored.undo())
            assertEquals(0,restored.current.score)
        }
    }

    @Test fun schemaThreePreservesExistingCommitReceipts(){
        EventStore(context,testDb).use{store->
            assertTrue(store.commit("old","old-event","SAVE",game()))
            val db=store.writableDatabase
            db.execSQL("DROP TABLE pending_game_action")
            db.version=3
        }
        EventStore(context,testDb).use{store->
            assertEquals(4,store.readableDatabase.version)
            assertEquals(1L,store.versionedSession("old")?.revision)
            assertEquals(1L,store.eventCount("old"))
            store.readableDatabase.rawQuery("SELECT after_revision FROM commit_receipts WHERE event_id='old-event'",null).use{
                assertTrue(it.moveToFirst())
                assertEquals(1L,it.getLong(0))
            }
            assertNull(store.pendingGameAction())
        }
    }

    @Test fun codecPreservesRawNamesModesAndSteps(){
        GameMode.entries.forEach{mode->SetupStep.entries.forEach{step->
            val draft=pending().copy(mode=mode,step=step)
            assertEquals(draft,SetupDraftCodec.decode(SetupDraftCodec.encode(draft)))
            assertEquals(draft.completed(),SetupDraftCodec.decode(SetupDraftCodec.encode(draft.completed())))
        }}
        val base=SetupDraftCodec.encode(pending())
        val malformed=listOf(
            JSONObject(base).put("schema",2),JSONObject(base).put("count",9),JSONObject(base).put("count","8"),
            JSONObject(base).put("names",JSONArray(listOf("only one"))),JSONObject(base).put("inProgress","true"),
            JSONObject(base).put("mode","UNKNOWN"),JSONObject(base).put("step","GAME"),
            JSONObject(base).put("names",JSONArray(List(8){4}))
        )
        malformed.forEach{assertNotNull("Malformed draft must fail: $it",runCatching{SetupDraftCodec.decode(it.toString())}.exceptionOrNull())}
    }
    @Test fun emptyDraftLoadDoesNotCreateAGameOrWriteDefaults(){
        EventStore(context,testDb).use{store->
            assertEquals(SetupDraft(),store.loadSetupDraft());assertNull(store.lastSession())
            store.readableDatabase.rawQuery("SELECT COUNT(*) FROM setup_drafts",null).use{it.moveToFirst();assertEquals(0,it.getInt(0))}
        }
    }
    @Test fun draftsSurviveReopenWithoutChangingGameOrUndo(){
        val original=game();val before=GameCodec.encode(original)
        EventStore(context,testDb).use{store->
            assertTrue(store.commit("game","event","THROW",original));store.saveSetupDraft(pending())
            assertEquals(1L,store.eventCount("game"));assertEquals(before,payload(store.readableDatabase,"sessions","game"))
        }
        EventStore(context,testDb).use{store->
            assertEquals(pending(),store.loadSetupDraft());val saved=store.lastSession()!!.second
            assertEquals(20,saved.current.score);assertTrue(saved.undo());assertEquals(0,saved.current.score)
            assertEquals(1L,store.eventCount("game"))
        }
    }
    @Test fun failedDraftWriteKeepsPreviousDraftAndGame(){
        EventStore(context,testDb).use{store->
            val original=game();assertTrue(store.commit("game","event","THROW",original));store.saveSetupDraft(pending())
            store.writableDatabase.execSQL("CREATE TRIGGER fail_draft BEFORE INSERT ON setup_drafts BEGIN SELECT RAISE(ABORT,'test draft failure'); END")
            val edited=pending().withName(0,"not committed")
            assertTrue(runCatching{store.saveSetupDraft(edited)}.exceptionOrNull() is SQLiteException)
            assertEquals(pending(),store.loadSetupDraft());assertEquals(20,store.lastSession()!!.second.current.score)
            assertEquals(1L,store.eventCount("game"))
            store.writableDatabase.execSQL("DROP TRIGGER fail_draft");store.saveSetupDraft(edited);assertEquals(edited,store.loadSetupDraft())
        }
    }
    @Test fun damagedDraftIsRejectedAndKeptForRecovery(){
        EventStore(context,testDb).use{store->
            assertTrue(store.commit("game","event","THROW",game()));store.saveSetupDraft(pending())
            val damaged=JSONObject(SetupDraftCodec.encode(pending())).put("schema",999).toString()
            store.writableDatabase.execSQL("UPDATE setup_drafts SET payload=? WHERE id=1",arrayOf(damaged))
            assertNotNull(runCatching{store.loadSetupDraft()}.exceptionOrNull())
            assertEquals(damaged,payload(store.readableDatabase,"setup_drafts","1"))
            assertEquals(20,store.lastSession()!!.second.current.score);assertEquals(1L,store.eventCount("game"))
        }
    }
    @Test fun newSessionAndDraftCompletionCommitTogetherOrNeither(){
        EventStore(context,testDb).use{store->
            assertTrue(store.commit("old","old-event","THROW",game()));store.saveSetupDraft(pending())
            store.writableDatabase.execSQL("CREATE TRIGGER fail_draft BEFORE INSERT ON setup_drafts BEGIN SELECT RAISE(ABORT,'test atomic failure'); END")
            val next=DartsGame(pending().gameSettings())
            assertTrue(runCatching{store.commit("new","new-event","CREATE",next,pending().completed())}.exceptionOrNull() is SQLiteException)
            assertEquals("old",store.lastSession()!!.first);assertEquals(0L,store.eventCount("new"));assertEquals(pending(),store.loadSetupDraft())
            store.writableDatabase.execSQL("DROP TRIGGER fail_draft")
            assertTrue(store.commit("new","new-event","CREATE",next,pending().completed()))
            assertEquals(pending().completed(),store.loadSetupDraft());assertEquals("new",store.lastSession()!!.first)
            store.saveSetupDraft(pending().withName(0,"next draft"))
            assertFalse(store.commit("new","new-event","CREATE",next,pending().completed()))
            assertEquals("next draft",store.loadSetupDraft().rawNames.first())
        }
    }
    @Test fun schema1UpgradeKeepsEveryLegacyRowAndUndo(){
        val original=legacy()
        EventStore(context,testDb).use{store->
            assertEquals(4,store.readableDatabase.version);assertEquals("old",store.lastSession()!!.first)
            assertEquals(original,payload(store.readableDatabase,"sessions","old"))
            assertEquals(original,payload(store.readableDatabase,"events","old-event"))
            assertEquals(1L,store.eventCount("old"));assertEquals(SetupDraft(),store.loadSetupDraft())
            val saved=store.lastSession()!!.second;assertEquals(20,saved.current.score);assertTrue(saved.undo());assertEquals(0,saved.current.score)
            store.saveSetupDraft(pending());assertEquals(original,payload(store.readableDatabase,"sessions","old"))
            store.readableDatabase.rawQuery("SELECT action,created FROM events WHERE id='old-event'",null).use{it.moveToFirst();assertEquals("THROW",it.getString(0));assertEquals(1234567L,it.getLong(1))}
        }
    }
    @Test fun failedUpgradeDoesNotDropDataOrAdvanceVersion(){
        val original=legacy(collision=true)
        EventStore(context,testDb).use{store->assertTrue(runCatching{store.writableDatabase}.exceptionOrNull() is SQLiteException)}
        context.openOrCreateDatabase(testDb,0,null).use{db->
            assertEquals(1,db.version);assertEquals(original,payload(db,"sessions","old"));assertEquals(original,payload(db,"events","old-event"))
            db.rawQuery("SELECT marker FROM setup_drafts",null).use{it.moveToFirst();assertEquals("keep",it.getString(0))}
        }
    }
    @Test fun futureSchemaIsNotDestructivelyDowngraded(){
        val original=legacy(version=99)
        EventStore(context,testDb).use{store->assertTrue(runCatching{store.writableDatabase}.exceptionOrNull() is IllegalStateException)}
        context.openOrCreateDatabase(testDb,0,null).use{db->assertEquals(99,db.version);assertEquals(original,payload(db,"sessions","old"));assertEquals(original,payload(db,"events","old-event"))}
    }
}
