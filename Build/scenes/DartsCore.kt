// RULES ENGINE PORT FROM USER-OWNED DARTVISION 0.8; source isolated, no old app modifications.
package de.dartvision.neo.domain

import kotlin.math.max
import java.util.ArrayDeque

/** Reine Kotlin-Spielregeln; unabhängig von Android und Kamera. */
enum class Ring { MISS, SINGLE, DOUBLE, TRIPLE, OUTER_BULL, INNER_BULL }

data class Hit(val number: Int, val ring: Ring) {
    init {
        require(when (ring) {
            Ring.MISS -> number == 0
            Ring.OUTER_BULL, Ring.INNER_BULL -> number == 25
            Ring.SINGLE, Ring.DOUBLE, Ring.TRIPLE -> number in 1..20
        })
    }
    val points: Int get() = when (ring) {
        Ring.MISS -> 0
        Ring.OUTER_BULL -> 25
        Ring.INNER_BULL -> 50
        Ring.SINGLE -> number
        Ring.DOUBLE -> number * 2
        Ring.TRIPLE -> number * 3
    }
    val marks: Int get() = when (ring) {
        Ring.MISS -> 0
        Ring.SINGLE, Ring.OUTER_BULL -> 1
        Ring.DOUBLE, Ring.INNER_BULL -> 2
        Ring.TRIPLE -> 3
    }
    val isDouble: Boolean get() = ring == Ring.DOUBLE || ring == Ring.INNER_BULL
    val isMaster: Boolean get() = isDouble || ring == Ring.TRIPLE
    val cricketNumber: Int get() = if (ring == Ring.OUTER_BULL || ring == Ring.INNER_BULL) 25 else number
    fun announce(): String = when (ring) {
        Ring.MISS -> "Fehlwurf"
        Ring.OUTER_BULL -> "Bull 25"
        Ring.INNER_BULL -> "Bullseye 50"
        Ring.SINGLE -> "Einfach $number"
        Ring.DOUBLE -> "Doppel $number"
        Ring.TRIPLE -> "Triple $number"
    }
    companion object {
        val MISS = Hit(0, Ring.MISS)
        fun single(n: Int) = Hit(n, Ring.SINGLE)
        fun double(n: Int) = Hit(n, Ring.DOUBLE)
        fun triple(n: Int) = Hit(n, Ring.TRIPLE)
        val BULL = Hit(25, Ring.OUTER_BULL)
        val BULLSEYE = Hit(25, Ring.INNER_BULL)
    }
}

enum class Kind { X01, CRICKET, CUT_THROAT, CRICKET_NO_SCORE, SHANGHAI, HALF_IT, COUNT_UP, AROUND_CLOCK, BASEBALL, BULL_CHALLENGE }
enum class OutRule { STRAIGHT, DOUBLE, MASTER }

enum class GameMode(val label: String, val kind: Kind, val start: Int = 0) {
    X301("301", Kind.X01, 301), X501("501", Kind.X01, 501),
    X701("701", Kind.X01, 701), X901("901", Kind.X01, 901),
    X1101("1101", Kind.X01, 1101), X1501("1501", Kind.X01, 1501),
    CRICKET("Cricket", Kind.CRICKET),
    CUT_THROAT("Cut-Throat Cricket", Kind.CUT_THROAT),
    SHANGHAI("Shanghai 1–7", Kind.SHANGHAI),
    HALF_IT("Half-It 20–15/Bull", Kind.HALF_IT),
    COUNT_UP("Count-Up · 8 Runden", Kind.COUNT_UP),
    AROUND_CLOCK("Around the Clock", Kind.AROUND_CLOCK),
    CRICKET_NO_SCORE("Cricket ohne Punkte", Kind.CRICKET_NO_SCORE),
    BASEBALL("Baseball · 9 Innings", Kind.BASEBALL),
    BULL_CHALLENGE("Bull Challenge · 8 Runden", Kind.BULL_CHALLENGE),
    AROUND_DOUBLES("Around the Clock · Doppel", Kind.AROUND_CLOCK),
    AROUND_TRIPLES("Around the Clock · Triple", Kind.AROUND_CLOCK)
}

