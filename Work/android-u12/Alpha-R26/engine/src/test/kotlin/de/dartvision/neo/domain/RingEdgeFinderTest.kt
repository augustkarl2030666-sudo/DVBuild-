package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class RingEdgeFinderTest {
    private val origin=FramePoint(160.0,120.0)
    private fun projected(t:Double):FramePoint {
        val x=cos(t);val y=sin(t);val d=1+.18*x-.12*y
        return FramePoint(160+(78*x+12*y)/d,120+(8*x+62*y)/d)
    }
    @Test fun projectiveRingHasFreeCenterAndIndependentAngularChecks() {
        val samples=(0 until 72).map { i->RingEdgeSample(projected(i*2*PI/72),i) }
        val fit=EllipseEdgeFitter.fit(320,240,samples,origin)!!
        assertTrue(hypot(fit.ellipse.center.x-origin.x,fit.ellipse.center.y-origin.y)>8,
            "Projected circle center must not be forced to the projected Bull")
        assertEquals(36,fit.fitRayCount);assertEquals(36,fit.checkRayCount)
        assertTrue(fit.checkP95NormalResidualPixels<1e-7)
        for(i in 0 until 720) assertTrue(fit.ellipse.normalResidual(projected(i*2*PI/720))<1e-6)
    }
    @Test fun alternateRayOutliersDoNotMoveTheTrueEllipse() {
        val trueSamples=(0 until 72).map { i->
            val p=projected(i*2*PI/72);val noise=.20*sin(i*13.0)
            RingEdgeSample(FramePoint(p.x+noise,p.y-noise/2),i)
        }
        val outliers=(0 until 72).map { i->
            val t=i*2*PI/72;val r=35+(i*17%65)
            RingEdgeSample(FramePoint(160+r*cos(t),120+r*sin(t)),i)
        }
        val fit=EllipseEdgeFitter.fit(320,240,trueSamples+outliers,origin)!!
        assertTrue(fit.checkP95NormalResidualPixels<.6)
        assertTrue((0 until 360).maxOf{fit.ellipse.normalResidual(projected(it*2*PI/360))}<.5)
    }
    @Test fun trainingOnlyAndAnOpenArcCannotClaimClosedRingSupport() {
        val all=(0 until 72).map{RingEdgeSample(projected(it*2*PI/72),it)}
        assertNull(EllipseEdgeFitter.fit(320,240,all.filter{it.rayIndex%2==0},origin))
        assertNull(EllipseEdgeFitter.fit(320,240,all.take(32),origin))
        val wrongChecks=all.map{if(it.rayIndex%2==0)it else RingEdgeSample(FramePoint(it.point.x+15,it.point.y+12),it.rayIndex)}
        assertNull(EllipseEdgeFitter.fit(320,240,wrongChecks,origin))
    }
    @Test fun degenerateAndNonfiniteInputsAreRejected() {
        val line=(0 until 72).map{RingEdgeSample(FramePoint(20.0+it,80.0),it)}
        assertNull(EllipseEdgeFitter.fit(320,240,line,origin))
        assertFailsWith<IllegalArgumentException>{RingEdgeSample(FramePoint(Double.NaN,1.0),0)}
        assertFailsWith<IllegalArgumentException>{RingEdgeSample(FramePoint(1.0,1.0),72)}
        assertFailsWith<IllegalArgumentException>{RingEdgeFinder.find(320,240,ByteArray(2),emptyList())}
    }
    @Test fun sampledOutlineBoundsAcceptTheMarginAndRejectTheFirstOutsideSample() {
        val touching = ImageEllipse(FramePoint(21.0, 50.0), 20.0, 10.0, 0.0)
        val outside = ImageEllipse(FramePoint(20.99, 50.0), 20.0, 10.0, 0.0)
        assertTrue(touching.samplesInsideImage(100, 100))
        assertFalse(outside.samplesInsideImage(100, 100))

        for (angle in listOf(-.8, -.1, .0, .13, 1.2)) {
            for (x in listOf(10.0, 11.0, 20.5, 28.0, 80.0, 90.0)) {
                val ellipse = ImageEllipse(FramePoint(x, 35.0), 24.0, 13.0, angle)
                val sampled = List(72) { index ->
                    val t = index * 2 * PI / 72
                    val dx = ellipse.axisA * cos(t)
                    val dy = ellipse.axisB * sin(t)
                    FramePoint(x + dx * cos(angle) - dy * sin(angle), 35.0 + dx * sin(angle) + dy * cos(angle))
                }
                assertEquals(sampled, ellipse.outline())
                assertEquals(sampled.all { it.x in 1.0..98.0 && it.y in 1.0..68.0 }, ellipse.samplesInsideImage(100, 70))
            }
        }
    }
    private fun outline()=List(72){val t=it*2*PI/72;FramePoint(160+82*cos(t),120+75*sin(t))}
    @Test fun actualPixelsSupportShiftedEllipseRatherThanTheCoarseProposal() {
        val pixels=ByteArray(320*240){i->
            val dx=(i%320-152.0)/78;val dy=(i/320-127.0)/62
            if(hypot(dx,dy)<1)210.toByte() else 25.toByte()
        }
        val diagnostic=mutableListOf<String>()
        val result=RingEdgeFinder.find(320,240,pixels,outline()){diagnostic.add(it)}
        assertTrue(result.isNotEmpty(),"Need measured pixel edges with a free center: $diagnostic")
        val fit=result.minBy{hypot(it.ellipse.center.x-152,it.ellipse.center.y-127)}
        assertTrue(hypot(fit.ellipse.center.x-152,fit.ellipse.center.y-127)<1.5)
        assertTrue(fit.checkRayCount>=18);assertTrue(fit.checkP95NormalResidualPixels<=1.25)
    }
    @Test fun missingPixelEvidenceDoesNotReturnTheProposalAsAMeasurement() {
        assertTrue(RingEdgeFinder.find(320,240,ByteArray(320*240){100.toByte()},outline()).isEmpty())
        val half=ByteArray(320*240){i->if(i%320>160&&hypot((i%320-160.0)/78,(i/320-120.0)/62)<1)220.toByte() else 25.toByte()}
        assertTrue(RingEdgeFinder.find(320,240,half,outline()).isEmpty())
    }
    @Test fun repeatedLocationsCannotForgeAngularCoverageWithDifferentIndices() {
        val repeated=(0 until 72).map{RingEdgeSample(projected((it%6)*2*PI/6),it)}
        assertNull(EllipseEdgeFitter.fit(320,240,repeated,origin))
    }
    @Test fun measuredEvidenceIsCopiedAndCannotGrantRingIdentityOrScoring() {
        val points=outline().toMutableList()
        val edge=RingEdgeEvidence(points,320,240,30,28,.3,.8)
        val rings=mutableListOf(edge)
        val candidate=BoardCandidate(outline(),RadialStructureSupport(.9,.2,20,50.0,50.0),rings)
        points.clear();rings.clear()
        assertEquals(1,candidate.measuredRings.size);assertEquals(72,edge.outline.size)
        assertEquals("UNKNOWN",edge.ringIdentity);assertEquals(36,edge.totalCheckRays)
        assertFalse(candidate.scoringReady);assertFalse(candidate.orientationKnown);assertEquals("UNKNOWN",candidate.profileId)
        assertFailsWith<IllegalArgumentException>{RingEdgeEvidence(outline(),320,240,30,28,Double.NaN,.8)}
        val outside=RingEdgeEvidence(outline().map{FramePoint(it.x+500,it.y)},320,240,30,28,.3,.8)
        assertFailsWith<IllegalArgumentException>{BoardImageObservation(FrameGeometry(320,240,FrameCrop(0,0,320,240),0),
            BoardCandidateState.CANDIDATE,listOf(BoardCandidate(outline(),candidate.support,listOf(outside))))}
    }
}
