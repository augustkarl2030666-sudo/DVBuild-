package de.dartvision.neo.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Optional RGB correction from the bright faces inside an observed outer conic. */
class BoardIlluminant private constructor(val redGain: Double, val greenGain: Double, val blueGain: Double) {
    fun correctRgb(rgb: ByteArray) {
        require(rgb.size % 3 == 0)
        val red = channelTable(redGain)
        val green = channelTable(greenGain)
        val blue = channelTable(blueGain)
        for (index in rgb.indices step 3) {
            rgb[index] = red[rgb[index].toInt() and 255]
            rgb[index + 1] = green[rgb[index + 1].toInt() and 255]
            rgb[index + 2] = blue[rgb[index + 2].toInt() and 255]
        }
    }

    private fun channelTable(gain: Double) = ByteArray(256) { (it * gain).roundToInt().toByte() }

    companion object {
        private data class Chromaticity(val redGreen: Double, val blueGreen: Double)
        private data class Reference(val luma: Int, val chromaticity: Chromaticity)
        private const val GROUPS = 12
        private const val RAYS_PER_GROUP = 6
        private val distances = doubleArrayOf(.30, .40, .50, .71, .78, .85)

        fun estimate(
            width: Int, height: Int, rgb: ByteArray, origin: FramePoint, outline: ImageEllipse,
        ): BoardIlluminant? {
            require(width in 1..320 && height in 1..320 && rgb.size == width * height * 3)
            if (!outline.contains(origin)) return null
            val groups = List(GROUPS) { group ->
                referenceSamples(group, width, height, rgb, origin, outline)
            }
            val available = groups.filterNotNull()
            if (available.size < 10) return null
            val reference = middle(available)
            val agreement = groups.map { value ->
                value != null && abs(value.redGreen / reference.redGreen - 1) <= .08 &&
                    abs(value.blueGreen / reference.blueGreen - 1) <= .08
            }
            if (agreement.count { it } < 10 || agreement.chunked(3).any { quadrant -> quadrant.count { it } < 2 }) return null
            val weakest = minOf(reference.redGreen, reference.blueGreen, 1.0)
            val strongest = maxOf(reference.redGreen, reference.blueGreen, 1.0)
            if (strongest / weakest !in 1.14..1.85) return null
            return BoardIlluminant(weakest / reference.redGreen, weakest, weakest / reference.blueGreen)
        }

        private fun referenceSamples(
            group: Int, width: Int, height: Int, rgb: ByteArray, origin: FramePoint, outline: ImageEllipse,
        ): Chromaticity? {
            val samples = mutableListOf<Reference>()
            val visited = mutableSetOf<Int>()
            for (ray in 0 until RAYS_PER_GROUP) {
                val angle = (group * RAYS_PER_GROUP + ray + .5) * 2 * PI / (GROUPS * RAYS_PER_GROUP)
                val dx = cos(angle)
                val dy = sin(angle)
                val radius = outline.radiusFrom(origin, dx, dy) ?: continue
                for (fraction in distances) {
                    val x = (origin.x + dx * radius * fraction).roundToInt()
                    val y = (origin.y + dy * radius * fraction).roundToInt()
                    if (x !in 0 until width || y !in 0 until height || !visited.add(y * width + x)) continue
                    val offset = 3 * (y * width + x)
                    val red = rgb[offset].toInt() and 255
                    val green = rgb[offset + 1].toInt() and 255
                    val blue = rgb[offset + 2].toInt() and 255
                    val luma = (77 * red + 150 * green + 29 * blue) / 256
                    if (luma < 75 || minOf(red, green, blue) < 30 || maxOf(red, green, blue) >= 249) continue
                    samples.add(Reference(luma, Chromaticity(red.toDouble() / green, blue.toDouble() / green)))
                }
            }
            if (samples.size < 8) return null
            val bright = samples.sortedByDescending(Reference::luma).take(maxOf(5, samples.size / 3))
            return middle(bright.map(Reference::chromaticity))
        }

        private fun middle(values: List<Chromaticity>): Chromaticity {
            val halfway = values.size / 2
            return Chromaticity(
                values.map(Chromaticity::redGreen).sorted()[halfway],
                values.map(Chromaticity::blueGreen).sorted()[halfway],
            )
        }
    }
}
