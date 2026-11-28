package de.dartvision.neo.domain

import kotlin.math.PI
import kotlin.test.*

class BoardNumberWindowRotationTest {
    @Test fun sensorRotationReorientsPrintedWindowsWithoutMovingTheirSectorCenters() {
        val size = 320
        val side = BoardNumberWindows.SIDE
        val gray = ByteArray(size * size) { index -> (index % size + 2 * (index / size)).toByte() }
        val model = UnorientedRingModel(FramePoint(160.0, 160.0), 0.0, 0.0, .01, 0.0, .01)
        val sectors = RectifiedSectorEvidence(
            RectifiedSectorState.ALL_TWENTY_SUPPORTED, 20, 0.0,
            List(20) { slot -> RectifiedSectorBoundary(slot, slot * PI / 10, 0.0, false) },
            0.0, false,
        )
        fun sampler(rotation: Int) = BoardNumberWindows(size, size, gray, size, size, model, sectors, rotation)
        val original = assertNotNull(sampler(0).sample(0, BoardNumberLayout.UPRIGHT))
        val radial = assertNotNull(sampler(0).sample(0, BoardNumberLayout.RADIAL))
        for (rotation in listOf(90, 180, 270)) {
            val rotated = assertNotNull(sampler(rotation).sample(0, BoardNumberLayout.UPRIGHT))
            val expected = ByteArray(side * side) { index ->
                val row = index / side
                val column = index % side
                val source = when (rotation) {
                    90 -> (side - 1 - column) * side + row
                    180 -> (side - 1 - row) * side + side - 1 - column
                    else -> column * side + side - 1 - row
                }
                original[source]
            }
            assertContentEquals(expected, rotated)
            assertContentEquals(radial, sampler(rotation).sample(0, BoardNumberLayout.RADIAL))
        }
    }
}
