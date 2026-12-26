package dev.doubletapsleep

import android.util.Log
import android.view.View
import android.view.WindowManager

/**
 * 重ね表示を出す。OSが受け付けなければ false。
 *
 * 接続の切り替わりなどで、OSが重ね表示を受け付けないことがある。落ちると壁紙まで解除される。
 */
fun WindowManager.tryAddView(view: View, params: WindowManager.LayoutParams): Boolean = try {
    addView(view, params)
    true
} catch (e: WindowManager.BadTokenException) {
    Log.w(LOG_TAG, "cannot add overlay", e)
    false
}
