package de.dartvision.neo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.UUID

/** Own synthetic bitmaps in an isolated test directory. Never physical evidence. */
@RunWith(AndroidJUnit4::class)
class DiagnosticCaptureStoreTest {
    private lateinit var parent:File
    private lateinit var bitmap:Bitmap
    private val packet=FramePacket("synthetic-camera",100,1,2,FrameGeometry(4,3,FrameCrop(1,0,4,3),90),1.25)
    @Before fun prepare(){
        parent=File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,"neo-capture-test-${UUID.randomUUID()}")
        check(parent.mkdir());bitmap=Bitmap.createBitmap(4,3,Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED);bitmap.setPixel(3,2,Color.BLUE)
    }
    @After fun close(){
        if(!bitmap.isRecycled)bitmap.recycle()
        // Only this newly generated isolated test root, never real diagnostic captures.
        check(parent.canonicalFile.parentFile==InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.canonicalFile)
        parent.deleteRecursively()
    }
    @Test fun noConsentDoesNotCreateFiles(){
        val root=File(parent,"captures")
        assertThrows(IllegalArgumentException::class.java){DiagnosticCaptureStore(root).save(bitmap,packet,CaptureSource.SYNTHETIC_TEST,false)}
        assertFalse(root.exists())
    }
    @Test fun pngHashGeometryAndProvenanceAreExact(){
        val directory=DiagnosticCaptureStore(File(parent,"captures")).save(bitmap,packet,CaptureSource.SYNTHETIC_TEST,true)
        val image=File(directory,"image.png");val meta=JSONObject(File(directory,"manifest.json").readText())
        val decoded=BitmapFactory.decodeFile(image.path)!!
        assertEquals(4,decoded.width);assertEquals(3,decoded.height)
        assertEquals(Color.RED,decoded.getPixel(0,0));assertEquals(Color.BLUE,decoded.getPixel(3,2));decoded.recycle()
        assertEquals(DiagnosticCaptureStore.sha256(image),meta.getString("image_sha256"))
        assertEquals(90,meta.getInt("rotation_degrees"));assertEquals(1,meta.getJSONObject("crop").getInt("left"))
        assertEquals("synthetic-test",meta.getString("source_kind"));assertEquals("imageproxy-buffer-unrotated",meta.getString("pixel_origin"))
        assertEquals("UNKNOWN",meta.getString("board_profile"));assertEquals("UNLABELLED",meta.getString("annotation_status"))
        assertFalse(meta.getBoolean("training_permitted"));assertFalse(meta.getBoolean("physical_validation_proof"));assertTrue(meta.isNull("split_group"))
        assertFalse(meta.has("names"));assertFalse(meta.has("session_id"))
    }
    @Test fun sizeLimitFailurePublishesNothingAndPreservesExistingData(){
        val root=File(parent,"captures");check(root.mkdir());val sentinel=File(root,"existing.txt").apply{writeText("preserve")}
        assertThrows(IllegalStateException::class.java){DiagnosticCaptureStore(root,20).save(bitmap,packet,CaptureSource.SYNTHETIC_TEST,true)}
        assertEquals("preserve",sentinel.readText());assertEquals(listOf("existing.txt"),root.listFiles()!!.map{it.name})
    }
    @Test fun twoCapturesKeepEarlierBytesAndUseSameProcessGroup(){
        val store=DiagnosticCaptureStore(File(parent,"captures"))
        val first=store.save(bitmap,packet,CaptureSource.SYNTHETIC_TEST,true)
        val before=File(first,"manifest.json").readBytes();val image=File(first,"image.png").readBytes()
        val second=store.save(bitmap,packet.copy(frameId=2,timestampNs=200),CaptureSource.SYNTHETIC_TEST,true)
        assertNotEquals(first.name,second.name);assertArrayEquals(before,File(first,"manifest.json").readBytes());assertArrayEquals(image,File(first,"image.png").readBytes())
        assertEquals(JSONObject(String(before)).getString("capture_group_id"),JSONObject(File(second,"manifest.json").readText()).getString("capture_group_id"))
    }
    @Test fun invalidDimensionsAndGroupAreRejectedBeforeCreatingRoot(){
        val root=File(parent,"captures");val store=DiagnosticCaptureStore(root)
        assertThrows(IllegalArgumentException::class.java){store.save(bitmap,packet.copy(geometry=FrameGeometry(3,3,FrameCrop(0,0,3,3),0)),CaptureSource.SYNTHETIC_TEST,true)}
        assertThrows(IllegalArgumentException::class.java){store.save(bitmap,packet,CaptureSource.SYNTHETIC_TEST,true,"../bad")}
        assertFalse(root.exists())
    }
    @Test fun filesystemConflictAndSymlinkCannotOverwriteExistingFiles(){
        val conflict=File(parent,"conflict").apply{writeText("preserve")}
        assertThrows(IllegalStateException::class.java){DiagnosticCaptureStore(conflict).save(bitmap,packet,CaptureSource.SYNTHETIC_TEST,true)}
        assertEquals("preserve",conflict.readText())
        val actual=File(parent,"actual").apply{mkdir()};val link=File(parent,"linked")
        Files.createSymbolicLink(link.toPath(),actual.toPath())
        assertThrows(IllegalStateException::class.java){DiagnosticCaptureStore(link).save(bitmap,packet,CaptureSource.SYNTHETIC_TEST,true)}
        assertTrue(actual.listFiles()!!.isEmpty());link.delete()
    }

    private fun syntheticSequence() = List(DiagnosticSequence.FRAME_COUNT) { index ->
        DiagnosticImage(bitmap, packet.copy(
            timestampNs = packet.timestampNs + index * DiagnosticSequence.MIN_GAP_NS,
            frameId = packet.frameId + index,
        ))
    }

    @Test fun sequenceIsPublishedAsOneOrderedGroupWithBoundManifestHashes() {
        val directory = DiagnosticCaptureStore(File(parent, "captures")).saveSequence(
            syntheticSequence(), CaptureSource.SYNTHETIC_TEST, consentGranted = true,
        )
        val manifest = JSONObject(File(directory, "manifest.json").readText())
        val id = manifest.getString("sequence_id")
        assertEquals("sequence-$id", directory.name)
        assertEquals("local-diagnostic-sequence", manifest.getString("kind"))
        assertFalse(manifest.getBoolean("training_permitted"))
        assertFalse(manifest.getBoolean("physical_validation_proof"))
        val index = manifest.getJSONArray("frames")
        assertEquals(DiagnosticSequence.FRAME_COUNT, index.length())
        for (i in 0 until index.length()) {
            val listed = index.getJSONObject(i)
            val frame = File(directory, "capture-${listed.getString("capture_id")}")
            val info = File(frame, "manifest.json")
            assertEquals(DiagnosticCaptureStore.sha256(info), listed.getString("manifest_sha256"))
            val metadata = JSONObject(info.readText())
            assertEquals(id, metadata.getString("capture_group_id"))
            assertEquals(packet.timestampNs + i * DiagnosticSequence.MIN_GAP_NS, metadata.getLong("timestamp_ns"))
            assertEquals(packet.frameId + i, metadata.getLong("frame_id"))
            assertEquals(packet.generationId, metadata.getLong("generation_id"))
            assertEquals(DiagnosticCaptureStore.sha256(File(frame, "image.png")), metadata.getString("image_sha256"))
        }
    }

    @Test fun sequenceRejectsMissingConsentAndChangedGeometryAndRollsBackASizeFailure() {
        val root = File(parent, "captures")
        val store = DiagnosticCaptureStore(root)
        val complete = syntheticSequence()
        assertThrows(IllegalArgumentException::class.java) { store.saveSequence(complete, CaptureSource.SYNTHETIC_TEST, false) }
        val incompatible = complete.dropLast(1) + complete.last().let { it.copy(frame = it.frame.copy(generationId = 20)) }
        assertThrows(IllegalArgumentException::class.java) { store.saveSequence(incompatible, CaptureSource.SYNTHETIC_TEST, true) }
        assertFalse(root.exists())

        val earlier = store.save(bitmap, packet, CaptureSource.SYNTHETIC_TEST, consentGranted = true)
        val existingManifest = File(earlier, "manifest.json")
        val earlierBytes = existingManifest.readBytes()
        val budget = existingManifest.length() * 3
        assertThrows(IllegalStateException::class.java) {
            DiagnosticCaptureStore(root, budget).saveSequence(complete, CaptureSource.SYNTHETIC_TEST, true)
        }
        assertEquals(listOf(earlier.name), root.list()!!.toList())
        assertArrayEquals(earlierBytes, existingManifest.readBytes())
    }
}
