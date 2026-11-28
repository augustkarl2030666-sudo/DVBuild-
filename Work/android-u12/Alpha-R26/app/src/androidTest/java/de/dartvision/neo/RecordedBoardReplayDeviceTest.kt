package de.dartvision.neo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real video pixels presented in capture order, with replay-only frame metadata. */
@RunWith(AndroidJUnit4::class)
class RecordedBoardReplayDeviceTest {
    @Test fun inspectRecordedBoardWithoutPublishingAnyScores() {
        val arguments = InstrumentationRegistry.getArguments()
        val input = arguments.getString("boardReplay")
        assumeTrue("Recorded replay is an explicit development test", input != null)
        val name = checkNotNull(input)
        assertTrue(name.matches(Regex("board-replay-[0-9a-f]{32}")))
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val exportWindows = arguments.getString("boardReplayNumberWindows") == "1"
        val report = ZipFile(File(cache, "$name.zip")).use { archive ->
            val manifestBytes = archive.getInputStream(archive.getEntry("manifest.json")).use { it.readBytes() }
            val digest = sha(manifestBytes)
            assertEquals(arguments.getString("boardReplayManifestSha256"), digest)
            val manifest = JSONObject(manifestBytes.toString(Charsets.UTF_8))
            assertEquals(1, manifest.getInt("schema"))
            assertEquals("external-recorded-video-development", manifest.getString("kind"))
            assertTrue(!manifest.getBoolean("physical_validation_proof") && !manifest.getBoolean("ground_truth"))
            val width = manifest.getInt("width")
            val height = manifest.getInt("height")
            assertTrue(width in 1..2048 && height in 1..2048)
            val geometry = FrameGeometry(width, height, FrameCrop(0, 0, width, height), 0)
            val frames = manifest.getJSONArray("frames")
            assertTrue(frames.length() in 1..600 && archive.size() == frames.length() + 1)
            val sourceHash = manifest.getString("source_video_sha256")
            val rows = inspectFrames(archive, geometry, frames, sourceHash, if (exportWindows) File(cache, name) else null)
            JSONObject()
                .put("predictor_id", BoardCandidateDetector.PREDICTOR_ID)
                .put("manifest_sha256", digest)
                .put("source_video_sha256", sourceHash)
                .put("source", "external-recorded-video-development")
                .put("physical_validation_proof", false)
                .put("automatic_scoring", false)
                .put("frames", rows)
        }
        File(cache, "$name.json").writeText(report.toString())
    }

