package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class ProjectiveRingPairTest {
    private val center=FramePoint(160.0,120.0)
    private fun project(radius:Double,t:Double):FramePoint {
        val x=radius*cos(t);val y=radius*sin(t);val d=1+.18*x-.12*y
        return FramePoint(160+(78*x+12*y)/d,120+(8*x+62*y)/d)
    }
    private fun ellipse(radius:Double)=EllipseEdgeFitter.fit(320,240,
        (0 until 72).map{RingEdgeSample(project(radius,it*2*PI/72),it)},center)!!.ellipse
    @Test fun commonProjectiveCirclesRecoverAnUnorientedRelativeMetric() {
        val result=ProjectiveRingPair.check(ellipse(.65),ellipse(1.0),center)
        assertEquals(RingPairState.CONSISTENT_UNORIENTED,result.state)
        assertEquals(.65,result.radiusRatio!!,1e-8)
        assertTrue(result.normalizedPolarMismatch!!<1e-8)
        assertTrue(result.normalizedMetricMismatch!!<1e-8)
        assertTrue(result.maxNormalizedRadialError!!<1e-8)
        val model=result.model!!
        for(radius in listOf(.65,1.0))for(i in 0 until 360){
            val p=model.toRingCoordinates(project(radius,i*2*PI/360))!!
            assertEquals(radius,hypot(p.x,p.y),1e-8)
        }
        val origin=model.toRingCoordinates(center)!!
        assertEquals(0.0,hypot(origin.x,origin.y),1e-12)
    }
    @Test fun fourOrderedBandEdgesFitOneProjectionFromTheIndependentCenter() {
        val radii = listOf(.60, .65, .94, 1.0)
        val result = ProjectiveRingPair.checkColorBands(radii.map(::ellipse), center)
        assertEquals(RingPairState.CONSISTENT_UNORIENTED, result.state)
        radii.zip(result.relativeRadii).forEach { (expected, actual) -> assertEquals(expected, actual, 1e-8) }
        assertEquals(4, result.relativeRadii.size)
        assertEquals(0.0, result.maxNormalizedRadialError!!, 1e-8)
    }

    @Test fun middleEdgesCanInvalidateAValidExtremalPair() {
        val inner = ellipse(.60)
        val altered = ellipse(.65).let { ImageEllipse(FramePoint(it.center.x + 9, it.center.y), it.axisA, it.axisB, it.angle) }
        val outer = ellipse(1.0)
        assertEquals(RingPairState.CONSISTENT_UNORIENTED, ProjectiveRingPair.check(inner, outer, center).state)
        val result = ProjectiveRingPair.checkColorBands(listOf(inner, altered, ellipse(.94), outer), center)
        assertNotEquals(RingPairState.CONSISTENT_UNORIENTED, result.state)
        assertTrue(result.relativeRadii.isEmpty())
    }

    @Test fun reversedAndDuplicateBandEdgesCannotPass() {
        val inner = ellipse(.60)
        val middle = ellipse(.65)
        val outer = ellipse(1.0)
        val reversed = ProjectiveRingPair.checkColorBands(listOf(middle, inner, ellipse(.94), outer), center)
        val duplicate = ProjectiveRingPair.checkColorBands(listOf(inner, inner, ellipse(.94), outer), center)
        assertEquals(RingPairState.NOT_NESTED, reversed.state)
        assertEquals(RingPairState.DUPLICATE_EDGE, duplicate.state)
    }

    @Test fun locallyCompatiblePairsCanFailTheSharedModel() {
        fun circle(radius: Double, offset: Double = 0.0) =
            ImageEllipse(FramePoint(center.x + offset, center.y), radius, radius, 0.0)
        val edges = listOf(circle(60.0), circle(70.0), circle(90.0, 6.0), circle(100.0))
        for ((left, right) in edges.zipWithNext()) {
            assertEquals(RingPairState.CONSISTENT_UNORIENTED, ProjectiveRingPair.check(left, right, center).state)
        }
        val result = ProjectiveRingPair.checkColorBands(edges, center)
        assertEquals(RingPairState.RADIAL_MISMATCH, result.state)
        assertTrue(result.relativeRadii.isEmpty())
        assertEquals(.06, result.maxNormalizedRadialError!!, 1e-10)
    }
    @Test fun orderTranslationAndUniformScaleCannotChangeConsistency() {
        val a=ellipse(.65);val b=ellipse(1.0)
        val forward=ProjectiveRingPair.check(a,b,center)
        val backward=ProjectiveRingPair.check(b,a,center)
        assertEquals(forward.state,backward.state);assertEquals(forward.radiusRatio!!,backward.radiusRatio!!,1e-10)
        fun transform(e:ImageEllipse)=ImageEllipse(FramePoint(e.center.x*2+300,e.center.y*2-40),e.axisA*2,e.axisB*2,e.angle)
        val changed=ProjectiveRingPair.check(transform(a),transform(b),FramePoint(620.0,200.0))
        assertEquals(forward.state,changed.state)
        assertEquals(forward.radiusRatio!!,changed.radiusRatio!!,1e-9)
        assertEquals(forward.normalizedPolarMismatch!!,changed.normalizedPolarMismatch!!,1e-9)
        assertEquals(forward.normalizedMetricMismatch!!,changed.normalizedMetricMismatch!!,1e-9)
    }
    @Test fun wrongIndependentCenterAndOffsetRingsAreRejected() {
        val a=ellipse(.65);val b=ellipse(1.0)
        val wrong=ProjectiveRingPair.check(a,b,FramePoint(172.0,132.0))
        assertNotEquals(RingPairState.CONSISTENT_UNORIENTED,wrong.state);assertNull(wrong.model)
        val offset=ImageEllipse(FramePoint(a.center.x+12,a.center.y),a.axisA,a.axisB,a.angle)
        val result=ProjectiveRingPair.check(offset,b,center)
        assertNotEquals(RingPairState.CONSISTENT_UNORIENTED,result.state);assertNull(result.model)
    }
    @Test fun nestedEllipsesWithDifferentShapeDoNotPretendToBeConcentricCircles() {
        val a=ImageEllipse(center,50.0,30.0,0.0)
        val b=ImageEllipse(center,85.0,78.0,.3)
        val result=ProjectiveRingPair.check(a,b,center)
        assertEquals(RingPairState.METRIC_MISMATCH,result.state);assertNull(result.model)
    }
    @Test fun duplicateEdgesOutsideCentersAndNonfiniteInputsFailClosed() {
        val a=ellipse(1.0)
        assertEquals(RingPairState.DUPLICATE_EDGE,ProjectiveRingPair.check(a,a,center).state)
        assertEquals(RingPairState.CENTER_OUTSIDE,ProjectiveRingPair.check(ellipse(.65),a,FramePoint(5.0,5.0)).state)
        assertFailsWith<IllegalArgumentException>{ProjectiveRingPair.check(a,a,FramePoint(Double.NaN,120.0))}
        assertFailsWith<IllegalArgumentException>{ProjectiveRingPair.check(ImageEllipse(center,Double.NaN,50.0,0.0),a,center)}
    }
    @Test fun resultCannotGrantRingIdentityOrCalibratedScoring() {
        val a=ellipse(.65);val b=ellipse(1.0);val check=ProjectiveRingPair.check(a,b,center)
        val rings=listOf(a,b).map{RingEdgeEvidence(it.outline(),320,240,36,36,0.0,0.0)}
        val evidence=RingPairEvidence(check.state,center,check.normalizedPolarMismatch,check.normalizedMetricMismatch,
            check.radiusRatio,check.maxNormalizedRadialError,check.minimumDenominator)
        val candidate=BoardCandidate(b.outline(),RadialStructureSupport(.9,.2,20,50.0,50.0),rings,evidence)
        assertEquals("RADIAL_LINE_CONSENSUS",candidate.ringPair!!.centerSource)
        assertEquals(RingPairState.CONSISTENT_UNORIENTED,candidate.ringPair!!.state)
        assertEquals("UNKNOWN",candidate.profileId);assertFalse(candidate.orientationKnown);assertFalse(candidate.scoringReady)
        assertTrue(candidate.measuredRings.all{it.ringIdentity=="UNKNOWN"})
        assertNull(check.model!!.toRingCoordinates(FramePoint(Double.NaN,1.0)))
        assertFailsWith<IllegalArgumentException>{RingPairEvidence(RingPairState.CONSISTENT_UNORIENTED,center,.5,.5,1.0,.5,0.0)}
        val wrongSpace=RingPairEvidence(check.state,FramePoint(600.0,120.0),check.normalizedPolarMismatch,
            check.normalizedMetricMismatch,check.radiusRatio,check.maxNormalizedRadialError,check.minimumDenominator)
        assertFailsWith<IllegalArgumentException>{BoardImageObservation(FrameGeometry(320,240,FrameCrop(0,0,320,240),0),
            BoardCandidateState.CANDIDATE,listOf(BoardCandidate(b.outline(),candidate.support,rings,wrongSpace)))}
    }
    @Test fun minimumDenominatorMatchesContinuousProjectiveCircle() {
        val result=ProjectiveRingPair.check(ellipse(.65),ellipse(1.0),center)
        // Inverse projective denominator on the outer circle is 1/(1+a*x+b*y).
        // Its continuous minimum need not lie on a 5-degree outline vertex.
        val expected=1/(1+hypot(.18,.12))
        assertEquals(expected,result.minimumDenominator!!,1e-10)
    }
    @Test fun continuousBoundDetectsARejectedDenominatorBetweenOutlineVertices() {
        val e=ImageEllipse(center,60.0,40.0,.2)
        val phase=2.5*PI/180;val amplitude=.8001
        val u=amplitude*cos(phase)/e.axisA;val v=amplitude*sin(phase)/e.axisB
        val gx=cos(e.angle)*u-sin(e.angle)*v;val gy=sin(e.angle)*u+cos(e.angle)*v
        val sampled=e.outline().minOf{1+gx*(it.x-center.x)+gy*(it.y-center.y)}
        assertTrue(sampled>.20,"The old outline-only guard misses this constructed minimum")
        val exact=e.minimumProjectiveDenominator(center,gx,gy)
        assertTrue(exact<.20);assertEquals(1-amplitude,exact,1e-12)
        assertFailsWith<IllegalArgumentException>{e.minimumProjectiveDenominator(center,Double.NaN,gy)}
    }
}
