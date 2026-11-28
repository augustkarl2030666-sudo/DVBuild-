package de.dartvision.neo.domain

import kotlin.test.*

class ShotSafetyBoundaryTest {
    @Test fun blankEventIdsNeverAccepted() {
        val safety = ShotSafety()
        for (id in listOf("", " ", "\t\r\n", "\u2003", "\u00a0")) {
            assertIs<ShotDecision.Rejected>(safety.decision(TipEvidence(id, Hit.single(20), 1.0, 0)))
        }
    }
    @Test fun invalidThresholdRejectedAtConstruction() {
        for (threshold in listOf(-0.1, 1.0001, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { ShotSafety(threshold) }
        }
    }
    @Test fun originalConfidenceBoundaryPreserved() {
        val safety = ShotSafety()
        for (confidence in listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, -1.0, 0.9949999, 1.0001)) {
            assertEquals(ShotDecision.Rejected(ShotRejection.LOW_CONFIDENCE), safety.decision(TipEvidence("e", Hit.BULL, confidence, 0)))
        }
        for (confidence in listOf(0.995, 1.0)) {
            assertEquals(ShotDecision.Accepted(Hit.BULL, "e"), safety.decision(TipEvidence("e", Hit.BULL, confidence, 0)))
        }
    }
    @Test fun staleEvidenceAndMissingHitNeverAccepted() {
        val safety = ShotSafety()
        safety.invalidateCalibration()
        assertEquals(ShotDecision.Rejected(ShotRejection.STALE_CALIBRATION), safety.decision(TipEvidence("e", Hit.BULL, 1.0, 0)))
        assertEquals(ShotDecision.Rejected(ShotRejection.STALE_CALIBRATION), safety.decision(TipEvidence("e", Hit.BULL, 1.0, 2)))
        assertEquals(ShotDecision.Rejected(ShotRejection.NO_TIP), safety.decision(TipEvidence("e", null, 1.0, 1)))
    }
    @Test fun explicitCommitAndIdempotencePreserved() {
        val safety = ShotSafety()
        val proof = TipEvidence("e", Hit.triple(20), 1.0, 0)
        assertIs<ShotDecision.Accepted>(safety.decision(proof))
        assertIs<ShotDecision.Accepted>(safety.decision(proof)) // decision alone is not a commit
        safety.markCommitted("e")
        safety.markCommitted("e")
        safety.invalidateCalibration()
        assertEquals(ShotDecision.Rejected(ShotRejection.DUPLICATE), safety.decision(proof.copy(calibrationRevision=1)))
        assertFailsWith<IllegalArgumentException> { safety.markCommitted(" ") }
        assertIs<ShotDecision.Accepted>(safety.decision(proof.copy(eventId="different", calibrationRevision=1)))
    }
    @Test fun validCustomThresholdsRetainPreviousSemantics() {
        for (threshold in listOf(0.0, 0.995, 1.0)) {
            val safety = ShotSafety(threshold)
            assertIs<ShotDecision.Accepted>(safety.decision(TipEvidence("e", Hit.single(1), threshold, 0)))
        }
    }
}
