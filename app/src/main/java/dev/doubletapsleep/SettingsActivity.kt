package dev.doubletapsleep

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import kotlin.concurrent.thread

class SettingsActivity : ComponentActivity() {

    private val pickImage = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) saveImage(uri)
    }

    private val actionPicker by lazy { ActionPicker(this, ::showAction) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.pick_action).setOnClickListener { actionPicker.show() }
        findViewById<View>(R.id.pick_image).setOnClickListener { openImagePicker() }
        findViewById<View>(R.id.set_wallpaper).setOnClickListener { openWallpaperPreview() }
        findViewById<View>(R.id.enable_accessibility).setOnClickListener {
            startActivityOrNotify(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        val status = SetupStatus.read(this)
        findViewById<TextView>(R.id.wallpaper_status).setText(
            if (status.wallpaperActive) R.string.wallpaper_on else R.string.wallpaper_off,
        )
        findViewById<TextView>(R.id.accessibility_status).setText(
            if (status.accessibilityEnabled) R.string.accessibility_on else R.string.accessibility_off,
        )
        showAction()
    }

    private fun showAction() {
        findViewById<Button>(R.id.pick_action).text =
            getString(R.string.current_action, actionPicker.currentLabel())
    }

    private fun openImagePicker() {
        try {
            pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        } catch (e: ActivityNotFoundException) {
            notifyNoImagePicker(e)
        } catch (e: SecurityException) {
            notifyNoImagePicker(e)
        }
    }

    private fun notifyNoImagePicker(e: Exception) {
        Log.w(LOG_TAG, "cannot open image picker", e)
        Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
    }

    private fun saveImage(uri: Uri) {
        val store = WallpaperImageStore(applicationContext)
        thread {
            val saved = store.save(uri)
            runOnUiThread {
                val message = if (saved) R.string.image_saved else R.string.image_failed
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openWallpaperPreview() {
        val component = ComponentName(this, TapWallpaperService::class.java)
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        if (!tryStartActivity(direct)) {
            startActivityOrNotify(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}
