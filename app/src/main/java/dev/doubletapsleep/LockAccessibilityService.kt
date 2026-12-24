package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/** 画面ロックだけを行う。イベントの購読も画面内容の取得もしない。 */
class LockAccessibilityService : AccessibilityService() {

    private val message by lazy { MessageOverlay(this) }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (instance == this) {
            message.hide()
        }
        instance = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        // 壁紙サービスと同じプロセス・メインスレッドからだけ触る。
        private var instance: LockAccessibilityService? = null

        /** 画面をロックする。サービスが無効、またはOSが拒否したら false。 */
        fun lockScreen(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false

        /** 画面下に文を表示する。サービスが無効なら false。 */
        fun showMessage(message: Int): Boolean {
            val service = instance ?: return false
            service.message.show(message)
            return true
        }
    }
}
