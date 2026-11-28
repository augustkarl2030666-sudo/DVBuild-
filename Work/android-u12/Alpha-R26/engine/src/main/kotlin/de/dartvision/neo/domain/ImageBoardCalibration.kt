package de.dartvision.neo.domain

import java.util.Collections
import kotlin.math.*

sealed interface ImagePointVerdict {
    data class Located(val hit: Hit) : ImagePointVerdict
    data object InvalidUncertainty : ImagePointVerdict
    data object OutsideImage : ImagePointVerdict
    data object OutsideProjection : ImagePointVerdict
    data object OutsideBoard : ImagePointVerdict
    data object NearRingEdge : ImagePointVerdict
    data object NearSectorEdge : ImagePointVerdict
}

sealed interface BoardCalibrationMeasurement {
    data class Complete(val calibration: ImageBoardCalibration) : BoardCalibrationMeasurement
    enum class Missing : BoardCalibrationMeasurement {
        CANDIDATE, RING_PAIR, SECTOR_LINES, NUMBERS, RING_COLORS, BULL, FINAL_PROJECTION
    }
}

/** Geometry of one image. A located point is not evidence of an actual dart impact. */
class ImageBoardCalibration private constructor(
    val geometry: FrameGeometry, val analysisCrop: FrameCrop, val profile: BoardProfile,
    val d20Slot: Int, val ringMargin: Double, val bullMargin: Double,
    private val analysisWidth: Int, private val analysisHeight: Int, private val model: UnorientedRingModel,
    private val firstBoundary: Double, private val boundaryAngles: List<Double>, private val boundaryMargins: List<Double>,
    rotation: Double,
) {
    private val c = cos(rotation)
    private val s = sin(rotation)
    private val outerRingEdges = listOf(profile.tripleInner, profile.tripleOuter, profile.doubleInner, profile.doubleOuter)
    private val bullEdges = listOf(profile.bullInner, profile.bullOuter)
    private val radii = bullEdges + outerRingEdges

    val gridInBuffer: List<List<FramePoint>>? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val rings = radii.map { radius ->
            (0..48).map { step ->
                val angle = step * 2 * PI / 48
                toBuffer(BoardPt(radius * cos(angle), radius * sin(angle))) ?: return@lazy null
            }
        }
        val lines = (0 until SECTOR_COUNT).map { index ->
            val angle = orientedBoundary(index)
            listOf(profile.bullOuter, profile.doubleOuter).map { radius ->
                toBuffer(BoardPt(radius * cos(angle), radius * sin(angle))) ?: return@lazy null
            }
        }
        // Cache the projected geometry without exposing mutable backing lists.
        Collections.unmodifiableList((rings + lines).map { Collections.unmodifiableList(it) })
    }

    internal enum class Disagreement { FRAME, RING_RADII, SECTOR_ANGLES, CENTER, OUTER_PROJECTION }

    internal fun disagreementWith(other: ImageBoardCalibration): Disagreement? {
        if (geometry != other.geometry) return Disagreement.FRAME
        if (radii.zip(other.radii).any { (a, b) -> abs(a - b) > .012 }) return Disagreement.RING_RADII
        if ((0 until SECTOR_COUNT).any { slot ->
                abs(sin((orientedBoundary(slot) - other.orientedBoundary(slot)) / 2)) > sin(DEGREE / 2)
            }) return Disagreement.SECTOR_ANGLES
        return projectionDisagreement(other)
    }

    /** This only permits retaining an independently registered reference, not accepting this proposal. */
    internal fun hasLocalSectorJitter(other: ImageBoardCalibration): Boolean {
        var outliers = 0
        for (slot in 0 until SECTOR_COUNT) {
            val halfAngleSine = abs(sin((orientedBoundary(slot) - other.orientedBoundary(slot)) / 2))
            if (halfAngleSine > sin(2.5 * DEGREE / 2)) return false
            if (halfAngleSine > sin(DEGREE / 2) && ++outliers > 2) return false
        }
        return outliers > 0 && projectionDisagreement(other) == null
    }

    private fun projectionDisagreement(other: ImageBoardCalibration): Disagreement? {
        if (!projectionAgreesAt(other, BoardPt(0.0, 0.0))) return Disagreement.CENTER
        for (step in 0 until 8) {
            val angle = step * PI / 4
            if (!projectionAgreesAt(other, BoardPt(.92 * cos(angle), .92 * sin(angle)))) {
                return Disagreement.OUTER_PROJECTION
            }
        }
        return null
    }

    private fun projectionAgreesAt(other: ImageBoardCalibration, point: BoardPt): Boolean {
        val reference = toBuffer(point) ?: return false
        val mapped = other.toBoard(reference) ?: return false
        return hypot(mapped.x - point.x, mapped.y - point.y) <= .018
    }

    /** A missing bull or incomplete final fit can still leave independently measured rings and orientation. */
    internal fun agreesWithPartial(observation: BoardImageObservation): Boolean {
        if (observation.geometry != geometry) return false
        val candidate = observation.candidate ?: return false
        val bands = candidate.colorBandGeometry ?: return false
        val orientation = bands.numberOrientation ?: return false
        val roles = bands.ringRoles ?: return false
        if (bands.projection?.state != RingPairState.CONSISTENT_UNORIENTED ||
            bands.sectorEvidence?.state != RectifiedSectorState.ALL_TWENTY_SUPPORTED ||
            orientation.state != BoardOrientationState.SUPPORTED ||
            roles.bandState != RingBandColorState.MATCHED_ALTERNATING ||
            roles.matchedSectors < 16 || roles.conflictingSectors != 0) return false
        val colors = roles.sectorColors.firstOrNull { it.slot == orientation.d20Slot } ?: return false
        if (colors.innerBand != BoardRingHue.RED || colors.outerBand != BoardRingHue.RED) return false
        val center = bands.projectiveCenter?.let(::toBoard) ?: return false
        val double20 = orientation.d20CenterInBuffer?.let(::toBoard) ?: return false
        if (hypot(center.x, center.y) > .018 || hypot(double20.x, double20.y + profile.doubleOuter) > .018) return false
        return candidate.colorBands.all { band ->
            val radii = when (band.position) {
                ColorBandPosition.INNER -> listOf(profile.tripleInner, profile.tripleOuter)
                ColorBandPosition.OUTER -> listOf(profile.doubleInner, profile.doubleOuter)
            }
            listOf(band.inside, band.outside).zip(radii).all { (edge, radius) ->
                edge.outline.all pointCheck@{ raw ->
                    val point = toBoard(raw) ?: return@pointCheck false
                    abs(hypot(point.x, point.y) - radius) <= .025
                }
            }
        }
    }

    private fun orientedBoundary(slot: Int): Double {
        val angle = firstBoundary + boundaryAngles[(d20Slot + slot) % SECTOR_COUNT]
        return atan2(sin(angle) * c - cos(angle) * s, cos(angle) * c + sin(angle) * s)
    }

    fun toBoard(raw: FramePoint): BoardPt? {
        if (geometry.toUpright(raw) == null) return null
        val point = ringPoint(raw) ?: return null
        return BoardPt(c * point.x + s * point.y, -s * point.x + c * point.y)
    }

    fun toBoardFromUpright(upright: FramePoint): BoardPt? = geometry.toBuffer(upright)?.let(::toBoard)

    fun toBuffer(point: BoardPt): FramePoint? {
        val ring = FramePoint(c * point.x - s * point.y, s * point.x + c * point.y)
        val image = model.toImageCoordinates(ring) ?: return null
        val raw = FramePoint(
            analysisCrop.left + (image.x + .5) * analysisCrop.width / analysisWidth,
            analysisCrop.top + (image.y + .5) * analysisCrop.height / analysisHeight,
        )
        return raw.takeIf(analysisCrop::contains)
    }

    /** Zoom in only while a margin around the full standard board fits the centered crop. */
    fun automaticZoomFactor(): Double? = safeBoardZoomFactor(geometry.crop, profile.doubleOuter, ::toBuffer)

    /** The reported pixel error bounds a square around the point in raw buffer coordinates. */
    fun inspect(raw: FramePoint, pixelUncertainty: Double): ImagePointVerdict {
        if (!pixelUncertainty.isFinite() || pixelUncertainty < 0) return ImagePointVerdict.InvalidUncertainty
        if (geometry.toUpright(raw) == null) return ImagePointVerdict.OutsideImage
        val point = ringPoint(raw) ?: return ImagePointVerdict.OutsideProjection
        var uncertainty = 0.0
        if (pixelUncertainty > 0) {
            for (dy in listOf(-pixelUncertainty, pixelUncertainty)) {
                for (dx in listOf(-pixelUncertainty, pixelUncertainty)) {
                    val corner = FramePoint(raw.x + dx, raw.y + dy)
                    if (geometry.toUpright(corner) == null) return ImagePointVerdict.OutsideImage
                    val mapped = ringPoint(corner) ?: return ImagePointVerdict.OutsideProjection
                    uncertainty = max(uncertainty, hypot(mapped.x - point.x, mapped.y - point.y))
                }
            }
        }
        val radius = hypot(point.x, point.y)
        if (bullEdges.any { abs(radius - it) <= bullMargin + uncertainty } ||
            outerRingEdges.any { abs(radius - it) <= ringMargin + uncertainty }) return ImagePointVerdict.NearRingEdge
        if (radius > profile.doubleOuter) return ImagePointVerdict.OutsideBoard
        if (radius < profile.bullOuter) return ImagePointVerdict.Located(BoardScoring.scoreInSector(radius, 0, profile))

        val angle = turnAngle(atan2(point.y, point.x) - firstBoundary)
        val slot = boundaryAngles.indexOfLast { it <= angle }
        val next = (slot + 1) % SECTOR_COUNT
        val nextAngle = if (next == 0) 2 * PI else boundaryAngles[next]
        if (radius * (sin(angle - boundaryAngles[slot]) - sin(boundaryMargins[slot])) <= uncertainty ||
            radius * (sin(nextAngle - angle) - sin(boundaryMargins[next])) <= uncertainty) {
            return ImagePointVerdict.NearSectorEdge
        }
        return ImagePointVerdict.Located(BoardScoring.scoreInSector(radius, (slot - d20Slot + SECTOR_COUNT) % SECTOR_COUNT, profile))
    }

    private fun ringPoint(raw: FramePoint): FramePoint? {
        if (!analysisCrop.contains(raw)) return null
        return model.toRingCoordinates(FramePoint(
            (raw.x - analysisCrop.left) * analysisWidth / analysisCrop.width - .5,
            (raw.y - analysisCrop.top) * analysisHeight / analysisCrop.height - .5,
        ))
    }

    companion object {
        private const val SECTOR_COUNT = 20
        private const val DEGREE = PI / 180

        fun create(
            geometry: FrameGeometry, analysisWidth: Int, analysisHeight: Int,
            projection: ColorBandProjectionCheck, sectors: RectifiedSectorEvidence,
            orientation: BoardNumberOrientation, roles: BoardRingRoleEvidence, analysisCrop: FrameCrop = geometry.crop,
        ): ImageBoardCalibration? = (measure(geometry, analysisWidth, analysisHeight, projection, sectors,
            orientation, roles, analysisCrop) as? BoardCalibrationMeasurement.Complete)?.calibration

        internal fun measure(
            geometry: FrameGeometry, analysisWidth: Int, analysisHeight: Int,
            projection: ColorBandProjectionCheck?, sectors: RectifiedSectorEvidence?,
            orientation: BoardNumberOrientation?, roles: BoardRingRoleEvidence?, analysisCrop: FrameCrop,
        ): BoardCalibrationMeasurement {
            require(analysisWidth in 2..320 && analysisHeight in 2..320)
            if (!geometry.crop.contains(analysisCrop)) return BoardCalibrationMeasurement.Missing.FINAL_PROJECTION
            if (projection?.state != RingPairState.CONSISTENT_UNORIENTED) return BoardCalibrationMeasurement.Missing.RING_PAIR
            val model = projection.model ?: return BoardCalibrationMeasurement.Missing.RING_PAIR
            if (sectors?.state != RectifiedSectorState.ALL_TWENTY_SUPPORTED) return BoardCalibrationMeasurement.Missing.SECTOR_LINES
            if (orientation?.state != BoardOrientationState.SUPPORTED) return BoardCalibrationMeasurement.Missing.NUMBERS
            val d20 = orientation.d20Slot?.takeIf { it in 0 until SECTOR_COUNT } ?: return BoardCalibrationMeasurement.Missing.NUMBERS
            val d20Pixel = orientation.d20CenterInBuffer ?: return BoardCalibrationMeasurement.Missing.NUMBERS
            if (roles?.bandState != RingBandColorState.MATCHED_ALTERNATING ||
                roles.matchedSectors < 16 || roles.conflictingSectors != 0) return BoardCalibrationMeasurement.Missing.RING_COLORS
            val d20Colors = roles.sectorColors.firstOrNull { it.slot == d20 }
            if (d20Colors?.innerBand != BoardRingHue.RED || d20Colors.outerBand != BoardRingHue.RED) {
                return BoardCalibrationMeasurement.Missing.RING_COLORS
            }
            val bull = roles.bull ?: return BoardCalibrationMeasurement.Missing.BULL
            val relativeRadii = projection.relativeRadii
            if (relativeRadii.size != 4 || relativeRadii.last() != 1.0) return BoardCalibrationMeasurement.Missing.FINAL_PROJECTION
            val edges = listOf(bull.innerRadius, bull.outerRadius) + relativeRadii
            if (edges.first() <= 0.0 || !edges.zipWithNext().all { (a, b) -> a < b }) {
                return BoardCalibrationMeasurement.Missing.FINAL_PROJECTION
            }
            val profile = BoardProfile("Gemessene Standardscheibe", edges[0], edges[1], edges[2], edges[3], edges[4], edges[5])
            val ringError = projection.maxNormalizedRadialError?.takeIf { it in 0.0.. .05 }
                ?: return BoardCalibrationMeasurement.Missing.FINAL_PROJECTION
            if (bull.checkP95Error !in 0.0.. .014) return BoardCalibrationMeasurement.Missing.BULL
            val boundaries = sectors.boundaries
            if (boundaries.map { it.slot } != (0 until SECTOR_COUNT).toList()) return BoardCalibrationMeasurement.Missing.SECTOR_LINES
            val first = boundaries.first().angleRadians
            val angles = boundaries.map { turnAngle(it.angleRadians - first) }
            if (!(angles + 2 * PI).zipWithNext().all { (a, b) -> b - a in 13 * DEGREE..23 * DEGREE }) {
                return BoardCalibrationMeasurement.Missing.SECTOR_LINES
            }
            val margins = boundaries.map { max(1.0, it.nearFarDifferenceDegrees) * DEGREE }
            val d20Axis = BoardNumberOrientationFinder.sectorBisector(sectors, d20)
            val result = ImageBoardCalibration(geometry, analysisCrop, profile, d20, max(.004, ringError), max(.004, bull.checkP95Error),
                analysisWidth, analysisHeight, model, first, angles, margins, d20Axis + PI / 2)
            val observedD20 = result.toBoard(d20Pixel) ?: return BoardCalibrationMeasurement.Missing.FINAL_PROJECTION
            if (hypot(observedD20.x, observedD20.y + 1) > 1e-6) return BoardCalibrationMeasurement.Missing.FINAL_PROJECTION
            return BoardCalibrationMeasurement.Complete(result)
        }

        private fun turnAngle(angle: Double): Double = (angle % (2 * PI) + 2 * PI) % (2 * PI)
    }
}

/** The color ring is inside the number ring. Reserve room around an expanded contour. */
internal fun safeBoardZoomFactor(
    crop: FrameCrop, outerRadius: Double, toBuffer: (BoardPt) -> FramePoint?,
): Double? {
    val centerX = crop.left + crop.width / 2.0
    val centerY = crop.top + crop.height / 2.0
    val radius = outerRadius * 1.45
    var coverage = 0.0
    for (step in 0 until 24) {
        val angle = step * PI / 12
        val point = toBuffer(BoardPt(radius * cos(angle), radius * sin(angle))) ?: return null
        if (!crop.contains(point)) return null
        coverage = maxOf(coverage, abs(point.x - centerX) * 2 / crop.width, abs(point.y - centerY) * 2 / crop.height)
    }
    if (coverage <= 0 || coverage >= .65) return null
    return minOf(1.25, .76 / coverage)
}
