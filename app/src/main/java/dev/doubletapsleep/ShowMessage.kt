package dev.doubletapsleep

import android.content.Context
import android.widget.Toast

/** 短い文を、ユーザー補助の重ね表示で出す。使えなければトーストで出す。メインスレッドから呼ぶ。 */
fun Context.showMessage(message: Int) {
    if (!LockAccessibilityService.showMessage(message)) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
