package de.dartvision.neo.domain

/** Main-thread-only memory of the chosen zoom and its camera confirmation. */
class CameraZoomMemory {
    private var confirmed: Pair<String, Float>? = null
    private var requested: Pair<String, Float>? = null
    val hasTarget: Boolean get() = requested != null || confirmed != null

    fun rememberRequest(cameraId: String, ratio: Float) {
        require(cameraId.isNotBlank() && ratio.isFinite() && ratio > 0f)
        requested = cameraId to ratio
    }

    fun latestRequest(cameraId: String): Float? = requested?.takeIf { it.first == cameraId }?.second

    fun confirm(cameraId: String, requested: Float, observed: Float?): Boolean {
        if (cameraId.isBlank() || !requested.isFinite() || requested <= 0f || observed != requested) {
            clear()
            return false
        }
        confirmed = cameraId to requested
        this.requested = null
        return true
    }

    /** Never silently clamp a previous setting onto a different camera or range. */
    fun restoreTarget(cameraId: String, minimum: Float, maximum: Float): Float? {
        val saved = requested ?: confirmed ?: return null
        if (saved.first != cameraId || !minimum.isFinite() || !maximum.isFinite() ||
            minimum <= 0f || maximum < minimum || saved.second !in minimum..maximum) {
            clear()
            return null
        }
        return saved.second
    }

    fun observedChange(cameraId: String, ratio: Float) {
        if (confirmed != (cameraId to ratio)) clear()
    }

    fun clear() {
        confirmed = null
        requested = null
    }
}
