package dev.doubletapsleep

import android.hardware.camera2.CameraMetadata.CONTROL_AE_STATE_CONVERGED
import android.hardware.camera2.CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED
import android.hardware.camera2.CameraMetadata.CONTROL_AE_STATE_SEARCHING
import android.hardware.camera2.CameraMetadata.CONTROL_AF_STATE_INACTIVE
import android.hardware.camera2.CameraMetadata.CONTROL_AF_STATE_PASSIVE_FOCUSED
import android.hardware.camera2.CameraMetadata.CONTROL_AF_STATE_PASSIVE_SCAN
import android.hardware.camera2.CameraMetadata.CONTROL_AF_STATE_PASSIVE_UNFOCUSED
import android.hardware.camera2.CameraMetadata.CONTROL_AWB_STATE_CONVERGED
import android.hardware.camera2.CameraMetadata.CONTROL_AWB_STATE_SEARCHING
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsReadyToShootTest {

    private fun isReady(
        hasAutofocus: Boolean = true,
        af: Int? = CONTROL_AF_STATE_PASSIVE_FOCUSED,
        ae: Int? = CONTROL_AE_STATE_CONVERGED,
        awb: Int? = CONTROL_AWB_STATE_CONVERGED,
    ) = isReadyToShoot(hasAutofocus, af, ae, awb)

    @Test
    fun readyWhenEverythingIsSettled() {
        assertTrue(isReady())
    }

    @Test
    fun waitsUntilFocused() {
        assertFalse(isReady(af = CONTROL_AF_STATE_INACTIVE))
        assertFalse(isReady(af = CONTROL_AF_STATE_PASSIVE_SCAN))
        assertFalse(isReady(af = CONTROL_AF_STATE_PASSIVE_UNFOCUSED))
    }

    @Test
    fun waitsUntilBrightnessAndColorSettle() {
        assertFalse(isReady(ae = CONTROL_AE_STATE_SEARCHING))
        assertFalse(isReady(awb = CONTROL_AWB_STATE_SEARCHING))
    }

    /** フラッシュは使わないので、暗くても、明るさが決まっていれば撮影する。 */
    @Test
    fun darkSceneIsReadyWithoutFlash() {
        assertTrue(isReady(ae = CONTROL_AE_STATE_FLASH_REQUIRED))
    }

    @Test
    fun cameraWithoutAutofocusDoesNotWaitForFocus() {
        assertTrue(isReady(hasAutofocus = false, af = CONTROL_AF_STATE_INACTIVE))
    }

    @Test
    fun unreportedStatesAreNotWaitedFor() {
        assertTrue(isReady(af = null, ae = null, awb = null))
    }
}
