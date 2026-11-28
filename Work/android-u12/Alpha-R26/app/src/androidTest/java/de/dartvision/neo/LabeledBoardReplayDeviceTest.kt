package de.dartvision.neo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.BoardCandidateState
import de.dartvision.neo.domain.BoardPt
import de.dartvision.neo.domain.FrameCrop
import de.dartvision.neo.domain.FrameGeometry
import de.dartvision.neo.domain.FramePoint
import de.dartvision.neo.domain.ImageBoardCalibration
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Processes original image pixels without access to the author's reference coordinates. */
@RunWith(AndroidJUnit4::class)
class LabeledBoardReplayDeviceTest {
    @Test fun reportImageGeometryForExternalComparison() {
        val arguments = InstrumentationRegistry.getArguments()
        val input = arguments.getString("labeledBoardReplay")
        val trace = arguments.getString("labeledBoardTrace") == "1"
        assumeTrue("Labeled replay is an explicit development test", input != null)
        val name = checkNotNull(input)
        assertTrue(name.matches(Regex("dartscribe-replay-[0-9a-f]{32}")))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val cache = instrumentation.targetContext.cacheDir
        val payload = ZipFile(File(cache, "$name.zip")).use { archive ->
            val manifestEntry = checkNotNull(archive.getEntry("manifest.json"))
            assertTrue(manifestEntry.size in 1..65536)
            val manifestBytes = archive.getInputStream(manifestEntry).use { it.readBytes() }
            val manifestHash = digest(manifestBytes)
            assertEquals(arguments.getString("labeledBoardManifestSha256"), manifestHash)
            val manifest = JSONObject(manifestBytes.toString(Charsets.UTF_8))
            val kind = manifest.getString("kind")
            val marked = kind == "dartscribe-label-informed-crop-diagnostic"
            assertTrue(marked || kind == "dartscribe-publisher-still-image-development")
            assertEquals(1, manifest.getInt("schema"))
            val images = manifest.getJSONArray("images")
            assertTrue(images.length() in 1..100 && archive.size() == images.length() + 1)
            val rows = JSONArray()
            for (index in 0 until images.length()) {
                val source = images.getJSONObject(index)
                assertEquals(marked, source.has("analysis_crop"))
                rows.put(analyzeOriginal(archive, index, source, trace))
            }
            JSONObject().put("manifest_sha256", manifestHash).put("kind", kind)
                .put("predictor_id", BoardCandidateDetector.PREDICTOR_ID)
                .put("images", rows).toString().toByteArray(Charsets.UTF_8)
        }
        File(cache, "$name.json").writeBytes(payload)
        instrumentation.sendStatus(2, Bundle().apply { putString("neoLabeledReplaySha256", digest(payload)) })
    }

