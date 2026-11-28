package de.dartvision.neo.domain

enum class BoardCandidateState { NO_COLOR_PATTERN, NO_SUPPORTED_RINGS, CANDIDATE, AMBIGUOUS, ENGINE_UNAVAILABLE }
enum class BoardCandidateMethod { COLOR_ANNULI, RADIAL_STRUCTURE, RADIAL_FRAGMENTS }

sealed interface BoardCandidateSupport { val method:BoardCandidateMethod }
data class ColorAnnulusSupport(val outer:Double,val inner:Double):BoardCandidateSupport {
    override val method=BoardCandidateMethod.COLOR_ANNULI
    init { require(outer.isFinite()&&outer in 0.0..1.0&&inner.isFinite()&&inner in 0.0..1.0) }
}
data class RadialStructureSupport(val sectorCoherence:Double,val ringGapRatio:Double,val lineInliers:Int,
    val innerAmplitude:Double,val outerAmplitude:Double):BoardCandidateSupport {
    override val method=BoardCandidateMethod.RADIAL_STRUCTURE
    init {
        require(sectorCoherence.isFinite()&&sectorCoherence in 0.0..1.0)
        require(ringGapRatio.isFinite()&&ringGapRatio in 0.0..1.0&&lineInliers in 1..80)
        require(innerAmplitude.isFinite()&&innerAmplitude in 0.0..255.0&&outerAmplitude.isFinite()&&outerAmplitude in 0.0..255.0)
    }
}

/** Unoriented image evidence only. No constructor parameter can grant calibration/scoring. */
class RingEdgeEvidence(outline:List<FramePoint>,val analysisWidth:Int,val analysisHeight:Int,
    val fitRayCount:Int,val checkRayCount:Int,val checkMedianNormalResidualAnalysisPixels:Double,
    val checkP95NormalResidualAnalysisPixels:Double,val lumaRidge:RingLumaRidgeComparison?=null,
    brightRefinedOutline:List<FramePoint> = emptyList()) {
    val outline=java.util.Collections.unmodifiableList(outline.toList())
    val brightRefinedOutline = java.util.Collections.unmodifiableList(brightRefinedOutline.toList())
    val ringIdentity get()="UNKNOWN"
    val totalCheckRays get()=36
    init {
        require(this.outline.size==72&&this.outline.all{it.x.isFinite()&&it.y.isFinite()})
        require(analysisWidth in 1..320&&analysisHeight in 1..320&&fitRayCount in 18..36&&checkRayCount in 18..36)
        require(checkMedianNormalResidualAnalysisPixels.isFinite()&&checkP95NormalResidualAnalysisPixels.isFinite())
        require(checkMedianNormalResidualAnalysisPixels>=0&&checkP95NormalResidualAnalysisPixels>=checkMedianNormalResidualAnalysisPixels&&checkP95NormalResidualAnalysisPixels<=1.25)
        require(lumaRidge == null || (lumaRidge.analysisResolution.bright.sampleWidth == analysisWidth &&
            lumaRidge.analysisResolution.bright.sampleHeight == analysisHeight))
        require((lumaRidge?.brightRefinement != null) == this.brightRefinedOutline.isNotEmpty())
        require(this.brightRefinedOutline.isEmpty() || (this.brightRefinedOutline.size == 72 &&
            this.brightRefinedOutline.all { it.x.isFinite() && it.y.isFinite() }))
    }
}
class RingPairEvidence(val state:RingPairState,val projectiveCenter:FramePoint,
    val normalizedPolarMismatch:Double?,val normalizedMetricMismatch:Double?,val radiusRatio:Double?,
    val maxNormalizedRadialError:Double?,val minimumDenominator:Double?) {
    val centerSource get()="RADIAL_LINE_CONSENSUS"
    init {
        require(projectiveCenter.x.isFinite()&&projectiveCenter.y.isFinite())
        require(listOf(normalizedPolarMismatch,normalizedMetricMismatch,radiusRatio,maxNormalizedRadialError,minimumDenominator).all{it==null||it.isFinite()})
        require(listOf(normalizedPolarMismatch,normalizedMetricMismatch,maxNormalizedRadialError).all{it==null||it>=0})
        require(radiusRatio==null||radiusRatio in 0.0..1.0)
        if(state==RingPairState.CONSISTENT_UNORIENTED){
            require(listOf(normalizedPolarMismatch,normalizedMetricMismatch,radiusRatio,maxNormalizedRadialError,minimumDenominator).none{it==null})
            require(normalizedPolarMismatch!!<=.08&&normalizedMetricMismatch!!<=.04&&radiusRatio!!>0&&radiusRatio<=.99)
            require(maxNormalizedRadialError!!<=.05&&minimumDenominator!!>.20)
        }
    }
}

