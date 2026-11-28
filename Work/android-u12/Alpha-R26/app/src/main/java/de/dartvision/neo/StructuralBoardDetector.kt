package de.dartvision.neo

import android.graphics.Bitmap
import android.os.SystemClock
import de.dartvision.neo.domain.*
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Grayscale line/sector/ring proposal. Anonymous image structure, never calibration. */
class StructuralBoardDetector(private val diagnostic:((String)->Unit)?=null) {
    private data class CorrectedColors(val classes: ByteArray, val illuminant: BoardIlluminant)
    private data class Seed(
        val outline: List<FramePoint>, val lineCenter: FramePoint, val support: BoardCandidateSupport,
        val fragments: RingFragmentFinder.PairProposal? = null,
    )
    fun detect(bitmap:Bitmap,geometry:FrameGeometry):BoardImageObservation = detect(bitmap, geometry, null)

    internal fun detect(bitmap: Bitmap, geometry: FrameGeometry, rawColors: ByteArray?): BoardImageObservation {
        require(!bitmap.isRecycled&&bitmap.width==geometry.width&&bitmap.height==geometry.height)
        if (!loaded) return BoardImageObservation(geometry, BoardCandidateState.ENGINE_UNAVAILABLE, emptyList())
        val rgba = Mat()
        return try {
            Utils.bitmapToMat(bitmap, rgba)
            detect(rgba, geometry, rawColors)
        } catch (error: Exception) {
            diagnostic?.invoke("structural engine error=${error.javaClass.simpleName}")
            BoardImageObservation(geometry, BoardCandidateState.ENGINE_UNAVAILABLE, emptyList())
        } finally {
            rgba.release()
        }
    }

