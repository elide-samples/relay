package dev.elide.relay.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.platform.Cancel
import dev.elide.relay.ui.platform.Host
import dev.elide.relay.ui.platform.ImagePicked
import dev.elide.relay.ui.platform.Request
import dev.elide.relay.ui.platform.Response
import dev.elide.relay.ui.platform.Sound
import dev.elide.relay.ui.platform.wav

class AndroidHost(private val context: Context) : Host {
  private val main = Handler(Looper.getMainLooper())
  private val workers = Executors.newCachedThreadPool { Thread(it, "relay-http").apply { isDaemon = true } }
  private val preferences = context.getSharedPreferences("relay", Context.MODE_PRIVATE)
  private val notifications = context.getSystemService(NotificationManager::class.java)
  private val sounds =
    SoundPool.Builder()
      .setMaxStreams(2)
      .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
      .build()
  private val soundIds =
    Sound.entries.associateWith { sound ->
      val file = File(context.cacheDir, "${sound.key}.wav")
      file.writeBytes(sound.wav())
      sounds.load(file.path, 1)
    }

  // Set by MainActivity while it's alive and cleared in its onDestroy.
  var picker: ((ImagePicked) -> Unit)? = null
  var askNotifications: (() -> Unit)? = null

  init {
    notifications.createNotificationChannel(
      NotificationChannel(MESSAGES_CHANNEL, "Messages", NotificationManager.IMPORTANCE_HIGH)
    )
  }

  override fun send(request: Request, done: (Response) -> Unit) {
    workers.execute {
      val response =
        try {
          exchange(request)
        } catch (_: IOException) {
          Response.Unreachable
        }

      main.post { done(response) }
    }
  }

  private fun exchange(request: Request): Response {
    val connection = URL(request.url).openConnection() as HttpURLConnection
    try {
      val body = request.body
      connection.requestMethod = request.method
      connection.connectTimeout = 8_000
      connection.readTimeout = if (body != null && body.size > 64 * 1024) 30_000 else 15_000
      request.token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
      request.contentType?.let { connection.setRequestProperty("Content-Type", it) }

      if (body != null) {
        connection.doOutput = true
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
      }

      val status = connection.responseCode
      val stream = if (status >= 400) connection.errorStream else connection.inputStream
      return Response(status, stream?.use { it.readBytes() } ?: ByteArray(0))
    } finally {
      connection.disconnect()
    }
  }

  override fun stream(url: String, token: String, onLine: (String) -> Unit, onEnd: () -> Unit): Cancel {
    val cancelled = AtomicBoolean(false)
    val connection = AtomicReference<HttpURLConnection?>(null)

    thread(name = "relay-stream", isDaemon = true) {
      try {
        val opened = URL(url).openConnection() as HttpURLConnection
        connection.set(opened)
        opened.connectTimeout = 8_000
        // The server pings every 20 s, so 45 s without any data means the connection is dead.
        opened.readTimeout = 45_000
        opened.setRequestProperty("Authorization", "Bearer $token")
        opened.setRequestProperty("Accept", "text/event-stream")

        if (opened.responseCode == 200) {
          opened.inputStream.bufferedReader().useLines { lines ->
            for (line in lines) {
              if (cancelled.get()) break
              main.post { if (!cancelled.get()) onLine(line) }
            }
          }
        }
      } catch (_: IOException) {
        // Dropped connection. onEnd below gets the store to reconnect.
      } finally {
        connection.get()?.disconnect()
        main.post { if (!cancelled.get()) onEnd() }
      }
    }

    return Cancel {
      cancelled.set(true)
      workers.execute { connection.get()?.disconnect() }
    }
  }

  override fun pickImage(done: ImagePicked) {
    val show = picker ?: return done(null)
    show(done)
  }

  override fun decodeImage(bytes: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

  override fun play(sound: Sound) {
    soundIds[sound]?.let { sounds.play(it, 1f, 1f, 1, 0, 1f) }
  }

  override fun notify(pin: Pin, title: String, text: String) {
    val id = pin.notificationId
    val open =
      PendingIntent.getActivity(
        context,
        id,
        Intent(context, MainActivity::class.java).putExtra("pin", pin.value).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val notification =
      Notification.Builder(context, MESSAGES_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentText(text)
        .setAutoCancel(true)
        .setContentIntent(open)
        .build()

    notifications.notify(id, notification)
  }

  override fun clearNotifications(pin: Pin) {
    notifications.cancel(pin.notificationId)
  }

  override fun listen(active: Boolean) {
    val service = Intent(context, RelayService::class.java)
    if (!active) {
      context.stopService(service)
      return
    }

    if (!RelayService.running) {
      try {
        context.startForegroundService(service)
      } catch (_: IllegalStateException) {
        // Android may reject a foreground service start from the background.
      }
    }

    val ask = askNotifications
    if (ask != null && !preferences.getBoolean("asked", false)) {
      preferences.edit().putBoolean("asked", true).apply()
      ask()
    }
  }

  override fun formatTime(epochMs: Long): String {
    val flags =
      if (DateUtils.isToday(epochMs)) DateUtils.FORMAT_SHOW_TIME
      else DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
    return DateUtils.formatDateTime(context, epochMs, flags)
  }

  override fun load(): String? = preferences.getString("identity", null)

  override fun save(text: String?) {
    preferences.edit().putString("identity", text).apply()
  }

  private companion object {
    const val MESSAGES_CHANNEL = "messages"
  }
}

/** PINs are four digits, so they double as notification ids. */
private val Pin.notificationId: Int
  get() = value.toInt()
