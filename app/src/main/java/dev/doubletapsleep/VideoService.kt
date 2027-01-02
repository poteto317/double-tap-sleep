package dev.doubletapsleep

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.os.SystemClock
import android.util.Log

/** 開始画面が閉じても、録画を停止して保存し終わるまで通知を出しておく。 */
class VideoService : Service() {
    private var activeId: String? = null
    private var tilt: DeviceTilt? = null
    private val sounds = VideoSounds()
    private val feedback = videoFeedback(sounds::play)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.data?.schemeSpecificPart
        if (id != null) {
            when (intent.action) {
                START -> if (requests.canStart(id)) begin(id) else requests.cancel(id)
                STOP -> requests.stop(id)
            }
        }
        // 取り消した要求、遅れて届いた停止、昇格できなかった場合はいずれも残らない。
        if (activeId == null) stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun begin(id: String) {
        try {
            val stop = command(this, STOP, id)
            startForeground(NOTIFICATION_ID, videoNotification(stop))
            val sensor = DeviceTilt(this)
            tilt = sensor
            sensor.enable()
            sounds.prepare()
            val recorder = VideoRecorder(
                context = applicationContext,
                orientation = { photoOrientation(it, sensor.degrees) },
                onStarted = { if (activeId == id) feedback.started() },
                onResult = { result -> finishRecording(id, result) },
            )
            if (!requests.activate(id, recorder::stop)) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                return
            }
            activeId = id
            recorder.start()
        } catch (e: RuntimeException) {
            // 画面が隠れたり、許可が取り消されたりすると、OSが前面への昇格を拒否する。
            Log.w(LOG_TAG, "cannot start video service", e)
            if (activeId == id) finishRecording(id, VideoResult.FAILED) else requests.cancel(id)
        }
    }

    private fun finishRecording(id: String, result: VideoResult) {
        requests.complete(id)
        if (activeId != id) return
        activeId = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        feedback.finished(result)
    }

    override fun onDestroy() {
        activeId?.let { requests.stop(it) }
        activeId = null
        tilt?.disable()
        sounds.release()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val START = "dev.doubletapsleep.START_VIDEO"
        private const val STOP = "dev.doubletapsleep.STOP_VIDEO"
        internal val requests = VideoRequests(SystemClock::elapsedRealtime)

        // extras だけでは PendingIntent が前回と同一になるため、録画のIDは data に含める。
        private fun command(context: Context, action: String, id: String) =
            Intent(context, VideoService::class.java).setAction(action).setData(Uri.fromParts("video", id, null))

        internal fun start(activity: Activity, id: String): Boolean = try {
            // 開始画面が前面にある間に開始と昇格の両方を行う。
            activity.startService(command(activity, START, id)) != null
        } catch (e: RuntimeException) {
            Log.w(LOG_TAG, "cannot launch video service", e)
            false
        }

        fun stop(): Boolean = requests.stop()
    }
}
