package dev.doubletapsleep

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** 写真の撮影と保存に必要な許可。 */
object PhotoPermission {

    // Android 10以上では、自分で足した写真の保存に許可は要らない。
    val names: List<String> = listOfNotNull(
        Manifest.permission.CAMERA,
        Manifest.permission.WRITE_EXTERNAL_STORAGE.takeIf { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q },
    )

    fun isGranted(context: Context): Boolean =
        names.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}
