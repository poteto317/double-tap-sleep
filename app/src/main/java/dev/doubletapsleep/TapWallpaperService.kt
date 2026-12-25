package dev.doubletapsleep

import android.annotation.SuppressLint
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.view.ViewConfiguration

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

        private val detector = DoubleTapDetector(
            timeoutMs = DOUBLE_TAP_TIMEOUT_MS,
            slopPx = ViewConfiguration.get(this@TapWallpaperService).scaledDoubleTapSlop,
        )
        private val runner = ActionRunner(this@TapWallpaperService)
        private val store = WallpaperImageStore(this@TapWallpaperService)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var image: WallpaperImage? = null
        private var imageModified = 0L
        private var imageScreen = Rect()

        @SuppressLint("ThreadConstraint")
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            // 色の計算は時間がかかるので、画像を描いてから行う。
            val replaced = reloadIfNeeded(holder)
            draw(holder)
            if (replaced) notifyColorsChanged()
        }

        @SuppressLint("ThreadConstraint")
        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && needsReload(surfaceHolder)) onSurfaceRedrawNeeded(surfaceHolder)
        }

        /** 画像の明るさと色をOSへ伝える。ホームのアイコン名の文字色などに使われる。 */
        override fun onComputeColors(): WallpaperColors =
            image?.colors ?: WallpaperColors(Color.valueOf(FALLBACK_COLOR), null, null)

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
                runner.run()
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun needsReload(holder: SurfaceHolder): Boolean {
            val screen = holder.surfaceFrame
            return !screen.isEmpty && (screen != imageScreen || store.lastModified() != imageModified)
        }

        /**
         * 画像か画面の大きさが変わっていれば読み直す。画像が差し替わっていたら true。
         * 別スレッドで読むと、画像が出るまで単色の画面が見えてしまうため、描く前にここで読み終える。
         * そのため、呼び出し元で lint の ThreadConstraint を抑えている。
         */
        private fun reloadIfNeeded(holder: SurfaceHolder): Boolean {
            if (!needsReload(holder)) return false
            val screen = holder.surfaceFrame
            val modified = store.lastModified()
            val replaced = modified != imageModified
            image = store.load(screen.width(), screen.height())
            imageModified = modified
            imageScreen = Rect(screen)
            return replaced
        }

        private fun draw(holder: SurfaceHolder) {
            if (!holder.surface.isValid) return
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(FALLBACK_COLOR)
                image?.let { drawImage(canvas, it.bitmap) }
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
        const val DOUBLE_TAP_TIMEOUT_MS = 300L
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
