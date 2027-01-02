package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoSizeTest {
    @Test
    fun largestSupportedSizeFitsFullHdInBothDimensions() {
        val sizes = listOf(
            VideoSize(3840, 2160), VideoSize(1920, 1080), VideoSize(1920, 1440), VideoSize(1280, 720),
        )
        assertEquals(VideoSize(1920, 1080), selectVideoSize(sizes))
    }

    @Test
    fun lowerResolutionsUseProportionallyLowerBitrate() {
        val hd = VideoSize(1280, 720)
        assertEquals(hd, selectVideoSize(listOf(VideoSize(640, 480), hd)))
        assertEquals(5_529_600, hd.bitRate)
    }

    @Test
    fun noUsableOutputSize() {
        assertNull(selectVideoSize(emptyList()))
        assertNull(selectVideoSize(listOf(VideoSize(2560, 1080), VideoSize(1600, 1200))))
    }
}
