package dev.doubletapsleep

import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import org.junit.Assert.assertEquals
import org.junit.Test

class CapturePermissionTest {
    @Test
    fun photosDoNotNeedTheMicrophone() {
        assertEquals(listOf(CAMERA), CapturePermission.PHOTO.namesFor(29))
        assertEquals(listOf(CAMERA, WRITE_EXTERNAL_STORAGE), CapturePermission.PHOTO.namesFor(28))
    }

    @Test
    fun videosNeedCameraAndMicrophoneEvenWhenNotificationsAreDisabled() {
        for (sdk in listOf(29, 32, 33, 37)) {
            assertEquals(listOf(CAMERA, RECORD_AUDIO), CapturePermission.VIDEO.namesFor(sdk))
        }
    }

    @Test
    fun android9AlsoNeedsStorageForVideos() {
        assertEquals(listOf(CAMERA, RECORD_AUDIO, WRITE_EXTERNAL_STORAGE), CapturePermission.VIDEO.namesFor(28))
    }
}
