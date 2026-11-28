package de.dartvision.neo

import android.app.Instrumentation
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import org.junit.Assert.fail

/** Wait for user-visible outcomes, not database/executor internals. Never wait on the UI thread. */
object UiTestWait {
    fun until(i:Instrumentation,description:String,timeoutMs:Long=15000,condition:()->Boolean){
        val end=SystemClock.uptimeMillis()+timeoutMs
        do {
            var ready=false
            i.runOnMainSync{ready=condition()}
            if(ready)return
            SystemClock.sleep(50)
        } while(SystemClock.uptimeMillis()<end)
        fail("Timed out waiting for visible state: $description")
    }
    fun home(i:Instrumentation,activity:()->NeoActivity,views:()->List<View>){
        fun page()=views().filterIsInstance<TextView>().map{it.text.toString()}
            .firstOrNull{it=="NEUES SPIEL"||it.startsWith("SCHRITT ")}
        until(i,"loaded home or setup"){page()!=null}
        repeat(4){
            var before:String?=null
            i.runOnMainSync{before=page()}
            if(before=="NEUES SPIEL")return
            i.runOnMainSync{activity().onBackPressedDispatcher.onBackPressed()}
            until(i,"back from $before"){page()!=before}
        }
        fail("Could not return to home without deleting data")
    }
}
