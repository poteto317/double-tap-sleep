package dev.doubletapsleep

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size

/**
 * 背面カメラで、プレビューを出さずに1枚だけ撮影する。メインスレッドから使う。
 *
 * [orientation] は撮影する瞬間に呼び、カメラの取り付け角度から写真の向きを求める。
 * [onResult] には、JPEGのデータを1回だけ渡す。失敗したときと中止したときは null。
 */
class PhotoShooter(
    context: Context,
    private val orientation: (sensorOrientation: Int) -> Int,
    private val onShutter: () -> Unit,
    private val onResult: (ByteArray?) -> Unit,
) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val executor = context.mainExecutor
    private val handler = Handler(Looper.getMainLooper())

    private var camera: CameraDevice? = null
    private var photos: ImageReader? = null
    private var frames: ImageReader? = null
    private var shooting = false
    private var finished = false

    // 許可が無いときの SecurityException は、失敗として扱う。
    @SuppressLint("MissingPermission")
    fun start() {
        handler.postDelayed({ fail("timed out") }, TIMEOUT_MS)
        attempt {
            val id = manager.findBackCamera() ?: return fail("no back camera")
            manager.openCamera(id, executor, deviceCallback)
        }
    }

    fun cancel() = fail("canceled")

    private val deviceCallback = object : CameraDevice.StateCallback() {
        override fun onOpened(device: CameraDevice) {
            // 開くのを待つ間に終わっていたら、ここで閉じないとカメラを握り続ける。
            if (finished) return device.close()
            camera = device
            attempt { createSession(device) }
        }

        override fun onDisconnected(device: CameraDevice) {
            device.close()
            fail("camera disconnected")
        }

        override fun onError(device: CameraDevice, error: Int) {
            device.close()
            fail("camera error $error")
        }
    }

    private fun createSession(device: CameraDevice) {
        val info = manager.getCameraCharacteristics(device.id)
        val sizes = info[CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP]
        val photoSize = sizes?.getOutputSizes(ImageFormat.JPEG)?.maxByOrNull(::area)
        val frameSize = sizes?.getOutputSizes(ImageFormat.YUV_420_888)?.let(::smallestUsable)
        if (photoSize == null || frameSize == null) return fail("no output size")

        val photos = ImageReader.newInstance(photoSize.width, photoSize.height, ImageFormat.JPEG, 1)
        this.photos = photos
        photos.setOnImageAvailableListener({ finish(readJpeg(it)) }, handler)

        // ピントと明るさは、映像を流している間しか調整されない。表示しないので、届いたらすぐに捨てる。
        val frames = ImageReader.newInstance(frameSize.width, frameSize.height, ImageFormat.YUV_420_888, 2)
        this.frames = frames
        frames.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, handler)

        val outputs = listOf(OutputConfiguration(frames.surface), OutputConfiguration(photos.surface))
        val callback = SessionCallback(info, frames, photos)
        device.createCaptureSession(
            SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, executor, callback),
        )
    }

    private inner class SessionCallback(
        private val info: CameraCharacteristics,
        private val frames: ImageReader,
        private val photos: ImageReader,
    ) : CameraCaptureSession.StateCallback() {

        private val hasAutofocus = info[CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES]
            ?.contains(CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE) == true

        override fun onConfigured(session: CameraCaptureSession) {
            if (finished) return
            attempt {
                val request = request(session, CameraDevice.TEMPLATE_PREVIEW, frames).build()
                session.setSingleRepeatingRequest(request, executor, adjustCallback)
            }
            // 暗い場所などで合わないときも、いつまでも待たずに撮影する。
            handler.postDelayed({ shoot(session) }, ADJUST_TIMEOUT_MS)
        }

        override fun onConfigureFailed(session: CameraCaptureSession) = fail("cannot configure session")

        private val adjustCallback = object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult,
            ) {
                val ready = isReadyToShoot(
                    hasAutofocus,
                    af = result[CaptureResult.CONTROL_AF_STATE],
                    ae = result[CaptureResult.CONTROL_AE_STATE],
                    awb = result[CaptureResult.CONTROL_AWB_STATE],
                )
                if (ready) shoot(session)
            }
        }

        private fun shoot(session: CameraCaptureSession) {
            if (finished || shooting) return
            shooting = true
            attempt {
                val request = request(session, CameraDevice.TEMPLATE_STILL_CAPTURE, photos).apply {
                    set(CaptureRequest.JPEG_QUALITY, JPEG_QUALITY)
                    set(
                        CaptureRequest.JPEG_ORIENTATION,
                        orientation(info[CameraCharacteristics.SENSOR_ORIENTATION] ?: 0),
                    )
                }
                session.captureSingleRequest(request.build(), executor, shootCallback)
            }
        }

        private val shootCallback = object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureStarted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                timestamp: Long,
                frameNumber: Long,
            ) {
                if (!finished) onShutter()
            }

            override fun onCaptureFailed(
                session: CameraCaptureSession,
                request: CaptureRequest,
                failure: CaptureFailure,
            ) = fail("capture failed ${failure.reason}")
        }

        private fun request(
            session: CameraCaptureSession,
            template: Int,
            output: ImageReader,
        ): CaptureRequest.Builder = session.device.createCaptureRequest(template).apply {
            addTarget(output.surface)
            if (hasAutofocus) {
                set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            }
            set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
            set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
        }
    }

    private fun readJpeg(reader: ImageReader): ByteArray? = reader.acquireNextImage()?.use { image ->
        val buffer = image.planes[0].buffer
        ByteArray(buffer.remaining()).also(buffer::get)
    }

    private fun area(size: Size): Int = size.width * size.height

    private fun smallestUsable(sizes: Array<Size>): Size? =
        sizes.filter { it.width >= MIN_FRAME_WIDTH && it.height >= MIN_FRAME_HEIGHT }.minByOrNull(::area)
            ?: sizes.maxByOrNull(::area)

    /** カメラの操作を行う。落ちると壁紙まで解除されるため、途中で使えなくなったら失敗として終える。 */
    private inline fun attempt(operation: () -> Unit) {
        try {
            operation()
        } catch (e: CameraAccessException) {
            fail("cannot use camera", e)
        } catch (e: SecurityException) {
            fail("cannot use camera", e)
        } catch (e: IllegalStateException) {
            fail("cannot use camera", e)
        } catch (e: IllegalArgumentException) {
            fail("cannot use camera", e)
        }
    }

    private fun fail(reason: String, cause: Exception? = null) {
        if (finished) return
        Log.w(LOG_TAG, "cannot take photo: $reason", cause)
        finish(null)
    }

    /** どの終わり方でもここを通り、カメラを放してから結果を渡す。 */
    private fun finish(jpeg: ByteArray?) {
        if (finished) return
        finished = true
        handler.removeCallbacksAndMessages(null)
        camera?.close()
        frames?.close()
        photos?.close()
        onResult(jpeg)
    }

    private companion object {
        /** 透明な画面が残ってホーム画面を操作できなくなるのを防ぐ。 */
        const val TIMEOUT_MS = 8_000L
        const val ADJUST_TIMEOUT_MS = 2_000L
        const val MIN_FRAME_WIDTH = 640
        const val MIN_FRAME_HEIGHT = 480
        const val JPEG_QUALITY: Byte = 95
    }
}
