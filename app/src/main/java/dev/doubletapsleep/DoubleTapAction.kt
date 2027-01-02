package dev.doubletapsleep

/**
 * ダブルタップに割り当てられる動作。設定画面には宣言順に並ぶ。
 * [key] は端末に保存する値なので、リリース後は変えない。
 */
enum class DoubleTapAction(val key: String, val label: Int) {
    SLEEP("sleep", R.string.action_sleep),
    ASSISTANT("assistant", R.string.action_assistant),
    // 値は名前と違うが、変えると保存済みの選択が失われる。
    TETHERING("tether_settings", R.string.action_tethering),
    AUTO_ROTATE("auto_rotate", R.string.action_auto_rotate),
    FLASHLIGHT("flashlight", R.string.action_flashlight),
    LAUNCH_APP("launch_app", R.string.action_launch_app),
    CAMERA("camera", R.string.action_camera),
    TAKE_PHOTO("take_photo", R.string.action_take_photo),
    RECORD_VIDEO("record_video", R.string.action_record_video),
    VOLUME_PANEL("volume_panel", R.string.action_volume_panel),
    SCREENSHOT("screenshot", R.string.action_screenshot),
    ;

    companion object {
        /** 保存値に対応する動作を返す。未保存や未知の値なら、従来どおりスリープ。 */
        fun fromKey(key: String?): DoubleTapAction = entries.find { it.key == key } ?: SLEEP
    }
}
