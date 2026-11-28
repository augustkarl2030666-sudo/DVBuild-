package de.dartvision.neo.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Image-side evidence for one contrast polarity near an anonymous color transition. */
data class RingLumaRidgeEvidence internal constructor(
    val sampleWidth: Int,
    val sampleHeight: Int,
    val sampledRays: Int,
    val supportedRays: Int,
    val minimumQuadrantSupport: Int,
    val medianContrast: Double?,
    val medianNormalOffsetAnalysisPixels: Double?,
) {
    val distributed get() = supportedRays >= 36 && minimumQuadrantSupport >= 6
}

data class RingLumaProfileEvidence internal constructor(
    val bright: RingLumaRidgeEvidence,
    val dark: RingLumaRidgeEvidence,
    val brightRefinement: RingLumaRefinement? = null,
)

data class RingLumaRidgeComparison(
    val analysisResolution: RingLumaProfileEvidence,
    val higherResolution: RingLumaProfileEvidence?,
) {
    val brightRefinement get() = (higherResolution ?: analysisResolution).brightRefinement
}

/** Relative accuracy against the measured image peaks, in analysis pixels. */
class RingLumaRefinement internal constructor(
    val ellipse: ImageEllipse,
    val sampleWidth: Int,
    val sampleHeight: Int,
    val fitRayCount: Int,
    val heldOutRayCount: Int,
    val heldOutInlierCount: Int,
    val baselineMedianAnalysisPixels: Double,
    val baselineP95AnalysisPixels: Double,
    val refinedMedianAnalysisPixels: Double,
    val refinedP95AnalysisPixels: Double,
)

object RingLumaRidgeFinder {
    const val MAX_SAMPLE_DIMENSION = 1280
    private const val MIN_CONTRAST = 14.0
    private const val SEARCH_STEPS = 6
    private const val STEP_ANALYSIS_PIXELS = .25

    private data class Peak(val ray: Int, val offset: Double, val contrast: Double)
    private data class PositionedPeak(val offsetAnalysisPixels: Double, val sample: RingEdgeSample)

    /** Both planes use the same crop with pixel-center resampling. The ellipse
     * is expressed in the analysis plane, including for a higher-resolution probe.
     */
    fun measure(
        width: Int, height: Int, gray: ByteArray,
        analysisWidth: Int, analysisHeight: Int, edge: ImageEllipse,
        refineBright: Boolean = false,
    ): RingLumaProfileEvidence {
        require(analysisWidth in 2..320 && analysisHeight in 2..320)
        require(width in analysisWidth..MAX_SAMPLE_DIMENSION && height in analysisHeight..MAX_SAMPLE_DIMENSION)
        require(gray.size == width * height)

        val scaleX = width.toDouble() / analysisWidth
        val scaleY = height.toDouble() / analysisHeight
        val outline = edge.outline().map { FramePoint((it.x + .5) * scaleX - .5, (it.y + .5) * scaleY - .5) }
        var sampled = 0
        val brightPeaks = mutableListOf<Peak>()
        val darkPeaks = mutableListOf<Peak>()
        val brightSamples = mutableListOf<PositionedPeak>()
        for ((ray, point) in outline.withIndex()) {
            val previous = outline[(ray + outline.lastIndex) % outline.size]
            val next = outline[(ray + 1) % outline.size]
            val tx = next.x - previous.x
            val ty = next.y - previous.y
            val tangentLength = hypot(tx, ty)
            if (!tangentLength.isFinite() || tangentLength < 1e-6) continue

            val nx = ty / tangentLength
            val ny = -tx / tangentLength
            val scale = 1 / hypot(nx / scaleX, ny / scaleY)
            val flank = max(1.5, .85 * scale)
            val extent = SEARCH_STEPS * STEP_ANALYSIS_PIXELS * scale + 1.5 * flank
            if (point.x - abs(nx) * extent < 0 || point.x + abs(nx) * extent >= width - 1 ||
                point.y - abs(ny) * extent < 0 || point.y + abs(ny) * extent >= height - 1) continue

            sampled++
            fun read(distance: Double) = interpolate(gray, width, point.x + distance * nx, point.y + distance * ny)
            var bestBright: Peak? = null
            var bestDark: Peak? = null
            // Search from the proposal outward in alternating directions so equal
            // contrasts favor the nearest measured location.
            for (step in 0..(2 * SEARCH_STEPS)) {
                val direction = if (step % 2 == 0) 1 else -1
                val offset = ((step + 1) / 2) * direction * STEP_ANALYSIS_PIXELS
                val distance = offset * scale
                val left = (read(distance - flank) + read(distance - 1.5 * flank)) / 2
                val right = (read(distance + flank) + read(distance + 1.5 * flank)) / 2
                val center = read(distance)
                val brightContrast = center - max(left, right)
                if (brightContrast >= MIN_CONTRAST && brightContrast > (bestBright?.contrast ?: Double.NEGATIVE_INFINITY)) {
                    bestBright = Peak(ray, offset, brightContrast)
                }
                val darkContrast = min(left, right) - center
                if (darkContrast >= MIN_CONTRAST && darkContrast > (bestDark?.contrast ?: Double.NEGATIVE_INFINITY)) {
                    bestDark = Peak(ray, offset, darkContrast)
                }
            }
            if (bestBright != null) {
                brightPeaks.add(bestBright)
                if (refineBright) {
                    val distance = bestBright.offset * scale
                    val x = (point.x + distance * nx + .5) / scaleX - .5
                    val y = (point.y + distance * ny + .5) / scaleY - .5
                    if (x in 0.0..(analysisWidth - 1.0) && y in 0.0..(analysisHeight - 1.0)) {
                        brightSamples.add(PositionedPeak(bestBright.offset, RingEdgeSample(FramePoint(x,y), ray)))
                    }
                }
            }
            if (bestDark != null) darkPeaks.add(bestDark)
        }

        return RingLumaProfileEvidence(
            summarize(width, height, sampled, brightPeaks),
            summarize(width, height, sampled, darkPeaks),
            if (refineBright) refineBrightEllipse(edge, analysisWidth, analysisHeight, width, height, brightSamples) else null,
        )
    }

