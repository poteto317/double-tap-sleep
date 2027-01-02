package dev.doubletapsleep

/** ホーム画面とロック画面で共通の、2回のタップの間隔の上限。 */
internal const val DOUBLE_TAP_TIMEOUT_MS = 300L

/** 2回のタップがダブルタップかを、時刻と座標だけで判定する。 */
class DoubleTapDetector(
    private val timeoutMs: Long,
    private val slopPx: Int,
) {
    private class Tap(val x: Int, val y: Int, val timeMs: Long)

    private var previous: Tap? = null

    fun reset() {
        previous = null
    }

    /** 今回のタップでダブルタップが成立したら true。成立後は状態を初期化する。 */
    fun onTap(x: Int, y: Int, timeMs: Long): Boolean {
        val first = previous
        if (first != null && isPair(first, x, y, timeMs)) {
            previous = null
            return true
        }
        previous = Tap(x, y, timeMs)
        return false
    }

    private fun isPair(first: Tap, x: Int, y: Int, timeMs: Long): Boolean {
        if (timeMs - first.timeMs !in 0..timeoutMs) return false
        val dx = (x - first.x).toLong()
        val dy = (y - first.y).toLong()
        return dx * dx + dy * dy <= slopPx.toLong() * slopPx
    }
}
