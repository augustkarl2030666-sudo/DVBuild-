package de.dartvision.neo

import android.content.Intent
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetupDraftSmokeTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private var activity:NeoActivity?=null
    private fun views(root:View):List<View> = listOf(root)+
        if(root is ViewGroup)(0 until root.childCount).flatMap{views(root.getChildAt(it))} else emptyList()
    private fun all()=views(activity!!.window.decorView)
    private fun texts()=all().filterIsInstance<TextView>().map{it.text.toString()}
    private fun await(description:String,condition:()->Boolean)=UiTestWait.until(instrumentation,description,condition=condition)
    private fun click(text:String){
        await("enabled $text"){all().filterIsInstance<TextView>().any{it.text.toString().removePrefix("✓  ")==text&&it.isEnabled}}
        instrumentation.runOnMainSync{assertTrue(all().filterIsInstance<TextView>().single{it.text.toString().removePrefix("✓  ")==text}.performClick())}
    }
    private fun names(values:List<String>){
        await("${values.size} raw name inputs"){all().filterIsInstance<EditText>().size==values.size}
        instrumentation.runOnMainSync{all().filterIsInstance<EditText>().forEachIndexed{i,input->input.setText(values[i])}}
    }
    private fun assertNames(values:List<String>){
        await("restored names"){all().filterIsInstance<EditText>().size==values.size}
        instrumentation.runOnMainSync{assertEquals(values,all().filterIsInstance<EditText>().map{it.text.toString()})}
    }
    private fun launchActivity(){
        activity=instrumentation.startActivitySync(Intent(instrumentation.targetContext,NeoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as NeoActivity
        instrumentation.waitForIdleSync()
    }
    @Before fun launch(){
        assumeTrue("Emulator-only setup test",Build.HARDWARE in listOf("ranchu","goldfish"))
        launchActivity();UiTestWait.home(instrumentation,{activity!!},::all)
    }
    @After fun close(){instrumentation.runOnMainSync{activity?.finish()}}
    private fun reopen(){instrumentation.runOnMainSync{activity!!.finish()};instrumentation.waitForIdleSync();launchActivity()}
    private fun journal()=EventStore(instrumentation.targetContext).use{store->
        val saved=store.lastSession()!!
        Triple(saved.first,GameCodec.encode(saved.second),store.eventCount(saved.first))
    }
    @Test fun eightRawNamesSurviveActivityRestartBeforeContinuing(){
        val values=listOf("Ada","Ben","Zoë","李","  Name mit Abstand  ","","Spielerin 7","Spieler 8")
        click("NEUES SPIEL");click("8");names(values)
        // No Next/Back or lifecycle flush is required; repository reads follow queued writes.
        reopen();assertNames(values)
        await("committed draft status"){"Eingaben gespeichert" in texts()}
    }
    @Test fun reducingAndExpandingPlayerCountRetainsHiddenSlots(){
        val values=(1..8).map{"Platz $it"}
        click("NEUES SPIEL");click("8");names(values);click("ZURÜCK");click("1")
        names(listOf("Platz 1 geändert"));click("ZURÜCK");click("8")
        assertNames(listOf("Platz 1 geändert")+values.drop(1))
    }
    @Test fun modeRestorationDoesNotCreateAnotherGame(){
        click("NEUES SPIEL");click("1");names(listOf("Modustest"));click("WEITER ZUR SPIELWAHL");click(GameMode.SHANGHAI.label)
        await("committed guide"){"KAMERA POSITIONIEREN" in texts()}
        val before=journal();click("ZURÜCK");await("mode screen"){"SCHRITT 3 / 3" in texts()}
        reopen();await("restored mode screen"){"SCHRITT 3 / 3" in texts()}
        instrumentation.runOnMainSync{assertTrue("✓  "+GameMode.SHANGHAI.label in texts())}
        assertEquals(before,journal())
    }
    @Test fun unfinishedSetupLeavesExistingGameAndUndoUntouched(){
        click("NEUES SPIEL");click("1");names(listOf("Partie bleibt"));click("WEITER ZUR SPIELWAHL");click(GameMode.COUNT_UP.label)
        await("committed guide"){"KAMERA POSITIONIEREN" in texts()}
        EventStore(instrumentation.targetContext).use{store->
            val saved=store.lastSession()!!
            saved.second.throwDart(Hit.single(20))
            assertTrue(store.commit(saved.first,java.util.UUID.randomUUID().toString(),"TEST_HIT",saved.second))
            assertEquals(20,store.lastSession()!!.second.current.score)
            assertEquals(1,store.lastSession()!!.second.persistedUndoHistory().size)
        }
        val before=journal()
        instrumentation.runOnMainSync{activity!!.onBackPressedDispatcher.onBackPressed()}
        await("mode screen"){"SCHRITT 3 / 3" in texts()};click("ZURÜCK")
        names(listOf("Noch kein neues Spiel"));reopen();assertNames(listOf("Noch kein neues Spiel"))
        assertEquals(before,journal())
    }
    @Test fun prepareEightPlayerDraftForExternalProcessRestart(){
        click("NEUES SPIEL");click("8");names((1..8).map{"Prozess-$it"})
        await("saved eight-name draft"){"Eingaben gespeichert" in texts()}
        assertNames((1..8).map{"Prozess-$it"})
    }
}
