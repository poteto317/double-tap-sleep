package dev.doubletapsleep

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Bundle
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import android.view.ViewConfiguration

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

        private val detector = DoubleTapDetector(
            timeoutMs = DOUBLE_TAP_TIMEOUT_MS,
            slopPx = ViewConfiguration.get(this@TapWallpaperService).scaledDoubleTapSlop,
        )
        private val store = WallpaperImageStore(this@TapWallpaperService)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var image: Bitmap? = null
        private var imageModified = 0L

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            reloadIfChanged()
            draw(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && reloadIfChanged()) draw(surfaceHolder)
        }

        /** 画像の明るさと色をOSへ伝える。ホームのアイコン名の文字色などに使われる。 */
        override fun onComputeColors(): WallpaperColors =
            image?.let { WallpaperColors.fromBitmap(it) }
                ?: WallpaperColors(Color.valueOf(FALLBACK_COLOR), null, null)

        override fun onCommand(
            action: String?,
            x: Int,
            y: Int,
            z: Int,
            extras: Bundle?,
            resultRequested: Boolean,
        ): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP && !isPreview &&
                detector.onTap(x, y, SystemClock.uptimeMillis())
            ) {
                val locked = LockAccessibilityService.lockScreen()
                Log.d(TAG, "double tap locked=$locked")
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun reloadIfChanged(): Boolean {
            val modified = store.lastModified()
            if (modified == imageModified) return false
            image = store.load()
            imageModified = modified
            notifyColorsChanged()
            return true
        }

        private fun draw(holder: SurfaceHolder) {
            if (!holder.surface.isValid) return
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(FALLBACK_COLOR)
                image?.let { drawImage(canvas, it) }
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }

        private fun drawImage(canvas: Canvas, bitmap: Bitmap) {
            val crop = centerCrop(bitmap.width, bitmap.height, canvas.width, canvas.height)
            val matrix = Matrix().apply {
                setScale(crop.scale, crop.scale)
                postTranslate(crop.dx, crop.dy)
            }
            canvas.drawBitmap(bitmap, matrix, paint)
        }
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        const val DOUBLE_TAP_TIMEOUT_MS = 300L
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
