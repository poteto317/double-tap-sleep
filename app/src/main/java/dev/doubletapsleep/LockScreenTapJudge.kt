package dev.doubletapsleep

/** ロック画面に触れた時刻から、2回のタップかを判断する。触れた位置は OS から渡されない。 */
internal class LockScreenTapJudge(
    private val startWaiting: () -> Unit,
    private val stopWaiting: () -> Unit,
) {
    private val detector = DoubleTapDetector(timeoutMs = DOUBLE_TAP_TIMEOUT_MS, slopPx = 0)

    /** 2回目なら待ち始める。待つ間にまた触れられたら取り消し、今回を新しい1回目とする。 */
    fun onTouch(timeMs: Long) {
        stopWaiting()
        if (detector.onTap(0, 0, timeMs)) startWaiting()
    }

    /** 部品が押されたときや画面が消えたときに呼び、0回に戻す。 */
    fun cancel() {
        stopWaiting()
        detector.reset()
    }
}
