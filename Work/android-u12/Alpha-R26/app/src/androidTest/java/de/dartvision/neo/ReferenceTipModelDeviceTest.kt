package de.dartvision.neo

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.math.round
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.dnn.Dnn
import org.opencv.dnn.Net
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** A development-only comparison. The application APK does not contain the model. */
@RunWith(AndroidJUnit4::class)
class ReferenceTipModelDeviceTest {
    @Test fun predictsPinnedPublisherFramesThroughNativeOpenCv() {
        val arguments = InstrumentationRegistry.getArguments()
        val name = arguments.getString("neoTipModelReplay")
        assumeTrue("Explicit emulator model fixture required", name != null)
        require(checkNotNull(name).matches(Regex("tip-model-replay-[0-9a-f]{32}")))
        require(Build.HARDWARE in setOf("ranchu", "goldfish"))
        check(OpenCVLoader.initLocal())
        Core.setNumThreads(2)

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val cache = instrumentation.targetContext.cacheDir
        val payload = ZipFile(File(cache, "$name.zip")).use { archive ->
            require(archive.size() == 8)
            val manifest = readEntry(archive, "manifest.json", 16_384)
            val manifestHash = sha256(manifest)
            require(manifestHash == arguments.getString("neoTipModelManifestSha256"))
            val descriptor = JSONObject(manifest.toString(Charsets.UTF_8))
            require(descriptor.getString("kind") == "publisher-tip-model-development")
            require(descriptor.getString("model_sha256") == MODEL_SHA256)
            val model = readEntry(archive, "darts.onnx", 12_000_000)
            require(sha256(model) == MODEL_SHA256)
            val modelBuffer = MatOfByte(*model)
            val net = try {
                Dnn.readNetFromONNX(modelBuffer)
            } finally {
                modelBuffer.release()
            }
            check(!net.empty())
            net.setPreferableBackend(Dnn.DNN_BACKEND_OPENCV)
            net.setPreferableTarget(Dnn.DNN_TARGET_CPU)
            val frames = descriptor.getJSONArray("frames")
            require(frames.length() == 6)
            val rows = JSONArray()
            for (index in 0 until frames.length()) {
                val frame = frames.getJSONObject(index)
                require(frame.getInt("index") == index)
                val jpeg = readEntry(archive, "frame-$index.jpg", 4_000_000)
                val imageHash = sha256(jpeg)
                require(imageHash == frame.getString("image_sha256"))
                rows.put(predict(net, jpeg).put("index", index).put("image_sha256", imageHash))
            }
            JSONObject().put("manifest_sha256", manifestHash).put("model_sha256", MODEL_SHA256)
                .put("automatic_scoring", false).put("physical_validation_proof", false)
                .put("frames", rows).toString().toByteArray(Charsets.UTF_8)
        }
        val output = File(cache, "$name.json")
        check(output.createNewFile())
        output.writeBytes(payload)
        instrumentation.sendStatus(2, Bundle().apply { putString("neoTipModelReportSha256", sha256(payload)) })
    }

    private fun predict(net: Net, jpeg: ByteArray): JSONObject {
        val encoded = MatOfByte(*jpeg)
        val source = try {
            Imgcodecs.imdecode(encoded, Imgcodecs.IMREAD_COLOR or Imgcodecs.IMREAD_IGNORE_ORIENTATION)
        } finally {
            encoded.release()
        }
        val canvas = Mat(SIDE, SIDE, CvType.CV_8UC3, Scalar(114.0, 114.0, 114.0))
        try {
            require(!source.empty() && source.channels() == 3)
            val width = source.cols()
            val height = source.rows()
            require(width in 1..4096 && height in 1..4096 && width.toLong() * height <= 8_000_000L)
            val scale = minOf(SIDE.toDouble() / width, SIDE.toDouble() / height)
            val scaledWidth = round(width * scale).toInt()
            val scaledHeight = round(height * scale).toInt()
            val left = (SIDE - scaledWidth) / 2
            val top = (SIDE - scaledHeight) / 2
            val region = canvas.submat(Rect(left, top, scaledWidth, scaledHeight))
            try {
                Imgproc.resize(source, region, region.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
            } finally {
                region.release()
            }
            val blob = Dnn.blobFromImage(canvas, 1.0 / 255.0, Size(SIDE.toDouble(), SIDE.toDouble()),
                Scalar(0.0), true, false, CvType.CV_32F)
            try {
                net.setInput(blob)
                val start = SystemClock.elapsedRealtimeNanos()
                val output = net.forward()
                val elapsed = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
                try {
                    check(output.dims() == 3 && output.size(0) == 1 && output.size(1) == 5 &&
                        output.size(2) == CANDIDATES)
                    val values = FloatArray(5 * CANDIDATES) { Float.NaN }
                    check(output.get(intArrayOf(0, 0, 0), values) > 0 && values.all(Float::isFinite))
                    val scores = 4 * CANDIDATES
                    val best = (0 until CANDIDATES).maxBy { values[scores + it] }
                    val confidence = values[scores + best].toDouble()
                    require(confidence in 0.0..1.0)
                    val above = (0 until CANDIDATES).count { values[scores + it] >= 0.50f }
                    val point = if (above > 0) JSONArray(listOf(
                        (values[best] - left) / (scaledWidth.toDouble() / width),
                        (values[CANDIDATES + best] - top) / (scaledHeight.toDouble() / height),
                    )) else JSONObject.NULL
                    return JSONObject().put("highest_confidence", confidence)
                        .put("raw_above_threshold", above).put("top_pixel_xy", point)
                        .put("inference_ms", elapsed).put("width", width).put("height", height)
                } finally {
                    output.release()
                }
            } finally {
                blob.release()
            }
        } finally {
            source.release()
            canvas.release()
        }
    }

    private fun readEntry(archive: ZipFile, name: String, maximum: Int): ByteArray {
        val entry = checkNotNull(archive.getEntry(name))
        require(entry.size in 1L..maximum.toLong())
        return archive.getInputStream(entry).use { stream ->
            stream.readNBytes(maximum + 1).also { check(it.size.toLong() == entry.size) }
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val SIDE = 1280
        const val CANDIDATES = 33_600
        const val MODEL_SHA256 = "ddc167227e98365192d8864682704216d52fc1b18614c1e5c5980cd41ee93725"
    }
}
