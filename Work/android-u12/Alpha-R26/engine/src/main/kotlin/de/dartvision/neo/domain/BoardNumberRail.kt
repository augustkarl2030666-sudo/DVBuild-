package de.dartvision.neo.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class BoardNumberRailWindow(
    val slot: Int, val middleRow: Int, val slope: Double, val fitColumns: Int, val checkColumns: Int,
) {
    init {
        require(slot in 0..19 && middleRow in 0..15 && slope in -.24.. .24)
        require(fitColumns in 17..23 && checkColumns in 17..23)
    }
}

class BoardNumberRailEvidence(
    val state: BoardOrientationState,
    windows: List<BoardNumberRailWindow>,
    val glyphWindows: Int,
    readings: List<BoardNumberReading>,
    val attachedGlyphWindows: Int = 0,
    attachedReadings: List<BoardNumberReading> = emptyList(),
    val splitGlyphWindows: Int = 0,
    splitReadings: List<BoardNumberReading> = emptyList(),
) {
    val windows = windows.toList()
    val readings = readings.toList()
    val attachedReadings = attachedReadings.toList()
    val splitReadings = splitReadings.toList()

    init {
        require(this.windows.distinctBy { it.slot }.size == this.windows.size)
        require(glyphWindows in this.readings.size..this.windows.size)
        require(this.readings.all { reading -> this.windows.any { it.slot == reading.slot } })
        require(attachedGlyphWindows in this.attachedReadings.size..this.windows.size)
        require(this.attachedReadings.all { reading -> this.windows.any { it.slot == reading.slot } })
        require(splitGlyphWindows in this.splitReadings.size..attachedGlyphWindows)
        require(this.splitReadings.all { reading -> this.windows.any { it.slot == reading.slot } })
    }
}

/** Locates a thin, bright outer rail in an outward-up radial window. */
object BoardNumberRail {
    private const val SIDE = BoardNumberWindows.SIDE
    private const val MAX_CENTER = 15
    private const val MAX_ROW = 18
    private const val MIN_COLUMNS = 17
    private const val MIN_WINDOWS = 14

    fun measure(slot: Int, pixels: ByteArray): BoardNumberRailWindow? {
        require(slot in 0..19 && pixels.size == SIDE * SIDE)
        val contrast = IntArray((MAX_ROW + 1) * SIDE)
        for (x in 1 until SIDE - 1) {
            for (row in 0..MAX_ROW) contrast[row * SIDE + x] = ridgeContrast(pixels, x, row)
        }
        var bestMiddle = 0
        var bestSlope = 0.0
        var bestCount = 0
        var bestStrength = 0
        for (middle in 0..MAX_CENTER) {
            for (step in -6..6) {
                val slope = step * .04
                var columns = 0
                var score = 0
                for (x in 2 until SIDE - 1 step 2) {
                    val row = railRow(middle, slope, x)
                    if (row !in 0..MAX_ROW) continue
                    val support = contrast[row * SIDE + x]
                    if (support > 0) columns++
                    score += support
                }
                if (columns > bestCount || (columns == bestCount && score > bestStrength)) {
                    bestMiddle = middle
                    bestSlope = slope
                    bestCount = columns
                    bestStrength = score
                }
            }
        }
        if (bestCount < MIN_COLUMNS) return null
        val checkColumns = (1 until SIDE - 1 step 2).count { x ->
            val row = railRow(bestMiddle, bestSlope, x)
            row in 0..MAX_ROW && contrast[row * SIDE + x] > 0
        }
        return if (checkColumns >= MIN_COLUMNS) BoardNumberRailWindow(slot, bestMiddle, bestSlope, bestCount, checkColumns) else null
    }

    fun isDistributed(windows: List<BoardNumberRailWindow>): Boolean {
        if (windows.size < MIN_WINDOWS) return false
        val bySlot = windows.associateBy { it.slot }
        val adjacent = windows.count { w -> bySlot[(w.slot + 1) % 20]?.let { abs(w.middleRow - it.middleRow) <= 4 } == true }
        return adjacent >= 10
    }

    fun keepInside(pixels: ByteArray, rail: BoardNumberRailWindow): ByteArray {
        require(pixels.size == SIDE * SIDE)
        val result = pixels.copyOf()
        for (x in 0 until SIDE) {
            val end = railRow(rail.middleRow, rail.slope, x) + 2
            for (y in 0..end) result[y * SIDE + x] = 0
        }
        return result
    }

    fun keepAttachedGlyphs(mask: BooleanArray, rail: BoardNumberRailWindow): BooleanArray? =
        BoardNumberGlyphs.keepRailAttached(mask, IntArray(SIDE) { x -> railRow(rail.middleRow, rail.slope, x) + 2 })

    private fun railRow(middle: Int, slope: Double, x: Int): Int {
        val dx = x + .5 - SIDE / 2
        return (middle + slope * dx + .00255 * dx * dx).roundToInt()
    }

    private fun ridgeContrast(pixels: ByteArray, x: Int, row: Int): Int {
        fun intensity(y: Int) = pixels[y * SIDE + x].toInt() and 255
        var peak = row
        for (candidate in max(0, row - 1)..row + 1) {
            if (intensity(candidate) > intensity(peak)) peak = candidate
        }
        val inside = minOf(intensity(peak + 3), intensity(peak + 4), intensity(peak + 5))
        val outside = if (peak >= 5) minOf(intensity(peak - 3), intensity(peak - 4), intensity(peak - 5)) else 0
        val contrast = intensity(peak) - max(inside, outside)
        return if (intensity(peak) >= 110 && contrast >= 38) contrast else 0
    }
}
