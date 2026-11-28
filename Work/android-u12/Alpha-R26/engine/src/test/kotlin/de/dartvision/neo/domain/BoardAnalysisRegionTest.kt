package de.dartvision.neo.domain

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.test.*

class BoardAnalysisRegionTest {
    private val side = 240
    private val frame = FrameCrop(20, 8, 740, 728)

    private fun huePattern() = ByteArray(side * side) { index ->
        val x = index % side
        val y = index / side
        val dx = (x - 100).toDouble()
        val dy = (y - 120).toDouble()
        val radius = hypot(dx, dy)
        when {
            x < 25 -> 1
            radius in 39.0..43.0 || radius in 24.0..27.0 -> {
                val sector = ((atan2(dy, dx) + PI) / (PI / 10)).toInt()
                (1 + sector % 2).toByte()
            }
            else -> 0
        }
    }

    @Test fun nearbyOppositeColorsFindABoardShapedRegionWithoutTheRedBackground() {
        val region = assertNotNull(BoardAnalysisRegion.suggest(frame, side, side, huePattern(), null, false))
        assertTrue(region.left in 90..116 && region.right in 524..557, region.toString())
        assertTrue(region.top in 145..173 && region.bottom in 566..592, region.toString())
    }

    @Test fun rejectsLargeUnchangedAndOneColorRegionsAndPrefersAKnownOuterRing() {
        assertNull(BoardAnalysisRegion.suggest(frame, side, side, ByteArray(side * side) { 1 }, null, false))
        assertNull(BoardAnalysisRegion.suggest(frame, side, side, null, FrameCrop(6, 6, 234, 234), true))
        val known = assertNotNull(BoardAnalysisRegion.suggest(frame, side, side, null, FrameCrop(60, 80, 140, 160), true))
        assertEquals(FrameCrop(116, 164, 524, 572), known)
    }
}
