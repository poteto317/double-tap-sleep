package dev.doubletapsleep

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** ダブルタップの動作を選ぶダイアログ。選び終わると [onChanged] を呼ぶ。 */
class ActionPicker(private val activity: Activity, private val onChanged: () -> Unit) {

    private val store = ActionStore(activity)
    private val appPicker = AppPicker(activity) { app ->
        store.app = app
        save(DoubleTapAction.LAUNCH_APP)
    }

    fun show() {
        val actions = DoubleTapAction.entries
        val labels = actions.map { activity.getString(it.label) }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle(R.string.pick_action)
            .setSingleChoiceItems(labels, actions.indexOf(store.action)) { dialog, index ->
                dialog.dismiss()
                select(actions[index])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** 今の設定の表示名。アプリ起動ならアプリ名も付ける。 */
    fun currentLabel(): String {
        val action = store.action
        val label = activity.getString(action.label)
        if (action != DoubleTapAction.LAUNCH_APP) return label
        val app = store.app?.let(appPicker::labelOf) ?: activity.getString(R.string.app_none)
        return "$label（$app）"
    }

    private fun select(action: DoubleTapAction) {
        // アプリ起動は、アプリを選び終わるまで保存しない。
        if (action == DoubleTapAction.LAUNCH_APP) return appPicker.show()
        save(action)
        if (action == DoubleTapAction.AUTO_ROTATE && !AutoRotate(activity).isPermitted) {
            requestWriteSettings()
        }
    }

    private fun save(action: DoubleTapAction) {
        store.action = action
        onChanged()
        requestPermissions(action)
    }

    // 続けて2回求めると後の要求をOSが捨てるため、まとめて1回で求める。
    private fun requestPermissions(action: DoubleTapAction) {
        val permissions = buildList {
            // 録画中の通知に加え、重ね表示を使えないときの短い文（トースト）にも必要。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (action == DoubleTapAction.TAKE_PHOTO) addAll(CapturePermission.PHOTO.names)
            if (action == DoubleTapAction.RECORD_VIDEO) addAll(CapturePermission.VIDEO.names)
        }
        if (permissions.isNotEmpty()) activity.requestPermissions(permissions.toTypedArray(), 0)
    }

    private fun requestWriteSettings() {
        AlertDialog.Builder(activity)
            .setMessage(R.string.write_settings_help)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                val uri = Uri.fromParts("package", activity.packageName, null)
                activity.startActivityOrNotify(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, uri))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
