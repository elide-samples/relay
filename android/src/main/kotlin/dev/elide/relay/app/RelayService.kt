package dev.elide.relay.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** Keeps the event stream connected while the app is in the background, because Relay has no push notifications. */
class RelayService : Service() {
  override fun onCreate() {
    super.onCreate()
    running = true

    val notifications = getSystemService(NotificationManager::class.java)
    notifications.createNotificationChannel(
      NotificationChannel(CHANNEL, "Connection", NotificationManager.IMPORTANCE_LOW)
    )

    val open =
      PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val notification =
      Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("Relay")
        .setContentText("Listening for messages")
        .setContentIntent(open)
        .setOngoing(true)
        .build()
    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)

    Relay.store(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

  override fun onDestroy() {
    running = false
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    // Main-thread only.
    var running = false
      private set

    private const val CHANNEL = "connection"
    // Message notifications use the room PIN as their id, so this one has to be above 9999.
    private const val NOTIFICATION_ID = 10_000
  }
}
