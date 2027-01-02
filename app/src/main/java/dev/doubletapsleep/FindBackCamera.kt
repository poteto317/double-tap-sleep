package dev.doubletapsleep

import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log

/** 背面カメラのうち、[accepts] を満たす最初のもののID。無い、または調べられなければ null。 */
fun CameraManager.findBackCamera(
    accepts: (CameraCharacteristics) -> Boolean = { true },
): String? = try {
    cameraIdList.firstOrNull { id ->
        val info = getCameraCharacteristics(id)
        info[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK && accepts(info)
    }
} catch (e: CameraAccessException) {
    Log.w(LOG_TAG, "cannot read cameras", e)
    null
} catch (e: IllegalArgumentException) {
    // 調べている間にカメラが外れると、そのIDは使えない値として拒まれる。
    Log.w(LOG_TAG, "cannot read cameras", e)
    null
}
