package dev.doubletapsleep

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
