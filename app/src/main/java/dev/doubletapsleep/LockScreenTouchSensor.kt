package dev.doubletapsleep

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/**
 * 画面のどこかに触れられた時刻を、1×1の重ね表示で受け取る。触れた位置は OS から渡されない。
 * 重ね表示は押せないので、タッチは下の画面にそのまま届く。
 */
internal class LockScreenTouchSensor(
    private val context: Context,
    private val onTouch: (timeMs: Long) -> Unit,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    val isShowing: Boolean get() = view != null

    /** OSが重ね表示を受け付けなければ false。 */
    fun show(): Boolean {
        if (isShowing) return true
        val sensor = SensorView(context)
        val params = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        if (!windows.tryAddView(sensor, params)) return false
        view = sensor
        return true
    }

    fun hide() {
        view?.let(windows::removeView)
        view = null
    }

    private inner class SensorView(context: Context) : View(context) {
        // 押される部品ではないので、読み上げからの操作に備えた performClick は要らない。
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) onTouch(event.eventTime)
            return false
        }
    }
}
