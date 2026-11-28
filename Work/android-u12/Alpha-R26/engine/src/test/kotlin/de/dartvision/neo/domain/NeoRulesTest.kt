package de.dartvision.neo.domain

import kotlin.test.*

class NeoRulesTest {
    @Test fun sectorMapping() {
        assertEquals(Hit.triple(20), BoardScoring.score(BoardPt(0.0,-103.0/170.0)))
        assertEquals(Hit.double(6), BoardScoring.score(BoardPt(166.0/170.0,0.0)))
        assertEquals(Hit.BULLSEYE, BoardScoring.score(BoardPt(0.0,0.0)))
        assertEquals(Hit.MISS, BoardScoring.score(BoardPt(1.1,0.0)))
    }
    @Test fun perspectiveAndBull() {
        val h=Homography.fit(listOf(BoardPt(100.0,20.0),BoardPt(260.0,90.0),BoardPt(110.0,280.0),BoardPt(10.0,170.0)), BoardPt(120.0,145.0))
        // Oblique quadrilateral's midpoint is not necessarily bull center: fail closed.
        assertNull(h)
        val simple=Homography.fit(listOf(BoardPt(100.0,10.0),BoardPt(210.0,100.0),BoardPt(100.0,190.0),BoardPt(10.0,100.0)),BoardPt(100.0,100.0))
        assertNotNull(simple)
        assertEquals(Hit.double(20),simple.score(BoardPt(100.0,10.0)))
    }
    @Test fun lowConfidenceNeverBooks() {
        val safe=ShotSafety()
        assertIs<ShotDecision.Rejected>(safe.decision(TipEvidence("1",Hit.triple(20),0.5,0)))
        assertIs<ShotDecision.Accepted>(safe.decision(TipEvidence("1",Hit.triple(20),1.0,0)))
        safe.markCommitted("1")
        assertIs<ShotDecision.Rejected>(safe.decision(TipEvidence("1",Hit.triple(20),1.0,0)))
        safe.invalidateCalibration()
        assertIs<ShotDecision.Rejected>(safe.decision(TipEvidence("2",Hit.double(20),1.0,0)))
    }
    @Test fun namesOncePerTurn(){
        val t=TurnAnnouncer()
        assertTrue(t.shouldAnnounce("session",0,0))
        assertFalse(t.shouldAnnounce("session",0,0))
        assertTrue(t.shouldAnnounce("session",1,1))
    }
    @Test fun rules501(){
        val g=DartsGame(GameSettings(names=listOf("Kevin","Sascha")))
        g.throwDart(Hit.triple(20))
        assertEquals(441,g.current.score)
        g.throwDart(Hit.MISS)
        assertEquals(2,g.darts)
        assertTrue(g.undo())
        assertEquals(1,g.darts)
    }
}