data class GameSettings(
    val mode: GameMode = GameMode.X501,
    val names: List<String> = listOf("Spieler 1", "Spieler 2"),
    val doubleIn: Boolean = false,
    val outRule: OutRule = OutRule.DOUBLE
) {
    init { require(names.size in 1..8); require(names.all { it.isNotBlank() }) }
}

data class Player(
    val name: String,
    val score: Int,
    val opened: Boolean,
    val marks: Map<Int, Int> = emptyMap(),
    val nextTarget: Int = 1
)

data class GameSnapshot(
    val players: List<Player>,
    val active: Int,
    val darts: Int,
    val turnsCompleted: Int,
    val turnStartScore: Int,
    val turnStartOpened: Boolean,
    val scoreThisTurn: Int,
    val shanghaiRings: Set<Ring>,
    val waiting: Boolean,
    val winner: Int?,
    val drawn: Boolean,
    val message: String,
    val lastThrows: List<Hit>
)

class DartsGame(val settings: GameSettings) {
    var players: List<Player> = settings.names.map { Player(it, settings.mode.start, !settings.doubleIn) }
        private set
    var active: Int = 0; private set
    var darts: Int = 0; private set
    var turnsCompleted: Int = 0; private set
    var waiting: Boolean = false; private set
    var winner: Int? = null; private set
    var drawn: Boolean = false; private set
    var message: String = "Spiel bereit"; private set
    var lastThrows: List<Hit> = emptyList(); private set
    private var turnStartScore: Int = players[0].score
    private var turnStartOpened: Boolean = players[0].opened
    private var scoreThisTurn: Int = 0
    private var shanghaiRings: Set<Ring> = emptySet()
    private val undoHistory = ArrayDeque<GameSnapshot>()
    val finished: Boolean get() = winner != null || drawn
    val currentRound: Int get() = turnsCompleted / players.size + 1
    val current: Player get() = players[active]
    val canUndo: Boolean get() = undoHistory.isNotEmpty()
    // Kotlin read-only collection interfaces do not guarantee immutable backing data.
    private fun copyUndoSnapshot(s: GameSnapshot): GameSnapshot = s.copy(
        players = s.players.map { it.copy(marks = it.marks.toMap()) },
        shanghaiRings = s.shanghaiRings.toSet(), lastThrows = s.lastThrows.toList())

    fun persistedUndoHistory(): List<GameSnapshot> = undoHistory.map(::copyUndoSnapshot)

    fun restoreUndoHistory(history: List<GameSnapshot>) {
        require(history.size <= 100)
        val detached = history.map(::copyUndoSnapshot)
        detached.forEach(::validateSnapshot)
        undoHistory.clear()
        detached.forEach(undoHistory::addLast)
    }

    private val cricketTargets = listOf(15, 16, 17, 18, 19, 20, 25)
    private val halfItTargets = listOf(20, 19, 18, 17, 16, 15, 25)

    fun snapshot(): GameSnapshot = GameSnapshot(players.map { it.copy(marks = it.marks.toMap()) }, active, darts,
        turnsCompleted, turnStartScore, turnStartOpened, scoreThisTurn, shanghaiRings.toSet(),
        waiting, winner, drawn, message, lastThrows.toList())

    private fun validateSnapshot(s: GameSnapshot) {
        require(s.players.size == settings.names.size)
        require(s.players.map { it.name } == settings.names)
        require(s.active in s.players.indices && s.darts in 0..3 && s.turnsCompleted >= 0)
        require(s.lastThrows.size == s.darts && s.scoreThisTurn >= 0 && s.turnStartScore >= 0)
        require(s.winner == null || s.winner in s.players.indices)
        require(!s.drawn || s.winner == null)
        require(s.players.all { p ->
            p.score >= 0 && p.nextTarget in 1..21 &&
                p.marks.all { (k,v) -> k in listOf(15,16,17,18,19,20,25) && v in 0..3 }
        })
        require(s.shanghaiRings.all { it in setOf(Ring.SINGLE, Ring.DOUBLE, Ring.TRIPLE) })
    }

