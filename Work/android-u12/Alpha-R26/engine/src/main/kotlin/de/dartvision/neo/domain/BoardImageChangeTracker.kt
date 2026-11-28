package de.dartvision.neo.domain

import kotlin.math.abs

enum class BoardImageChangeState { BASELINE, QUIET, TRANSIENT, PERSISTENT, OBSTRUCTED, RETURNED_TO_REFERENCE }
enum class BoardReferenceRecheck { MATCHED, REVISION, TIMEOUT, CONFIGURATION, NO_REFERENCE_SAMPLE, EDGES }

data class BoardChangeRegion(val left: Int, val top: Int, val right: Int, val bottom: Int, val pixels: Int) {
    private val area get() = (right - left + 1) * (bottom - top + 1)

    internal fun matches(other: BoardChangeRegion): Boolean {
        val width = minOf(right, other.right) - maxOf(left, other.left) + 1
        val height = minOf(bottom, other.bottom) - maxOf(top, other.top) + 1
        return width > 0 && height > 0 && width * height * 2 >= maxOf(area, other.area)
    }
}

data class BoardImageChangeObservation(
    val state: BoardImageChangeState, val globalLumaOffset: Int, val regions: List<BoardChangeRegion>,
    val calibrationRevision: Long, val frameId: Long, val timestampNs: Long,
    val addedRegions: List<BoardChangeRegion> = emptyList(), val removedRegions: List<BoardChangeRegion> = emptyList(),
    val referenceRecheck: BoardReferenceRecheck? = null,
)

/** Relative brightness diagnostics. The first frame supplies a reference, with unknown occupancy. */
class BoardImageChangeTracker {
    private data class Pending(val sinceNs: Long, val regions: List<BoardChangeRegion>)
    private var baseline: BoardLumaSample? = null
    private var latest: BoardLumaSample? = null
    private var pending: Pending? = null
    private var confirmedRegions = emptyList<BoardChangeRegion>()
    private var quietFrames = 0
    @Volatile var referenceCalibration: LiveBoardCalibration? = null
        private set
    private val referenceRegistration = BoardRegistrationGuard()
    private var awaitingGeometry = false

    fun observe(sample: BoardLumaSample): BoardImageChangeObservation? = observe(sample, null)

    fun observe(
        sample: BoardLumaSample, calibration: LiveBoardCalibration?, fixedReferenceSample: BoardLumaSample? = null,
    ): BoardImageChangeObservation? {
        if (calibration != null && (calibration.revision != sample.calibrationRevision ||
                calibration.frame.frameId > sample.frameId || calibration.frame.timestampNs > sample.timestampNs)) return null
        val previous = latest
        if (previous != null && (sample.calibrationRevision < previous.calibrationRevision ||
                sample.frameId <= previous.frameId || sample.timestampNs <= previous.timestampNs)) return null
        val reference = baseline
        val anchor = referenceCalibration
        val comparison = if (anchor != null && anchor.image !== calibration?.image) {
            fixedReferenceSample?.takeIf {
                it.frameId == sample.frameId && it.timestampNs == sample.timestampNs &&
                    it.calibrationRevision == sample.calibrationRevision && it.samplingImage === anchor.image
            }
        } else sample
        val recheck = if (awaitingGeometry && previous != null) recheckReference(previous, sample, calibration, comparison) else null
        val continues = previous != null && if (awaitingGeometry) {
            recheck == BoardReferenceRecheck.MATCHED
        } else {
            sample.calibrationRevision == previous.calibrationRevision &&
                sample.timestampNs - previous.timestampNs <= LiveCalibrationTracker.MAX_GAP_NS
        }
        if (reference == null || comparison == null || !continues) {
            invalidate()
            baseline = sample
            referenceCalibration = calibration
            latest = sample
            return result(sample, BoardImageChangeState.BASELINE).copy(referenceRecheck = recheck)
        }
        awaitingGeometry = false
        latest = sample
        val observation = compare(comparison, reference)
        return if (recheck == null) observation else observation.copy(referenceRecheck = recheck)
    }

