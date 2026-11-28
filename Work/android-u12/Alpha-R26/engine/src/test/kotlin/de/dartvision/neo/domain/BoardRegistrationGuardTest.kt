package de.dartvision.neo.domain

import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.test.*

class BoardRegistrationGuardTest {
    private fun scene(
        id: Long, revision: Long = 1, shift: Int = 0, brightness: Int = 0,
        localMark: Boolean = false, flat: Boolean = false,
    ): BoardLumaSample {
        val side = BoardLumaSampler.SIDE
        val data = ByteArray(side * side) { offset ->
            val rawX = offset % side
            val rawY = offset / side
            val x = rawX + .5 - side / 2 - shift
            val y = rawY + .5 - side / 2
            val radius = hypot(x, y) / (side / 2)
            val darkSector = floor((atan2(y, x) + PI) / (PI / 10)).toInt() % 2 == 0
            val rim = radius in .52.. .59 || radius in .86.. .94
            val level = when {
                flat -> 110
                localMark && rawX in 105..112 && rawY in 72..80 -> 55
                rim -> if (darkSector) 114 else 157
                darkSector -> 32
                else -> 199
            }
            (level + brightness).toByte()
        }
        return BoardLumaSample(revision, id, id * 200_000_000, data)
    }

    @Test fun steadyDistributedEdgesSupportLocalChangeAndGlobalBrightnessOffset() {
        val guard = BoardRegistrationGuard()
        guard.remember(scene(1))
        val proof = assertNotNull(guard.check(scene(2, brightness = 8, localMark = true)))
        assertEquals(2L, proof.frameId)
        assertEquals(1L, proof.calibrationRevision)
    }

    @Test fun shiftedFieldCoverAndWrongRevisionCannotSupportGeometry() {
        val guard = BoardRegistrationGuard()
        guard.remember(scene(1))
        assertNull(guard.check(scene(2, shift = 1)))
        assertNull(guard.check(scene(3, flat = true)))
        assertNull(guard.check(scene(4, revision = 2)))
        guard.invalidate()
        assertNull(guard.check(scene(5)))
    }

    @Test fun featurelessReferenceCannotSupportGeometry() {
        val guard = BoardRegistrationGuard()
        guard.remember(scene(1, flat = true))
        assertNull(guard.check(scene(2, flat = true)))
    }
}
