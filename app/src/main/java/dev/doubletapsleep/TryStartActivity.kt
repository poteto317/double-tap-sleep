package dev.doubletapsleep

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/** 画面を開く。対象が無い、または開くことを許されていなければ false。 */
fun Context.tryStartActivity(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}