    fun restore(s: GameSnapshot, clearUndo: Boolean = true) {
        validateSnapshot(s)
        players = s.players.map { it.copy(marks = it.marks.toMap()) }
        active = s.active; darts = s.darts; turnsCompleted = s.turnsCompleted
        turnStartScore = s.turnStartScore; turnStartOpened = s.turnStartOpened
        scoreThisTurn = s.scoreThisTurn; shanghaiRings = s.shanghaiRings.toSet()
        waiting = s.waiting; winner = s.winner; drawn = s.drawn; message = s.message; lastThrows = s.lastThrows.toList()
        if (clearUndo) undoHistory.clear()
    }

    private fun checkpoint() { undoHistory.addLast(snapshot()); if (undoHistory.size > 100) undoHistory.removeFirst() }
    fun undo(): Boolean {
        if (undoHistory.isEmpty()) return false
        restore(undoHistory.removeLast(), clearUndo = false)
        return true
    }

    private fun updatePlayer(index: Int, changed: Player) { players = players.toMutableList().also { it[index] = changed } }
    private fun endGame(playerIndex: Int) { winner = playerIndex; waiting = false; message = "${players[playerIndex].name} gewinnt!" }

    fun throwDart(hit: Hit): String {
        check(!finished) { "Spiel bereits beendet" }
        check(!waiting) { "Erst Spielerwechsel bestätigen" }
        checkpoint()
        val player = current
        var suffix = ""
        when (settings.mode.kind) {
            Kind.X01 -> {
                if (!player.opened && !hit.isDouble) {
                    suffix = " · Double-In fehlt"
                } else {
                    val remaining = player.score - hit.points
                    val finishing = when (settings.outRule) {
                        OutRule.STRAIGHT -> true
                        OutRule.DOUBLE -> hit.isDouble
                        OutRule.MASTER -> hit.isMaster
                    }
                    val bust = remaining < 0 || remaining == 0 && !finishing ||
                        remaining == 1 && settings.outRule != OutRule.STRAIGHT
                    if (bust) {
                        updatePlayer(active, player.copy(score = turnStartScore, opened = turnStartOpened))
                        suffix = " · BUST! Aufnahme zurückgesetzt"
                        waiting = true
                    } else {
                        updatePlayer(active, player.copy(score = remaining, opened = true))
                        if (remaining == 0) endGame(active)
                    }
                }
            }
            Kind.CRICKET, Kind.CUT_THROAT, Kind.CRICKET_NO_SCORE -> {
                val target = hit.cricketNumber
                if (target in cricketTargets && hit.marks > 0) {
                    val owned = player.marks[target] ?: 0
                    val overflow = max(0, owned + hit.marks - 3)
                    updatePlayer(active, player.copy(marks = player.marks + (target to (owned + hit.marks).coerceAtMost(3))))
                    if (overflow > 0 && settings.mode.kind != Kind.CRICKET_NO_SCORE) {
                        val reward = overflow * if (target == 25) 25 else target
                        if (settings.mode.kind == Kind.CRICKET) {
                            if (players.indices.any { it != active && (players[it].marks[target] ?: 0) < 3 }) {
                                updatePlayer(active, current.copy(score = current.score + reward))
                            }
                        } else {
                            players.indices.filter { it != active && (players[it].marks[target] ?: 0) < 3 }
                                .forEach { i -> updatePlayer(i, players[i].copy(score = players[i].score + reward)) }
                        }
                    }
                    val closed = cricketTargets.all { (current.marks[it] ?: 0) >= 3 }
                    val isLeading = players.indices.all { i -> i == active ||
                        if (settings.mode.kind == Kind.CRICKET) current.score >= players[i].score
                        else current.score <= players[i].score }
                    if (closed && (settings.mode.kind == Kind.CRICKET_NO_SCORE || isLeading)) endGame(active)
                } else suffix = " · kein Cricket-Ziel"
            }
            Kind.SHANGHAI -> {
                val target = currentRound
                if (hit.number == target && hit.ring in setOf(Ring.SINGLE, Ring.DOUBLE, Ring.TRIPLE)) {
                    updatePlayer(active, player.copy(score = player.score + hit.points))
                    shanghaiRings = shanghaiRings + hit.ring
                    if (shanghaiRings.size == 3) endGame(active)
                } else suffix = " · Ziel $target"
            }
            Kind.HALF_IT -> {
                val target = halfItTargets.getOrNull(currentRound - 1) ?: 25
                if (target == hit.cricketNumber && hit.points > 0) {
                    updatePlayer(active, player.copy(score = player.score + hit.points)); scoreThisTurn += hit.points
                } else suffix = " · Ziel ${if (target == 25) "Bull" else target}"
            }
            Kind.COUNT_UP -> updatePlayer(active, player.copy(score = player.score + hit.points))
            Kind.BASEBALL -> {
                val target = currentRound
                if (hit.number == target && hit.ring in setOf(Ring.SINGLE, Ring.DOUBLE, Ring.TRIPLE)) {
                    updatePlayer(active, player.copy(score = player.score + hit.marks))
                } else suffix = " · Inning $target"
            }
            Kind.BULL_CHALLENGE -> {
                if (hit.cricketNumber == 25) updatePlayer(active, player.copy(score = player.score + hit.points))
                else suffix = " · nur Bull zählt"
            }
            Kind.AROUND_CLOCK -> {
                val target = player.nextTarget
                if ((target == 21 && hit.cricketNumber == 25) ||
                    (target in 1..20 && hit.number == target && when (settings.mode) {
                        GameMode.AROUND_DOUBLES -> hit.ring == Ring.DOUBLE
                        GameMode.AROUND_TRIPLES -> hit.ring == Ring.TRIPLE
                        else -> hit.ring in setOf(Ring.SINGLE, Ring.DOUBLE, Ring.TRIPLE)
                    })) {
                    if (target == 21) endGame(active) else updatePlayer(active, player.copy(nextTarget = target + 1))
                } else suffix = " · Ziel ${if (target == 21) "Bull" else target}"
            }
        }
        darts += 1
        lastThrows = lastThrows + hit
        if (!finished && darts >= 3) waiting = true
        if (!finished) message = "${current.name}: ${hit.announce()}$suffix"
        return message
    }

