package dev.doubletapsleep

import android.app.WallpaperManager
import android.graphics.Color
import android.os.Bundle
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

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
            if (action == WallpaperManager.COMMAND_TAP) {
                Log.d(TAG, "tap x=$x y=$y preview=$isPreview")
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
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
