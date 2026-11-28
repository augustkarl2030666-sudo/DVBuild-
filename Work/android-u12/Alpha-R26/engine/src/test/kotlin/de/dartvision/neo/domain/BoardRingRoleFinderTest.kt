package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class BoardRingRoleFinderTest {
    private val size = 320
    private val model = UnorientedRingModel(FramePoint(156.0, 160.0), .0013, -.0008, .0085, .001, .0091)
    private val radii = listOf(.57, .624, .948, 1.0)
    private val phase = .08
    private val sectors = RectifiedSectorEvidence(
        RectifiedSectorState.ALL_TWENTY_SUPPORTED, 17, phase,
        List(20) { slot -> RectifiedSectorBoundary(slot, phase + slot * PI / 10, 0.0, slot % 2 == 0) },
    )

    private fun hues(mismatch: Boolean = false, bull: Boolean = true) = ByteArray(size * size) { i ->
        val p = model.toRingCoordinates(FramePoint((i % size).toDouble(), (i / size).toDouble()))
        if (p == null) 0 else {
            val r = hypot(p.x, p.y)
            val slot = floor(((atan2(p.y, p.x) - phase + 2 * PI) % (2 * PI)) / (PI / 10)).toInt()
            val hue = 1 + slot % 2
            when {
                r <= .038 && bull -> 1
                r in .045.. .096 && bull -> 2
                r in radii[0]..radii[1] -> hue
                r in radii[2]..radii[3] -> if (mismatch && slot % 5 == 0) 3 - hue else hue
                else -> 0
            }.toByte()
        }
    }

    @Test fun verifiesBothColorBandsAndMeasuresBullTransitionsInTheSamePlane() {
        val result = BoardRingRoleFinder.find(size, size, hues(), model, radii, sectors)
        assertEquals(RingBandColorState.MATCHED_ALTERNATING, result.bandState)
        assertEquals(20, result.matchedSectors)
        val bull = assertNotNull(result.bull)
        assertEquals(.041, bull.innerRadius, .012)
        assertEquals(.096, bull.outerRadius, .012)
        assertTrue(bull.checkRays >= 20)
    }

    @Test fun finerBandColorsFillUnknownSamplesButDoNotOverrideContradictions() {
        val correct = hues()
        fun expanded(colors: ByteArray) = BandHueMask(size * 2, size * 2, ByteArray(size * size * 4) { index ->
            colors[(index / (size * 2) / 2) * size + (index % (size * 2)) / 2]
        })
        val high = expanded(correct)
        val refined = ScaledBandHueMasks(high, high)
        val unknown = ByteArray(size * size) { index -> if (correct[index] == 1.toByte()) 1 else 0 }
        assertEquals(RingBandColorState.INSUFFICIENT_COLOR,
            BoardRingRoleFinder.find(size, size, unknown, model, radii, sectors).bandState)
        val combined = BoardRingRoleFinder.find(size, size, unknown, model, radii, sectors, refined)
        assertEquals(RingBandColorState.MATCHED_ALTERNATING, combined.bandState)
        assertEquals(20, combined.matchedSectors)
        val contradictory = BoardRingRoleFinder.find(size, size, hues(mismatch = true), model, radii, sectors, refined)
        assertEquals(RingBandColorState.CONTRADICTORY, contradictory.bandState)
        assertEquals(4, contradictory.conflictingSectors)

        val conflictOnlyBetweenScales = BoardRingRoleFinder.find(
            size, size, correct, model, radii, sectors,
            ScaledBandHueMasks(high, expanded(hues(mismatch = true))),
        )
        assertEquals(RingBandColorState.CONTRADICTORY, conflictOnlyBetweenScales.bandState)
        assertEquals(4, conflictOnlyBetweenScales.conflictingSectors)
    }

    @Test fun contradictoryColorsAndMissingBullRemainSeparateRejections() {
        val result = BoardRingRoleFinder.find(size, size, hues(mismatch = true, bull = false), model, radii, sectors)
        assertEquals(RingBandColorState.CONTRADICTORY, result.bandState)
        assertEquals(4, result.conflictingSectors)
        assertNull(result.bull)
    }
}
