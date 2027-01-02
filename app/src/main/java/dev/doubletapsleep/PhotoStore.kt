package dev.doubletapsleep

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore.Images.Media
import android.util.Log
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** 撮影した写真を、ほかの写真アプリからも見える場所に保存する。 */
class PhotoStore(private val context: Context) {

    private val resolver = context.contentResolver

    /** 保存用のスレッドで保存し、成功したかどうかを同じスレッドで [onSaved] に渡す。 */
    fun save(jpeg: ByteArray, onSaved: (Boolean) -> Unit) = saveQueue.execute { onSaved(saveNow(jpeg)) }

    private fun saveNow(jpeg: ByteArray): Boolean {
        var added: Uri? = null
        return try {
            val uri = resolver.insert(Media.EXTERNAL_CONTENT_URI, newPhoto())
                ?: throw IOException("cannot add photo")
            added = uri
            val output = resolver.openOutputStream(uri) ?: throw IOException("cannot open photo")
            output.use { it.write(jpeg) }
            publish(uri)
            true
        } catch (e: IOException) {
            discard(added, e)
        } catch (e: RuntimeException) {
            // 容量不足などで、OSの写真の管理はデータベースの例外も返す。落ちると壁紙まで解除される。
            discard(added, e)
        }
    }

    private fun newPhoto() = ContentValues().apply {
        val now = Date()
        val name = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(now)
        put(Media.DISPLAY_NAME, "PHOTO_$name.jpg")
        put(Media.MIME_TYPE, "image/jpeg")
        put(Media.DATE_TAKEN, now.time)
        // Android 9 では保存先を指定できず、OSが決めたフォルダに入る。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Camera")
            put(Media.IS_PENDING, 1)
        }
    }

    /** 書き終わった写真を、ほかのアプリから見えるようにする。 */
    private fun publish(uri: Uri) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return scan(uri)
        val values = ContentValues().apply { put(Media.IS_PENDING, 0) }
        if (resolver.update(uri, values, null, null) != 1) throw IOException("cannot publish photo")
    }

    /** Android 9 は、書き終わっても向きと大きさを読み取らない。読み取らせないと、横倒しに見えるアプリがある。 */
    private fun scan(uri: Uri) {
        val path = resolver.query(uri, arrayOf(Media.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        if (path != null) MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
    }

    /** 保存できなかった写真の記録を消す。[added] は自分が足した記録で、足す前に失敗したら null。 */
    private fun discard(added: Uri?, cause: Exception): Boolean {
        Log.w(LOG_TAG, "cannot save photo", cause)
        try {
            added?.let { resolver.delete(it, null, null) }
        } catch (e: RuntimeException) {
            Log.w(LOG_TAG, "cannot discard photo", e)
        }
        return false
    }

    private companion object {
        // 撮影した画面は先に閉じるので、画面より長く残る場所に置く。
        val saveQueue = Executors.newSingleThreadExecutor()
    }
}
