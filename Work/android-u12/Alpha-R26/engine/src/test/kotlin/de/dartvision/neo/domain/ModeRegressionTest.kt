package de.dartvision.neo.domain

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.*

/** Fixed examples for every retained mode; JVM evidence, not a camera or manufacturer certification. */
@RunWith(Parameterized::class)
class ModeRegressionTest(private val mode: GameMode) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun modes(): List<Array<GameMode>> = GameMode.entries.map { arrayOf(it) }
    }

    @Test fun scoringVisitSwitchAndUndo() {
        val game = DartsGame(GameSettings(mode, listOf("Anna", "Ben"), outRule = OutRule.STRAIGHT))
        val before = game.snapshot()
        val hits = when (mode.kind) {
            Kind.X01, Kind.COUNT_UP -> listOf(Hit.triple(20), Hit.single(5), Hit.MISS)
            Kind.CRICKET, Kind.CUT_THROAT, Kind.CRICKET_NO_SCORE -> listOf(Hit.triple(20), Hit.single(20), Hit.MISS)
            Kind.SHANGHAI, Kind.BASEBALL -> listOf(Hit.single(1), Hit.double(1), Hit.MISS)
            Kind.HALF_IT -> listOf(Hit.single(20), Hit.double(20), Hit.MISS)
            Kind.BULL_CHALLENGE -> listOf(Hit.single(20), Hit.BULL, Hit.BULLSEYE)
            Kind.AROUND_CLOCK -> when (mode) {
                GameMode.AROUND_DOUBLES -> listOf(Hit.single(1), Hit.double(1), Hit.double(2))
                GameMode.AROUND_TRIPLES -> listOf(Hit.double(1), Hit.triple(1), Hit.triple(2))
                else -> listOf(Hit.single(1), Hit.double(2), Hit.triple(3))
            }
        }
        hits.forEach(game::throwDart)
        val expectedScore = when (mode.kind) {
            Kind.X01 -> mode.start - 65
            Kind.COUNT_UP -> 65
            Kind.CRICKET -> 20
            Kind.SHANGHAI, Kind.BASEBALL -> 3
            Kind.HALF_IT -> 60
            Kind.BULL_CHALLENGE -> 75
            else -> 0
        }
        assertEquals(expectedScore, game.current.score)
        assertEquals(if (mode == GameMode.CUT_THROAT) 20 else mode.start, game.players[1].score)
        if (mode.kind in setOf(Kind.CRICKET, Kind.CUT_THROAT, Kind.CRICKET_NO_SCORE)) {
            assertEquals(3, game.current.marks[20])
        }
        if (mode.kind == Kind.AROUND_CLOCK) {
            assertEquals(if (mode == GameMode.AROUND_CLOCK) 4 else 3, game.current.nextTarget)
        }
        assertTrue(game.waiting)
        assertEquals(3, game.darts)
        assertEquals(hits, game.lastThrows)
        val completedVisit = game.snapshot()
        game.nextPlayer()
        assertEquals(1, game.active)
        assertEquals(1, game.turnsCompleted)
        assertEquals(0, game.darts)
        assertFalse(game.waiting)
        assertTrue(game.undo())
        assertEquals(completedVisit, game.snapshot())
        repeat(3) { assertTrue(game.undo()) }
        assertEquals(before, game.snapshot())
        assertFalse(game.undo())
    }
}
