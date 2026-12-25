package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecodeSizeTest {

    @Test
    fun largeImageIsShrunkToCoverScreen() {
        assertEquals(2000 to 2000, decodeSize(3000, 3000, 1000, 2000))
    }

    @Test
    fun smallImageKeepsItsSize() {
        assertEquals(600 to 800, decodeSize(600, 800, 1080, 2340))
    }

    @Test
    fun shrunkImageIsNeverSmallerThanScreen() {
        for (width in 1080..3200 step 7) {
            val (w, h) = decodeSize(width, 3200, 1080, 2340)
            assertTrue("$width -> $w x $h", w >= 1080 && h >= 2340)
        }
    }
}
