package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class BoardImageObservationTest {
    private val geometry=FrameGeometry(320,240,FrameCrop(0,0,320,240),0)
    private fun candidate()=BoardCandidate(List(72){i->FramePoint(160+70*cos(i*2*PI/72),120+70*sin(i*2*PI/72))},.8,.9)
    @Test fun stillImageNeedsOnlyPixelGeometryAndNeverGrantsScoring(){
        val observation=BoardImageObservation(geometry,BoardCandidateState.CANDIDATE,listOf(candidate()))
        assertEquals(geometry,observation.geometry)
        assertFalse(observation.candidate!!.scoringReady)
        assertFalse(observation.candidate!!.orientationKnown)
        assertEquals("UNKNOWN",observation.candidate!!.profileId)
    }
    @Test fun stillImageRetainsStateAndCropValidation(){
        assertFailsWith<IllegalArgumentException>{BoardImageObservation(geometry,BoardCandidateState.NO_SUPPORTED_RINGS,listOf(candidate()))}
        assertFailsWith<IllegalArgumentException>{BoardImageObservation(geometry,BoardCandidateState.CANDIDATE,emptyList())}
        val wrong=FrameGeometry(40,40,FrameCrop(0,0,40,40),0)
        assertFailsWith<IllegalArgumentException>{BoardImageObservation(wrong,BoardCandidateState.CANDIDATE,listOf(candidate()))}
    }
    @Test fun stillImageCopiesCandidatesAndRejectsAmbiguousSelection(){
        val values=mutableListOf(candidate(),candidate())
        val image=BoardImageObservation(geometry,BoardCandidateState.AMBIGUOUS,values)
        values.clear();assertEquals(2,image.candidates.size);assertNull(image.candidate)
    }
    @Test fun actualFrameAdapterKeepsItsOriginalIdentity(){
        val frame=FramePacket("synthetic-contract",12,3,2,geometry,null)
        val observation=BoardObservation(frame,BoardCandidateState.CANDIDATE,listOf(candidate()))
        assertSame(frame,observation.frame)
        assertEquals(geometry,observation.image.geometry)
        assertSame(observation.candidate,observation.image.candidate)
    }
}
