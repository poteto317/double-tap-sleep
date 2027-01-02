package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * ロック画面のダブルタップで画面を消す。メインスレッドから呼ぶ。
 *
 * OSはロック中、壁紙にタッチを渡さない。代わりに、画面に触れた時刻だけを [LockScreenTouchSensor] から受け取る。
 * 位置は分からないので、少し待ち、部品が押されておらず入力画面でもないことを確かめてから消す。
 */
internal class LockScreenSleeper(private val service: AccessibilityService) {

    private val keyguard = service.getSystemService(KeyguardManager::class.java)
    private val power = service.getSystemService(PowerManager::class.java)
    private val screen = LockScreen(service)
    private val handler = Handler(Looper.getMainLooper())
    private val confirm = Runnable(::sleepIfLockScreen)
    private val judge = LockScreenTapJudge(
        // PINを打ち終えると、待つ間に入力画面が閉じることがある。触れた時点でも入力画面でないかを調べる。
        startWaiting = { if (screen.isShowing()) handler.postDelayed(confirm, CONFIRM_MS) },
        stopWaiting = { handler.removeCallbacks(confirm) },
    )

    // 消灯中のタッチを数えると、ダブルタップで点けた画面をすぐに消してしまう。
    private val sensor = LockScreenTouchSensor(service) { if (isLockedAndOn()) judge.onTouch(it) }
    private var started = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    judge.cancel()
                    watch()
                }
                Intent.ACTION_SCREEN_ON -> if (keyguard.isKeyguardLocked) watch() else unwatch()
                Intent.ACTION_USER_PRESENT -> unwatch()
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        service.registerReceiver(receiver, filter)
        if (!power.isInteractive || keyguard.isKeyguardLocked) watch()
    }

    fun stop() {
        if (!started) return
        started = false
        service.unregisterReceiver(receiver)
        unwatch()
    }

    /** ロック画面の部品が押されたら、そのタッチは数えない。 */
    fun onEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) judge.cancel()
    }

    private fun watch() {
        if (sensor.isShowing || !sensor.show()) return
        subscribe(AccessibilityEvent.TYPE_VIEW_CLICKED, arrayOf(SYSTEM_UI_PACKAGE))
    }

    private fun unwatch() {
        judge.cancel()
        if (!sensor.isShowing) return
        sensor.hide()
        subscribe(0, null)
    }

    private fun subscribe(types: Int, packages: Array<String>?) {
        // 切断された後は null になる。
        val info = service.serviceInfo ?: return
        info.eventTypes = types
        info.packageNames = packages
        service.serviceInfo = info
    }

    private fun isLockedAndOn() = power.isInteractive && keyguard.isKeyguardLocked

    private fun sleepIfLockScreen() {
        if (!isLockedAndOn() || !screen.isShowing()) return
        Log.d(LOG_TAG, "lock screen double tap")
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) {
            service.showMessage(R.string.action_failed)
        }
    }

    private companion object {
        /** 2回目に指が離れて「押した」通知が届くか、入力画面が開き始めるまで待つ時間。 */
        const val CONFIRM_MS = 250L
    }
}
