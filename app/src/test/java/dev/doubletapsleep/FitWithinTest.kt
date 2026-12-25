package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Test

class FitWithinTest {

    @Test
    fun imageWithinLimitKeepsItsSize() {
        assertEquals(3200 to 100, fitWithin(3200, 100, 3200))
    }

    @Test
    fun longSideIsShrunkToLimit() {
        assertEquals(3200 to 1600, fitWithin(6400, 3200, 3200))
        assertEquals(1600 to 3200, fitWithin(3200, 6400, 3200))
    }

    @Test
    fun shortSideIsAtLeastOnePixel() {
        assertEquals(3200 to 1, fitWithin(32000, 1, 3200))
    }
}
