import de.dartvision.neo.domain.*
import java.io.File
fun q(s:String):String="\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n")+"\""
fun state(g:DartsGame,event:String,hit:Hit?=null,who:Int=g.active):String {
 val ps=g.players.joinToString(",") { p -> "{\"name\":${q(p.name)},\"score\":${p.score},\"target\":${p.nextTarget},\"marks\":{${p.marks.toSortedMap().entries.joinToString(","){(k,v)->"${q(k.toString())}:$v"}}}}" }
 val h=hit?.let { "{\"number\":${it.number},\"ring\":${q(it.ring.name)},\"points\":${it.points}}" } ?: "null"
 return "{\"event\":${q(event)},\"message\":${q(g.message)},\"hit\":$h,\"who\":$who,\"active\":${g.active},\"round\":${g.currentRound},\"darts\":${g.darts},\"waiting\":${g.waiting},\"winner\":${g.winner},\"drawn\":${g.drawn},\"players\":[$ps]}"
}
fun aim(g:DartsGame, step:Int):Hit {
 val p=g.current; val mode=g.settings.mode
 if(step%17==0) return Hit.MISS
 return when(mode.kind){
 Kind.X01 -> when { p.score==50 -> Hit.BULLSEYE; p.score<=40 && p.score%2==0 -> Hit.double(p.score/2); p.score<=41 -> Hit.single(if(p.score>2) 1 else 2); p.score<=60 -> Hit.single(p.score-40); p.score<=100 -> Hit.single(20); else -> Hit.triple(20) }
 Kind.CRICKET,Kind.CUT_THROAT,Kind.CRICKET_NO_SCORE -> { val n=listOf(20,19,18,17,16,15,25).firstOrNull{(p.marks[it]?:0)<3}?:20; if(n==25)Hit.BULLSEYE else Hit.triple(n) }
 Kind.SHANGHAI -> when(g.darts){0->Hit.single(g.currentRound);1->Hit.double(g.currentRound);else->Hit.triple(g.currentRound)}
 Kind.HALF_IT -> {val n=listOf(20,19,18,17,16,15,25)[(g.currentRound-1).coerceIn(0,6)];if(n==25)Hit.BULL else Hit.single(n)}
 Kind.COUNT_UP -> if(g.active==0)Hit.triple(20) else Hit.single(20)
 Kind.BASEBALL -> if(g.active==0)Hit.triple(g.currentRound) else Hit.single(g.currentRound)
 Kind.BULL_CHALLENGE -> if(g.active==0)Hit.BULLSEYE else Hit.BULL
 Kind.AROUND_CLOCK -> if(p.nextTarget==21)Hit.BULL else when(mode){GameMode.AROUND_DOUBLES->Hit.double(p.nextTarget);GameMode.AROUND_TRIPLES->Hit.triple(p.nextTarget);else->Hit.single(p.nextTarget)}
 }
}
fun main(args:Array<String>){
 val scenes=GameMode.entries.map { mode ->
  val g=DartsGame(GameSettings(mode,listOf("Alex","Robin"))); val s=mutableListOf(state(g,"start"));var i=0
  while(!g.finished && i<1000){
   if(g.waiting){g.nextPlayer();s.add(state(g,"wechsel"))}else{val h=aim(g,i);val who=g.active;g.throwDart(h);s.add(state(g,"wurf",h,who))};i++
  }
  check(g.finished){"Unvollständig: $mode"}
  println("${mode.label}: ${s.size} Schritte, abgeschlossen")
  "{\"mode\":${q(mode.label)},\"steps\":[${s.joinToString(",") }]}"
 }
 File(args[0]).writeText("window.GAME_SCENES=[${scenes.joinToString(",")}];\n")
}
