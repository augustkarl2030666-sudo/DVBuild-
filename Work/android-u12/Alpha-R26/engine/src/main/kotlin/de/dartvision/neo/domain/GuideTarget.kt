package de.dartvision.neo.domain

import kotlin.math.abs

/** A display-only target, not a board model or a measurement of physical visibility. */
data class GuideTarget private constructor(val centerX: Double, val centerY: Double, val radius: Double) {
    companion object {
        /** Existing positioning aid proportions; no newly optimized coverage threshold. */
        fun generic(width: Int, height: Int): GuideTarget? =
            if (width > 0 && height > 0) inRect(0.0, 0.0, width.toDouble(), height.toDouble()) else null

        /** Use only a complete, axis-aligned image rectangle mapped by the current software projection. */
        fun fromProjection(projection: PreviewProjection, generation: Long): GuideTarget? {
            val c = projection.geometry.crop
            val corners = listOf(FramePoint(c.left.toDouble(), c.top.toDouble()),
                FramePoint(c.right.toDouble(), c.top.toDouble()),
                FramePoint(c.right.toDouble(), c.bottom.toDouble()),
                FramePoint(c.left.toDouble(), c.bottom.toDouble())).map {
                projection.bufferToView(it, generation) ?: return null
            }
            val left = corners.minOf { it.x }; val right = corners.maxOf { it.x }
            val top = corners.minOf { it.y }; val bottom = corners.maxOf { it.y }
            // Same subpixel tolerance used by PreviewProjection at a view edge. Reject skewed
            // rectangles, incomplete crops and degeneracies rather than invent visible bounds.
            val epsilon = .001
            if (right-left <= 2*epsilon || bottom-top <= 2*epsilon) return null
            val rectangle = listOf(FramePoint(left,top), FramePoint(right,top),
                FramePoint(right,bottom), FramePoint(left,bottom))
            if (rectangle.any { corner -> corners.count { abs(it.x-corner.x)<=epsilon && abs(it.y-corner.y)<=epsilon } != 1 }) return null
            // Verify the mapped midpoint as well. A projective or malformed transform may
            // map four corners plausibly while not mapping the actual image center there.
            val midpoint=projection.bufferToView(FramePoint((c.left.toDouble()+c.right)/2,
                (c.top.toDouble()+c.bottom)/2),generation) ?: return null
            if (abs(midpoint.x-(left+right)/2)>epsilon || abs(midpoint.y-(top+bottom)/2)>epsilon) return null
            return inRect(left,top,right,bottom)
        }
        private fun inRect(left: Double, top: Double, right: Double, bottom: Double): GuideTarget =
            GuideTarget((left+right)/2, (top+bottom)/2, minOf((right-left)*.41,(bottom-top)*.42))
    }
}
