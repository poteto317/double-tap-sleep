package dev.doubletapsleep

import android.app.WallpaperColors
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException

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
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (width, height) = decodeSize(info.size.width, info.size.height, screenWidth, screenHeight)
            decoder.setTargetSize(width, height)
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

    /** 画像を縮小して保存する。失敗したら false を返し、以前の画像を残す。時間がかかるのでメインスレッドで呼ばない。 */
    fun save(uri: Uri): Boolean {
        val temp = File(context.filesDir, "wallpaper.tmp")
        return try {
            val bitmap = decode(uri)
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

    private fun decode(uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longSide = maxOf(info.size.width, info.size.height)
            if (longSide > MAX_SIDE_PX) {
                val ratio = MAX_SIDE_PX.toFloat() / longSide
                decoder.setTargetSize(
                    (info.size.width * ratio).toInt().coerceAtLeast(1),
                    (info.size.height * ratio).toInt().coerceAtLeast(1),
                )
            }
        }
    }

    private companion object {
        const val MAX_SIDE_PX = 3200
        const val THUMBNAIL_RATIO = 8
        const val JPEG_QUALITY = 95
    }
}
