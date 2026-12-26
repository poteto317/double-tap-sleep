package dev.doubletapsleep

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log

/** 背面カメラのライトを切り替える。 */
class Flashlight(context: Context) {

    private val manager = context.getSystemService(CameraManager::class.java)

    /**
     * 点灯と消灯を入れ替える。使えなければ [onUnavailable] を呼ぶ。
     * 点灯状態は登録直後のコールバックでしか分からないため、1回だけ受け取って反転する。
     */
    fun toggle(onUnavailable: () -> Unit) {
        val target = findCamera() ?: return onUnavailable()
        val callback = object : CameraManager.TorchCallback() {
            private var done = false

            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId != target || !finish()) return
                try {
                    manager.setTorchMode(target, !enabled)
                } catch (e: CameraAccessException) {
                    Log.w(LOG_TAG, "cannot switch torch", e)
                    onUnavailable()
                } catch (e: IllegalArgumentException) {
                    Log.w(LOG_TAG, "cannot switch torch", e)
                    onUnavailable()
                }
            }

            override fun onTorchModeUnavailable(cameraId: String) {
                if (cameraId == target && finish()) onUnavailable()
            }

            private fun finish(): Boolean {
                if (done) return false
                done = true
                manager.unregisterTorchCallback(this)
                return true
            }
        }
        manager.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
    }

    private fun findCamera(): String? = try {
        manager.cameraIdList.firstOrNull { id ->
            val info = manager.getCameraCharacteristics(id)
            info[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true &&
                info[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (e: CameraAccessException) {
        Log.w(LOG_TAG, "cannot read cameras", e)
        null
    } catch (e: IllegalArgumentException) {
        // 調べている間にカメラが外れると、そのIDは使えない値として拒まれる。
        Log.w(LOG_TAG, "cannot read cameras", e)
        null
    }
}
