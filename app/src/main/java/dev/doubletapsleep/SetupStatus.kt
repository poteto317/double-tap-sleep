package dev.doubletapsleep

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** ダブルタップでスリープするために必要な2つの設定の状態。 */
data class SetupStatus(val wallpaperActive: Boolean, val accessibilityEnabled: Boolean) {

    companion object {
        fun read(context: Context): SetupStatus = SetupStatus(
            wallpaperActive = isWallpaperActive(context),
            accessibilityEnabled = isAccessibilityEnabled(context),
        )

        private fun isWallpaperActive(context: Context): Boolean {
            val current = WallpaperManager.getInstance(context).wallpaperInfo ?: return false
            return current.component == ComponentName(context, TapWallpaperService::class.java)
        }

        // AccessibilityManager の一覧は接続済みのサービスしか含まず、有効にした直後は
        // 「無効」に見える。そのため、ユーザーの設定値を直接読む。
        private fun isAccessibilityEnabled(context: Context): Boolean {
            val target = ComponentName(context, LockAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == target }
        }
    }
}
