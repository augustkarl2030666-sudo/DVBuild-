package de.dartvision.neo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.View
import androidx.annotation.MainThread
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnAttach
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import de.dartvision.neo.domain.*
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/** A Vision-only frame source. ARCore needs a separate camera adapter; never start both. */
class CameraController(private val context:Context) {
    private val executor=Executors.newSingleThreadExecutor()
    private val main=ContextCompat.getMainExecutor(context)
    private val frames=FrameSequence()
    private var provider:ProcessCameraProvider?=null
    private var camera:Camera?=null
    private var analysis:ImageAnalysis?=null
    private var previewUseCase:Preview?=null
    private data class ViewConfig(val width:Int,val height:Int,val rotation:Int,val direction:Int)
    private var boundViewConfig:ViewConfig?=null
    private var observedPreview:PreviewView?=null
    private var layoutListener:View.OnLayoutChangeListener?=null
    private var zoomObserver:Observer<ZoomState>?=null
    private var bindQueued=false
    private var lastMean:Double?=null
    private var sampleGeneration=-1L
    private var samples=0
    @Volatile internal var timingDiagnostics = false
    @Volatile private var binding=0L
    @Volatile private var closed=false
    @Volatile private var cameraId:String?=null
    @Volatile private var observedZoom:Double?=null
    @Volatile private var zoomPending=false
    @Volatile private var torchPending=false
    @Volatile private var revealPreviewAfterZoom = false
    private val zoomMemory=CameraZoomMemory()
    private var zoomRequest=0L
    private var torchRequest=0L
    private var lastFocusMs: Long? = null
    private var focusedBoard = false
    internal var automaticFramingEnabled = false
    private var framingEvaluated = false
    var zoomRatio=1f;private set
    var torch=false;private set
    var lastStatus:String="Kamera wird gestartet";private set
    var statusCallback:((String)->Unit)?=null
    var guideQualityCallback:((GuideQuality)->Unit)?=null
    var zoomCallback:((Double?)->Unit)?=null
    private var displayedZoomGeneration = -1L
    var frameCallback:((FramePacket)->Unit)?=null
    var lastFrame:FramePacket?=null;private set
    private val boardDetector=BoardCandidateDetector()
    var boardCallback:((BoardObservation?)->Unit)?=null
    var lastBoardObservation:BoardObservation?=null;private set
    private val calibrationTracker = LiveCalibrationTracker()
    private var acquisitionLogGeneration = -1L
    private var lastAcquisitionLogNs = 0L
    private val acquisitionReasons = sortedMapOf<String, Int>()
    private val calibrationTimeout = Handler(Looper.getMainLooper())
    @Volatile var lastLiveCalibration: LiveBoardCalibration? = null
        private set
    private val imageChangeTracker = BoardImageChangeTracker()
    private val boardRegistrationGuard = BoardRegistrationGuard()
    private data class ShakeRecheck(
        val lease: LiveBoardCalibration, val startedNs: Long, val observation: BoardObservation?,
        val guideQuality: GuideQuality, val confirmed: Int = 0,
    )
    @Volatile private var shakeRecheck: ShakeRecheck? = null
    private var lumaSampler: Pair<ImageBoardCalibration, BoardLumaSampler?>? = null
    private var referenceSampler: Pair<ImageBoardCalibration, BoardLumaSampler?>? = null
    private data class LumaReadings(val current: BoardLumaSample, val fixedReference: BoardLumaSample?)
    private data class LumaSnapshot(val bytes: ByteBuffer, val rowStride: Int, val pixelStride: Int)
    var lastImageChange: BoardImageChangeObservation? = null
        private set
    var imageChangeCallback: ((BoardImageChangeObservation) -> Unit)? = null
    private val expireCalibration = Runnable {
        if (lastLiveCalibration != null) pauseExpiredFrame()
    }
    private val expireShakeRecheck = Runnable {
        if (shakeRecheck != null) requireNewBoardMeasurement()
    }
    private val expireGuideQuality = Runnable {
        if (lastLiveCalibration == null) publishGuideQuality(GuideQuality.UNKNOWN)
    }
    private var lastGuideQuality = GuideQuality.UNKNOWN
    private fun remainingFrameMillis(receivedNs: Long): Long? =
        remainingProcessingMillis(receivedNs, SystemClock.elapsedRealtimeNanos(), LiveCalibrationTracker.MAX_GAP_NS)
    private fun pauseExpiredFrame() {
        if (lastLiveCalibration != null) Log.d("NeoCalibration", "paused: frame freshness expired")
        lastFrame = null
        invalidateBoard(preserveImageReference = true)
        publishStatus("Die Kamera sucht die Scheibe erneut.")
    }
    private fun logAcquisition(frame: FramePacket, receivedNs: Long, reason: String) {
        if (acquisitionLogGeneration != frame.generationId) {
            acquisitionLogGeneration = frame.generationId
            acquisitionReasons.clear()
            lastAcquisitionLogNs = 0L
        }
        acquisitionReasons[reason] = (acquisitionReasons[reason] ?: 0) + 1
        if (receivedNs - lastAcquisitionLogNs < 2_000_000_000L) return
        Log.d("NeoCalibration", "acquiring: generation=${frame.generationId} frame=${frame.frameId} reasons=$acquisitionReasons")
        acquisitionReasons.clear()
        lastAcquisitionLogNs = receivedNs
    }
    private fun publishGuideQuality(quality: GuideQuality) {
        if (quality == lastGuideQuality) return
        lastGuideQuality = quality
        guideQualityCallback?.invoke(quality)
    }
    private fun invalidateBoard(preserveImageReference: Boolean = false) {
        calibrationTimeout.removeCallbacks(expireCalibration)
        calibrationTimeout.removeCallbacks(expireGuideQuality)
        clearShakeRecheck()
        publishGuideQuality(GuideQuality.UNKNOWN)
        calibrationTracker.invalidate()
        lastLiveCalibration = null
        if (preserveImageReference) imageChangeTracker.suspendUntilRecalibrated()
        else imageChangeTracker.invalidate()
        boardRegistrationGuard.invalidate()
        lastImageChange = null
        lastBoardObservation = null
        boardCallback?.invoke(null)
    }
    private fun clearShakeRecheck() {
        shakeRecheck = null
        calibrationTimeout.removeCallbacks(expireShakeRecheck)
    }
    private fun requireNewBoardMeasurement() {
        invalidateBoard(preserveImageReference = true)
        lastFocusMs = null
        focusedBoard = false
        publishStatus("Die Kamera richtet sich neu aus. Halte das Handy ruhig.")
    }
    private data class CaptureRequest(val generation:Long,val callback:(Result<DiagnosticImage>)->Unit)
    private val captureRequest=AtomicReference<CaptureRequest?>(null)
    private class SequenceRequest(val generation: Long, val callback: (Result<List<DiagnosticImage>>) -> Unit) {
        // Only the analysis executor owns the copied images until completion.
        val images = ArrayList<DiagnosticImage>(DiagnosticSequence.FRAME_COUNT)
        fun recycle() {
            images.forEach { it.bitmap.recycle() }
            images.clear()
        }
    }
    private val sequenceRequest = AtomicReference<SequenceRequest?>(null)
    private val captureTimeout=Handler(Looper.getMainLooper())
    @MainThread
    fun captureOnce(callback:(Result<DiagnosticImage>)->Unit){
        val generation=frames.current()
        if(closed||camera==null||generation==null||zoomPending||torchPending){callback(Result.failure(IllegalStateException("Camera not ready")));return}
        val request=CaptureRequest(generation,callback)
        if(sequenceRequest.get()!=null||!captureRequest.compareAndSet(null,request)){callback(Result.failure(IllegalStateException("Capture already pending")));return}
        captureTimeout.postDelayed({if(captureRequest.compareAndSet(request,null))request.callback(Result.failure(IllegalStateException("No frame received")))},5000)
    }

