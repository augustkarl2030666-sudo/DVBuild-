package de.dartvision.neo

import de.dartvision.neo.domain.ImageEllipse
import de.dartvision.neo.domain.RingLumaRidgeComparison
import de.dartvision.neo.domain.RingLumaRidgeFinder
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Lazily copies the shared crop at each resolution and reuses it for all contours in a frame. */
internal class BoardLumaRidgeSampler(private val analysisGray: Mat, private val sourceRgba: Mat) {
    private data class GrayCrop(val width: Int, val height: Int, val pixels: ByteArray)

    private val analysis by lazy { analysisGray.copyGray() }
    private val higher by lazy { higherResolution() }

    fun measure(edge: ImageEllipse, refineBright: Boolean = false): RingLumaRidgeComparison? {
        val low = analysis ?: return null
        val high = higher
        return RingLumaRidgeComparison(
            RingLumaRidgeFinder.measure(low.width, low.height, low.pixels, low.width, low.height, edge, refineBright && high == null),
            high?.let { RingLumaRidgeFinder.measure(it.width, it.height, it.pixels, low.width, low.height, edge, refineBright) },
        )
    }

    private fun higherResolution(): GrayCrop? {
        val width = sourceRgba.cols()
        val height = sourceRgba.rows()
        if (width == analysisGray.cols() && height == analysisGray.rows()) return null
        val scale = min(1.0, RingLumaRidgeFinder.MAX_SAMPLE_DIMENSION.toDouble() / max(width, height))
        val highWidth = (width * scale).roundToInt()
        val highHeight = (height * scale).roundToInt()
        val resized = Mat()
        val gray = Mat()
        try {
            val color = if (highWidth == width && highHeight == height) sourceRgba else {
                Imgproc.resize(sourceRgba, resized, Size(highWidth.toDouble(), highHeight.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                resized
            }
            Imgproc.cvtColor(color, gray, Imgproc.COLOR_RGBA2GRAY)
            return gray.copyGray()
        } finally {
            gray.release()
            resized.release()
        }
    }

    private fun Mat.copyGray(): GrayCrop? {
        val pixels = ByteArray(cols() * rows())
        return if (get(0, 0, pixels) == pixels.size) GrayCrop(cols(), rows(), pixels) else null
    }
}
