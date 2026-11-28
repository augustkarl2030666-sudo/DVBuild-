import de.dartvision.neo.domain.*
import kotlin.math.*
private var n=0
private fun checkCase(label:String, f:()->Boolean){ check(f()){ "FAIL: $label" }; n++; println("PASS [$n] $label") }
fun main(){
  checkCase("17 Spielvarianten vorhanden") { GameMode.values().size == 17 }
  checkCase("20 top") { BoardScoring.score(BoardPt(0.0,-103.0/170.0))==Hit.triple(20) }
  checkCase("6 right") { BoardScoring.score(BoardPt(166.0/170.0,0.0))==Hit.double(6) }
  checkCase("3 bottom") { BoardScoring.score(BoardPt(0.0,166.0/170.0))==Hit.double(3) }
  checkCase("11 left") { BoardScoring.score(BoardPt(-166.0/170.0,0.0))==Hit.double(11) }
  checkCase("Inner Bull 50") { BoardScoring.score(BoardPt(0.0,0.0))==Hit.BULLSEYE }
  checkCase("Outer Bull 25") { BoardScoring.score(BoardPt(13.0/170.0,0.0))==Hit.BULL }
  checkCase("Out of bounds MISS") { BoardScoring.score(BoardPt(1.1,0.0))==Hit.MISS }
  checkCase("Custom smaller board uses normalized field positions") {
    val profile=BoardProfile(bullInner=.04,bullOuter=.09,tripleInner=.56,tripleOuter=.62,doubleInner=.94)
    BoardScoring.score(BoardPt(0.0,-.97),profile)==Hit.double(20)
  }
  val original=listOf(BoardPt(100.0,10.0),BoardPt(210.0,100.0),BoardPt(100.0,190.0),BoardPt(10.0,100.0))
  val h=Homography.fit(original,BoardPt(100.0,100.0))
  checkCase("homography fits") { h!=null }
  checkCase("D20 perspective") { h?.score(original[0]) == Hit.double(20) }
  checkCase("D6 perspective") { h?.score(original[1]) == Hit.double(6) }
  checkCase("bull perspective") { h?.score(BoardPt(100.0,100.0)) == Hit.BULLSEYE }
  checkCase("bull inconsistency rejected") { Homography.fit(original,BoardPt(250.0,250.0))==null }
  checkCase("degenerate quadrilateral rejected") { Homography.fit(listOf(BoardPt(1.0,2.0),BoardPt(1.0,2.0),BoardPt(1.0,2.0),BoardPt(1.0,2.0)))==null }
  val safety=ShotSafety()
  checkCase("low confidence rejects") { safety.decision(TipEvidence("A",Hit.single(20),.60,0)) is ShotDecision.Rejected }
  checkCase("no tip rejects") { safety.decision(TipEvidence("B",null,1.0,0)) is ShotDecision.Rejected }
  checkCase("sufficient proof accepted logically") { safety.decision(TipEvidence("C",Hit.single(20),1.0,0)) is ShotDecision.Accepted }
  safety.markCommitted("C")
  checkCase("same event id deduplicates") { safety.decision(TipEvidence("C",Hit.single(20),1.0,0)) is ShotDecision.Rejected }
  safety.invalidateCalibration()
  checkCase("stale frame rejects") { safety.decision(TipEvidence("D",Hit.single(20),1.0,0)) is ShotDecision.Rejected }
  val announce=TurnAnnouncer()
  checkCase("first turn announces") { announce.shouldAnnounce("game",0,0) }
  checkCase("same turn does not repeat") { !announce.shouldAnnounce("game",0,0) }
  checkCase("next turn announces") { announce.shouldAnnounce("game",1,1) }
  val game=DartsGame(GameSettings(GameMode.X301,listOf("Kevin","Sascha"),outRule=OutRule.STRAIGHT))
  checkCase("301 initial") { game.current.score==301 }
  game.throwDart(Hit.triple(20))
  checkCase("triple 20 subtracts 60") { game.current.score==241 }
  game.throwDart(Hit.single(20));game.throwDart(Hit.MISS)
  checkCase("three darts stop") { game.waiting }
  checkCase("undo preserves current") { game.undo() && !game.waiting && game.current.score==221 }
  game.throwDart(Hit.MISS);game.nextPlayer()
  checkCase("player switch") { game.active==1 && game.darts==0 }
  checkCase("settings one player") { GameSettings(names=listOf("Solo")).names.size==1 }
  checkCase("reject unsupported hit") { runCatching{Hit(40,Ring.SINGLE)}.isFailure }
  println("NEO CORE: $n/$n PASS")
}
