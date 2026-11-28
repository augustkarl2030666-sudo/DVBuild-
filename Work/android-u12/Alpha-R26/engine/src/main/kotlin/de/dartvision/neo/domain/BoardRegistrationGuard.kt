package de.dartvision.neo.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.PI

class BoardRegistrationEvidence internal constructor(
    val calibrationRevision: Long, val frameId: Long, val timestampNs: Long,
)

/** Checks whether distributed board edges still agree with a previously calibrated image. */
class BoardRegistrationGuard {
    private data class Edge(val index: Int, val horizontal: Int, val vertical: Int)
    private data class Reference(val sample: BoardLumaSample, val edgesBySector: List<List<Edge>>)
    private var reference: Reference? = null

    fun remember(sample: BoardLumaSample) {
        if (reference?.sample?.calibrationRevision == sample.calibrationRevision) return
        val sectors = List(SECTOR_COUNT) { mutableListOf<Edge>() }
        val side = BoardLumaSampler.SIDE
        for (index in BoardLumaSampler.aperture) {
            val x = (index % side + .5) * 2 / side - 1
            val y = (index / side + .5) * 2 / side - 1
            if (x * x + y * y !in .16.. .81) continue
            val dx = sample.luma(index + 1) - sample.luma(index - 1)
            val dy = sample.luma(index + side) - sample.luma(index - side)
            if (maxOf(abs(dx), abs(dy)) < MIN_GRADIENT) continue
            val sector = ((atan2(y, x) + PI) * SECTOR_COUNT / (2 * PI)).toInt() % SECTOR_COUNT
            sectors[sector].add(Edge(index, dx, dy))
        }
        reference = Reference(sample, sectors)
    }

    fun check(sample: BoardLumaSample): BoardRegistrationEvidence? {
        val fixed = reference ?: return null
        if (sample.calibrationRevision != fixed.sample.calibrationRevision || !matches(fixed, sample)) return null
        return BoardRegistrationEvidence(sample.calibrationRevision, sample.frameId, sample.timestampNs)
    }

    internal fun agreesAfterRecalibration(sample: BoardLumaSample): Boolean {
        val fixed = reference ?: return false
        return sample.calibrationRevision > fixed.sample.calibrationRevision && matches(fixed, sample)
    }

    private fun matches(fixed: Reference, sample: BoardLumaSample): Boolean {
        if (sample.frameId <= fixed.sample.frameId || sample.timestampNs <= fixed.sample.timestampNs) return false
        val offset = sample.medianOffsetFrom(fixed.sample)
        if (abs(offset) > MAX_BRIGHTNESS_OFFSET) return false
        var total = 0
        var agreeing = 0
        val side = BoardLumaSampler.SIDE
        for (sector in fixed.edgesBySector) {
            if (sector.size < MIN_EDGES_PER_SECTOR) return false
            val matching = sector.count { edge ->
                val index = edge.index
                abs(sample.luma(index) - fixed.sample.luma(index) - offset) <= MAX_PIXEL_RESIDUAL &&
                    abs(sample.luma(index + 1) - sample.luma(index - 1) - edge.horizontal) <= MAX_GRADIENT_RESIDUAL &&
                    abs(sample.luma(index + side) - sample.luma(index - side) - edge.vertical) <= MAX_GRADIENT_RESIDUAL
            }
            if (matching * 100 < MIN_PER_SECTOR_PERCENT * sector.size) return false
            total += sector.size
            agreeing += matching
        }
        return agreeing * 100 >= MIN_TOTAL_PERCENT * total
    }

    fun invalidate() {
        reference = null
    }

    private companion object {
        const val SECTOR_COUNT = 8
        const val MIN_EDGES_PER_SECTOR = 24
        const val MIN_GRADIENT = 32
        const val MAX_BRIGHTNESS_OFFSET = 25
        const val MAX_PIXEL_RESIDUAL = 22
        const val MAX_GRADIENT_RESIDUAL = 27
        const val MIN_PER_SECTOR_PERCENT = 76
        const val MIN_TOTAL_PERCENT = 92
    }
}
