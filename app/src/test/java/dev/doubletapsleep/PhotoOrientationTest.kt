package dev.doubletapsleep

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Test

/** 背面カメラの多くは、端末の自然な向きに対して90度回して取り付けられている。 */
class PhotoOrientationTest {

    @Test
    fun deviceRotationIsAddedToSensorOrientation() {
        assertEquals(90, photoOrientation(90, 0))
        assertEquals(180, photoOrientation(90, 90))
        assertEquals(270, photoOrientation(90, 180))
        assertEquals(0, photoOrientation(90, 270))
    }

    @Test
    fun slightTiltKeepsNearestOrientation() {
        assertEquals(90, photoOrientation(90, 44))
        assertEquals(180, photoOrientation(90, 46))
        assertEquals(90, photoOrientation(90, 359))
    }

    @Test
    fun deviceTurnsOppositeToDisplay() {
        assertEquals(0, deviceDegreesOf(Surface.ROTATION_0))
        assertEquals(270, deviceDegreesOf(Surface.ROTATION_90))
        assertEquals(180, deviceDegreesOf(Surface.ROTATION_180))
        assertEquals(90, deviceDegreesOf(Surface.ROTATION_270))
    }
}
