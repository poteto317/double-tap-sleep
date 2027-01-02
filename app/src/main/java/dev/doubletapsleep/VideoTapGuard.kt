package dev.doubletapsleep

import kotlin.math.abs

/** 録画の開始時だけ、ホームアプリのタップ通知を OS から受けた別々のタッチと照合する。 */
internal class VideoTapGuard(private val slopPx: Int) {
    private class Press(val x: Int, val y: Int, val time: Long)

    private var press: Press? = null
    private var firstConfirmed = false

    fun onDown(x: Int, y: Int, time: Long) {
        press = Press(x, y, time)
    }

    fun reset() {
        press = null
        firstConfirmed = false
    }

    /** 同じタッチを複数の通知に使わない。ペア成立の判定は通常のダブルタップと共通。 */
    fun onTap(x: Int, y: Int, time: Long, paired: Boolean): Boolean {
        val down = press
        press = null
        val confirmed = down != null && time - down.time in 0..MAX_PRESS_MS &&
            abs(x.toLong() - down.x) <= slopPx && abs(y.toLong() - down.y) <= slopPx
        val result = paired && firstConfirmed && confirmed
        firstConfirmed = !paired && confirmed
        return result
    }

    private companion object {
        const val MAX_PRESS_MS = 500L
    }
}
