package de.dartvision.neo.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class ColorBandEstimate(val inside: RingEdgeEstimate, val outside: RingEdgeEstimate)

/** Refit both sides from the threshold mask before morphological closing.
 * Contour proposals only restrict the search. Odd rays never update the final fits.
 */
object ColorBandEdgeFinder {
    private const val RAYS = 72
    private const val STEP = 0.5
    private data class Span(val entry: Double, val exit: Double)
    private data class BandRay(val inside: RingEdgeSample, val outside: RingEdgeSample, val hue: Int)

    fun find(
        width: Int,
        height: Int,
        rawMask: ByteArray,
        innerProposal: ImageEllipse,
        outerProposal: ImageEllipse,
        diagnostic: ((String) -> Unit)? = null,
    ): ColorBandEstimate? {
        require(width in 1..320 && height in 1..320 && rawMask.size == width * height)
        val origin = outerProposal.center
        val insideSamples = ArrayList<RingEdgeSample>(RAYS)
        val outsideSamples = ArrayList<RingEdgeSample>(RAYS)
        for (ray in 0 until RAYS) {
            val angle = ray * 2 * PI / RAYS
            val dx = cos(angle)
            val dy = sin(angle)
            val inner = innerProposal.radiusFrom(origin, dx, dy) ?: continue
            val outer = outerProposal.radiusFrom(origin, dx, dy) ?: continue
            val thickness = outer - inner
            if (thickness < 2.0) continue

            fun point(distance: Double) = FramePoint(origin.x + dx * distance, origin.y + dy * distance)
            fun color(distance: Double) = sampleMask(width, height, rawMask, point(distance))

            val window = min(thickness * 0.45, 3.5)
            if ((color((inner + outer) / 2) ?: 0.0) < 0.5) continue
            val entry = transition(inner, window, entering = true, ::color) ?: continue
            val exit = transition(outer, window, entering = false, ::color) ?: continue
            insideSamples.add(RingEdgeSample(point(entry), ray))
            outsideSamples.add(RingEdgeSample(point(exit), ray))
        }
        return fitBand(width, height, origin, insideSamples, outsideSamples, diagnostic)
    }

    /** Locate a complete raw-color run around a structural ellipse boundary.
     * The input uses 0 for background, 1 for red and 2 for green.
     * The observed run provides both edges without a connected contour proposal.
     */
    fun findAroundStructure(
        width: Int, height: Int, rawColors: ByteArray, origin: FramePoint,
        proposal: ImageEllipse, diagnostic: ((String) -> Unit)? = null,
    ): ColorBandEstimate? {
        return findStructuralBand(width, height, rawColors, origin, proposal, width, height, false, diagnostic)
    }

    /** Measures thin runs in the larger mask while fitting and checking in analysis coordinates. */
    fun findAroundStructureAtScale(
        width: Int, height: Int, rawColors: ByteArray, origin: FramePoint,
        proposal: ImageEllipse, maskWidth: Int, maskHeight: Int, diagnostic: ((String) -> Unit)? = null,
    ): ColorBandEstimate? {
        return findStructuralBand(width, height, rawColors, origin, proposal, maskWidth, maskHeight, true, diagnostic)
    }

    private fun findStructuralBand(
        width: Int, height: Int, rawColors: ByteArray, origin: FramePoint, proposal: ImageEllipse,
        maskWidth: Int, maskHeight: Int, fine: Boolean, diagnostic: ((String) -> Unit)?,
    ): ColorBandEstimate? {
        require(width in 1..320 && height in 1..320)
        require(maskWidth in width..1280 && maskHeight in height..1280 && rawColors.size == maskWidth * maskHeight)
        fun maskPoint(point: FramePoint): FramePoint = if (!fine) point else FramePoint(
            (point.x + .5) * maskWidth / width - .5,
            (point.y + .5) * maskHeight / height - .5,
        )
        val rays = ArrayList<BandRay>(RAYS)
        for (ray in 0 until RAYS) {
            val angle = ray * 2 * PI / RAYS
            val dx = cos(angle)
            val dy = sin(angle)
            val radius = proposal.radiusFrom(origin, dx, dy) ?: continue
            fun point(distance: Double) = FramePoint(origin.x + dx * distance, origin.y + dy * distance)
            val span = singleSpan(radius, fine) { distance ->
                sampleMask(maskWidth, maskHeight, rawColors, maskPoint(point(distance)))
            } ?: continue
            val middle = maskPoint(point((span.entry + span.exit) / 2))
            val hue = rawColors[middle.y.roundToInt() * maskWidth + middle.x.roundToInt()].toInt()
            if (hue in 1..2) rays.add(BandRay(RingEdgeSample(point(span.entry), ray), RingEdgeSample(point(span.exit), ray), hue))
        }
        diagnostic?.invoke("structural color span rays=${rays.size} red=${rays.count { it.hue == 1 }} green=${rays.count { it.hue == 2 }}")
        if (rays.count { it.hue == 1 } < 8 || rays.count { it.hue == 2 } < 8) return null
        val estimate = fitBand(width, height, origin, rays.map { it.inside }, rays.map { it.outside }, diagnostic) ?: return null
        val supported = rays.filter { ray ->
            estimate.inside.ellipse.normalResidual(ray.inside.point) <= EllipseEdgeFitter.TOLERANCE &&
                estimate.outside.ellipse.normalResidual(ray.outside.point) <= EllipseEdgeFitter.TOLERANCE
        }
        for (parity in 0..1) {
            val jointlySupported = supported.filter { it.inside.rayIndex % 2 == parity }
            if (jointlySupported.count { it.hue == 1 } < 4 || jointlySupported.count { it.hue == 2 } < 4 ||
                !EllipseEdgeFitter.distributed(jointlySupported.map { it.inside }, origin)) return null
        }
        return estimate
    }

