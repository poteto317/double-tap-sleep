package dev.doubletapsleep

internal data class VideoSize(val width: Int, val height: Int) {
    // 1080p・30fps で約12Mbps。小さい映像では画素数に合わせて減らす。
    val bitRate: Int get() = width * height * 6
}

internal fun selectVideoSize(sizes: List<VideoSize>): VideoSize? =
    sizes.filter { it.width in 1..1920 && it.height in 1..1080 }
        .maxByOrNull { it.width * it.height }
