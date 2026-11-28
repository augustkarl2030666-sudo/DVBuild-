package de.dartvision.neo

import de.dartvision.neo.domain.BoardRingRoleFinder
import de.dartvision.neo.domain.BoardIlluminant
import de.dartvision.neo.domain.BullColorRadii
import de.dartvision.neo.domain.UnorientedRingModel
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object BoardBullReader {
    fun refine(
        source: Mat, width: Int, height: Int, model: UnorientedRingModel, illuminant: BoardIlluminant? = null,
    ): BullColorRadii? {
        val crop = BoardRingRoleFinder.bullCrop(model, width, height, source.cols(), source.rows()) ?: return null
        val area = Mat(source, Rect(crop.left, crop.top, crop.width, crop.height))
        val resized = Mat()
        val rgb = Mat()
        val hsv = Mat()
        val red = Mat()
        val redHigh = Mat()
        val green = Mat()
        try {
            val factor = min(1.0, 256.0 / max(crop.width, crop.height))
            val sampleWidth = max(2, (crop.width * factor).roundToInt())
            val sampleHeight = max(2, (crop.height * factor).roundToInt())
            val pixels = if (factor < 1.0) {
                Imgproc.resize(area, resized, Size(sampleWidth.toDouble(), sampleHeight.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                resized
            } else area
            Imgproc.cvtColor(pixels, rgb, Imgproc.COLOR_RGBA2RGB)
            if (illuminant != null) {
                val bytes = ByteArray(sampleWidth * sampleHeight * 3)
                if (rgb.get(0, 0, bytes) != bytes.size) return null
                illuminant.correctRgb(bytes)
                if (rgb.put(0, 0, bytes) != bytes.size) return null
            }
            Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
            boardHueMasks(hsv, red, redHigh, green, greenSaturation = 42.0)
            val colors = readBoardHueClasses(sampleWidth * sampleHeight, red, green) ?: return null
            return BoardRingRoleFinder.measureRefinedBull(
                model, width, height, source.cols(), source.rows(), crop, sampleWidth, sampleHeight, colors,
            )
        } finally {
            green.release()
            redHigh.release()
            red.release()
            hsv.release()
            rgb.release()
            resized.release()
            area.release()
        }
    }
}

internal fun boardHueMasks(hsv: Mat, red: Mat, redHigh: Mat, green: Mat, greenSaturation: Double = 75.0) {
    Core.inRange(hsv, Scalar(0.0, 75.0, 40.0), Scalar(12.0, 255.0, 255.0), red)
    Core.inRange(hsv, Scalar(170.0, 75.0, 40.0), Scalar(180.0, 255.0, 255.0), redHigh)
    Core.bitwise_or(red, redHigh, red)
    Core.inRange(hsv, Scalar(35.0, greenSaturation, 40.0), Scalar(90.0, 255.0, 255.0), green)
}

internal fun readBoardHueClasses(size: Int, red: Mat, green: Mat): ByteArray? {
    val reds = ByteArray(size)
    val greens = ByteArray(size)
    if (red.get(0, 0, reds) != size || green.get(0, 0, greens) != size) return null
    return ByteArray(size) { index ->
        when {
            reds[index].toInt() != 0 -> 1
            greens[index].toInt() != 0 -> 2
            else -> 0
        }
    }
}
