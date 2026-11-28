package de.dartvision.neo.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardNumberGlyphsTest {
    private val side = BoardNumberWindows.SIDE

    @Test fun splitsTwoFullHeightGlyphsOnlyAtAnObservedGap() {
        val mask = BooleanArray(side * side)
        for (y in 8..27) for (x in 15..17) mask[y * side + x] = true
        for (y in 10..29) for (x in 24..32) mask[y * side + x] = true
        val (left, right) = assertNotNull(BoardNumberGlyphs.splitDigits(mask))
        assertEquals(60, left.count { it })
        assertEquals(180, right.count { it })
        assertTrue(left.indices.all { mask[it] == (left[it] || right[it]) && !(left[it] && right[it]) })
        for (x in 17..24) mask[18 * side + x] = true
        assertNull(BoardNumberGlyphs.splitDigits(mask))
    }

    @Test fun rejectsASeparateShortMarkOrMultipleGaps() {
        val mask = BooleanArray(side * side)
        for (y in 6..28) for (x in 12..15) mask[y * side + x] = true
        for (y in 7..12) for (x in 25..29) mask[y * side + x] = true
        assertNull(BoardNumberGlyphs.splitDigits(mask))
        for (y in 6..28) for (x in 25..29) mask[y * side + x] = true
        for (y in 6..28) for (x in 34..37) mask[y * side + x] = true
        assertNull(BoardNumberGlyphs.splitDigits(mask))
    }
}
