package de.dartvision.neo.domain

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BoardIlluminantTest {
    private val side = 201
    private val center = FramePoint(100.0, 100.0)
    private val outline = ImageEllipse(center, 83.0, 69.0, .25)

    private fun pixels(cast: Boolean, split: Boolean = false): ByteArray {
        val rgb = ByteArray(side * side * 3)
        for (y in 0 until side) for (x in 0 until side) {
            val sector = ((atan2(y - center.y, x - center.x) + PI) * 10 / PI).toInt()
            val neutral = if (sector % 2 == 0) 178 else 55
            val offset = 3 * (y * side + x)
            val tinted = cast && (!split || x < center.x)
            rgb[offset] = (if (tinted) (neutral * .63).roundToInt() else neutral).toByte()
            rgb[offset + 1] = neutral.toByte()
            rgb[offset + 2] = (if (tinted) (neutral * .86).roundToInt() else neutral).toByte()
        }
        return rgb
    }

    @Test fun estimatesConsistentChromaticCastFromDistributedBrightFaces() {
        val balance = assertNotNull(BoardIlluminant.estimate(side, side, pixels(true), center, outline))
        assertEquals(1.0, balance.redGain, .01)
        assertEquals(.63, balance.greenGain, .01)
        assertEquals(.63 / .86, balance.blueGain, .01)
    }

    @Test fun leavesNeutralAndInconsistentLightingOutOfTheCorrectionPath() {
        assertNull(BoardIlluminant.estimate(side, side, pixels(false), center, outline))
        assertNull(BoardIlluminant.estimate(side, side, pixels(true, split = true), center, outline))
    }
}
