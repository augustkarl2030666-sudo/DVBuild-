package de.dartvision.neo.domain

import kotlin.test.*

class RuleEdgesTest {
    private fun x01(score: Int, out: OutRule, doubleIn: Boolean = false): DartsGame =
        DartsGame(GameSettings(GameMode.X301, listOf("Solo"), doubleIn, out)).apply {
            restore(snapshot().let { it.copy(players = listOf(it.players.single().copy(score = score)), turnStartScore = score) })
        }

    @Test fun doubleOutBustRollsBackEntireVisitAndUndoRestoresIt() {
        val game = x01(62, OutRule.DOUBLE)
        game.throwDart(Hit.single(20))
        val beforeBust = game.snapshot()
        game.throwDart(Hit.single(1)) // leaves 41, still valid
        game.throwDart(Hit.double(20)) // leaves one: bust, back to 62
        assertEquals(62, game.current.score)
        assertTrue(game.waiting)
        assertTrue(game.undo())
        assertEquals(41, game.current.score)
        assertTrue(game.undo())
        assertEquals(beforeBust, game.snapshot())
    }

    @Test fun doubleInAndBustRestoreUnopenedState() {
        val game = x01(31, OutRule.DOUBLE, doubleIn = true)
        game.throwDart(Hit.single(20))
        assertEquals(31, game.current.score)
        assertFalse(game.current.opened)
        game.throwDart(Hit.double(10))
        assertEquals(11, game.current.score)
        game.throwDart(Hit.single(20))
        assertEquals(31, game.current.score)
        assertFalse(game.current.opened)
        assertTrue(game.waiting)
    }

    @Test fun checkoutRulesAndBullDouble() {
        listOf(OutRule.STRAIGHT to Hit.single(18), OutRule.DOUBLE to Hit.double(9), OutRule.MASTER to Hit.triple(6)).forEach { (out, hit) ->
            val game = x01(18, out)
            game.throwDart(hit)
            assertEquals(0, game.current.score)
            assertEquals(0, game.winner)
            assertFailsWith<IllegalStateException> { game.throwDart(Hit.MISS) }
            assertTrue(game.undo())
            assertFalse(game.finished)
            assertEquals(18, game.current.score)
        }
        val bull = x01(50, OutRule.DOUBLE)
        bull.throwDart(Hit.BULLSEYE)
        assertTrue(bull.finished)
        val invalid = x01(18, OutRule.DOUBLE)
        invalid.throwDart(Hit.triple(6))
        assertEquals(18, invalid.current.score)
        assertNull(invalid.winner)
        assertTrue(invalid.waiting)
    }

    @Test fun shanghaiWinsOnlyWithAllThreeRingsInSameVisit() {
        val game = DartsGame(GameSettings(GameMode.SHANGHAI, listOf("Solo")))
        listOf(Hit.single(1), Hit.double(1), Hit.triple(1)).forEach(game::throwDart)
        assertTrue(game.finished)
        assertEquals(6, game.current.score)
        assertTrue(game.undo())
        assertFalse(game.finished)
    }

    @Test fun halfItHalvesOnMissedVisitAndUndoRestoresScore() {
        val game = DartsGame(GameSettings(GameMode.HALF_IT, listOf("Solo")))
        listOf(Hit.single(20), Hit.MISS, Hit.MISS).forEach(game::throwDart)
        game.nextPlayer()
        repeat(3) { game.throwDart(Hit.single(20)) } // target is 19 now
        val before = game.snapshot()
        game.nextPlayer()
        assertEquals(10, game.current.score)
        assertEquals(3, game.currentRound)
        assertTrue(game.undo())
        assertEquals(before, game.snapshot())
    }

    @Test fun fixedRoundGamesEndAfterAllPlayersAndSupportUndo() {
        listOf(GameMode.COUNT_UP to 8, GameMode.BULL_CHALLENGE to 8, GameMode.BASEBALL to 9, GameMode.HALF_IT to 7, GameMode.SHANGHAI to 7).forEach { (mode, rounds) ->
            val game = DartsGame(GameSettings(mode, listOf("A", "B")))
            repeat(rounds * 2 - 1) {
                repeat(3) { game.throwDart(Hit.MISS) }
                game.nextPlayer()
                assertFalse(game.finished)
            }
            repeat(3) { game.throwDart(Hit.MISS) }
            val before = game.snapshot()
            game.nextPlayer()
            assertTrue(game.drawn, mode.name)
            assertTrue(game.undo())
            assertEquals(before, game.snapshot())
        }
    }

    @Test fun cricketClosedTargetsCannotAwardPoints() {
        listOf(GameMode.CRICKET, GameMode.CUT_THROAT).forEach { mode ->
            val game = DartsGame(GameSettings(mode, listOf("A", "B")))
            listOf(Hit.triple(20), Hit.MISS, Hit.MISS).forEach(game::throwDart)
            game.nextPlayer()
            listOf(Hit.triple(20), Hit.triple(20), Hit.MISS).forEach(game::throwDart)
            assertEquals(listOf(0, 0), game.players.map { it.score })
        }
    }

    @Test fun invalidInputsAndRestoresLeaveCurrentStateUntouched() {
        assertFailsWith<IllegalArgumentException> { GameSettings(names = emptyList()) }
        assertFailsWith<IllegalArgumentException> { GameSettings(names = List(9) { "P" }) }
        assertFailsWith<IllegalArgumentException> { GameSettings(names = listOf(" ")) }
        val game = DartsGame(GameSettings(names = List(8) { "P$it" }))
        val before = game.snapshot()
        assertFailsWith<IllegalArgumentException> { game.restore(before.copy(active = 8)) }
        assertEquals(before, game.snapshot())
    }
}
