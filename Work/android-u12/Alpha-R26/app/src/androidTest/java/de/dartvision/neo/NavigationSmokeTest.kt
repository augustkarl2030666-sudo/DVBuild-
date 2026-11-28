package de.dartvision.neo

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Session-creating UI tests are restricted to project emulators. */
@RunWith(AndroidJUnit4::class)
class NavigationSmokeTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private var activity:NeoActivity?=null
    private fun views(root:View):List<View> = listOf(root)+
        if(root is ViewGroup)(0 until root.childCount).flatMap{views(root.getChildAt(it))} else emptyList()
    private fun all()=views(activity!!.window.decorView)
    private fun texts()=all().filterIsInstance<TextView>().map{it.text.toString()}
    private fun await(description:String,condition:()->Boolean)=UiTestWait.until(instrumentation,description,condition=condition)
    private fun click(text:String){
        await("enabled $text"){all().filterIsInstance<TextView>().any{it.text.toString().removePrefix("✓  ")==text && it.isEnabled}}
        instrumentation.runOnMainSync{
            val view=all().filterIsInstance<TextView>().single{it.text.toString().removePrefix("✓  ")==text}
            assertTrue(view.performClick())
        }
    }
    private fun names(values:List<String>){
        await("${values.size} name fields"){all().filterIsInstance<EditText>().size==values.size}
        instrumentation.runOnMainSync{all().filterIsInstance<EditText>().forEachIndexed{i,input->input.setText(values[i])}}
    }
    private fun launchActivity(){
        activity=instrumentation.startActivitySync(Intent(instrumentation.targetContext,NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        instrumentation.waitForIdleSync()
    }
    @Before fun launch(){
        assumeTrue("Emulator-only UI flow",Build.HARDWARE in listOf("ranchu","goldfish"))
        launchActivity();UiTestWait.home(instrumentation,{activity!!},::all)
    }
    @After fun close(){instrumentation.runOnMainSync{activity?.finish()}}
    private fun reopenActivity(){
        instrumentation.runOnMainSync{activity!!.finish()};instrumentation.waitForIdleSync();launchActivity()
    }
    private fun beginCountUp(){
        click("NEUES SPIEL");click("1");names(listOf("Emulator Test"))
        click("WEITER ZUR SPIELWAHL");click(de.dartvision.neo.domain.GameMode.COUNT_UP.label)
        await("committed session and guide"){"KAMERA POSITIONIEREN" in texts()}
    }
    private fun assertCountUpState(darts:Int,score:Int){
        await("Count-Up dart=$darts score=$score"){
            texts().any{it.startsWith("Count-Up · 8 Runden · Runde 1 · Dart $darts/3")} && score.toString() in texts()
        }
    }

    @Test fun landscapeRotationKeepsFullHeightCameraAndSamePartie() {
        beginCountUp()
        val owner = activity!!
        val camera = NeoActivity::class.java.getDeclaredField("camera").apply { isAccessible = true }
            .get(owner) as CameraController
        await("initial setup camera frame") { camera.lastFrame?.previewProjection != null }
        val before = checkNotNull(camera.lastFrame)
        fun prefer(orientation: Int) = instrumentation.runOnMainSync {
            owner.requestedOrientation = orientation
        }
        fun landscapeCamera(action: String) {
            await("landscape $action and fresh camera projection") {
                val preview = all().filterIsInstance<androidx.camera.view.PreviewView>().singleOrNull()
                NeoScreens.wideLayout(owner) && action in texts() && preview != null &&
                    preview.height > NeoStyle.dp(owner, 250) &&
                    camera.lastFrame?.let { it.generationId > before.generationId && it.previewProjection != null } == true
            }
            instrumentation.runOnMainSync {
                val preview = all().filterIsInstance<androidx.camera.view.PreviewView>().single()
                val control = all().filterIsInstance<TextView>().single { it.text.toString() == action }
                val previewRect = Rect()
                val controlRect = Rect()
                assertTrue(preview.getGlobalVisibleRect(previewRect) && control.getGlobalVisibleRect(controlRect))
                assertTrue("Controls should sit beside the camera", controlRect.left >= previewRect.right)
                assertEquals(control.height, controlRect.height())
            }
        }
        try {
            instrumentation.runOnMainSync { camera.setZoom(.25f) }
            prefer(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
            landscapeCamera("SPIEL STARTEN")
            await("zoom restored in landscape") { camera.lastFrame?.zoomStateRatio == 1.25 }
            click("SPIEL STARTEN")
            landscapeCamera("TREFFER EINTRAGEN")
            assertCountUpState(0,0)
            prefer(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
            await("game returns to portrait") { !NeoScreens.wideLayout(owner) && camera.lastFrame?.zoomStateRatio == 1.25 }
            assertCountUpState(0,0)
        } finally {
            prefer(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
        }
    }

    @Test fun systemBackFromModesPreservesEditedNames(){
        click("NEUES SPIEL");click("2");names(listOf("Ada","Ben"));click("WEITER ZUR SPIELWAHL")
        await("mode selection"){"SCHRITT 3 / 3" in texts()}
        instrumentation.runOnMainSync{activity!!.onBackPressedDispatcher.onBackPressed()}
        await("names restored"){all().filterIsInstance<EditText>().size==2}
        instrumentation.runOnMainSync{
            assertFalse(activity!!.isFinishing)
            assertEquals(listOf("Ada","Ben"),all().filterIsInstance<EditText>().map{it.text.toString()})
            all().filterIsInstance<EditText>()[0].setText("Ada neu")
            activity!!.onBackPressedDispatcher.onBackPressed()
        }
        click("2")
        await("edited names restored"){all().filterIsInstance<EditText>().size==2}
        instrumentation.runOnMainSync{assertEquals(listOf("Ada neu","Ben"),all().filterIsInstance<EditText>().map{it.text.toString()})}
    }
    @Test fun eightPlayerSetupOffersAllSeventeenModes(){
        click("NEUES SPIEL");click("8");names((1..8).map{"Testspieler $it"});click("WEITER ZUR SPIELWAHL")
        await("mode selection"){"SCHRITT 3 / 3" in texts()}
        instrumentation.runOnMainSync{
            val labels=texts().map{it.removePrefix("✓  ")}
            de.dartvision.neo.domain.GameMode.entries.forEach{assertTrue("Missing mode: $it",it.label in labels)}
        }
        click("ZURÜCK");await("eight names"){all().filterIsInstance<EditText>().size==8}
        instrumentation.runOnMainSync{assertEquals((1..8).map{"Testspieler $it"},all().filterIsInstance<EditText>().map{it.text.toString()})}
    }
    @Test fun playerCountButtonsHaveVisibleNonOverlappingTouchAreas(){
        click("NEUES SPIEL");await("count screen"){"SCHRITT 1 / 3" in texts()};instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync{
            val bounds=(1..8).map{number->
                val button=all().filterIsInstance<TextView>().single{it.text.toString()==number.toString()}
                val rect=android.graphics.Rect();assertTrue(button.getGlobalVisibleRect(rect))
                assertEquals(button.width,rect.width());assertEquals(button.height,rect.height())
                assertTrue(rect.width()>=NeoStyle.dp(activity!!,48));assertTrue(rect.height()>=NeoStyle.dp(activity!!,48));rect
            }
            bounds.forEachIndexed{i,a->bounds.drop(i+1).forEach{b->assertFalse(android.graphics.Rect.intersects(a,b))}}
        }
    }
    @Test fun alphaSettingsOfferOnlyOfflineVision() {
        click("STIMME & EINSTELLUNGEN")
        await("offline Vision settings") { "Vision · Offline" in texts() }
        instrumentation.runOnMainSync {
            assertFalse(texts().any { it.contains("ARCore", ignoreCase = true) || it == "Automatisch" })
        }
    }

    @Test fun settingsProfileChangeReturnsToSameGame(){
        beginCountUp();click("SPIEL STARTEN");click("⚙");click("Turnier")
        instrumentation.runOnMainSync {
            val profiles = all().filterIsInstance<TextView>().filter { it.text in listOf("Turnier", "Wohnzimmer", "Party") }
            assertEquals(3, profiles.size)
            assertEquals(listOf("Turnier"), profiles.filter { it.isSelected }.map { it.text.toString() })
        }
        click("ZURÜCK")
        assertCountUpState(0,0)
        reopenActivity();click("SPIEL FORTSETZEN");click("⚙")
        instrumentation.runOnMainSync {
            val profiles = all().filterIsInstance<TextView>().filter { it.text in listOf("Turnier", "Wohnzimmer", "Party") }
            assertEquals(listOf("Turnier"), profiles.filter { it.isSelected }.map { it.text.toString() })
        }
    }
    @Test fun preferredSpeechEnginePersistsAndCanReturnToSystemDefault() {
        val engine = InstrumentationRegistry.getArguments().getString("neoTtsEngine")
        assumeTrue("Explicit offline engine required for this emulator test", engine != null)
        val context = instrumentation.targetContext
        val service = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE).setPackage(checkNotNull(engine))
        @Suppress("DEPRECATION")
        val voiceEngine = context.packageManager.queryIntentServices(service, 0).single()
        val label = voiceEngine.loadLabel(context.packageManager).toString()
        fun choose(option: String) {
            click("ENGINE WÄHLEN")
            val automation = instrumentation.uiAutomation
            val end = SystemClock.uptimeMillis() + 10_000
            do {
                val node = automation.rootInActiveWindow?.findAccessibilityNodeInfosByText(option)
                    ?.firstOrNull { it.text?.toString() == option && it.isVisibleToUser }
                if (node != null) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    val down = SystemClock.uptimeMillis()
                    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                            rect.exactCenterX(), rect.exactCenterY(), 0)
                        event.source = InputDevice.SOURCE_TOUCHSCREEN
                        try { assertTrue(automation.injectInputEvent(event, true)) }
                        finally { event.recycle() }
                    }
                    return
                }
                SystemClock.sleep(100)
            } while (SystemClock.uptimeMillis() < end)
            fail("Missing engine choice $option")
        }
        beginCountUp()
        click("SPIEL STARTEN")
        click("⚙")
        choose(label)
        await("selected engine") { "Bevorzugte Engine · $label" in texts() }
        click("ZURÜCK")
        assertCountUpState(0, 0)
        reopenActivity()
        click("SPIEL FORTSETZEN")
        click("⚙")
        await("persisted engine") { "Bevorzugte Engine · $label" in texts() }
        choose("Systemstandard")
        await("system engine") { "Bevorzugte Engine · Systemstandard" in texts() }
        click("ZURÜCK")
        assertCountUpState(0, 0)
    }
    @Test fun virtualCameraProducesQualityStatusWithoutBookingPoints(){
        beginCountUp()
        await("quality status from virtual CameraX frames"){
            texts().any { text -> text.startsWith("Kamera nicht verfügbar") ||
                de.dartvision.neo.domain.GuideInstruction.entries.any { it.message == text } }
        }
        instrumentation.runOnMainSync{assertFalse(texts().toString(),texts().any{it.startsWith("Kamera nicht verfügbar")} )}
        click("SPIEL STARTEN");assertCountUpState(0,0)
    }
    @Test fun returningFromBackgroundRequiresNewCameraGeneration(){
        val a=activity!!
        assumeTrue("Camera permission required",androidx.core.content.ContextCompat.checkSelfPermission(a,android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)
        beginCountUp()
        click("SPIEL STARTEN");assertCountUpState(0,0)
        val field=NeoActivity::class.java.getDeclaredField("camera").apply{isAccessible=true}
        val controller=field.get(a) as CameraController
        await("actual camera frame before background"){controller.lastFrame!=null}
        lateinit var before:de.dartvision.neo.domain.FramePacket
        instrumentation.runOnMainSync{
            before=checkNotNull(controller.lastFrame)
            assertTrue(a.moveTaskToBack(true))
        }
        await("stopped activity and invalidated camera"){
            a.lifecycle.currentState==androidx.lifecycle.Lifecycle.State.CREATED&&controller.lastFrame==null&&controller.lastLiveCalibration==null&&controller.lastBoardObservation==null
        }
        val component="${instrumentation.targetContext.packageName}/de.dartvision.neo.NeoActivity"
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("am start -f 0x30000000 -n $component")
        ).use{it.readBytes()}
        await("same activity with fresh camera generation"){
            a.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)&&
                controller.lastFrame?.let{it.generationId>before.generationId&&it.frameId>before.frameId}==true
        }
        instrumentation.runOnMainSync{
            controller.lastLiveCalibration?.let{assertTrue(it.frame.generationId>before.generationId)}
        }
        assertCountUpState(0,0)
    }
    @Test fun guideHintsAreAbovePreviewAndStatusDoesNotResizeIt(){
        instrumentation.runOnMainSync{
            val panel=NeoScreens.guide(activity!!,{},{},{},{},{})
            val cameraContainer=panel.preview.parent as android.view.ViewGroup
            assertEquals(2,cameraContainer.childCount)
            assertSame(panel.preview,cameraContainer.getChildAt(0))
            assertNotNull(panel.overlay)
            assertSame(panel.overlay,cameraContainer.getChildAt(1))
            fun layout(w:Int,h:Int){
                panel.root.measure(View.MeasureSpec.makeMeasureSpec(NeoStyle.dp(activity!!,w),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(NeoStyle.dp(activity!!,h),View.MeasureSpec.EXACTLY))
                panel.root.layout(0,0,panel.root.measuredWidth,panel.root.measuredHeight)
            }
            fun bounds():List<Int> {
                val image=panel.preview.parent as View
                return listOf(image.left,image.top,image.width,image.height)
            }
            val hint=views(panel.root).filterIsInstance<TextView>().single{it.text.contains("gestrichelte Kreis")}
            val samples=de.dartvision.neo.domain.GuideInstruction.entries.map { it.message }
            for((w,h) in listOf(320 to 568,360 to 640,412 to 915)){
                layout(w,h)
                val before=bounds()
                assertTrue("Preview must remain visible at $w x $h",before[2]>0&&before[3]>0)
                assertTrue((hint.parent as View).bottom<=panel.status.top)
                val hintLayout = checkNotNull(hint.layout)
                assertTrue("Guide text must fit vertically at $w x $h", hintLayout.height <= hint.height)
                assertEquals(hint.text.length, hintLayout.getLineEnd(hintLayout.lineCount - 1))
                assertTrue(panel.status.bottom<=before[1])
                assertTrue(views(panel.root).none{it is android.widget.ScrollView})
                val quality=checkNotNull(panel.guideQuality)
                val signal=de.dartvision.neo.domain.GuideSignal.CONFIRMED
                quality(de.dartvision.neo.domain.GuideQuality(signal,signal,signal,signal))
                layout(w,h)
                assertEquals("Quality must not move preview",before,bounds())
                assertEquals(4,views(panel.root).filterIsInstance<TextView>().count{it.text.endsWith("✓")})
                quality(de.dartvision.neo.domain.GuideQuality.UNKNOWN)
                layout(w,h)
                assertEquals(before,bounds())
                assertEquals(4,views(panel.root).filterIsInstance<TextView>().count{it.text.endsWith("?")})
                for(message in samples){
                    panel.status.text=message
                    layout(w,h)
                    assertEquals("Status must not move preview at $w x $h",before,bounds())
                    assertEquals(message,panel.status.text.toString())
                    val textLayout=checkNotNull(panel.status.layout)
                    assertTrue("Status must fit vertically at $w x $h",textLayout.height<=panel.status.height-panel.status.compoundPaddingTop-panel.status.compoundPaddingBottom)
                    assertEquals("Complete status text must be laid out",message.length,textLayout.getLineEnd(textLayout.lineCount-1))
                }
            }
        }
    }

    @Test fun cameraCropSurvivesStartingAndRealigningTheGame() {
        beginCountUp()
        val owner = activity!!
        val cameraField = NeoActivity::class.java.getDeclaredField("camera").apply { isAccessible = true }
        val controller = cameraField.get(owner) as CameraController
        await("setup camera frame") { controller.lastFrame?.previewProjection != null && controller.lastFrame?.zoomStateRatio != null }
        lateinit var original: de.dartvision.neo.domain.FramePacket
        lateinit var gamePreview: androidx.camera.view.PreviewView
        instrumentation.runOnMainSync {
            original = checkNotNull(controller.lastFrame)
            controller.setZoom(.25f)
            val start = all().filterIsInstance<TextView>().single { it.text.toString() == "SPIEL STARTEN" }
            assertTrue(start.performClick())
            gamePreview = all().filterIsInstance<androidx.camera.view.PreviewView>().single()
            assertEquals("The camera must not show the default crop while restoring", 0f, gamePreview.alpha)
        }
        val wanted = (checkNotNull(original.zoomStateRatio).toFloat() + .25f).toDouble()
        await("game frame with retained camera crop") {
            controller.lastFrame?.let { it.generationId > original.generationId && it.zoomStateRatio == wanted } == true &&
                gamePreview.alpha == 1f
        }
        assertCountUpState(0, 0)
        click("⚙")
        click("KAMERA AUSRICHTEN")
        await("realignment camera crop") { controller.lastFrame?.zoomStateRatio == wanted }
        click("SPIEL FORTSETZEN")
        await("resumed game camera crop") { controller.lastFrame?.zoomStateRatio == wanted }
        assertCountUpState(0, 0)
    }

    @Test fun fourDigitScoresFitWithLongNamesAndLargeFont() {
        instrumentation.runOnMainSync {
            val base = activity!!
            val names = (1..8).map { "Spieler $it mit einem sehr langen Namen" }
            for (fontScale in listOf(1f, 2f)) {
                val configuration = android.content.res.Configuration(base.resources.configuration)
                configuration.fontScale = fontScale
                val context = base.createConfigurationContext(configuration)
                val game = de.dartvision.neo.domain.DartsGame(de.dartvision.neo.domain.GameSettings(
                    mode = de.dartvision.neo.domain.GameMode.X1501, names = names,
                ))
                val panel = NeoScreens.game(context, game, {}, {}, {}, {})
                panel.root.measure(View.MeasureSpec.makeMeasureSpec(NeoStyle.dp(context, 320), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(NeoStyle.dp(context, 568), View.MeasureSpec.EXACTLY))
                panel.root.layout(0, 0, panel.root.measuredWidth, panel.root.measuredHeight)
                val labels = views(panel.root).filterIsInstance<TextView>()
                val scoreLabels = labels.filter { it.text.toString() == "1501" }
                assertEquals(8, scoreLabels.size)
                for (label in scoreLabels) {
                    val layout = checkNotNull(label.layout)
                    assertEquals(1, layout.lineCount)
                    assertEquals(0, layout.getEllipsisCount(0))
                    assertTrue("Score is clipped with font scale $fontScale", layout.height <= label.height)
                    assertTrue("Score exceeds card width", layout.getLineWidth(0) <= label.width)
                    assertTrue("Score extends beyond card", label.bottom <= (label.parent as View).height)
                }
                assertTrue(labels.filter { it.text.toString() in names }.all { it.lineCount == 1 })
                assertFalse(views(panel.root).any { it is android.widget.ScrollView })
                assertTrue(panel.preview.height > 0)
            }
        }
    }

    @Test fun cameraStatusCannotReplaceGameStateOrResizePreview(){
        instrumentation.runOnMainSync{
            val game=de.dartvision.neo.domain.DartsGame(de.dartvision.neo.domain.GameSettings(
                mode=de.dartvision.neo.domain.GameMode.COUNT_UP,names=listOf("Status Test")))
            val panel=NeoScreens.game(activity!!,game,{},{},{},{})
            val cameraContainer=panel.preview.parent as android.view.ViewGroup
            assertEquals(2,cameraContainer.childCount)
            assertSame(panel.preview,cameraContainer.getChildAt(0))
            assertNotNull(panel.overlay)
            assertSame(panel.overlay,cameraContainer.getChildAt(1))
            fun layout(){
                panel.root.measure(View.MeasureSpec.makeMeasureSpec(NeoStyle.dp(activity!!,360),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(NeoStyle.dp(activity!!,640),View.MeasureSpec.EXACTLY))
                panel.root.layout(0,0,panel.root.measuredWidth,panel.root.measuredHeight)
            }
            layout()
            val before=listOf(panel.preview.left,panel.preview.top,panel.preview.width,panel.preview.height)
            panel.zoomIndicator?.invoke(1.25)
            val signal = de.dartvision.neo.domain.GuideSignal.CONFIRMED
            panel.guideQuality?.invoke(de.dartvision.neo.domain.GuideQuality(signal, signal, signal, signal))
            panel.status.text="Erlaube die Kamera in den App-Einstellungen."
            layout()
            val indicators = views(panel.root).filterIsInstance<TextView>().map { it.text.toString() }
            assertTrue(indicators.containsAll(listOf("Scheibe ✓", "Winkel ✓", "Licht ✓", "Ruhe ✓", "Zoom 1,25×")))
            assertTrue("Camera failure must preserve round/dart state",views(panel.root).filterIsInstance<TextView>()
                .any{it.text.toString().startsWith("Count-Up · 8 Runden · Runde 1 · Dart 0/3")})
            assertEquals("Camera status must not move the preview",before,
                listOf(panel.preview.left,panel.preview.top,panel.preview.width,panel.preview.height))
            game.throwDart(de.dartvision.neo.domain.Hit.single(20));panel.refresh!!.invoke(game)
            assertEquals("Game refresh must preserve camera status",
                "Erlaube die Kamera in den App-Einstellungen.",panel.status.text.toString())
        }
    }
    @Test fun manualDartAndUndoSurviveActivityReopen(){
        beginCountUp();click("SPIEL STARTEN");click("TREFFER EINTRAGEN");instrumentation.waitForIdleSync()
        val automation=instrumentation.uiAutomation
        val deadline=android.os.SystemClock.uptimeMillis()+10000
        var twenty:android.view.accessibility.AccessibilityNodeInfo?=null
        do {
            twenty=automation.rootInActiveWindow?.findAccessibilityNodeInfosByText("20")
                ?.firstOrNull{it.text?.toString()=="20" && it.isClickable && it.isVisibleToUser}
            if(twenty==null)android.os.SystemClock.sleep(100)
        } while(twenty==null && android.os.SystemClock.uptimeMillis()<deadline)
        assertNotNull("Single 20 must be visible and accessible",twenty)
        val root=automation.rootInActiveWindow!!
        (1..20).forEach{number->
            val node=root.findAccessibilityNodeInfosByText(number.toString()).firstOrNull{it.text?.toString()==number.toString()&&it.isClickable}
            assertNotNull("Correction $number",node);assertTrue("Visible $number",node!!.isVisibleToUser)
            val rect=android.graphics.Rect();node.getBoundsInScreen(rect)
            assertTrue(rect.width()>=NeoStyle.dp(activity!!,48));assertTrue(rect.height()>=NeoStyle.dp(activity!!,48))
        }
        assertTrue(twenty!!.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
        assertCountUpState(1,20);reopenActivity();click("SPIEL FORTSETZEN");assertCountUpState(1,20)
        click("UNDO");assertCountUpState(0,0);reopenActivity();click("SPIEL FORTSETZEN");assertCountUpState(0,0)
    }
}
