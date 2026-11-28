package de.dartvision.neo.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AllModesRulesMatrixTest {
    private data class Opening(
        val darts: List<Hit>,
        val score: Int = 0,
        val otherScore: Int = 0,
        val startingScore: Int = 0,
        val marks: Map<Int, Int> = emptyMap(),
        val nextTarget: Int = 1,
        val immediateWinner: Boolean = false,
    )

    private fun x01(startingScore: Int) = Opening(
        listOf(Hit.double(20), Hit.triple(20), Hit.MISS),
        score = startingScore - 100,
        otherScore = startingScore,
        startingScore = startingScore,
    )

    private fun opening(mode: GameMode, playerCount: Int): Opening {
        val cricketDarts = listOf(Hit.triple(20), Hit.single(20), Hit.MISS)
        return when (mode) {
            GameMode.X301 -> x01(301)
            GameMode.X501 -> x01(501)
            GameMode.X701 -> x01(701)
            GameMode.X901 -> x01(901)
            GameMode.X1101 -> x01(1101)
            GameMode.X1501 -> x01(1501)
            GameMode.CRICKET -> Opening(cricketDarts, score = if (playerCount > 1) 20 else 0, marks = mapOf(20 to 3))
            GameMode.CUT_THROAT -> Opening(cricketDarts, otherScore = 20, marks = mapOf(20 to 3))
            GameMode.CRICKET_NO_SCORE -> Opening(cricketDarts, marks = mapOf(20 to 3))
            GameMode.SHANGHAI -> Opening(
                listOf(Hit.single(1), Hit.double(1), Hit.triple(1)),
                score = 6,
                immediateWinner = true,
            )
            GameMode.HALF_IT -> Opening(cricketDarts, score = 80)
            GameMode.COUNT_UP -> Opening(listOf(Hit.triple(20), Hit.BULLSEYE, Hit.MISS), score = 110)
            GameMode.AROUND_CLOCK -> Opening(listOf(Hit.single(1), Hit.double(2), Hit.triple(3)), nextTarget = 4)
            GameMode.BASEBALL -> Opening(listOf(Hit.double(1), Hit.triple(1), Hit.BULL), score = 5)
            GameMode.BULL_CHALLENGE -> Opening(listOf(Hit.BULL, Hit.BULLSEYE, Hit.triple(20)), score = 75)
            GameMode.AROUND_DOUBLES -> Opening(listOf(Hit.single(1), Hit.double(1), Hit.double(2)), nextTarget = 3)
            GameMode.AROUND_TRIPLES -> Opening(listOf(Hit.double(1), Hit.triple(1), Hit.triple(2)), nextTarget = 3)
        }
    }

    @Test fun eachModeScoresAndReversesAnOpeningForOneThroughEightPlayers() {
        assertEquals(17, GameMode.entries.size)
        for (mode in GameMode.entries) {
            for (count in 1..8) {
                val label = "$mode/$count"
                val expected = opening(mode, count)
                val game = DartsGame(GameSettings(mode, List(count) { "Spieler ${it + 1}" }))
                assertTrue(game.players.all { it.score == expected.startingScore }, label)

                val before = expected.darts.map { dart ->
                    val previous = game.snapshot()
                    game.throwDart(dart)
                    previous
                }

                assertEquals(3, game.darts, label)
                assertEquals(expected.darts, game.lastThrows, label)
                assertEquals(expected.score, game.players.first().score, label)
                assertEquals(expected.marks, game.players.first().marks, label)
                assertEquals(expected.nextTarget, game.players.first().nextTarget, label)
                assertTrue(game.players.drop(1).all { it.score == expected.otherScore && it.marks.isEmpty() }, label)

                if (expected.immediateWinner) {
                    assertEquals(0, game.winner, label)
                    assertFalse(game.waiting, label)
                } else {
                    assertNull(game.winner, label)
                    assertTrue(game.waiting, label)
                    val openingEnd = game.snapshot()
                    game.nextPlayer()
                    assertEquals(if (count == 1) 0 else 1, game.active, label)
                    assertEquals(1, game.turnsCompleted, label)
                    assertEquals(0, game.darts, label)
                    assertTrue(game.undo(), label)
                    assertEquals(openingEnd, game.snapshot(), label)
                }

                for (snapshot in before.asReversed()) {
                    assertTrue(game.undo(), label)
                    assertEquals(snapshot, game.snapshot(), label)
                }
                assertFalse(game.undo(), label)
            }
        }
    }

    @Test fun ranked501DoubleOutAcceptsBullAndBustRestoresTheVisitScore() {
        val finish = DartsGame(GameSettings(GameMode.X501, listOf("Ada"), outRule = OutRule.DOUBLE))
        for (visit in listOf(
            listOf(Hit.triple(20), Hit.triple(20), Hit.triple(20)),
            listOf(Hit.triple(20), Hit.triple(20), Hit.triple(20)),
            listOf(Hit.triple(20), Hit.triple(9), Hit.double(2)),
        )) {
            visit.forEach { finish.throwDart(it) }
            finish.nextPlayer()
        }
        assertEquals(50, finish.current.score)
        finish.throwDart(Hit.BULLSEYE)
        assertEquals(0, finish.winner)
        assertTrue(finish.undo())
        assertEquals(50, finish.current.score)
        assertNull(finish.winner)

        val bust = DartsGame(GameSettings(GameMode.X501, listOf("Ada"), outRule = OutRule.DOUBLE))
        repeat(2) {
            repeat(3) { bust.throwDart(Hit.triple(20)) }
            bust.nextPlayer()
        }
        assertEquals(141, bust.current.score)
        bust.throwDart(Hit.triple(20))
        bust.throwDart(Hit.triple(10))
        assertEquals(51, bust.current.score)
        bust.throwDart(Hit.BULLSEYE)
        assertEquals(141, bust.current.score)
        assertTrue(bust.waiting)
    }

    @Test fun configuredDoubleInAndTheThreeCheckoutRulesRemainDistinct() {
        val doubleIn = DartsGame(GameSettings(GameMode.X301, listOf("Ada"), doubleIn = true))
        doubleIn.throwDart(Hit.triple(20))
        assertEquals(301, doubleIn.current.score)
        assertFalse(doubleIn.current.opened)
        doubleIn.throwDart(Hit.double(20))
        assertEquals(261, doubleIn.current.score)
        assertTrue(doubleIn.current.opened)

        for (rule in OutRule.entries) {
            val game = DartsGame(GameSettings(GameMode.X301, listOf("Ada"), outRule = rule))
            repeat(3) { game.throwDart(Hit.triple(20)) }
            game.nextPlayer()
            game.throwDart(Hit.triple(20))
            game.throwDart(Hit.single(1))
            assertEquals(60, game.current.score, rule.name)
            game.throwDart(Hit.triple(20))
            if (rule == OutRule.DOUBLE) {
                assertEquals(121, game.current.score, rule.name)
                assertNull(game.winner, rule.name)
                assertTrue(game.waiting, rule.name)
            } else {
                assertEquals(0, game.current.score, rule.name)
                assertEquals(0, game.winner, rule.name)
            }
        }
    }
}
