package de.dartvision.neo.domain

import kotlin.math.ceil
import kotlin.math.floor

/** Proposes one higher-resolution search area. The detector still has to prove its geometry. */
object BoardAnalysisRegion {
    private const val NEIGHBOR_RADIUS = 8
    private const val MIN_OPPOSITE_PIXELS = 4
    private const val MIN_COLOR_SUPPORT = 24

    fun suggest(
        frameCrop: FrameCrop, width: Int, height: Int, colors: ByteArray?,
        annulus: FrameCrop?, annulusIsOuter: Boolean,
    ): FrameCrop? {
        require(width in 2..320 && height in 2..320)
        require(colors == null || colors.size == width * height)
        require(annulus == null || annulus.right <= width && annulus.bottom <= height)
        val bounds = if (annulusIsOuter && annulus != null) annulus else {
            val colorsBounds = colors?.let { chromaticBounds(it, width, height) } ?: return null
            if (annulus != null && colorsBounds.width.toDouble() / annulus.width in .72..1.42 &&
                colorsBounds.height.toDouble() / annulus.height in .72..1.42) annulus else colorsBounds
        }
        if (bounds.width < 24 || bounds.height < 20) return null
        val horizontal = bounds.width * .35
        val vertical = bounds.height * .35
        val xScale = frameCrop.width.toDouble() / width
        val yScale = frameCrop.height.toDouble() / height
        val search = FrameCrop(
            frameCrop.left + floor((bounds.left - horizontal).coerceAtLeast(0.0) * xScale).toInt(),
            frameCrop.top + floor((bounds.top - vertical).coerceAtLeast(0.0) * yScale).toInt(),
            frameCrop.left + ceil((bounds.right + horizontal) * xScale).toInt().coerceAtMost(frameCrop.width),
            frameCrop.top + ceil((bounds.bottom + vertical) * yScale).toInt().coerceAtMost(frameCrop.height),
        )
        return search.takeIf {
            frameCrop.contains(it) && it.width.toLong() * it.height < frameCrop.width.toLong() * frameCrop.height * .88
        }
    }

    private fun chromaticBounds(colors: ByteArray, width: Int, height: Int): FrameCrop? {
        val stride = width + 1
        val red = IntArray(stride * (height + 1))
        val green = IntArray(red.size)
        for (y in 0 until height) {
            var redInRow = 0
            var greenInRow = 0
            for (x in 0 until width) {
                when (colors[y * width + x].toInt()) {
                    1 -> redInRow++
                    2 -> greenInRow++
                }
                val i = (y + 1) * stride + x + 1
                red[i] = red[i - stride] + redInRow
                green[i] = green[i - stride] + greenInRow
            }
        }
        if (minOf(red.last(), green.last()) < MIN_COLOR_SUPPORT) return null
        val supportedRed = HueHistogram(width, height)
        val supportedGreen = HueHistogram(width, height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                when (colors[y * width + x].toInt()) {
                    1 -> if (oppositeCount(green, stride, width, height, x, y) >= MIN_OPPOSITE_PIXELS) supportedRed.add(x, y)
                    2 -> if (oppositeCount(red, stride, width, height, x, y) >= MIN_OPPOSITE_PIXELS) supportedGreen.add(x, y)
                }
            }
        }
        if (minOf(supportedRed.count, supportedGreen.count) < MIN_COLOR_SUPPORT) return null
        val a = supportedRed.bounds()
        val b = supportedGreen.bounds()
        return FrameCrop((a.left + b.left) / 2, (a.top + b.top) / 2,
            (a.right + b.right + 1) / 2, (a.bottom + b.bottom + 1) / 2)
    }

    private fun oppositeCount(integral: IntArray, stride: Int, width: Int, height: Int, x: Int, y: Int): Int {
        val left = (x - NEIGHBOR_RADIUS).coerceAtLeast(0)
        val right = (x + NEIGHBOR_RADIUS + 1).coerceAtMost(width)
        val top = (y - NEIGHBOR_RADIUS).coerceAtLeast(0) * stride
        val bottom = (y + NEIGHBOR_RADIUS + 1).coerceAtMost(height) * stride
        return integral[bottom + right] - integral[bottom + left] - integral[top + right] + integral[top + left]
    }

    private class HueHistogram(width: Int, height: Int) {
        private val columns = IntArray(width)
        private val rows = IntArray(height)
        var count = 0
            private set

        fun add(x: Int, y: Int) {
            columns[x]++
            rows[y]++
            count++
        }

        fun bounds(): FrameCrop = FrameCrop(
            position(columns, .01), position(rows, .01), position(columns, .99) + 1, position(rows, .99) + 1,
        )

        private fun position(histogram: IntArray, quantile: Double): Int {
            val target = (count - 1) * quantile
            var cumulative = 0
            for (i in histogram.indices) {
                cumulative += histogram[i]
                if (cumulative > target) return i
            }
            error("Color histogram count changed")
        }
    }
}
