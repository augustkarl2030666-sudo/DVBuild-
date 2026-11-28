package de.dartvision.neo.domain

import kotlin.test.*

class BoardImageChangeTrackerTest {
    private fun image(
        id: Long, revision: Long = 1, offset: Int = 0, darts: Int = 0, wide: Boolean = false,
        first: Boolean = darts >= 1, second: Boolean = darts >= 2,
    ): BoardLumaSample {
        val side = BoardLumaSampler.SIDE
        val pixels = ByteArray(side * side) { pos ->
            val x = pos % side
            val y = pos / side
            val mark = wide && x in 35..100 && y in 35..100 ||
                first && x in 55..58 && y in 55..80 ||
                second && x in 88..91 && y in 66..88
            ((if (mark) 64 else 140 + x % 9) + offset).toByte()
        }
        return BoardLumaSample(revision, id, id * 200_000_000, pixels)
    }

    @Test fun tracksVisibleChangesWithoutAssigningHitsAndRecoversTheBaseline() {
        val tracker = BoardImageChangeTracker()
        fun state(id: Long, offset: Int = 0, darts: Int = 0, wide: Boolean = false) =
            tracker.observe(image(id, offset = offset, darts = darts, wide = wide))!!
        assertEquals(BoardImageChangeState.BASELINE, state(1).state)
        val illumination = state(2, offset = 18)
        assertEquals(BoardImageChangeState.QUIET, illumination.state)
        assertEquals(18, illumination.globalLumaOffset)
        assertEquals(BoardImageChangeState.TRANSIENT, state(3, darts = 1).state)
        assertEquals(BoardImageChangeState.QUIET, state(4).state)
        assertEquals(BoardImageChangeState.TRANSIENT, state(5, darts = 1).state)
        val one = state(6, darts = 1)
        assertEquals(BoardImageChangeState.PERSISTENT, one.state)
        assertEquals(1, one.regions.size)
        assertEquals(BoardImageChangeState.TRANSIENT, state(7, darts = 2).state)
        val two = state(8, darts = 2)
        assertEquals(BoardImageChangeState.PERSISTENT, two.state)
        assertEquals(2, two.regions.size)
        assertEquals(BoardImageChangeState.OBSTRUCTED, state(9, wide = true).state)
        assertEquals(BoardImageChangeState.TRANSIENT, state(10).state)
        assertEquals(BoardImageChangeState.RETURNED_TO_REFERENCE, state(11).state)
    }

    @Test fun rejectsStaleVectorsAndRecapturesAfterCalibrationChangeOrGap() {
        val tracker = BoardImageChangeTracker()
        tracker.observe(image(1))
        tracker.observe(image(2, darts = 1))
        assertNull(tracker.observe(image(2, darts = 2)))
        assertEquals(BoardImageChangeState.BASELINE, tracker.observe(image(3, revision = 2, darts = 1))!!.state)
        assertNull(tracker.observe(image(4, revision = 1, darts = 2)))
        assertEquals(BoardImageChangeState.OBSTRUCTED, tracker.observe(image(5, revision = 2, offset = 42, darts = 1))!!.state)
        assertEquals(BoardImageChangeState.BASELINE, tracker.observe(image(15, revision = 2))!!.state)
    }

    @Test fun reportsOnlyNewlyConfirmedRegionalAdditionsAndRemovals() {
        val tracker = BoardImageChangeTracker()
        fun step(id: Long, first: Boolean = false, second: Boolean = false) =
            tracker.observe(image(id, first = first, second = second))!!
        step(1)
        assertTrue(step(2, first = true).addedRegions.isEmpty())
        val one = step(3, first = true)
        assertEquals(1, one.addedRegions.size)
        assertEquals(one.regions, one.addedRegions)
        assertTrue(step(4, first = true).addedRegions.isEmpty())
        assertTrue(step(5, first = true, second = true).addedRegions.isEmpty())
        val two = step(6, first = true, second = true)
        assertEquals(2, two.regions.size)
        assertEquals(1, two.addedRegions.size)
        assertNotEquals(one.addedRegions.single(), two.addedRegions.single())
        assertTrue(two.removedRegions.isEmpty())
        assertTrue(step(7, second = true).removedRegions.isEmpty())
        val oneRemoved = step(8, second = true)
        assertEquals(one.addedRegions, oneRemoved.removedRegions)
        assertTrue(oneRemoved.addedRegions.isEmpty())
        assertTrue(step(9).removedRegions.isEmpty())
        val cleared = step(10)
        assertEquals(BoardImageChangeState.RETURNED_TO_REFERENCE, cleared.state)
        assertEquals(two.addedRegions, cleared.removedRegions)
        assertTrue(step(11).removedRegions.isEmpty())
    }
}
