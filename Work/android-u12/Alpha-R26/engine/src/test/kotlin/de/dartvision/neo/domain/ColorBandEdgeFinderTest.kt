package de.dartvision.neo.domain

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ColorBandEdgeFinderTest {
    private val size = 144
    private val center = FramePoint(71.7, 70.4)
    private val proposedInner = ImageEllipse(center, 40.0, 32.0, 0.0)
    private val proposedOuter = ImageEllipse(center, 48.0, 39.0, 0.0)

    private fun mask(includes: (Double, Double) -> Boolean) = ByteArray(size * size) { index ->
        if (includes(index % size - center.x, index / size - center.y)) 255.toByte() else 0
    }

    @Test
    fun rawTransitionsRecoverBothEdgesFromDisplacedContourProposals() {
        val pixels = mask { x, y ->
            hypot(x / 41.0, y / 33.0) >= 1.0 && hypot(x / 49.0, y / 40.0) <= 1.0
        }
        val measurement = assertNotNull(ColorBandEdgeFinder.find(size, size, pixels, proposedInner, proposedOuter))
        assertTrue(measurement.inside.checkRayCount >= 27)
        assertTrue(measurement.outside.checkRayCount >= 27)
        assertTrue(measurement.inside.ellipse.normalResidual(FramePoint(center.x, center.y + 33.0)) < 1.0)
        assertTrue(measurement.outside.ellipse.normalResidual(FramePoint(center.x + 49.0, center.y)) < 1.0)
    }

    @Test
    fun missingRawBandAndLargeOcclusionCannotInheritContourEvidence() {
        val filled = mask { x, y -> hypot(x / 48.0, y / 39.0) <= 1.0 }
        val occluded = mask { x, y ->
            val angle = atan2(y, x)
            angle !in -PI / 4..PI / 4 &&
                hypot(x / 40.0, y / 32.0) >= 1.0 && hypot(x / 48.0, y / 39.0) <= 1.0
        }
        assertNull(ColorBandEdgeFinder.find(size, size, filled, proposedInner, proposedOuter))
        assertNull(ColorBandEdgeFinder.find(size, size, occluded, proposedInner, proposedOuter))
    }

    @Test
    fun structuralProposalRecoversBothSidesOfInterruptedBandsAtTwoImageScales() {
        for (radius in listOf(45.0, 78.0)) {
            val dimension = 200
            val origin = FramePoint(99.3, 98.4)
            val pixels = ByteArray(dimension * dimension) { index ->
                val x = index % dimension - origin.x
                val y = index / dimension - origin.y
                val angle = (atan2(y / .78, x) + 2 * PI) % (2 * PI)
                val sector = angle * 20 / (2 * PI)
                val fraction = sector - floor(sector)
                val distance = hypot(x, y / .78)
                if (distance in (.91 * radius)..radius && fraction in .12.. .88) {
                    if (sector.toInt() % 2 == 0) 1 else 2
                } else 0
            }
            val shifted = FramePoint(origin.x - 1.75, origin.y + 1.1)
            val proposal = ImageEllipse(shifted, radius * .97, radius * .78, 0.0)
            val measurement = assertNotNull(ColorBandEdgeFinder.findAroundStructure(dimension, dimension, pixels, origin, proposal))
            assertTrue(measurement.inside.checkRayCount >= 18)
            assertTrue(measurement.outside.checkRayCount >= 18)
            assertTrue(measurement.inside.ellipse.normalResidual(FramePoint(origin.x + .91 * radius, origin.y)) < 1.1)
            assertTrue(measurement.outside.ellipse.normalResidual(FramePoint(origin.x + radius, origin.y)) < 1.1)
        }
    }

    @Test
    fun oneHueAndAnUnpairedColoredDiskDoNotSupportAStructuralBand() {
        val proposal = ImageEllipse(center, 45.0, 45.0, 0.0)
        val oneHue = ByteArray(size * size) { index ->
            if (abs(hypot(index % size - center.x, index / size - center.y) - 43.0) < 2.2) 1 else 0
        }
        val disk = ByteArray(size * size) { index ->
            if (hypot(index % size - center.x, index / size - center.y) > 46.0) 0
            else if (index % size < center.x) 1 else 2
        }
        assertNull(ColorBandEdgeFinder.findAroundStructure(size, size, oneHue, center, proposal))
        assertNull(ColorBandEdgeFinder.findAroundStructure(size, size, disk, center, proposal))
    }
}
