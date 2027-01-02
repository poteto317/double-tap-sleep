package dev.doubletapsleep

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences

/** 選んだ動作と、「アプリを起動」で開くアプリを保存する。 */
class ActionStore(context: Context) {

    private val prefs = context.getSharedPreferences("action", Context.MODE_PRIVATE)

    var action: DoubleTapAction
        get() = DoubleTapAction.fromKey(prefs.getString(KEY_ACTION, null))
        set(value) = prefs.edit().putString(KEY_ACTION, value.key).apply()

    /** 解除用の関数を保持している間、弱参照で登録されるリスナーも生存する。 */
    fun observeAction(onChange: () -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == KEY_ACTION) onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** 起動するアプリ。未選択なら null。 */
    var app: ComponentName?
        get() = prefs.getString(KEY_APP, null)?.let(ComponentName::unflattenFromString)
        set(value) = prefs.edit().putString(KEY_APP, value?.flattenToString()).apply()

    private companion object {
        const val KEY_ACTION = "action"
        const val KEY_APP = "app"
    }
}
