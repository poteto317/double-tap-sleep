package dev.doubletapsleep

import android.annotation.SuppressLint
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
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.ViewConfiguration

/** どの時点の画像を、どの大きさの画面に合わせて読んだか。未保存の画像の更新時刻は0。 */
private data class ImageKey(val modified: Long, val width: Int, val height: Int)

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

        private val detector = DoubleTapDetector(
            timeoutMs = DOUBLE_TAP_TIMEOUT_MS,
            slopPx = ViewConfiguration.get(this@TapWallpaperService).scaledDoubleTapSlop,
        )
        private val actions = ActionStore(this@TapWallpaperService)
        private val runner = ActionRunner(this@TapWallpaperService, actions)
        private var stopObserving: (() -> Unit)? = null
        private var videoAtFirstTap: String? = null
        private var videoTaps: VideoTapGuard? = null
        private val store = WallpaperImageStore(this@TapWallpaperService)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var image: WallpaperImage? = null
        private var loadedKey = ImageKey(modified = 0L, width = 0, height = 0)

        @SuppressLint("ThreadConstraint")
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            // 色の計算は時間がかかるので、画像を描いてから行う。
            val replaced = reloadIfNeeded(holder)
            draw(holder)
            if (replaced) notifyColorsChanged()
        }

        @SuppressLint("ThreadConstraint")
        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && !isPreview) {
                if (stopObserving == null) stopObserving = actions.observeAction(::updateVideoTouches)
                updateVideoTouches()
            } else {
                stopObservingAction()
            }
            if (visible && keyToLoad(surfaceHolder) != null) onSurfaceRedrawNeeded(surfaceHolder)
        }

        override fun onDestroy() {
            stopObservingAction()
            super.onDestroy()
        }

        private fun stopObservingAction() {
            stopObserving?.invoke()
            stopObserving = null
            updateVideoTouches()
        }

        private fun updateVideoTouches() {
            val enabled = stopObserving != null && actions.action == DoubleTapAction.RECORD_VIDEO
            if (enabled == (videoTaps != null)) return
            // 別画面で設定を変えた場合も、変更前のタップを次の動作に使わない。
            detector.reset()
            videoAtFirstTap = null
            videoTaps = if (enabled) {
                VideoTapGuard(ViewConfiguration.get(this@TapWallpaperService).scaledTouchSlop)
            } else {
                null
            }
            setTouchEventsEnabled(enabled)
        }

        override fun onTouchEvent(event: MotionEvent) {
            val taps = videoTaps ?: return
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> taps.onDown(event.rawX.toInt(), event.rawY.toInt(), event.eventTime)
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> taps.reset()
            }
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
            if (action == WallpaperManager.COMMAND_TAP && !isPreview) {
                val now = SystemClock.uptimeMillis()
                val paired = detector.onTap(x, y, now)
                val confirmed = videoTaps?.onTap(x, y, now, paired) == true
                if (paired) {
                    runner.run(confirmed, videoAtFirstTap)
                    videoAtFirstTap = null
                } else {
                    videoAtFirstTap = VideoService.requests.currentId
                }
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        /** これから読む画像の状態。画面の大きさが決まっていない、または読み込み済みなら null。 */
        private fun keyToLoad(holder: SurfaceHolder): ImageKey? {
            val screen = holder.surfaceFrame
            if (screen.isEmpty) return null
            return ImageKey(store.lastModified(), screen.width(), screen.height())
                .takeIf { it != loadedKey }
        }

        /**
         * 画像か画面の大きさが変わっていれば読み直す。画像が差し替わっていたら true。
         * 別スレッドで読むと、画像が出るまで単色の画面が見えてしまうため、描く前にここで読み終える。
         * そのため、呼び出し元で lint の ThreadConstraint を抑えている。
         */
        private fun reloadIfNeeded(holder: SurfaceHolder): Boolean {
            val key = keyToLoad(holder) ?: return false
            val replaced = key.modified != loadedKey.modified
            image = store.load(key.width, key.height)
            loadedKey = key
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
