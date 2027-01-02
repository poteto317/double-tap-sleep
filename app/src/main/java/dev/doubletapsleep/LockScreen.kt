package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo

internal const val SYSTEM_UI_PACKAGE = "com.android.systemui"

/** 前面の画面が、PINや文字を入力中ではないロック画面かを調べる。部品の文字は読まない。 */
internal class LockScreen(private val service: AccessibilityService) {

    /** 画面や部品を読めないときは、入力中かもしれないので false。 */
    fun isShowing(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        return root.packageName == SYSTEM_UI_PACKAGE && hasNoInput(root)
    }

    // Pixelでは入力中でも isVisibleToUser が false なので、見えているかどうかは条件にしない。
    private fun hasNoInput(node: AccessibilityNodeInfo): Boolean {
        // 通知への返信欄も入力とみなす。キーボードを続けて押しても、触れた時刻だけが届く。
        if (node.isPassword || node.isEditable) return false
        if (isCredentialInputId(node.viewIdResourceName)) return false
        return (0 until node.childCount).all { index ->
            node.getChild(index)?.let(::hasNoInput) ?: false
        }
    }
}

// 従来のロック画面と Compose で作られたロック画面の、PIN・パスワード・パターンの入力部品。
private val CREDENTIAL_INPUT_IDS =
    listOf("bouncer", "pinentry", "passwordentry", "lockpattern", "keyguard_security")

internal fun isCredentialInputId(id: String?): Boolean =
    id != null && CREDENTIAL_INPUT_IDS.any { id.contains(it, ignoreCase = true) }
