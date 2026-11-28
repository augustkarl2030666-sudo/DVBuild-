package de.dartvision.neo

import de.dartvision.neo.domain.*
import org.json.JSONArray
import org.json.JSONObject

/** Internal schema 1. JSON is versioned and validated against DartsGame.restore(). */
object GameCodec {
    private fun hits(list:List<Hit>)=JSONArray().apply { list.forEach {put(JSONObject().put("n",it.number).put("r",it.ring.name))} }
    private fun hit(j:JSONObject)=Hit(j.getInt("n"),Ring.valueOf(j.getString("r")))
    private fun snapshot(s:GameSnapshot):JSONObject = JSONObject().apply {
        put("players",JSONArray().apply { s.players.forEach { p -> put(JSONObject()
            .put("name",p.name).put("score",p.score).put("opened",p.opened)
            .put("next",p.nextTarget).put("marks",JSONObject().apply{p.marks.forEach{(k,v)->put(k.toString(),v)}})) } })
        put("active",s.active);put("darts",s.darts);put("turns",s.turnsCompleted)
        put("turnStartScore",s.turnStartScore);put("turnStartOpened",s.turnStartOpened)
        put("turnScore",s.scoreThisTurn);put("shanghai",JSONArray().apply{s.shanghaiRings.forEach{put(it.name)}})
        put("waiting",s.waiting);put("winner",s.winner ?: JSONObject.NULL);put("drawn",s.drawn)
        put("message",s.message);put("lastThrows",hits(s.lastThrows))
    }
    private fun decodeSnap(j:JSONObject):GameSnapshot {
        val pl=j.getJSONArray("players")
        val players=(0 until pl.length()).map{i->
            val p=pl.getJSONObject(i);val marks=p.getJSONObject("marks")
            Player(p.getString("name"),p.getInt("score"),p.getBoolean("opened"),
                marks.keys().asSequence().associate{ it.toInt() to marks.getInt(it) },p.getInt("next"))
        }
        val r=j.getJSONArray("shanghai");val h=j.getJSONArray("lastThrows")
        return GameSnapshot(players,j.getInt("active"),j.getInt("darts"),j.getInt("turns"),
            j.getInt("turnStartScore"),j.getBoolean("turnStartOpened"),j.getInt("turnScore"),
            (0 until r.length()).map{Ring.valueOf(r.getString(it))}.toSet(),
            j.getBoolean("waiting"),if(j.isNull("winner"))null else j.getInt("winner"),
            j.getBoolean("drawn"),j.getString("message"),(0 until h.length()).map{hit(h.getJSONObject(it))})
    }
    fun encode(game:DartsGame):String=JSONObject().apply {
        put("schema",1);put("mode",game.settings.mode.name)
        put("names",JSONArray(game.settings.names));put("doubleIn",game.settings.doubleIn)
        put("outRule",game.settings.outRule.name);put("snapshot",snapshot(game.snapshot()))
        put("history",JSONArray().apply{game.persistedUndoHistory().forEach{put(snapshot(it))}})
    }.toString()
    fun decode(value:String):DartsGame {
        val j=JSONObject(value);require(j.getInt("schema")==1){"Unbekannte Spielstandsversion"}
        val names=j.getJSONArray("names")
        val settings=GameSettings(GameMode.valueOf(j.getString("mode")),
            (0 until names.length()).map{names.getString(it)},j.getBoolean("doubleIn"),
            OutRule.valueOf(j.getString("outRule")))
        return DartsGame(settings).apply {
            restore(decodeSnap(j.getJSONObject("snapshot")))
            val a=j.getJSONArray("history")
            restoreUndoHistory((0 until a.length()).map{decodeSnap(a.getJSONObject(it))})
        }
    }
}