/** Relative location within the candidate. Neither position identifies a scoring ring. */
enum class ColorBandPosition { INNER, OUTER }
data class RingFragmentSupport(val innerCheckRays: Int, val outerCheckRays: Int) : BoardCandidateSupport {
    override val method = BoardCandidateMethod.RADIAL_FRAGMENTS
    init {
        require(innerCheckRays in 6..36 && outerCheckRays in 6..36)
    }
}

enum class ColorBandProposalSource { HSV_CONTOUR, RADIAL_STRUCTURE, RADIAL_FRAGMENTS }
enum class ColorBandMeasurement {
    RAW_HSV_MASK_TRANSITIONS, ILLUMINANT_CORRECTED_HSV_MASK_TRANSITIONS, MULTISCALE_HSV_MASK_TRANSITIONS,
}

data class ColorBandEvidence(
    val position: ColorBandPosition,
    val inside: RingEdgeEvidence,
    val outside: RingEdgeEvidence,
    val proposalSource: ColorBandProposalSource = ColorBandProposalSource.HSV_CONTOUR,
    val measurement: ColorBandMeasurement = ColorBandMeasurement.RAW_HSV_MASK_TRANSITIONS,
) {
    val measurementSource get() = measurement.name

    init {
        require(inside.analysisWidth == outside.analysisWidth && inside.analysisHeight == outside.analysisHeight)
    }
}

class ColorBandGeometryEvidence(
    val eligibleLineCenters: Int,
    val projectiveCenter: FramePoint? = null,
    val projection: ColorBandProjectionCheck? = null,
    lumaRidges: List<RingLumaRidgeComparison> = emptyList(),
    val sectorEvidence: RectifiedSectorEvidence? = null,
    val numberOrientation: BoardNumberOrientation? = null,
    val ringRoles: BoardRingRoleEvidence? = null,
    val analysisCrop: FrameCrop? = null,
) {
    val centerSource get() = "RADIAL_LINE_CONSENSUS"
    /** Inner band first, then outer band, with the inside edge first within each band. */
    val lumaRidges = java.util.Collections.unmodifiableList(lumaRidges.toList())

    init {
        require(eligibleLineCenters in 0..3)
        require((projectiveCenter != null) == (eligibleLineCenters == 1))
        require((projection != null) == (projectiveCenter != null))
        require(projectiveCenter == null || (projectiveCenter.x.isFinite() && projectiveCenter.y.isFinite()))
        require(this.lumaRidges.isEmpty() || (this.lumaRidges.size == 4 && projection?.state == RingPairState.CONSISTENT_UNORIENTED))
        require(sectorEvidence == null || projection?.model != null)
        require(numberOrientation == null || sectorEvidence?.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED)
        require(ringRoles == null || sectorEvidence?.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED)
    }
}

class BoardCandidate(
    outline: List<FramePoint>,
    val support: BoardCandidateSupport,
    measuredRings: List<RingEdgeEvidence> = emptyList(),
    val ringPair: RingPairEvidence? = null,
    colorBands: List<ColorBandEvidence> = emptyList(),
    val colorBandGeometry: ColorBandGeometryEvidence? = null,
) {
    constructor(outline:List<FramePoint>,outerColorCoverage:Double,innerColorCoverage:Double):this(outline,ColorAnnulusSupport(outerColorCoverage,innerColorCoverage))
    val outline:List<FramePoint> = java.util.Collections.unmodifiableList(outline.toList())
    val measuredRings=java.util.Collections.unmodifiableList(measuredRings.toList())
    val colorBands = java.util.Collections.unmodifiableList(colorBands.toList())
    val method get()=support.method
    val outerColorCoverage:Double? get()=(support as? ColorAnnulusSupport)?.outer
    val innerColorCoverage:Double? get()=(support as? ColorAnnulusSupport)?.inner
    val orientationKnown get()=false
    val profileId get()="UNKNOWN"
    val scoringReady get()=false
    init {
        require(this.outline.size in 24..128&&this.outline.all{it.x.isFinite()&&it.y.isFinite()})
        require(this.measuredRings.size<=2)
        require(ringPair==null||this.measuredRings.size==2)
        val bandSource = when (method) {
            BoardCandidateMethod.COLOR_ANNULI -> ColorBandProposalSource.HSV_CONTOUR
            BoardCandidateMethod.RADIAL_STRUCTURE -> ColorBandProposalSource.RADIAL_STRUCTURE
            BoardCandidateMethod.RADIAL_FRAGMENTS -> ColorBandProposalSource.RADIAL_FRAGMENTS
        }
        require(this.colorBands.all { it.proposalSource == bandSource })
        require(this.colorBands.map { it.position }.distinct().size == this.colorBands.size)
        require(colorBandGeometry == null || this.colorBands.size == 2)
    }
}