    private fun refineBrightEllipse(
        proposal: ImageEllipse, analysisWidth: Int, analysisHeight: Int,
        sampleWidth: Int, sampleHeight: Int, peaks: List<PositionedPeak>,
    ): RingLumaRefinement? {
        val even = peaks.filter { it.sample.rayIndex % 2 == 0 }
        val centerOffset = median(even.map { it.offsetAnalysisPixels }) ?: return null
        val training = even.filter { abs(it.offsetAnalysisPixels - centerOffset) <= .75 }.map { it.sample }
        val checks = peaks.filter { it.sample.rayIndex % 2 == 1 }.map { it.sample }
        val fit = EllipseEdgeFitter.fit(analysisWidth, analysisHeight, training + checks, proposal.center) ?: return null

        // Evaluate both outlines against exactly the same held-out peaks, including outliers.
        val baselineErrors = checks.map { proposal.normalResidual(it.point) }.sorted()
        val refinedErrors = checks.map { fit.ellipse.normalResidual(it.point) }.sorted()
        val middle = checks.size / 2
        val p95 = ceil(checks.size * .95).toInt() - 1
        val baselineMedian = baselineErrors[middle]
        val refinedMedian = refinedErrors[middle]
        val baselineP95 = baselineErrors[p95]
        val refinedP95 = refinedErrors[p95]
        if (!baselineP95.isFinite() || !refinedP95.isFinite() ||
            baselineMedian - refinedMedian < STEP_ANALYSIS_PIXELS || refinedP95 > baselineP95) return null

        return RingLumaRefinement(fit.ellipse, sampleWidth, sampleHeight, fit.fitRayCount, checks.size, fit.checkRayCount,
            baselineMedian, baselineP95, refinedMedian, refinedP95)
    }

    private fun summarize(width: Int, height: Int, sampled: Int, peaks: List<Peak>): RingLumaRidgeEvidence {
        val centerOffset = median(peaks.map { it.offset })
        val aligned = if (centerOffset == null) emptyList() else peaks.filter { abs(it.offset - centerOffset) <= .75 }
        val quadrantSupport = IntArray(4)
        for (peak in aligned) quadrantSupport[peak.ray / 18]++
        return RingLumaRidgeEvidence(width, height, sampled, aligned.size, quadrantSupport.min(),
            median(aligned.map { it.contrast }), median(aligned.map { it.offset }))
    }

    private fun interpolate(gray: ByteArray, width: Int, x: Double, y: Double): Double {
        val left = x.toInt()
        val top = y.toInt()
        val fx = x - left
        val fy = y - top
        val index = top * width + left
        fun value(i: Int) = gray[i].toInt() and 255
        val upper = (1 - fx) * value(index) + fx * value(index + 1)
        val lower = (1 - fx) * value(index + width) + fx * value(index + width + 1)
        return (1 - fy) * upper + fy * lower
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
    }
}