    private fun inspectFrames(
        archive: ZipFile, geometry: FrameGeometry, frames: JSONArray, sourceHash: String,
        windowsPrefix: File?,
    ): JSONArray {
        val detector = BoardCandidateDetector()
        val calibrations = LiveCalibrationTracker()
        val changes = BoardImageChangeTracker()
        val pixels = IntArray(geometry.width * geometry.height)
        val luma = ByteArray(pixels.size)
        var stable: LiveBoardCalibration? = null
        var samplerPose: ImageBoardCalibration? = null
        var sampler: BoardLumaSampler? = null
        var lastIndex: Int? = null
        var lastTime = -1L
        val rows = JSONArray()
        for (i in 0 until frames.length()) {
            val expected = frames.getJSONObject(i)
            val index = expected.getInt("index")
            val timestamp = expected.getLong("timestamp_ns")
            assertTrue(index >= 0 && (lastIndex?.let { index == it + 1 } ?: true) && timestamp > lastTime)
            lastIndex = index
            lastTime = timestamp
            val name = expected.getString("name")
            assertEquals(index.toString().padStart(5, '0') + ".png", name)
            val bytes = archive.getInputStream(archive.getEntry(name)).use { it.readBytes() }
            val digest = sha(bytes)
            assertEquals(expected.getString("png_sha256"), digest)
            val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
            val frame = FramePacket("recorded-media:${sourceHash.take(12)}", timestamp, index + 1L, 1, geometry, 1.0)
            val started = System.nanoTime()
            val image: BoardImageObservation
            val proposal: ImageBoardCalibration?
            val sample: BoardLumaSample?
            val numberWindows: JSONObject?
            try {
                assertEquals(geometry.width, bitmap.width)
                assertEquals(geometry.height, bitmap.height)
                image = detector.detect(bitmap, geometry)
                proposal = image.calibration
                numberWindows = windowsPrefix?.let {
                    val output = File(it.parentFile, "${it.name}-$index-windows.bin")
                    writeNumberDiagnosticWindows(bitmap, image, output)
                }
                val lease = stable
                sample = if (lease != null && proposal != null) {
                    if (lease.image !== samplerPose) {
                        samplerPose = lease.image
                        sampler = BoardLumaSampler.create(lease.image)
                    }
                    BitmapLuma.copy(bitmap, pixels, luma)
                    sampler?.read(ByteBuffer.wrap(luma), geometry.width, 1, lease, frame)
                } else null
            } finally {
                bitmap.recycle()
            }
            assertTrue("OpenCV failed to load on replay frame $index", image.state != BoardCandidateState.ENGINE_UNAVAILABLE)
            stable = calibrations.observe(frame, proposal)
            val accepted = stable?.revision != null && sample?.calibrationRevision == stable.revision
            val change = if (accepted) changes.observe(checkNotNull(sample)) else {
                changes.invalidate()
                null
            }
            val bands = image.candidate?.colorBandGeometry
            val orientation = bands?.numberOrientation
            val rail = orientation?.wireRail
            rows.put(JSONObject()
                .put("index", index).put("timestamp_ns", timestamp).put("png_sha256", digest)
                .put("source_gray_sha256", expected.getString("source_gray_sha256"))
                .put("board_state", image.state.name).put("candidate_method", image.candidate?.method?.name ?: JSONObject.NULL)
                .put("measured_ring_count", image.candidate?.measuredRings?.size ?: JSONObject.NULL)
                .put("color_band_measurements", JSONArray(image.candidate?.colorBands.orEmpty().map { it.measurementSource }))
                .put("ring_projection", bands?.projection?.state?.name ?: JSONObject.NULL)
                .put("sector_state", bands?.sectorEvidence?.state?.name ?: JSONObject.NULL)
                .put("orientation_state", orientation?.state?.name ?: JSONObject.NULL)
                .put("printed_readings", orientation?.readings?.let { readings ->
                    JSONObject().also { result ->
                        readings.forEach { (layout, values) -> result.put(layout.name, numberReadings(values)) }
                    }
                })
                .put("wire_rail", rail?.let {
                    JSONObject().put("state", it.state.name).put("glyph_windows", it.glyphWindows)
                        .put("windows", JSONArray(it.windows.map { row ->
                            JSONObject().put("slot", row.slot).put("middle_row", row.middleRow).put("slope", row.slope)
                                .put("fit_columns", row.fitColumns).put("check_columns", row.checkColumns)
                        }))
                        .put("readings", numberReadings(it.readings))
                        .put("attached_glyph_windows", it.attachedGlyphWindows)
                        .put("attached_readings", numberReadings(it.attachedReadings))
                        .put("split_glyph_windows", it.splitGlyphWindows)
                        .put("split_readings", numberReadings(it.splitReadings))
                })
                .put("number_windows", numberWindows)
                .put("ring_roles", bands?.ringRoles?.bandState?.name ?: JSONObject.NULL)
                .put("calibration_proposed", proposal != null)
                .put("calibration_revision", stable?.revision ?: JSONObject.NULL)
                .put("change_state", change?.state?.name ?: JSONObject.NULL)
                .put("change_regions", change?.regions?.size ?: JSONObject.NULL)
                .put("elapsed_ms", (System.nanoTime() - started) / 1e6))
        }
        return rows
    }

    private fun numberReadings(values: List<BoardNumberReading>) = JSONArray(values.map {
        JSONObject().put("slot", it.slot).put("number", it.number).put("similarity", it.similarity).put("margin", it.margin)
    })

    private object BitmapLuma {
        fun copy(bitmap: Bitmap, pixels: IntArray, luma: ByteArray) {
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            for (i in pixels.indices) {
                val p = pixels[i]
                luma[i] = ((77 * Color.red(p) + 150 * Color.green(p) + 29 * Color.blue(p)) / 256).toByte()
            }
        }
    }

    private fun sha(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