    private fun compare(sample: BoardLumaSample, reference: BoardLumaSample): BoardImageChangeObservation {
        val offset = sample.medianOffsetFrom(reference)
        val mask = BooleanArray(BoardLumaSampler.SIDE * BoardLumaSampler.SIDE)
        var changed = 0
        for (index in BoardLumaSampler.aperture) {
            if (abs(sample.luma(index) - reference.luma(index) - offset) < MIN_CONTRAST) continue
            mask[index] = true
            changed++
        }
        if (abs(offset) > MAX_OFFSET || changed * 100 > BoardLumaSampler.aperture.size * MAX_CHANGED_PERCENT) {
            pending = null
            quietFrames = 0
            return result(sample, BoardImageChangeState.OBSTRUCTED, offset)
        }

        val regions = if (changed >= MIN_REGION_SIZE) components(mask) else emptyList()
        if (regions.isEmpty()) {
            pending = null
            if (confirmedRegions.isEmpty()) return result(sample, BoardImageChangeState.QUIET, offset)
            if (++quietFrames < 2) return result(sample, BoardImageChangeState.TRANSIENT, offset)
            quietFrames = 0
            val removed = confirmedRegions
            confirmedRegions = emptyList()
            return result(sample, BoardImageChangeState.RETURNED_TO_REFERENCE, offset, removed = removed)
        }

        quietFrames = 0
        val trial = pending
        val confirmed = trial != null && matchRegions(trial.regions, regions)
        val since = if (confirmed) checkNotNull(trial).sinceNs else sample.timestampNs
        if (!confirmed) pending = Pending(since, regions)
        if (!confirmed || sample.timestampNs - since < MIN_PERSISTENCE_NS) {
            return result(sample, BoardImageChangeState.TRANSIENT, offset, regions.toList())
        }
        val previousRegions = confirmedRegions
        confirmedRegions = regions.toList()
        val added = confirmedRegions.filter { region -> previousRegions.none(region::matches) }
        val removed = previousRegions.filter { region -> confirmedRegions.none(region::matches) }
        return result(sample, BoardImageChangeState.PERSISTENT, offset, confirmedRegions, added, removed)
    }

    /** Hold a previously observed change while fresh geometry is required. */
    fun suspendUntilRecalibrated() {
        val reference = baseline
        if (reference == null || referenceCalibration == null || confirmedRegions.isEmpty()) {
            invalidate()
            return
        }
        referenceRegistration.remember(reference)
        pending = null
        quietFrames = 0
        awaitingGeometry = true
    }

    /** A transient image change cannot accumulate persistence across a geometry interruption. */
    fun discardUnconfirmedChange() {
        pending = null
        quietFrames = 0
    }

    private fun recheckReference(
        previous: BoardLumaSample, sample: BoardLumaSample, calibration: LiveBoardCalibration?,
        comparison: BoardLumaSample?,
    ): BoardReferenceRecheck {
        val before = checkNotNull(referenceCalibration)
        return when {
            calibration == null || sample.calibrationRevision <= previous.calibrationRevision -> BoardReferenceRecheck.REVISION
            sample.timestampNs - previous.timestampNs > MAX_RECOVERY_GAP_NS -> BoardReferenceRecheck.TIMEOUT
            !before.frame.sameCameraConfiguration(calibration.frame) -> BoardReferenceRecheck.CONFIGURATION
            comparison == null -> BoardReferenceRecheck.NO_REFERENCE_SAMPLE
            !referenceRegistration.agreesAfterRecalibration(comparison) -> BoardReferenceRecheck.EDGES
            else -> BoardReferenceRecheck.MATCHED
        }
    }

    fun invalidate() {
        baseline = null
        latest = null
        pending = null
        confirmedRegions = emptyList()
        quietFrames = 0
        referenceCalibration = null
        referenceRegistration.invalidate()
        awaitingGeometry = false
    }

    private fun components(mask: BooleanArray): List<BoardChangeRegion> {
        val side = BoardLumaSampler.SIDE
        val queue = IntArray(mask.size)
        val regions = mutableListOf<BoardChangeRegion>()
        for (seed in BoardLumaSampler.aperture) {
            if (!mask[seed]) continue
            var head = 0
            var tail = 1
            queue[0] = seed
            mask[seed] = false
            var left = seed % side
            var right = left
            var top = seed / side
            var bottom = top
            while (head < tail) {
                val index = queue[head++]
                val x = index % side
                val y = index / side
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
                for (ny in maxOf(0, y - 1)..minOf(side - 1, y + 1)) {
                    for (nx in maxOf(0, x - 1)..minOf(side - 1, x + 1)) {
                        val neighbor = ny * side + nx
                        if (!mask[neighbor]) continue
                        mask[neighbor] = false
                        queue[tail++] = neighbor
                    }
                }
            }
            if (tail >= MIN_REGION_SIZE) regions.add(BoardChangeRegion(left, top, right, bottom, tail))
        }
        return regions
    }

    private fun matchRegions(first: List<BoardChangeRegion>, second: List<BoardChangeRegion>): Boolean {
        if (first.size != second.size) return false
        val used = BooleanArray(second.size)
        for (region in first) {
            val match = second.indices.firstOrNull { !used[it] && region.matches(second[it]) } ?: return false
            used[match] = true
        }
        return true
    }

    private fun result(
        sample: BoardLumaSample, state: BoardImageChangeState, offset: Int = 0, regions: List<BoardChangeRegion> = emptyList(),
        added: List<BoardChangeRegion> = emptyList(), removed: List<BoardChangeRegion> = emptyList(),
    // Never expose the retained confirmed-region collection through a published observation.
    ) = BoardImageChangeObservation(state, offset, regions.toList(), sample.calibrationRevision,
        sample.frameId, sample.timestampNs, added.toList(), removed.toList())

    private companion object {
        const val MAX_OFFSET = 25
        const val MIN_CONTRAST = 24
        const val MAX_CHANGED_PERCENT = 12
        const val MIN_REGION_SIZE = 10
        const val MIN_PERSISTENCE_NS = 120_000_000L
        const val MAX_RECOVERY_GAP_NS = 6_000_000_000L
    }
}
