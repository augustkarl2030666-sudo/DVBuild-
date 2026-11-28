package de.dartvision.neo.domain

/** No camera heuristic may mutate the game without independently validated tip evidence. */
data class TipEvidence(val eventId:String,val confirmedHit:Hit?,val confidence:Double,val calibrationRevision:Long)
enum class ShotRejection { NO_TIP, LOW_CONFIDENCE, STALE_CALIBRATION, DUPLICATE, INVALID_EVENT_ID }
sealed class ShotDecision {
    data class Accepted(val hit:Hit, val eventId:String):ShotDecision()
    data class Rejected(val reason:ShotRejection):ShotDecision()
}
class ShotSafety(private val threshold:Double=0.995) {
    init { require(threshold.isFinite() && threshold in 0.0..1.0) { "Invalid confidence threshold" } }
    private val committed=mutableSetOf<String>()
    var revision:Long=0; private set
    fun invalidateCalibration(){revision++}
    fun decision(proof:TipEvidence):ShotDecision = when {
        proof.eventId.isBlank() -> ShotDecision.Rejected(ShotRejection.INVALID_EVENT_ID)
        proof.eventId in committed -> ShotDecision.Rejected(ShotRejection.DUPLICATE)
        proof.calibrationRevision!=revision -> ShotDecision.Rejected(ShotRejection.STALE_CALIBRATION)
        proof.confirmedHit==null -> ShotDecision.Rejected(ShotRejection.NO_TIP)
        proof.confidence !in threshold..1.0 -> ShotDecision.Rejected(ShotRejection.LOW_CONFIDENCE)
        else -> ShotDecision.Accepted(proof.confirmedHit,proof.eventId)
    }
    fun markCommitted(id:String){ require(id.isNotBlank()); committed.add(id) }
}
/** Announce a player's name only when a genuinely new turn begins. */
class TurnAnnouncer {
    private var previous:String?=null
    fun shouldAnnounce(sessionId:String,turnsCompleted:Int,active:Int):Boolean {
        val id="$sessionId:$turnsCompleted:$active"
        if (previous==id) return false
        previous=id
        return true
    }
    fun restoreAlreadyAnnounced(id:String?) { previous=id }
}
