package de.dartvision.neo.domain

import org.junit.Assert.*
import org.junit.Test

/** Synthetic analyzer clock; not sensor capture time or Android scheduling evidence. */
class FrameProcessingAgeTest {
    private val limit = 1_200_000_000L
    @Test fun deadlineStartsAtReceiptNotPublication() {
        assertEquals(1200L, remainingProcessingMillis(0L, 0L, limit) ?: -1L)
        assertEquals(300L, remainingProcessingMillis(10L, 900_000_010L, limit) ?: -1L)
        assertEquals(0L, remainingProcessingMillis(10L, limit+9L, limit) ?: -1L)
        assertNull(remainingProcessingMillis(10L, limit+10L, limit))
        assertNull(remainingProcessingMillis(10L, limit+11L, limit))
    }
    @Test fun rejectsReversedOrInvalidClocks() {
        assertNull(remainingProcessingMillis(-1L, 0L, limit))
        assertNull(remainingProcessingMillis(1L, 0L, limit))
        assertNull(remainingProcessingMillis(0L, Long.MIN_VALUE, limit))
        assertNull(remainingProcessingMillis(0L, 0L, 0L))
        assertNull(remainingProcessingMillis(0L, 0L, -1L))
    }
    @Test fun noOverflowAtLongLimits() {
        assertEquals(0L, remainingProcessingMillis(Long.MAX_VALUE-1, Long.MAX_VALUE, 2L) ?: -1L)
        assertNull(remainingProcessingMillis(0L, Long.MAX_VALUE, limit))
        assertEquals(Long.MAX_VALUE/1_000_000, remainingProcessingMillis(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE) ?: -1L)
    }
}
