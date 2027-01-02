package dev.doubletapsleep

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubleTapDetectorTest {

    private val detector = DoubleTapDetector(timeoutMs = 300, slopPx = 100)

    @Test
    fun singleTapIsNotDoubleTap() {
        assertFalse(detector.onTap(500, 800, 1_000))
    }

    @Test
    fun secondTapWithinTimeoutAndSlopIsDoubleTap() {
        detector.onTap(500, 800, 1_000)
        assertTrue(detector.onTap(520, 810, 1_200))
    }

    @Test
    fun limitsAreInclusive() {
        detector.onTap(500, 800, 1_000)
        assertTrue(detector.onTap(600, 800, 1_300))
    }

    @Test
    fun lateSecondTapBecomesNewFirstTap() {
        detector.onTap(500, 800, 1_000)
        assertFalse(detector.onTap(500, 800, 1_301))
        assertTrue(detector.onTap(500, 800, 1_500))
    }

    @Test
    fun distantSecondTapBecomesNewFirstTap() {
        detector.onTap(500, 800, 1_000)
        assertFalse(detector.onTap(601, 800, 1_100))
        assertTrue(detector.onTap(601, 800, 1_200))
    }

    @Test
    fun distanceIsMeasuredDiagonally() {
        detector.onTap(500, 800, 1_000)
        assertFalse(detector.onTap(580, 880, 1_100))
    }

    @Test
    fun resetKeepsTapsBeforeAndAfterAChangeSeparate() {
        detector.onTap(500, 800, 1_000)
        detector.reset()
        assertFalse(detector.onTap(500, 800, 1_100))
        assertTrue(detector.onTap(500, 800, 1_200))
    }

    @Test
    fun tripleTapFiresOnlyOnce() {
        detector.onTap(500, 800, 1_000)
        assertTrue(detector.onTap(500, 800, 1_100))
        assertFalse(detector.onTap(500, 800, 1_200))
    }
}
