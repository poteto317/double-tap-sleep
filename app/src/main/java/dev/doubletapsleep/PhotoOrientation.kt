package dev.doubletapsleep

/**
 * 背面カメラの写真を正しい向きで見せるための回転（`JPEG_ORIENTATION`）。
 *
 * [sensorOrientation] はカメラの取り付け角度、[deviceDegrees] は端末を自然な向きから時計回りに回した角度（0〜359）。
 */
fun photoOrientation(sensorOrientation: Int, deviceDegrees: Int): Int =
    (sensorOrientation + (deviceDegrees + 45) / 90 * 90) % 360

/** 画面の回転（`Surface.ROTATION_*`）から、端末の角度を求める。画面は端末と逆向きに回る。 */
fun deviceDegreesOf(displayRotation: Int): Int = (360 - displayRotation * 90) % 360
