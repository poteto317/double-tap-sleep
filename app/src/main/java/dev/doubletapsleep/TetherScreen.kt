package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo

/** 設定アプリのテザリング画面を読み取り、スイッチを押す。 */
class TetherScreen(private val service: AccessibilityService) {

    /** 切り替えのスイッチ。設定アプリが前面に無い、または見つからなければ null。 */
    fun findSwitch(): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        if (root.packageName != SETTINGS_PACKAGE) return null
        return SWITCH_IDS.firstNotNullOfOrNull {
            root.findAccessibilityNodeInfosByViewId(it).firstOrNull()
        }
    }

    /** スイッチ自体は押せず、それを囲む行が押せる端末があるため、押せる親まで遡る。 */
    fun click(switch: AccessibilityNodeInfo): Boolean =
        generateSequence(switch) { it.parent }
            .firstOrNull { it.isClickable }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false

    /** 設定アプリから別の画面へ移ったか。前面の画面が分からない間は false。 */
    fun hasLeft(): Boolean {
        val current = service.rootInActiveWindow?.packageName ?: return false
        return current != SETTINGS_PACKAGE
    }

    private companion object {
        const val SETTINGS_PACKAGE = "com.android.settings"
        val SWITCH_IDS = listOf("android:id/switch_widget", "com.android.settings:id/switch_widget")
    }
}