    /** Gezielter Spielerwechsel: kein automatisches Zuschreiben nach drei Darts. */
    fun nextPlayer(): String {
        check(!finished) { "Spiel bereits beendet" }
        check(waiting || darts > 0) { "Noch kein Wurf" }
        checkpoint()
        if (settings.mode.kind == Kind.HALF_IT && scoreThisTurn == 0) {
            updatePlayer(active, current.copy(score = current.score / 2))
        }
        turnsCompleted += 1
        val maxRounds: Int? = when (settings.mode.kind) {
            Kind.SHANGHAI, Kind.HALF_IT -> 7
            Kind.COUNT_UP, Kind.BULL_CHALLENGE -> 8
            Kind.BASEBALL -> 9
            else -> null
        }
        if (maxRounds != null && turnsCompleted >= players.size * maxRounds) {
            val maxScore = settings.mode.kind != Kind.CUT_THROAT
            val winnerValue = if (maxScore) players.maxOf { it.score } else players.minOf { it.score }
            val leaders = players.indices.filter { players[it].score == winnerValue }
            if (leaders.size == 1) endGame(leaders.first())
            else { waiting = false; drawn = true; message = "Unentschieden: ${leaders.joinToString { players[it].name }}" }
            return message
        }
        active = (active + 1) % players.size
        darts = 0; waiting = false; lastThrows = emptyList()
        turnStartScore = current.score; turnStartOpened = current.opened
        scoreThisTurn = 0; shanghaiRings = emptySet()
        message = "${current.name}, du bist dran"
        return message
    }
}
