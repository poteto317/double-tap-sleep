package dev.doubletapsleep

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/** カメラ・マイクを使うサービスを前面から開始し、通知を出したらホームへ戻る。 */
class VideoActivity : Activity() {
    private var requested = false
    private val requestId get() = intent.getStringExtra(EXTRA_REQUEST)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || requestId == null) finish()
    }

    override fun onResume() {
        super.onResume()
        if (requested || isFinishing) return
        requested = true
        val id = requestId ?: return finish()
        if (!VideoService.requests.attach(id, ::finish)) return finish()
        if (!VideoService.start(this, id)) VideoService.requests.cancel(id)
    }

    override fun onStop() {
        // 前面のサービスになった要求には影響しない。遅れて開始する要求だけを取り消す。
        requestId?.let(VideoService.requests::cancel)
        finish()
        super.onStop()
    }

    companion object {
        private const val EXTRA_REQUEST = "request"

        /** 画面が開く前のダブルタップでも、開始を取り消せるように先に受け付ける。 */
        internal fun launch(context: Context, open: (Intent) -> Boolean) {
            val app = context.applicationContext
            val requests = VideoService.requests
            val id = requests.reserve { app.videoFeedback().finished(VideoResult.FAILED) }
            val intent = Intent(context, VideoActivity::class.java).putExtra(EXTRA_REQUEST, id)
            // OSが画面を開かずに要求を捨てた場合にも、次のタップを妨げない。
            Handler(Looper.getMainLooper()).postDelayed({ requests.cancel(id) }, VideoRequests.TIMEOUT_MS)
            if (!open(intent)) requests.cancel(id)
        }
    }
}
