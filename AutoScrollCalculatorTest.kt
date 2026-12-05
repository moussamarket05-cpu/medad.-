package com.medad.reader

import com.medad.reader.autoscroll.AutoScrollCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoScrollCalculatorTest {
    @Test
    fun internalCalibrationUnitIsFivePages() {
        assertEquals(5, AutoScrollCalculator.INTERNAL_CALIBRATION_PAGES)
    }

    @Test
    fun computesExactVelocityForFiveMeasuredPages() {
        val fivePageHeightPx = 6000f
        val durationSeconds = 120
        val velocity = AutoScrollCalculator.computeTargetVelocityPxPerSec(
            measuredHeightPx = fivePageHeightPx,
            measuredPageCount = 5,
            durationSeconds = durationSeconds
        )
        assertEquals(50f, velocity, 0.01f)
    }

    @Test
    fun scalesProportionallyWhenFewerThanFivePagesMeasured() {
        // 2 pages = 2400px -> 1200px/page -> 5-page equivalent = 6000px
        val velocity = AutoScrollCalculator.computeTargetVelocityPxPerSec(
            measuredHeightPx = 2400f,
            measuredPageCount = 2,
            durationSeconds = 120
        )
        assertEquals(50f, velocity, 0.01f)
    }

    @Test
    fun smoothVelocityMovesGraduallyWithoutSuddenJumps() {
        val smoothed = AutoScrollCalculator.smoothVelocity(currentPxPerSec = 40f, targetPxPerSec = 100f, alpha = 0.2f)
        assertEquals(52f, smoothed, 0.01f)
        assertTrue(smoothed > 40f && smoothed < 100f)
    }

    @Test
    fun returnsZeroForInvalidInputs() {
        assertEquals(0f, AutoScrollCalculator.computeTargetVelocityPxPerSec(0f, 5, 60), 0.01f)
        assertEquals(0f, AutoScrollCalculator.computeTargetVelocityPxPerSec(1000f, 0, 60), 0.01f)
        assertEquals(0f, AutoScrollCalculator.computeTargetVelocityPxPerSec(1000f, 5, 0), 0.01f)
    }
}
