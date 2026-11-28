package de.dartvision.neo

import android.graphics.Bitmap
import de.dartvision.neo.domain.BoardImageObservation
import de.dartvision.neo.domain.BoardNumberLayout
import de.dartvision.neo.domain.BoardNumberWindows
import de.dartvision.neo.domain.RectifiedSectorState
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc

/** The reference and replay frames used here fit within the reader's sampling cap. */
internal fun writeNumberDiagnosticWindows(bitmap: Bitmap, observation: BoardImageObservation, file: File): JSONObject? {
    val candidate = observation.candidate ?: return null
    val bands = candidate.colorBandGeometry ?: return null
    val model = bands.projection?.model ?: return null
    val sectors = bands.sectorEvidence?.takeIf { it.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED } ?: return null
    require(maxOf(bitmap.width, bitmap.height) <= 1024)
    val crop = bands.analysisCrop ?: observation.geometry.crop
    val image = Mat()
    val gray = Mat()
    val pixels = ByteArray(crop.width * crop.height)
    try {
        Utils.bitmapToMat(bitmap, image)
        val region = Mat(image, Rect(crop.left, crop.top, crop.width, crop.height))
        try {
            Imgproc.cvtColor(region, gray, Imgproc.COLOR_RGBA2GRAY)
        } finally {
            region.release()
        }
        assertEquals(pixels.size, gray.get(0, 0, pixels))
    } finally {
        gray.release()
        image.release()
    }
    val edge = candidate.colorBands.last().outside
    val sampler = BoardNumberWindows(crop.width, crop.height, pixels, edge.analysisWidth, edge.analysisHeight, model, sectors,
        observation.geometry.rotationDegrees)
    val body = ByteArrayOutputStream()
    val rows = JSONArray()
    for (layout in BoardNumberLayout.entries) {
        for (slot in 0 until 20) {
            val bytes = sampler.sample(slot, layout)
            val row = JSONObject().put("layout", layout.name).put("slot", slot).put("available", bytes != null)
            if (bytes != null) {
                row.put("byte_offset", body.size())
                body.write(bytes)
            }
            rows.put(row)
        }
    }
    val output = body.toByteArray()
    if (output.isEmpty()) return null
    file.writeBytes(output)
    val digest = MessageDigest.getInstance("SHA-256").digest(output).joinToString("") { "%02x".format(it) }
    return JSONObject().put("side", BoardNumberWindows.SIDE).put("sha256", digest).put("windows", rows)
}
