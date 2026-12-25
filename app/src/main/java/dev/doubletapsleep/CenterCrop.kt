package dev.doubletapsleep

import kotlin.math.ceil

/** 画像を [scale] 倍してから ([dx], [dy]) へ移動して描く。 */
data class CropTransform(val scale: Float, val dx: Float, val dy: Float)

/** 縦横比を保って画面全体を覆い、はみ出す分を中央基準で切り落とす変換を返す。 */
fun centerCrop(
    imageWidth: Int,
    imageHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
): CropTransform {
    val scale = maxOf(
        screenWidth.toFloat() / imageWidth,
        screenHeight.toFloat() / imageHeight,
    )
    return CropTransform(
        scale = scale,
        dx = (screenWidth - imageWidth * scale) / 2f,
        dy = (screenHeight - imageHeight * scale) / 2f,
    )
}

/** 画面を覆うのに足りる、最小の展開後の幅と高さ。元の画像より大きくはしない。 */
fun decodeSize(
    imageWidth: Int,
    imageHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
): Pair<Int, Int> {
    val scale = centerCrop(imageWidth, imageHeight, screenWidth, screenHeight).scale
    if (scale >= 1f) return imageWidth to imageHeight
    // 切り捨てると画面より1px小さくなり、描くときに拡大されることがあるため、切り上げる。
    return ceil(imageWidth * scale).toInt() to ceil(imageHeight * scale).toInt()
}
