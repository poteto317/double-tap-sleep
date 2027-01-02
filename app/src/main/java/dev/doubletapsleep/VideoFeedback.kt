package dev.doubletapsleep

import android.content.Context
import android.media.MediaActionSound
import android.os.Handler
import android.os.Looper
import android.util.Log

internal fun Context.videoFeedback(play: (Int) -> Unit = {}) = VideoFeedback(play, ::showMessage) {
    Log.w(LOG_TAG, "cannot report video status", it)
}

/** 録画の開始音と停止音。メインスレッドでサービスの生存期間に合わせて準備する。 */
internal class VideoSounds {
    private var sound: MediaActionSound? = null

    fun prepare() {
        val player = MediaActionSound()
        sound = player
        player.load(MediaActionSound.START_VIDEO_RECORDING)
        player.load(MediaActionSound.STOP_VIDEO_RECORDING)
    }

    fun play(id: Int) {
        sound?.play(id)
    }

    fun release() {
        val player = sound ?: return
        sound = null
        // 停止音を途中で切らない。遅れて実行される解放の例外もここで扱う。
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                player.release()
            } catch (e: RuntimeException) {
                Log.w(LOG_TAG, "cannot release video sounds", e)
            }
        }, 1_000L)
    }
}

/** 音が鳴らなくても文を表示し、どちらの失敗も録画処理に持ち込まない。 */
internal class VideoFeedback(
    private val play: (Int) -> Unit,
    private val show: (Int) -> Unit,
    private val onError: (RuntimeException) -> Unit,
) {
    fun started() {
        attempt { play(MediaActionSound.START_VIDEO_RECORDING) }
        attempt { show(R.string.video_started) }
    }

    fun finished(result: VideoResult) {
        if (result == VideoResult.SAVED || result == VideoResult.CUT_SHORT) {
            attempt { play(MediaActionSound.STOP_VIDEO_RECORDING) }
        }
        val message = when (result) {
            VideoResult.SAVED -> R.string.video_saved
            VideoResult.CUT_SHORT -> R.string.video_cut_short
            VideoResult.FAILED -> R.string.video_failed
            VideoResult.NOT_SAVED -> R.string.video_save_failed
        }
        attempt { show(message) }
    }

    private inline fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (e: RuntimeException) {
            onError(e)
        }
    }
}
