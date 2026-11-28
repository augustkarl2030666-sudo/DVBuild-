package de.dartvision.neo

import de.dartvision.neo.domain.ImageEllipse
import de.dartvision.neo.domain.RadialLineSegment
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Recovers shorter spokes in the source crop, returning endpoints in analysis pixels. */
internal fun detectSectorLines(sourceRgba: Mat, analysisGray: Mat, outerEdge: ImageEllipse): List<RadialLineSegment> {
    val scale = min(1.0, 640.0 / max(sourceRgba.cols(), sourceRgba.rows()))
    val width = max(1, (sourceRgba.cols() * scale).roundToInt())
    val height = max(1, (sourceRgba.rows() * scale).roundToInt())
    val xScale = width.toDouble() / analysisGray.cols()
    val yScale = height.toDouble() / analysisGray.rows()
    val minorRadius = min(outerEdge.axisA, outerEdge.axisB) * min(xScale, yScale)
    val minLength = max(12.0, .22 * minorRadius)
    val votes = (.8 * minLength).roundToInt().coerceIn(12, 30)
    val maxGap = max(4.0, .075 * minorRadius)
    val gray = Mat()
    val resized = Mat()
    val blur = Mat()
    try {
        val image = if (xScale == 1.0 && yScale == 1.0) analysisGray else {
            val color = if (width == sourceRgba.cols() && height == sourceRgba.rows()) sourceRgba else {
                Imgproc.resize(sourceRgba, resized, Size(width.toDouble(), height.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                resized
            }
            Imgproc.cvtColor(color, gray, Imgproc.COLOR_RGBA2GRAY)
            gray
        }
        Imgproc.GaussianBlur(image, blur, Size(5.0, 5.0), 1.2)
        fun x(value: Double) = (value + .5) / xScale - .5
        fun y(value: Double) = (value + .5) / yScale - .5
        return detectRadialLines(blur, votes, minLength, maxGap).orEmpty().map { line ->
            RadialLineSegment(x(line.x1), y(line.y1), x(line.x2), y(line.y2))
        }
    } finally {
        blur.release()
        resized.release()
        gray.release()
    }
}
