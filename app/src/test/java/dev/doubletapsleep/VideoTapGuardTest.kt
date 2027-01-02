package dev.doubletapsleep

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoTapGuardTest {
    private val guard = VideoTapGuard(slopPx = 30)

    @Test
    fun matchingPressesConfirmOnlyTheSecondCommand() {
        guard.onDown(100, 100, 100L)
        assertFalse(guard.onTap(101, 102, 160L, paired = false))
        guard.onDown(110, 105, 200L)
        assertTrue(guard.onTap(110, 105, 260L, paired = true))
        assertFalse(guard.onTap(110, 105, 270L, paired = true))
    }

    @Test
    fun commandsAloneOrReusingOnePressCannotStartVideo() {
        guard.onTap(20, 20, 100L, paired = false)
        assertFalse(guard.onTap(20, 20, 200L, paired = true))
        guard.onDown(20, 20, 300L)
        guard.onTap(20, 20, 330L, paired = false)
        assertFalse(guard.onTap(20, 20, 400L, paired = true))
        guard.onTap(20, 20, 500L, paired = false)
        guard.onDown(20, 20, 550L)
        assertFalse(guard.onTap(20, 20, 560L, paired = true))
    }

    @Test
    fun ignoresDistantOrStaleTouchesAndResetsWhenHidden() {
        guard.onDown(20, 20, 100L)
        guard.onTap(20, 20, 130L, paired = false)
        guard.onDown(100, 100, 150L)
        assertFalse(guard.onTap(20, 20, 180L, paired = true))
        guard.onDown(20, 20, 200L)
        guard.onTap(20, 20, 2_000L, paired = false)
        guard.onDown(20, 20, 2_010L)
        assertFalse(guard.onTap(20, 20, 2_100L, paired = true))
        guard.onDown(20, 20, 2_200L)
        guard.onTap(20, 20, 2_210L, paired = false)
        guard.reset()
        guard.onDown(20, 20, 2_300L)
        assertFalse(guard.onTap(20, 20, 2_400L, paired = true))
    }
}
