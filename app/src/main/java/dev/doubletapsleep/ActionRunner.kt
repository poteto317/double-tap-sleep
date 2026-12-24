package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.widget.Toast

/** 選ばれた動作を実行する。メインスレッドから呼ぶ。 */
class ActionRunner(private val context: Context) {

    private val store = ActionStore(context)
    private val flashlight = Flashlight(context)
    private val autoRotate = AutoRotate(context)

    fun run() {
        val action = store.action
        Log.d(TAG, "double tap action=${action.key}")
        when (action) {
            DoubleTapAction.SLEEP -> global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            DoubleTapAction.SCREENSHOT -> global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            DoubleTapAction.FLASHLIGHT -> flashlight.toggle { show(R.string.flashlight_unavailable) }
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
        if (!autoRotate.isPermitted) return show(R.string.need_write_settings)
        show(if (autoRotate.toggle()) R.string.auto_rotate_on else R.string.auto_rotate_off)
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
