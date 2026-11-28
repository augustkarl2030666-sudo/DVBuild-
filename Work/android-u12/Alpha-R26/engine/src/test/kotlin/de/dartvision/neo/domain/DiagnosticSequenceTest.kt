package de.dartvision.neo.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiagnosticSequenceTest {
    private val first = FramePacket("camera", 100, 1, 2, FrameGeometry(640, 480, FrameCrop(0, 0, 640, 480), 90), 1.0)
    private val second = first.copy(timestampNs = first.timestampNs + 150_000_000, frameId = 7)

    @Test fun acceptsMeasuredSpacingAndRejectsDuplicatesGapsAndChangedConfigurations() {
        assertEquals(DiagnosticSequence.Spacing.ACCEPT, DiagnosticSequence.spacing(first, second))
        assertEquals(DiagnosticSequence.Spacing.EARLY, DiagnosticSequence.spacing(first, second.copy(timestampNs = 101)))
        assertEquals(DiagnosticSequence.Spacing.INVALID, DiagnosticSequence.spacing(first, second.copy(timestampNs = 100)))
        assertEquals(DiagnosticSequence.Spacing.INVALID, DiagnosticSequence.spacing(first, second.copy(frameId = 1)))
        assertEquals(DiagnosticSequence.Spacing.INVALID, DiagnosticSequence.spacing(first, second.copy(timestampNs = 450_000_101)))
        assertEquals(DiagnosticSequence.Spacing.INVALID, DiagnosticSequence.spacing(first, second.copy(generationId = 3)))
        assertEquals(DiagnosticSequence.Spacing.INVALID, DiagnosticSequence.spacing(first, second.copy(cameraId = "other")))
        assertEquals(DiagnosticSequence.Spacing.INVALID, DiagnosticSequence.spacing(first, second.copy(zoomStateRatio = 1.1)))
        assertEquals(DiagnosticSequence.Spacing.INVALID, DiagnosticSequence.spacing(first, second.copy(geometry = first.geometry.copy(rotationDegrees = 180))))
    }

    @Test fun validatesOnlyCompleteOrderedSequencesWithBoundedImageDimensions() {
        val sequence = List(12) { index -> first.copy(timestampNs = first.timestampNs + index * 150_000_000L, frameId = index + 1L) }
        assertTrue(DiagnosticSequence.isComplete(sequence))
        assertFalse(DiagnosticSequence.isComplete(sequence.dropLast(1)))
        assertFalse(DiagnosticSequence.isComplete(sequence.reversed()))
        val large = FrameGeometry(1200, 1200, FrameCrop(0, 0, 1200, 1200), 90)
        assertFalse(DiagnosticSequence.isComplete(sequence.map { it.copy(geometry = large) }))
    }
}
