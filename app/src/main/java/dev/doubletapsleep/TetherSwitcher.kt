package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Wi-Fiテザリングを切り替える。
 *
 * 一般のアプリに切り替え用のAPIは許可されていないため、設定アプリのテザリング画面を開き、
 * ユーザー補助でスイッチを押してからホームへ戻る。その間は [ScreenCover] で設定画面を隠す。
 * 画面を読み取るのは、この処理の間だけ。
 */
class TetherSwitcher(private val service: AccessibilityService) {

    private val handler = Handler(Looper.getMainLooper())
    private val cover = ScreenCover(service)
    private var running = false

    /** 終わったら [onResult] に新しい状態を渡す。切り替えられなければ null を渡す。 */
    fun toggle(onResult: (Boolean?) -> Unit) {
        if (running) return
        running = true
        cover.show { openAndSwitch(onResult) }
    }

    /** サービスが止まるときに呼び、重ねた画面を残さない。 */
    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        cover.hide()
        running = false
    }

    private fun openAndSwitch(onResult: (Boolean?) -> Unit) {
        val finish = { state: Boolean? -> goHome { onResult(state) } }
        val intent = Intent(ACTION_WIFI_TETHER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            service.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            return finish(null)
        } catch (e: SecurityException) {
            return finish(null)
        }
        waitFor(OPEN_TIMEOUT_MS, { findSwitch()?.takeIf { it.isEnabled } }) { switch ->
            if (switch == null) return@waitFor finish(null)
            val target = !switch.isChecked
            if (!click(switch)) return@waitFor finish(null)
            waitFor(SWITCH_TIMEOUT_MS, { findSwitch()?.takeIf { it.isChecked == target } }) {
                finish(if (it != null) target else null)
            }
        }
    }

    /** 設定画面が消え、ホームへ戻る動きが終わってから、重ねた画面を外す。 */
    private fun goHome(then: () -> Unit) {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        val left = { service.rootInActiveWindow?.packageName?.takeIf { it != SETTINGS_PACKAGE } }
        waitFor(HOME_TIMEOUT_MS, left) {
            handler.postDelayed({
                cover.hide()
                running = false
                then()
            }, HOME_ANIMATION_MS)
        }
    }

    private fun findSwitch(): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        if (root.packageName != SETTINGS_PACKAGE) return null
        return SWITCH_IDS.firstNotNullOfOrNull {
            root.findAccessibilityNodeInfosByViewId(it).firstOrNull()
        }
    }

    /** スイッチ自体は押せず、それを囲む行が押せる端末があるため、押せる親まで遡る。 */
    private fun click(switch: AccessibilityNodeInfo): Boolean =
        generateSequence(switch) { it.parent }
            .firstOrNull { it.isClickable }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false

    /** [find] が値を返すまで繰り返す。時間切れなら null で [then] を呼ぶ。 */
    private fun <T : Any> waitFor(timeoutMs: Long, find: () -> T?, then: (T?) -> Unit) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        handler.postDelayed(object : Runnable {
            override fun run() {
                val found = find()
                if (found != null || SystemClock.uptimeMillis() >= deadline) return then(found)
                handler.postDelayed(this, POLL_MS)
            }
        }, POLL_MS)
    }

    private companion object {
        // Settings.ACTION_WIFI_TETHER_SETTINGS は公開APIではないため、値を直接使う。
        const val ACTION_WIFI_TETHER_SETTINGS = "com.android.settings.WIFI_TETHER_SETTINGS"
        const val SETTINGS_PACKAGE = "com.android.settings"
        val SWITCH_IDS = listOf("android:id/switch_widget", "com.android.settings:id/switch_widget")
        const val POLL_MS = 100L
        const val OPEN_TIMEOUT_MS = 4_000L
        const val SWITCH_TIMEOUT_MS = 8_000L
        const val HOME_TIMEOUT_MS = 2_000L
        const val HOME_ANIMATION_MS = 500L
    }
}
