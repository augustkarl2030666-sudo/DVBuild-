package de.dartvision.neo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** Owned renders and one artificial emulator frame; never physical validation. */
@RunWith(AndroidJUnit4::class)
class BoardCandidateDeviceTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val assets=instrumentation.context.assets
    private fun read(path:String)=assets.open("board-fixtures/$path").use{it.readBytes()}
    private fun hash(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    @Test fun renderedAndRecordedPixelsProduceOnlyUnorientedCandidates(){
        val datasetBytes=read("dataset.json");val dataset=JSONObject(String(datasetBytes));val samples=dataset.getJSONArray("samples")
        val predictions=JSONArray();val detector=BoardCandidateDetector{android.util.Log.i("NeoBoardDiagnostics",it)};var found=0
        for(index in 0 until samples.length()){
            val sample=samples.getJSONObject(index);val folder=sample.getString("capture_dir")
            val metadataBytes=read("$folder/manifest.json");val m=JSONObject(String(metadataBytes));val truth=JSONObject(String(read(sample.getString("annotation"))))
            val pixels=read("$folder/image.png");assertEquals(m.getString("image_sha256"),hash(pixels))
            assertEquals(sample.getString("annotation_sha256"),hash(read(sample.getString("annotation"))))
            val bitmap=BitmapFactory.decodeByteArray(pixels,0,pixels.size)!!;val crop=m.getJSONObject("crop")
            val frame=FramePacket(m.getString("camera_id"),m.getLong("timestamp_ns"),m.getLong("frame_id"),m.getLong("generation_id"),
                FrameGeometry(m.getInt("width"),m.getInt("height"),FrameCrop(crop.getInt("left"),crop.getInt("top"),crop.getInt("right"),crop.getInt("bottom")),m.getInt("rotation_degrees")),null)
            val started=android.os.SystemClock.elapsedRealtimeNanos()
            val observation=detector.detect(bitmap,frame);bitmap.recycle()
            val elapsed=(android.os.SystemClock.elapsedRealtimeNanos()-started)/1_000_000.0
            assertEquals(frame,observation.frame)
            val candidate=observation.candidate
            if(truth.getString("board_state")=="PRESENT"){
                assertNotNull("Pixel candidate required for owned fixture $index: ${observation.state}",candidate);found++
                assertFalse(candidate!!.orientationKnown);assertEquals("UNKNOWN",candidate.profileId);assertFalse(candidate.scoringReady)
                assertTrue(candidate.outline.size>=24);assertTrue(candidate.outline.all{frame.geometry.toUpright(it)!=null})
            }else assertNull("Negative/partial fixture $index must not become ready",candidate)
            predictions.put(JSONObject().put("capture_id",m.getString("capture_id")).put("image_sha256",hash(pixels)).put("manifest_sha256",hash(metadataBytes))
                .put("status",if(candidate!=null)"FOUND" else "NOT_FOUND").put("profile_id",candidate?.profileId?:JSONObject.NULL)
                .put("box",candidate?.let{c->JSONArray(listOf(c.outline.minOf{it.x},c.outline.minOf{it.y},c.outline.maxOf{it.x},c.outline.maxOf{it.y}))}?:JSONObject.NULL).put("keypoints",JSONArray()))
            android.util.Log.i("NeoBoardTest","fixture=$index source=${m.getString("source_kind")} state=${observation.state} candidate=${candidate!=null} elapsedMs=$elapsed; no physical validation")
        }
        assertEquals(2,found)
        val output=JSONObject().put("schema",1).put("kind","board-predictions").put("dataset_sha256",hash(datasetBytes))
            .put("predictor_id",BoardCandidateDetector.PREDICTOR_ID).put("coordinate_space","buffer-edge-unrotated").put("samples",predictions)
        val file=File(instrumentation.targetContext.cacheDir,"board-candidate-replay-${UUID.randomUUID()}.json");file.writeText(output.toString(2))
        android.util.Log.i("NeoBoardTest","replayFile=${file.name} sha256=${hash(file.readBytes())}")
    }
    @Test fun uniformRectangleAndSingleRingAreRejected(){
        assertTrue(org.opencv.android.OpenCVLoader.initLocal())
        val info=File(instrumentation.targetContext.cacheDir,"opencv-build-info-${UUID.randomUUID()}.txt");info.writeText(org.opencv.core.Core.getBuildInformation())
        android.util.Log.i("NeoBoardTest","buildInfoFile=${info.name}")
        val detector=BoardCandidateDetector();val bitmap=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888)
        val frame=FramePacket("synthetic",1,1,1,FrameGeometry(320,240,FrameCrop(0,0,320,240),0),null)
        try {
            bitmap.eraseColor(Color.GREEN);assertNull(detector.detect(bitmap,frame).candidate)
            bitmap.eraseColor(Color.DKGRAY);val canvas=Canvas(bitmap);val paint=Paint().apply{color=Color.GREEN}
            canvas.drawRect(50f,40f,270f,200f,paint);paint.color=Color.RED;canvas.drawRect(160f,40f,270f,200f,paint);paint.color=Color.DKGRAY;canvas.drawRect(55f,45f,265f,195f,paint)
            assertNull(detector.detect(bitmap,frame).candidate)
            bitmap.eraseColor(Color.DKGRAY);paint.style=Paint.Style.STROKE;paint.strokeWidth=8f;paint.color=Color.GREEN;canvas.drawArc(android.graphics.RectF(80f,40f,240f,200f),0f,180f,false,paint)
            paint.color=Color.RED;canvas.drawArc(android.graphics.RectF(80f,40f,240f,200f),180f,180f,false,paint)
            assertNull(detector.detect(bitmap,frame).candidate)
        }finally{bitmap.recycle()}
    }
    @Test fun projectedCandidateOutlineIsDrawnAndClearedWithoutResizing(){
        instrumentation.runOnMainSync{
            val geometry=FrameGeometry(320,240,FrameCrop(0,0,320,240),0)
            val identity=listOf(1.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,1.0)
            val projection=PreviewProjection.fromSensorMatrices(identity,identity,geometry,320,240,1)!!
            val frame=FramePacket("synthetic",1,1,1,geometry,null,projection)
            val c=BoardCandidate(List(72){i->de.dartvision.neo.domain.FramePoint(70+22*kotlin.math.cos(i*2*Math.PI/72),100+22*kotlin.math.sin(i*2*Math.PI/72))},.9,.9)
            val overlay=GuideOverlay(instrumentation.targetContext);overlay.layout(0,0,320,240)
            val bitmap=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888);val canvas=Canvas(bitmap)
            try{
                fun greenPixels():Int {
                    val pixels=IntArray(bitmap.width*bitmap.height)
                    bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
                    return pixels.count{Color.green(it)>70 && Color.green(it)>Color.red(it)*2}
                }
                val observation=BoardObservation(frame,BoardCandidateState.CANDIDATE,listOf(c))
                overlay.showObservation(observation)
                bitmap.eraseColor(Color.BLACK);overlay.draw(canvas);assertEquals(NeoStyle.YELLOW,bitmap.getPixel(48,100))
                assertEquals("Candidate must not be displayed as confirmed geometry",0,greenPixels())
                // Old mapped coordinates must not survive a resize or an old-sized projection.
                overlay.layout(0,0,400,300)
                bitmap.eraseColor(Color.BLACK);overlay.draw(canvas);assertEquals(Color.BLACK,bitmap.getPixel(48,100))
                overlay.showObservation(observation)
                bitmap.eraseColor(Color.BLACK);overlay.draw(canvas);assertEquals(Color.BLACK,bitmap.getPixel(48,100))
                overlay.layout(0,0,320,240)
                overlay.showObservation(observation)
                bitmap.eraseColor(Color.BLACK);overlay.draw(canvas);assertEquals(NeoStyle.YELLOW,bitmap.getPixel(48,100))
                overlay.showObservation(null);bitmap.eraseColor(Color.BLACK);overlay.draw(canvas);assertEquals(Color.BLACK,bitmap.getPixel(48,100))
                assertEquals(320,overlay.width);assertEquals(240,overlay.height)
            }finally{bitmap.recycle()}
        }
    }
}
