package de.dartvision.neo.domain

/** Bounded diagnostic sampling, using only the camera's own frame clock. */
object DiagnosticSequence {
    const val FRAME_COUNT = 12
    const val MIN_GAP_NS = 150_000_000L
    const val MAX_GAP_NS = 450_000_000L
    private const val MAX_PIXELS = 1_000_000L

    enum class Spacing { EARLY, ACCEPT, INVALID }

    fun supports(geometry: FrameGeometry): Boolean =
        geometry.width.toLong() * geometry.height <= MAX_PIXELS

    fun spacing(previous: FramePacket, next: FramePacket): Spacing {
        if (next.generationId != previous.generationId || next.cameraId != previous.cameraId ||
            next.geometry != previous.geometry || next.zoomStateRatio != previous.zoomStateRatio ||
            next.frameId <= previous.frameId
        ) return Spacing.INVALID
        val gap = next.timestampNs - previous.timestampNs
        return when {
            gap <= 0 || gap > MAX_GAP_NS -> Spacing.INVALID
            gap < MIN_GAP_NS -> Spacing.EARLY
            else -> Spacing.ACCEPT
        }
    }

    fun isComplete(frames: List<FramePacket>): Boolean =
        frames.size == FRAME_COUNT && supports(frames.first().geometry) &&
            frames.zipWithNext().all { (a, b) -> spacing(a, b) == Spacing.ACCEPT }
}
