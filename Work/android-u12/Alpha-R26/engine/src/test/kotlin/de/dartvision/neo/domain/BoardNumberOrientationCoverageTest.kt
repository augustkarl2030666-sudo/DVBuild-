package de.dartvision.neo.domain

import kotlin.math.PI
import kotlin.test.Test

/** All rotational positions and both layouts, with the original safety thresholds. */
class BoardNumberOrientationCoverageTest {
    @Test fun allRotationsAndRejectionBoundaries() {
        val model = UnorientedRingModel(FramePoint(150.0,180.0), .002,-.001,.014,-.004,.012)
        val sectors = RectifiedSectorEvidence(RectifiedSectorState.ALL_TWENTY_SUPPORTED,17,.23,
            List(20){slot -> RectifiedSectorBoundary(slot,.23+slot*PI/10,0.0,slot%2==0)})
        fun reading(slot:Int,shift:Int)=BoardNumberReading(slot,BoardScoring.numbers[(slot-shift+20)%20],.9,.12)
        val spread=listOf(1,4,7,12,15)
        var cases=0
        for (shift in 0..19) for (layout in BoardNumberLayout.values()) {
            val good=spread.map{reading(it,shift)}
            fun resolve(r:Map<BoardNumberLayout,List<BoardNumberReading>>) = BoardNumberOrientationFinder.resolve(model,sectors,r){it}
            val a=resolve(mapOf(layout to good)); check(a.state==BoardOrientationState.SUPPORTED && a.d20Slot==shift); cases++
            check(resolve(mapOf(layout to good.take(4))).state==BoardOrientationState.INSUFFICIENT_READINGS);cases++
            val other=BoardNumberLayout.values().first{it!=layout}
            check(resolve(mapOf(layout to good,other to spread.map{reading(it,(shift+1)%20)})).state==BoardOrientationState.INCONSISTENT_READINGS);cases++
            check(resolve(mapOf(layout to (0..4).map{reading(it,shift)})).state==BoardOrientationState.INCONSISTENT_READINGS);cases++
            val oneWrong=good+reading(0,(shift+1)%20)
            check(resolve(mapOf(layout to oneWrong)).d20Slot==shift);cases++
            val twoWrong=oneWrong+reading(2,(shift+1)%20)
            check(resolve(mapOf(layout to twoWrong)).state==BoardOrientationState.INCONSISTENT_READINGS);cases++
        }
        check(cases == 240)
    }
}
