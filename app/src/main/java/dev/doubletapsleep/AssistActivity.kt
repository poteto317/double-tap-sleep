package dev.doubletapsleep

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast

/**
 * Google アシスタント（または Gemini）を呼び出すための透明な画面。
 *
 * [showAssist] は最前面の画面からしか呼べないため、壁紙から直接は使えない。
 */
class AssistActivity : Activity() {

    private var requested = false

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || requested) return
        requested = true
        if (isGoogleDefaultAssistant() && showAssist(null)) {
            // すぐ閉じると、アシスタントが出る前に呼び出し元が消えて取り消されることがある。
            Handler(Looper.getMainLooper()).postDelayed(::finish, FINISH_DELAY_MS)
            return
        }
        openGemini()
        finish()
    }

    // showAssist は端末の既定アシスタントを出す。Google 以外が既定なら、Gemini アプリを開く。
    private fun isGoogleDefaultAssistant(): Boolean {
        val assistant = try {
            Settings.Secure.getString(contentResolver, SECURE_ASSISTANT)
        } catch (e: SecurityException) {
            null
        } ?: return false
        return ComponentName.unflattenFromString(assistant)?.packageName == GOOGLE_APP_PACKAGE
    }

    private fun openGemini() {
        val intent = packageManager.getLaunchIntentForPackage(GEMINI_PACKAGE)
        if (intent == null) {
            Toast.makeText(this, R.string.assistant_unavailable, Toast.LENGTH_LONG).show()
        } else {
            startActivityOrNotify(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private companion object {
        // Settings.Secure.ASSISTANT は公開APIではないため、値を直接使う。
        const val SECURE_ASSISTANT = "assistant"
        const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"
        const val GEMINI_PACKAGE = "com.google.android.apps.bard"
        const val FINISH_DELAY_MS = 500L
    }
}
