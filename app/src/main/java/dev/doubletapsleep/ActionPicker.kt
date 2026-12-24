package dev.doubletapsleep

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlin.concurrent.thread

/** ダブルタップの動作と、起動するアプリを選ぶダイアログ。選び終わると [onChanged] を呼ぶ。 */
class ActionPicker(private val activity: Activity, private val onChanged: () -> Unit) {

    private val store = ActionStore(activity)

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
        return "$label（${appLabel(store.app) ?: activity.getString(R.string.app_missing)}）"
    }

    private fun select(action: DoubleTapAction) {
        // アプリ起動は、アプリを選び終わるまで保存しない。
        if (action == DoubleTapAction.LAUNCH_APP) return loadApps()
        save(action)
        if (action == DoubleTapAction.AUTO_ROTATE && !Settings.System.canWrite(activity)) {
            requestWriteSettings()
        }
    }

    private fun save(action: DoubleTapAction) {
        store.action = action
        onChanged()
        // Android 13以上では、通知が許可されていないと、ユーザー補助が無効なときの案内（トースト）をOSが表示しない。
        if (action != DoubleTapAction.SLEEP && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
    }

    private fun requestWriteSettings() {
        AlertDialog.Builder(activity)
            .setMessage(R.string.write_settings_help)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                val uri = Uri.fromParts("package", activity.packageName, null)
                activity.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, uri))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // アプリ名の取得はアプリの数だけ時間がかかるので、別スレッドで行う。
    private fun loadApps() {
        val packages = activity.packageManager
        thread {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packages.queryIntentActivities(launcher, 0)
                .map {
                    val info = it.activityInfo
                    it.loadLabel(packages).toString() to ComponentName(info.packageName, info.name)
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first })
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) showApps(apps)
            }
        }
    }

    private fun showApps(apps: List<Pair<String, ComponentName>>) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.pick_app)
            .setItems(apps.map { it.first }.toTypedArray()) { _, index ->
                store.app = apps[index].second
                save(DoubleTapAction.LAUNCH_APP)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun appLabel(app: ComponentName?): String? {
        if (app == null) return null
        val packages = activity.packageManager
        return try {
            packages.getActivityInfo(app, 0).loadLabel(packages).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
}
