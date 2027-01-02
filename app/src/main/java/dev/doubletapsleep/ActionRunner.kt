package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log

/** 選ばれた動作を実行する。メインスレッドから呼ぶ。 */
class ActionRunner(private val context: Context) {

    private val store = ActionStore(context)
    private val flashlight = Flashlight(context)
    private val autoRotate = AutoRotate(context)

    val videoSelected: Boolean get() = store.action == DoubleTapAction.RECORD_VIDEO

    fun run(videoTapConfirmed: Boolean, videoAtFirstTap: String?) {
        // 録画中に設定を変えたりユーザー補助を無効にしたりしても、次のダブルタップで止められる。
        if (VideoService.requests.stopOnDoubleTap(videoAtFirstTap)) return
        val action = store.action
        if (action == DoubleTapAction.RECORD_VIDEO && !videoTapConfirmed) return
        Log.d(LOG_TAG, "double tap action=${action.key}")
        when (action) {
            DoubleTapAction.SLEEP -> global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            DoubleTapAction.SCREENSHOT -> global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            DoubleTapAction.FLASHLIGHT -> flashlight.toggle { show(R.string.flashlight_unavailable) }
            DoubleTapAction.LAUNCH_APP -> launchApp()
            DoubleTapAction.CAMERA -> open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            DoubleTapAction.TAKE_PHOTO -> takePhoto()
            DoubleTapAction.RECORD_VIDEO -> recordVideo()
            DoubleTapAction.ASSISTANT -> openTransparent(AssistActivity::class.java)
            DoubleTapAction.VOLUME_PANEL -> showVolumePanel()
            DoubleTapAction.AUTO_ROTATE -> toggleAutoRotate()
            DoubleTapAction.TETHERING -> toggleTethering()
        }
    }

    private fun global(id: Int) {
        if (!LockAccessibilityService.isConnected) return show(R.string.need_accessibility)
        if (!LockAccessibilityService.perform(id)) show(R.string.action_failed)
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

    private fun takePhoto() {
        if (!CapturePermission.PHOTO.isGranted(context)) return show(R.string.need_photo_permission)
        openTransparent(PhotoActivity::class.java)
    }

    private fun recordVideo() {
        if (!CapturePermission.VIDEO.isGranted(context)) return show(R.string.need_video_permission)
        if (!LockAccessibilityService.isConnected) return show(R.string.need_accessibility)
        VideoActivity.launch(context, ::tryOpenTransparent)
    }

    private fun openTransparent(activity: Class<out Activity>) {
        if (!LockAccessibilityService.isConnected) return show(R.string.need_accessibility)
        if (!tryOpenTransparent(Intent(context, activity))) show(R.string.cannot_open)
    }

    /** ホーム画面を見せたまま処理を行う、自分のアプリの透明な画面を開く。 */
    private fun tryOpenTransparent(intent: Intent) = context.tryStartActivity(
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION,
        ),
    )

    // OSは裏側のアプリが画面を開くことを制限するが、有効なユーザー補助サービスを持つアプリは対象外。
    // 制限されたときは例外が出ずに何も起きないため、先に有効かどうかを確かめる。
    private fun open(intent: Intent) {
        if (!LockAccessibilityService.isConnected) return show(R.string.need_accessibility)
        if (!context.tryStartActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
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

    private fun show(message: Int) = context.showMessage(message)
}
