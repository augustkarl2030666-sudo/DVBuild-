package de.dartvision.neo.domain

import kotlin.math.cos
import kotlin.math.sin

/** Reads number windows outside the measured outer band in its projectively rectified plane. */
class BoardNumberWindows(
    private val width: Int, private val height: Int, private val gray: ByteArray,
    analysisWidth: Int, analysisHeight: Int, private val model: UnorientedRingModel,
    private val sectors: RectifiedSectorEvidence, uprightRotationDegrees: Int = 0,
) {
    private val scaleX = width.toDouble() / analysisWidth
    private val scaleY = height.toDouble() / analysisHeight
    private val uprightRight = when (uprightRotationDegrees) {
        0 -> FramePoint(1.0, 0.0)
        90 -> FramePoint(0.0, -1.0)
        180 -> FramePoint(-1.0, 0.0)
        270 -> FramePoint(0.0, 1.0)
        else -> throw IllegalArgumentException("Expected a right-angle camera rotation")
    }

    init {
        require(analysisWidth in 2..320 && analysisHeight in 2..320)
        require(width in 2..1280 && height in 2..1280 && gray.size == width * height)
        require(sectors.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED)
    }

    fun sample(slot: Int, layout: BoardNumberLayout): ByteArray? = sample(slot, layout, 1.16, 1.32)

    fun sampleOutwardRail(slot: Int): ByteArray? = sample(slot, BoardNumberLayout.RADIAL, 1.18, 1.39)

    fun sampleFartherOutwardRail(slot: Int): ByteArray? = sample(slot, BoardNumberLayout.RADIAL, 1.20, 1.39)

    fun sampleDetachedDigit(slot: Int, insideBoard: Boolean): ByteArray? =
        if (insideBoard) sample(slot, BoardNumberLayout.RADIAL, .825, .93, .72, .124)
        else sample(slot, BoardNumberLayout.RADIAL, 1.245, 1.35, 1.14, .124)

    private fun sample(
        slot: Int, layout: BoardNumberLayout, centerRadius: Double, outerLimit: Double,
        innerLimit: Double = 1.02, tangentLimit: Double = .16,
    ): ByteArray? {
        val angle = BoardNumberOrientationFinder.sectorBisector(sectors, slot)
        val radialX = cos(angle)
        val radialY = sin(angle)
        val centerX = centerRadius * radialX
        val centerY = centerRadius * radialY
        val result = ByteArray(SIDE * SIDE)
        val radial = layout == BoardNumberLayout.RADIAL
        val right = if (radial) FramePoint(-radialY, radialX) else uprightRight
        val down = if (radial) FramePoint(-radialX, -radialY) else FramePoint(-uprightRight.y, uprightRight.x)
        for (row in 0 until SIDE) {
            val v = coordinates[row]
            for (col in 0 until SIDE) {
                val u = coordinates[col]
                val x = centerX + (u * right.x + v * down.x)
                val y = centerY + (u * right.y + v * down.y)
                val squaredRadius = x * x + y * y
                if (squaredRadius < innerLimit * innerLimit || squaredRadius > outerLimit * outerLimit ||
                    kotlin.math.abs(u) > tangentLimit) continue
                val pixel = model.toImageCoordinates(FramePoint(x, y)) ?: return null
                val sx = (pixel.x + .5) * scaleX - .5
                val sy = (pixel.y + .5) * scaleY - .5
                if (sx < 0 || sy < 0 || sx >= width - 1 || sy >= height - 1) return null
                val ix = sx.toInt()
                val iy = sy.toInt()
                val dx = sx - ix
                val dy = sy - iy
                val index = iy * width + ix
                val near = (1 - dx) * luma(index) + dx * luma(index + 1)
                val far = (1 - dx) * luma(index + width) + dx * luma(index + width + 1)
                result[row * SIDE + col] = ((1 - dy) * near + dy * far).toInt().toByte()
            }
        }
        return result
    }

    private fun luma(i: Int) = gray[i].toInt() and 255

    companion object {
        const val SIDE = 48
        private val coordinates = DoubleArray(SIDE) { (it + .5 - SIDE / 2) * .0065 }
    }
}
