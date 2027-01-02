package dev.doubletapsleep

import java.io.IOException

internal enum class VideoResult { SAVED, CUT_SHORT, FAILED, NOT_SAVED }

internal fun videoStartAllowed(now: Long, deadline: Long, stopRequested: Boolean): Boolean =
    !stopRequested && now < deadline

internal interface VideoOutput {
    fun start()
    fun stop()
    fun release()
    fun closeFile()
    fun publish()
    fun discard()
}

/** 1回分の録画。開始、停止、カメラからの割り込みは同じスレッドで処理する。 */
internal class VideoRecording(
    private val output: VideoOutput,
    private val closeCamera: () -> Unit,
    private val onError: (Exception) -> Unit,
) {
    private var started = false
    private var accepted = false
    var finished = false
        private set

    fun start(canStart: () -> Boolean = { true }): Boolean {
        if (finished || started || !canStart()) return false
        output.start()
        started = true
        // start は同期処理。戻るまでに取り消された場合も stop は必要だが、ファイルは残さない。
        accepted = canStart()
        return accepted
    }

    /** 最初の停止だけが結果を返す。開始直後など、stop に失敗した MP4 は公開しない。 */
    fun finish(interrupted: Boolean): VideoResult? {
        if (finished) return null
        finished = true
        val stopped = started && attempt(output::stop)
        val complete = stopped && accepted
        attempt(output::release)
        attempt(closeCamera)
        val closed = attempt(output::closeFile)
        if (complete && closed && attempt(output::publish)) {
            return if (interrupted) VideoResult.CUT_SHORT else VideoResult.SAVED
        }
        attempt(output::discard)
        return if (complete) VideoResult.NOT_SAVED else VideoResult.FAILED
    }

    // OSから返るファイルやデータベースの例外で、後続の解放まで飛ばさない。
    private inline fun attempt(operation: () -> Unit): Boolean {
        try {
            operation()
            return true
        } catch (e: IOException) {
            onError(e)
        } catch (e: RuntimeException) {
            onError(e)
        }
        return false
    }
}
