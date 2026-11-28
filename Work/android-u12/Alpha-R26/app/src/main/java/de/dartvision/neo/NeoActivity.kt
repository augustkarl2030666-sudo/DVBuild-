package de.dartvision.neo

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.camera.view.PreviewView
import androidx.lifecycle.Lifecycle
import de.dartvision.neo.domain.*
import java.io.File
import java.util.concurrent.Executors

/** Navigation controller. No automatic scoring without an independently validated tip. */
class NeoActivity:ComponentActivity() {
    private val repository by lazy{NeoRepository.get(this)}
    private lateinit var speech:SpeechController
    private var pendingSpeech: SpeechController? = null
    private var preferredSpeechEngine: String? = null
    private lateinit var camera:CameraController
    private var draft=SetupDraft()
    private var setupPersistenceReady=false
    private var setupBusy=false
    private var setupRevision=0
    private var viewGeneration=0
    private var currentRoot:View?=null
    private var setupStatus:TextView?=null
    private var setupMessage="Eingaben gespeichert"
    private var setupMessageFailed=false
    private var game:DartsGame?=null
    private var sessionId:String?=null
    private var sessionRevision = 0L
    private var gameWritePending = false
    private var gameWriteUnconfirmed = false
    private var currentPage="home"
    private var navigateBack:()->Unit = { finish() }
    private var settingsForGame = false
    private var guideReturnsToGame = false
    private var wideLayout = false
    private var activePanel:NeoScreens.CameraPanel?=null
    private var lastError:String?=null
    private var pendingInitialAnnouncement=false
    private val captureWorker=Executors.newSingleThreadExecutor{Thread(it,"neo-diagnostic-io")}
    private var captureBusy=false
    // Activity-visible lifetime, independent of CameraX's automatic use-case lifecycle.
    private var cameraStarted=false
    private var cameraRequestedPanel:NeoScreens.CameraPanel?=null
    private var cameraPermissionAskedPanel:NeoScreens.CameraPanel?=null
    private var cameraPermissionPending=false
    private val requestCamera=registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraPermissionPending=false
        activePanel?.let{panel->
            cameraPermissionAskedPanel=panel
            if(granted)startCameraForPanel(panel)
            else panel.status.text="Erlaube die Kamera in den App-Einstellungen."
        }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        wideLayout = NeoScreens.wideLayout(this)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.statusBarColor=android.graphics.Color.TRANSPARENT
        window.navigationBarColor=NeoStyle.BLACK
        val preferences = getPreferences(MODE_PRIVATE)
        preferredSpeechEngine = preferences.getString("speech_engine", null)
        speech = SpeechController(this, preferredSpeechEngine, null)
        camera=CameraController(this)
        onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true){
            override fun handleOnBackPressed(){if(!setupBusy)navigateBack()}
        })
        speech.profile=SpeechProfile.fromStoredLabel(preferences.getString("voice_mode",null))
        speech.prepareVoice(preferences.getString(speechVoiceKey(preferredSpeechEngine),null))
        open(NeoStyle.col(this).apply{addView(NeoStyle.label(this@NeoActivity,"Spielstand wird geladen …"))},"loading"){finish()}
        repository.load{result->
            if(isFinishing||isDestroyed)return@load
            result.onSuccess{loaded->
                gameWriteUnconfirmed=loaded.gameWritesBlocked
                loaded.game.onSuccess{saved->saved?.let{sessionId=it.id;game=it.game;sessionRevision=it.revision}}
                    .onFailure{lastError="Die gespeicherte Partie konnte nicht gelesen werden. Sie wurde nicht geändert."}
                loaded.draft.onSuccess{draft=it;setupPersistenceReady=true}
                    .onFailure{lastError=listOfNotNull(lastError,"Der Setup-Entwurf konnte nicht gelesen werden. Er wurde nicht überschrieben.").joinToString("\n\n")}
                val recoveryMessage = when {
                    loaded.gameWritesBlocked -> "Ein vorheriger Spielvorgang ist ungeklärt. Weitere Spielaktionen sind gesperrt."
                    loaded.interruptedActionAbsent -> "Die beim Abbruch ausstehende Spielaktion wurde nicht gespeichert."
                    else -> null
                }
                if (recoveryMessage != null) lastError=listOfNotNull(lastError,recoveryMessage).joinToString("\n\n")
                if(setupPersistenceReady&&draft.inProgress)when(draft.step){
                    SetupStep.COUNT->renderCount()
                    SetupStep.NAMES->renderNames()
                    SetupStep.MODES->renderModes()
                } else showHome()
            }.onFailure{lastError="Gespeicherte Daten konnten nicht geladen werden. Sie wurden nicht geändert.";showHome()}
        }
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val wide = NeoScreens.wideLayout(this)
        if (wide == wideLayout) return
        wideLayout = wide
        when (currentPage) {
            "guide" -> showGuide(guideReturnsToGame)
            "game" -> showGame()
            "modes" -> if (!setupBusy) renderModes()
        }
    }

    private fun open(view:View,page:String,back:()->Unit = ::showHome){
        val preserveZoom = when (currentPage) {
            "guide" -> page == "guide" || page == "game"
            "game", "settings" -> page in setOf("guide", "game", "settings")
            else -> false
        }
        camera.stop(preserveZoom = preserveZoom);camera.statusCallback=null;camera.boardCallback=null;camera.guideQualityCallback=null
        camera.zoomCallback = null
        activePanel=null
        cameraRequestedPanel=null;cameraPermissionAskedPanel=null
        currentPage=page
        currentRoot=view;viewGeneration++;setupStatus=null
        navigateBack=back
        if(page=="game")window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pl=view.paddingLeft;val pt=view.paddingTop;val pr=view.paddingRight;val pb=view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view){v,insets->
            val system=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(pl+system.left,pt+system.top,pr+system.right,pb+system.bottom)
            insets
        }
        setContentView(view)
        ViewCompat.requestApplyInsets(view)
        lastError?.let { message ->
            lastError = null
            android.app.AlertDialog.Builder(this).setTitle("Speicherprüfung").setMessage(message)
                .setPositiveButton("Verstanden", null).show()
        }
    }
    private fun showHome(){
        val view=NeoScreens.home(this,game!=null,::showCount,{
            if(game!=null)showGame() else toast("Kein Spiel gespeichert")
        },::showSettings)
        open(view,"home"){finish()}
    }
    private fun setControlsEnabled(enabled:Boolean){
        fun visit(view:View){
            if(view is Button||view is EditText)view.isEnabled=enabled
            if(view is ViewGroup)(0 until view.childCount).forEach{visit(view.getChildAt(it))}
        }
        currentRoot?.let(::visit)
    }
    private fun setupMessage(value:String,failed:Boolean=false){
        setupMessage=value;setupMessageFailed=failed
        setupStatus?.apply{text=value;setTextColor(if(failed)NeoStyle.YELLOW else NeoStyle.MUTED)}
    }
    private fun attachSetupStatus(status:TextView){setupStatus=status;setupMessage(setupMessage,setupMessageFailed)}
    private fun saveAndNavigate(next:SetupDraft,render:()->Unit,onFailure:(()->Unit)?=null){
        if(setupBusy)return
        if(!setupPersistenceReady){toast("Setup-Speicher nicht verfügbar. Eine gespeicherte Partie bleibt unverändert.");return}
        val previous=draft;draft=next;setupBusy=true;setupRevision++
        setControlsEnabled(false);setupMessage("Speichert Eingaben …")
        repository.saveDraft(next){result->
            if(isFinishing||isDestroyed)return@saveDraft
            setupBusy=false;setControlsEnabled(true)
            result.onSuccess{setupMessage("Eingaben gespeichert");render()}
                .onFailure{
                    draft=previous;setupMessage("Eingaben konnten nicht gespeichert werden. Bitte erneut versuchen.",true)
                    if(setupStatus==null)toast(setupMessage)
                    onFailure?.invoke()
                }
        }
    }
    private fun showCount(){saveAndNavigate(draft.at(SetupStep.COUNT),::renderCount)}
    private fun showNames(){saveAndNavigate(draft.at(SetupStep.NAMES),::renderNames)}
    private fun showModes(){saveAndNavigate(draft.at(SetupStep.MODES),::renderModes)}
    private fun cancelSetup(){saveAndNavigate(draft.completed(),::showHome,::showHome)}
    private fun renderCount(){
        val panel=NeoScreens.count(this,draft.playerCount,{n->
            saveAndNavigate(draft.withPlayerCount(n).at(SetupStep.NAMES),::renderNames)
        },::cancelSetup)
        open(panel.root,"count",::cancelSetup);attachSetupStatus(panel.status)
    }
    private fun renderNames(){
        val generation=viewGeneration+1
        val panel=NeoScreens.names(this,draft.playerCount,draft.rawNames,{names->
            saveAndNavigate(draft.withVisibleNames(names).at(SetupStep.MODES),::renderModes)
        },{names->saveAndNavigate(draft.withVisibleNames(names).at(SetupStep.COUNT),::renderCount)},{i,value->
            if(isFinishing||isDestroyed||setupBusy||!setupPersistenceReady||currentPage!="names"||viewGeneration!=generation)false
            else {
                val changed=draft.withName(i,value)
                if(changed!=draft){
                    draft=changed
                    val revision=++setupRevision
                    setupMessage("Speichert Eingaben …")
                    repository.saveDraft(changed){result->
                        if(!isFinishing&&!isDestroyed&&revision==setupRevision){
                            if(result.isSuccess)setupMessage("Eingaben gespeichert")
                            else setupMessage("Eingaben konnten nicht gespeichert werden. Bitte erneut versuchen.",true)
                        }
                    }
                }
                true
            }
        })
        open(panel.root,"names",panel.back);attachSetupStatus(panel.status)
    }
    private fun renderModes(){
        val panel=NeoScreens.modes(this,draft.mode,::beginNewSession,::showNames)
        open(panel.root,"modes",::showNames);attachSetupStatus(panel.status)
    }
    private fun beginNewSession(mode:GameMode){
        if(setupBusy||!setupPersistenceReady)return
        draft=draft.copy(mode=mode).at(SetupStep.MODES)
        setupBusy=true;setupRevision++;setControlsEnabled(false);setupMessage("Partie wird gespeichert …")
        repository.createSession(draft){result->
            if(isFinishing||isDestroyed)return@createSession
            setupBusy=false;setControlsEnabled(true)
            result.onSuccess{created->
                sessionId=created.id;game=created.game;draft=created.draft
                sessionRevision=created.revision
                gameWriteUnconfirmed=false
                setupMessage("Eingaben gespeichert");pendingInitialAnnouncement=true;showGuide()
            }.onFailure{
                setupMessage("Partie konnte nicht gespeichert werden. Bitte erneut versuchen.",true);renderModes()
            }
        }
    }
    private fun ensureCamera(panel:NeoScreens.CameraPanel){
        activePanel=panel
        camera.automaticFramingEnabled = currentPage == "guide"
        camera.statusCallback={status->if(currentPage in setOf("guide","game")&&activePanel===panel)panel.status.text=status}
        camera.boardCallback={observation->if(activePanel===panel)panel.overlay?.showObservation(observation, camera.lastLiveCalibration)}
        camera.zoomCallback = { ratio -> if (activePanel === panel) panel.zoomIndicator?.invoke(ratio) }
        camera.guideQualityCallback=if(panel.guideQuality==null)null else { quality -> if(activePanel===panel)panel.guideQuality?.invoke(quality) }
        startCameraForPanel(panel)
    }
    private fun startCameraForPanel(panel:NeoScreens.CameraPanel){
        if(!cameraStarted||isFinishing||isDestroyed||activePanel!==panel||currentPage !in setOf("guide","game"))return
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED){
            if(cameraRequestedPanel===panel)return
            cameraPermissionAskedPanel=panel
            cameraRequestedPanel=panel
            camera.bind(this,panel.preview)
        } else {
            panel.status.text="Erlaube die Kamera in den App-Einstellungen."
            if(!cameraPermissionPending&&cameraPermissionAskedPanel!==panel){
                cameraPermissionAskedPanel=panel
                cameraPermissionPending=true
                requestCamera.launch(Manifest.permission.CAMERA)
            }
        }
    }
    private fun showGuide(returningToGame: Boolean = false){
        guideReturnsToGame = returningToGame
        val back = if (returningToGame) ::showGame else ::showModes
        val panel=NeoScreens.guide(this,{camera.setZoom(it)}, {camera.toggleTorch()}, ::showGame, back,
            ::confirmDiagnosticCapture, returningToGame)
        open(panel.root,"guide",back)
        ensureCamera(panel)
    }
    private fun confirmDiagnosticCapture(){
        if(captureBusy)return
        val panel=activePanel?:return
        android.app.AlertDialog.Builder(this).setTitle("Kamerabild aufnehmen?")
            .setMessage("Zeig nur die Scheibe ohne Personen. Das Bild bleibt auf diesem Handy und ändert keine Punkte.")
            .setNeutralButton("Bildfolge"){_,_->confirmDiagnosticSequence(panel)}
            .setNegativeButton("Abbrechen",null)
            .setPositiveButton("Lokal aufnehmen"){_,_->startDiagnosticCapture(panel,sequence=false)}
            .show()
    }

    private fun confirmDiagnosticSequence(panel: NeoScreens.CameraPanel) {
        if (!canCapture(panel) || captureBusy) return
        android.app.AlertDialog.Builder(this).setTitle("Bildfolge für lokale Diagnose sichern?")
            .setMessage("Sichert 12 Einzelbilder mit Kamera-Zeitstempeln. Bitte nur die Scheibe ohne Personen aufnehmen. Die Bilder bleiben ohne Ton auf diesem Gerät und werden keiner Partie zugeordnet.")
            .setNegativeButton("Abbrechen", null)
            .setPositiveButton("Bildfolge aufnehmen") { _, _ -> startDiagnosticCapture(panel, sequence = true) }
            .show()
    }

    private fun canCapture(panel: NeoScreens.CameraPanel): Boolean =
        cameraStarted && !isDestroyed && !isFinishing && currentPage in setOf("guide", "game") && activePanel === panel &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun startDiagnosticCapture(panel: NeoScreens.CameraPanel, sequence: Boolean) {
        if (!canCapture(panel) || captureBusy) return
        captureBusy = true
        panel.captureButton?.apply { isEnabled = false; text = "SICHERT …" }
        val label = if (sequence) "Diagnose-Bildfolge" else "Diagnosebild"
        fun finish(message: String, saved: Boolean = false) {
            captureBusy = false
            if (activePanel === panel) panel.captureButton?.apply {
                isEnabled = true
                text = if (saved) "GESICHERT" else "AUFNAHME"
            }
            if (canCapture(panel)) toast(message)
        }
        fun persist(result: Result<List<DiagnosticImage>>) {
            val images = result.getOrNull()
            if (!canCapture(panel) || images == null) {
                images?.forEach { it.bitmap.recycle() }
                finish("$label konnte nicht erfasst werden. Bitte Kamera und Aufstellung prüfen.")
                return
            }
            captureWorker.execute {
                val saved = runCatching {
                    val diagnostics = DiagnosticCaptureStore(File(filesDir, "diagnostics"))
                    val source = CaptureSource.current()
                    if (sequence) diagnostics.saveSequence(images, source, consentGranted = true)
                    else images.single().let { diagnostics.save(it.bitmap, it.frame, source, consentGranted = true) }
                }
                images.forEach { it.bitmap.recycle() }
                ContextCompat.getMainExecutor(applicationContext).execute {
                    finish(if (saved.isSuccess) "$label lokal gespeichert"
                        else "$label konnte nicht gespeichert werden. Bitte freien Speicher prüfen.", saved.isSuccess)
                }
            }
        }
        if (sequence) camera.captureDiagnosticSequence(::persist)
        else camera.captureOnce { result -> persist(result.map { listOf(it) }) }
    }
    private fun showGame(){
        val g=game?:return showHome()
        val panel=NeoScreens.game(this,g,::manualHitDialog,::undo,::next,::showSettings,
            align={ showGuide(returningToGame = true) }, capture=::confirmDiagnosticCapture)
        open(panel.root,"game")
        ensureCamera(panel)
        if(pendingInitialAnnouncement){
            pendingInitialAnnouncement=false
            speech.turn(g.current.name)
        }
    }
    private fun manualHitDialog(){
        if (!gameWriteAvailable()) return
        val g=game?:return
        if(g.finished){toast("Spiel beendet");return}
        if(g.waiting){toast("Bitte zuerst WEITER drücken");return}
        val sheet=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;setPadding(NeoStyle.dp(this@NeoActivity,12),NeoStyle.dp(this@NeoActivity,10),NeoStyle.dp(this@NeoActivity,12),NeoStyle.dp(this@NeoActivity,10))
            setBackgroundColor(NeoStyle.BLACK)
        }
        sheet.addView(NeoStyle.label(this,"RING WÄHLEN",17f,NeoStyle.WHITE,true))
        var ring=Ring.SINGLE
        val ringRow=NeoStyle.row(this)
        listOf(Ring.SINGLE,Ring.DOUBLE,Ring.TRIPLE).forEach {r->
            val b=NeoStyle.button(this,r.name,if(r==ring)NeoStyle.GREEN else NeoStyle.PANEL) {
                ring=r
                (0 until ringRow.childCount).forEach{i->
                    ringRow.getChildAt(i).background=NeoStyle.background(if(i==listOf(Ring.SINGLE,Ring.DOUBLE,Ring.TRIPLE).indexOf(r))NeoStyle.GREEN else NeoStyle.PANEL)
                }
            }
            ringRow.addView(b,LinearLayout.LayoutParams(0,NeoStyle.dp(this,50),1f))
        }
        sheet.addView(ringRow)
        sheet.addView(NeoStyle.space(this,8))
        val dialog=android.app.AlertDialog.Builder(this).setView(sheet).create()
        (1..20).chunked(5).forEach{numbers->
            val numberRow=NeoStyle.row(this)
            numbers.forEach{n->
                val b=NeoStyle.button(this,n.toString(),NeoStyle.PANEL){dialog.dismiss();commitHit(Hit(n,ring))}
                numberRow.addView(b,LinearLayout.LayoutParams(0,NeoStyle.dp(this,50),1f).apply{setMargins(2,2,2,2)})
            }
            sheet.addView(numberRow,LinearLayout.LayoutParams(-1,NeoStyle.dp(this,54)))
        }
        val last=NeoStyle.row(this)
        listOf("BULL 25" to Hit.BULL,"BULL 50" to Hit.BULLSEYE,"MISS" to Hit.MISS).forEach{(text,hit)->
            last.addView(NeoStyle.button(this,text,NeoStyle.PANEL){dialog.dismiss();commitHit(hit)},LinearLayout.LayoutParams(0,NeoStyle.dp(this,53),1f))
        }
        sheet.addView(last)
        dialog.show()
    }
    private fun commitHit(hit:Hit){
        saveGameAction(NeoRepository.GameAction.Throw(hit)) { saved ->
            val g = saved.game
            speech.throwResult(hit, saved.previousThrows)
            if(g.finished) speech.say(g.message,true)
            else if(g.waiting) speech.say("Aufnahme abgeschlossen. Bitte Pfeile ziehen.")
        }
    }
    private fun undo(){
        val g=game?:return
        if(!g.canUndo){toast("Keine Aktion zum Rückgängigmachen");return}
        saveGameAction(NeoRepository.GameAction.Undo) {}
    }
    private fun next(){
        val g=game?:return
        if(g.finished){toast(g.message);return}
        if(!g.waiting){toast("Die Aufnahme hat noch keine drei Würfe oder einen Bust");return}
        saveGameAction(NeoRepository.GameAction.NextPlayer) { saved ->
            val g = saved.game
            if(g.finished) speech.say(g.message,true)
            else speech.turn(g.current.name)
        }
    }
    private fun gameWriteAvailable(): Boolean {
        if (gameWritePending) return false
        if (!gameWriteUnconfirmed) return true
        toast("Bitte DartVision NEO neu öffnen, um den gespeicherten Stand zu laden.")
        return false
    }
    private fun saveGameAction(action: NeoRepository.GameAction, afterCommit: (NeoRepository.SavedAction) -> Unit) {
        val id = sessionId ?: return
        if (!gameWriteAvailable()) return
        gameWritePending = true
        repository.saveAction(id, sessionRevision, action) { result ->
            gameWritePending = false
            if (isDestroyed || isFinishing || sessionId != id) return@saveAction
            val saved = result.getOrNull()
            if (saved == null) {
                gameWriteUnconfirmed = true
                toast("Speicherung konnte nicht bestätigt werden. Bitte DartVision NEO neu öffnen.")
                return@saveAction
            }
            game = saved.game
            sessionRevision = saved.revision
            if (currentPage == "game") {
                try { activePanel?.refresh?.invoke(saved.game) }
                catch (_: Exception) { toast("Spielstand gespeichert. Die Anzeige konnte nicht aktualisiert werden.") }
            }
            if (!saved.recovered) afterCommit(saved)
        }
    }
    private fun showSettings(){
        if (currentPage != "settings") settingsForGame = currentPage == "game"
        val back:()->Unit = if(currentPage=="settings")navigateBack else if(currentPage=="game")::showGame else ::showHome
        val root=NeoStyle.col(this).apply{setPadding(NeoStyle.dp(this@NeoActivity,16),NeoStyle.dp(this@NeoActivity,22),NeoStyle.dp(this@NeoActivity,16),NeoStyle.dp(this@NeoActivity,16))}
        root.addView(NeoStyle.label(this,"KAMERA & STIMME",22f,NeoStyle.RED,true))
        root.addView(NeoStyle.space(this,18))
        root.addView(NeoStyle.label(this,"Kameramodus",18f,NeoStyle.WHITE,true))
        root.addView(NeoStyle.label(this,"Vision · Offline",14f,NeoStyle.GREEN))
        if (settingsForGame) {
            root.addView(NeoStyle.button(this,"KAMERA AUSRICHTEN",NeoStyle.PANEL) { showGuide(returningToGame = true) })
        }
        root.addView(NeoStyle.space(this,16))
        root.addView(NeoStyle.label(this,"Ansageprofil",16f,NeoStyle.WHITE,true))
        val profileRow=NeoStyle.row(this)
        SpeechProfile.entries.forEach { profile ->
            val selected = speech.profile == profile
            val button = NeoStyle.button(this, profile.label, if (selected) NeoStyle.GREEN else NeoStyle.PANEL) {
                speech.profile = profile
                getPreferences(MODE_PRIVATE).edit().putString("voice_mode", profile.label).apply()
                showSettings()
            }
            button.isSelected = selected
            profileRow.addView(button, LinearLayout.LayoutParams(0, NeoStyle.dp(this,54), 1f))
        }
        root.addView(profileRow)
        root.addView(NeoStyle.label(this,speech.profile.description,14f,NeoStyle.MUTED))
        root.addView(NeoStyle.space(this,12))
        val engineLabel = preferredSpeechEngine?.let { name ->
            speech.engines().firstOrNull { it.name == name }?.label ?: name
        } ?: "Systemstandard"
        root.addView(NeoStyle.label(this,"Bevorzugte Engine · $engineLabel",14f,NeoStyle.MUTED))
        root.addView(NeoStyle.button(this,"ENGINE WÄHLEN",NeoStyle.PANEL){chooseSpeechEngine()})
        root.addView(NeoStyle.space(this,10))
        root.addView(NeoStyle.button(this,"STIMME WÄHLEN",NeoStyle.PANEL){chooseVoice()})
        root.addView(NeoStyle.space(this,10))
        root.addView(NeoStyle.button(this,"STIMME ANHÖREN",NeoStyle.PANEL){speech.preview()})
        root.addView(NeoStyle.space(this,14))
        root.addView(NeoStyle.button(this,"ZURÜCK",NeoStyle.RED,back))
        open(NeoStyle.scroll(this,root),"settings",back)
    }

    private fun speechVoiceKey(engine: String?): String = engine?.let { "voice_name.$it" } ?: "voice_name"

    private fun chooseSpeechEngine() {
        val engines = speech.engines().sortedBy { it.label }
        val names = listOf(null) + engines.map { it.name }
        val labels = listOf("Systemstandard") + engines.map { it.label ?: it.name }
        android.app.AlertDialog.Builder(this)
            .setTitle("Bevorzugte Sprachausgabe wählen")
            .setSingleChoiceItems(labels.toTypedArray(), names.indexOf(preferredSpeechEngine)) { dialog, index ->
                dialog.dismiss()
                selectSpeechEngine(names[index])
            }
            .setNegativeButton("Abbrechen",null)
            .show()
    }

    private fun selectSpeechEngine(engine: String?) {
        pendingSpeech?.close()
        pendingSpeech = null
        if (engine == preferredSpeechEngine) return
        val preferences = getPreferences(MODE_PRIVATE)
        val candidate = SpeechController(this, engine, null) { swap, available ->
            if (pendingSpeech === swap) {
                pendingSpeech = null
                if (available || engine == null) {
                    swap.profile = speech.profile
                    speech.close()
                    speech = swap
                    preferredSpeechEngine = engine
                    preferences.edit().putString("speech_engine", engine).apply()
                    if (currentPage == "settings") {
                        showSettings()
                        if (available) speech.preview()
                        else toast("Systemstandard ohne deutsche Offline-Stimme")
                    }
                } else {
                    swap.close()
                    if (currentPage == "settings") toast("Keine deutsche Offline-Stimme verfügbar")
                }
            }
        }
        pendingSpeech = candidate
        candidate.prepareVoice(preferences.getString(speechVoiceKey(engine),null))
    }

    private fun chooseVoice(){
        val voices=speech.voices()
        if(voices.isEmpty()){toast("Keine installierte deutsche Offline-Stimme gefunden oder TTS noch nicht bereit");return}
        val items=voices.map{it.name}.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Deutsche Offline-Stimme wählen")
            .setItems(items){_,i->
                if(speech.setVoice(items[i])){
                    getPreferences(MODE_PRIVATE).edit().putString(speechVoiceKey(preferredSpeechEngine),items[i]).apply()
                    speech.preview()
                } else toast("Stimme konnte nicht aktiviert werden")
            }.setNegativeButton("Abbrechen",null).show()
    }
    private fun toast(value:String)=Toast.makeText(this,value,Toast.LENGTH_LONG).show()
    override fun onStart() {
        super.onStart()
        cameraStarted=true
        activePanel?.let{startCameraForPanel(it)}
    }
    override fun onStop() {
        // Close our generation before callbacks can outlive the visible Activity.
        cameraStarted=false
        cameraRequestedPanel=null
        activePanel?.let{panel->
            camera.stop(preserveZoom = true)
            panel.status.text="Kamera pausiert. Sie startet wieder, wenn du zurückkommst."
        }
        super.onStop()
    }
    override fun onDestroy(){camera.close();pendingSpeech?.close();speech.close();captureWorker.shutdown();super.onDestroy()}
}
