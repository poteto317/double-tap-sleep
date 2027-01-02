package dev.doubletapsleep

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.Surface
import java.io.IOException

/** Camera2 の映像とマイクの音声を、保存先のファイルに直接書く。録画スレッド専用。 */
internal class Mp4Output(private val context: Context) : VideoOutput {
    private val roll = CameraRoll(context)
    private var uri: Uri? = null
    private var file: ParcelFileDescriptor? = null
    private var recorder: MediaRecorder? = null
    private var surface: Surface? = null

    @Suppress("DEPRECATION")
    fun prepare(size: VideoSize, rotation: Int, interrupt: (String) -> Unit): Surface {
        val target = roll.add(CaptureType.VIDEO)
        uri = target
        val descriptor = context.contentResolver.openFileDescriptor(target, "rw")
            ?: throw IOException("cannot open video")
        file = descriptor
        val media = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        recorder = media
        media.apply {
            setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(descriptor.fileDescriptor)
            setVideoSize(size.width, size.height)
            setVideoFrameRate(30)
            setVideoEncodingBitRate(size.bitRate)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setAudioSamplingRate(48_000)
            setAudioChannels(2)
            setAudioEncodingBitRate(192_000)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOrientationHint(rotation)
            setMaxFileSize(MAX_FILE_BYTES)
            setOnErrorListener { _, what, extra -> interrupt("recorder error $what/$extra") }
            setOnInfoListener { _, what, _ ->
                // 上限に達するとOSも非同期に止める。その直前の通知で先にMP4を完成させる。
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                ) {
                    interrupt("file size limit")
                }
            }
            prepare()
        }
        return media.surface.also { surface = it }
    }

    override fun start() = checkNotNull(recorder).start()

    override fun stop() = checkNotNull(recorder).stop()

    override fun release() {
        try {
            recorder?.release()
        } finally {
            surface?.release()
        }
    }

    override fun closeFile() {
        file?.close()
    }

    override fun publish() = roll.publish(checkNotNull(uri))

    override fun discard() {
        uri?.let(roll::discard)
    }

    private companion object {
        // 32ビットのMP4の上限を越えない。90%の通知で約3.9GB。
        const val MAX_FILE_BYTES = 4_294_967_295L
    }
}
