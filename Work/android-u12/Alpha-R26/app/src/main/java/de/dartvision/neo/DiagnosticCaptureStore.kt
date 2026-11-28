package de.dartvision.neo

import android.graphics.Bitmap
import android.os.Build
import de.dartvision.neo.domain.DiagnosticSequence
import de.dartvision.neo.domain.FramePacket
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

enum class CaptureSource(val value:String) {
    ANDROID_EMULATOR("android-emulator"),ANDROID_DEVICE_UNVERIFIED("android-device-unverified"),SYNTHETIC_TEST("synthetic-test");
    companion object {
        fun current()=if(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.contains("generic"))ANDROID_EMULATOR else ANDROID_DEVICE_UNVERIFIED
    }
}

data class DiagnosticImage(val bitmap: Bitmap, val frame: FramePacket) {
    internal fun validate() {
        require(!bitmap.isRecycled && bitmap.width == frame.geometry.width && bitmap.height == frame.geometry.height) {
            "Bitmap/frame dimensions differ or the bitmap was released"
        }
    }
}

/** Explicit local image diagnostics, independent of game storage and never a training approval. */
class DiagnosticCaptureStore(private val root:File,private val maxBytes:Long=50L*1024*1024) {
    fun save(bitmap:Bitmap,packet:FramePacket,source:CaptureSource,consentGranted:Boolean,groupId:String=processGroup):File = synchronized(lock) {
        require(consentGranted){"Explicit local capture consent required"}
        require(UUID.fromString(groupId).toString()==groupId)
        val captured = DiagnosticImage(bitmap, packet).also { it.validate() }
        val id = UUID.randomUUID().toString()
        publish(id, "capture", bitmap.byteCount.toLong()) { pending, _ ->
            writeImage(pending, captured, source, id, groupId)
        }
    }

    fun saveSequence(images: List<DiagnosticImage>, source: CaptureSource, consentGranted: Boolean): File = synchronized(lock) {
        require(consentGranted) { "Explicit local capture consent required" }
        require(DiagnosticSequence.isComplete(images.map(DiagnosticImage::frame))) { "Incomplete or incompatible camera sequence" }
        images.forEach(DiagnosticImage::validate)
        val id = UUID.randomUUID().toString()
        publish(id, "sequence", images.sumOf { it.bitmap.byteCount.toLong() }) { pending, budget ->
            val frames = JSONArray()
            var remaining = budget
            for (captured in images) {
                val captureId = UUID.randomUUID().toString()
                val directory = File(pending, "capture-$captureId")
                check(directory.mkdir()) { "New frame directory unavailable" }
                val manifest = writeImage(directory, captured, source, captureId, id)
                remaining -= manifest.length() + File(directory, "image.png").length()
                check(remaining >= 0) { "Local diagnostic storage limit reached" }
                frames.put(JSONObject().put("capture_id", captureId).put("manifest_sha256", sha256(manifest))
                    .put("timestamp_ns", captured.frame.timestampNs).put("frame_id", captured.frame.frameId))
            }
            writeManifest(File(pending, "manifest.json"), JSONObject()
                .put("schema", 1).put("kind", "local-diagnostic-sequence").put("sequence_id", id)
                .put("saved_at_utc", Instant.now().toString()).put("source_kind", source.value)
                .put("consent_local_diagnostic", true).put("frames", frames)
                .put("training_permitted", false).put("physical_validation_proof", false))
        }
    }

    private fun publish(id: String, kind: String, rawBytes: Long, write: (File, Long) -> Unit): File {
        require(maxBytes > 0)
        check(!Files.isSymbolicLink(root.toPath())){"Capture root must not be a link"}
        check(root.isDirectory||root.mkdirs()){"Capture directory unavailable"}
        val existing = bytesIn(root)
        check(existing<maxBytes){"Local diagnostic storage limit reached"}
        check(root.usableSpace > rawBytes + 1024 * 1024) { "Insufficient free space" }
        val pending=File(root,"pending-$id");val target=File(root,"$kind-$id")
        check(!target.exists()&&pending.mkdir()){"New capture directory unavailable"}
        try {
            val budget = maxBytes - existing
            write(pending, budget)
            check(bytesIn(pending) <= budget) { "Local diagnostic storage limit reached" }
            check(!target.exists()&&pending.renameTo(target)){"Capture could not be published"}
            return target
        } catch (error: Exception) {
            // The pending directory was created solely by this invocation.
            pending.deleteRecursively()
            throw error
        }
    }

    private fun bytesIn(directory: File): Long =
        directory.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) }
            .filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }.sumOf(File::length)

    private fun writeImage(directory: File, captured: DiagnosticImage, source: CaptureSource, id: String, groupId: String): File {
        val (bitmap, packet) = captured
        val image = File(directory, "image.png")
        val manifest = File(directory, "manifest.json")
        FileOutputStream(image).use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
            out.fd.sync()
        }
        val geometry = packet.geometry
        val crop = geometry.crop
        val metadata = JSONObject().put("schema", 1).put("kind", "local-diagnostic-capture").put("capture_id", id)
            .put("capture_group_id", groupId).put("captured_at_utc", Instant.now().toString())
            .put("source_kind", source.value).put("consent_local_diagnostic", true)
            .put("pixel_origin", "imageproxy-buffer-unrotated").put("image_file", "image.png")
            .put("image_sha256", sha256(image)).put("image_bytes", image.length())
            .put("width", geometry.width).put("height", geometry.height).put("rotation_degrees", geometry.rotationDegrees)
            .put("crop", JSONObject().put("left", crop.left).put("top", crop.top).put("right", crop.right).put("bottom", crop.bottom))
            .put("camera_id", packet.cameraId).put("timestamp_ns", packet.timestampNs)
            .put("frame_id", packet.frameId).put("generation_id", packet.generationId)
            .put("zoom_state_ratio", packet.zoomStateRatio ?: JSONObject.NULL)
            .put("board_profile", "UNKNOWN").put("annotation_status", "UNLABELLED")
            .put("split_group", JSONObject.NULL).put("training_permitted", false).put("physical_validation_proof", false)
        writeManifest(manifest, metadata)
        return manifest
    }

    private fun writeManifest(file: File, metadata: JSONObject) {
        FileOutputStream(file).use { out ->
            out.write(metadata.toString(2).toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
    }
    companion object {
        private val lock=Any()
        private val processGroup=UUID.randomUUID().toString()
        fun sha256(file:File):String {
            val digest=MessageDigest.getInstance("SHA-256")
            file.inputStream().use{stream->val bytes=ByteArray(8192);while(true){val n=stream.read(bytes);if(n<0)break;digest.update(bytes,0,n)}}
            return digest.digest().joinToString(""){"%02x".format(it)}
        }
    }
}
