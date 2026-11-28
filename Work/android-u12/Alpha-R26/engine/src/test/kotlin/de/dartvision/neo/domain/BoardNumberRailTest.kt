package de.dartvision.neo.domain

import kotlin.math.roundToInt
import kotlin.test.*

class BoardNumberRailTest {
    private val side = BoardNumberWindows.SIDE

    @Test fun findsTheOuterCurveAndKeepsStrokesFartherInward() {
        val pixels = ByteArray(side * side) { 34 }
        for (x in 0 until side) {
            val dx = x - 23.5
            val y = (5 + .12 * dx + .00255 * dx * dx).roundToInt()
            pixels[y * side + x] = 225.toByte()
            pixels[(y + 1) * side + x] = 180.toByte()
        }
        for (y in 13..30) pixels[y * side + 22] = 190.toByte()
        val measured = assertNotNull(BoardNumberRail.measure(4, pixels))
        assertEquals(4, measured.slot)
        assertTrue(measured.fitColumns >= 20 && measured.checkColumns >= 20)
        assertTrue(measured.middleRow in 4..6)
        val separated = BoardNumberRail.keepInside(pixels, measured)
        assertTrue((0 until 10).all { y -> (0 until side).all { x -> (separated[y * side + x].toInt() and 255) < 100 } })
        assertTrue((13..30).all { y -> separated[y * side + 22] == pixels[y * side + 22] })
    }

    @Test fun rejectsMissingRailOrAnIsolatedBrightGlyph() {
        val blank = ByteArray(side * side) { 34 }
        assertNull(BoardNumberRail.measure(1, blank))
        for (y in 3..25) for (x in 15..28) blank[y * side + x] = 215.toByte()
        assertNull(BoardNumberRail.measure(1, blank))
    }

    @Test fun keepsThinRailAttachedDigitsAndDropsTheSeparateTextBehindThem() {
        val rail = BoardNumberRailWindow(4, 3, .04, 21, 21)
        val mask = BooleanArray(side * side)
        fun line(x: Int, top: Int, bottom: Int) {
            for (y in top..bottom) mask[y * side + x] = true
        }
        line(17, 7, 25)
        line(28, 7, 25)
        line(7, 17, 31)
        for (x in 32..40) mask[8 * side + x] = true
        val selected = assertNotNull(BoardNumberRail.keepAttachedGlyphs(mask, rail))
        assertEquals(38, selected.count { it })
        assertTrue((7..25).all { selected[it * side + 17] && selected[it * side + 28] })
    }

    @Test fun rejectsRailAttachedShapesCrowdedIntoTheNeighboringSectors() {
        val rail = BoardNumberRailWindow(4, 3, 0.0, 21, 21)
        val mask = BooleanArray(side * side)
        for (y in 8..25) {
            mask[y * side + 4] = true
            mask[y * side + 43] = true
        }
        assertNull(BoardNumberRail.keepAttachedGlyphs(mask, rail))
    }
}
