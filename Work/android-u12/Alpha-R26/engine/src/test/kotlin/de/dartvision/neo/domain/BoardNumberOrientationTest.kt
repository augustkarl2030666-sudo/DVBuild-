package de.dartvision.neo.domain

import kotlin.math.*
import kotlin.test.*

class BoardNumberOrientationTest {
    private val model = UnorientedRingModel(FramePoint(150.0, 180.0), .002, -.001, .014, -.004, .012)
    private val angleStep = PI / 10
    private val sectors = RectifiedSectorEvidence(
        RectifiedSectorState.ALL_TWENTY_SUPPORTED, 17, .23,
        List(20) { slot -> RectifiedSectorBoundary(slot, .23 + slot * angleStep, 0.0, slot % 2 == 0) },
    )
    private val slots = listOf(1, 4, 7, 9, 12, 15, 18)

    private fun read(slot: Int, number: Int) = BoardNumberReading(slot, number, .9, .12)

    private fun readings(d20: Int) = slots.map { slot -> read(slot, BoardScoring.numbers[(slot - d20 + 20) % 20]) }

    @Test fun scatteredClockwiseNumbersOrientTheModelWithoutANumberTwentyReading() {
        val result = BoardNumberOrientationFinder.resolve(
            model, sectors, mapOf(BoardNumberLayout.RADIAL to readings(19)),
        ) { point -> FramePoint(2 * point.x + 5, 2 * point.y + 8) }
        assertEquals(BoardOrientationState.SUPPORTED, result.state)
        assertEquals(19, result.d20Slot)
        assertEquals(slots, result.agreeingSlots)
        val direction = .23 + 19.5 * angleStep
        val point = model.toImageCoordinates(FramePoint(cos(direction), sin(direction)))!!
        assertEquals(2 * point.x + 5, result.d20CenterInBuffer!!.x, 1e-9)
        assertEquals(2 * point.y + 8, result.d20CenterInBuffer!!.y, 1e-9)
    }

    @Test fun rejectsAFalseOrderOrConflictingLayoutAndAbstainsOnFewNumbers() {
        val order = BoardScoring.numbers
        val mirrored = slots.map { slot -> read(slot, order[(20 - slot) % 20]) }
        val clustered = (0..6).map { read(it, order[it]) }
        for (unsupported in listOf(
            mapOf(BoardNumberLayout.RADIAL to mirrored),
            mapOf(BoardNumberLayout.RADIAL to clustered),
            mapOf(BoardNumberLayout.RADIAL to readings(3), BoardNumberLayout.UPRIGHT to readings(7)),
        )) {
            val result = BoardNumberOrientationFinder.resolve(model, sectors, unsupported) { it }
            assertEquals(BoardOrientationState.INCONSISTENT_READINGS, result.state)
            assertNull(result.d20CenterInBuffer)
        }
        val few = BoardNumberOrientationFinder.resolve(model, sectors, mapOf(BoardNumberLayout.RADIAL to readings(3).take(4))) { it }
        assertEquals(BoardOrientationState.INSUFFICIENT_READINGS, few.state)
    }
    @Test fun resolvedOrientationDoesNotExposeMutableEvidence() {
        val input = readings(3).toMutableList()
        val result = BoardNumberOrientationFinder.resolve(model, sectors, mapOf(BoardNumberLayout.RADIAL to input)) { it }
        assertEquals(BoardOrientationState.SUPPORTED, result.state)
        val expected = input.toList()
        input.clear()
        assertEquals(expected, result.readings[BoardNumberLayout.RADIAL])
        runCatching { (result.agreeingSlots as MutableList<Int>).clear() }
        runCatching { (result.readings.getValue(BoardNumberLayout.RADIAL) as MutableList<BoardNumberReading>).clear() }
        runCatching { (result.readings as MutableMap<BoardNumberLayout,List<BoardNumberReading>>).clear() }
        assertEquals(slots, result.agreeingSlots)
        assertEquals(mapOf(BoardNumberLayout.RADIAL to expected), result.readings)
    }
}
