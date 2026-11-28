package de.dartvision.neo.domain

/** Visual agreement of recent frames from one camera configuration. */
class LiveBoardCalibration internal constructor(
    val image: ImageBoardCalibration, val frame: FramePacket, val revision: Long,
    val firstFrameId: Long, val evidenceFrames: Int,
    /** Recent geometry that agrees with the fixed reference used for registration. */
    val displayImage: ImageBoardCalibration = image,
) {
    internal fun canAlign(incoming: FramePacket): Boolean =
        frame.sameCameraConfiguration(incoming) &&
            incoming.frameId > frame.frameId && incoming.timestampNs > frame.timestampNs &&
            incoming.timestampNs - frame.timestampNs <= LiveCalibrationTracker.MAX_GAP_NS

    fun canRecheckAfterShake(incoming: FramePacket, disturbedAtNs: Long): Boolean =
        canAlign(incoming) && incoming.timestampNs - disturbedAtNs in 0..RECHECK_WINDOW_NS

    companion object {
        const val RECHECK_WINDOW_NS = 400_000_000L
    }
}

internal fun FramePacket.sameCameraConfiguration(other: FramePacket): Boolean =
    generationId == other.generationId && cameraId == other.cameraId && geometry == other.geometry &&
        zoomStateRatio == other.zoomStateRatio

/** Call from the same serialized queue that applies new frames to the preview. */
class LiveCalibrationTracker {
    private data class Run(
        val frame: FramePacket, val image: ImageBoardCalibration, val count: Int,
        val conflictAtNs: Long? = null,
        val completeFramesAfterPartial: Int? = null,
        val lastAgreementNs: Long = frame.timestampNs,
        val retainingLocalSectorJitter: Boolean = false,
    )
    private var latest: FramePacket? = null
    private var run: Run? = null
    private var stable: LiveBoardCalibration? = null
    private var revision = 0L
    var acquisitionProgress: String? = null
        private set

    fun observe(
        frame: FramePacket, image: ImageBoardCalibration?, registration: BoardRegistrationEvidence? = null,
        partial: BoardImageObservation? = null,
        onCalibrationLost: ((String) -> Unit)? = null,
    ): LiveBoardCalibration? {
        acquisitionProgress = null
        val previous = latest
        if (previous != null && (frame.frameId <= previous.frameId || frame.generationId < previous.generationId ||
                (frame.generationId == previous.generationId && frame.timestampNs <= previous.timestampNs))) return null

        latest = frame
        val trial = run
        val localHoldExpired = trial?.retainingLocalSectorJitter == true &&
            frame.timestampNs - trial.lastAgreementNs > MAX_SECTOR_JITTER_HOLD_NS
        val conflictExpired = localHoldExpired || (trial?.conflictAtNs?.let { frame.timestampNs - it > MAX_GAP_NS } ?: false)
        val continuous = !conflictExpired && previous != null && previous.sameCameraConfiguration(frame) &&
            frame.timestampNs - previous.timestampNs <= MAX_GAP_NS
        if (image == null || image.geometry != frame.geometry || frame.zoomStateRatio == null) {
            val prior = stable
            if (image == null && !conflictExpired) {
                retainRegistered(frame, registration)?.let { return it }
            }
            if (prior == null && image == null && continuous && trial != null &&
                trial.completeFramesAfterPartial == null && frame.timestampNs - trial.frame.timestampNs < MAX_PARTIAL_SPAN_NS &&
                partial != null && trial.image.agreesWithPartial(partial)) {
                // Keep only the unconfirmed proposal. This frame contributes no full evidence.
                acquisitionProgress = "partial_frame_bridged"
                run = trial.copy(completeFramesAfterPartial = 0)
                return null
            }
            if (prior != null) onCalibrationLost?.invoke(when {
                conflictExpired -> "unresolved_geometry_conflict"
                image != null -> "geometry_or_zoom_mismatch"
                registration == null -> "missing_registration"
                else -> "registration_does_not_align"
            })
            invalidate()
            return null
        }
        val partialExpired = trial?.completeFramesAfterPartial != null &&
            frame.timestampNs - trial.frame.timestampNs > MAX_PARTIAL_SPAN_NS
        val disagreement = if (continuous && !partialExpired) trial?.image?.disagreementWith(image) else null
        if (!continuous || partialExpired || trial == null || disagreement != null) {
            // A single conflicting proposal can be transient. Only separate,
            // current optical evidence may retain the previously verified pose.
            if (continuous && trial != null && trial.conflictAtNs == null) {
                val localJitter = disagreement == ImageBoardCalibration.Disagreement.SECTOR_ANGLES &&
                    frame.timestampNs - trial.lastAgreementNs <= MAX_SECTOR_JITTER_HOLD_NS &&
                    trial.image.hasLocalSectorJitter(image)
                retainRegistered(frame, registration)?.let { retained ->
                    run = if (localJitter) trial.copy(retainingLocalSectorJitter = true)
                    else trial.copy(conflictAtNs = frame.timestampNs)
                    return retained
                }
            }
            val reason = when {
                conflictExpired -> "unresolved_geometry_conflict"
                trial == null && stable == null -> "first_full_frame"
                !continuous -> "geometry_frame_gap_or_configuration"
                trial == null -> "missing_geometry_run"
                partialExpired -> "geometry_acquisition_partial_expired"
                else -> "proposal_disagrees_with_geometry:${checkNotNull(disagreement).name.lowercase()}"
            }
            if (stable == null) acquisitionProgress = reason
            else onCalibrationLost?.invoke(reason)
            run = Run(frame, image, 1)
            stable = null
            return null
        }

        val updated = trial.copy(count = trial.count + 1, conflictAtNs = null,
            lastAgreementNs = frame.timestampNs, retainingLocalSectorJitter = false,
            completeFramesAfterPartial = trial.completeFramesAfterPartial?.plus(1))
        run = updated
        if (updated.completeFramesAfterPartial?.let { it < 2 } == true ||
            updated.count < MIN_FRAMES || frame.timestampNs - updated.frame.timestampNs < MIN_SPAN_NS) {
            acquisitionProgress = "waiting_for_matching_frames"
            return null
        }
        if (stable == null) {
            revision++
            run = updated.copy(completeFramesAfterPartial = null)
        }
        stable = LiveBoardCalibration(updated.image, frame, revision, updated.frame.frameId, updated.count, image)
        return stable
    }

    private fun retainRegistered(frame: FramePacket, registration: BoardRegistrationEvidence?): LiveBoardCalibration? {
        val prior = stable ?: return null
        if (registration == null || !prior.canAlign(frame) ||
            registration.calibrationRevision != prior.revision || registration.frameId != frame.frameId ||
            registration.timestampNs != frame.timestampNs) return null
        return LiveBoardCalibration(prior.image, frame, prior.revision, prior.firstFrameId, prior.evidenceFrames, prior.displayImage)
            .also { stable = it }
    }

    fun currentFor(frame: FramePacket): LiveBoardCalibration? = stable?.takeIf {
        it.frame.sameCameraConfiguration(frame) && it.frame.frameId == frame.frameId && it.frame.timestampNs == frame.timestampNs
    }

    fun invalidate() {
        acquisitionProgress = null
        run = null
        stable = null
    }

    companion object {
        private const val MIN_FRAMES = 3
        private const val MIN_SPAN_NS = 400_000_000L
        const val MAX_GAP_NS = 1_200_000_000L
        private const val MAX_SECTOR_JITTER_HOLD_NS = 2_000_000_000L
        private const val MAX_PARTIAL_SPAN_NS = 2 * MAX_GAP_NS
    }
}
