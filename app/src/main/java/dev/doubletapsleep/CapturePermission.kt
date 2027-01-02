package dev.doubletapsleep

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** 撮影と保存に必須の許可。通知は拒否しても撮影できるので別に求める。 */
enum class CapturePermission {
    PHOTO, VIDEO;

    val names: List<String> get() = namesFor(Build.VERSION.SDK_INT)

    internal fun namesFor(sdk: Int): List<String> = buildList {
        add(Manifest.permission.CAMERA)
        if (this@CapturePermission == VIDEO) add(Manifest.permission.RECORD_AUDIO)
        // Android 10以上では、自分で足した写真や動画の保存に許可は要らない。
        if (sdk < Build.VERSION_CODES.Q) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    fun isGranted(context: Context): Boolean =
        names.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}
