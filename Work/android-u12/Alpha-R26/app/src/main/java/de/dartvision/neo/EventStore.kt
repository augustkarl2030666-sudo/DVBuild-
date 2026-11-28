package de.dartvision.neo

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import de.dartvision.neo.domain.DartsGame
import de.dartvision.neo.domain.SetupDraft

/** Persisted ordering key; wall-clock event timestamps remain separate. */
internal fun nextSessionModified(now:Long,previousModified:Long?):Long {
    if(previousModified==null || now>previousModified)return now
    check(previousModified < Long.MAX_VALUE){"Spielstand-Reihenfolge erschöpft"}
    return previousModified+1L
}

/** One SQLite transaction per committed state; duplicates reject at unique event-id index. */
class EventStore(context:Context, databaseName:String="neo_games.db"):SQLiteOpenHelper(context,databaseName,null,4) {
    private val databaseFile = context.getDatabasePath(databaseName)

    init {
        if (Build.VERSION.SDK_INT >= 28) {
            setOpenParams(SQLiteDatabase.OpenParams.Builder()
                .setSynchronousMode(SQLiteDatabase.SYNC_MODE_FULL).build())
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        if (Build.VERSION.SDK_INT < 28 && !db.isReadOnly) db.execSQL("PRAGMA synchronous=FULL")
    }

    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE sessions (id TEXT PRIMARY KEY NOT NULL, payload TEXT NOT NULL, modified INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE events (id TEXT PRIMARY KEY NOT NULL, session_id TEXT NOT NULL, action TEXT NOT NULL, payload TEXT NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX events_by_session ON events(session_id,created)")
        createSetupTable(db)
        addReceiptSchema(db)
        createPendingActionTable(db)
    }
    private fun createSetupTable(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE setup_drafts (id INTEGER PRIMARY KEY CHECK(id=1), payload TEXT NOT NULL)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
        check(oldVersion in 1..3 && newVersion == 4) {
            "Keine destruktive Migration erlaubt: $oldVersion->$newVersion"
        }
        if (oldVersion == 1) createSetupTable(db)
        if (oldVersion < 3) addReceiptSchema(db)
        createPendingActionTable(db)
    }
    private fun createPendingActionTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE pending_game_action (
            slot INTEGER PRIMARY KEY CHECK(slot=1),
            session_id TEXT NOT NULL, event_id TEXT NOT NULL, action TEXT NOT NULL,
            before_revision INTEGER NOT NULL CHECK(before_revision >= 0),
            before_payload TEXT NOT NULL, after_payload TEXT NOT NULL, turn_claim TEXT
        )""")
    }
    private fun addReceiptSchema(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE sessions ADD COLUMN revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0)")
        db.execSQL("""CREATE TABLE commit_receipts (
            event_id TEXT PRIMARY KEY NOT NULL,
            before_revision INTEGER NOT NULL CHECK(before_revision >= 0),
            after_revision INTEGER NOT NULL CHECK(after_revision > before_revision),
            before_payload TEXT NOT NULL,
            evidence_sha256 TEXT,
            turn_claim TEXT UNIQUE,
            FOREIGN KEY(event_id) REFERENCES events(id)
        )""")
    }
    override fun onDowngrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
        throw IllegalStateException("Keine destruktive Migration erlaubt: $oldVersion->$newVersion")
    }
    fun loadSetupDraft():SetupDraft = readableDatabase.rawQuery("SELECT payload FROM setup_drafts WHERE id=1",null).use { c->
        if(c.moveToFirst()) SetupDraftCodec.decode(c.getString(0)) else SetupDraft()
    }
    private fun writeSetupDraft(db:SQLiteDatabase,payload:String) {
        val row=db.insertWithOnConflict("setup_drafts",null,ContentValues().apply {
            put("id",1);put("payload",payload)
        },SQLiteDatabase.CONFLICT_REPLACE)
        check(row != -1L){"Entwurf nicht speicherbar"}
    }
    fun saveSetupDraft(draft:SetupDraft) {
        val payload=SetupDraftCodec.encode(draft)
        val db=writableDatabase
        db.beginTransaction()
        try {writeSetupDraft(db,payload);db.setTransactionSuccessful()}
        finally {db.endTransaction()}
    }
    fun lastSession():Pair<String,DartsGame>? {
        return lastVersionedSession()?.let { it.id to it.game }
    }
    fun lastVersionedSession():VersionedSession? {
        return readableDatabase.rawQuery("SELECT id,payload,modified,revision FROM sessions ORDER BY modified DESC,id ASC LIMIT 1",null).use { c ->
            if (!c.moveToFirst()) null else VersionedSession(c.getString(0),c.getLong(2),GameCodec.decode(c.getString(1)),c.getLong(3),c.getString(1))
        }
    }
    /** Read game and revision from the same row; use only for an existing session. */
    data class VersionedSession(val id:String,val modified:Long,val game:DartsGame,val revision:Long,internal val payload:String)
    fun versionedSession(sessionId:String):VersionedSession? {
        require(sessionId.isNotBlank())
        return readableDatabase.rawQuery("SELECT payload,modified,revision FROM sessions WHERE id=?",arrayOf(sessionId)).use { c->
            if(!c.moveToFirst()) null else VersionedSession(sessionId,c.getLong(1),GameCodec.decode(c.getString(0)),c.getLong(2),c.getString(0))
        }
    }
    fun commit(sessionId:String, eventId:String,action:String,game:DartsGame,setupAfterCommit:SetupDraft?=null):Boolean =
        commitInternal(sessionId,eventId,action,game,setupAfterCommit)!=null

    /** Conditional write for a future automatic coordinator. Null = stale/missing/duplicate.
     * Exceptions, including endTransaction failure, must be treated as uncertain by the caller.
     * The returned revision belongs to this commit, not a later read of the session.
     */
    fun commitIfCurrent(sessionId:String,eventId:String,action:String,game:DartsGame,expectedModified:Long):Long? =
        commitInternal(sessionId,eventId,action,game,null,expectedModified=expectedModified)?.modified

    data class CommitVersion(val modified: Long, val revision: Long)

    internal data class ExpectedCommit(
        val sessionId: String, val eventId: String, val action: String,
        val beforeRevision: Long, val beforePayload: String, val afterPayload: String,
        val turnClaim: String?,
    )

    internal enum class CommitStatus { COMMITTED, ABSENT, CONFLICT, UNKNOWN }

    internal fun stageGameAction(expected: ExpectedCommit) {
        writableDatabase.insertOrThrow("pending_game_action", null, ContentValues().apply {
            put("slot", 1)
            put("session_id", expected.sessionId)
            put("event_id", expected.eventId)
            put("action", expected.action)
            put("before_revision", expected.beforeRevision)
            put("before_payload", expected.beforePayload)
            put("after_payload", expected.afterPayload)
            put("turn_claim", expected.turnClaim)
        })
    }

    internal fun pendingGameAction(): ExpectedCommit? = readPendingAction(readableDatabase)

    private fun readPendingAction(db: SQLiteDatabase): ExpectedCommit? = db.rawQuery(
        "SELECT session_id,event_id,action,before_revision,before_payload,after_payload,turn_claim FROM pending_game_action WHERE slot=1",
        null,
    ).use { row ->
        if (!row.moveToFirst()) null else ExpectedCommit(row.getString(0), row.getString(1), row.getString(2),
            row.getLong(3), row.getString(4), row.getString(5), row.getString(6))
    }

    internal fun settlePendingAction(): CommitStatus? {
        val pending = pendingGameAction() ?: return null
        val status = resolveCommit(pending)
        if (status == CommitStatus.COMMITTED || status == CommitStatus.ABSENT) {
            check(writableDatabase.delete("pending_game_action", "slot=1 AND event_id=?", arrayOf(pending.eventId)) == 1)
        }
        return status
    }

    internal fun commitStagedAction(expected: ExpectedCommit, game: DartsGame): CommitVersion? =
        commitInternal(expected.sessionId, expected.eventId, expected.action, game, null,
            expectedRevision = expected.beforeRevision, turnClaim = expected.turnClaim, expectedPending = expected)

    internal fun resolveCommit(expected: ExpectedCommit): CommitStatus {
        return try {
            SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    """SELECT s.revision,s.payload,e.id,e.session_id,e.action,e.payload,
                        r.before_revision,r.after_revision,r.before_payload,r.turn_claim,r.evidence_sha256
                        FROM (SELECT ? AS event_id) requested
                        LEFT JOIN sessions s ON s.id=?
                        LEFT JOIN events e ON e.id=requested.event_id
                        LEFT JOIN commit_receipts r ON r.event_id=e.id""",
                    arrayOf(expected.eventId, expected.sessionId),
                ).use { row ->
                    check(row.moveToFirst())
                    when {
                        row.isNull(0) -> CommitStatus.CONFLICT
                        row.isNull(2) -> if (row.getLong(0) == expected.beforeRevision &&
                            row.getString(1) == expected.beforePayload) CommitStatus.ABSENT else CommitStatus.CONFLICT
                        row.isNull(6) -> CommitStatus.CONFLICT
                        row.getString(3) == expected.sessionId && row.getString(4) == expected.action &&
                            row.getString(5) == expected.afterPayload && row.getLong(6) == expected.beforeRevision &&
                            row.getLong(7) == Math.addExact(expected.beforeRevision, 1L) &&
                            row.getString(8) == expected.beforePayload && row.getString(9) == expected.turnClaim &&
                            row.isNull(10) && row.getLong(0) == row.getLong(7) &&
                            row.getString(1) == expected.afterPayload -> CommitStatus.COMMITTED
                        else -> CommitStatus.CONFLICT
                    }
                }
            }
        } catch (_: Exception) {
            CommitStatus.UNKNOWN
        }
    }

    internal fun createSession(id: String, eventId: String, game: DartsGame, draft: SetupDraft): CommitVersion =
        checkNotNull(commitInternal(id, eventId, "SESSION_CREATED", game, draft, requireNew = true))

    fun commitAtRevision(sessionId: String, eventId: String, action: String, game: DartsGame,
                         expectedRevision: Long, evidenceSha256: String? = null, turnClaim: String? = null): CommitVersion? {
        require(expectedRevision >= 0)
        require(evidenceSha256 == null || evidenceSha256.matches(Regex("[a-f0-9]{64}")))
        require(turnClaim == null || turnClaim.isNotBlank())
        return commitInternal(sessionId, eventId, action, game, null, expectedRevision = expectedRevision,
            evidenceSha256 = evidenceSha256, turnClaim = turnClaim)
    }

    private data class StoredSession(val modified: Long, val revision: Long, val payload: String)
    private fun commitInternal(sessionId:String,eventId:String,action:String,game:DartsGame,
                               setupAfterCommit:SetupDraft?,expectedModified:Long? = null,
                               expectedRevision:Long? = null, evidenceSha256:String? = null,
                               turnClaim:String? = null, requireNew:Boolean = false,
                               expectedPending:ExpectedCommit? = null):CommitVersion? {
        require(sessionId.isNotBlank()&&eventId.isNotBlank())
        val payload=GameCodec.encode(game)
        val setupPayload=setupAfterCommit?.let(SetupDraftCodec::encode)
        val db=writableDatabase
        db.beginTransaction()
        try {
            val old=db.rawQuery("SELECT 1 FROM events WHERE id=?",arrayOf(eventId)).use{it.moveToFirst()}
            if (old) return null
            val current = db.rawQuery("SELECT modified,revision,payload FROM sessions WHERE id=?",arrayOf(sessionId)).use { c ->
                if (c.moveToFirst()) StoredSession(c.getLong(0), c.getLong(1), c.getString(2)) else null
            }
            if (requireNew && current != null) return null
            if (expectedModified != null && current?.modified != expectedModified) return null
            if (expectedRevision != null && current?.revision != expectedRevision) return null
            if (expectedPending != null && (readPendingAction(db) != expectedPending ||
                current?.payload != expectedPending.beforePayload || payload != expectedPending.afterPayload)) return null
            val beforeRevision = current?.revision ?: 0L
            val revision = Math.addExact(beforeRevision, 1L)
            val now=System.currentTimeMillis()
            // Keep successful commits strictly ordered even if the wall clock is corrected.
            val previousModified=db.rawQuery("SELECT MAX(modified) FROM sessions",null).use { c->
                check(c.moveToFirst())
                if(c.isNull(0)) null else c.getLong(0)
            }
            val modified=nextSessionModified(now,previousModified)
            db.insertOrThrow("events",null,ContentValues().apply{
                put("id",eventId);put("session_id",sessionId);put("action",action)
                put("payload",payload);put("created",now)
            })
            db.insertOrThrow("commit_receipts", null, ContentValues().apply {
                put("event_id", eventId)
                put("before_revision", beforeRevision)
                put("after_revision", revision)
                put("before_payload", current?.payload ?: "")
                put("evidence_sha256", evidenceSha256)
                put("turn_claim", turnClaim)
            })
            val row=db.insertWithOnConflict("sessions",null,ContentValues().apply {
                put("id",sessionId);put("payload",payload);put("modified",modified);put("revision",revision)
            },SQLiteDatabase.CONFLICT_REPLACE)
            check(row != -1L) {"Spielstand nicht speicherbar"}
            if(setupPayload!=null)writeSetupDraft(db,setupPayload)
            db.setTransactionSuccessful()
            return CommitVersion(modified, revision)
        } finally {db.endTransaction()}
    }
    fun eventCount(sessionId:String):Long = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM events WHERE session_id=?",arrayOf(sessionId)).use{c->c.moveToFirst();c.getLong(0)}
}
