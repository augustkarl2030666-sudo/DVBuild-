package de.dartvision.neo.domain

import kotlin.math.*

enum class BoardOrientationState { INSUFFICIENT_READINGS, INCONSISTENT_READINGS, SUPPORTED }
enum class BoardNumberLayout { UPRIGHT, RADIAL }

data class BoardNumberReading(val slot: Int, val number: Int, val similarity: Double, val margin: Double) {
    init {
        require(slot in 0..19 && number in 1..20)
        require(similarity in 0.0..1.0 && margin in 0.0..1.0)
    }
}

/** Image-local evidence for D20. Ring roles and camera calibration are separate. */
class BoardNumberOrientation internal constructor(
    val state: BoardOrientationState,
    val d20CenterInBuffer: FramePoint?,
    val d20Slot: Int?,
    val layout: BoardNumberLayout?,
    agreeingSlots: List<Int>,
    readings: Map<BoardNumberLayout, List<BoardNumberReading>>,
    val wireRail: BoardNumberRailEvidence? = null,
) {
    val agreeingSlots = java.util.Collections.unmodifiableList(agreeingSlots.toList())
    val readings = java.util.Collections.unmodifiableMap(readings.mapValues { (_, values) ->
        java.util.Collections.unmodifiableList(values.toList())
    })

    fun withWireRail(evidence: BoardNumberRailEvidence) = BoardNumberOrientation(
        state, d20CenterInBuffer, d20Slot, layout, agreeingSlots, readings, evidence,
    )
}

object BoardNumberOrientationFinder {
    private const val MIN_AGREEMENTS = 5
    private const val MAX_MISMATCHES = 1
    private data class Match(val layout: BoardNumberLayout, val shift: Int, val slots: List<Int>, val mismatches: Int)

    fun resolve(
        model: UnorientedRingModel, sectors: RectifiedSectorEvidence,
        readings: Map<BoardNumberLayout, List<BoardNumberReading>>,
        toBuffer: (FramePoint) -> FramePoint,
    ): BoardNumberOrientation {
        require(sectors.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED)
        require(readings.values.all { values -> values.distinctBy { it.slot }.size == values.size })
        fun unsupported(state: BoardOrientationState) = BoardNumberOrientation(state, null, null, null, emptyList(), readings)
        if (readings.values.none { it.size >= MIN_AGREEMENTS }) return unsupported(BoardOrientationState.INSUFFICIENT_READINGS)

        val order = BoardScoring.numbers
        val matches = readings.flatMap { (layout, values) ->
            order.indices.map { shift ->
                val slots = values.filter { it.number == order[(it.slot - shift + order.size) % order.size] }
                    .map { it.slot }.sorted()
                Match(layout, shift, slots, values.size - slots.size)
            }
        }
        val supported = matches.filter { match ->
            match.slots.size >= MIN_AGREEMENTS && match.mismatches <= MAX_MISMATCHES &&
                (match.slots + (match.slots.first() + order.size)).zipWithNext().maxOf { (a, b) -> b - a } <= 11 &&
                matches.none { it.shift != match.shift && it.slots.size > match.slots.size - 3 }
        }.maxByOrNull { it.slots.size }
        if (supported == null) return unsupported(BoardOrientationState.INCONSISTENT_READINGS)
        val center = outerSectorCenter(model, sectors, supported.shift)
            ?: return unsupported(BoardOrientationState.INCONSISTENT_READINGS)
        return BoardNumberOrientation(
            BoardOrientationState.SUPPORTED, toBuffer(center), supported.shift, supported.layout, supported.slots, readings,
        )
    }

    fun outerSectorCenter(model: UnorientedRingModel, sectors: RectifiedSectorEvidence, slot: Int): FramePoint? {
        val angle = sectorBisector(sectors, slot)
        return model.toImageCoordinates(FramePoint(cos(angle), sin(angle)))
    }

    internal fun sectorBisector(sectors: RectifiedSectorEvidence, slot: Int): Double {
        val left = sectors.boundaries[slot].angleRadians
        val right = sectors.boundaries[(slot + 1) % 20].angleRadians
        return left + ((right - left + 2 * PI) % (2 * PI)) / 2
    }
}
