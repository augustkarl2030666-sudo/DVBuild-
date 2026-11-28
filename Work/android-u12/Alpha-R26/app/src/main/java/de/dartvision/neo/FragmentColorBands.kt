package de.dartvision.neo

import android.os.SystemClock
import de.dartvision.neo.domain.BandHueMask
import de.dartvision.neo.domain.ScaledBandHueMasks
import de.dartvision.neo.domain.ColorBandEdgeFinder
import de.dartvision.neo.domain.ColorBandEstimate
import de.dartvision.neo.domain.ColorBandProjectionCheck
import de.dartvision.neo.domain.FramePoint
import de.dartvision.neo.domain.ImageEllipse
import de.dartvision.neo.domain.ProjectiveRingPair
import org.opencv.core.CvException
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Remeasures the existing fragment proposals against raw colors at bounded resolutions. */
internal object FragmentColorBands {
    data class Measurement(
        val bands: List<ColorBandEstimate>, val projection: ColorBandProjectionCheck, val hues: ScaledBandHueMasks,
    )
    private data class MeasuredBand(val edges: ColorBandEstimate, val colors: BandHueMask)

    fun measure(
        region: Mat, width: Int, height: Int, center: FramePoint,
        fragment: RingFragmentFinder.PairProposal, diagnostic: ((String) -> Unit)?,
    ): Measurement? {
        val longSide = max(region.cols(), region.rows())
        if (longSide <= 640) return null
        val started = diagnostic?.let { SystemClock.elapsedRealtimeNanos() }
        try {
            fun band(side: Int, ellipse: ImageEllipse): MeasuredBand? {
                val factor = min(1.0, side.toDouble() / longSide)
                val maskWidth = (region.cols() * factor).roundToInt()
                val maskHeight = (region.rows() * factor).roundToInt()
                val colors = mask(region, maskWidth, maskHeight) ?: return null
                val edges = ColorBandEdgeFinder.findAroundStructureAtScale(
                    width, height, colors, center, ellipse, maskWidth, maskHeight, diagnostic,
                ) ?: return null
                return MeasuredBand(edges, BandHueMask(maskWidth, maskHeight, colors))
            }
            val inner = band(640, fragment.inner) ?: return null
            val outer = band(1280, fragment.outer) ?: return null
            val bands = listOf(inner.edges, outer.edges)
            val edges = bands.flatMap { listOf(it.inside.ellipse, it.outside.ellipse) }
            val projection = ProjectiveRingPair.checkColorBands(edges, center)
            diagnostic?.invoke("multiscale color band projection=${projection.state}")
            return if (projection.model != null) {
                Measurement(bands, projection, ScaledBandHueMasks(inner.colors, outer.colors))
            } else null
        } catch (error: CvException) {
            diagnostic?.invoke("multiscale color band engine error=${error.javaClass.simpleName}")
            return null
        } finally {
            if (started != null) diagnostic?.invoke("multiscale color bands elapsedNs=${SystemClock.elapsedRealtimeNanos() - started}")
        }
    }

    private fun mask(region: Mat, width: Int, height: Int): ByteArray? {
        val resized = Mat()
        val rgb = Mat()
        val hsv = Mat()
        val red = Mat()
        val redHigh = Mat()
        val green = Mat()
        try {
            Imgproc.resize(region, resized, Size(width.toDouble(), height.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            Imgproc.cvtColor(resized, rgb, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
            boardHueMasks(hsv, red, redHigh, green, greenSaturation = 35.0)
            return readBoardHueClasses(width * height, red, green)
        } finally {
            green.release()
            redHigh.release()
            red.release()
            hsv.release()
            rgb.release()
            resized.release()
        }
    }
}
