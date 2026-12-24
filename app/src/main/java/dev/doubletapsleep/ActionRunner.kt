package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.widget.Toast

/** 選ばれた動作を実行する。メインスレッドから呼ぶ。 */
class ActionRunner(private val context: Context) {

    private val store = ActionStore(context)

    fun run() {
        val action = store.action
        Log.d(TAG, "double tap action=${action.key}")
        when (action) {
            DoubleTapAction.SLEEP -> global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            DoubleTapAction.SCREENSHOT -> global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            DoubleTapAction.FLASHLIGHT -> toggleFlashlight()
            DoubleTapAction.LAUNCH_APP -> launchApp()
            DoubleTapAction.CAMERA -> open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            DoubleTapAction.ASSISTANT -> open(
                Intent(context, AssistActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
            DoubleTapAction.VOLUME_PANEL -> showVolumePanel()
            DoubleTapAction.AUTO_ROTATE -> toggleAutoRotate()
            DoubleTapAction.TETHERING -> toggleTethering()
        }
    }

    private fun global(id: Int) {
        if (!LockAccessibilityService.perform(id)) show(R.string.need_accessibility)
    }

    private fun launchApp() {
        val app = store.app ?: return show(R.string.app_not_selected)
        open(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app)
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
    }

    // OSは裏側のアプリが画面を開くことを制限するが、有効なユーザー補助サービスを持つアプリは対象外。
    // 制限されたときは例外が出ずに何も起きないため、先に有効かどうかを確かめる。
    private fun open(intent: Intent) {
        if (!LockAccessibilityService.isConnected) return show(R.string.need_accessibility)
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            show(R.string.cannot_open)
        } catch (e: SecurityException) {
            show(R.string.cannot_open)
        }
    }

    private fun showVolumePanel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            open(Intent(Settings.Panel.ACTION_VOLUME))
        } else {
            context.getSystemService(AudioManager::class.java).adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI,
            )
        }
    }

    private fun toggleAutoRotate() {
        if (!Settings.System.canWrite(context)) return show(R.string.need_write_settings)
        val resolver = context.contentResolver
        val enable = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 0
        if (!enable) {
            // 固定後に、以前の固定で使われた向きへ回らないよう、今の向きを保存する。
            val display = context.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY)
            Settings.System.putInt(resolver, Settings.System.USER_ROTATION, display.rotation)
        }
        Settings.System.putInt(
            resolver,
            Settings.System.ACCELEROMETER_ROTATION,
            if (enable) 1 else 0,
        )
        show(if (enable) R.string.auto_rotate_on else R.string.auto_rotate_off)
    }

    /** 点灯状態は登録直後のコールバックでしか分からないため、1回だけ受け取って反転する。 */
    private fun toggleFlashlight() {
        val manager = context.getSystemService(CameraManager::class.java)
        val target = try {
            manager.cameraIdList.firstOrNull { id ->
                val info = manager.getCameraCharacteristics(id)
                info[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true &&
                    info[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (e: CameraAccessException) {
            null
        } ?: return show(R.string.flashlight_unavailable)

        val callback = object : CameraManager.TorchCallback() {
            private var done = false

            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId != target || !finish()) return
                try {
                    manager.setTorchMode(target, !enabled)
                } catch (e: CameraAccessException) {
                    show(R.string.flashlight_unavailable)
                }
            }

            override fun onTorchModeUnavailable(cameraId: String) {
                if (cameraId == target && finish()) show(R.string.flashlight_unavailable)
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

    private fun toggleTethering() {
        val started = LockAccessibilityService.toggleTethering { enabled ->
            show(
                when (enabled) {
                    true -> R.string.tethering_on
                    false -> R.string.tethering_off
                    null -> R.string.tethering_failed
                },
            )
        }
        if (!started) show(R.string.need_accessibility)
    }

    private fun show(message: Int) {
        if (!LockAccessibilityService.showMessage(message)) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
    }
}