    private fun singleSpan(radius: Double, fine: Boolean, color: (Double) -> Double?): Span? {
        val step = if (fine) STEP / 2 else STEP
        val minWidth = if (fine) .75 else 2.0
        val end = radius * 1.18
        var distance = radius * .82
        var previous = color(distance) ?: return null
        var entry: Double? = null
        var found: Span? = null
        while (distance < end) {
            val next = min(distance + step, end)
            val value = color(next) ?: return null
            if ((previous >= .5) != (value >= .5)) {
                val crossing = distance + (next - distance) * (.5 - previous) / (value - previous)
                if (value >= .5) {
                    entry = crossing
                } else if (entry != null) {
                    val width = crossing - entry
                    if (width in max(minWidth, .02 * radius)..(.17 * radius) &&
                        (color(entry - STEP) ?: 1.0) < .5 && (color(crossing + STEP) ?: 1.0) < .5) {
                        if (found != null) return null
                        found = Span(entry, crossing)
                    }
                    entry = null
                }
            }
            distance = next
            previous = value
        }
        return found
    }

    private fun sampleMask(width: Int, height: Int, mask: ByteArray, point: FramePoint): Double? {
        if (point.x < 0 || point.y < 0 || point.x >= width - 1 || point.y >= height - 1) return null
        val x = point.x.toInt()
        val y = point.y.toInt()
        val fx = point.x - x
        val fy = point.y - y
        val i = y * width + x
        fun pixel(index: Int) = if (mask[index].toInt() == 0) 0.0 else 1.0
        return (1 - fy) * ((1 - fx) * pixel(i) + fx * pixel(i + 1)) +
            fy * ((1 - fx) * pixel(i + width) + fx * pixel(i + width + 1))
    }

    private fun fitBand(
        width: Int, height: Int, origin: FramePoint, insideSamples: List<RingEdgeSample>,
        outsideSamples: List<RingEdgeSample>, diagnostic: ((String) -> Unit)?,
    ): ColorBandEstimate? {
        val inside = EllipseEdgeFitter.fit(width, height, insideSamples, origin, diagnostic) ?: return null
        val outside = EllipseEdgeFitter.fit(width, height, outsideSamples, origin, diagnostic) ?: return null
        for (ray in 0 until RAYS) {
            val angle = ray * 2 * PI / RAYS
            val inner = inside.ellipse.radiusFrom(origin, cos(angle), sin(angle)) ?: return null
            val outer = outside.ellipse.radiusFrom(origin, cos(angle), sin(angle)) ?: return null
            if (outer - inner < 1.0) return null
        }
        return ColorBandEstimate(inside, outside)
    }

    private fun transition(
        expected: Double,
        window: Double,
        entering: Boolean,
        color: (Double) -> Double?,
    ): Double? {
        val end = expected + window
        var distance = expected - window
        var previous = color(distance) ?: return null
        var closest: Double? = null
        while (distance < end) {
            val next = min(distance + STEP, end)
            val value = color(next) ?: return null
            if ((previous >= 0.5) != (value >= 0.5) && (value >= 0.5) == entering) {
                val crossing = distance + (next - distance) * (0.5 - previous) / (value - previous)
                val before = color(crossing - STEP)
                val after = color(crossing + STEP)
                if (before != null && after != null &&
                    (before >= 0.5) != entering && (after >= 0.5) == entering &&
                    abs(crossing - expected) < abs((closest ?: Double.POSITIVE_INFINITY) - expected)
                ) {
                    closest = crossing
                }
            }
            distance = next
            previous = value
        }
        return closest
    }

}
