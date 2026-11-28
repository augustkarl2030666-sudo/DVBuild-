package de.dartvision.neo.domain

import kotlin.math.*

enum class RingBandColorState { INSUFFICIENT_COLOR, CONTRADICTORY, MATCHED_ALTERNATING }
enum class BoardRingHue(val code: Int) { UNKNOWN(0), RED(1), GREEN(2) }
enum class BullColorSource { ANALYSIS_MASK, REFINED_CROP }

class BandHueMask(val width: Int, val height: Int, internal val colors: ByteArray) {
    init {
        require(width in 2..1280 && height in 2..1280 && colors.size == width * height)
    }
}

data class ScaledBandHueMasks(val inner: BandHueMask, val outer: BandHueMask)

data class SectorBandColors(val slot: Int, val innerBand: BoardRingHue, val outerBand: BoardRingHue)

/** Color transitions in the shared ring plane. The outermost measured edge is unit radius. */
data class BullColorRadii(
    val innerRadius: Double, val outerRadius: Double, val fitRays: Int, val checkRays: Int,
    val checkMedianError: Double, val checkP95Error: Double,
    val source: BullColorSource, val sampleWidth: Int, val sampleHeight: Int,
)

class BoardRingRoleEvidence internal constructor(
    val bandState: RingBandColorState, val matchedSectors: Int, val conflictingSectors: Int,
    sectorColors: List<SectorBandColors>, val bull: BullColorRadii?,
) {
    val sectorColors = java.util.Collections.unmodifiableList(sectorColors.toList())
}

/** Checks the interior colors and central transitions separately from contour geometry. */
object BoardRingRoleFinder {
    private const val BULL_RAYS = 72
    private const val BULL_STEP = .003
    private const val BULL_POINTS = 55
    private const val BULL_CHECK_LIMIT = .014
    private data class BullRay(val direction: Int, val inner: Double, val outer: Double)

    fun find(
        width: Int, height: Int, colors: ByteArray, model: UnorientedRingModel,
        radii: List<Double>, sectors: RectifiedSectorEvidence,
        scaled: ScaledBandHueMasks? = null,
        refineBull: () -> BullColorRadii? = { null },
    ): BoardRingRoleEvidence {
        require(width in 2..320 && height in 2..320 && colors.size == width * height)
        require(radii.size == 4 && radii.first() > 0 && radii.last() == 1.0 &&
            radii.zipWithNext().all { (a, b) -> a < b })
        require(sectors.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED)
        val raster = RingColorRaster(width, height, colors, model)
        fun scaledRaster(mask: BandHueMask) = RingColorRaster(
            mask.width, mask.height, mask.colors, model,
            mask.width.toDouble() / width, mask.height.toDouble() / height,
        )
        val innerRaster = scaled?.inner?.let(::scaledRaster)
        val outerRaster = scaled?.outer?.let(::scaledRaster)
        val scaleConflicts = mutableSetOf<Int>()
        val bandColors = sectors.boundaries.map { left ->
            val right = sectors.boundaries[(left.slot + 1) % 20]
            val gap = (right.angleRadians - left.angleRadians + 2 * PI) % (2 * PI)
            val angles = listOf(.3, .5, .7).map { left.angleRadians + it * gap }
            fun hue(refined: RingColorRaster?, first: Int): BoardRingHue {
                val coarse = raster.bandHue(angles, radii[first], radii[first + 1])
                val detailed = refined?.bandHue(angles, radii[first], radii[first + 1]) ?: return coarse
                if (coarse != BoardRingHue.UNKNOWN && detailed != BoardRingHue.UNKNOWN && coarse != detailed) {
                    scaleConflicts.add(left.slot)
                }
                return if (coarse == BoardRingHue.UNKNOWN) detailed else coarse
            }
            SectorBandColors(left.slot, hue(innerRaster, 0), hue(outerRaster, 2))
        }
        val paired = bandColors.filter { it.innerBand != BoardRingHue.UNKNOWN && it.outerBand != BoardRingHue.UNKNOWN }
        val matching = paired.filter { it.innerBand == it.outerBand }
        fun evenRed(color: SectorBandColors) = (color.slot % 2 == 0) == (color.innerBand == BoardRingHue.RED)
        val evenIsRed = matching.count(::evenRed) * 2 >= matching.size
        val conflicts = paired.filter { it.innerBand != it.outerBand || evenRed(it) != evenIsRed }
            .mapTo(scaleConflicts) { it.slot }.size
        val state = when {
            conflicts > 0 -> RingBandColorState.CONTRADICTORY
            matching.size >= 16 -> RingBandColorState.MATCHED_ALTERNATING
            else -> RingBandColorState.INSUFFICIENT_COLOR
        }
        val bull = measureBull(raster, BullColorSource.ANALYSIS_MASK)
            ?: if (state == RingBandColorState.MATCHED_ALTERNATING) refineBull() else null
        return BoardRingRoleEvidence(state, matching.size, conflicts, bandColors, bull)
    }

