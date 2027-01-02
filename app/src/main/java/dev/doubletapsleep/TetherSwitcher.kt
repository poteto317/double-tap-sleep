package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Wi-Fiテザリングを切り替える。
 *
 * 一般のアプリに切り替え用のAPIは許可されていないため、設定アプリのテザリング画面を開き、
 * ユーザー補助でスイッチを押してからホームへ戻る。その間は [ScreenCover] で設定画面を隠す。
 * 設定画面を読み取るのは、この処理の間だけで、読み取りは [TetherScreen] が行う。
 */
class TetherSwitcher(private val service: AccessibilityService) {

    private val handler = Handler(Looper.getMainLooper())
    private val cover = ScreenCover(service)
    private val screen = TetherScreen(service)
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
        if (!service.tryStartActivity(intent)) return finish(null)
        waitFor(OPEN_TIMEOUT_MS, { screen.findSwitch()?.takeIf { it.isEnabled } }) { switch ->
            if (switch == null) return@waitFor finish(null)
            val target = !switch.isChecked
            if (!screen.click(switch)) return@waitFor finish(null)
            waitFor(SWITCH_TIMEOUT_MS, { screen.findSwitch()?.takeIf { it.isChecked == target } }) {
                finish(if (it != null) target else null)
            }
        }
    }

    /** 設定画面が消え、ホームへ戻る動きが終わってから、重ねた画面を外す。 */
    private fun goHome(then: () -> Unit) {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        waitFor(HOME_TIMEOUT_MS, { true.takeIf { screen.hasLeft() } }) {
            handler.postDelayed({
                cover.hide()
                running = false
                then()
            }, HOME_ANIMATION_MS)
        }
    }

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
        const val POLL_MS = 100L
        const val OPEN_TIMEOUT_MS = 4_000L
        const val SWITCH_TIMEOUT_MS = 8_000L
        const val HOME_TIMEOUT_MS = 2_000L
        const val HOME_ANIMATION_MS = 500L
    }
}
