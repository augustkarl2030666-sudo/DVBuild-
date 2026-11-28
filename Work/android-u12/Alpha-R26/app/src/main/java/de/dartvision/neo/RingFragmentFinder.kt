package de.dartvision.neo

import de.dartvision.neo.domain.*
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.imgproc.Imgproc
import kotlin.math.*
import kotlin.random.Random

/** Finds midline proposals when broken color contours cannot form complete rings. */
internal object RingFragmentFinder {
    private const val RAYS = 72
    private const val FIT_ITERATIONS = 1600
    private const val DISTANCE_PX = 2.5
    private val dx = DoubleArray(RAYS) { cos(it * 2 * PI / RAYS) }
    private val dy = DoubleArray(RAYS) { sin(it * 2 * PI / RAYS) }

    data class PairProposal(val inner: ImageEllipse, val outer: ImageEllipse, val support: RingFragmentSupport)

    private data class Sample(val ray: Int, val xy: FramePoint)
    private data class Fit(val ellipse: ImageEllipse, val rays: Int, val octants: Int) {
        val areaScale = ellipse.axisA * ellipse.axisB
    }

    fun find(width: Int, height: Int, colors: ByteArray, center: FramePoint): PairProposal? {
        val samples = redRuns(width, height, colors, center)
        val fitting = samples.filter { it.ray % 2 == 0 }
        val groups = fitting.groupBy { it.ray }.values.toList()
        if (groups.size < 8) return null
        val proposals = fits(width, height, center, fitting, groups)
        val shortlist = mutableListOf<Fit>()
        for (candidate in proposals.sortedWith(compareByDescending<Fit> { it.rays }.thenByDescending { it.octants })) {
            if (shortlist.any { abs(ln(candidate.areaScale / it.areaScale)) < .08 }) continue
            shortlist.add(candidate)
            if (shortlist.size == 12) break
        }
        val sorted = shortlist.sortedBy { it.areaScale }
        var best: Pair<ImageEllipse, ImageEllipse>? = null
        var bestTotal = 0
        var bestMinimum = 0
        var bestOctants = 0
        for ((index, inner) in sorted.withIndex()) for (outer in sorted.drop(index + 1)) {
            if (sqrt(inner.areaScale / outer.areaScale) !in .50.. .76) continue
            val pair = ProjectiveRingPair.check(inner.ellipse, outer.ellipse, center)
            if (pair.state != RingPairState.CONSISTENT_UNORIENTED) continue
            val total = inner.rays + outer.rays
            val minimum = min(inner.rays, outer.rays)
            val octants = inner.octants + outer.octants
            if (total < bestTotal || total == bestTotal && minimum < bestMinimum ||
                total == bestTotal && minimum == bestMinimum && octants <= bestOctants) continue
            best = inner.ellipse to outer.ellipse
            bestTotal = total
            bestMinimum = minimum
            bestOctants = octants
        }
        val (inner, outer) = best ?: return null
        val checking = samples.filter { it.ray % 2 != 0 }
        val innerCheck = score(inner, checking)
        val outerCheck = score(outer, checking)
        if (min(innerCheck.rays, outerCheck.rays) < 6 || min(innerCheck.octants, outerCheck.octants) < 4) return null
        return PairProposal(inner, outer, RingFragmentSupport(innerCheck.rays, outerCheck.rays))
    }

    private fun redRuns(width: Int, height: Int, colors: ByteArray, center: FramePoint): List<Sample> {
        val samples = mutableListOf<Sample>()
        for (ray in 0 until RAYS) {
            var start = -1
            for (radius in 10..max(width, height)) {
                val x = (center.x + radius * dx[ray]).roundToInt()
                val y = (center.y + radius * dy[ray]).roundToInt()
                if (x !in 0 until width || y !in 0 until height) break
                if (colors[y * width + x].toInt() == 1) {
                    if (start == -1) start = radius
                } else if (start != -1) {
                    if (start > 10 && radius - start in 2..14) {
                        val midpoint = (start + radius - 1) / 2.0
                        samples.add(Sample(ray, FramePoint(center.x + midpoint * dx[ray], center.y + midpoint * dy[ray])))
                    }
                    start = -1
                }
            }
        }
        return samples
    }

    private fun fits(
        width: Int, height: Int, center: FramePoint, fitting: List<Sample>, groups: List<List<Sample>>,
    ): List<Fit> {
        val random = Random(0)
        val buffer = MatOfPoint2f()
        val result = mutableListOf<Fit>()
        val order = IntArray(groups.size) { it }
        val selected = Array(6) { Point() }
        try {
            repeat(FIT_ITERATIONS) {
                // A partial shuffle selects distinct rays even when they contain several red runs.
                for (i in selected.indices) {
                    val j = random.nextInt(i, groups.size)
                    val group = order[j]
                    order[j] = order[i]
                    order[i] = group
                    val samples = groups[group]
                    val chosen = samples[random.nextInt(samples.size)].xy
                    selected[i].x = chosen.x
                    selected[i].y = chosen.y
                }
                buffer.fromArray(*selected)
                val fit = Imgproc.fitEllipseAMS(buffer)
                val a = fit.size.width / 2
                val b = fit.size.height / 2
                val minor = min(a, b)
                val major = max(a, b)
                if (!listOf(a, b, fit.center.x, fit.center.y, fit.angle).all(Double::isFinite) ||
                    minor < 15 || major > max(width, height) / 2.0 || minor / major < .25 ||
                    hypot(fit.center.x - center.x, fit.center.y - center.y) > .65 * minor) return@repeat
                val theta = fit.angle * PI / 180
                val x = hypot(a * cos(theta), b * sin(theta))
                val y = hypot(a * sin(theta), b * cos(theta))
                if (fit.center.x - x < 1 || fit.center.y - y < 1 ||
                    fit.center.x + x > width - 2 || fit.center.y + y > height - 2) return@repeat
                val ellipse = ImageEllipse(FramePoint(fit.center.x, fit.center.y), a, b, theta)
                val candidate = score(ellipse, fitting)
                if (candidate.rays >= 6 && candidate.octants >= 4) result.add(candidate)
            }
        } finally {
            buffer.release()
        }
        return result
    }

    private fun score(ellipse: ImageEllipse, samples: List<Sample>): Fit {
        var rayMask = 0L
        var octantMask = 0
        for (sample in samples) {
            if (ellipse.normalResidual(sample.xy) > DISTANCE_PX) continue
            rayMask = rayMask or (1L shl (sample.ray / 2))
            octantMask = octantMask or (1 shl (sample.ray / 9))
        }
        return Fit(ellipse, java.lang.Long.bitCount(rayMask), Integer.bitCount(octantMask))
    }
}