    /** Bounds all central probes using the projective image of a square around their circle. */
    fun bullCrop(model: UnorientedRingModel, analysisWidth: Int, analysisHeight: Int, sourceWidth: Int, sourceHeight: Int): FrameCrop? {
        val extent = .18
        val corners = listOf(
            FramePoint(-extent, -extent), FramePoint(extent, -extent),
            FramePoint(extent, extent), FramePoint(-extent, extent),
        ).map { model.toImageCoordinates(it) ?: return null }
        val scaleX = sourceWidth.toDouble() / analysisWidth
        val scaleY = sourceHeight.toDouble() / analysisHeight
        val left = floor((corners.minOf { it.x } + .5) * scaleX).toInt() - 1
        val top = floor((corners.minOf { it.y } + .5) * scaleY).toInt() - 1
        val right = ceil((corners.maxOf { it.x } + .5) * scaleX).toInt() + 1
        val bottom = ceil((corners.maxOf { it.y } + .5) * scaleY).toInt() + 1
        if (left < 0 || top < 0 || right > sourceWidth || bottom > sourceHeight || right - left < 2 || bottom - top < 2) return null
        return FrameCrop(left, top, right, bottom)
    }

    fun measureRefinedBull(
        model: UnorientedRingModel, analysisWidth: Int, analysisHeight: Int, sourceWidth: Int, sourceHeight: Int,
        crop: FrameCrop, width: Int, height: Int, colors: ByteArray,
    ): BullColorRadii? {
        require(width in 2..256 && height in 2..256 && colors.size == width * height)
        require(analysisWidth > 0 && analysisHeight > 0 && crop.right <= sourceWidth && crop.bottom <= sourceHeight)
        val scaleX = width.toDouble() / crop.width
        val scaleY = height.toDouble() / crop.height
        val raster = RingColorRaster(width, height, colors, model,
            sourceWidth.toDouble() / analysisWidth * scaleX,
            sourceHeight.toDouble() / analysisHeight * scaleY,
            crop.left * scaleX, crop.top * scaleY)
        return measureBull(raster, BullColorSource.REFINED_CROP)
    }

    private fun measureBull(raster: RingColorRaster, source: BullColorSource): BullColorRadii? {
        if (raster.color(0.0, 0.0) != BoardRingHue.RED.code) return null
        val observations = (0 until BULL_RAYS).mapNotNull { ray ->
            val angle = 2 * PI * ray / BULL_RAYS
            val x = cos(angle)
            val y = sin(angle)
            val samples = IntArray(BULL_POINTS) { k -> raster.color(k * BULL_STEP * x, k * BULL_STEP * y) }
            bullRay(ray, samples)
        }
        val fit = observations.filter { it.direction % 2 == 0 }
        if (!distributed(fit)) return null
        val inner = median(fit.map { it.inner })
        val outer = median(fit.map { it.outer })
        fun error(ray: BullRay) = max(abs(ray.inner - inner), abs(ray.outer - outer))
        val heldOut = observations.filter { it.direction % 2 == 1 && error(it) <= BULL_CHECK_LIMIT }
        if (!distributed(heldOut)) return null
        val errors = heldOut.map(::error).sorted()
        return BullColorRadii(inner, outer, fit.size, heldOut.size, median(errors),
            errors[ceil(errors.size * .95).toInt() - 1], source, raster.width, raster.height)
    }

    private fun bullRay(ray: Int, samples: IntArray): BullRay? {
        val green = BoardRingHue.GREEN.code
        val red = BoardRingHue.RED.code
        fun consecutive(start: Int, color: Int) = samples[start] == color && samples[start + 1] == color && samples[start + 2] == color
        val firstGreen = (6..30).firstOrNull { consecutive(it, green) } ?: return null
        val lastRed = (firstGreen - 1 downTo 5).firstOrNull { samples[it] == red } ?: return null
        if (firstGreen - lastRed > 8) return null
        val end = (firstGreen + 4..46).firstOrNull { consecutive(it, 0) } ?: return null
        if ((firstGreen until end).count { samples[it] == green } < 5 ||
            (firstGreen until end).any { samples[it] == red } ||
            (end..end + 4).any { samples[it] != 0 }) return null
        return BullRay(ray, (lastRed + firstGreen) * .5 * BULL_STEP, (end - .5) * BULL_STEP)
    }

    private fun distributed(rays: List<BullRay>): Boolean {
        if (rays.size < 20) return false
        val directions = rays.map { it.direction }
        return (directions + (directions.first() + BULL_RAYS)).zipWithNext().all { (a, b) -> b - a <= 16 }
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        return (sorted[sorted.size / 2] + sorted[(sorted.size - 1) / 2]) * .5
    }

    private class RingColorRaster(
        val width: Int, val height: Int, val colors: ByteArray, val model: UnorientedRingModel,
        val scaleX: Double = 1.0, val scaleY: Double = 1.0, val offsetX: Double = 0.0, val offsetY: Double = 0.0,
    ) {
        fun color(x: Double, y: Double): Int {
            val pixel = model.toImageCoordinates(FramePoint(x, y)) ?: return -1
            val px = (pixel.x * scaleX + (scaleX - 1) / 2 - offsetX).roundToInt()
            val py = (pixel.y * scaleY + (scaleY - 1) / 2 - offsetY).roundToInt()
            if (px !in 0 until width || py !in 0 until height) return -1
            return colors[py * width + px].toInt()
        }

        fun bandHue(angles: List<Double>, inner: Double, outer: Double): BoardRingHue {
            val samples = angles.flatMap { angle ->
                listOf(.3, .5, .7).map { fraction ->
                    val radius = inner + (outer - inner) * fraction
                    color(radius * cos(angle), radius * sin(angle))
                }
            }
            val red = samples.count { it == BoardRingHue.RED.code }
            val green = samples.count { it == BoardRingHue.GREEN.code }
            return when {
                red >= 5 && green <= 1 -> BoardRingHue.RED
                green >= 5 && red <= 1 -> BoardRingHue.GREEN
                else -> BoardRingHue.UNKNOWN
            }
        }
    }
}
