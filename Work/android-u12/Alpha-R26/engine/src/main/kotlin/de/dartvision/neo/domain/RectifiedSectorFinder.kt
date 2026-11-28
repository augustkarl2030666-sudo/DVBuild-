package de.dartvision.neo.domain

import kotlin.math.*

enum class RectifiedSectorState { INSUFFICIENT_LINES, PARTIAL, ALL_TWENTY_SUPPORTED }

/** Directed boundary in ring-plane coordinates. The slot number is local to the phase. */
data class RectifiedSectorBoundary internal constructor(
    val slot: Int,
    val angleRadians: Double,
    val nearFarDifferenceDegrees: Double,
    val contrastRisesClockwise: Boolean,
)

class RectifiedSectorEvidence internal constructor(
    val state: RectifiedSectorState,
    val lineSupportedDirections: Int,
    val phaseRadians: Double?,
    boundaries: List<RectifiedSectorBoundary> = emptyList(),
    val maxGapDeviationDegrees: Double? = null,
    val alternatingContrast: Boolean? = null,
    val initialLineSupportedDirections: Int = lineSupportedDirections,
    val additionalLineCount: Int = 0,
) {
    val boundaries = java.util.Collections.unmodifiableList(boundaries.toList())
}

/** Tests a twenty-boundary layout in the measured ring plane without labeling sectors. */
object RectifiedSectorFinder {
    private const val SECTORS = 20
    private const val PERIOD = 2 * PI / SECTORS
    private const val ONE_DEGREE = PI / 180
    private const val LINE_WINDOW = 3 * ONE_DEGREE
    private const val MIN_LINE_DIRECTIONS = 12
    private const val HALF_PROBE = 2.5 * ONE_DEGREE
    private const val MIN_CONTRAST = 18.0
    private data class Spoke(val angle: Double, val span: Double)
    private data class Phase(val angle: Double, val directions: Int, val strength: Double)
    private data class Edge(val offset: Double, val contrast: Double)

    fun find(
        width: Int, height: Int, gray: ByteArray, model: UnorientedRingModel,
        relativeRadii: List<Double>, lines: List<RadialLineSegment>,
        additionalLines: () -> List<RadialLineSegment> = { emptyList() },
    ): RectifiedSectorEvidence {
        require(width in 2..320 && height in 2..320 && gray.size == width * height && lines.size <= 4096)
        require(relativeRadii.size == 4 && relativeRadii.first() > 0 && relativeRadii.last() == 1.0 &&
            relativeRadii.zipWithNext().all { (inner, outer) -> inner < outer })
        val initialSpokes = lines.mapNotNull { projectLine(model, it) }
        val initialPhase = phaseFromLines(initialSpokes)
        val extraLines = if (initialPhase.directions < MIN_LINE_DIRECTIONS) additionalLines() else emptyList()
        require(extraLines.size <= 4096)
        val phase = if (extraLines.isEmpty()) initialPhase else {
            phaseFromLines(initialSpokes + extraLines.mapNotNull { projectLine(model, it) })
        }
        if (phase.directions < MIN_LINE_DIRECTIONS) {
            return RectifiedSectorEvidence(
                RectifiedSectorState.INSUFFICIENT_LINES, phase.directions, null,
                initialLineSupportedDirections = initialPhase.directions, additionalLineCount = extraLines.size,
            )
        }

        val near = doubleArrayOf(.62, .75, .87).map { it * relativeRadii[0] }
        val far = doubleArrayOf(.25, .5, .75).map { relativeRadii[1] + it * (relativeRadii[2] - relativeRadii[1]) }
        val raster = GrayRingPlane(width, height, gray, model)
        val boundaries = (0 until SECTORS).mapNotNull { slot ->
            val expected = phase.angle + slot * PERIOD
            val inner = raster.findEdge(expected, near) ?: return@mapNotNull null
            val outer = raster.findEdge(expected, far) ?: return@mapNotNull null
            val difference = abs(inner.offset - outer.offset)
            if (difference > 3 * ONE_DEGREE || (inner.contrast > 0) != (outer.contrast > 0)) return@mapNotNull null
            RectifiedSectorBoundary(slot, wrap(expected + (inner.offset + outer.offset) / 2), difference / ONE_DEGREE, inner.contrast > 0)
        }
        val gaps = if (boundaries.size == SECTORS) (boundaries + boundaries.first()).zipWithNext() else emptyList()
        val maxDeviation = gaps.maxOfOrNull { (a,b) -> abs(wrap(b.angleRadians - a.angleRadians) - PERIOD) / ONE_DEGREE }
        val alternates = if (gaps.isEmpty()) null else gaps.all { (a, b) -> a.contrastRisesClockwise != b.contrastRisesClockwise }
        val state = if (maxDeviation != null && maxDeviation <= 5.0 && alternates == true) RectifiedSectorState.ALL_TWENTY_SUPPORTED
            else RectifiedSectorState.PARTIAL
        return RectifiedSectorEvidence(
            state, phase.directions, phase.angle, boundaries, maxDeviation, alternates, initialPhase.directions, extraLines.size,
        )
    }

