package dev.doubletapsleep

import android.content.Context
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.view.Display

/** 画面の自動回転の設定を切り替える。 */
class AutoRotate(private val context: Context) {

    /** 「システム設定の変更」が許可されているか。 */
    val isPermitted: Boolean get() = Settings.System.canWrite(context)

    /** 切り替えて、新しい状態を返す。[isPermitted] が true のときだけ呼ぶ。 */
    fun toggle(): Boolean {
        val resolver = context.contentResolver
        val enable = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 0
        if (!enable) {
            // 固定後に、以前の固定で使われた向きへ回らないよう、今の向きを保存する。
            val display = context.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY)
            Settings.System.putInt(resolver, Settings.System.USER_ROTATION, display.rotation)
        }
        Settings.System.putInt(
            resolver,
            Settings.System.ACCELEROMETER_ROTATION,
            if (enable) 1 else 0,
        )
        return enable
    }
}
