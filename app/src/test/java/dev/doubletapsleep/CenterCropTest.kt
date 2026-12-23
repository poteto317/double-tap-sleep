package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Test

class CenterCropTest {

    @Test
    fun sameSizeIsUnchanged() {
        assertEquals(CropTransform(1f, 0f, 0f), centerCrop(1080, 2400, 1080, 2400))
    }

    @Test
    fun wideImageIsCroppedHorizontally() {
        assertEquals(CropTransform(2f, -500f, 0f), centerCrop(1000, 1000, 1000, 2000))
    }

    @Test
    fun tallImageIsCroppedVertically() {
        assertEquals(CropTransform(1f, 0f, -500f), centerCrop(1000, 2000, 1000, 1000))
    }
}
