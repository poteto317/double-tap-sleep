package dev.doubletapsleep

import android.hardware.camera2.CameraMetadata

/**
 * ピント [af]、明るさ [ae]、色合い [awb] の状態から、もう撮影してよいかを返す。
 *
 * null はカメラが状態を報告しないことを表し、その項目は待たない。
 */
fun isReadyToShoot(hasAutofocus: Boolean, af: Int?, ae: Int?, awb: Int?): Boolean {
    val focused = !hasAutofocus || af == null || af == CameraMetadata.CONTROL_AF_STATE_PASSIVE_FOCUSED
    // フラッシュは使わないので、「フラッシュが必要」も明るさが決まった状態として扱う。
    val exposed = ae == null || ae == CameraMetadata.CONTROL_AE_STATE_CONVERGED ||
        ae == CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED
    val balanced = awb == null || awb == CameraMetadata.CONTROL_AWB_STATE_CONVERGED
    return focused && exposed && balanced
}
