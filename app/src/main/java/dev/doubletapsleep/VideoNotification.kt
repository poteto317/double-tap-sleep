package dev.doubletapsleep

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** 通知をすぐに表示し、ホームに戻らなくてもこの録画を停止できるようにする。 */
internal fun Context.videoNotification(stop: Intent): Notification {
    val title = getString(R.string.video_recording)
    val channel = NotificationChannel("recording", title, NotificationManager.IMPORTANCE_LOW)
    getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

    val action = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_IMMUTABLE)
    return Notification.Builder(this, channel.id)
        .setSmallIcon(R.drawable.ic_video)
        .setContentTitle(title)
        .setContentText(getString(R.string.video_notification))
        // 折りたたまれて「停止」ボタンが隠れているときも、通知自体を押して止められる。
        .setContentIntent(action)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(Notification.Action.Builder(null, getString(R.string.video_stop), action).build())
        .apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
        }
        .build()
}
