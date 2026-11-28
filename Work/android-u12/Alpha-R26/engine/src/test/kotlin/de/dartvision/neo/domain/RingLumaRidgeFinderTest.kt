package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class RingLumaRidgeFinderTest {
    private val center = FramePoint(159.5, 119.5)
    private val edge = ImageEllipse(center, 80.0, 80.0, 0.0)

    private fun measure(scale: Int = 1, refineBright: Boolean = false, level: (Double, Double) -> Int): RingLumaProfileEvidence {
        val width = 320 * scale
        val height = 240 * scale
        val pixels = ByteArray(width * height) { index ->
            val x = (index % width + .5) / scale - .5 - center.x
            val y = (index / width + .5) / scale - .5 - center.y
            level(hypot(x, y) - 80.0, atan2(y, x)).toByte()
        }
        return RingLumaRidgeFinder.measure(width, height, pixels, 320, 240, edge, refineBright = refineBright)
    }

    @Test fun brightNarrowRingStandsOutAgainstBothSidesAtBothResolutions() {
        for (scale in listOf(1, 3)) {
            val result = measure(scale) { r, _ -> when {
                abs(r - .35) < .72 -> 205
                r < 0 -> 50
                else -> 125
            } }.bright
            assertEquals(72, result.sampledRays)
            assertTrue(result.distributed, result.toString())
            assertTrue(result.medianContrast!! >= 14)
            assertEquals(320 * scale, result.sampleWidth)
        }
    }

    @Test fun aMonotonicStepAndOneIlluminatedQuadrantCannotConfirmARing() {
        val step = measure(3) { r, _ -> if (r < 0) 50 else 185 }
        assertEquals(0, step.bright.supportedRays)
        assertEquals(0, step.dark.supportedRays)
        val local = measure(3) { r, azimuth ->
            if (azimuth in .0..(PI / 2) && abs(r) < .65) 225 else if (r < 0) 50 else 100
        }.bright
        assertTrue(local.supportedRays in 10..22, local.toString())
        assertFalse(local.distributed)
        assertFalse(measure(3) { r, _ -> if (abs(r - 5.0) < .65) 225 else 60 }.bright.distributed)
    }

    @Test fun aNarrowDarkRingIsSupportedWithUnequalBackgroundBrightness() {
        for (scale in listOf(1, 3)) {
            val result = measure(scale) { r, _ -> when {
                abs(r + .35) < .72 -> 35
                r < 0 -> 125
                else -> 195
            } }
            assertTrue(result.dark.distributed, result.dark.toString())
            assertTrue(result.dark.medianContrast!! >= 14)
            assertTrue(result.dark.medianNormalOffsetAnalysisPixels!! < 0)
            assertFalse(result.bright.distributed)
        }
    }

    @Test fun brightAndDarkArcsCannotPoolTheirQuadrantSupport() {
        val result = measure(3) { r, azimuth ->
            if (abs(r) < .65) { if (azimuth >= 0) 225 else 20 } else 125
        }
        assertTrue(result.bright.supportedRays in 25..42, result.bright.toString())
        assertTrue(result.dark.supportedRays in 25..42, result.dark.toString())
        assertFalse(result.bright.distributed)
        assertFalse(result.dark.distributed)
    }

    @Test fun boundarySamplesAreCountedOnlyWhenEveryFlankIsAvailable() {
        val clipped = ImageEllipse(FramePoint(5.0, 119.5), 15.0, 24.0, .27)
        val profiles = RingLumaRidgeFinder.measure(320, 240, ByteArray(320 * 240), 320, 240, clipped)
        for (result in listOf(profiles.bright, profiles.dark)) {
            assertTrue(result.sampledRays in 1..71)
            assertEquals(0, result.supportedRays)
            assertNull(result.medianContrast)
            assertFalse(result.distributed)
        }
    }

    @Test fun shiftedBrightRingImprovesOnHeldOutRaysInAnalysisPixelUnits() {
        val result = measure(3, refineBright = true) { r, _ -> if (abs(r + 1.0) < .65) 220 else 65 }
        val refined = assertNotNull(result.brightRefinement)
        assertEquals(36, refined.heldOutRayCount)
        assertTrue(refined.baselineMedianAnalysisPixels > .60)
        assertTrue(refined.refinedMedianAnalysisPixels < .35)
        assertTrue(refined.refinedP95AnalysisPixels <= refined.baselineP95AnalysisPixels)
        assertEquals(79.0, refined.ellipse.axisA, .4)
        assertEquals(79.0, refined.ellipse.axisB, .4)
    }

    @Test fun aRefinementCannotPassWhenOddRaysContradictTheEvenRays() {
        val result = measure(3, refineBright = true) { r, angle ->
            val ray = (angle / (2 * PI / 72)).roundToInt()
            val shift = if (ray % 2 == 0) -.9 else .9
            if (abs(r - shift) < .57) 220 else 65
        }
        assertTrue(result.bright.sampledRays == 72)
        assertNull(result.brightRefinement)
    }

    @Test fun anAlreadyCenteredBrightRingDoesNotPassAsAnImprovement() {
        val result = measure(3, refineBright = true) { r, _ -> if (abs(r) < .65) 220 else 65 }
        assertTrue(result.bright.distributed)
        assertNull(result.brightRefinement)
    }
}