    internal fun detect(rgba: Mat, geometry: FrameGeometry, rawColors: ByteArray?): BoardImageObservation {
        fun none(state:BoardCandidateState)=BoardImageObservation(geometry,state,emptyList())
        if(!loaded)return none(BoardCandidateState.ENGINE_UNAVAILABLE)
        val mats=mutableListOf<Mat>();fun own(mat:Mat)=mat.also{mats.add(it)}
        try{
            val c=geometry.crop;val region=own(Mat(rgba,Rect(c.left,c.top,c.width,c.height)))
            val factor=min(1.0,320.0/max(c.width,c.height));val w=max(1,(c.width*factor).roundToInt());val h=max(1,(c.height*factor).roundToInt())
            val small=own(Mat());Imgproc.resize(region,small,Size(w.toDouble(),h.toDouble()),0.0,0.0,Imgproc.INTER_AREA)
            val gray=own(Mat());Imgproc.cvtColor(small,gray,Imgproc.COLOR_RGBA2GRAY)
            val blur=own(Mat());Imgproc.GaussianBlur(gray,blur,Size(5.0,5.0),1.2)
            val lines = detectRadialLines(blur) ?: return none(BoardCandidateState.NO_SUPPORTED_RINGS)
            val pixels=ByteArray(w*h);if(blur.get(0,0,pixels)!=pixels.size)return none(BoardCandidateState.ENGINE_UNAVAILABLE)
            val grayPixels by lazy { ByteArray(w * h).takeIf { gray.get(0, 0, it) == it.size } }
            val radial = RadialBoardFinder.find(w, h, pixels, lines, diagnostic)
            val hypotheses = if (radial.isEmpty() && rawColors != null) {
                val centers = RadialBoardFinder.proposeLineCenters(w, h, lines)
                // Multiple plausible line centers belong to the ambiguity path, not this fallback.
                val center = centers.singleOrNull()
                val fragment = center?.let {
                    val started = diagnostic?.let { SystemClock.elapsedRealtimeNanos() }
                    RingFragmentFinder.find(w, h, rawColors, it).also {
                        if (started != null) diagnostic?.invoke("disconnected ring elapsedNs=${SystemClock.elapsedRealtimeNanos() - started}")
                    }
                }
                if (center != null && fragment != null) {
                    diagnostic?.invoke("disconnected ring support=${fragment.support}")
                    listOf(Seed(fragment.outer.outline(), center, fragment.support, fragment))
                } else emptyList()
            } else radial.map { Seed(it.outline, it.lineCenter, it.support) }
            val ridgeSampler by lazy { BoardLumaRidgeSampler(gray, region) }
            fun raw(point:FramePoint)=FramePoint(c.left+(point.x+.5)*c.width/w,c.top+(point.y+.5)*c.height/h)
            fun RingEdgeEstimate.toEvidence(luma: RingLumaRidgeComparison? = null): RingEdgeEvidence {
                val refinedOutline = luma?.brightRefinement?.ellipse?.outline()?.map(::raw).orEmpty()
                return RingEdgeEvidence(ellipse.outline().map(::raw), w, h, fitRayCount, checkRayCount,
                    checkMedianNormalResidualPixels, checkP95NormalResidualPixels, luma, refinedOutline)
            }
            val candidates=hypotheses.map{hypothesis->
                val estimates = if (hypothesis.fragments != null) emptyList() else
                    RingEdgeFinder.find(w,h,pixels,hypothesis.outline,diagnostic)
                    .filter{edge->edge.ellipse.outline().all{geometry.toUpright(raw(it))!=null}}
                val measured = estimates.map { it.toEvidence(ridgeSampler.measure(it.ellipse, refineBright = true)) }
                val proposals = hypothesis.fragments?.let { listOf(it.inner, it.outer) } ?: estimates.mapIndexed { index, edge ->
                    measured[index].lumaRidge?.brightRefinement?.ellipse ?: edge.ellipse
                }
                fun findBands(colors: ByteArray?) = if (colors != null && proposals.size == 2) {
                    proposals.map { ColorBandEdgeFinder.findAroundStructure(w, h, colors, hypothesis.lineCenter, it, diagnostic) }
                } else emptyList()
                val rawBands = findBands(rawColors)
                val correction = if (hypotheses.size == 1 && proposals.size == 2 && rawBands.count { it != null } < 2) {
                    correctedColors(small, hypothesis.lineCenter, proposals.last())
                } else null
                val correctedBands = findBands(correction?.classes)
                val useCorrection = correctedBands.size == 2 && correctedBands.all { it != null }
                val colors = if (useCorrection) correction?.classes else rawColors
                val regularBands = if (useCorrection) correctedBands else rawBands
                val fragment = hypothesis.fragments
                val multiscale = if (fragment != null && regularBands.any { it == null }) {
                    FragmentColorBands.measure(region, w, h, hypothesis.lineCenter, fragment, diagnostic)
                } else null
                val bandEstimates = multiscale?.bands ?: regularBands
                val bands = bandEstimates.mapIndexedNotNull { index, estimate ->
                    estimate?.let {
                        val position = if (index == 0) ColorBandPosition.INNER else ColorBandPosition.OUTER
                        val measurement = when {
                            multiscale != null -> ColorBandMeasurement.MULTISCALE_HSV_MASK_TRANSITIONS
                            useCorrection -> ColorBandMeasurement.ILLUMINANT_CORRECTED_HSV_MASK_TRANSITIONS
                            else -> ColorBandMeasurement.RAW_HSV_MASK_TRANSITIONS
                        }
                        val source = if (hypothesis.fragments == null) ColorBandProposalSource.RADIAL_STRUCTURE
                            else ColorBandProposalSource.RADIAL_FRAGMENTS
                        ColorBandEvidence(position, it.inside.toEvidence(), it.outside.toEvidence(),source, measurement)
                    }
                }
                val bandGeometry = if (bands.size == 2 && hypotheses.size == 1) {
                    val edges = bandEstimates.filterNotNull().flatMap { listOf(it.inside.ellipse, it.outside.ellipse) }
                    val projection = multiscale?.projection ?: ProjectiveRingPair.checkColorBands(edges, hypothesis.lineCenter)
                    diagnostic?.invoke("structural color band projection=${projection.state}")
                    val sectors = projection.model?.let { model ->
                        grayPixels?.let {
                            RectifiedSectorFinder.find(w, h, it, model, projection.relativeRadii, lines) {
                                detectSectorLines(region, gray, edges.last())
                            }
                        }
                    }
                    val orientation = BoardNumberReader.read(region, w, h, projection, sectors, ::raw,
                        geometry.rotationDegrees, diagnostic, retryOutwardRail = multiscale != null)
                    val model = projection.model
                    val roles = if (sectors?.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED && model != null && colors != null) {
                        BoardRingRoleFinder.find(w, h, colors, model, projection.relativeRadii, sectors, multiscale?.hues) {
                            BoardBullReader.refine(region, w, h, model, correction?.illuminant?.takeIf { useCorrection })
                        }.also {
                            if (multiscale != null) diagnostic?.invoke(
                                "multiscale hue state=${it.bandState} matched=${it.matchedSectors} conflicts=${it.conflictingSectors} bull=${it.bull != null}",
                            )
                        }
                    } else null
                    ColorBandGeometryEvidence(1, raw(hypothesis.lineCenter), projection, sectorEvidence = sectors,
                        numberOrientation = orientation, ringRoles = roles)
                } else null
                // Fragment midlines were checked separately. This field describes only measured edges.
                val pair = if (estimates.size == 2) ProjectiveRingPair.check(estimates[0].ellipse, estimates[1].ellipse, hypothesis.lineCenter) else null
                val pairEvidence=pair?.let{RingPairEvidence(it.state,raw(hypothesis.lineCenter),it.normalizedPolarMismatch,
                    it.normalizedMetricMismatch,it.radiusRatio,it.maxNormalizedRadialError,it.minimumDenominator)}
                diagnostic?.invoke("ring pair state=${pair?.state} polar=${pair?.normalizedPolarMismatch} metric=${pair?.normalizedMetricMismatch} ratio=${pair?.radiusRatio}")
                BoardCandidate(hypothesis.outline.map(::raw),hypothesis.support,measured,pairEvidence,bands,bandGeometry)}
                .filter{candidate->candidate.outline.all{geometry.toUpright(it)!=null}}
            candidates.forEach{diagnostic?.invoke("structural support=${it.support}")}
            return BoardImageObservation(geometry,when(candidates.size){0->BoardCandidateState.NO_SUPPORTED_RINGS;1->BoardCandidateState.CANDIDATE;else->BoardCandidateState.AMBIGUOUS},candidates)
        }catch(error:Exception){diagnostic?.invoke("structural engine error=${error.javaClass.simpleName}");return none(BoardCandidateState.ENGINE_UNAVAILABLE)}
        finally{mats.asReversed().forEach{it.release()}}
    }