    private fun projectLine(model: UnorientedRingModel, line: RadialLineSegment): Spoke? {
        val a = model.toRingCoordinates(FramePoint(line.x1, line.y1)) ?: return null
        val b = model.toRingCoordinates(FramePoint(line.x2, line.y2)) ?: return null
        val length = hypot(a.x - b.x, a.y - b.y)
        if (length <= 1e-8 || a.x * b.x + a.y * b.y <= 0) return null
        val centerDistance = abs(a.x * b.y - a.y * b.x) / length
        if (centerDistance > .035) return null
        val ra = hypot(a.x, a.y)
        val rb = hypot(b.x, b.y)
        val span = min(.96, max(ra, rb)) - max(.18, min(ra, rb))
        if (span < .16) return null
        return Spoke(wrap(atan2(a.y + b.y, a.x + b.x)), span)
    }

    private fun phaseFromLines(spokes: List<Spoke>): Phase {
        return (0 until 36).map { step ->
            val phase = step * PERIOD / 36
            val weights = DoubleArray(SECTORS)
            for (spoke in spokes) {
                val slot = ((spoke.angle - phase) / PERIOD).roundToInt()
                val offset = abs(spoke.angle - (phase + slot * PERIOD))
                if (offset >= LINE_WINDOW) continue
                val bin = (slot + SECTORS) % SECTORS
                weights[bin] = max(weights[bin], spoke.span * (1 - offset / LINE_WINDOW))
            }
            Phase(phase, weights.count { it > 0 }, weights.sum())
        }.maxWith(compareBy<Phase> { it.directions }.thenBy { it.strength })
    }

    private fun wrap(angle: Double) = (angle + 2 * PI) % (2 * PI)

    private class GrayRingPlane(val width: Int, val height: Int, val gray: ByteArray, val model: UnorientedRingModel) {
        fun findEdge(expected: Double, radialSamples: List<Double>): Edge? {
            var best: Edge? = null
            // In a plateau of equal evidence, use the point nearest the line proposal.
            for (step in 0..16) {
                val offset = ((step + 1) / 2) * if (step % 2 == 0) .5 * ONE_DEGREE else -.5 * ONE_DEGREE
                val angle = expected + offset
                val contrasts = radialSamples.mapNotNull { r ->
                    val before = sample(r, angle - HALF_PROBE) ?: return@mapNotNull null
                    val after = sample(r, angle + HALF_PROBE) ?: return@mapNotNull null
                    after - before
                }.sorted()
                if (contrasts.size != 3) continue
                val median = contrasts[1]
                if (abs(median) >= MIN_CONTRAST && abs(median) > abs(best?.contrast ?: 0.0)) best = Edge(offset, median)
            }
            return best
        }

        private fun sample(radius: Double, angle: Double): Double? {
            val pixel = model.toImageCoordinates(FramePoint(radius * cos(angle), radius * sin(angle))) ?: return null
            if (pixel.x < 0 || pixel.y < 0 || pixel.x >= width - 1 || pixel.y >= height - 1) return null
            val x = pixel.x.toInt()
            val y = pixel.y.toInt()
            val fx = pixel.x - x
            val fy = pixel.y - y
            val i = y * width + x
            fun luma(index: Int) = (gray[index].toInt() and 255).toDouble()
            return (1 - fy) * ((1 - fx) * luma(i) + fx * luma(i + 1)) + fy * ((1 - fx) * luma(i + width) + fx * luma(i + width + 1))
        }
    }
}
