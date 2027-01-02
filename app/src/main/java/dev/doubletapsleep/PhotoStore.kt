package dev.doubletapsleep

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.IOException
import java.util.concurrent.Executors

/** 撮影した写真を、ほかの写真アプリからも見える場所に保存する。 */
class PhotoStore(private val context: Context) {

    private val roll = CameraRoll(context)

    /** 保存用のスレッドで保存し、成功したかどうかを同じスレッドで [onSaved] に渡す。 */
    fun save(jpeg: ByteArray, onSaved: (Boolean) -> Unit) = saveQueue.execute { onSaved(saveNow(jpeg)) }

    private fun saveNow(jpeg: ByteArray): Boolean {
        var added: Uri? = null
        try {
            val uri = roll.add(CaptureType.PHOTO)
            added = uri
            val output = context.contentResolver.openOutputStream(uri) ?: throw IOException("cannot open photo")
            output.use { it.write(jpeg) }
            roll.publish(uri)
            return true
        } catch (e: IOException) {
            Log.w(LOG_TAG, "cannot save photo", e)
        } catch (e: RuntimeException) {
            // 容量不足などで、OSの写真の管理はデータベースの例外も返す。落ちると壁紙まで解除される。
            Log.w(LOG_TAG, "cannot save photo", e)
        }
        added?.let(roll::discard)
        return false
    }

    private companion object {
        // 撮影した画面は先に閉じるので、画面より長く残る場所に置く。
        val saveQueue = Executors.newSingleThreadExecutor()
    }
}
