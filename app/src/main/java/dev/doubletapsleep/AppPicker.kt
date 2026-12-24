package dev.doubletapsleep

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import kotlin.concurrent.thread

/** 端末のアプリ一覧から1つを選ぶダイアログ。選ばれたら [onPicked] を呼ぶ。 */
class AppPicker(private val activity: Activity, private val onPicked: (ComponentName) -> Unit) {

    private val packages = activity.packageManager

    // アプリ名の取得はアプリの数だけ時間がかかるので、別スレッドで行う。
    fun show() {
        thread {
            val apps = loadApps()
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) showDialog(apps)
            }
        }
    }

    /** アプリの表示名。削除されていれば null。 */
    fun labelOf(app: ComponentName): String? = try {
        packages.getActivityInfo(app, 0).loadLabel(packages).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    private fun loadApps(): List<Pair<String, ComponentName>> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packages.queryIntentActivities(launcher, 0)
            .map {
                val info = it.activityInfo
                it.loadLabel(packages).toString() to ComponentName(info.packageName, info.name)
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first })
    }

    private fun showDialog(apps: List<Pair<String, ComponentName>>) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.pick_app)
            .setItems(apps.map { it.first }.toTypedArray()) { _, index -> onPicked(apps[index].second) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
