package dev.doubletapsleep

import android.app.Activity
import android.media.MediaActionSound
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * ホーム画面を見せたまま1枚撮影する、透明な画面。
 *
 * OSは画面に出ていないアプリにカメラを使わせないため、壁紙から直接は撮影できない。
 */
class PhotoActivity : Activity() {

    private val sound = MediaActionSound()
    private val tilt by lazy { DeviceTilt(this) }
    private var shooter: PhotoShooter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 撮影中にアプリが終了し、OSが画面を作り直したとき。頼まれていない撮影をしない。
        if (savedInstanceState != null) return finish()
        sound.load(MediaActionSound.SHUTTER_CLICK)
    }

    override fun onStart() {
        super.onStart()
        tilt.enable()
    }

    override fun onResume() {
        super.onResume()
        if (shooter != null) return
        shooter = PhotoShooter(
            context = this,
            orientation = { sensorOrientation -> photoOrientation(sensorOrientation, tilt.degrees) },
            onShutter = { sound.play(MediaActionSound.SHUTTER_CLICK) },
            onResult = ::onResult,
        ).also(PhotoShooter::start)
    }

    override fun onStop() {
        tilt.disable()
        shooter?.cancel()
        super.onStop()
    }

    override fun onDestroy() {
        // すぐに放すと、鳴っている途中のシャッター音が切れる。
        Handler(Looper.getMainLooper()).postDelayed(sound::release, SOUND_RELEASE_DELAY_MS)
        super.onDestroy()
    }

    // 保存を待たずに閉じて、ホーム画面をすぐに操作できるようにする。
    private fun onResult(jpeg: ByteArray?) {
        if (jpeg == null) showMessage(R.string.photo_failed) else save(jpeg)
        finish()
    }

    private fun save(jpeg: ByteArray) {
        val app = applicationContext
        PhotoStore(app).save(jpeg) { saved ->
            app.mainExecutor.execute {
                app.showMessage(if (saved) R.string.photo_saved else R.string.photo_save_failed)
            }
        }
    }

    private companion object {
        const val SOUND_RELEASE_DELAY_MS = 1_000L
    }
}
