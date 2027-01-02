package dev.doubletapsleep

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.OrientationEventListener

/**
 * 端末をどの向きに持っているか。[enable] から [disable] までの間、センサーで調べる。
 *
 * ホーム画面は縦に固定されていることが多く、画面の向きだけでは端末の持ち方が分からない。
 */
class DeviceTilt(private val context: Context) : OrientationEventListener(context) {

    @Volatile private var sensed = ORIENTATION_UNKNOWN

    /** 自然な向きから時計回りに回した角度（0〜359）。平らに置いたときなど、センサーで決まらなければ画面の向きから求める。 */
    val degrees: Int
        get() {
            // 録画スレッドが読む間にも、センサーの値はメインスレッドで更新される。
            val orientation = sensed
            if (orientation != ORIENTATION_UNKNOWN) return orientation
            val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            return deviceDegreesOf(display.rotation)
        }

    override fun onOrientationChanged(orientation: Int) {
        sensed = orientation
    }
}
