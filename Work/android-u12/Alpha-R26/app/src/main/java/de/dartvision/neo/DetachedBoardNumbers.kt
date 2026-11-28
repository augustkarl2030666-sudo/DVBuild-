package de.dartvision.neo

import de.dartvision.neo.domain.BoardNumberWindows
import de.dartvision.neo.domain.BoardScoring
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.roundToInt

/** Scores the fixed detached-digit experiment on luma windows from the detector. */
internal object DetachedBoardNumbers {
    private const val SIDE = BoardNumberWindows.SIDE
    private const val SECTORS = 20
    private data class Component(val index: Int, val x: Int, val width: Int, val centerY: Double)

    fun probe(
        windows: List<ByteArray?>,
        rank: (BooleanArray, Int, DoubleArray) -> Unit,
    ): Int? {
        require(windows.size == SECTORS)
        val global = score(windows, false, rank) ?: return null
        val local = score(windows, true, rank)
        return global.takeIf { local == it }
    }

    private fun score(
        windows: List<ByteArray?>, local: Boolean, rank: (BooleanArray, Int, DoubleArray) -> Unit,
    ): Int? {
        val input = Mat(SIDE, SIDE, CvType.CV_8UC1)
        val mask = Mat(SIDE, SIDE, CvType.CV_8UC1)
        val response = Mat()
        val opened = Mat()
        val lines = Mat()
        val labels = Mat()
        val stats = Mat()
        val centroids = Mat()
        val topHat = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(9.0, 9.0))
        val vertical = Mat.ones(3, 1, CvType.CV_8UC1)
        val kernels = (-2..2).map { slope ->
            Mat(5, 23, CvType.CV_8UC1).apply {
                put(0, 0, ByteArray(115) { i ->
                    if (i / 23 == 2 + (slope * (i % 23 - 11) / 11.0).roundToInt()) 1 else 0
                })
            }
        }
        val scores = arrayOfNulls<DoubleArray>(SECTORS)
        try {
            for ((slot, window) in windows.withIndex()) {
                if (window == null) continue
                val selected = window.indices.filter { window[it] != 0.toByte() }
                if (selected.isEmpty()) continue
                val original = window.map { it.toInt() and 255 }
                val intensities: List<Int>
                val threshold: Double
                if (local) {
                    input.put(0, 0, window)
                    Imgproc.morphologyEx(input, response, Imgproc.MORPH_TOPHAT, topHat)
                    val values = ByteArray(window.size)
                    check(response.get(0, 0, values) == values.size)
                    intensities = values.map { it.toInt() and 255 }
                    threshold = maxOf(13, (percentile(selected.map(intensities::get), .92) * .65).toInt()).toDouble()
                } else {
                    intensities = original
                    val valid = selected.map(original::get)
                    val dark = percentile(valid, .30)
                    threshold = dark + maxOf(25.0, (percentile(valid, .96) - dark) * .55)
                }
                mask.put(0, 0, ByteArray(window.size) { i -> if (intensities[i] >= threshold) 1 else 0 })
                lines.create(SIDE, SIDE, CvType.CV_8UC1)
                lines.setTo(org.opencv.core.Scalar(0.0))
                for (kernel in kernels) {
                    Imgproc.morphologyEx(mask, opened, Imgproc.MORPH_OPEN, kernel)
                    Core.bitwise_or(lines, opened, lines)
                }
                Imgproc.dilate(lines, opened, vertical)
                Core.bitwise_not(opened, opened)
                Core.bitwise_and(mask, opened, mask)

                val count = Imgproc.connectedComponentsWithStats(mask, labels, stats, centroids, 8, CvType.CV_32S)
                val components = (1 until count).mapNotNull { index ->
                    val row = IntArray(5)
                    check(stats.get(index, 0, row) == row.size * Int.SIZE_BYTES)
                    val (x, y, width, height, area) = row
                    val middleX = centroids.get(index, 0).single()
                    val middleY = centroids.get(index, 1).single()
                    if (height in 9..29 && width in 2..29 && area in 8..300 &&
                        y >= 2 && y + height <= SIDE - 2 && middleX in 10.0..38.0) {
                        Component(index, x, width, middleY)
                    } else null
                }.sortedBy { it.x }
                val ids = IntArray(window.size)
                check(labels.get(0, 0, ids) == ids.size * Int.SIZE_BYTES)
                val ranking = DoubleArray(SECTORS) { -1.0 }
                fun match(left: Component, right: Component? = null) {
                    val last = maxOf(left.x + left.width, (right?.x ?: 0) + (right?.width ?: 0))
                    if (abs((left.x + last) / 2.0 - SIDE / 2) > 8 || last - left.x > 35) return
                    val glyph = BooleanArray(ids.size) { i -> ids[i] == left.index || ids[i] == right?.index }
                    val digits = if (right == null) 1 else 2
                    rank(glyph, digits, ranking)
                    rank(glyph.reversedArray(), digits, ranking)
                }
                for ((first, a) in components.withIndex()) {
                    match(a)
                    for (b in components.drop(first + 1)) {
                        if (abs(a.centerY - b.centerY) <= 5 && b.x - (a.x + a.width) in -1..8) match(a, b)
                    }
                }
                if (ranking.any { it > 0 }) {
                    val floor = ranking.filter { it > -1 }.min() - .08
                    scores[slot] = DoubleArray(SECTORS) { i ->
                        kotlin.math.round(maxOf(ranking[i], floor) * 1_000_000) / 1_000_000
                    }
                }
            }
            val even = pick(scores, 0) ?: return null
            return even.takeIf { pick(scores, 1) == it }
        } finally {
            (kernels + listOf(input, mask, response, opened, lines, labels, stats, centroids, topHat, vertical))
                .forEach(Mat::release)
        }
    }

    private fun percentile(values: List<Int>, fraction: Double): Double {
        val sorted = values.sorted()
        val position = (sorted.size - 1) * fraction
        val lower = position.toInt()
        return sorted[lower] + (sorted[minOf(lower + 1, sorted.lastIndex)] - sorted[lower]) * (position - lower)
    }

    private fun pick(scores: Array<DoubleArray?>, parity: Int): Int? {
        val slots = (parity until SECTORS step 2).filter { scores[it] != null }
        if (slots.size < 5) return null
        val numbers = BoardScoring.numbers
        val phases = (0 until SECTORS).map { offset ->
            slots.sumOf { slot ->
                val ranks = checkNotNull(scores[slot])
                ranks[numbers[(slot - offset + SECTORS) % SECTORS] - 1] - ranks.max()
            } / slots.size
        }
        val order = phases.indices.sortedByDescending(phases::get)
        val margin = kotlin.math.round((phases[order[0]] - phases[order[1]]) * 1_000_000) / 1_000_000
        return order[0].takeIf { margin >= .02 }
    }
}
