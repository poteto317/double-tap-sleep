package dev.doubletapsleep

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

/** 画面を開く。対象が無い、または開くことを許されていなければ false。 */
fun Context.tryStartActivity(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    Log.w(LOG_TAG, "cannot start activity", e)
    false
} catch (e: SecurityException) {
    Log.w(LOG_TAG, "cannot start activity", e)
    false
}

/** 画面を開く。開けなければ短い文で伝える。前面の画面から使う。 */
fun Activity.startActivityOrNotify(intent: Intent) {
    if (!tryStartActivity(intent)) Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
}