    @MainThread
    fun captureDiagnosticSequence(callback: (Result<List<DiagnosticImage>>) -> Unit) {
        if (closed || camera == null || frames.current() == null || zoomPending || torchPending) {
            callback(Result.failure(IllegalStateException("Camera not ready")))
            return
        }
        if (captureRequest.get() != null || sequenceRequest.get() != null) {
            callback(Result.failure(IllegalStateException("Capture already pending")))
            return
        }
        val request = SequenceRequest(frames.begin(), callback)
        sequenceRequest.set(request)
        lastFrame = null
        invalidateBoard()
        publishStatus("Lokale Diagnose-Bildfolge läuft")
        captureTimeout.postDelayed({ cancelSequence(request, "Camera sequence timed out") }, 6500)
    }

    @MainThread
    fun cancelDiagnosticSequence() {
        sequenceRequest.get()?.let { cancelSequence(it, "Camera sequence cancelled") }
    }

    private fun cancelSequence(request: SequenceRequest, reason: String) {
        if (!sequenceRequest.compareAndSet(request, null)) return
        executor.execute(request::recycle)
        request.callback(Result.failure(IllegalStateException(reason)))
    }

    private fun finishSequence(
        request: SequenceRequest, error: Exception?, afterClose: ((() -> Unit) -> Unit),
    ) {
        if (!sequenceRequest.compareAndSet(request, null)) return
        val images = if (error == null) request.images.toList() else emptyList()
        if (error == null) request.images.clear() else request.recycle()
        afterClose {
            when {
                error != null -> request.callback(Result.failure(error))
                frames.isCurrent(request.generation) -> request.callback(Result.success(images))
                else -> {
                    images.forEach { it.bitmap.recycle() }
                    request.callback(Result.failure(IllegalStateException("Camera sequence configuration changed")))
                }
            }
        }
    }

