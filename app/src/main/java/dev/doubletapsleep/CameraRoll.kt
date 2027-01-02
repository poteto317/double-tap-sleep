package dev.doubletapsleep

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import android.util.Log
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CaptureType(val collection: Uri, val mimeType: String, val extension: String) {
    PHOTO(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/jpeg", "jpg"),
    VIDEO(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4", "mp4"),
}

/** 撮影するファイルの登録と公開。書き込みを終えられなければ、登録した URI だけを取り消す。 */
class CameraRoll(private val context: Context) {
    private val resolver = context.contentResolver

    fun add(type: CaptureType): Uri {
        val now = Date()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(now)
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, "${type.name}_$timestamp.${type.extension}")
            put(MediaColumns.MIME_TYPE, type.mimeType)
            put(MediaColumns.DATE_TAKEN, now.time)
            // Android 9 では保存先を指定できず、OSが決めたフォルダに入る。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Camera")
                put(MediaColumns.IS_PENDING, 1)
            }
        }
        return resolver.insert(type.collection, values) ?: throw IOException("cannot add $type")
    }

    /** 書き終わったファイルを、ほかのアプリから見えるようにする。 */
    fun publish(uri: Uri) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return scan(uri)
        val values = ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }
        if (resolver.update(uri, values, null, null) != 1) throw IOException("cannot publish capture")
    }

    /** Android 9 は、書き終わっても向きと大きさを読み取らない。読み取らせないと、横倒しに見えるアプリがある。 */
    private fun scan(uri: Uri) {
        val path = resolver.query(uri, arrayOf(MediaColumns.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        // Android 9 の共有ストレージでは、書き込み中にも他のアプリが登録やファイルを消せる。
        if (path == null || !File(path).isFile) throw IOException("capture no longer exists")
        MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
    }

    fun discard(uri: Uri) {
        try {
            if (resolver.delete(uri, null, null) != 1) Log.w(LOG_TAG, "cannot discard capture")
        } catch (e: RuntimeException) {
            Log.w(LOG_TAG, "cannot discard capture", e)
        }
    }
}
