package de.dartvision.neo.domain

/** Extracts connected ink inside a number window. */
object BoardNumberGlyphs {
    private const val SIDE = BoardNumberWindows.SIDE
    private data class VerticalSpan(val top: Int, val bottom: Int) {
        val height get() = bottom - top + 1
    }

    fun keepUnclipped(mask: BooleanArray): BooleanArray = selectComponents(mask, null)

    fun splitDigits(mask: BooleanArray): Pair<BooleanArray, BooleanArray>? {
        require(mask.size == SIDE * SIDE)
        val inkColumns = BooleanArray(SIDE)
        for (i in mask.indices) if (mask[i]) inkColumns[i % SIDE] = true
        val first = inkColumns.indexOfFirst { it }
        val last = inkColumns.indexOfLast { it }
        if (first < 1 || last >= SIDE - 1) return null
        val gapStart = (first until last).firstOrNull { !inkColumns[it] } ?: return null
        val rightStart = (gapStart..last).first { inkColumns[it] }
        if (rightStart - gapStart < 2 || (rightStart..last).any { !inkColumns[it] }) return null
        val left = BooleanArray(mask.size) { mask[it] && it % SIDE < gapStart }
        val right = BooleanArray(mask.size) { mask[it] && it % SIDE >= rightStart }
        val leftSpan = span(left) ?: return null
        val rightSpan = span(right) ?: return null
        val shared = minOf(leftSpan.bottom, rightSpan.bottom) - maxOf(leftSpan.top, rightSpan.top) + 1
        val shorter = minOf(leftSpan.height, rightSpan.height)
        if (shared * 3 < shorter * 2 || shorter * 3 < maxOf(leftSpan.height, rightSpan.height) * 2) return null
        return left to right
    }

    private fun span(mask: BooleanArray): VerticalSpan? {
        val first = mask.indexOfFirst { it }
        val last = mask.indexOfLast { it }
        if (first < 0) return null
        val result = VerticalSpan(first / SIDE, last / SIDE)
        return result.takeIf { it.height >= 10 && mask.count { pixel -> pixel } >= 12 }
    }

    internal fun keepRailAttached(mask: BooleanArray, cutRows: IntArray): BooleanArray? {
        val selected = selectComponents(mask, cutRows)
        var left = SIDE
        var right = -1
        for (index in selected.indices) {
            if (!selected[index]) continue
            val x = index % SIDE
            left = minOf(left, x)
            right = maxOf(right, x)
        }
        return selected.takeIf { right - left + 1 in 2..34 && left + right in 34..62 }
    }

    private fun selectComponents(input: BooleanArray, cutRows: IntArray?): BooleanArray {
        require(input.size == SIDE * SIDE)
        val mask = input.copyOf()
        val selected = BooleanArray(mask.size)
        val queue = IntArray(mask.size)
        for (seed in mask.indices) {
            if (!mask[seed]) continue
            mask[seed] = false
            queue[0] = seed
            var size = 1
            var cursor = 0
            var clipped = false
            var near = SIDE
            var far = 0
            while (cursor < size) {
                val pixel = queue[cursor++]
                val x = pixel % SIDE
                val y = pixel / SIDE
                if (x == 0 || y == 0 || x == SIDE - 1 || y == SIDE - 1) clipped = true
                if (cutRows != null) {
                    val depth = y - cutRows[x]
                    near = minOf(near, depth)
                    far = maxOf(far, depth)
                }
                for (ny in maxOf(0, y - 1)..minOf(SIDE - 1, y + 1)) {
                    for (nx in maxOf(0, x - 1)..minOf(SIDE - 1, x + 1)) {
                        val next = ny * SIDE + nx
                        if (!mask[next]) continue
                        mask[next] = false
                        queue[size++] = next
                    }
                }
            }
            val attached = cutRows == null || near in 1..4 && far - near >= 11 && far <= 34
            if (!clipped && attached && size >= 12) {
                for (i in 0 until size) selected[queue[i]] = true
            }
        }
        return selected
    }
}
