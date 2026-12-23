package dev.doubletapsleep

import android.app.WallpaperManager
import android.graphics.Color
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

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            draw(holder)
        }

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

        private fun draw(holder: SurfaceHolder) {
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(FALLBACK_COLOR)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        const val DOUBLE_TAP_TIMEOUT_MS = 300L
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
