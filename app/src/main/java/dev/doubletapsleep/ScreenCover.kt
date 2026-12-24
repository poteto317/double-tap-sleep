package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.os.Build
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
    private var view: ImageView? = null

    /** 重ね終わったら [then] を呼ぶ。Android 10以前と、写しを撮れないときは、重ねずに呼ぶ。 */
    fun show(then: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return then()
        service.takeScreenshot(
            Display.DEFAULT_DISPLAY,
            service.mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val buffer: HardwareBuffer = screenshot.hardwareBuffer
                    val image = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                    buffer.close()
                    if (image == null) then() else cover(image, then)
                }

                override fun onFailure(errorCode: Int) = then()
            },
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun cover(image: Bitmap, then: () -> Unit) {
        hide()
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
        windows.addView(cover, params)
        view = cover
        // 重ねた画面が実際に表示されてから、裏の画面を開く。
        cover.viewTreeObserver.registerFrameCommitCallback { cover.post(then) }
    }

    fun hide() {
        view?.let(windows::removeView)
        view = null
    }
}
