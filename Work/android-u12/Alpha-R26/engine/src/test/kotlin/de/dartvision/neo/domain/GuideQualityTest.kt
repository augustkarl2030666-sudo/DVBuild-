package de.dartvision.neo.domain

import org.junit.Test

class GuideQualityTest {
    @Test fun guideShowsTheFirstActionRequiredByCurrentEvidence() {
        fun instruction(image: GuideImageQuality, state: BoardCandidateState,
                        proposed: Boolean = false, stable: Boolean = false, grid: Boolean = false) =
            GuideInstruction.from(image, state, proposed, stable, grid)

        val usable = GuideImageQuality.USABLE
        val candidate = BoardCandidateState.CANDIDATE
        val noRing = BoardCandidateState.NO_SUPPORTED_RINGS
        check(instruction(GuideImageQuality.DARK, candidate, true, true, true) == GuideInstruction.ADD_LIGHT)
        check(instruction(GuideImageQuality.BRIGHT, noRing) == GuideInstruction.REDUCE_GLARE)
        check(instruction(GuideImageQuality.BRIGHTNESS_CHANGE, candidate) == GuideInstruction.HOLD_STEADY)
        check(instruction(usable, noRing) == GuideInstruction.FRAME_BOARD)
        check(instruction(usable, BoardCandidateState.AMBIGUOUS) == GuideInstruction.FRAME_ONE_BOARD)
        check(instruction(usable, candidate) == GuideInstruction.KEEP_POSITION)
        check(instruction(usable, candidate, proposed = true) == GuideInstruction.CHECK_GEOMETRY)
        check(GuideInstruction.from(usable, candidate, false, false, false, commonProjection = true) ==
            GuideInstruction.READ_NUMBERS)
        check(GuideInstruction.from(usable, candidate, false, false, false, commonProjection = true, numbersSupported = true) ==
            GuideInstruction.CHECK_CENTER_AND_RINGS)
        check(GuideInstruction.from(usable, candidate, false, false, false, commonProjection = true,
            missingMeasurement = BoardCalibrationMeasurement.Missing.SECTOR_LINES) == GuideInstruction.SHOW_SECTOR_LINES)
        check(GuideInstruction.from(usable, candidate, false, false, false, commonProjection = true, numbersSupported = true,
            missingMeasurement = BoardCalibrationMeasurement.Missing.BULL) == GuideInstruction.SHOW_BULL)
        check(instruction(usable, candidate, stable = true) == GuideInstruction.WAIT_FOR_PREVIEW)
        check(instruction(usable, noRing, stable = true, grid = true) == GuideInstruction.GEOMETRY_VISIBLE)
        check(instruction(usable, candidate, grid = true) == GuideInstruction.KEEP_POSITION)
    }

    @Test fun originalQualityBoundariesArePreserved() {
        for (mean in listOf(0.0, 41.999, 42.0, 135.0, 228.0, 228.001, 255.0))
            for (variance in listOf(0.0, 169.999, 170.0, 171.0, 16256.25))
                for (delta in listOf(0.0, 14.999, 15.0, 15.001, 255.0)) {
                    val expected = mean in 42.0..228.0 && variance >= 170 && delta <= 15
                    check((GuideImageQuality.measure(mean,variance,delta)==GuideImageQuality.USABLE)==expected)
                }
    }
    @Test fun nonfiniteEvidenceNeverConfirms() {
        for (bad in listOf(Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY)) {
            for (v in listOf(Triple(bad,200.0,0.0),Triple(100.0,bad,0.0),Triple(100.0,200.0,bad))) {
                val quality=GuideImageQuality.measure(v.first,v.second,v.third)
                check(quality==GuideImageQuality.UNAVAILABLE)
                check(GuideQuality.from(quality,true,true,true)==GuideQuality.UNKNOWN)
            }
        }
    }
    @Test fun stableGeometryNotBrightnessIsRequiredForConfirmedStillness() {
        for (image in GuideImageQuality.values()) for (candidate in listOf(false,true))
            for (projection in listOf(false,true)) for (stable in listOf(false,true)) {
                val result=GuideQuality.from(image,candidate,projection,stable)
                val expected=image==GuideImageQuality.USABLE && stable
                check((result.stillness==GuideSignal.CONFIRMED)==expected)
                check((result.sight==GuideSignal.CONFIRMED)==expected)
                check((result.perspective==GuideSignal.CONFIRMED)==(expected || image==GuideImageQuality.USABLE && projection))
                check((result.light==GuideSignal.CONFIRMED)==(image==GuideImageQuality.USABLE))
            }
    }
    @Test fun namedImageFaultsAreDistinct() {
        check(GuideImageQuality.measure(41.0,200.0,0.0)==GuideImageQuality.DARK)
        check(GuideImageQuality.measure(229.0,200.0,0.0)==GuideImageQuality.BRIGHT)
        check(GuideImageQuality.measure(100.0,169.0,0.0)==GuideImageQuality.LOW_DETAIL)
        check(GuideImageQuality.measure(100.0,200.0,16.0)==GuideImageQuality.BRIGHTNESS_CHANGE)
        check(GuideQuality.from(GuideImageQuality.DARK,true,true,false).light==GuideSignal.ISSUE)
        check(GuideQuality.from(GuideImageQuality.BRIGHTNESS_CHANGE,true,true,false).stillness==GuideSignal.CHECK)
        val searching = GuideQuality.from(GuideImageQuality.USABLE,false,false,false)
        check(searching.stillness==GuideSignal.CHECK)
        check(searching.perspective==GuideSignal.CHECK)
    }
}
