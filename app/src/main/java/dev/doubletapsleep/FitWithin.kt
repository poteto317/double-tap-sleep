package dev.doubletapsleep

/** 縦横比を保って、長辺が [maxSide] に収まる幅と高さを返す。収まっていれば元のまま。 */
fun fitWithin(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    val longSide = maxOf(width, height)
    if (longSide <= maxSide) return width to height
    val ratio = maxSide.toFloat() / longSide
    return (width * ratio).toInt().coerceAtLeast(1) to (height * ratio).toInt().coerceAtLeast(1)
}