    private fun correctedColors(small: Mat, origin: FramePoint, outline: ImageEllipse): CorrectedColors? {
        val rgb = Mat()
        val hsv = Mat()
        val red = Mat()
        val redHigh = Mat()
        val green = Mat()
        try {
            Imgproc.cvtColor(small, rgb, Imgproc.COLOR_RGBA2RGB)
            val width = small.cols()
            val height = small.rows()
            val bytes = ByteArray(width * height * 3)
            if (rgb.get(0, 0, bytes) != bytes.size) return null
            val reference = BoardIlluminant.estimate(width, height, bytes, origin, outline) ?: return null
            diagnostic?.invoke("local illuminant gains R=${reference.redGain} G=${reference.greenGain} B=${reference.blueGain}")
            reference.correctRgb(bytes)
            if (rgb.put(0, 0, bytes) != bytes.size) return null
            Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
            boardHueMasks(hsv, red, redHigh, green)
            val colors = readBoardHueClasses(width * height, red, green) ?: return null
            return CorrectedColors(colors, reference)
        } finally {
            green.release()
            redHigh.release()
            red.release()
            hsv.release()
            rgb.release()
        }
    }

    companion object { private val loaded:Boolean by lazy{try{OpenCVLoader.initLocal()}catch(error:LinkageError){false}} }
}

internal fun detectRadialLines(
    blurredGray: Mat, votes: Int = 30, minLength: Double = 30.0, maxGap: Double = 8.0,
): List<RadialLineSegment>? {
    val edges = Mat()
    val rawLines = Mat()
    try {
        Imgproc.Canny(blurredGray, edges, 30.0, 90.0)
        Imgproc.HoughLinesP(edges, rawLines, 1.0, PI / 180, votes, minLength, maxGap)
        if (rawLines.rows() > 4096) return null
        return List(rawLines.rows()) { row ->
            val values = rawLines.get(row, 0)
            RadialLineSegment(values[0], values[1], values[2], values[3])
        }
    } finally {
        rawLines.release()
        edges.release()
    }
}
