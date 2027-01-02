package dev.doubletapsleep

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import java.io.IOException
import java.util.concurrent.Executor

/** 背面カメラで1本だけ録画する。開始と結果はメインスレッドへ返す。 */
internal class VideoRecorder(
    context: Context,
    private val orientation: (sensorOrientation: Int) -> Int,
    private val onStarted: () -> Unit,
    private val onResult: (VideoResult) -> Unit,
) {
    private val main = context.mainExecutor
    private val manager = context.getSystemService(CameraManager::class.java)
    private val output = Mp4Output(context)
    private val recording = VideoRecording(output, { camera?.close() }) {
        Log.w(LOG_TAG, "cannot finish video", it)
    }
    private var camera: CameraDevice? = null
    private val timeout = Runnable { interrupt("timed out") }
    private var deadline = 0L

    // prepare などの同期呼び出しの間に停止されたら、キューに先に届いた開始通知でも録画しない。
    @Volatile private var stopRequested = false

    @SuppressLint("MissingPermission") // 許可は開始前に確認済み。途中の取り消しも attempt で扱う。
    fun start() {
        val until = SystemClock.elapsedRealtime() + TIMEOUT_MS
        // 録画スレッドで前回のカメラを解放している時間も待ち時間に含める。
        worker.postDelayed(timeout, TIMEOUT_MS)
        worker.post {
            deadline = until
            if (abortIfNeeded()) return@post
            attempt {
                val id = manager.findBackCamera() ?: return@attempt interrupt("no back camera")
                manager.openCamera(id, executor, deviceCallback)
            }
        }
    }

    fun stop() {
        stopRequested = true
        worker.post { finish(interrupted = false) }
    }

    private fun canStart() = videoStartAllowed(SystemClock.elapsedRealtime(), deadline, stopRequested)

    private fun abortIfNeeded(): Boolean {
        if (recording.finished) return true
        if (canStart()) return false
        interrupt(if (stopRequested) "canceled" else "timed out")
        return true
    }

    private val deviceCallback = object : CameraDevice.StateCallback() {
        override fun onOpened(device: CameraDevice) {
            if (abortIfNeeded()) return closeLate(device)
            camera = device
            attempt { configure(device) }
        }

        override fun onDisconnected(device: CameraDevice) = lost(device, "camera disconnected")

        override fun onError(device: CameraDevice, error: Int) = lost(device, "camera error $error")

        private fun lost(device: CameraDevice, reason: String) {
            // 開く前にも、停止した後にも届きうる。
            if (recording.finished || device !== camera) closeLate(device)
            interrupt(reason)
        }
    }

    private fun configure(device: CameraDevice) {
        val info = manager.getCameraCharacteristics(device.id)
        val sizes = info[CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP]
            ?.getOutputSizes(MediaRecorder::class.java).orEmpty()
        val size = selectVideoSize(sizes.map { VideoSize(it.width, it.height) })
            ?: return interrupt("no video size")
        val rotation = orientation(info[CameraCharacteristics.SENSOR_ORIENTATION] ?: 0)
        val surface = output.prepare(size, rotation) { interrupt(it) }
        if (abortIfNeeded()) return
        val autofocus = info[CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES]
            ?.contains(CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO) == true
        val callback = SessionCallback(surface, autofocus)
        device.createCaptureSession(
            SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR, listOf(OutputConfiguration(surface)), executor, callback,
            ),
        )
    }

    private inner class SessionCallback(
        private val surface: Surface,
        private val autofocus: Boolean,
    ) : CameraCaptureSession.StateCallback() {
        override fun onConfigured(session: CameraCaptureSession) {
            if (abortIfNeeded()) return closeLate(session)
            attempt {
                val request = session.device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                    addTarget(surface)
                    if (autofocus) {
                        set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                    }
                    set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
                    set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
                }
                session.setRepeatingRequest(request.build(), null, worker)
                if (!recording.start(::canStart)) return@attempt interrupt("start canceled or timed out")
                worker.removeCallbacks(timeout)
                main.execute(onStarted)
            }
        }

        override fun onConfigureFailed(session: CameraCaptureSession) = interrupt("cannot configure session")
    }

    private fun closeLate(resource: AutoCloseable) {
        try {
            resource.close()
        } catch (e: RuntimeException) {
            Log.w(LOG_TAG, "cannot close late camera resource", e)
        }
    }

    private inline fun attempt(operation: () -> Unit) {
        try {
            operation()
        } catch (e: CameraAccessException) {
            interrupt("camera unavailable", e)
        } catch (e: IOException) {
            interrupt("cannot prepare video", e)
        } catch (e: RuntimeException) {
            // MediaStore、カメラ、エンコーダが返す例外で壁紙ごと落ちるのを防ぐ。
            interrupt("cannot record video", e)
        }
    }

    private fun interrupt(reason: String, cause: Exception? = null) {
        if (recording.finished) return
        Log.w(LOG_TAG, "video interrupted: $reason", cause)
        finish(interrupted = true)
    }

    private fun finish(interrupted: Boolean) {
        worker.removeCallbacks(timeout)
        val result = recording.finish(interrupted) ?: return
        main.execute { onResult(result) }
    }

    private companion object {
        const val TIMEOUT_MS = 8_000L

        // 遅れて届くカメラも閉じられるように、録画ごとにスレッドを止めず、1本を共有する。
        val worker = Handler(HandlerThread("VideoRecorder").apply { start() }.looper)
        val executor = Executor { worker.post(it) }
    }
}
