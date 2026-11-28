package de.dartvision.neo.domain

import kotlin.test.*

class OpticalEvidenceIsolationTest {
    private fun pixels(marks: Int = 0): ByteArray {
        val side = BoardLumaSampler.SIDE
        return ByteArray(side * side) { i ->
            val x = i % side; val y = i / side
            if ((marks >= 1 && x in 55..58 && y in 55..80) ||
                (marks >= 2 && x in 88..91 && y in 66..88)) 64.toByte() else 140.toByte()
        }
    }
    private fun sample(id: Long, marks: Int = 0) = BoardLumaSample(1, id, id * 200_000_000, pixels(marks))
    @Test fun mutatingInputBufferCannotChangeBaseline() {
        val raw = pixels()
        val tracker = BoardImageChangeTracker()
        tracker.observe(BoardLumaSample(1, 1, 200_000_000, raw))
        pixels(2).copyInto(raw)
        assertEquals(BoardImageChangeState.TRANSIENT, tracker.observe(sample(2, 2))!!.state)
        assertEquals(2, tracker.observe(sample(3, 2))!!.addedRegions.size)
    }
    @Test fun mutatingInputBufferCannotChangeSample() {
        val raw = pixels()
        val sample = BoardLumaSample(1, 1, 200_000_000, raw)
        val index = 60 * BoardLumaSampler.SIDE + 56
        raw[index] = 0
        assertEquals(140, sample.luma(index))
    }
    private fun tryClear(observation: BoardImageChangeObservation) {
        try { (observation.regions as MutableList<BoardChangeRegion>).clear() }
        catch (_: UnsupportedOperationException) {} catch (_: ClassCastException) {}
    }
    @Test fun changingPublishedRegionsCannotEraseRemovalEvidence() {
        val tracker = BoardImageChangeTracker()
        tracker.observe(sample(1)); tracker.observe(sample(2, 2))
        val confirmed = tracker.observe(sample(3, 2))!!
        assertEquals(2, confirmed.regions.size)
        val expected = confirmed.regions.toList()
        tryClear(confirmed)
        assertEquals(BoardImageChangeState.TRANSIENT, tracker.observe(sample(4))!!.state)
        val cleared = tracker.observe(sample(5))!!
        assertEquals(BoardImageChangeState.RETURNED_TO_REFERENCE, cleared.state)
        assertEquals(expected, cleared.removedRegions)
    }
    @Test fun changingPublishedRegionsCannotInventNewAdditions() {
        val tracker = BoardImageChangeTracker()
        tracker.observe(sample(1)); tracker.observe(sample(2, 2))
        val confirmed = tracker.observe(sample(3, 2))!!
        tryClear(confirmed)
        val repeated = tracker.observe(sample(4, 2))!!
        assertEquals(BoardImageChangeState.PERSISTENT, repeated.state)
        assertTrue(repeated.addedRegions.isEmpty())
        assertEquals(2, repeated.regions.size)
    }
}
