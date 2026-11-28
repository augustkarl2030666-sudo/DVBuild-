package de.dartvision.neo

import android.content.Intent
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import android.graphics.BitmapFactory
import de.dartvision.neo.domain.GuideInstruction
import org.json.JSONObject

@RunWith(AndroidJUnit4::class)
class DiagnosticCaptureSmokeTest {
    private val i=InstrumentationRegistry.getInstrumentation()
    private fun views(root:View):List<View> = listOf(root)+if(root is ViewGroup)(0 until root.childCount).flatMap{views(root.getChildAt(it))}else emptyList()
    private fun captures()=File(i.targetContext.filesDir,"diagnostics").listFiles()?.filter{it.isDirectory&&it.name.startsWith("capture-")}?:emptyList()
    private fun sequences() = File(i.targetContext.filesDir, "diagnostics").listFiles()
        .orEmpty().filter { it.isDirectory && it.name.startsWith("sequence-") }

    private fun clickDialog(text: String) {
        val deadline = android.os.SystemClock.uptimeMillis() + 10_000
        var button: AccessibilityNodeInfo?
        do {
            button = i.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)
                ?.firstOrNull { it.text?.toString()?.equals(text, ignoreCase = true) == true && it.isClickable && it.isVisibleToUser }
            if (button == null) android.os.SystemClock.sleep(50)
        } while (button == null && android.os.SystemClock.uptimeMillis() < deadline)
        assertNotNull("Confirmation control $text", button)
        assertTrue(button!!.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
    private fun click(activity:NeoActivity,text:String){
        UiTestWait.until(i,"enabled $text"){views(activity.window.decorView).filterIsInstance<TextView>().any{it.text.toString().removePrefix("✓  ")==text&&it.isEnabled}}
        i.runOnMainSync{assertTrue(views(activity.window.decorView).filterIsInstance<TextView>().single{it.text.toString().removePrefix("✓  ")==text}.performClick())}
    }
    private fun startGuide():NeoActivity {
        assumeTrue("Virtual camera capture only",Build.HARDWARE in listOf("ranchu","goldfish"))
        val activity=i.startActivitySync(Intent(i.targetContext,NeoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        UiTestWait.home(i,{activity},{views(activity.window.decorView)})
        click(activity,"NEUES SPIEL");click(activity,"1");click(activity,"WEITER ZUR SPIELWAHL");click(activity,"Count-Up · 8 Runden")
        UiTestWait.until(i,"guide"){views(activity.window.decorView).filterIsInstance<TextView>().any{it.text.toString()=="KAMERA POSITIONIEREN"}}
        return activity
    }
    @Test fun cancelledCaptureRequiresConsentAndLeavesJournalUntouched(){
        val activity=startGuide()
        try {
            val count=captures().size
            val store=EventStore(i.targetContext);val before=store.lastSession()!!;val payload=GameCodec.encode(before.second);val events=store.eventCount(before.first)
            click(activity,"BILD")
            val title="Bild für lokale Diagnose sichern?"
            val deadline=android.os.SystemClock.uptimeMillis()+10000
            var visible=false
            do {visible=i.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(title)?.any{it.text?.toString()==title&&it.isVisibleToUser}==true
                if(!visible)android.os.SystemClock.sleep(50)
            }while(!visible&&android.os.SystemClock.uptimeMillis()<deadline)
            assertTrue("Explicit consent dialog must be visible",visible)
            i.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);i.waitForIdleSync()
            assertEquals(count,captures().size)
            assertEquals(payload,GameCodec.encode(store.lastSession()!!.second));assertEquals(events,store.eventCount(before.first));store.close()
        }finally{i.runOnMainSync{activity.finish()}}
    }
    @Test fun confirmedVirtualCapturePreservesPixelsMetadataAndGame(){
        val activity=startGuide()
        try {
            UiTestWait.until(i,"CameraX quality before explicit capture"){
                views(activity.window.decorView).filterIsInstance<TextView>().any { view ->
                    GuideInstruction.entries.any { it.message == view.text.toString() }
                }
            }
            val beforeIds=captures().map{it.name}.toSet()
            val store=EventStore(i.targetContext);val before=store.lastSession()!!;val payload=GameCodec.encode(before.second);val events=store.eventCount(before.first)
            click(activity,"BILD")
            clickDialog("Lokal aufnehmen")
            UiTestWait.until(i,"capture persisted and UI acknowledged"){
                views(activity.window.decorView).filterIsInstance<TextView>().any{it.text.toString()=="GESICHERT"&&it.isEnabled}
            }
            val added=captures().filter{it.name !in beforeIds};assertEquals(1,added.size)
            val file=File(added.single(),"image.png");val meta=JSONObject(File(added.single(),"manifest.json").readText())
            val bitmap=BitmapFactory.decodeFile(file.path)!!
            assertEquals(meta.getInt("width"),bitmap.width);assertEquals(meta.getInt("height"),bitmap.height);bitmap.recycle()
            assertEquals(DiagnosticCaptureStore.sha256(file),meta.getString("image_sha256"))
            assertEquals("android-emulator",meta.getString("source_kind"));assertTrue(meta.getBoolean("consent_local_diagnostic"))
            assertFalse(meta.getBoolean("training_permitted"));assertFalse(meta.getBoolean("physical_validation_proof"))
            assertEquals(payload,GameCodec.encode(store.lastSession()!!.second));assertEquals(events,store.eventCount(before.first));store.close()
            android.util.Log.i("NeoCaptureTest","PASS type=android-emulator file=${added.single().name} width=${meta.getInt("width")} height=${meta.getInt("height")} sha256=${meta.getString("image_sha256")}; no physical ground truth")
        }finally{i.runOnMainSync{activity.finish()}}
    }

    @Test fun explicitSequenceConfirmationPreservesFrameClockImagesAndTheJournal() {
        val activity = startGuide()
        val store = EventStore(i.targetContext)
        try {
            UiTestWait.until(i, "CameraX stream") {
                views(activity.window.decorView).filterIsInstance<TextView>().any {
                    val text = it.text.toString()
                    GuideInstruction.entries.any { entry -> entry.message == text }
                }
            }
            val previousSequences = sequences().map { it.name }.toSet()
            val previousImages = captures().map { it.name }.toSet()
            val (session, game) = checkNotNull(store.lastSession())
            val payload = GameCodec.encode(game)
            val eventCount = store.eventCount(session)

            click(activity, "BILD")
            clickDialog("Bildfolge")
            clickDialog("Abbrechen")
            i.waitForIdleSync()
            assertEquals(previousSequences, sequences().map { it.name }.toSet())
            assertEquals(previousImages, captures().map { it.name }.toSet())

            click(activity, "BILD")
            clickDialog("Bildfolge")
            clickDialog("Bildfolge aufnehmen")
            UiTestWait.until(i, "sequence persisted and UI acknowledged") {
                views(activity.window.decorView).filterIsInstance<TextView>()
                    .any { it.text.toString() == "GESICHERT" && it.isEnabled }
            }
            val added = sequences().filter { it.name !in previousSequences }.single()
            val file = File(added, "manifest.json")
            val manifest = JSONObject(file.readText())
            assertEquals("android-emulator", manifest.getString("source_kind"))
            assertTrue(manifest.getBoolean("consent_local_diagnostic"))
            assertFalse(manifest.getBoolean("training_permitted"))
            assertFalse(manifest.getBoolean("physical_validation_proof"))
            val frames = manifest.getJSONArray("frames")
            assertEquals(12, frames.length())
            val metadata = (0 until frames.length()).map { index ->
                val listed = frames.getJSONObject(index)
                val directory = File(added, "capture-${listed.getString("capture_id")}")
                val child = File(directory, "manifest.json")
                val image = File(directory, "image.png")
                assertEquals(DiagnosticCaptureStore.sha256(child), listed.getString("manifest_sha256"))
                val frame = JSONObject(child.readText())
                assertEquals(frame.getLong("timestamp_ns"), listed.getLong("timestamp_ns"))
                assertEquals(frame.getLong("frame_id"), listed.getLong("frame_id"))
                assertEquals(DiagnosticCaptureStore.sha256(image), frame.getString("image_sha256"))
                val bitmap = checkNotNull(BitmapFactory.decodeFile(image.path))
                assertEquals(frame.getInt("width"), bitmap.width)
                assertEquals(frame.getInt("height"), bitmap.height)
                bitmap.recycle()
                frame
            }
            assertEquals(1, metadata.map { it.getLong("generation_id") }.toSet().size)
            assertEquals(1, metadata.map { it.getString("camera_id") }.toSet().size)
            val gaps = metadata.zipWithNext { a, b -> b.getLong("timestamp_ns") - a.getLong("timestamp_ns") }
            assertTrue(gaps.all { it in 150_000_000L..450_000_000L })
            assertEquals(payload, GameCodec.encode(checkNotNull(store.lastSession()).second))
            assertEquals(eventCount, store.eventCount(session))
            assertEquals(previousImages, captures().map { it.name }.toSet())
            android.util.Log.i("NeoCaptureTest", "sequenceFile=${added.name} sha256=${DiagnosticCaptureStore.sha256(file)} " +
                "frames=${frames.length()} minGapNs=${gaps.min()} maxGapNs=${gaps.max()} durationNs=${gaps.sum()}")
        } finally {
            store.close()
            i.runOnMainSync { activity.finish() }
        }
    }
}
