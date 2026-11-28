package de.dartvision.neo

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.hypot
import kotlin.math.abs

/** Virtual camera metadata/lifecycle evidence only. No real lens, board or dart assertions. */
@RunWith(AndroidJUnit4::class)
class CameraFrameDeviceTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private fun views(root:View):List<View> = listOf(root)+
        if(root is ViewGroup)(0 until root.childCount).flatMap{views(root.getChildAt(it))}else emptyList()
    private fun assertProjection(packet:FramePacket,preview:PreviewView){
        val projection=packet.previewProjection
        assertNotNull("Actual CameraX sensor/view matrices must become available",projection)
        val p=projection!!;val crop=packet.geometry.crop;val generation=packet.generationId
        assertEquals(preview.width,p.viewWidth);assertEquals(preview.height,p.viewHeight)
        val center=FramePoint((crop.left+crop.right)/2.0,(crop.top+crop.bottom)/2.0)
        val mapped=p.bufferToView(center,generation)!!
        assertEquals(preview.width/2.0,mapped.x,.1);assertEquals(preview.height/2.0,mapped.y,.1)
        val raw=p.viewToBuffer(mapped,generation)!!
        assertEquals(center.x,raw.x,.001);assertEquals(center.y,raw.y,.001)
        val corners=listOf(FramePoint(crop.left.toDouble(),crop.top.toDouble()),
            FramePoint(crop.right.toDouble(),crop.top.toDouble()),FramePoint(crop.right.toDouble(),crop.bottom.toDouble()),
            FramePoint(crop.left.toDouble(),crop.bottom.toDouble())).map{p.bufferToView(it,generation)!!}
        val scaleX=hypot(corners[1].x-corners[0].x,corners[1].y-corners[0].y)/crop.width
        val scaleY=hypot(corners[3].x-corners[0].x,corners[3].y-corners[0].y)/crop.height
        assertEquals("FIT_CENTER must not stretch the analysis crop",scaleX,scaleY,.001)
        val fillsWidth=abs(corners.minOf{it.x})<.1&&abs(corners.maxOf{it.x}-preview.width)<.1
        val fillsHeight=abs(corners.minOf{it.y})<.1&&abs(corners.maxOf{it.y}-preview.height)<.1
        assertTrue("Crop must fill one axis and remain centered",fillsWidth||fillsHeight)
        assertNull(p.bufferToView(center,generation+1))
        Log.i("NeoFrameTest","projection PASS generation=$generation view=${p.viewWidth}x${p.viewHeight} crop=$crop corners=$corners; software mapping only")
    }
    @Test fun virtualFrameMetadataSurvivesProxyCloseAndRebindGetsANewGeneration(){
        assumeTrue("Project emulator only",Build.HARDWARE in listOf("ranchu","goldfish"))
        val activity=instrumentation.startActivitySync(Intent(instrumentation.targetContext,NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        var controller:CameraController?=null
        val received=mutableListOf<FramePacket>()
        try {
            UiTestWait.home(instrumentation,{activity},{views(activity.window.decorView)})
            lateinit var preview:PreviewView
            instrumentation.runOnMainSync{
                preview=PreviewView(activity);activity.setContentView(preview)
                controller=CameraController(activity).also{c->c.frameCallback={received.add(it)};c.bind(activity,preview)}
            }
            UiTestWait.until(instrumentation,"two actual virtual-camera packets and valid projection"){
                received.size>=2&&controller!!.lastFrame?.previewProjection!=null&&controller!!.lastBoardObservation!=null
            }
            lateinit var before:FramePacket
            var stoppedAt=0
            instrumentation.runOnMainSync{
                before=received.last()
                assertProjection(before,preview)
                val observed=controller!!.lastBoardObservation!!
                assertEquals(before.generationId,observed.frame.generationId);assertEquals(before.frameId,observed.frame.frameId)
                assertTrue("Live virtual pixels must reach the native candidate engine",observed.state!=BoardCandidateState.ENGINE_UNAVAILABLE)
                assertNull("Virtual color pattern must not become a calibrated board",observed.candidate)
                assertTrue(before.cameraId.isNotBlank());assertTrue(before.timestampNs>0)
                assertTrue(before.geometry.width>0&&before.geometry.height>0)
                assertTrue(before.geometry.crop.right<=before.geometry.width)
                assertTrue(before.geometry.crop.bottom<=before.geometry.height)
                assertTrue(before.geometry.rotationDegrees in listOf(0,90,180,270))
                received.zipWithNext().forEach{(a,b)->assertTrue(b.frameId>a.frameId);assertTrue(b.timestampNs>a.timestampNs)}
                val center=before.geometry.toBuffer(FramePoint(.5,.5))!!
                assertEquals(.5,before.geometry.toUpright(center)!!.x,1e-9)
                Log.i("NeoFrameTest","type=android-emulator camera=${before.cameraId} frame=${before.frameId} generation=${before.generationId} timestampNs=${before.timestampNs} geometry=${before.geometry} zoomStateRatio=${before.zoomStateRatio}; no physical transform proof")
                controller!!.stop();assertNull(controller!!.lastFrame);assertNull(controller!!.lastBoardObservation)
                stoppedAt=received.size
                // Metadata consists of copied values; it remains usable after proxy release/stop.
                assertNotNull(before.geometry.toUpright(center))
                controller!!.bind(activity,preview)
            }
            UiTestWait.until(instrumentation,"new metadata after camera rebind"){
                controller!!.lastFrame?.let{it.generationId>before.generationId&&it.frameId>before.frameId&&it.previewProjection!=null}==true
            }
            var beforeResizeGeneration=0L
            instrumentation.runOnMainSync{
                val after=controller!!.lastFrame!!
                assertProjection(after,preview)
                Log.i("NeoFrameTest","rebind PASS frame=${after.frameId} generation=${after.generationId} previousGeneration=${before.generationId}; automatic scoring not tested")
                assertTrue("No stale generation may arrive after stop/rebind",
                    received.drop(stoppedAt).all{it.generationId>before.generationId})
                beforeResizeGeneration=after.generationId
                preview.layoutParams=preview.layoutParams.apply{height=NeoStyle.dp(activity,240)}
                preview.requestLayout()
            }
            UiTestWait.until(instrumentation,"new projection after actual preview resize"){
                controller!!.lastFrame?.let{it.generationId>beforeResizeGeneration&&
                    it.previewProjection?.viewHeight==NeoStyle.dp(activity,240)}==true
            }
            instrumentation.runOnMainSync{
                assertProjection(controller!!.lastFrame!!,preview)
                assertNull(before.previewProjection!!.bufferToView(FramePoint(100.0,100.0),controller!!.lastFrame!!.generationId))
                controller!!.stop();assertNull(controller!!.lastFrame);assertNull(controller!!.lastBoardObservation)
            }
        }finally{
            instrumentation.runOnMainSync{controller?.close();activity.finish()}
        }
    }

    @Test fun confirmedZoomSurvivesExplicitRebindWithoutReusingCalibration() {
        assumeTrue("Project emulator only",Build.HARDWARE in listOf("ranchu","goldfish"))
        val activity=instrumentation.startActivitySync(Intent(instrumentation.targetContext,NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        var controller:CameraController?=null
        try {
            UiTestWait.home(instrumentation,{activity},{views(activity.window.decorView)})
            lateinit var preview:PreviewView
            instrumentation.runOnMainSync {
                preview=PreviewView(activity);activity.setContentView(preview)
                controller=CameraController(activity).also{it.bind(activity,preview)}
            }
            UiTestWait.until(instrumentation,"initial actual virtual-camera packet") {controller?.lastFrame?.zoomStateRatio!=null}
            val c=checkNotNull(controller)
            var initial=0.0
            instrumentation.runOnMainSync {
                initial=checkNotNull(c.lastFrame?.zoomStateRatio)
                c.setZoom(.25f)
            }
            UiTestWait.until(instrumentation,"non-default zoom frame after successful request",30_000) {
                c.lastFrame?.zoomStateRatio?.let{it>initial}==true
            }
            lateinit var before:FramePacket
            instrumentation.runOnMainSync {
                before=checkNotNull(c.lastFrame)
                c.stop(preserveZoom = true)
                assertNull(c.lastFrame);assertNull(c.lastLiveCalibration)
                val replacement=PreviewView(activity)
                activity.setContentView(replacement);c.bind(activity,replacement)
            }
            UiTestWait.until(instrumentation,"restored zoom with fresh generation and projection",30_000) {
                c.lastFrame?.let{it.generationId>before.generationId&&it.zoomStateRatio==before.zoomStateRatio&&it.previewProjection!=null}==true
            }
            instrumentation.runOnMainSync {
                assertEquals(before.cameraId,c.lastFrame!!.cameraId)
                assertEquals(before.zoomStateRatio,c.lastFrame!!.zoomStateRatio)
                c.lastLiveCalibration?.let{assertTrue(it.frame.generationId>before.generationId)}
                c.stop()
            }
        }finally{instrumentation.runOnMainSync{controller?.close();activity.finish()}}
    }

    @Test fun cameraImageFixtureProducesAStableLiveGeometryAndPreviewProjection() {
        val fixtureSha = InstrumentationRegistry.getArguments().getString("neoBoardCameraFixture")
        assumeTrue("Explicit virtual-camera image fixture required", fixtureSha != null)
        assertTrue(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val digest = checkNotNull(fixtureSha)
        assertTrue(digest.matches(Regex("[0-9a-f]{64}")))
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        var camera: CameraController? = null
        val packets = mutableListOf<FramePacket>()
        val qualityChanges = mutableListOf<GuideQuality>()
        try {
            UiTestWait.home(instrumentation, { activity }, { views(activity.window.decorView) })
            lateinit var preview: PreviewView
            instrumentation.runOnMainSync {
                preview = PreviewView(activity)
                activity.setContentView(preview)
                camera = CameraController(activity).also { controller ->
                    controller.frameCallback = { packets += it }
                    controller.guideQualityCallback = { qualityChanges += it }
                    controller.bind(activity, preview)
                }
            }
            UiTestWait.until(instrumentation, "stable board geometry and projection from the live virtual camera", 30_000) {
                camera?.lastLiveCalibration?.frame?.previewProjection != null &&
                    qualityChanges.lastOrNull()?.sight == GuideSignal.CONFIRMED
            }
            lateinit var firstConfirmation: LiveBoardCalibration
            var firstQualityIndex = 0
            instrumentation.runOnMainSync {
                val controller = checkNotNull(camera)
                val live = checkNotNull(controller.lastLiveCalibration)
                firstConfirmation = live
                firstQualityIndex = qualityChanges.lastIndex
                val frame = live.frame
                val measuredFrame = checkNotNull(controller.lastBoardObservation).frame
                assertEquals(frame.generationId, measuredFrame.generationId)
                assertTrue(measuredFrame.timestampNs <= frame.timestampNs)
                assertEquals(frame.geometry, live.image.geometry)
                assertTrue(live.evidenceFrames >= 3 && packets.size >= 3)
                assertTrue(packets.zipWithNext().all { (first, next) -> next.timestampNs > first.timestampNs })
                assertProjection(frame, preview)
                val projection = checkNotNull(frame.previewProjection)
                val bull = checkNotNull(live.image.toBuffer(BoardPt(0.0, 0.0)))
                val mapped = checkNotNull(projection.bufferToView(bull, frame.generationId))
                assertTrue(mapped.x in 0.0..preview.width.toDouble() && mapped.y in 0.0..preview.height.toDouble())
                val grid = checkNotNull(live.image.gridInBuffer)
                assertEquals(26, grid.size)
                assertTrue(grid.flatten().all { projection.bufferToView(it, frame.generationId) != null })
                Log.i("NeoFrameTest", "virtual camera fixture=$digest frame=${frame.frameId} generation=${frame.generationId} " +
                    "evidenceFrames=${live.evidenceFrames} stream=${frame.geometry} analysis=${live.image.analysisCrop} bull=$bull previewBull=$mapped")
            }
            UiTestWait.until(instrumentation, "continuous verified camera frames for three freshness windows", 12_000) {
                val live = camera?.lastLiveCalibration
                live != null && live.frame.timestampNs - firstConfirmation.frame.timestampNs >= 3 * LiveCalibrationTracker.MAX_GAP_NS
            }
            instrumentation.runOnMainSync {
                val controller = checkNotNull(camera)
                val live = checkNotNull(controller.lastLiveCalibration)
                assertEquals("The unchanged fixture must keep one calibration revision", firstConfirmation.revision, live.revision)
                assertTrue("The UI must keep confirmation on current registered frames",
                    qualityChanges.drop(firstQualityIndex).all { it.sight == GuideSignal.CONFIRMED })
                Log.i("NeoFrameTest", "live confirmation held from frame ${firstConfirmation.frame.frameId} to " +
                    "${live.frame.frameId} across ${live.frame.timestampNs - firstConfirmation.frame.timestampNs} ns")
                controller.stop()
                assertNull(controller.lastLiveCalibration)
                assertNull(controller.lastBoardObservation)
            }
            instrumentation.sendStatus(2, Bundle().apply { putString("neoLiveCameraProof", digest) })
        } finally {
            instrumentation.runOnMainSync {
                camera?.let { controller ->
                    val observation = controller.lastBoardObservation
                    val bands = observation?.candidate?.colorBandGeometry
                    Log.i("NeoFrameTest", "fixture test exit frames=${packets.size} current=${controller.lastStatus} " +
                        "candidate=${observation?.state} rotation=${observation?.frame?.geometry?.rotationDegrees} " +
                        "rings=${bands?.projection?.state} sectors=${bands?.sectorEvidence?.state} " +
                        "orientation=${bands?.numberOrientation?.state}")
                    controller.close()
                }
                activity.finish()
            }
        }
    }

    @Test fun cameraVideoFixtureInvalidatesAndReacquiresBoardGeometry() {
        val fixtureSha = InstrumentationRegistry.getArguments().getString("neoBoardCameraVideo")
        assumeTrue("Explicit virtual-camera video fixture required", fixtureSha != null)
        assertTrue(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val digest = checkNotNull(fixtureSha)
        assertTrue(digest.matches(Regex("[0-9a-f]{64}")))
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        var camera: CameraController? = null
        var initial: LiveBoardCalibration? = null
        var covered: FramePacket? = null
        var recovered: LiveBoardCalibration? = null
        try {
            UiTestWait.home(instrumentation, { activity }, { views(activity.window.decorView) })
            lateinit var preview: PreviewView
            instrumentation.runOnMainSync {
                preview = PreviewView(activity)
                activity.setContentView(preview)
                camera = CameraController(activity).also { controller ->
                    controller.boardCallback = { observation ->
                        if (observation != null && recovered == null) {
                            val live = controller.lastLiveCalibration
                            when {
                                initial == null && live?.frame?.previewProjection != null -> {
                                    initial = live
                                    Log.i("NeoFrameTest", "video stable frame=${live.frame.frameId} revision=${live.revision} " +
                                        "timestampNs=${live.frame.timestampNs} evidenceFrames=${live.evidenceFrames}")
                                }
                                initial != null && covered == null && live == null &&
                                    observation.state == BoardCandidateState.NO_COLOR_PATTERN -> {
                                    assertNull(controller.lastImageChange)
                                    covered = observation.frame
                                    Log.i("NeoFrameTest", "video covered frame=${observation.frame.frameId} " +
                                        "timestampNs=${observation.frame.timestampNs} state=${observation.state}")
                                }
                                covered != null && live?.frame?.previewProjection != null -> {
                                    recovered = live
                                    Log.i("NeoFrameTest", "video recovered frame=${live.frame.frameId} revision=${live.revision} " +
                                        "timestampNs=${live.frame.timestampNs} evidenceFrames=${live.evidenceFrames}")
                                }
                            }
                        }
                    }
                    controller.bind(activity, preview)
                }
            }
            UiTestWait.until(instrumentation, "stable board, covering frame, and fresh live calibration", 40_000) {
                recovered != null
            }
            instrumentation.runOnMainSync {
                val before = checkNotNull(initial)
                val missing = checkNotNull(covered)
                val after = checkNotNull(recovered)
                assertEquals(before.frame.generationId, missing.generationId)
                assertEquals(missing.generationId, after.frame.generationId)
                assertTrue(before.frame.timestampNs < missing.timestampNs && missing.timestampNs < after.frame.timestampNs)
                assertTrue(before.frame.frameId < missing.frameId && missing.frameId < after.firstFrameId)
                assertTrue(after.revision > before.revision && after.evidenceFrames >= 3)
                assertProjection(after.frame, preview)
                val initialBull = checkNotNull(before.image.toBuffer(BoardPt(0.0, 0.0)))
                val recoveredBull = checkNotNull(after.image.toBuffer(BoardPt(0.0, 0.0)))
                assertTrue("Unchanged photographed board should recover the same center",
                    hypot(initialBull.x - recoveredBull.x, initialBull.y - recoveredBull.y) <= 4.0)
                Log.i("NeoFrameTest", "virtual camera video fixture=$digest initialBull=$initialBull recoveredBull=$recoveredBull")
            }
            instrumentation.sendStatus(2, Bundle().apply { putString("neoLiveCameraProof", digest) })
        } finally {
            instrumentation.runOnMainSync {
                Log.i("NeoFrameTest", "video test exit initial=${initial?.frame?.frameId} covered=${covered?.frameId} " +
                    "recovered=${recovered?.frame?.frameId} status=${camera?.lastStatus}")
                camera?.close()
                activity.finish()
            }
        }
    }

    @Test fun cameraVideoFixtureRecognizesReturnAfterFullCover() {
        val fixtureSha = InstrumentationRegistry.getArguments().getString("neoBoardCameraVideo")
        assumeTrue("Explicit virtual-camera reference recovery video required", fixtureSha != null)
        assertTrue(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val digest = checkNotNull(fixtureSha)
        assertTrue(digest.matches(Regex("[0-9a-f]{64}")))
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        var camera: CameraController? = null
        var addition: BoardImageChangeObservation? = null
        var covered: FramePacket? = null
        var recovery: BoardImageChangeObservation? = null
        var lastGeometryRevision: Long? = null
        var lastObservation: Pair<Long, BoardImageChangeState>? = null
        try {
            UiTestWait.home(instrumentation, { activity }, { views(activity.window.decorView) })
            instrumentation.runOnMainSync {
                val preview = PreviewView(activity)
                activity.setContentView(preview)
                camera = CameraController(activity).also { controller ->
                    controller.boardCallback = { observation ->
                        val revision = controller.lastLiveCalibration?.revision
                        if (revision != lastGeometryRevision) {
                            Log.i("NeoFrameTest", "reference recovery geometry frame=${observation?.frame?.frameId} " +
                                "timestampNs=${observation?.frame?.timestampNs} revision=$revision")
                            lastGeometryRevision = revision
                        }
                        if (addition != null && covered == null && observation?.state == BoardCandidateState.NO_COLOR_PATTERN &&
                            controller.lastLiveCalibration == null) {
                            assertNull(controller.lastImageChange)
                            covered = observation.frame
                            Log.i("NeoFrameTest", "reference recovery cover frame=${observation.frame.frameId}")
                        }
                    }
                    controller.imageChangeCallback = { change ->
                        val observed = change.calibrationRevision to change.state
                        if (observed != lastObservation || change.referenceRecheck != null) {
                            Log.i("NeoFrameTest", "reference recovery image frame=${change.frameId} timestampNs=${change.timestampNs} " +
                                "revision=${change.calibrationRevision} state=${change.state} recheck=${change.referenceRecheck}")
                            lastObservation = observed
                        }
                        if (addition == null && change.addedRegions.isNotEmpty()) {
                            addition = change
                            Log.i("NeoFrameTest", "reference recovery addition frame=${change.frameId} revision=${change.calibrationRevision}")
                        }
                        if (covered != null && change.state == BoardImageChangeState.RETURNED_TO_REFERENCE &&
                            recovery == null) {
                            recovery = change
                            Log.i("NeoFrameTest", "reference recovery return frame=${change.frameId} revision=${change.calibrationRevision}")
                        }
                    }
                    controller.bind(activity, preview)
                }
            }
            UiTestWait.until(instrumentation, "confirmed image change, full cover and return after fresh geometry", 34_000) {
                recovery != null
            }
            instrumentation.runOnMainSync {
                val before = checkNotNull(addition)
                val missing = checkNotNull(covered)
                val after = checkNotNull(recovery)
                assertTrue(before.frameId < missing.frameId && missing.frameId < after.frameId)
                assertTrue(after.calibrationRevision > before.calibrationRevision)
                assertEquals(before.addedRegions, after.removedRegions)
                assertTrue(after.addedRegions.isEmpty())
                Log.i("NeoFrameTest", "reference recovery proof=$digest removed=${after.removedRegions.size}")
            }
            instrumentation.sendStatus(2, Bundle().apply { putString("neoLiveCameraProof", digest) })
        } finally {
            instrumentation.runOnMainSync {
                Log.i("NeoFrameTest", "reference recovery exit addition=${addition?.frameId} cover=${covered?.frameId} " +
                    "return=${recovery?.frameId} stableRevision=${camera?.lastLiveCalibration?.revision}")
                camera?.close()
                activity.finish()
            }
        }
    }

    @Test fun cameraVideoFixtureDistinguishesAddedAndRemovedImageRegions() {
        val fixtureSha = InstrumentationRegistry.getArguments().getString("neoBoardCameraVideo")
        assumeTrue("Explicit virtual-camera regional change video required", fixtureSha != null)
        assertTrue(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val digest = checkNotNull(fixtureSha)
        assertTrue(digest.matches(Regex("[0-9a-f]{64}")))
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        val changes = mutableListOf<BoardImageChangeObservation>()
        var camera: CameraController? = null
        var previousState: BoardImageChangeState? = null
        try {
            UiTestWait.home(instrumentation, { activity }, { views(activity.window.decorView) })
            instrumentation.runOnMainSync {
                val preview = PreviewView(activity)
                activity.setContentView(preview)
                camera = CameraController(activity).also { controller ->
                    controller.imageChangeCallback = { change ->
                        if (change.state != previousState) {
                            Log.i("NeoFrameTest", "regional video frame=${change.frameId} " +
                                "revision=${change.calibrationRevision} state=${change.state} regions=${change.regions.size}")
                            previousState = change.state
                        }
                        if (changes.size < 4 &&
                            (change.addedRegions.isNotEmpty() || change.removedRegions.isNotEmpty())) {
                            changes += change
                            Log.i("NeoFrameTest", "regional change frame=${change.frameId} revision=${change.calibrationRevision} " +
                                "state=${change.state} count=${change.regions.size} added=${change.addedRegions} removed=${change.removedRegions}")
                        }
                    }
                    controller.bind(activity, preview)
                }
            }
            UiTestWait.until(instrumentation, "two added regions and their separate removal from the live board image", 45_000) {
                changes.size == 4
            }
            instrumentation.runOnMainSync {
                assertEquals(1, changes.map { it.calibrationRevision }.distinct().size)
                assertTrue(changes.zipWithNext().all { (earlier, later) -> earlier.frameId < later.frameId })
                assertEquals(listOf(1, 2, 1, 0), changes.map { it.regions.size })
                assertEquals(listOf(1, 1, 0, 0), changes.map { it.addedRegions.size })
                assertEquals(listOf(0, 0, 1, 1), changes.map { it.removedRegions.size })
                assertEquals(BoardImageChangeState.RETURNED_TO_REFERENCE, changes.last().state)
                fun assertSameLocation(added: BoardChangeRegion, removed: BoardChangeRegion) {
                    assertTrue(abs((added.left + added.right) - (removed.left + removed.right)) <= 8)
                    assertTrue(abs((added.top + added.bottom) - (removed.top + removed.bottom)) <= 8)
                }
                assertSameLocation(changes[0].addedRegions.single(), changes[2].removedRegions.single())
                assertSameLocation(changes[1].addedRegions.single(), changes[3].removedRegions.single())
                Log.i("NeoFrameTest", "regional video proof=$digest revisions=1 events=${changes.size}")
            }
            instrumentation.sendStatus(2, Bundle().apply { putString("neoLiveCameraProof", digest) })
        } finally {
            instrumentation.runOnMainSync {
                Log.i("NeoFrameTest", "regional video test exit changes=${changes.size} status=${camera?.lastStatus}")
                camera?.close()
                activity.finish()
            }
        }
    }

    @Test fun cameraVideoFixtureObservesShortRegionalPulses() {
        val fixtureSha = InstrumentationRegistry.getArguments().getString("neoBoardCameraVideo")
        assumeTrue("Explicit virtual-camera short pulse video required", fixtureSha != null)
        assertTrue(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val digest = checkNotNull(fixtureSha)
        assertTrue(digest.matches(Regex("[0-9a-f]{64}")))
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        var camera: CameraController? = null
        val events = mutableListOf<BoardImageChangeObservation>()
        val sampleTimes = mutableListOf<Long>()
        try {
            UiTestWait.home(instrumentation, { activity }, { views(activity.window.decorView) })
            instrumentation.runOnMainSync {
                val preview = PreviewView(activity)
                activity.setContentView(preview)
                camera = CameraController(activity).also { controller ->
                    controller.timingDiagnostics = true
                    Log.i("NeoFrameTiming", "bindRequestedNs=${android.os.SystemClock.elapsedRealtimeNanos()}")
                    controller.statusCallback = { status ->
                        Log.i("NeoFrameTest", "short pulse camera status=$status")
                    }
                    controller.boardCallback = { board ->
                        Log.i("NeoFrameTest", "short pulse geometry frame=${board?.frame?.frameId} " +
                            "timestampNs=${board?.frame?.timestampNs} state=${board?.state} " +
                            "revision=${controller.lastLiveCalibration?.revision}")
                    }
                    controller.imageChangeCallback = { change ->
                        if (sampleTimes.isEmpty() || change.state == BoardImageChangeState.BASELINE) {
                            Log.i("NeoFrameTest", "short pulse sample frame=${change.frameId} timestampNs=${change.timestampNs} " +
                                "revision=${change.calibrationRevision} state=${change.state}")
                        }
                        sampleTimes += change.timestampNs
                        if (change.addedRegions.isNotEmpty() || change.removedRegions.isNotEmpty()) {
                            events += change
                            Log.i("NeoFrameTest", "short pulse frame=${change.frameId} timestampNs=${change.timestampNs} " +
                                "revision=${change.calibrationRevision} state=${change.state} " +
                                "added=${change.addedRegions} removed=${change.removedRegions}")
                        }
                    }
                    controller.bind(activity, preview)
                }
            }
            UiTestWait.until(instrumentation, "two complete short optical pulses", 23_000) {
                events.count { it.state == BoardImageChangeState.RETURNED_TO_REFERENCE } >= 2
            }
            instrumentation.runOnMainSync {
                val additions = events.filter { it.addedRegions.isNotEmpty() }
                val removals = events.filter { it.removedRegions.isNotEmpty() }
                assertTrue(additions.size >= 2 && removals.size >= 2)
                assertEquals(1, events.map { it.calibrationRevision }.distinct().size)
                assertTrue(events.zipWithNext().all { (a, b) -> a.frameId < b.frameId })
                assertTrue(additions.all { it.addedRegions.single().left in 124..143 && it.addedRegions.single().top in 71..89 })
                val gaps = sampleTimes.zipWithNext { first, next -> next - first }.sorted()
                assertTrue("Live luma samples must be ordered and sufficiently frequent", gaps.size >= 60 && gaps.first() > 0)
                val medianGap = gaps[gaps.size / 2]
                val p95 = gaps[(gaps.lastIndex * .95).toInt()]
                assertTrue("Median luma sample gap exceeded 120 ms", medianGap <= 120_000_000)
                Log.i("NeoFrameTest", "short pulse proof=$digest additions=${additions.size} removals=${removals.size} " +
                    "samples=${sampleTimes.size} medianGapNs=$medianGap p95GapNs=$p95")
            }
            instrumentation.sendStatus(2, Bundle().apply { putString("neoLiveCameraProof", digest) })
        } finally {
            instrumentation.runOnMainSync {
                Log.i("NeoFrameTest", "short pulse exit events=${events.size} samples=${sampleTimes.size} status=${camera?.lastStatus}")
                camera?.close()
                activity.finish()
            }
        }
    }
}
