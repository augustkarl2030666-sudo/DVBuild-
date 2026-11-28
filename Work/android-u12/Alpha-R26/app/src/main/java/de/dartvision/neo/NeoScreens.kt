package de.dartvision.neo

import android.content.Context
import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.widget.*
import androidx.camera.view.PreviewView
import de.dartvision.neo.domain.*

/** Each screen owns only UI. Session and camera remain in the activity controller. */
object NeoScreens {
    internal fun wideLayout(c: Context): Boolean = c.resources.configuration.let {
        it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.screenWidthDp >= 540
    }

    private fun header(c:Context,title:String,sub:String):LinearLayout=NeoStyle.col(c).apply {
        setPadding(NeoStyle.dp(c,15),NeoStyle.dp(c,14),NeoStyle.dp(c,15),NeoStyle.dp(c,12))
        addView(NeoStyle.label(c,"DARTVISION   NEO",22f,NeoStyle.RED,true))
        addView(NeoStyle.label(c,title,21f,NeoStyle.WHITE,true))
        addView(NeoStyle.label(c,sub,13f,NeoStyle.MUTED))
    }
    fun home(c:Context,hasSaved:Boolean,start:()->Unit,restore:()->Unit,settings:()->Unit):View {
        val all=NeoStyle.col(c).apply {setPadding(NeoStyle.dp(c,16),NeoStyle.dp(c,26),NeoStyle.dp(c,16),NeoStyle.dp(c,12))}
        all.addView(header(c,"DEIN DIGITALER DARTAUTOMAT","Kamerabasierte Einrichtung"))
        all.addView(NeoStyle.space(c,20))
        all.addView(NeoStyle.button(c,"NEUES SPIEL",NeoStyle.RED,start),LinearLayout.LayoutParams(-1,NeoStyle.dp(c,66)))
        all.addView(NeoStyle.space(c,12))
        if(hasSaved) {
            all.addView(NeoStyle.button(c,"SPIEL FORTSETZEN",NeoStyle.PANEL,restore),LinearLayout.LayoutParams(-1,NeoStyle.dp(c,60)))
            all.addView(NeoStyle.space(c,12))
        }
        all.addView(NeoStyle.button(c,"STIMME & EINSTELLUNGEN",NeoStyle.PANEL,settings),LinearLayout.LayoutParams(-1,NeoStyle.dp(c,58)))
        all.addView(NeoStyle.space(c,22))
        all.addView(NeoStyle.label(c,"Ein Smartphone kann vollständig verdeckte Dartspitzen nicht erkennen. Automatische Wertung bleibt bis zur realen Validierung deaktiviert.",14f,NeoStyle.YELLOW))
        return all
    }
    data class SetupPanel(val root:View,val status:TextView)
    fun count(c:Context,chosen:Int,next:(Int)->Unit,back:()->Unit):SetupPanel {
        val root=NeoStyle.col(c).apply{setPadding(NeoStyle.dp(c,16),NeoStyle.dp(c,18),NeoStyle.dp(c,16),NeoStyle.dp(c,16))}
        root.addView(header(c,"SCHRITT 1 / 3","Wie viele Spieler machen mit?"))
        val status=NeoStyle.label(c,"",13f,NeoStyle.MUTED).also{root.addView(it)}
        var numberRow:LinearLayout?=null
        (1..8).forEach { count ->
            if((count-1)%4==0)numberRow=NeoStyle.row(c).also{root.addView(it)}
            val b=NeoStyle.button(c,count.toString(),if(chosen==count)NeoStyle.GREEN else NeoStyle.PANEL){next(count)}
            val layout=LinearLayout.LayoutParams(0,NeoStyle.dp(c,70),1f).apply{setMargins(NeoStyle.dp(c,4),NeoStyle.dp(c,4),NeoStyle.dp(c,4),NeoStyle.dp(c,4))}
            numberRow!!.addView(b,layout)
        }
        root.addView(NeoStyle.space(c,20))
        root.addView(NeoStyle.button(c,"ZURÜCK",NeoStyle.PANEL,back))
        return SetupPanel(root,status)
    }
    data class NamesPanel(val root:View,val status:TextView,val back:()->Unit)
    fun names(c:Context,count:Int,previous:List<String>,next:(List<String>)->Unit,back:(List<String>)->Unit,
              changed:(Int,String)->Boolean):NamesPanel {
        val root=NeoStyle.col(c).apply{setPadding(NeoStyle.dp(c,16),NeoStyle.dp(c,12),NeoStyle.dp(c,16),NeoStyle.dp(c,12))}
        root.addView(header(c,"SCHRITT 2 / 3","Spielernamen eintragen – keine Personenerkennung"))
        val status=NeoStyle.label(c,"",13f,NeoStyle.MUTED).also{root.addView(it)}
        val inputs=(0 until count).map{ i ->
            val label=NeoStyle.label(c,"Spieler ${i+1}",14f,NeoStyle.MUTED)
            root.addView(label)
            NeoStyle.edit(c,"Name").also{ edit->
                edit.id=View.generateViewId();label.labelFor=edit.id
                edit.contentDescription="Name für Spieler ${i+1}"
                edit.setText(previous.getOrNull(i)?:"Spieler ${i+1}")
                var accepted=edit.text.toString();var reverting=false
                edit.addTextChangedListener(object:TextWatcher{
                    override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                    override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
                    override fun afterTextChanged(s:Editable?){
                        if(reverting)return
                        val value=s.toString()
                        if(changed(i,value))accepted=value else {
                            reverting=true;edit.setText(accepted);edit.setSelection(accepted.length);reverting=false
                        }
                    }
                })
                root.addView(edit,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,52)))
                root.addView(NeoStyle.space(c,7))
            }
        }
        fun values()=inputs.map{it.text.toString()}
        val goBack:()->Unit = {back(values())}
        root.addView(NeoStyle.button(c,"WEITER ZUR SPIELWAHL"){
            next(values())
        },LinearLayout.LayoutParams(-1,NeoStyle.dp(c,58)))
        root.addView(NeoStyle.space(c,8))
        root.addView(NeoStyle.button(c,"ZURÜCK",NeoStyle.PANEL,goBack))
        return NamesPanel(NeoStyle.scroll(c,root),status,goBack)
    }
    fun modes(c:Context,selection:GameMode,choose:(GameMode)->Unit,back:()->Unit):SetupPanel {
        val root=NeoStyle.col(c).apply{setPadding(NeoStyle.dp(c,16),NeoStyle.dp(c,12),NeoStyle.dp(c,16),NeoStyle.dp(c,12))}
        root.addView(header(c,"SCHRITT 3 / 3","Spielart auswählen – danach die Kamera aufstellen"))
        val status=NeoStyle.label(c,"",13f,NeoStyle.MUTED).also{root.addView(it)}
        val columns = if (wideLayout(c)) {
            if (c.resources.configuration.screenWidthDp >= 700) 3 else 2
        } else 1
        GameMode.values().toList().chunked(columns).forEach { modes ->
            val row = NeoStyle.row(c)
            modes.forEach { mode ->
                val button = NeoStyle.button(c, (if (mode == selection) "✓  " else "") + mode.label,
                    if (mode == selection) NeoStyle.GREEN else NeoStyle.PANEL) { choose(mode) }.apply {
                    setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP)
                }
                row.addView(button, LinearLayout.LayoutParams(0, NeoStyle.dp(c, 53), 1f).apply {
                    marginEnd = NeoStyle.dp(c, 4)
                })
            }
            repeat(columns - modes.size) { row.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f)) }
            root.addView(row)
            root.addView(NeoStyle.space(c,7))
        }
        root.addView(NeoStyle.button(c,"ZURÜCK",NeoStyle.PANEL,back))
        return SetupPanel(NeoStyle.scroll(c,root),status)
    }
    data class CameraPanel(
        val root: View, val preview: PreviewView, val status: TextView, val captureButton: Button? = null,
        val overlay: GuideOverlay? = null, val guideQuality: ((GuideQuality) -> Unit)? = null,
        val zoomIndicator: ((Double?) -> Unit)? = null, val refresh: ((DartsGame) -> Unit)? = null,
    )

    private class CameraIndicators(c: Context) {
        val row = NeoStyle.row(c)
        private val names = listOf("Scheibe", "Winkel", "Licht", "Ruhe")
        private val qualityLabels = names.map { label(c) }
        private val zoomLabel = label(c)
        private val zoomFormat = java.text.NumberFormat.getNumberInstance(java.util.Locale.GERMAN).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 1
        }

        init {
            showQuality(GuideQuality.UNKNOWN)
            showZoom(null)
        }

        private fun label(c: Context) = NeoStyle.label(c, "", 12f, NeoStyle.MUTED, true).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, TypedValue.COMPLEX_UNIT_SP)
            row.addView(this, LinearLayout.LayoutParams(0, -1, 1f))
        }

        fun showQuality(quality: GuideQuality) {
            val signals = listOf(quality.sight, quality.perspective, quality.light, quality.stillness)
            qualityLabels.forEachIndexed { index, label ->
                val signal = signals[index]
                label.text = "${names[index]} ${signal.symbol}"
                label.contentDescription = "${names[index]}: ${signal.description}"
                label.setTextColor(when (signal) {
                    GuideSignal.UNKNOWN -> NeoStyle.MUTED
                    GuideSignal.CHECK -> NeoStyle.YELLOW
                    GuideSignal.ISSUE -> NeoStyle.RED
                    GuideSignal.CONFIRMED -> NeoStyle.GREEN
                })
            }
        }

        fun showZoom(ratio: Double?) {
            zoomLabel.text = ratio?.let { "Zoom ${zoomFormat.format(it)}×" } ?: "Zoom …"
            zoomLabel.setTextColor(if (ratio == null) NeoStyle.MUTED else NeoStyle.WHITE)
            zoomLabel.contentDescription = if (ratio == null) "Zoom wird geprüft" else "${zoomLabel.text}, eingestellt"
        }
    }

    fun guide(c:Context,zoom:(Float)->Unit,torch:()->Unit,manual:()->Unit,back:()->Unit,capture:()->Unit,
              returningToGame: Boolean = false):CameraPanel {
        val wide = wideLayout(c)
        val root = if (wide) NeoStyle.row(c) else NeoStyle.col(c)
        val controlsColumn = if (wide) NeoStyle.col(c) else root
        // Reallocate the original 94 + 56 dp without reducing the weighted camera area.
        val guideHeader=NeoStyle.col(c)
        fun guideHeaderText(text:String,size:Int,min:Int,height:Int,color:Int,bold:Boolean=false) {
            val label=NeoStyle.label(c,text,size.toFloat(),color,bold).apply {
                setPadding(NeoStyle.dp(c,4),0,NeoStyle.dp(c,4),0)
                includeFontPadding=false
                gravity=Gravity.CENTER
                setAutoSizeTextTypeUniformWithConfiguration(min,size,1,android.util.TypedValue.COMPLEX_UNIT_SP)
            }
            guideHeader.addView(label,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,height)))
        }
        val titleRow=NeoStyle.row(c)
        for ((title,color) in listOf("DARTVISION NEO" to NeoStyle.RED,"KAMERA POSITIONIEREN" to NeoStyle.WHITE)) {
            val label=NeoStyle.label(c,title,14f,color,true).apply {
                gravity=Gravity.CENTER; includeFontPadding=false; setPadding(0,0,0,0)
                setSingleLine(true)
                setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP)
            }
            titleRow.addView(label,LinearLayout.LayoutParams(0,-1,1f))
        }
        guideHeader.addView(titleRow,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,18)))
        val indicators = CameraIndicators(c)
        guideHeader.addView(indicators.row, LinearLayout.LayoutParams(-1, NeoStyle.dp(c, 22)))
        guideHeaderText("Stell das Handy sicher neben die Wurfbahn.",13,9,18,NeoStyle.MUTED)
        guideHeaderText(
            "Der gestrichelte Kreis hilft beim Ausrichten.\nLass alle Zahlen im Bild.",
            14, 9, 32, NeoStyle.WHITE,
        )
        controlsColumn.addView(guideHeader,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,90)))
        val status=NeoStyle.label(c,"Zeig die ganze Scheibe mit allen Zahlen.",20f,NeoStyle.YELLOW,true).apply {
            setAutoSizeTextTypeUniformWithConfiguration(16,20,1,android.util.TypedValue.COMPLEX_UNIT_SP)
            gravity=Gravity.CENTER
            includeFontPadding=false
            setPadding(NeoStyle.dp(c,4),0,NeoStyle.dp(c,4),0)
            accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        controlsColumn.addView(status,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,60)))
        val image=FrameLayout(c).apply{setBackgroundColor(NeoStyle.PANEL)}
        val preview=PreviewView(c).apply{scaleType=PreviewView.ScaleType.FIT_CENTER}
        image.addView(preview,FrameLayout.LayoutParams(-1,-1))
        val overlay=GuideOverlay(c);image.addView(overlay,FrameLayout.LayoutParams(-1,-1))
        addCameraPreview(c, root, controlsColumn, image, wide)
        val controls=NeoStyle.row(c)
        listOf(Triple("− ZOOM",NeoStyle.PANEL,{-0.25f}),Triple("+ ZOOM",NeoStyle.PANEL,{0.25f})).forEach{ (txt,clr,d)->
            val b=NeoStyle.button(c,txt,clr){zoom(d())};controls.addView(b,LinearLayout.LayoutParams(0,NeoStyle.dp(c,53),1f))
        }
        controls.addView(NeoStyle.button(c,"LICHT",NeoStyle.PANEL,torch),LinearLayout.LayoutParams(0,NeoStyle.dp(c,53),1f))
        val captureButton=NeoStyle.button(c,"AUFNAHME",NeoStyle.PANEL,capture).apply {
            contentDescription="Kamerabild lokal aufnehmen"
            setSingleLine(true)
            setAutoSizeTextTypeUniformWithConfiguration(8, 14, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        controls.addView(captureButton,LinearLayout.LayoutParams(0,NeoStyle.dp(c,53),1f))
        controlsColumn.addView(controls)
        controlsColumn.addView(NeoStyle.space(c,5))
        val startLabel = if (returningToGame) "SPIEL FORTSETZEN" else "SPIEL STARTEN"
        if (wide) {
            val actions = NeoStyle.row(c)
            actions.addView(NeoStyle.button(c,startLabel,NeoStyle.RED,manual),LinearLayout.LayoutParams(0,NeoStyle.dp(c,48),2f))
            actions.addView(NeoStyle.button(c,"ZURÜCK",NeoStyle.PANEL,back),LinearLayout.LayoutParams(0,NeoStyle.dp(c,48),1f))
            controlsColumn.addView(actions)
        } else {
            root.addView(NeoStyle.button(c,startLabel,NeoStyle.RED,manual),LinearLayout.LayoutParams(-1,NeoStyle.dp(c,57)))
            root.addView(NeoStyle.space(c,4))
            root.addView(NeoStyle.button(c,"ZURÜCK",NeoStyle.PANEL,back),LinearLayout.LayoutParams(-1,NeoStyle.dp(c,48)))
        }
        controlsColumn.addView(NeoStyle.label(c,"In dieser Testversion trägst du Treffer von Hand ein.",12f,NeoStyle.MUTED))
        return CameraPanel(root,preview,status,captureButton,overlay,guideQuality=indicators::showQuality,
            zoomIndicator=indicators::showZoom)
    }
    fun game(c:Context,g:DartsGame,hit:()->Unit,undo:()->Unit,next:()->Unit,settings:()->Unit,
             align:(()->Unit)? = null, capture:(()->Unit)? = null):CameraPanel {
        val wide = wideLayout(c)
        val root = if (wide) NeoStyle.row(c) else NeoStyle.col(c)
        val controlsColumn = if (wide) NeoStyle.col(c) else root
        val top=NeoStyle.card(c)
        val t=NeoStyle.row(c)
        val title = NeoStyle.label(c,"DARTVISION NEO",19f,NeoStyle.RED,true).apply {
            setSingleLine(true)
            setAutoSizeTextTypeUniformWithConfiguration(8, 19, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        if (wide) top.addView(title,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,28)))
        else t.addView(title,LinearLayout.LayoutParams(0,NeoStyle.dp(c,37),1f))
        align?.let {
            t.addView(NeoStyle.button(c,"KAMERA",NeoStyle.PANEL,it).apply {
                contentDescription="Kamera ausrichten und Zoom ändern"
            },LinearLayout.LayoutParams(NeoStyle.dp(c,72),NeoStyle.dp(c,43)))
        }
        val captureButton = capture?.let {
            NeoStyle.button(c,"AUFNAHME",NeoStyle.PANEL,it).apply {
                contentDescription="Kamerabild lokal aufnehmen"
            }.also { button ->
                t.addView(button,LinearLayout.LayoutParams(NeoStyle.dp(c,91),NeoStyle.dp(c,43)))
            }
        }
        t.addView(NeoStyle.button(c,"⚙",NeoStyle.PANEL,settings),LinearLayout.LayoutParams(NeoStyle.dp(c,51),NeoStyle.dp(c,43)))
        top.addView(t)
        val scores=HorizontalScrollView(c).apply{isHorizontalScrollBarEnabled=false}
        val scoreRow=NeoStyle.row(c)
        fun renderScores(game:DartsGame){
            scoreRow.removeAllViews()
            game.players.forEachIndexed { index, player ->
                val active = game.active == index
                val card = NeoStyle.card(c).apply {
                    setPadding(NeoStyle.dp(c, 8), NeoStyle.dp(c, 3), NeoStyle.dp(c, 8), NeoStyle.dp(c, 3))
                    background = NeoStyle.background(
                        if (active) android.graphics.Color.rgb(23, 67, 49) else NeoStyle.PANEL,
                        if (active) NeoStyle.GREEN else android.graphics.Color.GRAY,
                    )
                }
                val name = NeoStyle.label(c, player.name, 14f, NeoStyle.WHITE, true).apply {
                    setSingleLine(true)
                    ellipsize = TextUtils.TruncateAt.END
                    includeFontPadding = false
                    setPadding(0, 0, 0, 0)
                    setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP)
                }
                val score = NeoStyle.label(c, player.score.toString(), 27f, if (active) NeoStyle.GREEN else NeoStyle.RED, true).apply {
                    setSingleLine(true)
                    includeFontPadding = false
                    setPadding(0, 0, 0, 0)
                    setAutoSizeTextTypeUniformWithConfiguration(12, 27, 1, TypedValue.COMPLEX_UNIT_SP)
                }
                card.addView(name, LinearLayout.LayoutParams(-1, NeoStyle.dp(c, 27)))
                card.addView(score, LinearLayout.LayoutParams(-1, 0, 1f))
                scoreRow.addView(card, LinearLayout.LayoutParams(NeoStyle.dp(c, 112), -1).apply {
                    val margin = NeoStyle.dp(c, 1)
                    setMargins(margin, margin, margin, margin)
                })
            }
        }
        renderScores(g)
        scores.addView(scoreRow, FrameLayout.LayoutParams(-2, -1))
        top.addView(scores, LinearLayout.LayoutParams(-1, 0, 1f))
        controlsColumn.addView(top,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,if (wide) 144 else 142)))
        val image=FrameLayout(c).apply{setBackgroundColor(android.graphics.Color.rgb(12,12,13))}
        val preview=PreviewView(c).apply{scaleType=PreviewView.ScaleType.FIT_CENTER}
        image.addView(preview,FrameLayout.LayoutParams(-1,-1))
        val overlay=GuideOverlay(c, showPositionTarget = false);image.addView(overlay,FrameLayout.LayoutParams(-1,-1))
        addCameraPreview(c, root, controlsColumn, image, wide)
        val status=NeoStyle.label(c,"${g.settings.mode.label} · Runde ${g.currentRound} · Dart ${g.darts}/3 · ${g.message}",13f,NeoStyle.YELLOW)
        controlsColumn.addView(status,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,if (wide) 38 else 47)))
        val indicators = CameraIndicators(c)
        controlsColumn.addView(indicators.row, LinearLayout.LayoutParams(-1, NeoStyle.dp(c, 22)))
        val cameraStatus=NeoStyle.label(c,"Kamera wird gestartet …",14f,NeoStyle.WHITE).apply {
            setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP)
            accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        controlsColumn.addView(cameraStatus,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,47)))
        val buttons=NeoStyle.row(c)
        val buttonHeight = NeoStyle.dp(c, if (wide) 48 else 63)
        buttons.addView(NeoStyle.button(c,"TREFFER EINTRAGEN",NeoStyle.RED,hit),LinearLayout.LayoutParams(0,buttonHeight,1.9f))
        buttons.addView(NeoStyle.button(c,"UNDO",NeoStyle.PANEL,undo),LinearLayout.LayoutParams(0,buttonHeight,1f))
        buttons.addView(NeoStyle.button(c,"WEITER",NeoStyle.GREEN,next),LinearLayout.LayoutParams(0,buttonHeight,1f))
        controlsColumn.addView(buttons)
        return CameraPanel(root,preview,cameraStatus,captureButton,overlay=overlay,guideQuality=indicators::showQuality,
            zoomIndicator=indicators::showZoom){ current ->
            renderScores(current)
            status.text="${current.settings.mode.label} · Runde ${current.currentRound} · Dart ${current.darts}/3 · ${current.message}"
        }
    }

    private fun addCameraPreview(
        context: Context, root: LinearLayout, controls: LinearLayout, image: FrameLayout, wide: Boolean,
    ) {
        if (wide) {
            val asideDp = (context.resources.configuration.screenWidthDp * .44f).toInt().coerceAtMost(350)
            root.addView(image, LinearLayout.LayoutParams(0, -1, 1f))
            root.addView(controls, LinearLayout.LayoutParams(NeoStyle.dp(context, asideDp), -1))
        } else {
            root.addView(image,LinearLayout.LayoutParams(-1,0,1f))
        }
    }
}