    @Test fun reportIndependentPhotoOrientationWindows() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val assets = instrumentation.context.assets
        val photos = listOf("flickr-5144219908", "flickr-1502289625", "flickr-3202965544", "flickr-400463556")
        val rows = JSONArray()
        photos.forEachIndexed { index, id ->
            val prefix = "reference-photos/$id"
            val manifest = assets.open("$prefix/manifest.json").bufferedReader(Charsets.UTF_8).use {
                JSONObject(it.readText())
            }
            assertEquals(id, manifest.getJSONObject("source").getString("id"))
            val jpeg = assets.open("$prefix/original.jpg").use { it.readBytes() }
            val row = analyzeJpeg(index, manifest, jpeg, trace = true)
            rows.put(row.put("source_id", id))
        }
        val payload = JSONObject().put("kind", "licensed-independent-orientation-replay")
            .put("predictor_id", BoardCandidateDetector.PREDICTOR_ID)
            .put("images", rows).toString().toByteArray(Charsets.UTF_8)
        File(instrumentation.targetContext.cacheDir, "neo-independent-orientation.json").writeBytes(payload)
        instrumentation.sendStatus(2, Bundle().apply { putString("neoIndependentOrientationSha256", digest(payload)) })
    }

    @Test fun reportPerspectiveAndFootprintSweep() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val jpeg = instrumentation.context.assets.open("reference-photos/flickr-1502289625/original.jpg").use { it.readBytes() }
        val sourceHash = digest(jpeg)
        assertEquals("74a22d82e6db129640c2998d36dbf86857845a8aab160881bbe7ffa0c28cf14c", sourceHash)
        val original = checkNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size))
        val rows = JSONArray()
        val variants = listOf(
            Triple("published", 1f, 1f),
            Triple("footprint-75", .75f, .75f),
            Triple("footprint-55", .55f, .55f),
            Triple("width-80", .8f, 1f),
            Triple("width-65", .65f, 1f),
            Triple("width-55", .55f, 1f),
            Triple("keystone-width-80", .8f, .85f),
            Triple("keystone-width-65", .65f, .85f),
        )
        try {
            val w = original.width.toFloat()
            val h = original.height.toFloat()
            val corners = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val geometry = FrameGeometry(original.width, original.height, FrameCrop(0, 0, original.width, original.height), 0)
            for ((name, horizontal, vertical) in variants) {
                val left = (1 - horizontal) * w / 2
                val top = (1 - vertical) * h / 2
                val inset = if (name.startsWith("keystone")) .065f * h else 0f
                val target = floatArrayOf(left, top, w - left, top + inset, w - left, h - top - inset, left, h - top)
                val transform = Matrix()
                assertTrue(transform.setPolyToPoly(corners, 0, target, 0, 4))
                val rendered = if (name == "published") original else Bitmap.createBitmap(original.width, original.height, Bitmap.Config.ARGB_8888)
                val diagnostics = mutableListOf<String>()
                val started = android.os.SystemClock.elapsedRealtimeNanos()
                val observation = try {
                    if (rendered !== original) Canvas(rendered).apply {
                        drawColor(Color.DKGRAY)
                        drawBitmap(original, transform, Paint(Paint.FILTER_BITMAP_FLAG))
                    }
                    BoardCandidateDetector { message ->
                        if (message.length < 1800 && diagnostics.size < 100) diagnostics.add(message)
                    }.detect(rendered, geometry)
                } finally {
                    if (rendered !== original) rendered.recycle()
                }
                val elapsed = (android.os.SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
                val expected = floatArrayOf(372f, 540f, 386f, 294f)
                transform.mapPoints(expected)
                val band = observation.candidate?.colorBandGeometry
                val calibrated = observation.calibration
                val bull = calibrated?.toBuffer(BoardPt(0.0, 0.0))
                val twenty = band?.numberOrientation?.d20CenterInBuffer
                val bullError = bull?.let { kotlin.math.hypot(it.x - expected[0], it.y - expected[1]) }
                val twentyError = twenty?.let { kotlin.math.hypot(it.x - expected[2], it.y - expected[3]) }
                assertTrue("OpenCV failed for $name", observation.state != BoardCandidateState.ENGINE_UNAVAILABLE)
                if (name == "published") assertTrue("The original photo is the positive control", calibrated != null)
                if (calibrated != null) assertTrue("Implausible 20 on $name: $twentyError", twentyError != null && twentyError < 30)
                rows.put(JSONObject().put("case", name).put("corners", JSONArray(target.toList()))
                    .put("board_state", observation.state.name)
                    .put("candidate", observation.candidate?.method?.name ?: JSONObject.NULL)
                    .put("bands", observation.candidate?.colorBands?.size ?: JSONObject.NULL)
                    .put("projection", band?.projection?.state?.name ?: JSONObject.NULL)
                    .put("sectors", band?.sectorEvidence?.state?.name ?: JSONObject.NULL)
                    .put("orientation", band?.numberOrientation?.state?.name ?: JSONObject.NULL)
                    .put("ring_colors", band?.ringRoles?.bandState?.name ?: JSONObject.NULL)
                    .put("bull_measured", band?.ringRoles?.bull != null)
                    .put("bull_fit_p95", band?.ringRoles?.bull?.checkP95Error ?: JSONObject.NULL)
                    .put("calibrated", calibrated != null)
                    .put("bull_error_px", bullError ?: JSONObject.NULL)
                    .put("d20_error_px", twentyError ?: JSONObject.NULL)
                    .put("analysis_ms", elapsed).put("diagnostics", JSONArray(diagnostics)))
            }
        } finally {
            original.recycle()
        }
        val payload = JSONObject().put("kind", "synthetic-transforms-of-published-photo")
            .put("photo_sha256", sourceHash).put("images", rows).toString().toByteArray(Charsets.UTF_8)
        File(instrumentation.targetContext.cacheDir, "neo-perspective-sweep.json").writeBytes(payload)
        instrumentation.sendStatus(2, Bundle().apply { putString("neoPerspectiveSweepSha256", digest(payload)) })
    }

    private fun analyzeOriginal(archive: ZipFile, index: Int, source: JSONObject, trace: Boolean): JSONObject {
        assertEquals(index, source.getInt("index"))
        val fileName = index.toString().padStart(4, '0') + ".jpg"
        assertEquals(fileName, source.getString("name"))
        val entry = checkNotNull(archive.getEntry(fileName))
        assertTrue(entry.size in 1..4_000_000)
        val jpeg = archive.getInputStream(entry).use { it.readBytes() }
        return analyzeJpeg(index, source, jpeg, trace)
    }

    private fun analyzeJpeg(index: Int, source: JSONObject, jpeg: ByteArray, trace: Boolean): JSONObject {
        val hash = digest(jpeg)
        assertEquals(source.getString("image_sha256"), hash)
        val width = source.getInt("width")
        val height = source.getInt("height")
        assertTrue(width in 1..4096 && height in 1..4096 && width.toLong() * height <= 8_000_000)
        val crop = source.optJSONArray("analysis_crop")?.let {
            assertEquals(4, it.length())
            FrameCrop(it.getInt(0), it.getInt(1), it.getInt(2), it.getInt(3))
        } ?: FrameCrop(0, 0, width, height)
        val geometry = FrameGeometry(width, height, crop, 0)
        val traceLines = mutableListOf<String>()
        val diagnostic: ((String) -> Unit)? = if (trace) { message ->
            if (traceLines.size < 300) traceLines += message
        } else null
        val detector = BoardCandidateDetector(diagnostic)
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = checkNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options))
        val result = try {
            assertEquals(width, bitmap.width)
            assertEquals(height, bitmap.height)
            detector.detect(bitmap, geometry)
        } finally {
            bitmap.recycle()
        }
        assertTrue("OpenCV did not analyze image $index. ${traceLines.takeLast(8).joinToString(" | ")}",
            result.state != BoardCandidateState.ENGINE_UNAVAILABLE)
        val board = result.candidate
        val bands = board?.colorBandGeometry
        return JSONObject().put("index", index).put("image_sha256", hash).put("width", width).put("height", height)
            .put("analysis_crop", JSONArray(listOf(crop.left, crop.top, crop.right, crop.bottom)))
            .put("measurement_crop", bands?.analysisCrop?.let {
                JSONArray(listOf(it.left, it.top, it.right, it.bottom))
            } ?: JSONObject.NULL)
            .put("board_state", result.state.name).put("candidate_count", result.candidates.size)
            .put("candidate_method", board?.method?.name ?: JSONObject.NULL)
            .put("measured_color_bands", board?.colorBands?.size ?: JSONObject.NULL)
            .put("ring_state", bands?.projection?.state?.name ?: JSONObject.NULL)
            .put("sector_state", bands?.sectorEvidence?.state?.name ?: JSONObject.NULL)
            .put("orientation_state", bands?.numberOrientation?.state?.name ?: JSONObject.NULL)
            .put("ring_color_state", bands?.ringRoles?.bandState?.name ?: JSONObject.NULL)
            .put("calibration", result.calibration?.let(::projectNominalGrid) ?: JSONObject.NULL)
            .apply { if (trace) put("detector_trace", JSONArray(traceLines)) }
    }

    private fun projectNominalGrid(calibration: ImageBoardCalibration): JSONObject {
        val profile = calibration.profile
        val crossings = JSONObject()
        val rings = mapOf("DoubleOuter" to profile.doubleOuter, "DoubleInner" to profile.doubleInner,
            "TrebleOuter" to profile.tripleOuter, "TrebleInner" to profile.tripleInner)
        for ((name, radius) in rings) {
            val sectors = JSONArray()
            for (slot in 0 until 20) {
                val angle = (slot + 0.5) * PI / 10
                sectors.put(point(calibration.toBuffer(BoardPt(radius * sin(angle), -radius * cos(angle)))))
            }
            crossings.put(name, sectors)
        }
        return JSONObject().put("bull", point(calibration.toBuffer(BoardPt(0.0, 0.0))))
            .put("crossings", crossings)
    }

    private fun point(value: FramePoint?): Any =
        if (value == null) JSONObject.NULL else JSONArray(listOf(value.x, value.y))

    private fun digest(payload: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
}