/** Pure image geometry: external references need no invented camera frame identity. */
class BoardImageObservation(val geometry:FrameGeometry,val state:BoardCandidateState,candidates:List<BoardCandidate>) {
    val candidates:List<BoardCandidate> = java.util.Collections.unmodifiableList(candidates.toList())
    val candidate:BoardCandidate? get()=candidates.singleOrNull().takeIf{state==BoardCandidateState.CANDIDATE}

    /** A verified but unoriented ring grid can guide framing before the bull and numbers are locked. */
    fun unorientedFramingZoomFactor(): Double? {
        val board = candidate ?: return null
        val bands = board.colorBandGeometry ?: return null
        val model = bands.projection?.model ?: return null
        val roles = bands.ringRoles ?: return null
        if (bands.sectorEvidence?.state != RectifiedSectorState.ALL_TWENTY_SUPPORTED ||
            roles.bandState != RingBandColorState.MATCHED_ALTERNATING ||
            roles.matchedSectors < 16 || roles.conflictingSectors != 0) return null
        val sample = board.colorBands.first().outside
        val measurement = bands.analysisCrop ?: geometry.crop
        return safeBoardZoomFactor(geometry.crop, 1.0) { point ->
            val measured = model.toImageCoordinates(FramePoint(point.x, point.y))
            measured?.let {
                FramePoint(measurement.left + (it.x + .5) * measurement.width / sample.analysisWidth,
                    measurement.top + (it.y + .5) * measurement.height / sample.analysisHeight)
            }
        }
    }
    val calibrationMeasurement by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val board = candidate ?: return@lazy BoardCalibrationMeasurement.Missing.CANDIDATE
        val bands = board.colorBandGeometry ?: return@lazy BoardCalibrationMeasurement.Missing.RING_PAIR
        val analysis = board.colorBands.first().inside
        ImageBoardCalibration.measure(geometry, analysis.analysisWidth, analysis.analysisHeight, bands.projection,
            bands.sectorEvidence, bands.numberOrientation, bands.ringRoles, bands.analysisCrop ?: geometry.crop)
    }
    val calibration: ImageBoardCalibration?
        get() = (calibrationMeasurement as? BoardCalibrationMeasurement.Complete)?.calibration
    init {
        require(this.candidates.size<=4)
        require(when(state){BoardCandidateState.CANDIDATE->this.candidates.size==1;BoardCandidateState.AMBIGUOUS->this.candidates.size>1;else->this.candidates.isEmpty()})
        require(this.candidates.all{c->c.outline.all{geometry.toUpright(it)!=null}})
        require(this.candidates.all { c -> c.measuredRings.all { ring ->
            ring.outline.all { geometry.toUpright(it) != null } && ring.brightRefinedOutline.all { geometry.toUpright(it) != null }
        } })
        require(this.candidates.all { candidate ->
            candidate.colorBands.all { band ->
                band.inside.outline.all { geometry.toUpright(it) != null } &&
                    band.outside.outline.all { geometry.toUpright(it) != null }
            }
        })
        require(this.candidates.all{it.ringPair?.projectiveCenter?.let(geometry::toUpright)!=null||it.ringPair==null})
        require(this.candidates.all { candidate ->
            candidate.colorBandGeometry?.projectiveCenter?.let { geometry.toUpright(it) != null } ?: true
        })
        require(this.candidates.all { candidate ->
            candidate.colorBandGeometry?.analysisCrop?.let(geometry.crop::contains) ?: true
        })
    }
}

/** Only the live camera adapter binds pixel evidence to an actual FramePacket. */
class BoardObservation(val frame:FramePacket,val state:BoardCandidateState,candidates:List<BoardCandidate>) {
    val image=BoardImageObservation(frame.geometry,state,candidates)
    val candidates:List<BoardCandidate> get()=image.candidates
    val candidate:BoardCandidate? get()=image.candidate
}
