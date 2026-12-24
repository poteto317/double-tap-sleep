package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * 画面ロックなどOSが用意した操作と、テザリングの切り替えを行う。
 * イベントは購読しない。画面の内容は [TetherSwitcher] の処理中だけ読む。
 */
class LockAccessibilityService : AccessibilityService() {

    private val message by lazy { MessageOverlay(this) }
    private val tether by lazy { TetherSwitcher(this) }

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
            tether.cancel()
        }
        instance = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        // 壁紙サービスと同じプロセス・メインスレッドからだけ触る。
        private var instance: LockAccessibilityService? = null

        val isConnected: Boolean get() = instance != null

        /** GLOBAL_ACTION_* を実行する。サービスが無効、またはOSが拒否したら false。 */
        fun perform(action: Int): Boolean = instance?.performGlobalAction(action) ?: false

        /** 画面下に文を表示する。サービスが無効なら false。 */
        fun showMessage(message: Int): Boolean {
            val service = instance ?: return false
            service.message.show(message)
            return true
        }

        /** テザリングを切り替える。サービスが無効なら false。 */
        fun toggleTethering(onResult: (Boolean?) -> Unit): Boolean {
            val service = instance ?: return false
            service.tether.toggle(onResult)
            return true
        }
    }
}
