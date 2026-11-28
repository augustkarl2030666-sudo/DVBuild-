package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class RectifiedSectorFinderTest {
    private val w = 320
    private val h = 240
    private val radii = listOf(.56, .62, .94, 1.0)
    private val phase = .107
    private val model = UnorientedRingModel(FramePoint(155.0, 119.0), -.0018, .0011, .012, .0017, .014)

    private fun wrap(angle: Double) = ((angle % (2 * PI)) + 2 * PI) % (2 * PI)

    private fun scene(count: Int, dividerGap: Boolean = false): ByteArray = ByteArray(w * h) { index ->
        val p = model.toRingCoordinates(FramePoint((index % w).toDouble(), (index / w).toDouble()))
        if (p == null) 105.toByte() else {
            val angle = wrap(atan2(p.y, p.x) - phase)
            val r = hypot(p.x, p.y)
            val sector = floor(angle * count / (2 * PI)).toInt()
            (when {
                r > 1.0 || r < .10 -> 100
                dividerGap && angle < 2 * PI / 5 && r > .64 -> 120
                sector % 2 == 0 -> 219
                else -> 30
            }).toByte()
        }
    }

    private fun spokes(count: Int): List<RadialLineSegment> = List(count) { index ->
        val angle = phase + index * 2 * PI / count
        val near = model.toImageCoordinates(FramePoint(.30 * cos(angle), .30 * sin(angle)))!!
        val far = model.toImageCoordinates(FramePoint(.88 * cos(angle), .88 * sin(angle)))!!
        if (index % 2 == 0) RadialLineSegment(near.x, near.y, far.x, far.y)
        else RadialLineSegment(far.x, far.y, near.x, near.y)
    }

    @Test fun projectiveRoundTripUsesTheSameRingCoordinateSystem() {
        for (i in 0 until 20) {
            val alpha = i * PI / 10
            val original = FramePoint(cos(alpha), sin(alpha))
            val back = model.toRingCoordinates(model.toImageCoordinates(original)!!)!!
            assertEquals(original.x, back.x, 1e-10)
            assertEquals(original.y, back.y, 1e-10)
        }
        assertNull(model.toImageCoordinates(FramePoint(Double.NaN, 0.0)))
    }

    @Test fun projectivelyWarpedTwentySectorBoardSupportsAllDirectedBoundaries() {
        val lines = spokes(20)
        val result = RectifiedSectorFinder.find(w, h, scene(20), model, radii, lines + lines.take(5)) {
            error("Sufficient analysis lines should not trigger supplemental extraction")
        }
        assertEquals(RectifiedSectorState.ALL_TWENTY_SUPPORTED, result.state)
        assertEquals(20, result.lineSupportedDirections)
        assertEquals(20, result.boundaries.size)
    }

    @Test fun supplementalLinesRecoverThePhaseAndStillRequireIndependentPixelEvidence() {
        val lines = spokes(20)
        val recovered = RectifiedSectorFinder.find(w, h, scene(20), model, radii, lines.take(8)) { lines.drop(8) }
        assertEquals(8, recovered.initialLineSupportedDirections)
        assertEquals(12, recovered.additionalLineCount)
        assertEquals(20, recovered.lineSupportedDirections)
        assertEquals(RectifiedSectorState.ALL_TWENTY_SUPPORTED, recovered.state)

        for (count in listOf(16, 18, 22, 24)) {
            val other = RectifiedSectorFinder.find(w, h, scene(count), model, radii, lines.take(8)) { lines.drop(8) }
            assertNotEquals(RectifiedSectorState.ALL_TWENTY_SUPPORTED, other.state)
        }
        val gap = RectifiedSectorFinder.find(w, h, scene(20, dividerGap = true), model, radii, lines.take(8)) { lines.drop(8) }
        assertEquals(RectifiedSectorState.PARTIAL, gap.state)
        val duplicates = RectifiedSectorFinder.find(w, h, scene(20), model, radii, lines.take(8)) {
            List(4) { lines.take(8) }.flatten()
        }
        assertEquals(8, duplicates.lineSupportedDirections)
        assertEquals(RectifiedSectorState.INSUFFICIENT_LINES, duplicates.state)
    }

    @Test fun incorrectSectorCountsAndAnOccludedRadialBandDoNotPass() {
        for (count in listOf(16, 18, 22, 24)) {
            assertNotEquals(RectifiedSectorState.ALL_TWENTY_SUPPORTED,
                RectifiedSectorFinder.find(w, h, scene(count), model, radii, spokes(count)).state)
        }
        val gap = RectifiedSectorFinder.find(w, h, scene(20, dividerGap = true), model, radii, spokes(20))
        assertEquals(RectifiedSectorState.PARTIAL, gap.state)
        assertTrue(gap.boundaries.size in 12..19)
    }

    @Test fun duplicatedDirectionsAndLinesWithoutPixelSupportCannotForgeASectorPattern() {
        val lines = spokes(20)
        val duplicated = List(5) { lines.take(6) }.flatten()
        assertEquals(RectifiedSectorState.INSUFFICIENT_LINES,
            RectifiedSectorFinder.find(w, h, scene(20), model, radii, duplicated).state)
        val flat = RectifiedSectorFinder.find(w, h, ByteArray(w*h) { 100.toByte() }, model, radii, lines)
        assertEquals(RectifiedSectorState.PARTIAL, flat.state)
        assertTrue(flat.boundaries.isEmpty())
    }
}