    private fun collectSequenceFrame(
        request: SequenceRequest, image: ImageProxy, generation: Long, afterClose: ((() -> Unit) -> Unit),
    ) {
        try {
            val id = cameraId ?: return
            val geometry = frameGeometry(image)
            check(request.generation == generation && DiagnosticSequence.supports(geometry)) { "Camera sequence configuration unsupported" }
            val packet = frames.packet(generation, id, image.imageInfo.timestamp, geometry, observedZoom) ?: return
            check(request.generation == packet.generationId) { "Camera sequence configuration changed" }
            request.images.lastOrNull()?.let { previous ->
                when (DiagnosticSequence.spacing(previous.frame, packet)) {
                    DiagnosticSequence.Spacing.EARLY -> return
                    DiagnosticSequence.Spacing.INVALID -> error("Camera sequence lost continuity")
                    DiagnosticSequence.Spacing.ACCEPT -> Unit
                }
            }
            val bitmap = image.toBitmap()
            val captured = DiagnosticImage(bitmap, packet)
            try {
                captured.validate()
            } catch (error: Exception) {
                bitmap.recycle()
                throw error
            }
            request.images += captured
            if (request.images.size == DiagnosticSequence.FRAME_COUNT) finishSequence(request, null, afterClose)
        } catch (error: Exception) {
            finishSequence(request, error, afterClose)
        }
    }
    private fun viewConfig(preview:PreviewView):ViewConfig? {
        if(!preview.isAttachedToWindow||preview.width<=0||preview.height<=0)return null
        val rotation=preview.display?.rotation?:return null
        return ViewConfig(preview.width,preview.height,rotation,preview.layoutDirection)
    }
    @androidx.annotation.OptIn(markerClass=[ExperimentalCamera2Interop::class])
    fun bind(owner:LifecycleOwner, preview:PreviewView) {
        stop(preserveZoom = true)
        if(closed)return
        preview.scaleType=PreviewView.ScaleType.FIT_CENTER
        preview.implementationMode=PreviewView.ImplementationMode.COMPATIBLE
        preview.alpha = if (zoomMemory.hasTarget) 0f else 1f
        val request=binding
        val generation=frames.begin()
        postStatus(generation,if (zoomMemory.hasTarget) "Dein Bildausschnitt wird übernommen …" else "Kamera wird gestartet …")
        executor.execute {
            if (!closed && request == binding) {
                val started = if (timingDiagnostics) SystemClock.elapsedRealtimeNanos() else 0L
                val ready = boardDetector.prepare()
                if (started != 0L) Log.i("NeoFrameTiming",
                    "detectorInitStartNs=$started detectorInitEndNs=${SystemClock.elapsedRealtimeNanos()} ready=$ready")
            }
        }
        observedPreview=preview
        layoutListener=View.OnLayoutChangeListener{_,_,_,_,_,_,_,_,_->
            if(request==binding&&!closed){
                val config=viewConfig(preview)
                if(boundViewConfig!=null&&config!=boundViewConfig)bind(owner,preview)
                else if(boundViewConfig==null&&config!=null)scheduleMeasuredBind(owner,preview,request)
            }
        }.also{preview.addOnLayoutChangeListener(it)}
        preview.doOnAttach{scheduleMeasuredBind(owner,preview,request)}
    }
    private fun scheduleMeasuredBind(owner:LifecycleOwner,preview:PreviewView,request:Long){
        if(closed||request!=binding||bindQueued||boundViewConfig!=null)return
        bindQueued=true
        // A resize listener can run inside onLayout; wait until that traversal has completed.
        preview.post{
            if(closed||request!=binding)return@post
            if(viewConfig(preview)==null){bindQueued=false;return@post}
            bindMeasured(owner,preview,request)
        }
    }
    @androidx.annotation.OptIn(markerClass=[ExperimentalCamera2Interop::class])
    private fun bindMeasured(owner:LifecycleOwner,preview:PreviewView,request:Long){
        val pending=ProcessCameraProvider.getInstance(context)
        pending.addListener({
            try {
                if(closed||request!=binding)return@addListener
                val config=viewConfig(preview)?:return@addListener
                val viewPort=preview.viewPort?:return@addListener
                val p=pending.get();provider=p
                val view=Preview.Builder().setTargetRotation(config.rotation).build().also {it.setSurfaceProvider(preview.surfaceProvider)}
                val resolution = ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(Size(960, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                ).build()
                val analyzer=ImageAnalysis.Builder().setResolutionSelector(resolution)
                    .setTargetRotation(config.rotation)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                previewUseCase=view;analysis=analyzer
                val group=UseCaseGroup.Builder().setViewPort(viewPort).addUseCase(view).addUseCase(analyzer).build()
                val bound=p.bindToLifecycle(owner,CameraSelector.DEFAULT_BACK_CAMERA,group)
                boundViewConfig=config
                camera=bound
                cameraId=Camera2CameraInfo.from(bound.cameraInfo).cameraId
                observedZoom=bound.cameraInfo.zoomState.value?.zoomRatio?.toDouble()
                zoomRatio=observedZoom?.toFloat()?:1f;torch=false
                zoomObserver = Observer<ZoomState> { state ->
                    if (state != null && request == binding && !zoomPending) {
                        val ratio = state.zoomRatio.toDouble()
                        if (observedZoom != ratio) {
                            cameraId?.let { zoomMemory.observedChange(it, state.zoomRatio) }
                            observedZoom = ratio
                            zoomRatio = state.zoomRatio
                            frames.begin()
                            cancelDiagnosticSequence()
                            lastFrame = null
                            invalidateBoard()
                        }
                    }
                }.also { bound.cameraInfo.zoomState.observe(owner, it) }
                val zoomState=bound.cameraInfo.zoomState.value
                val restore=zoomState?.let { zoomMemory.restoreTarget(checkNotNull(cameraId), it.minZoomRatio, it.maxZoomRatio) }
                if(restore!=null)requestZoom(bound, restore, restoring = true)
                else {
                    zoomMemory.clear()
                    preview.alpha = 1f
                }
                analyzer.setAnalyzer(executor) {image ->
                    var afterClose:(()->Unit)?=null
                    try {
                        if(!closed&&request==binding)analyze(image,owner,preview){afterClose=it}
                    } catch(e:Exception){
                        if(request==binding)frames.current()?.let{postStatus(it,"Kameradaten nicht auswertbar – Bildprüfung pausiert", clearBoard = true)}
                    } finally {image.close();afterClose?.let{main.execute(it)}}
                }
            } catch (e:Exception){
                if(request==binding) {
                    preview.alpha = 1f
                    Log.w("DartVisionNEO", "Camera binding failed", e)
                    frames.current()?.let{postStatus(it,"Kamera nicht verfügbar. Öffne die Kameraansicht erneut.")}
                }
            }
            finally{if(request==binding)bindQueued=false}
        },main)
    }
    private fun frameGeometry(image: ImageProxy): FrameGeometry {
        val crop = image.cropRect
        return FrameGeometry(image.width, image.height, FrameCrop(crop.left, crop.top, crop.right, crop.bottom), image.imageInfo.rotationDegrees)
    }

    private fun analyze(image:ImageProxy,owner:LifecycleOwner,preview:PreviewView,afterClose:((()->Unit)->Unit)){
        val receivedNs=SystemClock.elapsedRealtimeNanos()
        val generation=frames.current()?:return
        if(zoomPending||torchPending)return
        if (revealPreviewAfterZoom) {
            main.execute {
                if (frames.isCurrent(generation) && revealPreviewAfterZoom && observedPreview === preview) {
                    preview.alpha = 1f
                    revealPreviewAfterZoom = false
                }
            }
        }
        sequenceRequest.get()?.let {
            collectSequenceFrame(it, image, generation, afterClose)
            return
        }
        if (displayedZoomGeneration != generation) {
            displayedZoomGeneration = generation
            val applied = observedZoom
            main.execute { if (frames.isCurrent(generation)) zoomCallback?.invoke(applied) }
        }
        captureRequest.getAndSet(null)?.let { request ->
            val captured = runCatching {
                check(request.generation == generation)
                val packet = checkNotNull(frames.packet(generation, checkNotNull(cameraId),
                    image.imageInfo.timestamp, frameGeometry(image), observedZoom))
                DiagnosticImage(image.toBitmap(), packet)
            }
            afterClose {
                if (frames.isCurrent(generation)) request.callback(captured)
                else {
                    captured.getOrNull()?.bitmap?.recycle()
                    request.callback(Result.failure(IllegalStateException("Capture stopped")))
                }
            }
            return
        }
        val profile = timingDiagnostics
        if (profile && samples == 0) Log.i("NeoFrameTiming", "firstFrameNs=$receivedNs")
        samples++
        if (samples % 10 != 0) {
            inspectBetweenGeometryFrames(image, generation, receivedNs, afterClose)
            return
        }
        val id=cameraId?:return
        val geometry=frameGeometry(image)
        val plane=image.planes[0]
        val packet=frames.packet(generation,id,image.imageInfo.timestamp,geometry,observedZoom)?:return
        val stats=LumaStatistics.sample(plane.buffer.duplicate(),plane.rowStride,plane.pixelStride,geometry.crop) ?: run {
            pauseUnreadableFrame(packet.generationId, afterClose)
            return
        }
        val sensorValues=FloatArray(9).also{image.imageInfo.sensorToBufferTransformMatrix.getValues(it)}.map{it.toDouble()}
        var bitmap:Bitmap?=null
        var board=BoardObservation(packet,BoardCandidateState.ENGINE_UNAVAILABLE,emptyList())
        var copyStarted = 0L
        var copyFinished = 0L
        var detectionFinished = 0L
        try {
            if (profile) copyStarted = SystemClock.elapsedRealtimeNanos()
            val copied=image.toBitmap();bitmap=copied
            if (profile) copyFinished = SystemClock.elapsedRealtimeNanos()
            check(copied.width==geometry.width&&copied.height==geometry.height){"Unexpected converted image dimensions"}
            board = if (profile) {
                BoardCandidateDetector().apply {
                    stageTiming = { stage, elapsed ->
                        Log.i("NeoFrameTiming", "frame=${packet.frameId} detectorStage=$stage stageNs=$elapsed")
                    }
                }.detect(copied, packet)
            } else boardDetector.detect(copied, packet)
            if (profile) detectionFinished = SystemClock.elapsedRealtimeNanos()
        }catch(error:Exception){Log.w("DartVisionNEO", "Board analysis failed", error)}
        finally{bitmap?.recycle()}
        if(sampleGeneration!=packet.generationId){lastMean=null;sampleGeneration=packet.generationId}
        val mean=stats.mean;val variance=stats.variance
        val motion=lastMean?.let{abs(mean-it)}?:0.0
        lastMean=mean
        val imageQuality = GuideImageQuality.measure(mean, variance, motion)
        val observedBoard=board
        val usableGeometry = imageQuality == GuideImageQuality.USABLE
        val measurement = if (usableGeometry) observedBoard.image.calibrationMeasurement else null
        val proposal = (measurement as? BoardCalibrationMeasurement.Complete)?.calibration
        val missingMeasurement = measurement as? BoardCalibrationMeasurement.Missing
        val lease = lastLiveCalibration ?: shakeRecheck?.lease
        val luma = if (usableGeometry && lease != null) {
            readBoardLuma(image, lease, packet)
        } else {
            lumaSampler = null
            null
        }
        // The frame that establishes a calibration has no previous lease.
        // Retain its luma plane until the tracker decides whether to confirm it.
        val confirmationPixels = if (proposal != null && luma == null) {
            val source = plane.buffer.duplicate()
            val bytes = ByteArray(source.remaining())
            source.get(bytes)
            LumaSnapshot(ByteBuffer.wrap(bytes).asReadOnlyBuffer(), plane.rowStride, plane.pixelStride)
        } else null
        val postedNs = if (profile) SystemClock.elapsedRealtimeNanos() else 0L
        main.execute {
            if (profile) {
                val arrival = SystemClock.elapsedRealtimeNanos()
                Log.i("NeoFrameTiming", "frame=${packet.frameId} captureNs=${packet.timestampNs} " +
                    "receiveNs=$receivedNs copyStartNs=$copyStarted copyEndNs=$copyFinished " +
                    "detectEndNs=$detectionFinished postNs=$postedNs dequeueNs=$arrival")
            }
            if(frames.isCurrent(packet.generationId) && sequenceRequest.get() == null){
                if (remainingFrameMillis(receivedNs) == null) { pauseExpiredFrame(); return@execute }
                val config=boundViewConfig?:return@execute
                if(viewConfig(preview)!=config){bind(owner,preview);return@execute}
                val target=preview.sensorToViewTransform?.let{matrix->FloatArray(9).also{matrix.getValues(it)}.map{it.toDouble()}}
                val projection=target?.let{PreviewProjection.fromSensorMatrices(sensorValues,it,geometry,config.width,config.height,packet.generationId)}
                val mapped=packet.copy(previewProjection=projection)
                lastFrame=mapped;frameCallback?.invoke(mapped)
                if(frames.isCurrent(packet.generationId) && sequenceRequest.get() == null){
                    if (remainingFrameMillis(receivedNs) == null) { pauseExpiredFrame(); return@execute }
                    val mappedBoard=BoardObservation(mapped,observedBoard.state,observedBoard.candidates)
                    val registration = luma?.current?.let(boardRegistrationGuard::check)
                    if (shakeRecheck != null) {
                        if (consumeShakeRecheck(mapped, registration, luma, receivedNs)) return@execute
                    }
                    val partial = if (proposal == null && usableGeometry) mappedBoard.image else null
                    val stable = calibrationTracker.observe(mapped, proposal, registration, partial = partial) { reason ->
                        Log.d("NeoCalibration", "paused: $reason frame=${mapped.frameId} " +
                            "hasLuma=${luma != null} registered=${registration != null}")
                        if (profile) Log.i("NeoFrameTiming", "frame=${mapped.frameId} calibrationLost=$reason " +
                            "candidate=${observedBoard.state} hasProposal=${proposal != null} hasLuma=${luma != null} " +
                            "registered=${registration != null}")
                    }
                    val readings = if (stable == null) null else {
                        luma?.takeIf { it.current.calibrationRevision == stable.revision && it.current.frameId == mapped.frameId }
                            ?: confirmationPixels?.let { readConfirmedBoardLuma(it, stable, mapped) }
                    }
                    if (remainingFrameMillis(receivedNs) == null) { pauseExpiredFrame(); return@execute }
                    if (stable != null && lastLiveCalibration == null) Log.d("NeoCalibration", "confirmed by geometry")
                    lastLiveCalibration = stable
                    if (stable != null && readings != null) {
                        boardRegistrationGuard.remember(readings.current)
                        observeImageChange(readings, stable)
                    } else {
                        imageChangeTracker.suspendUntilRecalibrated()
                        boardRegistrationGuard.invalidate()
                        lastImageChange = null
                    }
                    if (!frames.isCurrent(packet.generationId) || sequenceRequest.get() != null) return@execute
                    val remaining = remainingFrameMillis(receivedNs) ?: run { pauseExpiredFrame(); return@execute }
                    calibrationTimeout.removeCallbacks(expireCalibration)
                    if (stable != null) {
                        calibrationTimeout.postDelayed(expireCalibration, remaining)
                    }
                    val visibleGrid = projection != null && stable?.displayImage?.gridInBuffer?.all { line ->
                        line.all { projection.bufferToView(it, mapped.generationId) != null }
                    } == true
                    val ringGeometry = mappedBoard.candidate?.colorBandGeometry
                    val commonProjection = ringGeometry?.projection?.model != null
                    val numbersSupported = ringGeometry?.numberOrientation?.state == BoardOrientationState.SUPPORTED
                    if (stable == null || !visibleGrid) {
                        val stage = when {
                            !usableGeometry -> "image:${imageQuality.name.lowercase()}"
                            missingMeasurement == BoardCalibrationMeasurement.Missing.CANDIDATE ->
                                "candidate:${observedBoard.state.name.lowercase()}"
                            missingMeasurement != null -> "measurement:${missingMeasurement.name.lowercase()}"
                            stable != null -> "preview_projection_not_visible"
                            else -> "tracking:${calibrationTracker.acquisitionProgress ?: "unconfirmed"}"
                        }
                        logAcquisition(mapped, receivedNs, stage)
                    }
                    if (guideQualityCallback != null) {
                        calibrationTimeout.removeCallbacks(expireGuideQuality)
                        publishGuideQuality(GuideQuality.from(imageQuality, mappedBoard.candidate != null,
                            commonProjection, visibleGrid))
                        // Registered frames renew expireCalibration. A separate UI timeout
                        // must not clear their confirmation between full detector passes.
                        if (stable == null) calibrationTimeout.postDelayed(expireGuideQuality, remaining)
                    }
                    lastBoardObservation=mappedBoard;boardCallback?.invoke(mappedBoard)
                    if (frames.isCurrent(packet.generationId) && sequenceRequest.get() == null) {
                        requestAutomaticFocus(preview, mappedBoard, imageQuality)
                    }
                    if (profile) Log.i("NeoFrameTiming",
                        "frame=${packet.frameId} publishedNs=${SystemClock.elapsedRealtimeNanos()}")
                    // A consumer may stop or reconfigure the camera while handling this packet.
                    if (frames.isCurrent(packet.generationId) && sequenceRequest.get() == null) {
                        publishStatus(GuideInstruction.from(imageQuality, mappedBoard.state, proposal != null,
                            lastLiveCalibration != null, visibleGrid, commonProjection, numbersSupported, missingMeasurement).message)
                        if (stable != null && visibleGrid) {
                            requestAutomaticFraming(stable.displayImage::automaticZoomFactor)
                        } else if (stable == null && imageQuality == GuideImageQuality.USABLE && projection != null) {
                            requestAutomaticFraming(mappedBoard.image::unorientedFramingZoomFactor)
                        }
                    }
                }
            }
        }
    }

    // Do not leave a confirmed overlay active after a current frame cannot be read.
    // Use the existing reference-recovery path; never reuse the invalid frame for scoring.
    private fun pauseUnreadableFrame(generation: Long, afterClose: ((() -> Unit) -> Unit)) {
        afterClose {
            if (frames.isCurrent(generation) && sequenceRequest.get() == null) {
                lastFrame = null
                invalidateBoard(preserveImageReference = true)
                publishStatus("Kamerabild nicht auswertbar – Kalibrierung pausiert")
            }
        }
    }

    private fun inspectBetweenGeometryFrames(image: ImageProxy, generation: Long, receivedNs: Long, afterClose: ((() -> Unit) -> Unit)) {
        val lease = lastLiveCalibration ?: shakeRecheck?.lease ?: return
        val id = cameraId ?: return
        val packet = frames.packet(generation, id, image.imageInfo.timestamp, frameGeometry(image), observedZoom) ?: return
        if (packet.timestampNs - lease.frame.timestampNs > LiveCalibrationTracker.MAX_GAP_NS) {
            // Geometry for a newer frame can already be queued on main.
            // A stale lease cannot authorize a new sample. Let the watchdog
            // expire it if no valid evidence arrives in time.
            if (timingDiagnostics) Log.i("NeoFrameTiming",
                "skippedFrame=${packet.frameId} staleLeaseFrame=${lease.frame.frameId} captureNs=${packet.timestampNs}")
            return
        }
        val sample = readBoardLuma(image, lease, packet) ?: run {
            if (timingDiagnostics) Log.i("NeoFrameTiming",
                "unreadableFrame=${packet.frameId} leaseFrame=${lease.frame.frameId} captureNs=${packet.timestampNs}")
            pauseUnreadableFrame(packet.generationId, afterClose)
            return
        }
        afterClose update@{
            val current = lastLiveCalibration ?: shakeRecheck?.lease ?: return@update
            if (!frames.isCurrent(packet.generationId) || sequenceRequest.get() != null ||
                current.revision != sample.current.calibrationRevision ||
                packet.frameId <= current.frame.frameId || packet.timestampNs <= current.frame.timestampNs) return@update
            if (remainingFrameMillis(receivedNs) == null) { pauseExpiredFrame(); return@update }
            val registration = boardRegistrationGuard.check(sample.current)
            val mapped = packet.copy(previewProjection = current.frame.previewProjection ?: lastBoardObservation?.frame?.previewProjection)
            if (shakeRecheck != null) {
                consumeShakeRecheck(mapped, registration, sample, receivedNs)
                return@update
            }
            val retained = registration?.let { calibrationTracker.observe(mapped, null, it) }
            if (retained == null) {
                shakeRecheck = ShakeRecheck(current, packet.timestampNs, lastBoardObservation, lastGuideQuality)
                Log.d("NeoCalibration", "paused: optical registration needs recheck")
                lastLiveCalibration = null
                lastImageChange = null
                lastBoardObservation = null
                imageChangeTracker.discardUnconfirmedChange()
                calibrationTimeout.removeCallbacks(expireCalibration)
                calibrationTimeout.removeCallbacks(expireGuideQuality)
                publishGuideQuality(GuideQuality.UNKNOWN)
                boardCallback?.invoke(null)
                calibrationTimeout.postDelayed(expireShakeRecheck, LiveBoardCalibration.RECHECK_WINDOW_NS / 1_000_000)
                publishStatus("Bild wackelt. Die Kamera sucht die Scheibe wieder.")
                return@update
            }
            val remaining = remainingFrameMillis(receivedNs) ?: run { pauseExpiredFrame(); return@update }
            lastLiveCalibration = retained
            calibrationTimeout.removeCallbacks(expireCalibration)
            calibrationTimeout.postDelayed(expireCalibration, remaining)
            if (timingDiagnostics) Log.i("NeoFrameTiming",
                "registeredFrame=${packet.frameId} captureNs=${packet.timestampNs} receiveNs=$receivedNs remainingMs=$remaining")
            observeImageChange(sample, retained)
        }
    }

    private fun consumeShakeRecheck(
        frame: FramePacket, registration: BoardRegistrationEvidence?, readings: LumaReadings?, receivedNs: Long,
    ): Boolean {
        val interrupted = shakeRecheck ?: return false
        if (!interrupted.lease.canRecheckAfterShake(frame, interrupted.startedNs)) {
            requireNewBoardMeasurement()
            return false
        }
        if (registration == null || readings == null) {
            shakeRecheck = interrupted.copy(confirmed = 0)
            return true
        }
        if (interrupted.confirmed == 0) {
            shakeRecheck = interrupted.copy(confirmed = 1)
            return true
        }
        val recovered = calibrationTracker.observe(frame, null, registration)
        val remaining = remainingFrameMillis(receivedNs)
        if (recovered == null || remaining == null) {
            requireNewBoardMeasurement()
            return false
        }
        clearShakeRecheck()
        lastLiveCalibration = recovered
        calibrationTimeout.postDelayed(expireCalibration, remaining)
        publishGuideQuality(interrupted.guideQuality)
        Log.d("NeoCalibration", "confirmed by two fresh registered frames")
        interrupted.observation?.let { before ->
            val current = BoardObservation(frame, before.state, before.candidates)
            lastBoardObservation = current
            boardCallback?.invoke(current)
        }
        observeImageChange(readings, recovered)
        publishStatus("Bild wieder ruhig. Die Kamera prüft weiter.")
        return true
    }

    private fun readBoardLuma(image: ImageProxy, lease: LiveBoardCalibration, packet: FramePacket): LumaReadings? {
        if (lumaSampler?.first !== lease.image) {
            lumaSampler = lease.image to BoardLumaSampler.create(lease.image)
        }
        val plane = image.planes[0]
        val current = lumaSampler?.second?.read(
            plane.buffer.duplicate(), plane.rowStride, plane.pixelStride, lease, packet,
        ) ?: return null
        val reference = imageChangeTracker.referenceCalibration
        if (reference == null || reference.image === lease.image) {
            referenceSampler = null
            return LumaReadings(current, null)
        }
        if (referenceSampler?.first !== reference.image) {
            referenceSampler = reference.image to BoardLumaSampler.create(reference.image)
        }
        val fixed = referenceSampler?.second?.readReference(
            plane.buffer.duplicate(), plane.rowStride, plane.pixelStride, reference, lease, packet,
        )
        return LumaReadings(current, fixed)
    }

    private fun readConfirmedBoardLuma(
        pixels: LumaSnapshot, calibration: LiveBoardCalibration, frame: FramePacket,
    ): LumaReadings? {
        val current = BoardLumaSampler.create(calibration.image)?.readConfirmedFrame(
            pixels.bytes, pixels.rowStride, pixels.pixelStride, calibration, frame,
        ) ?: return null
        val anchor = imageChangeTracker.referenceCalibration
        val fixed = if (anchor != null && anchor.image !== calibration.image) {
            BoardLumaSampler.create(anchor.image)?.readConfirmedFrame(
                pixels.bytes, pixels.rowStride, pixels.pixelStride, calibration, frame, reference = anchor,
            )
        } else null
        return LumaReadings(current, fixed)
    }

    private fun observeImageChange(sample: LumaReadings, calibration: LiveBoardCalibration) {
        val change = imageChangeTracker.observe(sample.current, calibration, sample.fixedReference) ?: return
        lastImageChange = change
        imageChangeCallback?.invoke(change)
    }

    private fun publishStatus(value:String){
        if(lastStatus==value)return
        lastStatus=value
        statusCallback?.invoke(value)
    }
    private fun postStatus(generation:Long,value:String,clearBoard:Boolean=false){
        main.execute {
            if (frames.isCurrent(generation)) {
                if (clearBoard) invalidateBoard()
                publishStatus(value)
            }
        }
    }
    fun setZoom(delta:Float){
        if(!delta.isFinite())return
        val c=camera?:return
        val state=c.cameraInfo.zoomState.value?:return
        framingEvaluated = true
        val base = cameraId?.let(zoomMemory::latestRequest) ?: state.zoomRatio
        val target=(base+delta).coerceIn(state.minZoomRatio,state.maxZoomRatio)
        if(target==base)return
        requestZoom(c,target)
    }
    private fun requestAutomaticFraming(zoomFactor: () -> Double?) {
        if (!automaticFramingEnabled || framingEvaluated || zoomPending || torchPending) return
        val bound = camera ?: return
        val state = bound.cameraInfo.zoomState.value ?: return
        val factor = zoomFactor() ?: return
        val target = (state.zoomRatio * factor).toFloat().coerceAtMost(state.maxZoomRatio)
        if (target > state.zoomRatio * 1.05f) {
            framingEvaluated = true
            requestZoom(bound, target)
        }
    }
    private fun requestZoom(c:Camera,target:Float,restoring:Boolean=false){
        val id=cameraId?:return
        val request=++zoomRequest;val bound=binding
        zoomMemory.rememberRequest(id, target)
        zoomPending=true;lastFrame=null;invalidateBoard()
        lastFocusMs = null
        focusedBoard = false
        val generation=frames.begin()
        cancelDiagnosticSequence()
        postStatus(generation,if(restoring) "Dein Bildausschnitt wird übernommen …" else "Zoom wird angepasst …")
        try {
            val operation=c.cameraControl.setZoomRatio(target)
            operation.addListener({
                if(bound!=binding||request!=zoomRequest||camera!==c)return@addListener
                val actual=c.cameraInfo.zoomState.value?.zoomRatio
                val confirmed=try {
                    operation.get()
                    zoomMemory.confirm(id,target,actual)
                }catch(e:Exception){zoomMemory.clear();false}
                observedZoom=actual?.toDouble()
                zoomRatio=actual?:zoomRatio
                val next=frames.begin()
                zoomPending=false
                revealPreviewAfterZoom = observedPreview?.alpha == 0f
                postStatus(next,if(confirmed) {
                    "Halte das Handy ruhig. Die Kamera prüft die Scheibe."
                }else "Der Zoom wurde nicht übernommen. Richte die Kamera erneut aus.")
            },main)
        }catch(e:Exception){
            zoomMemory.clear()
            observedZoom=c.cameraInfo.zoomState.value?.zoomRatio?.toDouble()
            zoomRatio=observedZoom?.toFloat()?:zoomRatio
            val next=frames.begin()
            zoomPending=false
            revealPreviewAfterZoom = observedPreview?.alpha == 0f
            postStatus(next,"Der Zoom wurde nicht übernommen. Richte die Kamera erneut aus.")
        }
    }

    private fun requestAutomaticFocus(preview: PreviewView, board: BoardObservation, quality: GuideImageQuality) {
        val bound = camera ?: return
        val projection = board.frame.previewProjection ?: return
        if (zoomPending || torchPending || lastLiveCalibration != null ||
            quality !in setOf(GuideImageQuality.USABLE, GuideImageQuality.LOW_DETAIL)) return

        val outline = board.candidate?.outline.orEmpty()
        val center = if (outline.isEmpty()) null else FramePoint(
            (outline.minOf { it.x } + outline.maxOf { it.x }) / 2,
            (outline.minOf { it.y } + outline.maxOf { it.y }) / 2,
        )
        val boardTarget = center?.let { projection.bufferToView(it, board.frame.generationId) }
        val previous = lastFocusMs
        val now = SystemClock.elapsedRealtime()
        if (previous != null && (now - previous < 3_000 ||
                (quality != GuideImageQuality.LOW_DETAIL && (boardTarget == null || focusedBoard)))) return

        val x = boardTarget?.x?.toFloat() ?: preview.width / 2f
        val y = boardTarget?.y?.toFloat() ?: preview.height / 2f
        val point = preview.meteringPointFactory.createPoint(x, y)
        val action = androidx.camera.core.FocusMeteringAction.Builder(point, androidx.camera.core.FocusMeteringAction.FLAG_AF)
            .setAutoCancelDuration(2, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        lastFocusMs = now
        if (!bound.cameraInfo.isFocusMeteringSupported(action)) return
        focusedBoard = boardTarget != null
        val operation = bound.cameraControl.startFocusAndMetering(action)
        operation.addListener({
            if (camera !== bound || closed || !frames.isCurrent(board.frame.generationId)) return@addListener
            val successful = runCatching { operation.get().isFocusSuccessful }.getOrDefault(false)
            Log.d("NeoFocus", "autofocus boardTarget=${boardTarget != null} successful=$successful")
        }, main)
    }
    fun toggleTorch() {
        val c=camera?:return
        if(!c.cameraInfo.hasFlashUnit()) {frames.current()?.let{postStatus(it,"Dieses Gerät unterstützt hier kein Kameralicht")};return}
        val request=++torchRequest;val bound=binding
        val target=c.cameraInfo.torchState.value!=TorchState.ON
        torchPending=true;lastFrame=null;invalidateBoard()
        postStatus(frames.begin(),"Kameralicht wird angepasst – Bildprüfung pausiert")
        cancelDiagnosticSequence()
        try {
            val operation=c.cameraControl.enableTorch(target)
            operation.addListener({
                if(bound!=binding||request!=torchRequest||camera!==c)return@addListener
                torchPending=false;torch=c.cameraInfo.torchState.value==TorchState.ON
                val next=frames.begin()
                try {operation.get();postStatus(next,"Kameralicht angepasst – Bild erneut prüfen")}
                catch(e:Exception){postStatus(next,"Kameralicht konnte nicht angewendet werden")}
            },main)
        }catch(e:Exception){torchPending=false;postStatus(frames.begin(),"Kameralicht konnte nicht angewendet werden")}
    }
    fun stop(preserveZoom:Boolean=false){
        zoomCallback?.invoke(null)
        if(!preserveZoom) {
            zoomMemory.clear()
            framingEvaluated = false
        }
        binding++;zoomRequest++;torchRequest++;frames.stop()
        invalidateBoard()
        cancelDiagnosticSequence()
        captureRequest.getAndSet(null)?.let{it.callback(Result.failure(IllegalStateException("Capture cancelled")))}
        layoutListener?.let{observedPreview?.removeOnLayoutChangeListener(it)}
        layoutListener=null;observedPreview=null;boundViewConfig=null
        bindQueued=false
        revealPreviewAfterZoom = false
        lastFocusMs = null
        focusedBoard = false
        zoomPending=false;torchPending=false;lastFrame=null;cameraId=null;observedZoom=null
        analysis?.clearAnalyzer()
        zoomObserver?.let { camera?.cameraInfo?.zoomState?.removeObserver(it) }
        zoomObserver = null
        camera?.cameraControl?.enableTorch(false)
        val useCases=listOfNotNull(previewUseCase,analysis).toTypedArray()
        if(useCases.isNotEmpty())provider?.unbind(*useCases)
        analysis=null;previewUseCase=null;camera=null;torch=false
        lastStatus=""
    }
    fun close(){if(closed)return;stop();closed=true;frameCallback=null;zoomCallback=null;boardCallback=null;statusCallback=null;guideQualityCallback=null;executor.shutdown()}
}

/** Draws the visual calibration only while the associated camera frame remains current. */
class GuideOverlay(context:Context, private val showPositionTarget: Boolean = true):View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var candidateOutline:List<FramePoint>?=null
    private var calibratedGrid: List<List<FramePoint>>? = null
    private var calibratedBull: FramePoint? = null
    private var projectedTarget: GuideTarget? = null
    fun showObservation(observation:BoardObservation?, stable:LiveBoardCalibration?=null){
        val projection=observation?.frame?.previewProjection
        if (observation == null || projection == null ||
            !(projection.viewWidth == width && projection.viewHeight == height)) {
            candidateOutline=null
            calibratedGrid=null
            calibratedBull=null
            projectedTarget=null
            invalidate()
            return
        }
        projectedTarget=GuideTarget.fromProjection(projection,observation.frame.generationId)
        val candidate=observation.candidate
        val mapped=candidate?.outline?.map{projection.bufferToView(it,observation.frame.generationId)}
        candidateOutline=if(mapped!=null&&mapped.all{it!=null})mapped.filterNotNull()else null
        calibratedGrid = if (stable != null && stable.frame == observation.frame) {
            mapGrid(stable.displayImage.gridInBuffer, projection, observation.frame.generationId)
        } else null
        calibratedBull = if (calibratedGrid != null) stable?.displayImage?.toBuffer(BoardPt(0.0, 0.0))?.let {
            projection.bufferToView(it, observation.frame.generationId)
        } else null
        invalidate()
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh)
        // Pixel coordinates belong to the old preview bounds; wait for fresh evidence.
        if(w!=oldw || h!=oldh)showObservation(null)
    }
    private fun mapGrid(
        grid: List<List<FramePoint>>?, projection: PreviewProjection, generation: Long,
    ): List<List<FramePoint>>? = grid?.map { line ->
        line.map { projection.bufferToView(it, generation) ?: return null }
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        val grid = calibratedGrid
        if (grid == null && !showPositionTarget && candidateOutline == null) return
        paint.style=Paint.Style.STROKE;paint.strokeWidth=NeoStyle.dp(context,2).toFloat()
        // The dashed target is only a positioning aid, never measured board geometry.
        if (grid == null) {
            paint.color=NeoStyle.YELLOW
            if (showPositionTarget) {
                val target=projectedTarget ?: GuideTarget.generic(width,height)
                if (target != null) {
                    val cx=target.centerX.toFloat();val cy=target.centerY.toFloat();val radius=target.radius.toFloat()
                    val cross=minOf(22f,radius/2)
                    paint.pathEffect=android.graphics.DashPathEffect(floatArrayOf(14f,9f),0f)
                    canvas.drawOval(RectF(cx-radius,cy-radius,cx+radius,cy+radius),paint)
                    paint.pathEffect=null
                    canvas.drawLine(cx-cross,cy,cx+cross,cy,paint)
                    canvas.drawLine(cx,cy-cross,cx,cy+cross,paint)
                }
            }
            candidateOutline?.let{points->
                val path=android.graphics.Path();path.moveTo(points[0].x.toFloat(),points[0].y.toFloat())
                points.drop(1).forEach{path.lineTo(it.x.toFloat(),it.y.toFloat())};path.close();canvas.drawPath(path,paint)
            }
        }
        if (grid != null) {
            paint.color = NeoStyle.GREEN
            paint.strokeWidth = NeoStyle.dp(context, 1).toFloat()
            for (points in grid) {
                val path = android.graphics.Path()
                path.moveTo(points[0].x.toFloat(), points[0].y.toFloat())
                points.drop(1).forEach { path.lineTo(it.x.toFloat(), it.y.toFloat()) }
                canvas.drawPath(path, paint)
            }
            calibratedBull?.let { bull ->
                val x = bull.x.toFloat()
                val y = bull.y.toFloat()
                val arm = NeoStyle.dp(context, 8).toFloat()
                canvas.drawLine(x - arm, y, x + arm, y, paint)
                canvas.drawLine(x, y - arm, x, y + arm, paint)
            }
        }
        paint.style=Paint.Style.FILL;paint.textSize=NeoStyle.dp(context,12).toFloat()
        canvas.drawText(when {
            grid != null -> "SCHEIBE AUSGERICHTET"
            candidateOutline != null -> "KALIBRIERUNG LÄUFT"
            else -> "RICHTE DAS HANDY AUS"
        },
            12f,NeoStyle.dp(context,22).toFloat(),paint)
    }
}
