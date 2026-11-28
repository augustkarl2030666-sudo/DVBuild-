package de.dartvision.neo.domain

import kotlin.test.*

class UndoSnapshotIsolationTest {
    private fun game() = DartsGame(GameSettings(GameMode.CRICKET, listOf("A", "B")))

    @Test fun importedNestedCollectionsCannotChangeHistory() {
        val g = game()
        val marks = mutableMapOf(20 to 1, 19 to 2)
        val players = g.players.toMutableList().apply { this[0] = this[0].copy(marks = marks) }
        val hits = mutableListOf(Hit.single(20), Hit.double(19))
        val rings = mutableSetOf(Ring.SINGLE, Ring.DOUBLE)
        val incoming = g.snapshot().copy(players=players, darts=2, lastThrows=hits, shanghaiRings=rings)
        val expected = incoming.copy(players=players.map { it.copy(marks=it.marks.toMap()) },
            lastThrows=hits.toList(), shanghaiRings=rings.toSet())
        g.restoreUndoHistory(listOf(incoming))
        marks[20] = 3; players[1] = players[1].copy(score=99)
        hits[0] = Hit.MISS; rings.clear()
        assertEquals(listOf(expected), g.persistedUndoHistory())
        assertTrue(g.undo()); assertEquals(expected, g.snapshot())
    }

    @Test fun exportedNestedCollectionsCannotChangeHistory() {
        val g=game()
        g.throwDart(Hit.single(20)); g.throwDart(Hit.double(19)); g.throwDart(Hit.MISS)
        val expected=g.persistedUndoHistory().last().let { it.copy(
            players=it.players.map { p -> p.copy(marks=p.marks.toMap()) }, lastThrows=it.lastThrows.toList()) }
        val exported=g.persistedUndoHistory().last()
        (exported.players[0].marks as MutableMap)[20]=3
        (exported.players as MutableList)[1]=exported.players[1].copy(score=99)
        (exported.lastThrows as MutableList)[0]=Hit.MISS
        assertEquals(expected,g.persistedUndoHistory().last())
        assertTrue(g.undo()); assertEquals(expected,g.snapshot())
    }

    @Test fun exportedRingSetCannotChangeHistory() {
        val g=DartsGame(GameSettings(GameMode.SHANGHAI,listOf("A","B")))
        g.throwDart(Hit.single(1));g.throwDart(Hit.double(1));g.throwDart(Hit.MISS)
        val expected=setOf(Ring.SINGLE,Ring.DOUBLE)
        (g.persistedUndoHistory().last().shanghaiRings as MutableSet).clear()
        assertTrue(g.undo());assertEquals(expected,g.snapshot().shanghaiRings)
    }

    @Test fun invalidHistoryDoesNotReplacePreviouslyValidHistory() {
        val g=game();g.throwDart(Hit.single(20))
        val before=g.snapshot();val history=g.persistedUndoHistory()
        assertFailsWith<IllegalArgumentException> { g.restoreUndoHistory(history+before.copy(active=9)) }
        assertEquals(history,g.persistedUndoHistory());assertEquals(before,g.snapshot())
    }

    @Test fun allModesAndPlayerCountsRoundTrip() {
        for(mode in GameMode.entries) for(n in 1..8) {
            val g=DartsGame(GameSettings(mode,(1..n).map { "P$it" }))
            repeat(3) { g.throwDart(Hit.MISS) }
            val history=g.persistedUndoHistory()
            val restored=DartsGame(g.settings);restored.restore(g.snapshot());restored.restoreUndoHistory(history)
            assertEquals(history,restored.persistedUndoHistory(),"$mode/$n")
            for(expected in history.asReversed()) {
                assertTrue(restored.undo());assertEquals(expected,restored.snapshot(),"$mode/$n")
            }
            assertFalse(restored.undo())
        }
    }
}
