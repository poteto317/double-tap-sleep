package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * 画面下に短い文を表示する。
 *
 * トーストは短時間に続けて出すとOSに破棄されるため、ユーザー補助の重ね表示を使う。
 * 続けて呼ばれたら、前の文を置き換える。
 */
class MessageOverlay(private val service: AccessibilityService) {

    private val windows = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: TextView? = null

    /** 表示できなければ false。 */
    fun show(message: Int): Boolean {
        hide()
        val density = service.resources.displayMetrics.density
        val horizontal = (20 * density).toInt()
        val vertical = (12 * density).toInt()
        val text = TextView(service).apply {
            setText(message)
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(horizontal, vertical, horizontal, vertical)
            background = GradientDrawable().apply {
                setColor(Color.rgb(50, 50, 50))
                cornerRadius = 24 * density
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (96 * density).toInt()
        }
        try {
            windows.addView(text, params)
        } catch (e: WindowManager.BadTokenException) {
            // 接続の切り替わりなどで、OSが重ね表示を受け付けないことがある。落ちると壁紙まで解除される。
            Log.w(TAG, "cannot show message overlay", e)
            return false
        }
        view = text
        handler.postDelayed(::hide, DURATION_MS)
        return true
    }

    fun hide() {
        handler.removeCallbacksAndMessages(null)
        view?.let(windows::removeView)
        view = null
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        const val DURATION_MS = 2_000L
    }
}
