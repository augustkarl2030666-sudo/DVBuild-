package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

/** Synthetic proposed lines test the matcher, not line-extractor performance. */
class RadialBoardFinderTest {
    private fun scene(kind:String="board",cx:Double=160.0,cy:Double=120.0,radius:Double=78.0,ratio:Double=.85,angle:Double=.25):Pair<ByteArray,List<RadialLineSegment>> {
        val w=320;val h=240;val c=cos(angle);val s=sin(angle)
        val pixels=ByteArray(w*h){i->
            val dx=i%w-cx;val dy=i/w-cy;val x=(c*dx+s*dy)/radius;val y=(-s*dx+c*dy)/(radius*ratio)
            val r=hypot(x,y);val theta=atan2(y,x)
            val sectors=if(kind=="24sectors")24 else 20
            val phase=if(kind=="phaseflip")floor(r*18).toInt()%2 else 0
            val light=((floor((theta+PI)*sectors/(2*PI)).toInt()+phase)%2)==0
            val value=when(kind){
                "uniform"->100
                "checker"->if((i%w/12+i/w/12)%2==0)220 else 25
                "rings"->if((r*14).toInt()%2==0)210 else 30
                else->if(r>1)25 else if(kind!="star"&&(r in .59.. .64||r>=.95||r<.08))110 else if(light)220 else 30
            }
            value.toByte()
        }
        val lines=(0 until 20).mapNotNull{i->
            val t=i*2*PI/20;val dx=radius*(cos(t)*c-sin(t)*ratio*s);val dy=radius*(cos(t)*s+sin(t)*ratio*c)
            val line=RadialLineSegment(cx+.20*dx,cy+.20*dy,cx+.94*dx,cy+.94*dy)
            line.takeIf{listOf(it.x1,it.x2).all{x->x in 0.0..319.0}&&listOf(it.y1,it.y2).all{y->y in 0.0..239.0}}
        }
        return pixels to lines
    }
    @Test fun grayBoardWithRingInterruptionsProducesOnlyUnknownStructure(){
        val(pixels,lines)=scene();val result=RadialBoardFinder.find(320,240,pixels,lines)
        assertTrue(result.isNotEmpty(),"Coherent gray sectors plus two ring interruptions need a structural proposal")
        val candidate=BoardCandidate(result.first().outline,result.first().support)
        assertEquals(BoardCandidateMethod.RADIAL_STRUCTURE,candidate.method)
        assertNull(candidate.outerColorCoverage);assertNull(candidate.innerColorCoverage)
        assertFalse(candidate.scoringReady);assertFalse(candidate.orientationKnown);assertEquals("UNKNOWN",candidate.profileId)
    }
    @Test fun affineGrayBoardsKeepGeometryInsideTheImage(){
        for((ratio,angle) in listOf(1.0 to 0.0,.70 to (PI/4))){
            val(pixels,lines)=scene(ratio=ratio,angle=angle)
            val result=RadialBoardFinder.find(320,240,pixels,lines)
            assertTrue(result.isNotEmpty(),"ratio=$ratio angle=$angle")
            assertTrue(result.all{r->r.outline.all{it.x in 0.0..319.0&&it.y in 0.0..239.0}})
        }
    }
    @Test fun circularAndStripedCounterexamplesCannotBorrowOracleLines(){
        for(kind in listOf("uniform","checker","rings","star","24sectors")){
            val(pixels,lines)=scene(kind)
            assertTrue(RadialBoardFinder.find(320,240,pixels,lines).isEmpty(),kind)
        }
    }
    @Test fun partialBoardAndParallelLinesAreRejected(){
        val(pixels,lines)=scene(cx=25.0)
        assertTrue(RadialBoardFinder.find(320,240,pixels,lines).isEmpty())
        val(normal,_)=scene()
        val parallel=(0 until 20).map{RadialLineSegment(10.0,20.0+it*4,300.0,20.0+it*4)}
        assertTrue(RadialBoardFinder.find(320,240,normal,parallel).isEmpty())
    }
    @Test fun radialPhaseFlipsCannotPretendToBeStableSectorEvidence(){
        val(pixels,lines)=scene("phaseflip")
        assertTrue(RadialBoardFinder.find(320,240,pixels,lines).isEmpty())
    }
    @Test fun blurredNarrowRingSurvivesObservedSubpixelLineCenterBias(){
        val(original,lines)=scene(ratio=1.0,angle=0.0)
        val weights=(-2..2).map{exp(-it*it/(2*1.2*1.2))}.let{values->values.map{it/values.sum()}}
        val intermediate=DoubleArray(320*240){i->
            (-2..2).sumOf{offset->(original[i/320*320+(i%320+offset).coerceIn(0,319)].toInt() and 255)*weights[offset+2]}}
        val pixels=ByteArray(320*240){i->
            (-2..2).sumOf{offset->intermediate[(i/320+offset).coerceIn(0,239)*320+i%320]*weights[offset+2]}.roundToInt().toByte()}
        // Measured center bias in the failing native Hough diagnostic, not a user calibration.
        val biased=lines.map{RadialLineSegment(it.x1-.3160102977,it.y1-.1064299816,it.x2-.3160102977,it.y2-.1064299816)}
        assertTrue(RadialBoardFinder.find(320,240,pixels,biased).isNotEmpty())
    }
    @Test fun badDimensionsAndNonfiniteGeometryFailBeforeSearch(){
        assertFailsWith<IllegalArgumentException>{RadialBoardFinder.find(320,240,ByteArray(5),emptyList())}
        assertFailsWith<IllegalArgumentException>{RadialLineSegment(Double.NaN,1.0,2.0,3.0)}
        assertFailsWith<IllegalArgumentException>{RadialLineSegment(1.0,1.0,1.0,1.0)}
    }
    @Test fun structuralSupportNeverForgesColorCoverage(){
        val(pixels,lines)=scene();val support=RadialBoardFinder.find(320,240,pixels,lines).first().support
        assertTrue(support.lineInliers>=12);assertTrue(support.sectorCoherence>=.65)
        assertFailsWith<IllegalArgumentException>{RadialStructureSupport(Double.NaN,.5,12,30.0,40.0)}
    }
    @Test fun recordedNativeFeatureReplayUsesTheSameMatcherWithoutHumanLandmarks(){
        val pixels=javaClass.getResourceAsStream("/structure-reference/gray.bin")!!.use{it.readBytes()}
        val lines=javaClass.getResourceAsStream("/structure-reference/lines.csv")!!.bufferedReader().use{it.readLines()}.filter{it.isNotBlank()}.map{
            val values=it.split(',').map(String::toDouble);RadialLineSegment(values[0],values[1],values[2],values[3])}
        val result=RadialBoardFinder.find(320,304,pixels,lines)
        assertTrue(result.isNotEmpty(),"Recorded pixel/line diagnostic should yield an uncalibrated structural proposal")
    }
}
