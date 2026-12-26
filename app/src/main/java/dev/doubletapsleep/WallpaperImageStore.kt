package dev.doubletapsleep

import android.app.WallpaperColors
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/** 描くための画像と、OSへ伝える色。色は初めて使うときに1回だけ計算する。 */
class WallpaperImage(val bitmap: Bitmap, private val thumbnail: Bitmap) {
    val colors: WallpaperColors by lazy { WallpaperColors.fromBitmap(thumbnail) }
}

/** 壁紙画像をアプリ専用領域に1枚だけ保存する。 */
class WallpaperImageStore(private val context: Context) {

    private val file = File(context.filesDir, "wallpaper.jpg")

    /** 保存済み画像の更新時刻。未保存なら 0。 */
    fun lastModified(): Long = file.lastModified()

    /** 保存済み画像を、画面を覆うのに足りる大きさで返す。未保存または破損なら null。 */
    fun load(screenWidth: Int, screenHeight: Int): WallpaperImage? = try {
        val bitmap = decode(ImageDecoder.createSource(file)) { width, height ->
            decodeSize(width, height, screenWidth, screenHeight)
        }
        // 色の計算には画素を読める画像が要る。OSも小さく縮めてから計算するので、縮小版だけを残す。
        val thumbnail = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width / THUMBNAIL_RATIO).coerceAtLeast(1),
            (bitmap.height / THUMBNAIL_RATIO).coerceAtLeast(1),
            true,
        )
        WallpaperImage(moveToGpu(bitmap), thumbnail)
    } catch (e: IOException) {
        null
    }

    /** 描くだけならGPUのメモリにあれば足りる。メモリ上の画素を残さず、描くときの転送も省く。 */
    private fun moveToGpu(bitmap: Bitmap): Bitmap =
        bitmap.copy(Bitmap.Config.HARDWARE, false) ?: bitmap

    /**
     * 画像を縮小して保存する。失敗したら以前の画像を残す。
     * 頼まれた順に1つずつ保存用のスレッドで行い、成功したかどうかを同じスレッドで [onSaved] に渡す。
     */
    fun save(uri: Uri, onSaved: (Boolean) -> Unit) = saveQueue.execute { onSaved(saveNow(uri)) }

    private fun saveNow(uri: Uri): Boolean {
        val temp = File(context.filesDir, "wallpaper.tmp")
        return try {
            val bitmap = decode(ImageDecoder.createSource(context.contentResolver, uri)) { width, height ->
                fitWithin(width, height, MAX_SIDE_PX)
            }
            val written = temp.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
            }
            written && temp.renameTo(file)
        } catch (e: IOException) {
            false
        } catch (e: SecurityException) {
            false
        } finally {
            temp.delete()
        }
    }

    /** 元の画像の幅と高さから [targetSize] が求めた大きさで、画素を読める画像に展開する。 */
    private fun decode(
        source: ImageDecoder.Source,
        targetSize: (width: Int, height: Int) -> Pair<Int, Int>,
    ): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val (width, height) = targetSize(info.size.width, info.size.height)
        decoder.setTargetSize(width, height)
    }

    private companion object {
        // 同時に保存すると一時ファイルを壊し合い、後に選んだ画像が残るとも限らない。画面を作り直しても同じ列に並べる。
        val saveQueue = Executors.newSingleThreadExecutor()
        const val MAX_SIDE_PX = 3200
        const val THUMBNAIL_RATIO = 8
        const val JPEG_QUALITY = 95
    }
}
