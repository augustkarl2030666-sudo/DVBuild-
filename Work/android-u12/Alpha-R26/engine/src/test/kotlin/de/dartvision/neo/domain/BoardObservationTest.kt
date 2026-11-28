package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class BoardObservationTest {
    private fun outline()=MutableList(72){i->FramePoint(160+80*cos(i*2*PI/72),120+80*sin(i*2*PI/72))}
    private fun frame()=FramePacket("synthetic",1,1,1,FrameGeometry(320,240,FrameCrop(0,0,320,240),90),null)
    @Test fun candidateDoesNotGrantOrientationProfileOrScore(){
        val c=BoardCandidate(outline(),.9,.8)
        assertFalse(c.orientationKnown);assertEquals("UNKNOWN",c.profileId);assertFalse(c.scoringReady)
    }
    @Test fun inputListsAreCopied(){
        val points=outline();val c=BoardCandidate(points,.9,.8);points.clear();assertEquals(72,c.outline.size)
        val input=mutableListOf(c);val observation=BoardObservation(frame(),BoardCandidateState.CANDIDATE,input);input.clear();assertSame(c,observation.candidate)
    }
    @Test fun nonfiniteAndInvalidSupportAreRejected(){
        assertFailsWith<IllegalArgumentException>{BoardCandidate(outline().also{it[0]=FramePoint(Double.NaN,0.0)},.9,.9)}
        assertFailsWith<IllegalArgumentException>{BoardCandidate(outline(),Double.NaN,.9)}
        assertFailsWith<IllegalArgumentException>{BoardCandidate(outline(),.9,1.01)}
        assertFailsWith<IllegalArgumentException>{BoardCandidate(emptyList(),.9,.9)}
    }
    @Test fun stateAndFrameCropMustMatchCandidates(){
        val c=BoardCandidate(outline(),.9,.9)
        assertFailsWith<IllegalArgumentException>{BoardObservation(frame(),BoardCandidateState.NO_SUPPORTED_RINGS,listOf(c))}
        assertFailsWith<IllegalArgumentException>{BoardObservation(frame(),BoardCandidateState.CANDIDATE,emptyList())}
        val outside=BoardCandidate(outline().map{FramePoint(it.x+400,it.y)},.9,.9)
        assertFailsWith<IllegalArgumentException>{BoardObservation(frame(),BoardCandidateState.CANDIDATE,listOf(outside))}
    }
    @Test fun ambiguousObservationHasNoSelectedCandidate(){
        val c=BoardCandidate(outline(),.9,.9)
        val observation=BoardObservation(frame(),BoardCandidateState.AMBIGUOUS,listOf(c,c))
        assertNull(observation.candidate);assertEquals(2,observation.candidates.size)
    }
    @Test fun publishedObservationCannotChangeValidatedCandidateOrOutline(){
        val c=BoardCandidate(outline(),.9,.8)
        val observation=BoardObservation(frame(),BoardCandidateState.CANDIDATE,listOf(c))
        val expected=c.outline.toList()
        runCatching { (c.outline as MutableList<FramePoint>)[0]=FramePoint(-100.0,-100.0) }
        runCatching { (observation.candidates as MutableList<BoardCandidate>)[0]=BoardCandidate(outline().map{FramePoint(it.x+400,it.y)},.9,.9) }
        assertSame(c,observation.candidate)
        assertEquals(expected,c.outline)
        assertSame(c,observation.candidates.single())
    }
}
