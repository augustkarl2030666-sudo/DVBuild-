package de.dartvision.neo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.*

/** Bounded diagnostics on the licensed development reference; no acceptance-rate claim. */
@RunWith(AndroidJUnit4::class)
class StructuralBoardDeviceTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private fun hash(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    private fun owned(kind:String="board",ratio:Double=.85,angle:Double=.25):Bitmap {
        val cx=if(kind=="partial")25.0 else 160.0;val cy=120.0;val radius=78.0
        val c=cos(angle);val s=sin(angle)
        val pixels=IntArray(320*240){i->
            val dx=i%320-cx;val dy=i/320-cy;val x=(c*dx+s*dy)/radius;val y=(-s*dx+c*dy)/(radius*ratio)
            val r=hypot(x,y);val theta=atan2(y,x);val count=if(kind=="24sectors")24 else 20
            val phase=if(kind=="phaseflip")floor(r*18).toInt()%2 else 0
            val light=(floor((theta+PI)*count/(2*PI)).toInt()+phase)%2==0
            val value=when(kind){
                "uniform"->100
                "checker"->if((i%320/12+i/320/12)%2==0)220 else 25
                "rings"->if((r*14).toInt()%2==0)210 else 30
                else->if(r>1)25 else if(kind!="star"&&(r in .59.. .64||r>=.95||r<.08))110 else if(light)220 else 30
            }
            android.graphics.Color.rgb(value,value,value)
        }
        return Bitmap.createBitmap(pixels,320,240,Bitmap.Config.ARGB_8888)
    }
    @Test fun actualGrayPixelsAndLicensedReferenceYieldOnlyUnorientedStructure(){
        val detector=StructuralBoardDetector{android.util.Log.i("NeoStructureDiagnostics",it)}
        for((ratio,angle) in listOf(.85 to .25,1.0 to 0.0,.70 to (PI/4))){
            val bitmap=owned(ratio=ratio,angle=angle)
            try{
                val observation=detector.detect(bitmap,FrameGeometry(320,240,FrameCrop(0,0,320,240),0))
                val candidate=observation.candidate
                assertNotNull("Actual Hough/pixel pipeline needs a gray candidate ratio=$ratio angle=$angle: ${observation.state}",candidate)
                assertEquals(BoardCandidateMethod.RADIAL_STRUCTURE,candidate!!.method)
                assertNull(candidate.outerColorCoverage);assertNull(candidate.innerColorCoverage)
                assertFalse(candidate.scoringReady);assertFalse(candidate.orientationKnown)
                assertTrue("Actual pixel gradients should yield measured anonymous rings ratio=$ratio",candidate.measuredRings.isNotEmpty())
                candidate.measuredRings.forEach{ring->assertEquals("UNKNOWN",ring.ringIdentity);assertEquals(36,ring.totalCheckRays)}
                assertNotNull(candidate.ringPair)
                assertEquals(RingPairState.CONSISTENT_UNORIENTED,candidate.ringPair!!.state)
            }finally{bitmap.recycle()}
        }
        val bytes=instrumentation.context.assets.open("reference-photos/flickr-3202965544/original.jpg").use{it.readBytes()}
        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size)!!
        try{
            val geometry=FrameGeometry(bitmap.width,bitmap.height,FrameCrop(0,0,bitmap.width,bitmap.height),0)
            val image=BoardCandidateDetector().detect(bitmap,geometry)
            assertNotNull("Known external development reference should now produce a proposal: ${image.state}",image.candidate)
            assertEquals(BoardCandidateMethod.RADIAL_STRUCTURE,image.candidate!!.method)
            assertFalse(image.candidate!!.scoringReady);assertEquals("UNKNOWN",image.candidate!!.profileId)
        }finally{bitmap.recycle()}
    }
    @Test fun actualPixelCounterexamplesDoNotBecomeCandidates(){
        val detector=StructuralBoardDetector()
        for(kind in listOf("uniform","checker","rings","star","24sectors","phaseflip","partial")){
            val bitmap=owned(kind)
            try{
                val image=detector.detect(bitmap,FrameGeometry(320,240,FrameCrop(0,0,320,240),0))
                assertNotEquals("Native engine must run for $kind",BoardCandidateState.ENGINE_UNAVAILABLE,image.state)
                assertNull("Counterexample $kind must not produce a board proposal",image.candidate)
                assertTrue(image.candidates.isEmpty())
            }finally{bitmap.recycle()}
        }
    }
    @Test fun inspectLicensedReferenceEdgesAndSegments(){
        assertTrue(OpenCVLoader.initLocal())
        val bytes=instrumentation.context.assets.open("reference-photos/flickr-3202965544/original.jpg").use{it.readBytes()}
        assertEquals("e8f542abd8801f527346d8cb83aea1157f457b26fb8205ee7fa0dc725c22e4ef",hash(bytes))
        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size)!!
        val mats=mutableListOf<Mat>();val contours=mutableListOf<MatOfPoint>()
        fun own(mat:Mat)=mat.also{mats.add(it)}
        try{
            val rgba=own(Mat());Utils.bitmapToMat(bitmap,rgba)
            val small=own(Mat());Imgproc.resize(rgba,small,Size(320.0,304.0),0.0,0.0,Imgproc.INTER_AREA)
            val gray=own(Mat());Imgproc.cvtColor(small,gray,Imgproc.COLOR_RGBA2GRAY)
            val blur=own(Mat());Imgproc.GaussianBlur(gray,blur,Size(5.0,5.0),1.2)
            val edges=own(Mat());Imgproc.Canny(blur,edges,30.0,90.0)
            val lines=own(Mat());Imgproc.HoughLinesP(edges,lines,1.0,Math.PI/180,30,30.0,8.0)
            val lineData=JSONArray();for(i in 0 until lines.rows())lineData.put(JSONArray(lines.get(i,0).toList()))
            val clone=own(edges.clone());val hierarchy=own(Mat())
            Imgproc.findContours(clone,contours,hierarchy,Imgproc.RETR_LIST,Imgproc.CHAIN_APPROX_NONE)
            val ellipseData=JSONArray()
            for(c in contours.sortedByDescending{abs(Imgproc.contourArea(it))}.take(80)){
                if(c.total()<40)continue
                val coords=MatOfPoint2f(*c.toArray())
                val e=try{Imgproc.fitEllipseAMS(coords)}finally{coords.release()}
                if(e.size.width<10||e.size.height<10||max(e.size.width,e.size.height)>640)continue
                val angle=Math.toRadians(e.angle)
                val errors=c.toArray().map{p->val dx=p.x-e.center.x;val dy=p.y-e.center.y
                    abs(hypot((cos(angle)*dx+sin(angle)*dy)/(e.size.width/2),(-sin(angle)*dx+cos(angle)*dy)/(e.size.height/2))-1)}.sorted()
                ellipseData.put(JSONObject().put("center",JSONArray(listOf(e.center.x,e.center.y)))
                    .put("size",JSONArray(listOf(e.size.width,e.size.height))).put("angle",e.angle)
                    .put("area",Imgproc.contourArea(c)).put("points",c.total()).put("median_residual",errors[errors.size/2]))
            }
            val pixels=ByteArray(320*304);assertEquals(pixels.size,blur.get(0,0,pixels))
            val stem="board-structure-probe-${UUID.randomUUID()}"
            val pixelFile=File(instrumentation.targetContext.cacheDir,"$stem.gray");pixelFile.writeBytes(pixels)
            val report=JSONObject().put("kind","structure-feature-probe").put("image_sha256",hash(bytes))
                .put("width",320).put("height",304).put("gray_sha256",hash(pixels)).put("gray_file",pixelFile.name)
                .put("lines",lineData).put("ellipses",ellipseData).put("canny_low",30).put("canny_high",90)
                .put("physical_validation_proof",false).put("scoring_validated",false)
            val file=File(instrumentation.targetContext.cacheDir,"$stem.json");file.writeText(report.toString(2))
            assertTrue("Feature probe must actually observe edges",Core.countNonZero(edges)>0)
            android.util.Log.i("NeoStructureTest","probeFile=${file.name} sha256=${hash(file.readBytes())} lines=${lines.rows()} ellipses=${ellipseData.length()}")
        }finally{contours.forEach{it.release()};mats.asReversed().forEach{it.release()};bitmap.recycle()}
    }
    @Test fun shiftedCropTransportsMeasuredEdgesInTheSamePixelSpace(){
        val original=owned();val shifted=Bitmap.createBitmap(400,300,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(shifted).drawBitmap(original,40f,30f,null)
        try{
            val detector=StructuralBoardDetector()
            val a=detector.detect(original,FrameGeometry(320,240,FrameCrop(0,0,320,240),0)).candidate!!
            val b=detector.detect(shifted,FrameGeometry(400,300,FrameCrop(40,30,360,270),90)).candidate!!
            assertTrue(a.measuredRings.isNotEmpty());assertEquals(a.measuredRings.size,b.measuredRings.size)
            a.measuredRings.zip(b.measuredRings).forEach{(x,y)->
                assertEquals(x.checkRayCount,y.checkRayCount)
                assertEquals(x.checkP95NormalResidualAnalysisPixels,y.checkP95NormalResidualAnalysisPixels,1e-8)
                x.outline.zip(y.outline).forEach{(p,q)->assertEquals(p.x+40,q.x,1e-6);assertEquals(p.y+30,q.y,1e-6)}
            }
            assertFalse(b.orientationKnown);assertFalse(b.scoringReady)
            assertEquals(a.ringPair!!.state,b.ringPair!!.state)
            assertEquals(a.ringPair!!.projectiveCenter.x+40,b.ringPair!!.projectiveCenter.x,1e-6)
            assertEquals(a.ringPair!!.projectiveCenter.y+30,b.ringPair!!.projectiveCenter.y,1e-6)
            assertEquals(a.ringPair!!.radiusRatio!!,b.ringPair!!.radiusRatio!!,1e-8)
        }finally{original.recycle();shifted.recycle()}
    }
}
