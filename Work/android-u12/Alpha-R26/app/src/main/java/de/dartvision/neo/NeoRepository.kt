package de.dartvision.neo

import android.content.Context
import androidx.core.content.ContextCompat
import de.dartvision.neo.domain.*
import java.util.UUID
import java.util.concurrent.Executors

/** Process-wide FIFO: pending edits finish before a newly created Activity reads the draft. */
class NeoRepository private constructor(context: Context) {
    private val store=EventStore(context.applicationContext)
    private val worker=Executors.newSingleThreadExecutor { Thread(it,"neo-persistence") }
    private val main=ContextCompat.getMainExecutor(context.applicationContext)
    data class Loaded(val game: Result<EventStore.VersionedSession?>, val draft: Result<SetupDraft>,
                      val gameWritesBlocked: Boolean, val interruptedActionAbsent: Boolean)
    data class Created(val id: String, val game: DartsGame, val draft: SetupDraft, val revision: Long)

    private fun <T> submit(block: ()->T, callback: (Result<T>)->Unit) {
        worker.execute {
            val result=runCatching(block)
            main.execute { callback(result) }
        }
    }
    fun load(callback: (Result<Loaded>)->Unit) = submit({
        val recovery = runCatching { store.settlePendingAction() }
        Loaded(runCatching { store.lastVersionedSession() },runCatching { store.loadSetupDraft() },
            recovery.isFailure || recovery.getOrNull() in setOf(EventStore.CommitStatus.CONFLICT, EventStore.CommitStatus.UNKNOWN),
            recovery.getOrNull() == EventStore.CommitStatus.ABSENT)
    },callback)
    fun saveDraft(draft: SetupDraft, callback: (Result<SetupDraft>)->Unit) = submit({
        store.saveSetupDraft(draft); draft
    },callback)
    fun createSession(staged: SetupDraft, callback: (Result<Created>)->Unit) = submit({
        check(store.pendingGameAction() == null) { "Vorheriger Spielvorgang ungeklärt" }
        // A failed game commit keeps the chosen mode as a recoverable unfinished draft.
        store.saveSetupDraft(staged)
        val created=DartsGame(staged.gameSettings())
        val id=UUID.randomUUID().toString()
        val completed=staged.completed()
        val committed = store.createSession(id, UUID.randomUUID().toString(), created, completed)
        Created(id,created,completed,committed.revision)
    },callback)

    internal sealed interface GameAction {
        data class Throw(val hit: Hit) : GameAction
        data object Undo : GameAction
        data object NextPlayer : GameAction
    }

    internal data class SavedAction(
        val game: DartsGame, val revision: Long, val previousThrows: List<Hit>, val recovered: Boolean = false,
    )

    internal fun saveAction(id: String, revision: Long, action: GameAction, callback: (Result<SavedAction?>) -> Unit) =
        submit({
            check(store.pendingGameAction() == null) { "Vorheriger Spielvorgang ungeklärt" }
            val current = store.versionedSession(id)
            if (current == null || current.revision != revision) return@submit null
            val game = current.game
            val previousThrows = game.lastThrows.toList()
            val type = when (action) {
                is GameAction.Throw -> {
                    check(!game.waiting && !game.finished)
                    game.throwDart(action.hit)
                    "THROW:${action.hit.ring}:${action.hit.number}"
                }
                GameAction.Undo -> {
                    check(game.undo())
                    "UNDO"
                }
                GameAction.NextPlayer -> {
                    check(game.waiting && !game.finished)
                    game.nextPlayer()
                    "TURN_CHANGED"
                }
            }
            val eventId = UUID.randomUUID().toString()
            val turnClaim = eventId.takeIf { action == GameAction.NextPlayer && !game.finished }
            val expected = EventStore.ExpectedCommit(id, eventId, type, revision, current.payload,
                GameCodec.encode(game), turnClaim)
            store.stageGameAction(expected)
            val write = runCatching { store.commitStagedAction(expected, game) }
            val status = store.settlePendingAction()
            when (status) {
                EventStore.CommitStatus.COMMITTED -> SavedAction(game, Math.addExact(revision, 1L), previousThrows,
                    recovered = write.getOrNull() == null)
                EventStore.CommitStatus.ABSENT -> { write.getOrThrow(); null }
                else -> error("Spielvorgang konnte nicht bestätigt werden")
            }
        }, callback)

    companion object {
        @Volatile private var instance: NeoRepository?=null
        fun get(context: Context): NeoRepository = instance ?: synchronized(this) {
            instance ?: NeoRepository(context.applicationContext).also { instance=it }
        }
    }
}
