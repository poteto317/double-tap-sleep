package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import androidx.annotation.RequiresApi

/**
 * 今の画面の写しを全面に重ね、裏で開く画面を見せないようにする。
 * 写しはメモリ上だけに置き、[hide] で捨てる。
 */
class ScreenCover(private val service: AccessibilityService) {

    private val windows = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: ImageView? = null

    /** 重ね終わるのを待っている処理。待っていなければ null。 */
    private var pending: (() -> Unit)? = null

    /**
     * 重ね終わったら [then] を1回だけ呼ぶ。Android 10以前と、写しを撮れないときは、重ねずに呼ぶ。
     * 時間内に終わらなければ待たずに呼び、先に [hide] が呼ばれたら呼ばない。
     */
    fun show(then: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return then()
        pending = then
        handler.postDelayed(::proceed, TIMEOUT_MS)
        service.takeScreenshot(
            Display.DEFAULT_DISPLAY,
            service.mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val buffer = screenshot.hardwareBuffer
                    val image = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                    buffer.close()
                    // 時間切れになった前回の撮影が、遅れて届くことがある。今回の撮影だけを扱う。
                    when {
                        pending !== then -> Unit
                        image == null -> proceed()
                        else -> cover(image)
                    }
                }

                override fun onFailure(errorCode: Int) {
                    if (pending === then) proceed()
                }
            },
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun cover(image: Bitmap) {
        val cover = ImageView(service).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            setImageBitmap(image)
        }
        val params = WindowManager.LayoutParams(
            image.width,
            image.height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            // システムバーの部分も写しで覆う。
            setFitInsetsTypes(0)
            windowAnimations = 0
        }
        try {
            windows.addView(cover, params)
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "cannot cover screen", e)
            return proceed()
        }
        view = cover
        // 重ねた画面が実際に表示されてから、裏の画面を開く。
        cover.viewTreeObserver.registerFrameCommitCallback { cover.post(::proceed) }
    }

    private fun proceed() {
        val then = pending ?: return
        stopWaiting()
        then()
    }

    private fun stopWaiting() {
        pending = null
        handler.removeCallbacksAndMessages(null)
    }

    fun hide() {
        stopWaiting()
        view?.let(windows::removeView)
        view = null
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        const val TIMEOUT_MS = 1_000L
    }
}
