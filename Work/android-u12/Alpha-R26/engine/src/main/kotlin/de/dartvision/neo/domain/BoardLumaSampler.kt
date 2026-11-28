package de.dartvision.neo.domain

import java.nio.ByteBuffer
import kotlin.math.floor

class BoardLumaSample @JvmOverloads internal constructor(
    val calibrationRevision: Long, val frameId: Long, val timestampNs: Long, samples: ByteArray,
    internal val samplingImage: ImageBoardCalibration? = null,
) {
    init { require(samples.size == BoardLumaSampler.SIDE * BoardLumaSampler.SIDE) }
    // A retained optical reference must not depend on a caller-owned mutable array.
    private val samples = samples.copyOf()
    internal fun luma(index: Int): Int = samples[index].toInt() and 255

    internal fun medianOffsetFrom(reference: BoardLumaSample): Int {
        val counts = IntArray(511)
        for (index in BoardLumaSampler.aperture) counts[luma(index) - reference.luma(index) + 255]++
        var remaining = BoardLumaSampler.aperture.size / 2
        for (bin in counts.indices) {
            remaining -= counts[bin]
            if (remaining < 0) return bin - 255
        }
        error("No luma samples in board aperture")
    }
}

/** Precomputed mapping from normalized board samples to raw camera buffer pixels. */
class BoardLumaSampler private constructor(
    private val pose: ImageBoardCalibration, private val rawX: IntArray, private val rawY: IntArray,
) {
    fun read(
        buffer: ByteBuffer, rowStride: Int, pixelStride: Int,
        calibration: LiveBoardCalibration, incoming: FramePacket,
    ): BoardLumaSample? {
        if (calibration.image !== pose || !calibration.canAlign(incoming)) return null
        return readPixels(buffer, rowStride, pixelStride, calibration, incoming)
    }

    fun readReference(
        buffer: ByteBuffer, rowStride: Int, pixelStride: Int, reference: LiveBoardCalibration,
        calibration: LiveBoardCalibration, incoming: FramePacket,
    ): BoardLumaSample? {
        if (!calibration.canAlign(incoming) || reference.image !== pose || reference.revision >= calibration.revision ||
            !reference.frame.sameCameraConfiguration(incoming)) return null
        return readPixels(buffer, rowStride, pixelStride, calibration, incoming)
    }

    /** Use pixels from the exact frame whose geometry has already been confirmed. */
    fun readConfirmedFrame(
        buffer: ByteBuffer, rowStride: Int, pixelStride: Int,
        calibration: LiveBoardCalibration, incoming: FramePacket, reference: LiveBoardCalibration? = null,
    ): BoardLumaSample? {
        val confirmed = calibration.frame
        if (!confirmed.sameCameraConfiguration(incoming) ||
            confirmed.frameId != incoming.frameId || confirmed.timestampNs != incoming.timestampNs) return null
        val expectedPose = if (reference == null) calibration.image else {
            if (reference.revision >= calibration.revision || !reference.frame.sameCameraConfiguration(incoming)) return null
            reference.image
        }
        if (pose !== expectedPose) return null
        return readPixels(buffer, rowStride, pixelStride, calibration, incoming)
    }

    private fun readPixels(
        buffer: ByteBuffer, rowStride: Int, pixelStride: Int,
        calibration: LiveBoardCalibration, incoming: FramePacket,
    ): BoardLumaSample? {
        if (!coversLumaCrop(buffer, rowStride, pixelStride, incoming.geometry.crop)) return null
        val pixels = ByteArray(SIDE * SIDE)
        val start = buffer.position().toLong()
        val limit = buffer.limit().toLong()
        for (index in aperture) {
            val offset = start + rawY[index].toLong() * rowStride + rawX[index].toLong() * pixelStride
            if (offset !in start until limit) return null
            pixels[index] = buffer.get(offset.toInt())
        }
        return BoardLumaSample(calibration.revision, incoming.frameId, incoming.timestampNs, pixels, pose)
    }

    companion object {
        const val SIDE = 160
        private fun coordinate(i: Int): Double = (i + .5) * 2 / SIDE - 1
        internal val aperture = (0 until SIDE * SIDE).filter {
            val x = coordinate(it % SIDE)
            val y = coordinate(it / SIDE)
            x * x + y * y <= 1.0
        }.toIntArray()

        fun create(pose: ImageBoardCalibration): BoardLumaSampler? {
            val rawX = IntArray(SIDE * SIDE)
            val rawY = IntArray(SIDE * SIDE)
            val crop = pose.geometry.crop
            for (index in aperture) {
                val pixel = pose.toBuffer(BoardPt(coordinate(index % SIDE), coordinate(index / SIDE))) ?: return null
                val x = floor(pixel.x).toInt()
                val y = floor(pixel.y).toInt()
                if (x !in crop.left until crop.right || y !in crop.top until crop.bottom) return null
                rawX[index] = x
                rawY[index] = y
            }
            return BoardLumaSampler(pose, rawX, rawY)
        }
    }
}
